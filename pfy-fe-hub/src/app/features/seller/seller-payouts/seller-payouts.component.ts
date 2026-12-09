import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { SellerService } from '../../../core/services/seller.service';
import { SellerPayouts } from '../../../core/models/seller.model';

/** What the seller has earned, what the platform keeps, what has been paid out and what is still owed. */
@Component({
  selector: 'app-seller-payouts',
  standalone: true,
  imports: [DatePipe, DecimalPipe],
  template: `
    @if (data(); as d) {
      <section class="card p-5 mb-6">
        <h2 class="font-semibold mb-1">Earnings &amp; payouts</h2>
        <p class="text-xs text-[#6B7280] mb-4">Earnings count once an order is delivered. The platform keeps {{ d.summary.commissionPercent }}%.</p>
        <div class="grid grid-cols-2 lg:grid-cols-5 gap-3 mb-4">
          <div class="stat-card"><p class="font-display text-xl font-extrabold">₹{{ d.summary.earned | number:'1.2-2' }}</p><p class="text-xs text-[#6B7280]">Delivered sales</p></div>
          <div class="stat-card"><p class="font-display text-xl font-extrabold">-₹{{ d.summary.commission | number:'1.2-2' }}</p><p class="text-xs text-[#6B7280]">Platform fee</p></div>
          <div class="stat-card"><p class="font-display text-xl font-extrabold">₹{{ d.summary.net | number:'1.2-2' }}</p><p class="text-xs text-[#6B7280]">Your earnings</p></div>
          <div class="stat-card"><p class="font-display text-xl font-extrabold">₹{{ d.summary.paid | number:'1.2-2' }}</p><p class="text-xs text-[#6B7280]">Paid to you</p></div>
          <div class="stat-card" style="border-color: #E84040"><p class="font-display text-xl font-extrabold text-[#E84040]">₹{{ d.summary.balance | number:'1.2-2' }}</p><p class="text-xs text-[#6B7280]">Still owed to you</p></div>
        </div>
        @if (d.history.length > 0) {
          <h3 class="font-semibold text-sm mb-2">Payment history</h3>
          @for (h of d.history; track h.id) {
            <div class="flex items-center justify-between py-2 border-b border-[#E5E5E0] text-sm">
              <span>{{ h.createdAt | date:'mediumDate' }}{{ h.note ? ' · ' + h.note : '' }}</span>
              <b>₹{{ h.amount | number:'1.2-2' }}</b>
            </div>
          }
        }
      </section>
    }
  `,
})
export class SellerPayoutsComponent implements OnInit {
  private sellers = inject(SellerService);
  data = signal<SellerPayouts | null>(null);

  async ngOnInit(): Promise<void> {
    this.data.set(await this.sellers.getPayouts().catch(() => null));
  }
}
