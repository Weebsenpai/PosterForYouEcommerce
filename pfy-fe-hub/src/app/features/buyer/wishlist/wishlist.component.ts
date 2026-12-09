import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { WishlistService } from '../../../core/services/wishlist.service';
import { ToastService } from '../../../core/services/toast.service';
import { Product } from '../../../core/models/product.model';
import { ProductCardComponent } from '../../../shared/components/product-card/product-card.component';

@Component({
  selector: 'app-wishlist',
  standalone: true,
  imports: [RouterLink, ProductCardComponent],
  template: `
    <div class="page-enter min-h-screen bg-[#F8F7F4] py-10">
      <div class="container">
        <div class="flex items-center gap-4 mb-8">
          <a routerLink="/buyer" class="btn btn-ghost btn-sm">← Back</a>
          <h1 class="font-display text-3xl font-extrabold text-[#0F0F0F]">Your <em class="font-accent">wishlist</em></h1>
        </div>

        @if (loading()) {
          <div class="products-grid">
            @for (i of [1,2,3,4]; track i) { <div class="skeleton h-80 rounded-xl"></div> }
          </div>
        } @else if (items().length === 0) {
          <div class="card text-center py-20">
            <p class="text-5xl mb-4">♡</p>
            <h2 class="font-display font-bold text-xl mb-2">Nothing saved yet</h2>
            <p class="text-[#6B7280] mb-6">Tap the heart on any poster to keep it here.</p>
            <a routerLink="/products" class="btn btn-primary">Browse posters</a>
          </div>
        } @else {
          <div class="products-grid">
            @for (p of visible(); track p.id) {
              <app-product-card [product]="p" />
            }
          </div>
        }
      </div>
    </div>
  `,
})
export class WishlistComponent implements OnInit {
  private wishlist = inject(WishlistService);
  private toast = inject(ToastService);

  items = signal<Product[]>([]);
  loading = signal(true);

  /** Posters removed with the heart disappear from the page straight away. */
  visible = () => this.items().filter(p => this.wishlist.has(p.id));

  async ngOnInit(): Promise<void> {
    try {
      this.items.set(await this.wishlist.list());
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not load your wishlist', 'error');
    } finally {
      this.loading.set(false);
    }
  }
}
