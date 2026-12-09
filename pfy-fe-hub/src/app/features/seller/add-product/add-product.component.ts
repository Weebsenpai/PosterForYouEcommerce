import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ProductService } from '../../../core/services/product.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { PosterCategory, PosterSize } from '../../../core/models/product.model';

@Component({
  selector: 'app-add-product',
  standalone: true,
  imports: [CommonModule, RouterLink, FormsModule],
  templateUrl: './add-product.component.html',
})
export class AddProductComponent {
  private productService = inject(ProductService);
  private auth = inject(AuthService);
  private router = inject(Router);
  private toast = inject(ToastService);

  title = signal('');
  description = signal('');
  price = signal(0);
  category = signal<PosterCategory>('abstract');
  stock = signal(10);
  tags = signal('');
  sizes = signal<PosterSize[]>(['A3', 'A2']);
  imageUrl = signal('https://images.unsplash.com/photo-1579547945413-497e1b99dac0?w=600&q=80');
  loading = signal(false);

  categories = this.productService.getCategories();
  allSizes: PosterSize[] = ['A4', 'A3', 'A2', 'A1', '24x36', '18x24', '12x16'];

  toggleSize(size: PosterSize): void {
    const current = this.sizes();
    this.sizes.set(current.includes(size) ? current.filter(s => s !== size) : [...current, size]);
  }

  async onSubmit(): Promise<void> {
    if (!this.title() || !this.description() || this.price() <= 0) {
      this.toast.show('Please fill in all required fields', 'error');
      return;
    }
    this.loading.set(true);
    try {
      await this.productService.createProduct({
        title: this.title(),
        description: this.description(),
        price: this.price(),
        category: this.category(),
        sizes: this.sizes(),
        tags: this.tags().split(',').map(t => t.trim()).filter(Boolean),
        stock: this.stock(),
        images: [this.imageUrl()],
      });
      this.toast.show('Poster listed successfully!', 'success');
      this.router.navigate(['/seller']);
    } catch (e: any) {
      this.toast.show(e?.message || 'Failed to create listing', 'error');
    } finally {
      this.loading.set(false);
    }
  }
}
