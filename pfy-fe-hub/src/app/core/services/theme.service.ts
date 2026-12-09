import { Injectable, signal } from '@angular/core';

export type Theme = 'light' | 'dark';

/** Light/dark switch. Remembers the choice; the first visit follows the device setting. */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly key = 'pfy_theme';
  theme = signal<Theme>(this.initial());

  constructor() {
    this.apply(this.theme());
  }

  toggle(): void {
    const next: Theme = this.theme() === 'dark' ? 'light' : 'dark';
    this.theme.set(next);
    try { localStorage.setItem(this.key, next); } catch { /* private mode: keep it for this visit only */ }
    this.apply(next);
  }

  private initial(): Theme {
    try {
      const saved = localStorage.getItem(this.key);
      if (saved === 'dark' || saved === 'light') return saved;
    } catch { /* ignore */ }
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }

  private apply(t: Theme): void {
    document.documentElement.classList.toggle('dark', t === 'dark');
  }
}
