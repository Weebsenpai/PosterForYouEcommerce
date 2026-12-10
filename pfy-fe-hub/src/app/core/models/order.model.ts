import { Address } from './user.model';

export type OrderStatus =
  | 'pending'
  | 'confirmed'
  | 'processing'
  | 'shipped'
  | 'delivered'
  | 'cancelled'
  | 'refunded';

/** The product as it was when the order was placed (title and price are frozen at purchase time). */
export interface OrderItemProduct {
  id: string;
  title: string;
  price: number;
  images: string[];
  sellerId: string;
}

export interface OrderItem {
  id: string;
  product: OrderItemProduct;
  quantity: number;
  size: string;
}

export interface Order {
  id: string;
  buyerId: string;
  buyerName: string;
  items: OrderItem[];
  shippingAddress: Address;
  status: OrderStatus;
  subtotal: number;
  shipping: number;
  total: number;
  discount: number;
  couponCode?: string;
  paymentMethod: string;
  createdAt: string;
  updatedAt: string;
  trackingNumber?: string;
}

export interface CreateOrderRequest {
  items: { productId: string; quantity: number; size: string }[];
  shippingAddress: Address;
  paymentMethod: string;
  couponCode?: string;
}

/** A coupon a shopper can use right now (from GET /coupons/active). */
export interface Offer {
  code: string;
  kind: "percent" | "flat";
  value: number;
  minOrder: number;
  expiresAt?: string | null;
}

/** Delivery rule: `fee` rupees unless the items come to at least `freeOver`. */
export interface ShippingRule {
  fee: number;
  freeOver: number;
}
