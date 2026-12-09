import { Injectable, signal, computed, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { environment } from '../../../environments/environment';
import { call } from '../http/api';
import { User, LoginRequest, RegisterRequest, AuthResponse } from '../models/user.model';

const API = `${environment.apiUrl}/auth`;
const JWT_SHAPE = /^[\w-]+\.[\w-]+\.[\w-]+$/;

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);

  private _currentUser = signal<User | null>(null);
  private _token = signal<string | null>(null);

  currentUser = this._currentUser.asReadonly();
  token = this._token.asReadonly();
  isAuthenticated = computed(() => !!this._currentUser());
  isAdmin = computed(() => this._currentUser()?.role === 'admin');
  isSeller = computed(() => this._currentUser()?.role === 'seller');
  isBuyer = computed(() => this._currentUser()?.role === 'buyer');

  constructor() {
    this.restoreSession();
  }

  /** Restores the saved login. Sessions saved by the old mock-data version (fake tokens) are discarded. */
  private restoreSession(): void {
    try {
      const token = localStorage.getItem('pfy_token');
      const user = localStorage.getItem('pfy_user');
      if (token && user && JWT_SHAPE.test(token)) {
        this._token.set(token);
        this._currentUser.set(JSON.parse(user));
      } else {
        this.clearStorage();
      }
    } catch {
      this.clearStorage();
    }
  }

  private clearStorage(): void {
    try {
      localStorage.removeItem('pfy_user');
      localStorage.removeItem('pfy_token');
    } catch { /* storage unavailable */ }
  }

  private startSession(res: AuthResponse): AuthResponse {
    this._currentUser.set(res.user);
    this._token.set(res.token);
    localStorage.setItem('pfy_user', JSON.stringify(res.user));
    localStorage.setItem('pfy_token', res.token);
    return res;
  }

  async login(request: LoginRequest): Promise<AuthResponse> {
    return this.startSession(await call(this.http.post<AuthResponse>(`${API}/login`, request)));
  }

  async register(request: RegisterRequest): Promise<AuthResponse> {
    return this.startSession(await call(this.http.post<AuthResponse>(`${API}/register`, request)));
  }

  logout(): void {
    this._currentUser.set(null);
    this._token.set(null);
    this.clearStorage();
    this.router.navigate(['/']);
  }

  async updateProfile(updates: Partial<Pick<User, 'name' | 'phone' | 'avatar' | 'address'>>): Promise<void> {
    const user = await call(this.http.put<User>(`${API}/me`, updates));
    this._currentUser.set(user);
    localStorage.setItem('pfy_user', JSON.stringify(user));
  }

  getDashboardRoute(): string {
    const role = this._currentUser()?.role;
    if (role === 'admin') return '/admin';
    if (role === 'seller') return '/seller';
    return '/buyer';
  }
}
