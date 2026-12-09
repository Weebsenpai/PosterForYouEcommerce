import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { AdminService } from '../../../core/services/admin.service';
import { ToastService } from '../../../core/services/toast.service';
import { PayoutBalance } from '../../../core/models/seller.model';

@Component({
  selector: 'app-admin-payouts',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <section class="card overflow-hidden">
      <div class="p-4 border-b border-[#E5E5E0]">
        <h2 class="font-semibold">Seller payouts</h2>
        <p class="text-xs text-[#6B7280]">Records money you have sent to a seller (by bank transfer or UPI). It never moves money itself.</p>
      </div>
      @if (loading()) {
        <p class="text-center py-10 text-[#6B7280]">Loading...</p>
      } @else if (rows().length === 0) {
        <p class="text-center py-10 text-sm text-[#6B7280]">No seller has delivered sales yet.</p>
      } @else {
        <div class="overflow-x-auto">
          <table class="table">
            <thead><tr><th>Seller</th><th>Delivered sales</th><th>Fee</th><th>Earnings</th><th>Paid</th><th>Owed</th><th>Record a payment</th></tr></thead>
            <tbody>
              @for (r of rows(); track r.sellerId) {
                <tr>
                  <td><p class="font-semibold text-sm">{{ r.sellerName }}</p><p class="text-xs text-[#6B7280]">{{ r.sellerEmail }}</p></td>
                  <td>₹{{ r.earned | number:'1.2-2' }}</td>
                  <td>₹{{ r.commission | number:'1.2-2' }}</td>
                  <td>₹{{ r.net | number:'1.2-2' }}</td>
                  <td>₹{{ r.paid | number:'1.2-2' }}</td>
                  <td class="font-bold">₹{{ r.balance | number:'1.2-2' }}</td>
                  <td>
                    @if (r.balance > 0) {
                      <form (submit)="pay($event, r, amount, note)" class="flex gap-2">
                        <input #amount type="number" min="0.01" step="0.01" [max]="r.balance" class="input" style="width: 100px; padding: 6px 10px" placeholder="Amount" aria-label="Amount" required>
                        <input #note class="input" style="width: 130px; padding: 6px 10px" placeholder="Note (UPI ref)" aria-label="Note" maxlength="200">
                        <button class="btn btn-secondary btn-sm" [disabled]="busy() === r.sellerId">Record</button>
                      </form>
                    } @else { <span class="text-xs text-[#6B7280]">Settled</span> }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </section>
  `,
})
export class AdminPayoutsComponent implements OnInit {
  private admin = inject(AdminService);
  private toast = inject(ToastService);

  rows = signal<PayoutBalance[]>([]);
  loading = signal(true);
  busy = signal('');

  async ngOnInit(): Promise<void> {
    try { this.rows.set(await this.admin.getPayouts()); }
    catch (e: any) { this.toast.show(e?.message || 'Could not load payouts', 'error'); }
    finally { this.loading.set(false); }
  }

  async pay(ev: Event, r: PayoutBalance, amount: HTMLInputElement, note: HTMLInputElement): Promise<void> {
    ev.preventDefault();
    const value = Number(amount.value);
    if (!(value > 0)) return;
    this.busy.set(r.sellerId);
    try {
      const updated = await this.admin.recordPayout(r.sellerId, value, note.value.trim() || undefined);
      this.rows.update(l => l.map(x => (x.sellerId === updated.sellerId ? updated : x)));
      this.toast.show(`Recorded ₹${value.toFixed(2)} for ${r.sellerName}`, 'success');
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not record the payment', 'error');
    } finally {
      this.busy.set('');
    }
  }
}
