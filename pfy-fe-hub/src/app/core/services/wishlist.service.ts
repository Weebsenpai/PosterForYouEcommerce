import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { call } from '../http/api';
import { Product } from '../models/product.model';
import { AuthService } from './auth.service';
import { ToastService } from './toast.service';

const API = `${environment.apiUrl}/wishlist`;

/** Saved posters for the signed-in buyer. Only the ids are kept in memory; the page fetches full posters on demand. */
@Injectable({ providedIn: 'root' })
export class WishlistService {
  private http = inject(HttpClient);
  private auth = inject(AuthService);
  private toast = inject(ToastService);

  private _ids = signal<ReadonlySet<string>>(new Set());
  count = computed(() => this._ids().size);

  constructor() {
    // Load when a buyer signs in, clear on sign-out.
    effect(() => {
      if (this.auth.isBuyer()) void this.list().catch(() => undefined);
      else this._ids.set(new Set());
    });
  }

  has(id: string): boolean {
    return this._ids().has(id);
  }

  async list(): Promise<Product[]> {
    const items = await call(this.http.get<Product[]>(API));
    this._ids.set(new Set(items.map(p => p.id)));
    return items;
  }

  /** Updates the heart straight away and rolls back if the server refuses. */
  async toggle(id: string): Promise<void> {
    if (!this.auth.isBuyer()) {
      this.toast.show('Sign in with a buyer account to save posters', 'info');
      return;
    }
    const saved = this.has(id);
    this.setLocal(id, !saved);
    try {
      await call(saved ? this.http.delete<void>(`${API}/${encodeURIComponent(id)}`) : this.http.put<void>(`${API}/${encodeURIComponent(id)}`, null));
      if (!saved) this.toast.show('Saved to your wishlist', 'success');
    } catch (e: any) {
      this.setLocal(id, saved);
      this.toast.show(e?.message || 'Could not update your wishlist', 'error');
    }
  }

  private setLocal(id: string, on: boolean): void {
    this._ids.update(s => {
      const next = new Set(s);
      if (on) next.add(id); else next.delete(id);
      return next;
    });
  }
}
