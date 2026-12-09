import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, RouterLink, FormsModule],
  templateUrl: './login.component.html',
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  private toast = inject(ToastService);

  email = signal('');
  password = signal('');
  loading = signal(false);
  error = signal('');
  showPassword = signal(false);

  async onSubmit(): Promise<void> {
    if (!this.email() || !this.password()) { this.error.set('Please fill in all fields.'); return; }
    this.loading.set(true);
    this.error.set('');
    try {
      await this.auth.login({ email: this.email(), password: this.password() });
      this.toast.show('Welcome back!', 'success');
      this.router.navigate([this.auth.getDashboardRoute()]);
    } catch (e: any) {
      this.error.set(e.message || 'Login failed');
    } finally {
      this.loading.set(false);
    }
  }
}
