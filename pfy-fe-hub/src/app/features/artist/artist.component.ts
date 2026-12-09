import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { Title } from '@angular/platform-browser';
import { SellerService } from '../../core/services/seller.service';
import { Artist } from '../../core/models/seller.model';
import { Product } from '../../core/models/product.model';
import { ProductCardComponent } from '../../shared/components/product-card/product-card.component';

@Component({
  selector: 'app-artist',
  standalone: true,
  imports: [RouterLink, DatePipe, ProductCardComponent],
  template: `
    <div class="page-enter bg-[#F8F7F4] py-12 min-h-[70vh]">
      <div class="container">
        @if (loading()) {
          <div class="skeleton h-24 rounded-xl mb-8"></div>
        } @else if (!artist()) {
          <div class="card text-center py-20">
            <h1 class="font-display text-2xl font-extrabold mb-2">Artist not found</h1>
            <a routerLink="/products" class="btn btn-primary mt-4">Browse posters</a>
          </div>
        } @else if (artist(); as a) {
          <header class="flex flex-wrap items-center gap-5 mb-10">
            @if (a.avatar) {
              <img [src]="a.avatar" [alt]="a.name" class="w-20 h-20 rounded-full object-cover">
            } @else {
              <div class="avatar w-20 h-20 text-2xl">{{ a.name[0] }}</div>
            }
            <div>
              <h1 class="font-display font-extrabold" style="font-size: clamp(1.75rem, 4vw, 2.75rem); letter-spacing: -0.03em">{{ a.name }}</h1>
              <p class="text-sm text-[#6B7280]">Independent artist · {{ a.posters }} poster{{ a.posters === 1 ? '' : 's' }} · {{ a.unitsSold }} sold · on PosterForYou since {{ a.memberSince | date:'MMMM y' }}</p>
            </div>
          </header>

          @if (a.products.items.length === 0) {
            <p class="text-[#6B7280]">No posters on sale right now.</p>
          } @else {
            <div class="products-grid">
              @for (p of shown(); track p.id) { <app-product-card [product]="p" /> }
            </div>
            @if (shown().length < a.products.total) {
              <div class="text-center mt-10">
                <button class="btn btn-secondary" [disabled]="more()" (click)="loadMore()">{{ more() ? 'Loading...' : 'Show more' }}</button>
              </div>
            }
          }
        }
      </div>
    </div>
  `,
})
export class ArtistComponent implements OnInit, OnDestroy {
  private route = inject(ActivatedRoute);
  private sellers = inject(SellerService);
  private title = inject(Title);
  private sub?: Subscription;

  artist = signal<Artist | null>(null);
  shown = signal<Product[]>([]);
  loading = signal(true);
  more = signal(false);
  private page = 1;

  ngOnInit(): void {
    this.sub = this.route.paramMap.subscribe(pm => void this.load(pm.get('id') ?? ''));
  }

  ngOnDestroy(): void { this.sub?.unsubscribe(); }

  private async load(id: string): Promise<void> {
    this.loading.set(true);
    this.page = 1;
    try {
      const a = await this.sellers.getArtist(id, 1);
      this.artist.set(a);
      this.shown.set(a.products.items);
      this.title.setTitle(`${a.name} — PosterForYou`);
    } catch {
      this.artist.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async loadMore(): Promise<void> {
    const a = this.artist();
    if (!a) return;
    this.more.set(true);
    try {
      const next = await this.sellers.getArtist(a.id, this.page + 1);
      this.page++;
      const seen = new Set(this.shown().map(p => p.id));
      this.shown.update(l => [...l, ...next.products.items.filter(p => !seen.has(p.id))]);
    } catch { /* keep what is shown */ }
    finally { this.more.set(false); }
  }
}
