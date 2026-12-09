import { AfterViewInit, Component, ElementRef, OnDestroy, viewChild } from '@angular/core';
import { gsap } from 'gsap';

/**
 * Custom cursor: a precise dot plus a lagging ring.
 *  - over links/buttons the ring grows and fills with the accent colour
 *  - over poster cards it becomes a labelled "View" bubble
 *  - over text fields it steps aside so the normal text caret shows
 *  - pressing shrinks it; leaving the window hides it
 * Only mounted for devices with a real pointer (not touch).
 * Everything is driven by DOM listeners + gsap.quickTo, so it never triggers Angular change detection.
 */
@Component({
  selector: 'app-cursor',
  standalone: true,
  template: `
    <div #ring class="cursor-ring" aria-hidden="true">
      <span class="cursor-fill"><span #label class="cursor-label"></span></span>
    </div>
    <div #dot class="cursor-dot" aria-hidden="true"></div>
  `,
})
export class CursorComponent implements AfterViewInit, OnDestroy {
  private ring = viewChild.required<ElementRef<HTMLElement>>('ring');
  private dot = viewChild.required<ElementRef<HTMLElement>>('dot');
  private label = viewChild.required<ElementRef<HTMLElement>>('label');

  private cleanup: Array<() => void> = [];

  ngAfterViewInit(): void {
    const fine = window.matchMedia('(hover: hover) and (pointer: fine)').matches;
    if (!fine) {
      this.ring().nativeElement.remove();
      this.dot().nativeElement.remove();
      return;
    }

    const ring = this.ring().nativeElement;
    const dot = this.dot().nativeElement;
    const label = this.label().nativeElement;
    const root = document.documentElement;
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    root.classList.add('has-custom-cursor');
    gsap.set([ring, dot], { xPercent: -50, yPercent: -50, x: -100, y: -100 });

    const ringX = gsap.quickTo(ring, 'x', { duration: reduced ? 0 : 0.5, ease: 'power3.out' });
    const ringY = gsap.quickTo(ring, 'y', { duration: reduced ? 0 : 0.5, ease: 'power3.out' });
    const dotX = gsap.quickTo(dot, 'x', { duration: 0.08, ease: 'none' });
    const dotY = gsap.quickTo(dot, 'y', { duration: 0.08, ease: 'none' });

    let shown = false;
    const show = (v: boolean) => {
      if (shown === v) return;
      shown = v;
      root.classList.toggle('cursor-visible', v);
    };

    const setState = (target: Element | null) => {
      const el = target instanceof Element ? target : null;
      const isText = !!el?.closest('input:not([type=button]):not([type=submit]):not([type=checkbox]):not([type=radio]), textarea, [contenteditable=true]');
      const isButton = !!el?.closest('button, [role=button], .btn');
      const isCard = !isButton && !!el?.closest('app-product-card');
      const isLink = !isCard && !!el?.closest('a, label, select, summary, [role=link]');
      const custom = el?.closest<HTMLElement>('[data-cursor]')?.dataset['cursor'];

      root.classList.toggle('cursor-text', isText);
      root.classList.toggle('cursor-link', (isButton || isLink) && !isText && !custom);
      root.classList.toggle('cursor-view', (isCard || !!custom) && !isText);
      const text = custom ?? (isCard ? 'View' : '');
      if (label.textContent !== text) label.textContent = text;
    };

    const onMove = (e: MouseEvent) => {
      show(true);
      ringX(e.clientX);
      ringY(e.clientY);
      dotX(e.clientX);
      dotY(e.clientY);
    };
    const onOver = (e: MouseEvent) => setState(e.target as Element);
    const onDown = () => root.classList.add('cursor-down');
    const onUp = () => root.classList.remove('cursor-down');
    const onLeave = () => show(false);
    const onEnter = () => show(true);

    document.addEventListener('mousemove', onMove, { passive: true });
    document.addEventListener('mouseover', onOver, { passive: true });
    document.addEventListener('mousedown', onDown);
    document.addEventListener('mouseup', onUp);
    document.documentElement.addEventListener('mouseleave', onLeave);
    document.documentElement.addEventListener('mouseenter', onEnter);

    this.cleanup.push(
      () => document.removeEventListener('mousemove', onMove),
      () => document.removeEventListener('mouseover', onOver),
      () => document.removeEventListener('mousedown', onDown),
      () => document.removeEventListener('mouseup', onUp),
      () => document.documentElement.removeEventListener('mouseleave', onLeave),
      () => document.documentElement.removeEventListener('mouseenter', onEnter),
      () => root.classList.remove('has-custom-cursor', 'cursor-visible', 'cursor-text', 'cursor-link', 'cursor-view', 'cursor-down'),
    );
  }

  ngOnDestroy(): void {
    this.cleanup.forEach((fn) => fn());
  }
}
