import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { environment } from '../../../environments/environment';

/**
 * Sends one anonymous page view per navigation. The visitor id is a random token kept in this browser only:
 * no cookies, no personal data. Failures are ignored so tracking can never break the app.
 */
@Injectable({ providedIn: 'root' })
export class AnalyticsService {
  private http = inject(HttpClient);
  private router = inject(Router);
  private started = false;

  start(): void {
    if (this.started) return;
    this.started = true;
    this.router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe(e => this.track(e.urlAfterRedirects));
  }

  private track(url: string): void {
    // Poster pages are grouped (/products/12 -> /products/:id) so the "top pages" list stays useful.
    const path = ('/' + url.split(/[?#]/)[0].replace(/^\/+/, '')).replace(/^\/products\/[^/]+$/, '/products/:id').slice(0, 200);
    this.http.post(`${environment.apiUrl}/track`, { path, visitor: this.visitorId() }).subscribe({ error: () => undefined });
  }

  private visitorId(): string {
    try {
      let id = localStorage.getItem('pfy_vid');
      if (!id) {
        id = crypto.randomUUID().replace(/-/g, '');
        localStorage.setItem('pfy_vid', id);
      }
      return id;
    } catch {
      return 'anon';
    }
  }
}
