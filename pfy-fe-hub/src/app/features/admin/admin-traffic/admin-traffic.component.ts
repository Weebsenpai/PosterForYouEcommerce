import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { AdminService } from '../../../core/services/admin.service';
import { ToastService } from '../../../core/services/toast.service';
import { Traffic } from '../../../core/models/admin.model';

interface Bar { x: number; y: number; w: number; h: number; label: string }

/** Page views, visitors and sign-ins over time. Anonymous first-party counters; see AnalyticsService. */
@Component({
  selector: 'app-admin-traffic',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <div class="flex items-center justify-between mb-5">
      <h2 class="font-semibold">Traffic</h2>
      <select class="input" style="width: auto" [value]="days()" (change)="setDays(+$any($event.target).value)" aria-label="Period">
        <option value="7">Last 7 days</option>
        <option value="14">Last 14 days</option>
        <option value="30">Last 30 days</option>
      </select>
    </div>

    @if (loading() && !data()) {
      <p class="text-center py-16 text-[#6B7280]">Loading...</p>
    } @else if (data(); as t) {
      <div class="grid grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
        <div class="stat-card"><p class="font-display text-2xl font-extrabold">{{ t.totals.views | number }}</p><p class="text-xs text-[#6B7280]">Page views</p></div>
        <div class="stat-card"><p class="font-display text-2xl font-extrabold">{{ t.totals.visitors | number }}</p><p class="text-xs text-[#6B7280]">Unique visitors</p></div>
        <div class="stat-card"><p class="font-display text-2xl font-extrabold">{{ t.totals.logins | number }}</p><p class="text-xs text-[#6B7280]">Sign-ins</p></div>
        <div class="stat-card"><p class="font-display text-2xl font-extrabold">{{ t.totals.loggedInUsers | number }}</p><p class="text-xs text-[#6B7280]">People who signed in</p></div>
      </div>

      <div class="grid lg:grid-cols-2 gap-5 mb-5">
        <section class="card p-5">
          <h3 class="font-semibold text-sm mb-1">Page views per day</h3>
          <p class="text-xs text-[#6B7280] mb-3">Busiest day: {{ peak(viewBars()) }}</p>
          <svg viewBox="0 0 600 160" class="w-full" role="img" aria-label="Page views per day">
            <line x1="0" y1="140" x2="600" y2="140" stroke="#E5E5E0"/>
            @for (b of viewBars(); track b.label) {
              <rect [attr.x]="b.x" [attr.y]="b.y" [attr.width]="b.w" [attr.height]="b.h" rx="3" fill="#E84040"><title>{{ b.label }}</title></rect>
            }
          </svg>
          <div class="flex justify-between text-[10px] text-[#6B7280]"><span>{{ t.viewsPerDay[0]?.day }}</span><span>{{ t.viewsPerDay[t.viewsPerDay.length - 1]?.day }}</span></div>
        </section>
        <section class="card p-5">
          <h3 class="font-semibold text-sm mb-1">Sign-ins per day</h3>
          <p class="text-xs text-[#6B7280] mb-3">Busiest day: {{ peak(loginBars()) }}</p>
          <svg viewBox="0 0 600 160" class="w-full" role="img" aria-label="Sign-ins per day">
            <line x1="0" y1="140" x2="600" y2="140" stroke="#E5E5E0"/>
            @for (b of loginBars(); track b.label) {
              <rect [attr.x]="b.x" [attr.y]="b.y" [attr.width]="b.w" [attr.height]="b.h" rx="3" fill="#0F0F0F"><title>{{ b.label }}</title></rect>
            }
          </svg>
          <div class="flex justify-between text-[10px] text-[#6B7280]"><span>{{ t.loginsPerDay[0]?.day }}</span><span>{{ t.loginsPerDay[t.loginsPerDay.length - 1]?.day }}</span></div>
        </section>
      </div>

      <section class="card overflow-hidden">
        <div class="p-4 border-b border-[#E5E5E0]"><h3 class="font-semibold text-sm">Most visited pages</h3></div>
        @if (t.topPages.length === 0) {
          <p class="text-center py-8 text-sm text-[#6B7280]">No page views recorded in this period yet.</p>
        } @else {
          <table class="table">
            <thead><tr><th>Page</th><th>Views</th></tr></thead>
            <tbody>
              @for (p of t.topPages; track p.path) { <tr><td class="font-mono text-xs">{{ p.path }}</td><td>{{ p.views | number }}</td></tr> }
            </tbody>
          </table>
        }
      </section>
    }
  `,
})
export class AdminTrafficComponent implements OnInit {
  private admin = inject(AdminService);
  private toast = inject(ToastService);

  data = signal<Traffic | null>(null);
  days = signal(14);
  loading = signal(false);
  viewBars = signal<Bar[]>([]);
  loginBars = signal<Bar[]>([]);

  ngOnInit(): void { void this.load(); }

  setDays(n: number): void { this.days.set(n); void this.load(); }

  async load(): Promise<void> {
    this.loading.set(true);
    try {
      const t = await this.admin.getTraffic(this.days());
      this.data.set(t);
      this.viewBars.set(this.bars(t.viewsPerDay.map(d => ({ v: d.views, label: `${d.day}: ${d.views} views, ${d.visitors} visitors` }))));
      this.loginBars.set(this.bars(t.loginsPerDay.map(d => ({ v: d.logins, label: `${d.day}: ${d.logins} sign-ins, ${d.users} people` }))));
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load traffic', 'error');
    } finally {
      this.loading.set(false);
    }
  }

  private bars(points: { v: number; label: string }[]): Bar[] {
    const max = Math.max(1, ...points.map(p => p.v));
    const slot = 600 / Math.max(1, points.length);
    const w = Math.max(4, slot * 0.7);
    return points.map((p, i) => {
      const h = p.v === 0 ? 2 : Math.max(3, (p.v / max) * 130);
      return { x: i * slot + (slot - w) / 2, y: 140 - h, w, h, label: p.label };
    });
  }

  peak(bars: Bar[]): string {
    if (!bars.length) return '-';
    return bars.reduce((a, b) => (b.h > a.h ? b : a)).label.split(':')[0];
  }
}
