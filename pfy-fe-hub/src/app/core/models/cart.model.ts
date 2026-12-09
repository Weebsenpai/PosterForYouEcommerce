import { Product, PosterSize } from './product.model';

export interface CartItem {
  id: string;
  product: Product;
  quantity: number;
  size: PosterSize;
}

export interface Cart {
  items: CartItem[];
  subtotal: number;
  shipping: number;
  total: number;
}
