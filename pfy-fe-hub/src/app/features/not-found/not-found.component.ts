import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-not-found',
  standalone: true,
  imports: [RouterLink],
  template: `
    <section class="page-enter min-h-[70vh] flex items-center justify-center text-center px-6">
      <div>
        <p class="font-display font-extrabold text-[#E84040] leading-none" style="font-size: clamp(5rem, 18vw, 11rem)">404</p>
        <h1 class="font-display text-3xl font-extrabold mt-2">This wall is <em class="font-accent">empty</em></h1>
        <p class="text-[#6B7280] mt-3 mb-8">The page you are looking for does not exist or has moved.</p>
        <div class="flex gap-3 justify-center">
          <a routerLink="/" class="btn btn-primary">Go home</a>
          <a routerLink="/products" class="btn btn-secondary">Browse posters</a>
        </div>
      </div>
    </section>
  `,
})
export class NotFoundComponent {}
