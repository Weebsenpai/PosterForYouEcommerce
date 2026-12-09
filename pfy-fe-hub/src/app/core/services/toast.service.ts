import { Injectable, signal } from '@angular/core';

export type ToastType = 'success' | 'error' | 'info' | 'warning';

export interface Toast {
  id: string;
  message: string;
  type: ToastType;
}

@Injectable({ providedIn: 'root' })
export class ToastService {
  private _toasts = signal<Toast[]>([]);
  toasts = this._toasts.asReadonly();

  show(message: string, type: ToastType = 'info', duration = 3500): void {
    const toast: Toast = { id: `t_${Date.now()}`, message, type };
    this._toasts.update(ts => [...ts, toast]);
    setTimeout(() => this.remove(toast.id), duration);
  }

  remove(id: string): void {
    this._toasts.update(ts => ts.filter(t => t.id !== id));
  }
}
