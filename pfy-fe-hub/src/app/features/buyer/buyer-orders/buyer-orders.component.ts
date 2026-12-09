import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { OrderService } from '../../../core/services/order.service';
import { Order } from '../../../core/models/order.model';
import { SellerService } from '../../../core/services/seller.service';
import { PaymentCancelled, PaymentService } from '../../../core/services/payment.service';
import { ToastService } from '../../../core/services/toast.service';
import { OrderEvent } from '../../../core/models/seller.model';

@Component({
  selector: 'app-buyer-orders',
  standalone: true,
  imports: [CommonModule, RouterLink],
  template: `
    <div class="page-enter min-h-screen bg-[#F8F7F4] py-10">
      <div class="container">
        <div class="flex items-center gap-4 mb-8">
          <a routerLink="/buyer" class="btn btn-ghost btn-sm">← Back</a>
          <h1 class="font-display text-3xl font-800 text-[#0F0F0F]">My Orders</h1>
        </div>

        @if (loading()) {
          <div class="space-y-4">
            @for (i of [1,2,3]; track i) { <div class="skeleton h-24 rounded-xl"></div> }
          </div>
        } @else if (orders().length === 0) {
          <div class="card text-center py-20">
            <p class="text-5xl mb-4">📦</p>
            <h2 class="font-display font-700 text-xl mb-2">No orders yet</h2>
            <p class="text-[#6B7280] mb-6">Your orders will appear here</p>
            <a routerLink="/products" class="btn btn-primary">Start Shopping</a>
          </div>
        } @else {
          <div class="space-y-4">
            @for (order of orders(); track order.id) {
              <div class="card p-5">
                <div class="flex flex-wrap items-center justify-between gap-4 mb-4">
                  <div>
                    <p class="font-mono text-xs text-[#6B7280]">{{ order.id }}</p>
                    <p class="text-xs text-[#6B7280]">{{ order.createdAt | date:'fullDate' }}</p>
                  </div>
                  <div class="flex items-center gap-4">
                    <span class="font-bold">\₹{{ order.total.toFixed(2) }}</span>
                    <span [class]="badgeClass(order.status) + ' capitalize'">{{ order.status }}</span>
                  </div>
                </div>
                <div class="flex gap-3 overflow-x-auto">
                  @for (item of order.items; track item.id) {
                    <div class="flex items-center gap-2 flex-shrink-0 bg-gray-50 rounded-lg p-2">
                      <img [src]="item.product.images[0]" class="w-10 h-10 rounded object-cover">
                      <div>
                        <p class="text-xs font-semibold truncate max-w-24">{{ item.product.title }}</p>
                        <p class="text-xs text-[#6B7280]">{{ item.size }} × {{ item.quantity }}</p>
                      </div>
                    </div>
                  }
                </div>
                @if (order.status === 'pending' && order.paymentMethod === 'razorpay') {
                  <div class="mt-4 p-3 rounded-lg bg-yellow-50 flex flex-wrap items-center justify-between gap-3">
                    <p class="text-xs text-[#6B7280]">Waiting for payment. Unpaid orders are cancelled after 30 minutes.</p>
                    <div class="flex gap-2">
                      <button class="btn btn-secondary btn-sm" [disabled]="busyId() === order.id" (click)="cancel(order)">Cancel order</button>
                      <button class="btn btn-primary btn-sm" [disabled]="busyId() === order.id" (click)="payNow(order)">Pay ₹{{ order.total.toFixed(2) }}</button>
                    </div>
                  </div>
                }
                @if (order.discount > 0) {
                  <p class="text-xs text-green-700 mt-3">Coupon {{ order.couponCode }} saved you ₹{{ order.discount.toFixed(2) }}</p>
                }
                @if (order.trackingNumber) {
                  <p class="text-xs text-[#6B7280] mt-2">Tracking number: <span class="font-mono">{{ order.trackingNumber }}</span></p>
                }
                <div class="flex flex-wrap items-center gap-4 mt-3">
                  <button type="button" class="text-xs text-[#E84040] font-semibold" (click)="toggleTrack(order.id)">
                    {{ openId() === order.id ? 'Hide tracking' : 'Track order' }}
                  </button>
                  @if (hasInvoice(order.status)) {
                    <button type="button" class="text-xs font-semibold text-[#0F0F0F] underline" [disabled]="busyId() === 'inv' + order.id" (click)="invoice(order)">
                      {{ busyId() === 'inv' + order.id ? 'Preparing...' : 'Download invoice (PDF)' }}
                    </button>
                  }
                </div>
                @if (openId() === order.id) {
                  <ol class="mt-3 ml-1 border-l-2 border-[#E5E5E0] pl-4 space-y-3 list-none">
                    @for (e of events()[order.id] ?? []; track e.at + e.status) {
                      <li class="relative">
                        <span class="absolute -left-[22px] top-1 w-3 h-3 rounded-full bg-[#E84040]"></span>
                        <p class="text-sm font-semibold capitalize">{{ label(e.status) }}</p>
                        <p class="text-xs text-[#6B7280]">{{ e.at | date:'medium' }}</p>
                      </li>
                    } @empty {
                      <li class="text-xs text-[#6B7280]">Loading...</li>
                    }
                  </ol>
                }
              </div>
            }
          </div>
        }
      </div>
    </div>
  `
})
export class BuyerOrdersComponent implements OnInit {
  auth = inject(AuthService);
  private orderService = inject(OrderService);
  private sellers = inject(SellerService);
  private payments = inject(PaymentService);
  private toast = inject(ToastService);
  busyId = signal('');
  orders = signal<Order[]>([]);
  loading = signal(true);
  openId = signal('');
  events = signal<Record<string, OrderEvent[]>>({});

  async toggleTrack(id: string): Promise<void> {
    if (this.openId() === id) { this.openId.set(''); return; }
    this.openId.set(id);
    if (this.events()[id]) return;
    try {
      const list = await this.sellers.getOrderEvents(id);
      this.events.update(m => ({ ...m, [id]: list }));
    } catch {
      this.events.update(m => ({ ...m, [id]: [] }));
    }
  }

  async payNow(order: Order): Promise<void> {
    this.busyId.set(order.id);
    try {
      const paid = await this.payments.pay(order);
      this.orders.update(l => l.map(o => (o.id === paid.id ? { ...o, status: paid.status } : o)));
      this.toast.show('Payment received. Thank you!', 'success');
    } catch (e: any) {
      if (!(e instanceof PaymentCancelled)) this.toast.show(e?.message || 'Payment failed', 'error');
    } finally {
      this.busyId.set('');
    }
  }

  hasInvoice(status: string): boolean {
    return ['confirmed', 'processing', 'shipped', 'delivered', 'refunded'].includes(status);
  }

  async invoice(order: Order): Promise<void> {
    this.busyId.set('inv' + order.id);
    try {
      await this.orderService.downloadInvoice(order.id);
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not download the invoice', 'error');
    } finally {
      this.busyId.set('');
    }
  }

  async cancel(order: Order): Promise<void> {
    if (!confirm('Cancel this order?')) return;
    this.busyId.set(order.id);
    try {
      const done = await this.orderService.cancelOrder(order.id);
      this.orders.update(l => l.map(o => (o.id === done.id ? { ...o, status: done.status } : o)));
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not cancel the order', 'error');
    } finally {
      this.busyId.set('');
    }
  }

  label(status: string): string {
    const map: Record<string, string> = {
      pending: 'Order received', confirmed: 'Order placed', processing: 'Being prepared', shipped: 'On its way',
      delivered: 'Delivered', cancelled: 'Cancelled', refunded: 'Refunded',
    };
    return map[status] ?? status;
  }

  async ngOnInit(): Promise<void> {
    try {
      this.orders.set(await this.orderService.getMyOrders());
    } catch { /* leave the list empty */ } finally {
      this.loading.set(false);
    }
  }

  badgeClass(status: string): string {
    const map: Record<string, string> = { pending: 'badge badge-yellow', confirmed: 'badge badge-blue', delivered: 'badge badge-green', cancelled: 'badge badge-red' };
    return map[status] || 'badge badge-gray';
  }
}
