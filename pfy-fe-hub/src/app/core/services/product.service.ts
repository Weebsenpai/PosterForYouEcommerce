import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { ApiError, call } from '../http/api';
import { Product, ProductFilter, CreateProductRequest, PosterCategory } from '../models/product.model';

const API = environment.apiUrl;

interface Page<T> { items: T[]; total: number; page: number; limit: number; }

@Injectable({ providedIn: 'root' })
export class ProductService {
  private http = inject(HttpClient);

  getProducts(filter?: ProductFilter): Promise<{ products: Product[]; total: number }> {
    let params = new HttpParams();
    if (filter?.category) params = params.set('category', filter.category);
    if (filter?.search) params = params.set('search', filter.search);
    if (filter?.minPrice !== undefined) params = params.set('minPrice', filter.minPrice);
    if (filter?.maxPrice !== undefined) params = params.set('maxPrice', filter.maxPrice);
    if (filter?.sort) params = params.set('sort', filter.sort);
    if (filter?.page) params = params.set('page', filter.page);
    if (filter?.limit) params = params.set('limit', filter.limit);
    return call(this.http.get<{ products: Product[]; total: number }>(`${API}/products`, { params }));
  }

  /** Resolves to null when the product does not exist (or is hidden from the public). */
  async getProductById(id: string): Promise<Product | null> {
    try {
      return await call(this.http.get<Product>(`${API}/products/${encodeURIComponent(id)}`));
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) return null;
      throw e;
    }
  }

  getFeaturedProducts(): Promise<Product[]> {
    return call(this.http.get<Product[]>(`${API}/products/featured`));
  }

  /** The signed-in seller's own products, including inactive ones. */
  async getSellerProducts(): Promise<Product[]> {
    const page = await call(this.http.get<Page<Product>>(`${API}/seller/products`, { params: { limit: 100 } }));
    return page.items;
  }

  /** Admin view: every product, including inactive ones. */
  async getAdminProducts(): Promise<Product[]> {
    const page = await call(this.http.get<Page<Product>>(`${API}/admin/products`, { params: { limit: 100 } }));
    return page.items;
  }

  createProduct(req: CreateProductRequest): Promise<Product> {
    return call(this.http.post<Product>(`${API}/products`, req));
  }

  updateProduct(id: string, updates: Partial<Product>): Promise<Product> {
    return call(this.http.put<Product>(`${API}/products/${encodeURIComponent(id)}`, updates));
  }

  deleteProduct(id: string): Promise<void> {
    return call(this.http.delete<void>(`${API}/products/${encodeURIComponent(id)}`));
  }

  getCategories(): PosterCategory[] {
    return ['abstract', 'nature', 'city', 'vintage', 'minimalist', 'typography', 'movies', 'music', 'sports', 'anime', 'photography', 'art', 'aesthetic', 'cars', 'games'];
  }
}
