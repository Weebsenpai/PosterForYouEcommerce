import { inject } from '@angular/core';
import { CanActivateFn, Router, ActivatedRouteSnapshot } from '@angular/router';
import { AuthService } from '../services/auth.service';
import { UserRole } from '../models/user.model';

export const roleGuard = (allowedRoles: UserRole[]): CanActivateFn => () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!auth.isAuthenticated()) { router.navigate(['/auth/login']); return false; }
  const role = auth.currentUser()?.role;
  if (role && allowedRoles.includes(role)) return true;
  router.navigate([auth.getDashboardRoute()]);
  return false;
};
