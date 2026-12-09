import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { guestGuard } from './core/guards/guest.guard';
import { roleGuard } from './core/guards/role.guard';

export const routes: Routes = [
  {
    path: '',
    title: 'PosterForYou — Buy & Sell Unique Posters',
    loadComponent: () => import('./features/home/home.component').then(m => m.HomeComponent),
  },
  {
    path: 'products',
    children: [
      {
        path: '',
        title: 'Browse posters — PosterForYou',
        loadComponent: () => import('./features/products/product-list/product-list.component').then(m => m.ProductListComponent),
      },
      {
        path: ':id',
        loadComponent: () => import('./features/products/product-detail/product-detail.component').then(m => m.ProductDetailComponent),
      },
    ]
  },
  {
    path: 'artists/:id',
    title: 'Artist — PosterForYou',
    loadComponent: () => import('./features/artist/artist.component').then(m => m.ArtistComponent),
  },
  {
    path: 'auth',
    canActivate: [guestGuard],
    children: [
      {
        path: 'login',
        title: 'Sign in — PosterForYou',
        loadComponent: () => import('./features/auth/login/login.component').then(m => m.LoginComponent),
      },
      {
        path: 'register',
        title: 'Create account — PosterForYou',
        loadComponent: () => import('./features/auth/register/register.component').then(m => m.RegisterComponent),
      },
      {
        path: 'forgot',
        loadComponent: () => import('./features/auth/forgot-password/forgot-password.component').then(m => m.ForgotPasswordComponent),
      },
      {
        path: 'reset',
        loadComponent: () => import('./features/auth/reset-password/reset-password.component').then(m => m.ResetPasswordComponent),
      },
      { path: '', redirectTo: 'login', pathMatch: 'full' },
    ]
  },
  {
    path: 'checkout',
    title: 'Checkout — PosterForYou',
    canActivate: [authGuard],
    loadComponent: () => import('./features/checkout/checkout.component').then(m => m.CheckoutComponent),
  },
  {
    path: 'buyer',
    canActivate: [roleGuard(['buyer'])],
    children: [
      {
        path: '',
        loadComponent: () => import('./features/buyer/buyer-dashboard/buyer-dashboard.component').then(m => m.BuyerDashboardComponent),
      },
      {
        path: 'orders',
        loadComponent: () => import('./features/buyer/buyer-orders/buyer-orders.component').then(m => m.BuyerOrdersComponent),
      },
      {
        path: 'wishlist',
        loadComponent: () => import('./features/buyer/wishlist/wishlist.component').then(m => m.WishlistComponent),
      },
    ]
  },
  {
    path: 'seller',
    // Admins may sell too: they get the same seller pages as a seller account.
    canActivate: [roleGuard(['seller', 'admin'])],
    children: [
      {
        path: '',
        loadComponent: () => import('./features/seller/seller-dashboard/seller-dashboard.component').then(m => m.SellerDashboardComponent),
      },
      {
        path: 'add-product',
        loadComponent: () => import('./features/seller/add-product/add-product.component').then(m => m.AddProductComponent),
      },
    ]
  },
  {
    path: 'admin',
    canActivate: [roleGuard(['admin'])],
    children: [
      {
        path: '',
        loadComponent: () => import('./features/admin/admin-dashboard/admin-dashboard.component').then(m => m.AdminDashboardComponent),
      },
    ]
  },
  ...(['terms', 'privacy', 'returns', 'shipping', 'faq', 'contact'] as const).map(page => ({
    path: page,
    data: { page },
    title: `${page.charAt(0).toUpperCase() + page.slice(1)} — PosterForYou`,
    loadComponent: () => import('./features/legal/legal.component').then(m => m.LegalComponent),
  })),
  { path: '**', title: 'Page not found — PosterForYou', loadComponent: () => import('./features/not-found/not-found.component').then(m => m.NotFoundComponent) },
];
