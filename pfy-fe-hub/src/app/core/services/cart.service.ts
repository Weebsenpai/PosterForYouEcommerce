import { Injectable, signal, computed, effect, inject, untracked } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';
import { Cart, CartItem } from '../models/cart.model';
import { Product, PosterSize } from '../models/product.model';
import { ToastService } from './toast.service';
import { ShippingRule } from '../models/order.model';

@Injectable({ providedIn: 'root' })
export class CartService {
  private _items = signal<CartItem[]>(this.loadCart());
  private _isOpen = signal(false);

  items = this._items.asReadonly();
  isOpen = this._isOpen.asReadonly();

  itemCount = computed(() => this._items().reduce((acc, i) => acc + i.quantity, 0));
  subtotal = computed(() => this._items().reduce((acc, i) => acc + i.product.price * i.quantity, 0));
  /** Delivery rule from the server (these are only the values shown before it answers; the server decides the real fee). */
  shippingRule = signal<ShippingRule>({ fee: 150, freeOver: 450 });
  shipping = computed(() => {
    if (this._items().length === 0) return 0;
    const r = this.shippingRule();
    return this.subtotal() >= r.freeOver ? 0 : r.fee;
  });
  /** How much more the shopper must add for free delivery (0 when already free or the cart is empty). */
  freeShippingGap = computed(() => this._items().length === 0 ? 0 : Math.max(0, this.shippingRule().freeOver - this.subtotal()));
  total = computed(() => this.subtotal() + this.shipping());

  private http = inject(HttpClient);
  private auth = inject(AuthService);
  private syncTimer?: ReturnType<typeof setTimeout>;

  constructor(private toast: ToastService) {
    this.loadShippingRule();
    // A signed-in buyer's cart is copied to the server (quietly, after they stop clicking) so a forgotten cart can be followed up once.
    effect(() => {
      const items = this._items();
      if (!this.auth.isBuyer()) return;
      untracked(() => this.scheduleSync(items));
    });
  }

  private scheduleSync(items: CartItem[]): void {
    clearTimeout(this.syncTimer);
    this.syncTimer = setTimeout(() => {
      const lines = items.map(i => ({ productId: i.product.id, size: i.size, quantity: Math.min(99, Math.max(1, i.quantity)) })).slice(0, 50);
      this.http.put<void>(`${environment.apiUrl}/cart`, { items: lines }).subscribe({ error: () => undefined });
    }, 1500);
  }

  private loadCart(): CartItem[] {
    try {
      const data = localStorage.getItem('pfy_cart');
      const items: CartItem[] = data ? JSON.parse(data) : [];
      return items.filter(i => /^\d+$/.test(i.product?.id));
    } catch {
      return [];
    }
  }

  private saveCart(): void {
    localStorage.setItem('pfy_cart', JSON.stringify(this._items()));
  }

  addItem(product: Product, size: PosterSize, quantity = 1): void {
    const existing = this._items().find(i => i.product.id === product.id && i.size === size);
    if (existing) {
      this._items.update(items =>
        items.map(i => i.id === existing.id ? { ...i, quantity: i.quantity + quantity } : i)
      );
    } else {
      const newItem: CartItem = {
        id: `cart_${Date.now()}`,
        product,
        quantity,
        size,
      };
      this._items.update(items => [...items, newItem]);
    }
    this.saveCart();
    this.toast.show(`${product.title} added to cart`, 'success');
    this._isOpen.set(true);
  }

  removeItem(itemId: string): void {
    this._items.update(items => items.filter(i => i.id !== itemId));
    this.saveCart();
  }

  updateQuantity(itemId: string, quantity: number): void {
    if (quantity <= 0) { this.removeItem(itemId); return; }
    this._items.update(items => items.map(i => i.id === itemId ? { ...i, quantity } : i));
    this.saveCart();
  }

  /** Reads the delivery rule once. If the server cannot be reached the built-in values stay, and the server still charges the real fee. */
  private loadShippingRule(): void {
    this.http.get<ShippingRule>(`${environment.apiUrl}/shipping`).subscribe({
      next: r => { if (r && r.fee >= 0 && r.freeOver >= 0) this.shippingRule.set(r); },
      error: () => {},
    });
  }

  clearCart(): void {
    this._items.set([]);
    this.saveCart();
  }

  openCart(): void { this._isOpen.set(true); }
  closeCart(): void { this._isOpen.set(false); }
  toggleCart(): void { this._isOpen.update(v => !v); }

  getCart(): Cart {
    return {
      items: this._items(),
      subtotal: this.subtotal(),
      shipping: this.shipping(),
      total: this.total(),
    };
  }
}
