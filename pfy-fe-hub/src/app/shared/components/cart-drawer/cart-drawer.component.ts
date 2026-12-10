import { Component, effect, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { CartService } from '../../../core/services/cart.service';
import { OrderService } from '../../../core/services/order.service';
import { Offer } from '../../../core/models/order.model';

@Component({
  selector: 'app-cart-drawer',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './cart-drawer.component.html',
})
export class CartDrawerComponent {
  cart = inject(CartService);
  private orders = inject(OrderService);
  offers = this.orders.offers;

  constructor() {
    // Fetch the live coupons each time the drawer is opened, so what is shown is what can be used now.
    effect(() => { if (this.cart.isOpen()) void this.orders.loadOffers(); });
  }

  offerTitle(o: Offer): string { return o.kind === 'percent' ? `${o.value}% off` : `₹${o.value} off`; }
}
