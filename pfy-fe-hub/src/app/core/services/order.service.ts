import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { call } from '../http/api';
import { Order, OrderStatus, CreateOrderRequest, Offer } from '../models/order.model';
import { CartService } from './cart.service';
import { Address } from '../models/user.model';

const API = environment.apiUrl;

interface Page<T> { items: T[]; total: number; page: number; limit: number; }

@Injectable({ providedIn: 'root' })
export class OrderService {
  private http = inject(HttpClient);
  private cartService = inject(CartService);

  /**
   * Sends only product ids, sizes and quantities. The server looks up the real prices, checks stock and
   * works out the totals, so nothing the browser sends can change what the buyer is charged.
   */
  async createOrder(shippingAddress: Address, paymentMethod: string, couponCode?: string): Promise<Order> {
    const body: CreateOrderRequest = {
      items: this.cartService.items().map(i => ({ productId: i.product.id, quantity: i.quantity, size: i.size })),
      shippingAddress,
      paymentMethod,
      ...(couponCode ? { couponCode } : {}),
    };
    const order = await call(this.http.post<Order>(`${API}/orders`, body));
    // An unpaid (pending) order keeps the cart until the payment succeeds, so a closed payment window loses nothing.
    if (order.status !== 'pending') this.cartService.clearCart();
    return order;
  }

  /** Coupons that can be used right now, shown beside the cart and at checkout. */
  offers = signal<Offer[]>([]);

  async loadOffers(): Promise<void> {
    try { this.offers.set(await call(this.http.get<Offer[]>(`${API}/coupons/active`))); } catch { /* offers are a nicety: never block the cart */ }
  }

  /** Preview only: the server recalculates the discount when the order is placed. */
  validateCoupon(code: string, subtotal: number): Promise<{ code: string; discount: number }> {
    return call(this.http.post<{ code: string; discount: number }>(`${API}/coupons/validate`, { code, subtotal }));
  }

  cancelOrder(orderId: string): Promise<Order> {
    return call(this.http.post<Order>(`${API}/orders/${encodeURIComponent(orderId)}/cancel`, {}));
  }

  async getMyOrders(): Promise<Order[]> {
    const page = await call(this.http.get<Page<Order>>(`${API}/orders/mine`, { params: { limit: 100 } }));
    return page.items;
  }

  /** Orders that contain the signed-in seller's products (items trimmed to theirs). */
  async getSellerOrders(): Promise<Order[]> {
    const page = await call(this.http.get<Page<Order>>(`${API}/seller/orders`, { params: { limit: 100 } }));
    return page.items;
  }

  /** Admin view: every order. */
  async getAllOrders(): Promise<Order[]> {
    const page = await call(this.http.get<Page<Order>>(`${API}/admin/orders`, { params: { limit: 100 } }));
    return page.items;
  }

  /** Downloads the PDF invoice of a paid order. */
  async downloadInvoice(orderId: string): Promise<void> {
    const blob = await call(this.http.get(`${API}/orders/${encodeURIComponent(orderId)}/invoice`, { responseType: 'blob' }));
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `PosterForYou-invoice-order-${orderId}.pdf`;
    a.click();
    URL.revokeObjectURL(url);
  }

  updateOrderStatus(orderId: string, status: OrderStatus): Promise<Order> {
    return call(this.http.patch<Order>(`${API}/orders/${encodeURIComponent(orderId)}/status`, { status }));
  }
}
