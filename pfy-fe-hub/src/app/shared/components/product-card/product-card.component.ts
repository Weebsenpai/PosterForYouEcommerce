import { Component, Input, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Product, PosterSize } from '../../../core/models/product.model';
import { CartService } from '../../../core/services/cart.service';
import { AuthService } from '../../../core/services/auth.service';
import { WishlistService } from '../../../core/services/wishlist.service';

@Component({
  selector: 'app-product-card',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './product-card.component.html',
})
export class ProductCardComponent {
  @Input({ required: true }) product!: Product;
  @Input() showQuickAdd = true;

  cart = inject(CartService);
  auth = inject(AuthService);
  wishlist = inject(WishlistService);

  quickAdding = signal(false);

  quickAdd(event: Event): void {
    event.preventDefault();
    event.stopPropagation();
    if (!this.auth.isAuthenticated()) return;
    const size: PosterSize = this.product.sizes[0] || 'A3';
    this.quickAdding.set(true);
    this.cart.addItem(this.product, size);
    setTimeout(() => this.quickAdding.set(false), 1500);
  }

  toggleWish(event: Event): void {
    event.preventDefault();
    event.stopPropagation();
    void this.wishlist.toggle(this.product.id);
  }

  get starsArray(): boolean[] {
    return Array.from({ length: 5 }, (_, i) => i < Math.round(this.product.rating));
  }
}
