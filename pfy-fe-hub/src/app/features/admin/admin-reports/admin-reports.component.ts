import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AdminService } from '../../../core/services/admin.service';
import { ToastService } from '../../../core/services/toast.service';
import { PosterReport } from '../../../core/models/seller.model';

@Component({
  selector: 'app-admin-reports',
  standalone: true,
  imports: [DatePipe, RouterLink],
  template: `
    <section class="card overflow-hidden">
      <div class="p-4 border-b border-[#E5E5E0] flex items-center justify-between">
        <h2 class="font-semibold">Poster reports</h2>
        <select class="input" style="width: auto" [value]="filter()" (change)="setFilter($any($event.target).value)" aria-label="Status">
          <option value="open">Open</option>
          <option value="resolved">Resolved</option>
          <option value="dismissed">Dismissed</option>
          <option value="">All</option>
        </select>
      </div>
      @if (loading()) {
        <p class="text-center py-10 text-[#6B7280]">Loading...</p>
      } @else if (rows().length === 0) {
        <p class="text-center py-10 text-sm text-[#6B7280]">Nothing to review</p>
      } @else {
        @for (r of rows(); track r.id) {
          <div class="p-4 border-b border-[#E5E5E0] last:border-0">
            <div class="flex flex-wrap items-start justify-between gap-3">
              <div class="min-w-0">
                <a [routerLink]="['/products', r.productId]" class="font-semibold text-sm no-underline text-[#0F0F0F]">{{ r.productTitle }}</a>
                <span class="ml-2" [class]="r.productActive ? 'badge badge-green' : 'badge badge-gray'">{{ r.productActive ? 'On sale' : 'Hidden' }}</span>
                <p class="text-xs text-[#6B7280] mt-1"><b class="capitalize">{{ r.reason }}</b> · reported by {{ r.reporterName }} · {{ r.createdAt | date:'medium' }}</p>
                @if (r.details) { <p class="text-sm mt-2">"{{ r.details }}"</p> }
              </div>
              @if (r.status === 'open') {
                <div class="flex gap-2">
                  <button class="btn btn-secondary btn-sm" (click)="decide(r, 'dismissed', false)">Dismiss</button>
                  <button class="btn btn-secondary btn-sm" (click)="decide(r, 'resolved', false)">Resolve</button>
                  <button class="btn btn-primary btn-sm" (click)="decide(r, 'resolved', true)">Take poster down</button>
                </div>
              } @else {
                <span class="badge badge-gray capitalize">{{ r.status }}</span>
              }
            </div>
          </div>
        }
      }
    </section>
  `,
})
export class AdminReportsComponent implements OnInit {
  private admin = inject(AdminService);
  private toast = inject(ToastService);

  rows = signal<PosterReport[]>([]);
  filter = signal('open');
  loading = signal(true);

  ngOnInit(): void { void this.load(); }
  setFilter(v: string): void { this.filter.set(v); void this.load(); }

  async load(): Promise<void> {
    this.loading.set(true);
    try { this.rows.set((await this.admin.getReports(this.filter())).items); }
    catch (e: any) { this.toast.show(e?.message || 'Could not load reports', 'error'); }
    finally { this.loading.set(false); }
  }

  async decide(r: PosterReport, decision: 'resolved' | 'dismissed', hidePoster: boolean): Promise<void> {
    if (hidePoster && !confirm(`Take "${r.productTitle}" off sale?`)) return;
    try {
      const updated = await this.admin.decideReport(r.id, decision, hidePoster);
      this.rows.update(l => (this.filter() === 'open' ? l.filter(x => x.id !== r.id) : l.map(x => (x.id === r.id ? updated : x))));
      this.toast.show(hidePoster ? 'Poster taken down' : 'Report closed', 'success');
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not update the report', 'error');
    }
  }
}
