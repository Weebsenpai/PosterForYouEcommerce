import { Injectable } from '@angular/core';

export interface Seen { id: string; title: string; image?: string; price: number }

/** The last few posters this browser looked at. Kept in localStorage only; never sent anywhere. */
@Injectable({ providedIn: 'root' })
export class RecentlyViewedService {
  private readonly key = 'pfy_recent';
  private readonly max = 8;

  list(): Seen[] {
    try {
      const raw = JSON.parse(localStorage.getItem(this.key) ?? '[]');
      return Array.isArray(raw) ? raw.filter(x => x && typeof x.id === 'string').slice(0, this.max) : [];
    } catch {
      return [];
    }
  }

  add(item: Seen): void {
    try {
      const next = [item, ...this.list().filter(x => x.id !== item.id)].slice(0, this.max);
      localStorage.setItem(this.key, JSON.stringify(next));
    } catch { /* storage unavailable: skip */ }
  }
}
