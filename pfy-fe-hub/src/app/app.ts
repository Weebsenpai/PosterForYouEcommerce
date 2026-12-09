import { Component, inject } from '@angular/core';
import { AnalyticsService } from './core/services/analytics.service';
import { RouterOutlet } from '@angular/router';
import { NavbarComponent } from './shared/components/navbar/navbar.component';
import { FooterComponent } from './shared/components/footer/footer.component';
import { CartDrawerComponent } from './shared/components/cart-drawer/cart-drawer.component';
import { ToastComponent } from './shared/components/toast/toast.component';
import { CursorComponent } from './shared/components/cursor/cursor.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, NavbarComponent, FooterComponent, CartDrawerComponent, ToastComponent, CursorComponent],
  template: `
    <app-cursor />
    <app-navbar />
    <router-outlet />
    <app-footer />
    <app-cart-drawer />
    <app-toast />
  `,
})
export class App {
  constructor() {
    inject(AnalyticsService).start();
  }
}
