import { Component, HostListener, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../../environments/environment';
import { call } from '../../../core/http/api';
import { MAX_REVIEW_PHOTOS, ReviewService } from '../../../core/services/review.service';
import { Review } from '../../../core/models/review.model';
import { Meta, Title } from '@angular/platform-browser';
import { Subscription } from 'rxjs';
import { SellerService } from '../../../core/services/seller.service';
import { RecentlyViewedService, Seen } from '../../../core/services/recently-viewed.service';
import { CommonModule } from '@angular/common';
import { RouterLink, ActivatedRoute, Router } from '@angular/router';
import { ProductService } from '../../../core/services/product.service';
import { CartService } from '../../../core/services/cart.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { Product, PosterSize } from '../../../core/models/product.model';
import { gsap } from 'gsap';
import { ProductCardComponent } from '../../../shared/components/product-card/product-card.component';

@Component({
  selector: 'app-product-detail',
  standalone: true,
  imports: [CommonModule, RouterLink, ProductCardComponent],
  templateUrl: './product-detail.component.html',
})
export class ProductDetailComponent implements OnInit, OnDestroy {
  private productService = inject(ProductService);
  private cartService = inject(CartService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  auth = inject(AuthService);
  private toast = inject(ToastService);
  private sellers = inject(SellerService);
  private reviewApi = inject(ReviewService);
  private http = inject(HttpClient);
  private recentStore = inject(RecentlyViewedService);
  private titleSvc = inject(Title);
  private meta = inject(Meta);
  private sub?: Subscription;

  product = signal<Product | null>(null);
  protected readonly Math = Math;
  loading = signal(true);
  selectedSize = signal<PosterSize | null>(null);
  quantity = signal(1);
  adding = signal(false);
  related = signal<Product[]>([]);
  recent = signal<Seen[]>([]);
  reportOpen = signal(false);
  reportReason = signal('copyright');
  reportDetails = signal('');
  reporting = signal(false);

  // reviews
  reviews = signal<Review[]>([]);
  reviewTotal = signal(0);
  newRating = signal(5);
  newComment = signal('');
  newPhotos = signal<{ blob: Blob; preview: string }[]>([]);
  postingReview = signal(false);
  lightbox = signal('');
  readonly maxPhotos = MAX_REVIEW_PHOTOS;

  // back-in-stock alert
  alertOn = signal(false);
  alertBusy = signal(false);

  ngOnInit(): void {
    // The same component is reused when you jump from one poster to another, so react to every id change.
    this.sub = this.route.paramMap.subscribe(pm => void this.load(pm.get('id')));
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
    this.clearPhotos();
    this.titleSvc.setTitle('PosterForYou — Buy & Sell Unique Posters');
  }

  private async load(id: string | null): Promise<void> {
    if (!id) { this.router.navigate(['/products']); return; }
    this.loading.set(true);
    this.reportOpen.set(false);
    this.clearPhotos();
    const p = await this.productService.getProductById(id).catch(() => null);
    if (!p) { this.router.navigate(['/products']); return; }
    this.product.set(p);
    this.selectedSize.set(p.sizes[0] || null);
    this.quantity.set(1);
    this.loading.set(false);
    window.scrollTo({ top: 0 });

    // page title + share tags
    this.titleSvc.setTitle(`${p.title} — PosterForYou`);
    const desc = (p.description || '').slice(0, 160);
    this.meta.updateTag({ name: 'description', content: desc });
    this.meta.updateTag({ property: 'og:title', content: p.title });
    this.meta.updateTag({ property: 'og:description', content: desc });
    if (p.images[0]) this.meta.updateTag({ property: 'og:image', content: p.images[0] });

    // "recently viewed" (before adding this one) and "you may also like"
    this.recent.set(this.recentStore.list().filter(x => x.id !== p.id).slice(0, 4));
    this.recentStore.add({ id: p.id, title: p.title, image: p.images[0], price: p.price });
    this.related.set([]);
    this.sellers.related(p).then(r => this.related.set(r)).catch(() => undefined);
    void this.loadReviews(p.id);
    this.alertOn.set(false);
    if (p.stock <= 0 && this.auth.isBuyer()) {
      call(this.http.get<{ subscribed: boolean }>(`${environment.apiUrl}/products/${p.id}/stock-alert`))
        .then(r => this.alertOn.set(r.subscribed)).catch(() => undefined);
    }

    setTimeout(() => {
      gsap.from('.detail-img', { scale: 0.95, opacity: 0, duration: 0.8, ease: 'power3.out' });
      gsap.from('.detail-info', { x: 30, opacity: 0, duration: 0.8, delay: 0.2, ease: 'power3.out' });
    }, 50);
  }

  photoUrl(id: string): string { return this.reviewApi.photoUrl(id); }

  private async loadReviews(productId: string): Promise<void> {
    this.reviews.set([]);
    this.reviewTotal.set(0);
    try {
      const page = await this.reviewApi.list(productId);
      this.reviews.set(page.items);
      this.reviewTotal.set(page.total);
    } catch { /* the page still works without reviews */ }
  }

  async pickPhotos(ev: Event): Promise<void> {
    const input = ev.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    for (const f of files) {
      if (this.newPhotos().length >= MAX_REVIEW_PHOTOS) { this.toast.show(`You can add up to ${MAX_REVIEW_PHOTOS} photos`, 'error'); break; }
      try {
        const blob = await this.reviewApi.compress(f);
        this.newPhotos.update(l => [...l, { blob, preview: URL.createObjectURL(blob) }]);
      } catch (e: any) {
        this.toast.show(e?.message || 'Could not use that photo', 'error');
      }
    }
  }

  removePhoto(i: number): void {
    const p = this.newPhotos()[i];
    if (p) URL.revokeObjectURL(p.preview);
    this.newPhotos.update(l => l.filter((_, idx) => idx !== i));
  }

  private clearPhotos(): void {
    this.newPhotos().forEach(p => URL.revokeObjectURL(p.preview));
    this.newPhotos.set([]);
  }

  async postReview(): Promise<void> {
    const p = this.product();
    const comment = this.newComment().trim();
    if (!p || this.postingReview()) return;
    if (!comment) { this.toast.show('Please write a few words about the poster', 'error'); return; }
    this.postingReview.set(true);
    try {
      const review = await this.reviewApi.create(p.id, this.newRating(), comment);
      let failed = 0;
      for (const ph of this.newPhotos()) {
        try { await this.reviewApi.uploadPhoto(review.id, ph.blob); } catch { failed++; }
      }
      this.toast.show(failed ? 'Review posted, but some photos could not be uploaded' : 'Thanks for your review!', failed ? 'error' : 'success');
      this.newComment.set('');
      this.newRating.set(5);
      this.clearPhotos();
      await this.loadReviews(p.id);
      this.productService.getProductById(p.id).then(fresh => fresh && this.product.set(fresh)).catch(() => undefined);
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not post your review', 'error');
    } finally {
      this.postingReview.set(false);
    }
  }

  canDelete(r: Review): boolean {
    return this.auth.isAdmin() || this.auth.currentUser()?.id === r.userId;
  }

  async deleteReview(r: Review): Promise<void> {
    if (!confirm('Delete this review?')) return;
    try {
      await this.reviewApi.remove(r.id);
      const p = this.product();
      if (p) {
        await this.loadReviews(p.id);
        this.productService.getProductById(p.id).then(fresh => fresh && this.product.set(fresh)).catch(() => undefined);
      }
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not delete the review', 'error');
    }
  }

  async toggleAlert(): Promise<void> {
    const p = this.product();
    if (!p || this.alertBusy()) return;
    if (!this.auth.isAuthenticated()) { this.router.navigate(['/auth/login']); return; }
    this.alertBusy.set(true);
    const url = `${environment.apiUrl}/products/${p.id}/stock-alert`;
    try {
      if (this.alertOn()) {
        await call(this.http.delete<void>(url));
        this.alertOn.set(false);
        this.toast.show('Alert removed', 'success');
      } else {
        await call(this.http.post<void>(url, {}));
        this.alertOn.set(true);
        this.toast.show('We will email you when it is back', 'success');
      }
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not update the alert', 'error');
    } finally {
      this.alertBusy.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  closeLightbox(): void { this.lightbox.set(''); }

  async submitReport(): Promise<void> {
    const p = this.product();
    if (!p || this.reporting()) return;
    this.reporting.set(true);
    try {
      await this.sellers.report(p.id, this.reportReason(), this.reportDetails().trim() || undefined);
      this.toast.show('Thanks, we will take a look', 'success');
      this.reportOpen.set(false);
      this.reportDetails.set('');
    } catch (e: any) {
      this.toast.show(e?.message || 'Could not send the report', 'error');
    } finally {
      this.reporting.set(false);
    }
  }

  addToCart(): void {
    const p = this.product();
    const size = this.selectedSize();
    if (!p || !size) return;
    if (!this.auth.isAuthenticated()) { this.router.navigate(['/auth/login']); return; }
    this.adding.set(true);
    this.cartService.addItem(p, size, this.quantity());
    setTimeout(() => this.adding.set(false), 1500);
  }

  get starsArray(): boolean[] {
    const p = this.product();
    if (!p) return [];
    return Array.from({ length: 5 }, (_, i) => i < Math.round(p.rating));
  }
}
