import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { call } from '../http/api';
import { PayoutBalance, PosterReport } from '../models/seller.model';
import { AdminUser, AdminUserDetail, AdminUserFilter, AuditEntry, Coupon, NewCoupon, Page, Traffic, UserStatus } from '../models/admin.model';

const API = `${environment.apiUrl}/admin`;

@Injectable({ providedIn: 'root' })
export class AdminService {
  private http = inject(HttpClient);

  getUsers(filter: AdminUserFilter = {}): Promise<Page<AdminUser>> {
    let params = new HttpParams();
    if (filter.role) params = params.set('role', filter.role);
    if (filter.status) params = params.set('status', filter.status);
    if (filter.search) params = params.set('search', filter.search);
    if (filter.page) params = params.set('page', filter.page);
    if (filter.limit) params = params.set('limit', filter.limit);
    return call(this.http.get<Page<AdminUser>>(`${API}/users`, { params }));
  }

  getUser(id: string): Promise<AdminUserDetail> {
    return call(this.http.get<AdminUserDetail>(`${API}/users/${encodeURIComponent(id)}`));
  }

  /** The server requires a reason when blocking, and refuses to change your own account. */
  setUserStatus(id: string, status: UserStatus, reason?: string): Promise<AdminUser> {
    return call(this.http.patch<AdminUser>(`${API}/users/${encodeURIComponent(id)}/status`, { status, reason }));
  }

  // ---- payouts, reports, CSV export ----
  getPayouts(): Promise<PayoutBalance[]> {
    return call(this.http.get<PayoutBalance[]>(`${API}/payouts`));
  }

  recordPayout(sellerId: string, amount: number, note?: string): Promise<PayoutBalance> {
    return call(this.http.post<PayoutBalance>(`${API}/payouts`, { sellerId: Number(sellerId), amount, note }));
  }

  getReports(status: string): Promise<Page<PosterReport>> {
    return call(this.http.get<Page<PosterReport>>(`${API}/reports`, { params: status ? { status, limit: 50 } : { limit: 50 } }));
  }

  decideReport(id: string, decision: 'resolved' | 'dismissed', hidePoster: boolean): Promise<PosterReport> {
    return call(this.http.patch<PosterReport>(`${API}/reports/${encodeURIComponent(id)}`, { decision, hidePoster }));
  }

  /** Downloads a CSV through the authenticated client (a plain link would not carry the sign-in token). */
  async downloadCsv(kind: 'users' | 'orders'): Promise<void> {
    const blob = await call(this.http.get(`${API}/export/${kind}.csv`, { responseType: 'blob' }));
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `posterforyou-${kind}-${new Date().toISOString().slice(0, 10)}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  }

  // ---- coupons, traffic, audit log ----
  getCoupons(): Promise<Coupon[]> {
    return call(this.http.get<Coupon[]>(`${API}/coupons`));
  }

  createCoupon(req: NewCoupon): Promise<Coupon> {
    return call(this.http.post<Coupon>(`${API}/coupons`, req));
  }

  setCouponActive(id: string, active: boolean): Promise<Coupon> {
    return call(this.http.patch<Coupon>(`${API}/coupons/${encodeURIComponent(id)}/active`, { active }));
  }

  getTraffic(days = 14): Promise<Traffic> {
    return call(this.http.get<Traffic>(`${API}/traffic`, { params: { days } }));
  }

  getAudit(page = 1): Promise<Page<AuditEntry>> {
    return call(this.http.get<Page<AuditEntry>>(`${API}/audit`, { params: { page, limit: 30 } }));
  }
}
