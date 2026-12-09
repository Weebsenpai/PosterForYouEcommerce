import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, ActivatedRoute, Router } from '@angular/router';
import { SellerService } from '../../../core/services/seller.service';
import { FormsModule } from '@angular/forms';
import { ProductService } from '../../../core/services/product.service';
import { Product, PosterCategory, ProductFilter } from '../../../core/models/product.model';
import { ProductCardComponent } from '../../../shared/components/product-card/product-card.component';

@Component({
  selector: 'app-product-list',
  standalone: true,
  imports: [CommonModule, FormsModule, ProductCardComponent],
  templateUrl: './product-list.component.html',
})
export class ProductListComponent implements OnInit {
  private productService = inject(ProductService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private sellers = inject(SellerService);
  private searchTimer?: ReturnType<typeof setTimeout>;
  private suggestTimer?: ReturnType<typeof setTimeout>;

  products = signal<Product[]>([]);
  loading = signal(true);
  loadingMore = signal(false);
  private page = 1;
  private readonly pageSize = 24;
  total = signal(0);

  search = signal('');
  selectedCategory = signal<PosterCategory | ''>('');
  selectedSort = signal<string>('newest');
  showFilters = signal(false);
  priceMin = signal('');
  priceMax = signal('');
  suggestions = signal<{ id: string; title: string; category: string; image?: string }[]>([]);

  categories = this.productService.getCategories();
  sortOptions = [
    { value: 'newest', label: 'Newest' },
    { value: 'price-asc', label: 'Price: Low to High' },
    { value: 'price-desc', label: 'Price: High to Low' },
    { value: 'rating', label: 'Top Rated' },
  ];

  async ngOnInit(): Promise<void> {
    this.route.queryParams.subscribe(async params => {
      if (params['category']) this.selectedCategory.set(params['category']);
      await this.loadProducts();
    });
  }

  private currentFilter(page: number): ProductFilter {
    return {
      search: this.search() || undefined,
      category: (this.selectedCategory() as PosterCategory) || undefined,
      sort: this.selectedSort() as any,
      minPrice: this.priceMin() !== '' && Number(this.priceMin()) >= 0 ? Number(this.priceMin()) : undefined,
      maxPrice: this.priceMax() !== '' && Number(this.priceMax()) > 0 ? Number(this.priceMax()) : undefined,
      page,
      limit: this.pageSize,
    };
  }

  /** Loads the first page for the current filters (used on open and whenever a filter changes). */
  async loadProducts(): Promise<void> {
    this.loading.set(true);
    this.page = 1;
    try {
      const result = await this.productService.getProducts(this.currentFilter(1));
      this.products.set(result.products);
      this.total.set(result.total);
    } catch {
      this.products.set([]);
      this.total.set(0);
    } finally {
      this.loading.set(false);
    }
  }

  /** Appends the next page under the posters already on screen. */
  async loadMore(): Promise<void> {
    if (this.loadingMore()) return;
    this.loadingMore.set(true);
    try {
      const result = await this.productService.getProducts(this.currentFilter(this.page + 1));
      this.page += 1;
      const seen = new Set(this.products().map(p => p.id));
      this.products.update(list => [...list, ...result.products.filter(p => !seen.has(p.id))]);
      this.total.set(result.total);
    } catch { /* keep what is already shown; the button stays so the user can retry */ }
    finally {
      this.loadingMore.set(false);
    }
  }

  /** Waits for a pause in typing before searching, and offers a few matching posters as you type. */
  onSearchChange(val: string): void {
    this.search.set(val);
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => void this.loadProducts(), 300);
    clearTimeout(this.suggestTimer);
    if (val.trim().length < 2) { this.suggestions.set([]); return; }
    this.suggestTimer = setTimeout(async () => {
      try {
        const s = await this.sellers.suggest(val.trim());
        if (this.search() === val) this.suggestions.set(s);
      } catch { this.suggestions.set([]); }
    }, 200);
  }

  pickSuggestion(id: string): void {
    this.suggestions.set([]);
    void this.router.navigate(['/products', id]);
  }

  closeSuggestions(): void {
    setTimeout(() => this.suggestions.set([]), 150); // let a click on a suggestion land first
  }

  async applyPrice(): Promise<void> {
    await this.loadProducts();
  }

  get hasFilters(): boolean {
    return !!(this.selectedCategory() || this.priceMin() || this.priceMax() || this.search());
  }

  async onCategoryChange(cat: string): Promise<void> {
    this.selectedCategory.set(cat as PosterCategory | '');
    await this.loadProducts();
  }

  async onSortChange(sort: string): Promise<void> {
    this.selectedSort.set(sort);
    await this.loadProducts();
  }

  clearFilters(): void {
    this.search.set('');
    this.priceMin.set('');
    this.priceMax.set('');
    this.suggestions.set([]);
    this.selectedCategory.set('');
    this.selectedSort.set('newest');
    this.loadProducts();
  }
}
