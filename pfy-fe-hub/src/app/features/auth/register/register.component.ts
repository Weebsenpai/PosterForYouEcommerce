import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, Router, ActivatedRoute } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { UserRole } from '../../../core/models/user.model';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [CommonModule, RouterLink, FormsModule],
  templateUrl: './register.component.html',
})
export class RegisterComponent implements OnInit {
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private toast = inject(ToastService);

  name = signal('');
  email = signal('');
  password = signal('');
  role = signal<UserRole>('buyer');
  loading = signal(false);
  error = signal('');
  showPassword = signal(false);

  ngOnInit(): void {
    const r = this.route.snapshot.queryParamMap.get('role') as UserRole;
    if (r && ['buyer', 'seller'].includes(r)) this.role.set(r);
  }

  async onSubmit(): Promise<void> {
    if (!this.name() || !this.email() || !this.password()) { this.error.set('Please fill in all fields.'); return; }
    if (this.password().length < 8) { this.error.set('Password must be at least 8 characters.'); return; }
    this.loading.set(true);
    this.error.set('');
    try {
      await this.auth.register({ name: this.name(), email: this.email(), password: this.password(), role: this.role() });
      this.toast.show('Account created! Welcome to PosterForYou!', 'success');
      this.router.navigate([this.auth.getDashboardRoute()]);
    } catch (e: any) {
      this.error.set(e.message || 'Registration failed');
    } finally {
      this.loading.set(false);
    }
  }
}
