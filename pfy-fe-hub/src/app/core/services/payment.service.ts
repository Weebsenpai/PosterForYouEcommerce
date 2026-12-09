import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { call } from '../http/api';
import { Order } from '../models/order.model';

const API = `${environment.apiUrl}/payments`;

export interface PaymentConfig { razorpay: boolean; keyId?: string; demo: boolean }

interface InitResponse { keyId: string; razorpayOrderId: string; amount: number; currency: string; name: string; email: string }

interface RazorpayResult { razorpay_order_id: string; razorpay_payment_id: string; razorpay_signature: string }

/** Thrown when the buyer closes the payment window without paying. */
export class PaymentCancelled extends Error {
  constructor() { super('Payment window closed'); }
}

declare global { interface Window { Razorpay?: new (options: Record<string, unknown>) => { open(): void; on(ev: string, cb: (r: any) => void): void } } }

/**
 * Razorpay checkout. The browser only shows the payment window; the backend creates the Razorpay order
 * (and decides the amount) and checks the signature afterwards, so nothing here can change what is charged.
 */
@Injectable({ providedIn: 'root' })
export class PaymentService {
  private http = inject(HttpClient);
  private scriptLoading?: Promise<void>;

  config = signal<PaymentConfig | null>(null);

  async loadConfig(): Promise<PaymentConfig> {
    const existing = this.config();
    if (existing) return existing;
    const c = await call(this.http.get<PaymentConfig>(`${API}/config`)).catch(() => ({ razorpay: false, demo: true }) as PaymentConfig);
    this.config.set(c);
    return c;
  }

  /** Opens the Razorpay window for an unpaid order and resolves with the confirmed order. */
  async pay(order: Order): Promise<Order> {
    const init = await call(this.http.post<InitResponse>(`${API}/razorpay/${encodeURIComponent(order.id)}/init`, {}));
    await this.loadScript();
    const result = await new Promise<RazorpayResult>((resolve, reject) => {
      const rzp = new window.Razorpay!({
        key: init.keyId,
        order_id: init.razorpayOrderId,
        amount: init.amount,
        currency: init.currency,
        name: 'PosterForYou',
        description: `Order #${order.id}`,
        prefill: { name: init.name, email: init.email },
        theme: { color: '#E84040' },
        handler: (r: RazorpayResult) => resolve(r),
        modal: { ondismiss: () => reject(new PaymentCancelled()) },
      });
      rzp.on('payment.failed', () => { /* the window stays open so the buyer can retry; nothing to do */ });
      rzp.open();
    });
    return call(this.http.post<Order>(`${API}/razorpay/verify`, {
      orderId: Number(order.id),
      razorpayOrderId: result.razorpay_order_id,
      razorpayPaymentId: result.razorpay_payment_id,
      razorpaySignature: result.razorpay_signature,
    }));
  }

  private loadScript(): Promise<void> {
    if (window.Razorpay) return Promise.resolve();
    this.scriptLoading ??= new Promise<void>((resolve, reject) => {
      const s = document.createElement('script');
      s.src = 'https://checkout.razorpay.com/v1/checkout.js';
      s.async = true;
      s.onload = () => resolve();
      s.onerror = () => { this.scriptLoading = undefined; reject(new Error('Could not load the payment window. Check your connection and try again.')); };
      document.head.appendChild(s);
    });
    return this.scriptLoading;
  }
}
