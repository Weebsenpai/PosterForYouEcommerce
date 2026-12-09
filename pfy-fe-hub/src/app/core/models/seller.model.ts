import { Product } from './product.model';

export interface SellerStats {
  days: number;
  revenue: number;
  units: number;
  orders: number;
  perDay: { day: string; revenue: number; units: number }[];
  topProducts: { productId: string; title: string; units: number; revenue: number }[];
  lowStock: { productId: string; title: string; stock: number }[];
}

export interface PayoutBalance {
  sellerId: string;
  sellerName: string;
  sellerEmail: string;
  commissionPercent: number;
  earned: number;
  commission: number;
  net: number;
  paid: number;
  balance: number;
}

export interface SellerPayouts {
  summary: PayoutBalance;
  history: { id: string; amount: number; note?: string; createdAt: string }[];
}

export interface Artist {
  id: string;
  name: string;
  avatar?: string;
  memberSince: string;
  posters: number;
  unitsSold: number;
  products: { items: Product[]; total: number; page: number; limit: number };
}

export interface PosterReport {
  id: string;
  productId: string;
  productTitle: string;
  productActive: boolean;
  reporterName: string;
  reason: string;
  details?: string;
  status: 'open' | 'resolved' | 'dismissed';
  createdAt: string;
}

export interface OrderEvent { status: string; at: string }
