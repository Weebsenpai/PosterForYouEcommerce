import { AfterViewInit, Component, ElementRef, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ProductService } from '../../core/services/product.service';
import { Product } from '../../core/models/product.model';
import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { SplitText } from 'gsap/SplitText';
import { MagneticDirective } from '../../shared/directives/magnetic.directive';
import { ProductCardComponent } from '../../shared/components/product-card/product-card.component';

gsap.registerPlugin(ScrollTrigger, SplitText);

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [CommonModule, RouterLink, ProductCardComponent, MagneticDirective],
  templateUrl: './home.component.html',
})
export class HomeComponent implements OnInit, AfterViewInit, OnDestroy {
  private productService = inject(ProductService);
  private host = inject<ElementRef<HTMLElement>>(ElementRef);

  private ctx?: gsap.Context;
  private destroyed = false;
  private teardown: Array<() => void> = [];
  private readonly reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  featured = signal<Product[]>([]);
  loading = signal(true);

  marqueeWords = ['Abstract', 'Vintage', 'Minimalist', 'Photography', 'City', 'Nature', 'Aesthetic', 'Cars'];

  categories = [
    { name: 'Abstract', slug: 'abstract', color: '#FF6B6B', emoji: '🎨' },
    { name: 'Photography', slug: 'photography', color: '#4ECDC4', emoji: '📷' },
    { name: 'Vintage', slug: 'vintage', color: '#FFE66D', emoji: '🎞️' },
    { name: 'Minimalist', slug: 'minimalist', color: '#A8E6CF', emoji: '◻️' },
    { name: 'City', slug: 'city', color: '#DDA0DD', emoji: '🏙️' },
    { name: 'Nature', slug: 'nature', color: '#98FB98', emoji: '🌿' },
  ];

  async ngOnInit(): Promise<void> {
    const { products } = await this.productService
      .getProducts({ sort: 'newest', limit: 8 })
      .catch(() => ({ products: [] as Product[], total: 0 }));
    if (this.destroyed) return;
    this.featured.set(products.slice(0, 8));
    this.loading.set(false);
    // Wait one tick so Angular has rendered the product cards before we animate them.
    setTimeout(() => this.ctx?.add(() => this.initProductAnimations()), 50);
  }

  ngAfterViewInit(): void {
    if (this.reducedMotion) return;
    this.ctx = gsap.context(() => {
      this.initHeroAnimations();
      this.initSectionAnimations();
      this.initScrollMotion();
    }, this.host.nativeElement);
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.teardown.forEach((fn) => fn());
    this.ctx?.revert(); // kills tweens, ScrollTriggers and SplitText instances
  }

  // ── Hero: headline, copy, stats and poster collage ──────────────────────
  private initHeroAnimations(): void {
    const intro = gsap.timeline({ defaults: { ease: 'power3.out' } });

    intro.from('.hero-badges:first-child', { y: 20, opacity: 0, duration: 0.6 });

    // Headline: split into lines, each word slides up from behind a mask.
    SplitText.create('.hero-title', {
      type: 'lines,words',
      mask: 'lines',
      autoSplit: true, // re-splits if fonts load late or the viewport is resized
      onSplit: (self) =>
        gsap.from(self.words, { yPercent: 115, rotate: 4, duration: 1, stagger: 0.1, ease: 'power4.out', delay: 0.15 }),
    });

    intro
      .from('.hero-subtitle', { y: 30, opacity: 0, duration: 0.8 }, 0.55)
      .from('.hero-cta .btn', { y: 24, opacity: 0, duration: 0.7, stagger: 0.1 }, 0.7)
      .from('.hero-badges:last-child > div, .hero-badges:last-child > .w-px', { y: 20, opacity: 0, duration: 0.6, stagger: 0.08 }, 0.9);

    // Stats count up
    gsap.utils.toArray<HTMLElement>('.stat-num').forEach((el) => {
      const end = parseFloat(el.dataset['count'] ?? '0');
      const decimals = parseInt(el.dataset['decimals'] ?? '0', 10);
      const suffix = el.dataset['suffix'] ?? '';
      const counter = { v: 0 };
      el.textContent = (0).toFixed(decimals) + suffix;
      gsap.to(counter, {
        v: end, duration: 2, delay: 1, ease: 'power2.out',
        onUpdate: () => (el.textContent = counter.v.toFixed(decimals) + suffix),
      });
    });

    // Posters: entrance, then drift at different speeds as the page scrolls.
    const posters: [string, number, number][] = [
      ['.hero-img-1', 0.3, -90],
      ['.hero-img-2', 0.5, -40],
      ['.hero-img-3', 0.4, -140],
    ];
    posters.forEach(([sel, delay, drift]) => {
      gsap.from(sel, { scale: 0.85, yPercent: 20, opacity: 0, duration: 1.1, delay, ease: 'power3.out' });
      gsap.to(sel, {
        y: drift, ease: 'none',
        scrollTrigger: { trigger: document.body, start: 'top top', end: '+=700', scrub: 0.8 },
      });
    });
  }

  // ── Static sections: titles, categories, steps, CTA ─────────────────────
  private initSectionAnimations(): void {
    // Section titles: word-by-word reveal when scrolled into view.
    gsap.utils.toArray<HTMLElement>('.section-title, .cta-title').forEach((el) => {
      SplitText.create(el, {
        type: 'lines,words',
        mask: 'lines',
        autoSplit: true,
        onSplit: (self) =>
          gsap.from(self.words, {
            yPercent: 110, duration: 0.8, stagger: 0.06, ease: 'power3.out',
            scrollTrigger: { trigger: el, start: 'top 88%' },
          }),
      });
    });

    gsap.utils.toArray<HTMLElement>('.section-sub, .cta-text').forEach((el) => {
      gsap.from(el, { y: 20, opacity: 0, duration: 0.7, ease: 'power2.out', scrollTrigger: { trigger: el, start: 'top 90%' } });
    });

    // Category cards pop in from the centre outwards.
    gsap.from('.category-card', {
      scrollTrigger: { trigger: '.categories-section .grid', start: 'top 85%' },
      y: 50, scale: 0.9, opacity: 0, duration: 0.7, ease: 'back.out(1.5)',
      stagger: { each: 0.08, from: 'center' },
    });

    // How it works: cards rise, number badge pops, icon spins in.
    const steps = gsap.timeline({
      scrollTrigger: { trigger: '.steps-section .grid', start: 'top 80%' },
      defaults: { ease: 'power3.out' },
    });
    steps
      .from('.step-card', { y: 60, opacity: 0, duration: 0.8, stagger: 0.18 })
      .from('.step-icon', { scale: 0, rotate: -90, duration: 0.7, stagger: 0.18, ease: 'back.out(2)' }, 0.25)
      .from('.step-num', { scale: 0, duration: 0.5, stagger: 0.18, ease: 'back.out(3)' }, 0.45);

    // CTA: block eases up to full size while scrolling in; button pops last.
    gsap.fromTo('.cta-section-content',
      { scale: 0.92 },
      { scale: 1, ease: 'none', scrollTrigger: { trigger: '.cta-section', start: 'top bottom', end: 'center center', scrub: true } });
    gsap.from('.cta-btn', {
      y: 30, opacity: 0, scale: 0.8, duration: 0.8, ease: 'back.out(1.8)',
      scrollTrigger: { trigger: '.cta-btn', start: 'top 95%' },
    });
  }

  // ── Scroll-driven motion: progress line, hero fade, word band, statement ─
  private initScrollMotion(): void {
    // Thin accent line that fills as you scroll the page.
    gsap.to('.scroll-progress', {
      scaleX: 1, ease: 'none',
      scrollTrigger: { trigger: document.documentElement, start: 'top top', end: 'bottom bottom', scrub: 0.3 },
    });

    // Hero copy drifts up and softens as it leaves the screen.
    gsap.to('.hero-copy', {
      yPercent: -8, opacity: 0.15, ease: 'none',
      scrollTrigger: { trigger: '.hero-copy', start: 'top 20%', end: 'bottom top', scrub: true },
    });

    // Poster images slide a little inside their frames as the mouse moves (desktop only).
    if (window.matchMedia('(hover: hover) and (pointer: fine)').matches) {
      const hero = this.host.nativeElement.querySelector<HTMLElement>('.hero-img-1')?.parentElement;
      const imgs = gsap.utils.toArray<HTMLElement>('.hero-img-1 img, .hero-img-2 img, .hero-img-3 img');
      if (hero && imgs.length) {
        gsap.set(imgs, { scale: 1.14 });
        const depth = [18, 28, 12];
        const movers = imgs.map((img, i) => ({
          x: gsap.quickTo(img, 'x', { duration: 0.8, ease: 'power3.out' }),
          y: gsap.quickTo(img, 'y', { duration: 0.8, ease: 'power3.out' }),
          d: depth[i] ?? 16,
        }));
        const section = hero.closest('section') as HTMLElement;
        const onMove = (e: MouseEvent) => {
          const r = section.getBoundingClientRect();
          const nx = (e.clientX - r.left) / r.width - 0.5;
          const ny = (e.clientY - r.top) / r.height - 0.5;
          movers.forEach((m) => { m.x(-nx * m.d * 2); m.y(-ny * m.d * 2); });
        };
        section.addEventListener('mousemove', onMove);
        this.teardown.push(() => section.removeEventListener('mousemove', onMove));
      }
    }

    // Word band: loops forever; scrolling speeds it up, scrolling up reverses it.
    const track = this.host.nativeElement.querySelector<HTMLElement>('.marquee-track');
    if (track) {
      const loop = gsap.to(track, { xPercent: -50, ease: 'none', duration: 28, repeat: -1 });
      ScrollTrigger.create({
        trigger: '.marquee', start: 'top bottom', end: 'bottom top',
        onUpdate: (self) => {
          const boost = Math.min(Math.abs(self.getVelocity()) / 350, 6);
          loop.timeScale(self.direction * (1 + boost));
          gsap.to(loop, { timeScale: self.direction, duration: 0.8, overwrite: true, delay: 0.05 });
        },
      });
    }

    // Statement: each word fades from faint to full ink as it passes the middle of the screen.
    const statement = this.host.nativeElement.querySelector<HTMLElement>('.statement-text');
    if (statement) {
      SplitText.create(statement, {
        type: 'words',
        autoSplit: true,
        onSplit: (self) =>
          gsap.fromTo(self.words, { opacity: 0.14 }, {
            opacity: 1, ease: 'none', stagger: 0.12,
            scrollTrigger: { trigger: statement, start: 'top 80%', end: 'bottom 45%', scrub: true },
          }),
      });
    }
  }

  // ── Featured posters (rendered after the API call) ──────────────────────
  private initProductAnimations(): void {
    const cards = gsap.utils.toArray<HTMLElement>('.product-card-animate');
    if (!cards.length) return;

    gsap.set(cards, { opacity: 0, y: 60 });

    // Batch = cards entering together (a grid row) animate as one staggered group.
    ScrollTrigger.batch(cards, {
      start: 'top 90%',
      once: true,
      onEnter: (batch) => {
        gsap.to(batch, { opacity: 1, y: 0, duration: 0.9, stagger: 0.1, ease: 'power3.out', overwrite: true });
        // Poster image is unveiled with a clip-path wipe from the bottom.
        const frames = batch.map((c) => c.querySelector<HTMLElement>('[class*="aspect-"]')).filter(Boolean);
        gsap.fromTo(frames,
          { clipPath: 'inset(100% 0% 0% 0%)' },
          { clipPath: 'inset(0% 0% 0% 0%)', duration: 1.1, stagger: 0.1, ease: 'power4.out', clearProps: 'clipPath' });
      },
    });

    ScrollTrigger.refresh(); // list height changed once the skeletons were replaced
  }
}
