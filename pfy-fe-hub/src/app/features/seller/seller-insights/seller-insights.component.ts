import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { SellerService } from '../../../core/services/seller.service';
import { ToastService } from '../../../core/services/toast.service';
import { SellerStats } from '../../../core/models/seller.model';

interface Bar { x: number; y: number; w: number; h: number; label: string }

/** Sales chart, best sellers and low-stock warnings for the signed-in seller. */
@Component({
  selector: 'app-seller-insights',
  standalone: true,
  imports: [DecimalPipe, RouterLink],
  template: `
    <section class="card p-5 mb-6">
      <div class="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div>
          <h2 class="font-semibold">Sales</h2>
          @if (stats(); as s) {
            <p class="text-xs text-[#6B7280]">₹{{ s.revenue | number:'1.0-2' }} from {{ s.units }} poster{{ s.units === 1 ? '' : 's' }} in {{ s.orders }} order{{ s.orders === 1 ? '' : 's' }}</p>
          }
        </div>
        <select class="input" style="width: auto" [value]="days()" (change)="setDays(+$any($event.target).value)" aria-label="Period">
          <option value="7">Last 7 days</option>
          <option value="30">Last 30 days</option>
          <option value="90">Last 90 days</option>
        </select>
      </div>

      @if (loading() && !stats()) {
        <div class="skeleton h-40 rounded-lg"></div>
      } @else if (stats(); as s) {
        <svg viewBox="0 0 600 160" class="w-full" role="img" aria-label="Revenue per day">
          <line x1="0" y1="140" x2="600" y2="140" stroke="#E5E5E0"/>
          @for (b of bars(); track b.label) {
            <rect [attr.x]="b.x" [attr.y]="b.y" [attr.width]="b.w" [attr.height]="b.h" rx="3" fill="#E84040"><title>{{ b.label }}</title></rect>
          }
        </svg>
        <div class="flex justify-between text-[10px] text-[#6B7280] mb-6"><span>{{ s.perDay[0]?.day }}</span><span>{{ s.perDay[s.perDay.length - 1]?.day }}</span></div>

        <div class="grid md:grid-cols-2 gap-6">
          <div>
            <h3 class="font-semibold text-sm mb-2">Best sellers</h3>
            @if (s.topProducts.length === 0) {
              <p class="text-sm text-[#6B7280]">No sales in this period yet.</p>
            }
            @for (t of s.topProducts; track t.productId) {
              <a [routerLink]="['/products', t.productId]" class="flex items-center justify-between py-2 border-b border-[#E5E5E0] no-underline text-[#0F0F0F] text-sm">
                <span class="truncate pr-3">{{ t.title }}</span>
                <span class="text-[#6B7280] whitespace-nowrap">{{ t.units }} sold · ₹{{ t.revenue | number:'1.0-2' }}</span>
              </a>
            }
          </div>
          <div>
            <h3 class="font-semibold text-sm mb-2">Running low</h3>
            @if (s.lowStock.length === 0) {
              <p class="text-sm text-[#6B7280]">All your active posters have plenty of stock.</p>
            }
            @for (l of s.lowStock; track l.productId) {
              <a [routerLink]="['/products', l.productId]" class="flex items-center justify-between py-2 border-b border-[#E5E5E0] no-underline text-[#0F0F0F] text-sm">
                <span class="truncate pr-3">{{ l.title }}</span>
                <span [class]="l.stock === 0 ? 'badge badge-red' : 'badge badge-yellow'">{{ l.stock === 0 ? 'Sold out' : l.stock + ' left' }}</span>
              </a>
            }
          </div>
        </div>
      }
    </section>
  `,
})
export class SellerInsightsComponent implements OnInit {
  private sellers = inject(SellerService);
  private toast = inject(ToastService);

  stats = signal<SellerStats | null>(null);
  bars = signal<Bar[]>([]);
  days = signal(30);
  loading = signal(false);

  ngOnInit(): void { void this.load(); }

  setDays(n: number): void { this.days.set(n); void this.load(); }

  private async load(): Promise<void> {
    this.loading.set(true);
    try {
      const s = await this.sellers.getStats(this.days());
      this.stats.set(s);
      const max = Math.max(1, ...s.perDay.map(d => d.revenue));
      const slot = 600 / Math.max(1, s.perDay.length);
      const w = Math.max(3, slot * 0.7);
      this.bars.set(s.perDay.map((d, i) => {
        const h = d.revenue === 0 ? 2 : Math.max(3, (d.revenue / max) * 130);
        return { x: i * slot + (slot - w) / 2, y: 140 - h, w, h, label: `${d.day}: ₹${d.revenue.toFixed(2)} (${d.units} sold)` };
      }));
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load your sales', 'error');
    } finally {
      this.loading.set(false);
    }
  }
}
