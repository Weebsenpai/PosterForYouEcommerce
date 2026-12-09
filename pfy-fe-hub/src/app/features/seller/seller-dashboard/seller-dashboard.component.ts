import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { ProductService } from '../../../core/services/product.service';
import { OrderService } from '../../../core/services/order.service';
import { ToastService } from '../../../core/services/toast.service';
import { Product } from '../../../core/models/product.model';
import { Order } from '../../../core/models/order.model';
import { SellerInsightsComponent } from '../seller-insights/seller-insights.component';
import { SellerPayoutsComponent } from '../seller-payouts/seller-payouts.component';

@Component({
  selector: 'app-seller-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink, SellerInsightsComponent, SellerPayoutsComponent],
  templateUrl: './seller-dashboard.component.html',
})
export class SellerDashboardComponent implements OnInit {
  auth = inject(AuthService);
  private productService = inject(ProductService);
  private orderService = inject(OrderService);
  private toast = inject(ToastService);

  products = signal<Product[]>([]);
  orders = signal<Order[]>([]);
  loading = signal(true);

  async ngOnInit(): Promise<void> {
    try {
      const [products, orders] = await Promise.all([
        this.productService.getSellerProducts(),
        this.orderService.getSellerOrders(),
      ]);
      this.products.set(products);
      this.orders.set(orders);
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load your dashboard', 'error');
    } finally {
      this.loading.set(false);
    }
  }

  /** Money from delivered orders, counting only this seller's items. */
  get totalRevenue(): number {
    return this.orders()
      .filter(o => o.status === 'delivered')
      .reduce((sum, o) => sum + o.items.reduce((s, i) => s + i.product.price * i.quantity, 0), 0);
  }

  async toggleActive(product: Product): Promise<void> {
    try {
      await this.productService.updateProduct(product.id, { isActive: !product.isActive });
      this.products.update(ps => ps.map(p => p.id === product.id ? { ...p, isActive: !p.isActive } : p));
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not update the product', 'error');
    }
  }

  async deleteProduct(id: string): Promise<void> {
    if (!confirm('Delete this product?')) return;
    try {
      await this.productService.deleteProduct(id);
      this.products.update(ps => ps.filter(p => p.id !== id));
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not delete the product', 'error');
    }
  }
}
