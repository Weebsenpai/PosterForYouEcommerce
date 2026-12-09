import { Address, UserRole } from './user.model';
import { Order } from './order.model';
import { Product } from './product.model';

export type UserStatus = 'active' | 'inactive' | 'blocked';

export interface Page<T> {
  items: T[];
  total: number;
  page: number;
  limit: number;
}

/** A user as an admin sees them: account status plus a summary of buying and selling. */
export interface AdminUser {
  id: string;
  name: string;
  email: string;
  role: UserRole;
  phone?: string;
  address?: Address;
  status: UserStatus;
  statusReason?: string;
  statusChangedAt?: string;
  createdAt: string;
  lastLoginAt?: string;
  ordersPlaced: number;
  totalSpent: number;
  productsListed: number;
  unitsSold: number;
  salesRevenue: number;
}

export interface AdminUserDetail {
  user: AdminUser;
  /** Orders this user placed (buyers). */
  ordersPlaced: Page<Order>;
  /** Posters this user lists (sellers). */
  products: Page<Product>;
  /** Orders containing this user's posters, with items trimmed to theirs (sellers). */
  sales: Page<Order>;
}

export interface AdminUserFilter {
  role?: string;
  status?: string;
  search?: string;
  page?: number;
  limit?: number;
}

export interface Coupon {
  id: string;
  code: string;
  kind: 'percent' | 'flat';
  value: number;
  minOrder: number;
  maxUses?: number | null;
  usedCount: number;
  expiresAt?: string | null;
  active: boolean;
  createdAt: string;
}

export interface NewCoupon {
  code: string;
  kind: 'percent' | 'flat';
  value: number;
  minOrder?: number;
  maxUses?: number;
  expiresAt?: string;
}

export interface AuditEntry {
  id: string;
  actorId: string;
  actorName?: string;
  action: string;
  target?: string;
  detail?: string;
  createdAt: string;
}

export interface Traffic {
  days: number;
  totals: { views: number; visitors: number; logins: number; loggedInUsers: number };
  viewsPerDay: { day: string; views: number; visitors: number }[];
  loginsPerDay: { day: string; logins: number; users: number }[];
  topPages: { path: string; views: number }[];
}
