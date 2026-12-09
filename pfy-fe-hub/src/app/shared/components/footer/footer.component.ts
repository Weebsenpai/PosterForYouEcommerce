import { AfterViewInit, Component, ElementRef, OnDestroy, inject } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter, Subscription } from 'rxjs';
import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';

gsap.registerPlugin(ScrollTrigger);

@Component({
  selector: 'app-footer',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './footer.component.html',
  styles: [`
    :host { display: block; }
    .footer-link {
      display: inline-block;
      font-size: 0.875rem;
      color: #9ca3af;
      text-decoration: none;
      transition: color 0.2s ease, transform 0.2s ease;
    }
    .footer-link:hover { color: #fff; transform: translateX(4px); }
  `],
})
export class FooterComponent implements AfterViewInit, OnDestroy {
  private host = inject<ElementRef<HTMLElement>>(ElementRef);
  private router = inject(Router);
  private ctx?: gsap.Context;
  private mm?: gsap.MatchMedia;
  private navSub?: Subscription;

  year = new Date().getFullYear();

  ngAfterViewInit(): void {
    const mm = (this.mm = gsap.matchMedia());
    this.ctx = gsap.context(() => {
      mm.add('(prefers-reduced-motion: no-preference)', () => {
        const tl = gsap.timeline({
          scrollTrigger: { trigger: '.site-footer', start: 'top 92%', toggleActions: 'play none none none' },
        });
        tl.from('.footer-line', { scaleX: 0, duration: 1, ease: 'power3.out' })
          .from('.footer-col', { y: 30, opacity: 0, duration: 0.7, stagger: 0.1, ease: 'power3.out' }, '-=0.6')
          .from('.footer-wordmark-text', { yPercent: 60, opacity: 0, duration: 1, ease: 'power3.out' }, '-=0.5')
          .from('.footer-bottom', { opacity: 0, y: 15, duration: 0.6, ease: 'power2.out' }, '-=0.6');
      });
    }, this.host.nativeElement);

    // The footer lives outside <router-outlet>, so page height changes on every navigation.
    this.navSub = this.router.events
      .pipe(filter(e => e instanceof NavigationEnd))
      .subscribe(() => setTimeout(() => ScrollTrigger.refresh(), 150));
  }

  scrollToTop(): void {
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  ngOnDestroy(): void {
    this.navSub?.unsubscribe();
    this.mm?.revert();
    this.ctx?.revert();
  }
}
