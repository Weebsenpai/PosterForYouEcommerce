import { Component, HostListener, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { ProductService } from '../../../core/services/product.service';
import { OrderService } from '../../../core/services/order.service';
import { AdminService } from '../../../core/services/admin.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { Order, OrderStatus } from '../../../core/models/order.model';
import { Product } from '../../../core/models/product.model';
import { AdminUser, AdminUserDetail, UserStatus } from '../../../core/models/admin.model';
import { AdminTrafficComponent } from '../admin-traffic/admin-traffic.component';
import { AdminCouponsComponent } from '../admin-coupons/admin-coupons.component';
import { AdminPayoutsComponent } from '../admin-payouts/admin-payouts.component';
import { AdminReportsComponent } from '../admin-reports/admin-reports.component';
import { AdminActivityComponent } from '../admin-activity/admin-activity.component';

type Tab = 'overview' | 'users' | 'products' | 'orders' | 'coupons' | 'traffic' | 'payouts' | 'reports' | 'activity';

@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [CommonModule, DatePipe, AdminTrafficComponent, AdminCouponsComponent, AdminActivityComponent, AdminPayoutsComponent, AdminReportsComponent],
  templateUrl: './admin-dashboard.component.html',
})
export class AdminDashboardComponent implements OnInit, OnDestroy {
  auth = inject(AuthService);
  private productService = inject(ProductService);
  private orderService = inject(OrderService);
  private adminService = inject(AdminService);
  private toast = inject(ToastService);

  tabs: Tab[] = ['overview', 'users', 'products', 'orders', 'coupons', 'traffic', 'payouts', 'reports', 'activity'];
  orders = signal<Order[]>([]);
  products = signal<Product[]>([]);
  activeTab = signal<Tab>('overview');
  loading = signal(true);

  // ---- users tab ----
  readonly usersPageSize = 20;
  users = signal<AdminUser[]>([]);
  usersTotal = signal(0);
  usersPage = signal(1);
  usersLoading = signal(false);
  userSearch = signal('');
  roleFilter = signal('');
  statusFilter = signal('');
  usersLastPage = computed(() => Math.max(1, Math.ceil(this.usersTotal() / this.usersPageSize)));
  private usersLoaded = false;
  private searchTimer?: ReturnType<typeof setTimeout>;

  // ---- one user's detail panel ----
  selectedUserId = signal<string | null>(null);
  detail = signal<AdminUserDetail | null>(null);
  detailLoading = signal(false);
  statusDraft = signal<UserStatus>('active');
  reasonDraft = signal('');
  savingStatus = signal(false);
  isSelf = computed(() => !!this.detail() && this.detail()!.user.id === this.auth.currentUser()?.id);
  statusChanged = computed(() => {
    const d = this.detail();
    return !!d && (this.statusDraft() !== d.user.status
      || (this.statusDraft() !== 'active' && this.reasonDraft().trim() !== (d.user.statusReason ?? '')));
  });

  async ngOnInit(): Promise<void> {
    try {
      const [orders, products] = await Promise.all([
        this.orderService.getAllOrders(),
        this.productService.getAdminProducts(),
      ]);
      this.orders.set(orders);
      this.products.set(products);
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load the admin data', 'error');
    } finally {
      this.loading.set(false);
    }
  }

  ngOnDestroy(): void {
    clearTimeout(this.searchTimer);
  }

  get totalRevenue(): number {
    return this.orders().filter(o => o.status === 'delivered').reduce((s, o) => s + o.total, 0);
  }

  async exportCsv(kind: 'users' | 'orders'): Promise<void> {
    try { await this.adminService.downloadCsv(kind); }
    catch (e: any) { this.toast.show(e?.message || 'Could not export', 'error'); }
  }

  selectTab(tab: string): void {
    this.activeTab.set(tab as Tab);
    if (tab === 'users' && !this.usersLoaded) void this.loadUsers(1);
  }

  // ---------------------------------------------------------------------------------------------- users

  async loadUsers(page = 1): Promise<void> {
    this.usersLoading.set(true);
    try {
      const res = await this.adminService.getUsers({
        role: this.roleFilter() || undefined,
        status: this.statusFilter() || undefined,
        search: this.userSearch().trim() || undefined,
        page,
        limit: this.usersPageSize,
      });
      this.users.set(res.items);
      this.usersTotal.set(res.total);
      this.usersPage.set(res.page);
      this.usersLoaded = true;
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load users', 'error');
    } finally {
      this.usersLoading.set(false);
    }
  }

  onUserSearch(value: string): void {
    this.userSearch.set(value);
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => void this.loadUsers(1), 350);
  }

  onRoleFilter(value: string): void { this.roleFilter.set(value); void this.loadUsers(1); }
  onStatusFilter(value: string): void { this.statusFilter.set(value); void this.loadUsers(1); }
  goToPage(page: number): void { if (page >= 1 && page <= this.usersLastPage()) void this.loadUsers(page); }

  async openUser(user: AdminUser): Promise<void> {
    this.selectedUserId.set(user.id);
    this.detail.set(null);
    this.detailLoading.set(true);
    try {
      const d = await this.adminService.getUser(user.id);
      if (this.selectedUserId() !== user.id) return; // closed or switched while loading
      this.detail.set(d);
      this.statusDraft.set(d.user.status);
      this.reasonDraft.set(d.user.statusReason ?? '');
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load this user', 'error');
      this.selectedUserId.set(null);
    } finally {
      this.detailLoading.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  closeUser(): void {
    this.selectedUserId.set(null);
    this.detail.set(null);
  }

  async saveStatus(): Promise<void> {
    const d = this.detail();
    if (!d || this.savingStatus()) return;
    const status = this.statusDraft();
    const reason = this.reasonDraft().trim();
    if (status === 'blocked' && !reason) {
      this.toast.show('Please give a reason for blocking this account', 'error');
      return;
    }
    this.savingStatus.set(true);
    try {
      const updated = await this.adminService.setUserStatus(d.user.id, status, status === 'active' ? undefined : reason || undefined);
      this.detail.set({ ...d, user: updated });
      this.reasonDraft.set(updated.statusReason ?? '');
      this.users.update(list => list.map(u => (u.id === updated.id ? updated : u)));
      this.toast.show(`${updated.name} is now ${updated.status}`, 'success');
      // a blocked or reinstated seller's posters appear or disappear from the shop, so refresh the product list
      this.productService.getAdminProducts().then(p => this.products.set(p)).catch(() => undefined);
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not change the account status', 'error');
    } finally {
      this.savingStatus.set(false);
    }
  }

  // ---------------------------------------------------------------------------------------- orders/products

  /** The server only allows valid steps (e.g. shipped -> delivered). If it refuses, the dropdown snaps back. */
  async updateOrderStatus(order: Order, select: HTMLSelectElement): Promise<void> {
    const status = select.value as OrderStatus;
    try {
      const updated = await this.orderService.updateOrderStatus(order.id, status);
      this.orders.update(orders => orders.map(o => o.id === order.id ? { ...o, status: updated.status } : o));
      this.toast.show('Order status updated', 'success');
    } catch (e: any) {
      select.value = order.status;
      this.toast.show(e?.message || 'Could not update the order', 'error');
    }
  }

  async deleteProduct(id: string): Promise<void> {
    if (!confirm('Delete this product?')) return;
    try {
      await this.productService.deleteProduct(id);
      this.products.update(ps => ps.filter(p => p.id !== id));
      this.toast.show('Product deleted', 'success');
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not delete the product', 'error');
    }
  }

  badgeClass(status: string): string {
    const map: Record<string, string> = { pending: 'badge badge-yellow', confirmed: 'badge badge-blue', processing: 'badge badge-blue', shipped: 'badge badge-blue', delivered: 'badge badge-green', cancelled: 'badge badge-red' };
    return map[status] || 'badge badge-gray';
  }

  userStatusClass(status: string): string {
    const map: Record<string, string> = { active: 'badge badge-green', inactive: 'badge badge-yellow', blocked: 'badge badge-red' };
    return map[status] || 'badge badge-gray';
  }

  roleClass(role: string): string {
    const map: Record<string, string> = { admin: 'badge badge-red', seller: 'badge badge-blue', buyer: 'badge badge-gray' };
    return map[role] || 'badge badge-gray';
  }
}
