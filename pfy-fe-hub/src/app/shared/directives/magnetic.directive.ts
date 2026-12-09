import { Directive, ElementRef, OnDestroy, OnInit, inject, input } from '@angular/core';
import { gsap } from 'gsap';

/** Makes an element lean towards the pointer when it gets close. Disabled on touch and for reduced motion. */
@Directive({ selector: '[appMagnetic]', standalone: true })
export class MagneticDirective implements OnInit, OnDestroy {
  private el = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  strength = input<number | string>(0.3, { alias: 'appMagnetic' });

  private cleanup?: () => void;

  ngOnInit(): void {
    const fine = window.matchMedia('(hover: hover) and (pointer: fine)').matches;
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (!fine || reduced) return;

    const s = Number(this.strength()) || 0.3; // bare attribute gives '' -> default
    const x = gsap.quickTo(this.el, 'x', { duration: 0.6, ease: 'elastic.out(1, 0.5)' });
    const y = gsap.quickTo(this.el, 'y', { duration: 0.6, ease: 'elastic.out(1, 0.5)' });

    const move = (e: MouseEvent) => {
      const r = this.el.getBoundingClientRect();
      x((e.clientX - (r.left + r.width / 2)) * s);
      y((e.clientY - (r.top + r.height / 2)) * s);
    };
    const leave = () => { x(0); y(0); };

    this.el.addEventListener('mousemove', move);
    this.el.addEventListener('mouseleave', leave);
    this.cleanup = () => {
      this.el.removeEventListener('mousemove', move);
      this.el.removeEventListener('mouseleave', leave);
      gsap.set(this.el, { clearProps: 'x,y' });
    };
  }

  ngOnDestroy(): void {
    this.cleanup?.();
  }
}
