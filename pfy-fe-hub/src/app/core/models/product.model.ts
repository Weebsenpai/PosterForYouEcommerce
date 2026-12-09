export type PosterCategory =
  | 'abstract'
  | 'nature'
  | 'city'
  | 'vintage'
  | 'minimalist'
  | 'typography'
  | 'movies'
  | 'music'
  | 'sports'
  | 'anime'
  | 'photography'
  | 'art'
  | 'aesthetic'
  | 'cars'
  | 'games';

export type PosterSize = 'A4' | 'A3' | 'A2' | 'A1' | '24x36' | '18x24' | '12x16';

export interface Product {
  id: string;
  title: string;
  description: string;
  price: number;
  images: string[];
  category: PosterCategory;
  sizes: PosterSize[];
  tags: string[];
  sellerId: string;
  sellerName: string;
  stock: number;
  rating: number;
  reviewCount: number;
  isActive: boolean;
  isFeatured: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ProductFilter {
  category?: PosterCategory;
  minPrice?: number;
  maxPrice?: number;
  search?: string;
  sort?: 'newest' | 'price-asc' | 'price-desc' | 'rating' | 'popular';
  page?: number;
  limit?: number;
}

export interface ProductListResponse {
  products: Product[];
  total: number;
  page: number;
  limit: number;
}

export interface CreateProductRequest {
  title: string;
  description: string;
  price: number;
  category: PosterCategory;
  sizes: PosterSize[];
  tags: string[];
  stock: number;
  images: string[];
}
