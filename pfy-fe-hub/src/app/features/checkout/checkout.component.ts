import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { CartService } from '../../core/services/cart.service';
import { OrderService } from '../../core/services/order.service';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';
import { Address } from '../../core/models/user.model';
import { Offer, Order } from '../../core/models/order.model';
import { PaymentCancelled, PaymentService } from '../../core/services/payment.service';

@Component({
  selector: 'app-checkout',
  standalone: true,
  imports: [CommonModule, RouterLink, FormsModule],
  templateUrl: './checkout.component.html',
})
export class CheckoutComponent implements OnInit {
  cart = inject(CartService);
  private orderService = inject(OrderService);
  auth = inject(AuthService);
  private toast = inject(ToastService);
  private router = inject(Router);
  private payments = inject(PaymentService);

  /** True when the backend has Razorpay keys: then Razorpay is the only way to pay. */
  razorpayOn = computed(() => !!this.payments.config()?.razorpay);
  /** An order that was created but not paid yet (payment window closed). Pressing pay again reuses it. */
  pendingOrder = signal<Order | null>(null);

  ngOnInit(): void {
    void this.payments.loadConfig();
    void this.orderService.loadOffers();
  }

  /** Coupons that can be used right now, shown under the code box. */
  offers = this.orderService.offers;
  offerTitle(o: Offer): string { return o.kind === 'percent' ? `${o.value}% off` : `₹${o.value} off`; }
  offerGap(o: Offer): number { return Math.max(0, o.minOrder - this.cart.subtotal()); }
  async useOffer(o: Offer): Promise<void> {
    this.couponInput.set(o.code);
    await this.applyCoupon();
  }

  step = signal<1 | 2 | 3>(1);
  placing = signal(false);
  orderId = signal('');

  address: Address = { street: '123 Art Street', city: 'New York', state: 'NY', zip: '10001', country: 'United States' };
  paymentMethod = signal('card');
  cardNumber = signal('4242 4242 4242 4242');
  cardExpiry = signal('12/26');
  cardCvc = signal('123');

  // ---- coupon (the server recalculates the real discount when the order is placed) ----
  couponInput = signal('');
  coupon = signal<{ code: string; discount: number } | null>(null);
  couponLoading = signal(false);
  couponError = signal('');
  payable = computed(() => Math.max(0, this.cart.total() - (this.coupon()?.discount ?? 0)));

  async applyCoupon(): Promise<void> {
    const code = this.couponInput().trim();
    if (!code) return;
    this.couponLoading.set(true);
    this.couponError.set('');
    try {
      this.coupon.set(await this.orderService.validateCoupon(code, this.cart.subtotal()));
    } catch (e: any) {
      this.coupon.set(null);
      this.couponError.set(e?.message || 'That code did not work');
    } finally {
      this.couponLoading.set(false);
    }
  }

  removeCoupon(): void {
    this.coupon.set(null);
    this.couponInput.set('');
    this.couponError.set('');
  }

  nextStep(): void { if (this.step() < 3) this.step.update(s => (s + 1) as 1 | 2 | 3); }
  prevStep(): void { if (this.step() > 1) this.step.update(s => (s - 1) as 1 | 2 | 3); }

  async placeOrder(): Promise<void> {
    const user = this.auth.currentUser();
    if (!user) return;
    this.placing.set(true);
    try {
      let order = this.pendingOrder();
      if (!order) {
        order = await this.orderService.createOrder(this.address, this.razorpayOn() ? 'razorpay' : this.paymentMethod(), this.coupon()?.code);
      }
      if (order.status === 'pending') {
        this.pendingOrder.set(order);
        order = await this.payments.pay(order); // opens the Razorpay window
        this.cart.clearCart();
      }
      this.pendingOrder.set(null);
      this.orderId.set(order.id);
      this.step.set(3);
      this.toast.show('Payment received. Order placed!', 'success');
    } catch (e: any) {
      if (e instanceof PaymentCancelled) {
        this.toast.show('Payment not completed. Your posters are held for 30 minutes; press the button to try again.', 'warning', 6000);
      } else {
        this.toast.show(e?.message || 'Failed to place order. Try again.', 'error');
      }
    } finally {
      this.placing.set(false);
    }
  }
}
