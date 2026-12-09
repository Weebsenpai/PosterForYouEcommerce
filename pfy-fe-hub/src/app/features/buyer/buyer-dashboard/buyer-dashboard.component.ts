import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { OrderService } from '../../../core/services/order.service';
import { Order } from '../../../core/models/order.model';

@Component({
  selector: 'app-buyer-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './buyer-dashboard.component.html',
})
export class BuyerDashboardComponent implements OnInit {
  auth = inject(AuthService);
  private orderService = inject(OrderService);

  orders = signal<Order[]>([]);
  loading = signal(true);

  get statusBadgeClass(): (status: string) => string {
    return (status) => {
      const map: Record<string, string> = {
        pending: 'badge badge-yellow', confirmed: 'badge badge-blue',
        processing: 'badge badge-blue', shipped: 'badge badge-blue',
        delivered: 'badge badge-green', cancelled: 'badge badge-red',
      };
      return map[status] || 'badge badge-gray';
    };
  }

  async ngOnInit(): Promise<void> {
    try {
      this.orders.set(await this.orderService.getMyOrders());
    } catch { /* leave the list empty */ } finally {
      this.loading.set(false);
    }
  }

  get recentOrders(): Order[] { return this.orders().slice(0, 5); }
  get totalSpent(): number { return this.orders().reduce((s, o) => s + o.total, 0); }
}
