import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../../environments/environment';
import { call } from '../../../core/http/api';

@Component({
  selector: 'app-forgot-password',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="page-enter min-h-screen bg-[#F8F7F4] flex items-center justify-center py-12 px-4">
      <div class="w-full max-w-md">
        <div class="text-center mb-8">
          <h1 class="font-display text-2xl font-extrabold text-[#0F0F0F]">Forgot your <em class="font-accent">password?</em></h1>
          <p class="text-[#6B7280] text-sm mt-1">Enter your email and we will send you a reset link. You can request up to 3 reset emails per day.</p>
        </div>
        <div class="card p-8">
          @if (sent()) {
            <p class="text-sm text-[#0F0F0F]">If an account exists for <b>{{ email() }}</b>, a reset link is on its way. It works for 30 minutes. (Up to 3 reset emails per day.)</p>
            <a routerLink="/auth/login" class="btn btn-secondary w-full mt-6">Back to sign in</a>
          } @else {
            @if (error()) { <div class="bg-red-50 border border-red-200 text-red-700 text-sm rounded-lg px-4 py-3 mb-6">{{ error() }}</div> }
            <form (submit)="submit($event)">
              <label class="input-label" for="fp-email">Email address</label>
              <input id="fp-email" type="email" class="input" placeholder="you@example.com" required autocomplete="email"
                     [value]="email()" (input)="email.set($any($event.target).value)">
              <button class="btn btn-primary w-full mt-5" [disabled]="loading()">{{ loading() ? 'Sending...' : 'Send reset link' }}</button>
            </form>
            <p class="text-center text-sm mt-5"><a routerLink="/auth/login" class="text-[#E84040] font-semibold no-underline">Back to sign in</a></p>
          }
        </div>
      </div>
    </div>
  `,
})
export class ForgotPasswordComponent {
  private http = inject(HttpClient);
  email = signal('');
  loading = signal(false);
  sent = signal(false);
  error = signal('');

  async submit(e: Event): Promise<void> {
    e.preventDefault();
    if (!this.email().trim()) return;
    this.loading.set(true);
    this.error.set('');
    try {
      await call(this.http.post<void>(`${environment.apiUrl}/auth/forgot`, { email: this.email().trim() }));
      this.sent.set(true);
    } catch (err: any) {
      this.error.set(err?.message || 'Could not send the email. Try again.');
    } finally {
      this.loading.set(false);
    }
  }
}
