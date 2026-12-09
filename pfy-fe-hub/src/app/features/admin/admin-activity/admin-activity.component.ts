import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { AdminService } from '../../../core/services/admin.service';
import { ToastService } from '../../../core/services/toast.service';
import { AuditEntry } from '../../../core/models/admin.model';

const LABELS: Record<string, string> = {
  'user.active': 'Reinstated a user', 'user.inactive': 'Made a user inactive', 'user.blocked': 'Blocked a user',
  'product.featured': 'Featured a poster', 'product.unfeatured': 'Removed a poster from featured',
  'coupon.created': 'Created a coupon', 'coupon.enabled': 'Turned a coupon on', 'coupon.disabled': 'Turned a coupon off',
};

/** Who did what. Written by the server for every admin action; entries can never be edited from here. */
@Component({
  selector: 'app-admin-activity',
  standalone: true,
  imports: [DatePipe],
  template: `
    <section class="card overflow-hidden">
      <div class="p-4 border-b border-[#E5E5E0]"><h2 class="font-semibold">Admin activity ({{ total() }})</h2></div>
      @if (loading() && entries().length === 0) {
        <p class="text-center py-10 text-[#6B7280]">Loading...</p>
      } @else if (entries().length === 0) {
        <p class="text-center py-10 text-sm text-[#6B7280]">No admin actions recorded yet</p>
      } @else {
        <div class="overflow-x-auto">
          <table class="table">
            <thead><tr><th>When</th><th>Admin</th><th>Action</th><th>Target</th><th>Note</th></tr></thead>
            <tbody>
              @for (e of entries(); track e.id) {
                <tr>
                  <td class="text-xs text-[#6B7280] whitespace-nowrap">{{ e.createdAt | date:'medium' }}</td>
                  <td class="text-sm">{{ e.actorName || 'Unknown' }}</td>
                  <td class="text-sm font-semibold">{{ label(e.action) }}</td>
                  <td class="text-sm">{{ e.target || '-' }}</td>
                  <td class="text-xs text-[#6B7280]">{{ e.detail || '' }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        @if (hasMore()) {
          <div class="p-4 text-center border-t border-[#E5E5E0]">
            <button class="btn btn-secondary btn-sm" [disabled]="loading()" (click)="load(page() + 1)">{{ loading() ? 'Loading...' : 'Load older' }}</button>
          </div>
        }
      }
    </section>
  `,
})
export class AdminActivityComponent implements OnInit {
  private admin = inject(AdminService);
  private toast = inject(ToastService);

  entries = signal<AuditEntry[]>([]);
  total = signal(0);
  page = signal(1);
  loading = signal(false);
  hasMore = computed(() => this.entries().length < this.total());

  ngOnInit(): void { void this.load(1); }

  label(action: string): string { return LABELS[action] ?? action; }

  async load(page: number): Promise<void> {
    this.loading.set(true);
    try {
      const res = await this.admin.getAudit(page);
      this.entries.update(l => (page === 1 ? res.items : [...l, ...res.items]));
      this.total.set(res.total);
      this.page.set(res.page);
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load activity', 'error');
    } finally {
      this.loading.set(false);
    }
  }
}
