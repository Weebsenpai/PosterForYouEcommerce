import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { call } from '../http/api';
import { Review } from '../models/review.model';

const API = environment.apiUrl;

export const MAX_REVIEW_PHOTOS = 3;
const MAX_BYTES = 650_000; // the server accepts up to 700 KB

interface Page<T> { items: T[]; total: number; page: number; limit: number; }

@Injectable({ providedIn: 'root' })
export class ReviewService {
  private http = inject(HttpClient);

  list(productId: string, page = 1): Promise<Page<Review>> {
    return call(this.http.get<Page<Review>>(`${API}/products/${encodeURIComponent(productId)}/reviews`, { params: { page, limit: 10 } }));
  }

  create(productId: string, rating: number, comment: string): Promise<Review> {
    return call(this.http.post<Review>(`${API}/products/${encodeURIComponent(productId)}/reviews`, { rating, comment }));
  }

  remove(reviewId: string): Promise<void> {
    return call(this.http.delete<void>(`${API}/reviews/${encodeURIComponent(reviewId)}`));
  }

  uploadPhoto(reviewId: string, photo: Blob): Promise<{ id: string }> {
    const form = new FormData();
    form.append('file', photo, 'photo.jpg');
    return call(this.http.post<{ id: string }>(`${API}/reviews/${encodeURIComponent(reviewId)}/photos`, form));
  }

  photoUrl(id: string): string {
    return `${API}/review-photos/${encodeURIComponent(id)}`;
  }

  /**
   * Shrinks a phone photo (often 4 MB+) to a JPEG of at most ~650 KB before upload: longest side 1400px,
   * quality lowered until it fits. Throws if the file is not an image the browser can read.
   */
  async compress(file: File): Promise<Blob> {
    if (!file.type.startsWith('image/')) throw new Error('Please choose an image file');
    const bitmap = await createImageBitmap(file);
    try {
      let side = 1400;
      for (let attempt = 0; attempt < 5; attempt++) {
        const scale = Math.min(1, side / Math.max(bitmap.width, bitmap.height));
        const canvas = document.createElement('canvas');
        canvas.width = Math.max(1, Math.round(bitmap.width * scale));
        canvas.height = Math.max(1, Math.round(bitmap.height * scale));
        canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
        for (const q of [0.82, 0.7, 0.55]) {
          const blob = await new Promise<Blob | null>(res => canvas.toBlob(res, 'image/jpeg', q));
          if (blob && blob.size <= MAX_BYTES) return blob;
        }
        side = Math.round(side * 0.7);
      }
      throw new Error('That photo is too large to upload');
    } finally {
      bitmap.close();
    }
  }
}
