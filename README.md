# PosterForYou

An online marketplace where independent artists sell posters and anyone can buy them.

- **Buyers** browse, search, wishlist, check out with Razorpay, track orders, download invoices and leave reviews with photos.
- **Sellers** list posters, ship orders, see sales insights and what they are owed.
- **Admins** run the shop: users, products, orders, coupons, payouts, reports, traffic and an audit log.

| Part | Folder | Stack |
|---|---|---|
| Web app | [`pfy-fe-hub`](pfy-fe-hub) | Angular 22, Tailwind CSS 4, GSAP |
| API | [`pfy-be-hub`](pfy-be-hub) | Spring Boot 3.5, Java 17, JdbcClient, Flyway |
| Database | | H2 for local development, PostgreSQL (Supabase) for production |

The backend README ([`pfy-be-hub/README.md`](pfy-be-hub/README.md)) has the full endpoint list.

---

## Contents

1. [What the project offers](#what-the-project-offers)
2. [How it fits together](#how-it-fits-together)
3. [Quick start (about 5 minutes, no accounts needed)](#quick-start)
4. [Configuration reference](#configuration-reference)
5. [Setting up the outside services](#setting-up-the-outside-services)
6. [Running with Docker](#running-with-docker)
7. [Before you go live: what to change](#before-you-go-live-what-to-change)
8. [Tests and CI](#tests-and-ci)
9. [Project layout](#project-layout)
10. [Troubleshooting](#troubleshooting)
11. [Known gaps](#known-gaps)

---

## What the project offers

### For buyers
- Browse by category, search with type-ahead suggestions, filter by price, sort by newest, price, rating or popularity.
- Poster pages with sizes, ratings, related posters, a recently viewed strip and a link to the artist's page.
- Wishlist, cart (kept in the browser, and copied to the server for signed-in buyers), coupon codes.
- Checkout with **Razorpay** (the methods your Razorpay account has enabled, such as UPI, cards and net banking). Unpaid orders are cancelled after 30 minutes and the stock is released.
- Order tracking with a status timeline, order cancelling, and a **PDF invoice** download for paid orders.
- **Reviews** with up to 3 photos and a *Verified purchase* label. Only buyers with a delivered order can review.
- **Back-in-stock alerts**: ask to be emailed when a sold-out poster returns.
- Forgot and reset password, report a poster, dark mode.

### For sellers
- Add, edit and remove posters, with stock and sizes.
- Order list with status updates (processing, shipped with a tracking number, delivered).
- Insights: sales per day, best sellers, low-stock warnings.
- Payouts page: earned, platform commission, paid so far, still owed.
- A daily email listing posters that are nearly or fully out of stock.

### For admins
- Users: search, block, make inactive or reinstate (with a reason), and see what each user did.
- Products (feature or hide), orders, coupons, traffic charts, seller payouts, poster reports.
- Audit log of admin actions and CSV export of users and orders.

### Emails the system sends
Welcome, password reset and changed, order confirmed (buyer receipt plus a "ship this" note to each seller), shipped, delivered, cancelled, refunded, unpaid order expired, seller payout, account blocked or reinstated, poster taken down, new report (to admins), payment-after-cancel alert (to admins), cart reminder (one per cart, with unsubscribe), back in stock, low-stock digest.

### Built-in protection
Passwords hashed with BCrypt, JWT login, role checks on every endpoint, rate limiting, server-side price and stock checks (the browser never decides what you pay), Razorpay payment signatures verified, uploaded photo types checked from file bytes, signed unsubscribe links, and database row-level security on Supabase.

---

## How it fits together

```
 Browser ──►  Angular app (pfy-fe-hub)  ──/api──►  Spring Boot API (pfy-be-hub)  ──►  PostgreSQL / H2
                  │                                      │
                  └─ Razorpay checkout popup             ├─► Razorpay (create order, verify, webhook)
                                                         └─► Mailtrap (test) / Resend (live) for email
```

- In development the app runs on **http://localhost:4200** and calls the API on **http://localhost:8080/api**.
- In production, a web server (nginx) serves the app and forwards `/api` to the backend, so both live on one address.

---

## Quick start

This runs everything on your machine with an in-memory-style local database and **no accounts or keys**. Payments are simulated and emails are only printed in the backend log.

### 1. Install

| Tool | Version | Check |
|---|---|---|
| JDK | 17 or newer | `java -version` |
| Maven | 3.9 or newer | `mvn -version` |
| Node.js | 22 or newer (comes with npm) | `node -v` |

### 2. Start the backend

```bash
cd pfy-be-hub
mvn spring-boot:run
```

It starts on http://localhost:8080. The first start creates a local database in `pfy-be-hub/data/` and fills it with 12 demo posters and 3 demo accounts. Delete the `data` folder to reset.

> **Do not create a `.env` file for this quick start.** The `.env.example` template switches the backend to the production profile (Supabase database, no demo data). See [Using a real database](#using-a-real-database-supabase).

### 3. Start the web app

In a second terminal:

```bash
cd pfy-fe-hub
npm ci
npm start
```

Open **http://localhost:4200**.

### 4. Sign in with a demo account

| Role | Email | Password |
|---|---|---|
| Admin | `admin@pfy.com` | `password123` |
| Seller | `seller@pfy.com` | `password123` |
| Buyer | `buyer@pfy.com` | `password123` |

Demo accounts exist only when demo seeding is on (the default for the local database). They are never created in production.

### 5. Try a full order

1. Sign in as the buyer, add a poster to the cart and check out. The pretend **Card** option confirms the order at once.
2. Sign in as the seller, open the dashboard, and move the order to *processing*, *shipped*, *delivered*.
3. As the buyer, download the invoice and write a review with a photo.

### Using a real database (Supabase)

1. Create a project at https://supabase.com.
2. In **Connect**, copy the **Session pooler** details (port **5432**, not 6543).
3. In `pfy-be-hub`, copy `.env.example` to `.env` and fill in at least the database lines and a JWT secret (see the [reference](#configuration-reference)).
4. Start the backend. The app creates its own schema (`pfy`) and tables, and locks the tables away from Supabase's public Data API.

Create the first admin with `PFY_ADMIN_EMAIL` and `PFY_ADMIN_PASSWORD`; it is created on startup only if no admin exists.

To import the 92 posters from the old project, open `pfy-be-hub/db-import/import-posters.sql` in the Supabase SQL editor, change the seller email at the top to a seller account you registered, and run it.

---

## Configuration reference

The backend reads settings from environment variables. For local work put them in `pfy-be-hub/.env` (copy `.env.example`). The file is git-ignored; **never commit it**. Real environment variables override the file, so on a hosting platform set them there instead.

Inside a `.env` file the profile line must be written as `spring.profiles.active=prod`.

### Required for production

| Variable | What to put |
|---|---|
| `spring.profiles.active` | `prod` (Supabase database, demo accounts off, fake payments off) |
| `PFY_DB_URL` | `jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require` |
| `PFY_DB_USER` | `postgres.<your-project-ref>` |
| `PFY_DB_PASSWORD` | The **database** password (Project Settings, Database) |
| `PFY_JWT_SECRET` | At least 32 random characters. Generate with `openssl rand -base64 48`. Without it everyone is logged out on each restart |
| `PFY_CORS_ORIGINS` | Your site address, e.g. `https://www.example.com`. Comma-separate several. No trailing slash |
| `PFY_FRONTEND_URL` | Same site address. Used in password-reset and email links |
| `PFY_ADMIN_EMAIL`, `PFY_ADMIN_PASSWORD` | First admin account (password at least 8 characters) |

### Payments (Razorpay)

| Variable | What to put |
|---|---|
| `PFY_RAZORPAY_KEY_ID` | Key ID. Starts with `rzp_test_` for testing |
| `PFY_RAZORPAY_KEY_SECRET` | Key secret |
| `PFY_RAZORPAY_WEBHOOK_SECRET` | The secret you type when creating the webhook |

With both keys set, checkout uses Razorpay. With them empty, local development uses the pretend payment. In the production profile, pretend payments are off.

### Email

The provider is picked automatically: Mailtrap if its token is set, otherwise Resend if its key is set, otherwise emails are only written to the backend log. Force one with `PFY_MAIL_PROVIDER` set to `mailtrap`, `resend` or `log`.

| Variable | What to put |
|---|---|
| `MAILTRAP_EMAIL_TOKEN` | API token with **Admin** access on your **Sandbox** (testing) |
| `MAILTRAP_INBOX_ID` | The number in the sandbox URL: `mailtrap.io/inboxes/<ID>/messages` |
| `RESEND_EMAIL_API_KEY` | Resend API key (live email) |
| `PFY_MAIL_FROM` | Sender, e.g. `PosterForYou <orders@yourdomain.com>`. Must use a domain verified in Resend |
| `PFY_API_URL` | Public address of the API. Used in the unsubscribe link in cart-reminder emails |

### Optional tuning

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `8080` | Backend port |
| `APP_COMMISSION_PERCENT` | `10` | Share of each delivered sale the platform keeps |
| `APP_CART_REMINDER_HOURS` | `24` | Hours a cart sits idle before its one reminder email |
| `PFY_TRUST_PROXY` | `false` | Set `true` only behind a proxy you control, so the real client IP is read |
| `PFY_RATE_LIMIT` | `true` | Set `false` to switch rate limiting off (load tests) |
| `PFY_SEED` | `true` locally | Demo accounts and posters. Always off in production |
| `PFY_DB_POOL` | `20` local, `10` prod | Database connections |
| `PFY_DB_SCHEMA` | `pfy` | Postgres schema for the app's tables |

### Settings that live in files

| Setting | File | Default |
|---|---|---|
| Delivery fee, and the order value above which delivery is free | `pfy-be-hub/src/main/resources/application.yml` (`app.shipping.fee`, `app.shipping.free-over`; env `APP_SHIPPING_FEE`, `APP_FREE_SHIPPING_OVER`) | ₹150, free from ₹450 |
| Max quantity per cart line | `application.yml` (`app.max-quantity-per-line`) | 20 |
| Login lifetime | `application.yml` (`app.jwt.ttl-hours`) | 24 hours |
| Rate-limit buckets | `application.yml` (`app.rate-limit`) | see file |
| API address for the web app | `pfy-fe-hub/src/environments/environment.ts` (dev) and `environment.prod.ts` (live) | `http://localhost:8080/api` / `/api` |

The backend decides the fee (judged on the item total before any coupon) and the web app reads the rule from `GET /api/shipping`, so there is one place to change it.

---

## Setting up the outside services

### Razorpay (payments)

1. Sign up at https://dashboard.razorpay.com and stay in **Test mode**.
2. **Account & Settings, API Keys, Generate Test Key.** Put the key ID and secret in `.env`. If it asks for an IP allow-list, skip it for testing.
3. Test checkout works without KYC. Use Razorpay's test card or UPI details from their docs.
4. **Webhook (optional but recommended)**: it confirms an order even if the buyer closes the tab right after paying. It needs a public address, so use your live domain, or a tunnel such as ngrok while testing.
   - URL: `https://YOUR-DOMAIN/api/payments/webhook`
   - Events: `payment.captured` and `order.paid`
   - Secret: any text you choose; put the same text in `PFY_RAZORPAY_WEBHOOK_SECRET`.

Money from sales lands in **your** Razorpay account. The app tracks what each seller is owed (sales minus commission); you pay sellers yourself and record it on the admin Payouts page.

### Mailtrap (test email)

Mailtrap catches every email in a web inbox, so nothing reaches real people while you build.

1. Sign up at https://mailtrap.io. Under **Email Testing**, use the default **Sandbox**.
2. **Settings, API Tokens, Add Token.** Under *Sandbox*, tick **Admin** for your sandbox. Copy the token (it is shown once).
3. Open the sandbox in Mailtrap and copy the number from the address bar into `MAILTRAP_INBOX_ID`.
4. Restart the backend and trigger an email (register, order, forgot password). It appears in the sandbox within seconds.

The free sandbox allows about one email per second. The app spaces its sends to stay under that.

### Resend (live email)

1. Sign up at https://resend.com and create an API key.
2. **Add and verify your domain** (DNS records). Without a verified domain, Resend only delivers to your own address.
3. Set `RESEND_EMAIL_API_KEY` and `PFY_MAIL_FROM` (using your domain). Remove the Mailtrap token so Resend is used, or set `PFY_MAIL_PROVIDER=resend`.

### Supabase (database)

See [Using a real database](#using-a-real-database-supabase). Use the **Session pooler** on port 5432; the 6543 transaction mode breaks database migrations.

---

## Running with Docker

```bash
# 1. create pfy-be-hub/.env from .env.example (Supabase details, JWT secret, ...)
# 2. from the repository root:
docker compose up --build
```

Open **http://localhost:8080**. The `web` container (nginx) serves the app and forwards `/api` to the `backend` container. Compose runs the backend in the production profile, so it needs a PostgreSQL database; it does not use the local H2 file.

Change `PFY_CORS_ORIGINS` and `PFY_FRONTEND_URL` in `docker-compose.yml` to your real address when you deploy.

### Free hosting with auto-deploy

Frontend on Netlify, backend on Render (or an Oracle Cloud Always Free VM), database on Supabase: step-by-step in **[DEPLOYMENT.md](DEPLOYMENT.md)**.

---

## Before you go live: what to change

Work through this list.

**Secrets and access**
- [ ] `PFY_JWT_SECRET` set to a long random value, kept secret.
- [ ] Production database password set; `.env` never committed.
- [ ] `PFY_ADMIN_EMAIL` / `PFY_ADMIN_PASSWORD` set to a strong password, then remove them from the environment after the first start.
- [ ] `PFY_CORS_ORIGINS` and `PFY_FRONTEND_URL` set to your real site address (https).
- [ ] TLS (https) in front of the app, and `PFY_TRUST_PROXY=true`.

**Payments**
- [ ] Complete Razorpay KYC and switch to **live** keys.
- [ ] Add the live webhook (`https://YOUR-DOMAIN/api/payments/webhook`) and set `PFY_RAZORPAY_WEBHOOK_SECRET`.
- [ ] Decide your commission (`APP_COMMISSION_PERCENT`) and delivery fee (see above).

**Email**
- [ ] Verify your domain in Resend, set `RESEND_EMAIL_API_KEY` and `PFY_MAIL_FROM`.
- [ ] Set `PFY_API_URL` to the public API address so unsubscribe links work.

**Content and branding**
- [ ] Replace the placeholder policy text in `pfy-fe-hub/src/app/features/legal/legal.component.ts` (Terms, Privacy, Returns, Shipping, FAQ, Contact) with real, lawyer-checked text, and the placeholder `support@posterforyou.example` address.
- [ ] Replace `YOUR-DOMAIN` in `pfy-fe-hub/public/robots.txt` (the sitemap line). The live sitemap itself is generated by the backend.
- [ ] Check the page title and description in `pfy-fe-hub/src/index.html`.

**Operations**
- [ ] Database backups turned on (Supabase has them on paid plans).
- [ ] Late payments after an auto-cancel need a manual refund in the Razorpay dashboard; admins get an email when it happens.
- [ ] More than one backend instance: rate limits are per instance. Limit at the proxy or move them to Redis.

---

## Tests and CI

```bash
# backend: 35 tests, use an in-memory database and need no keys
cd pfy-be-hub && mvn test

# frontend
cd pfy-fe-hub && npm test
```

GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs the backend tests and a production frontend build on every push to `main` and every pull request.

Do not run `mvn` builds while the backend is running from the same folder: a build that stops half-way can leave the running app with missing classes. Stop the app first.

---

## Project layout

```
poster-for-you/
├── docker-compose.yml          run web + API together
├── .github/workflows/ci.yml    tests and build on every push
├── pfy-fe-hub/                 Angular web app
│   ├── src/app/core/           services (auth, cart, orders, payments, ...), models, route guards
│   ├── src/app/features/       pages: home, products, checkout, buyer, seller, admin, legal, auth
│   ├── src/app/shared/         product card, navbar, footer, cursor, directives
│   ├── src/environments/       API address for dev and production
│   ├── public/                 robots.txt, sitemap, icons
│   ├── Dockerfile, nginx.conf  container build and /api forwarding
│   └── src/styles.css          global styles, dark theme
└── pfy-be-hub/                 Spring Boot API
    ├── src/main/java/com/pfy/  one package per area: auth/user, product, order, payment, review,
    │                           cart, stock, coupon, seller, admin, mail, notify, analytics, ratelimit
    ├── src/main/resources/
    │   ├── application.yml     default settings   (application-prod.yml for production)
    │   └── db/migration/       database schema, applied automatically on start
    ├── db-import/              one-off SQL to import posters
    ├── src/test/               integration tests
    └── .env.example            template for your local .env
```

---

## Troubleshooting

| Problem | Cause and fix |
|---|---|
| Backend connects to Supabase (or fails on the database) when you only wanted a local run | A `.env` with `spring.profiles.active=prod` exists. Delete it, or remove that line, for local H2. |
| Web page loads but shows no posters or "Cannot reach the server" | The backend is not running, or is not on port 8080. Start it and reload. |
| Browser console shows a CORS error | Your site address is not in `PFY_CORS_ORIGINS`. Add the exact address, no trailing slash, then restart. |
| Everyone is logged out after each backend restart | `PFY_JWT_SECRET` is not set. Set it. |
| Order stays "pending" and no confirmation email arrives | Razorpay payment was not completed, or the webhook is not set up. The confirmation is sent only once payment is verified. |
| Mailtrap returns 401 | The token is for the wrong product or has no access to that sandbox. Create a token under **Sandbox** with **Admin** access, and use the sandbox's own ID. |
| Only one of two emails arrives in Mailtrap | The free sandbox allows about one email per second. The app spaces sends; make sure you run the latest version. |
| Cart empties after a page refresh | Fixed in the current code. Hard-refresh the browser (Ctrl+Shift+R). |
| Dark mode text is invisible somewhere | Hard-coded colours are re-pointed in the dark block of `pfy-fe-hub/src/styles.css`. Add the missing class there. |
| `mvn` or `java` not found (Windows) | Install a JDK 17 and Maven, and add their `bin` folders to your PATH, then open a new terminal. |
| `git` says "dubious ownership" | Run `git config --global --add safe.directory "<path to this folder>"`. |

---

## Known gaps

- **Photo upload for posters.** Sellers paste image links. Review photos are uploaded and stored in the database; for scale, move both to object storage (Supabase Storage or S3).
- **Poster approval.** New posters go live immediately; there is no admin approval step yet.
- **Razorpay refunds and automatic seller payouts.** Refunds are done by hand in the Razorpay dashboard, and seller payouts are recorded manually. Razorpay Route can split payments automatically.
- **Invoices** show amounts as "Rs." and carry no tax details (GST). Add them if you are registered.
- **Refresh tokens**, and shared rate limits across several backend instances.
- The legal pages are placeholders.
