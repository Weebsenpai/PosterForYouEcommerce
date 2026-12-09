import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { call } from '../http/api';
import { Artist, OrderEvent, SellerPayouts, SellerStats } from '../models/seller.model';
import { Product } from '../models/product.model';

const API = environment.apiUrl;

@Injectable({ providedIn: 'root' })
export class SellerService {
  private http = inject(HttpClient);

  getStats(days = 30): Promise<SellerStats> {
    return call(this.http.get<SellerStats>(`${API}/seller/stats`, { params: { days } }));
  }

  getPayouts(): Promise<SellerPayouts> {
    return call(this.http.get<SellerPayouts>(`${API}/seller/payouts`));
  }

  getArtist(id: string, page = 1): Promise<Artist> {
    return call(this.http.get<Artist>(`${API}/sellers/${encodeURIComponent(id)}`, { params: { page, limit: 12 } }));
  }

  getOrderEvents(orderId: string): Promise<OrderEvent[]> {
    return call(this.http.get<OrderEvent[]>(`${API}/orders/${encodeURIComponent(orderId)}/events`));
  }

  suggest(q: string): Promise<{ id: string; title: string; category: string; image?: string }[]> {
    return call(this.http.get<{ id: string; title: string; category: string; image?: string }[]>(`${API}/products/suggest`, { params: { q } }));
  }

  report(productId: string, reason: string, details?: string): Promise<void> {
    return call(this.http.post<void>(`${API}/products/${encodeURIComponent(productId)}/report`, { reason, details }));
  }

  /** Other posters in the same category, for "you may also like". */
  async related(p: Product): Promise<Product[]> {
    const res = await call(this.http.get<{ products: Product[] }>(`${API}/products`, { params: { category: p.category, limit: 5, sort: 'popular' } }));
    return res.products.filter(x => x.id !== p.id).slice(0, 4);
  }
}
