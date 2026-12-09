import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../../environments/environment';
import { call } from '../../../core/http/api';
import { ToastService } from '../../../core/services/toast.service';

@Component({
  selector: 'app-reset-password',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="page-enter min-h-screen bg-[#F8F7F4] flex items-center justify-center py-12 px-4">
      <div class="w-full max-w-md">
        <div class="text-center mb-8">
          <h1 class="font-display text-2xl font-extrabold text-[#0F0F0F]">Choose a new <em class="font-accent">password</em></h1>
        </div>
        <div class="card p-8">
          @if (!token) {
            <p class="text-sm">This reset link is incomplete. Please request a new one.</p>
            <a routerLink="/auth/forgot" class="btn btn-primary w-full mt-6">Request a new link</a>
          } @else {
            @if (error()) { <div class="bg-red-50 border border-red-200 text-red-700 text-sm rounded-lg px-4 py-3 mb-6">{{ error() }}</div> }
            <form (submit)="submit($event)" class="space-y-5">
              <div>
                <label class="input-label" for="rp-pw">New password</label>
                <input id="rp-pw" type="password" class="input" minlength="8" required autocomplete="new-password"
                       placeholder="At least 8 characters" [value]="password()" (input)="password.set($any($event.target).value)">
              </div>
              <div>
                <label class="input-label" for="rp-pw2">Repeat password</label>
                <input id="rp-pw2" type="password" class="input" required autocomplete="new-password"
                       [value]="again()" (input)="again.set($any($event.target).value)">
              </div>
              <button class="btn btn-primary w-full" [disabled]="loading()">{{ loading() ? 'Saving...' : 'Save new password' }}</button>
            </form>
          }
        </div>
      </div>
    </div>
  `,
})
export class ResetPasswordComponent {
  private http = inject(HttpClient);
  private router = inject(Router);
  private toast = inject(ToastService);
  token = inject(ActivatedRoute).snapshot.queryParamMap.get('token') ?? '';

  password = signal('');
  again = signal('');
  loading = signal(false);
  error = signal('');

  async submit(e: Event): Promise<void> {
    e.preventDefault();
    if (this.password().length < 8) { this.error.set('Password must be at least 8 characters.'); return; }
    if (this.password() !== this.again()) { this.error.set('The two passwords do not match.'); return; }
    this.loading.set(true);
    this.error.set('');
    try {
      await call(this.http.post<void>(`${environment.apiUrl}/auth/reset`, { token: this.token, newPassword: this.password() }));
      this.toast.show('Password updated. Please sign in.', 'success');
      await this.router.navigate(['/auth/login']);
    } catch (err: any) {
      this.error.set(err?.message || 'Could not reset the password.');
    } finally {
      this.loading.set(false);
    }
  }
}
