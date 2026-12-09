import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { AdminService } from '../../../core/services/admin.service';
import { ToastService } from '../../../core/services/toast.service';
import { Coupon } from '../../../core/models/admin.model';

@Component({
  selector: 'app-admin-coupons',
  standalone: true,
  imports: [DatePipe],
  template: `
    <section class="card p-5 mb-5">
      <h2 class="font-semibold mb-4">New coupon</h2>
      <form (submit)="create($event)" class="grid sm:grid-cols-2 lg:grid-cols-6 gap-3 items-end">
        <div class="lg:col-span-2">
          <label class="input-label" for="cp-code">Code</label>
          <input id="cp-code" class="input uppercase" maxlength="30" placeholder="WELCOME10" required [value]="code()" (input)="code.set($any($event.target).value)">
        </div>
        <div>
          <label class="input-label" for="cp-kind">Type</label>
          <select id="cp-kind" class="input" [value]="kind()" (change)="kind.set($any($event.target).value)">
            <option value="percent">Percent off</option>
            <option value="flat">Flat amount (₹)</option>
          </select>
        </div>
        <div>
          <label class="input-label" for="cp-val">{{ kind() === 'percent' ? 'Percent (1-90)' : 'Amount (₹)' }}</label>
          <input id="cp-val" type="number" min="1" step="any" class="input" required [value]="value()" (input)="value.set($any($event.target).value)">
        </div>
        <div>
          <label class="input-label" for="cp-min">Minimum order (₹)</label>
          <input id="cp-min" type="number" min="0" class="input" placeholder="0" [value]="minOrder()" (input)="minOrder.set($any($event.target).value)">
        </div>
        <div>
          <label class="input-label" for="cp-max">Max uses</label>
          <input id="cp-max" type="number" min="1" class="input" placeholder="No limit" [value]="maxUses()" (input)="maxUses.set($any($event.target).value)">
        </div>
        <div>
          <label class="input-label" for="cp-exp">Expires</label>
          <input id="cp-exp" type="date" class="input" [value]="expires()" (input)="expires.set($any($event.target).value)">
        </div>
        <div class="lg:col-span-5 flex items-end"><p class="text-xs text-[#6B7280]">Buyers enter the code at checkout. The server works out the discount; it can never exceed the order subtotal.</p></div>
        <button class="btn btn-primary" [disabled]="saving()">{{ saving() ? 'Saving...' : 'Create coupon' }}</button>
      </form>
    </section>

    <section class="card overflow-hidden">
      <div class="p-4 border-b border-[#E5E5E0]"><h2 class="font-semibold">Coupons ({{ coupons().length }})</h2></div>
      @if (loading()) {
        <p class="text-center py-10 text-[#6B7280]">Loading...</p>
      } @else if (coupons().length === 0) {
        <p class="text-center py-10 text-sm text-[#6B7280]">No coupons yet</p>
      } @else {
        <div class="overflow-x-auto">
          <table class="table">
            <thead><tr><th>Code</th><th>Discount</th><th>Minimum</th><th>Used</th><th>Expires</th><th>Status</th><th></th></tr></thead>
            <tbody>
              @for (c of coupons(); track c.id) {
                <tr>
                  <td class="font-mono font-semibold">{{ c.code }}</td>
                  <td>{{ c.kind === 'percent' ? c.value + '%' : '₹' + c.value }}</td>
                  <td>{{ c.minOrder ? '₹' + c.minOrder : '-' }}</td>
                  <td>{{ c.usedCount }}{{ c.maxUses ? ' / ' + c.maxUses : '' }}</td>
                  <td class="text-xs text-[#6B7280]">{{ c.expiresAt ? (c.expiresAt | date:'mediumDate') : 'Never' }}</td>
                  <td><span [class]="c.active ? 'badge badge-green' : 'badge badge-gray'">{{ c.active ? 'Active' : 'Off' }}</span></td>
                  <td><button class="btn btn-secondary btn-sm" (click)="toggle(c)">{{ c.active ? 'Turn off' : 'Turn on' }}</button></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </section>
  `,
})
export class AdminCouponsComponent implements OnInit {
  private admin = inject(AdminService);
  private toast = inject(ToastService);

  coupons = signal<Coupon[]>([]);
  loading = signal(true);
  saving = signal(false);

  code = signal('');
  kind = signal<'percent' | 'flat'>('percent');
  value = signal('');
  minOrder = signal('');
  maxUses = signal('');
  expires = signal('');

  async ngOnInit(): Promise<void> {
    try { this.coupons.set(await this.admin.getCoupons()); }
    catch (e: any) { this.toast.show(e?.message || 'Could not load coupons', 'error'); }
    finally { this.loading.set(false); }
  }

  async create(e: Event): Promise<void> {
    e.preventDefault();
    this.saving.set(true);
    try {
      const c = await this.admin.createCoupon({
        code: this.code().trim(),
        kind: this.kind(),
        value: Number(this.value()),
        minOrder: this.minOrder() ? Number(this.minOrder()) : undefined,
        maxUses: this.maxUses() ? Number(this.maxUses()) : undefined,
        // end of the chosen day, UTC
        expiresAt: this.expires() ? new Date(this.expires() + 'T23:59:59Z').toISOString() : undefined,
      });
      this.coupons.update(l => [c, ...l]);
      this.code.set(''); this.value.set(''); this.minOrder.set(''); this.maxUses.set(''); this.expires.set('');
      this.toast.show(`Coupon ${c.code} created`, 'success');
    } catch (err: any) {
      this.toast.show(err?.message || 'Could not create the coupon', 'error');
    } finally {
      this.saving.set(false);
    }
  }

  async toggle(c: Coupon): Promise<void> {
    try {
      const updated = await this.admin.setCouponActive(c.id, !c.active);
      this.coupons.update(l => l.map(x => (x.id === updated.id ? updated : x)));
    } catch (err: any) {
      this.toast.show(err?.message || 'Could not update the coupon', 'error');
    }
  }
}
