export interface Review {
  id: string;
  productId: string;
  userId: string;
  userName: string;
  rating: number;
  comment: string;
  createdAt: string;
  /** Written by someone whose order for this poster was delivered. */
  verified: boolean;
  /** Photo ids; build the address with ReviewService.photoUrl(). */
  photos: string[];
}
