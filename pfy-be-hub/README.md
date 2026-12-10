# pfy-be-hub — PosterForYou backend

Spring Boot 3.5 · Java 17 · plain JDBC · H2 (dev) / PostgreSQL (prod) · JWT auth · built-in rate limiting.

Light by design: no JPA/Hibernate, no Spring Security (only the BCrypt encoder), no Redis, no message broker.
One 26 MB jar, runs in a 256 MB heap.

## Run

```powershell
# one-time per terminal (your PATH was updated after this terminal opened, or use a new terminal)
$env:JAVA_HOME = 'C:\Users\mochouhan\Software\OpenJDK17U-jdk_x64_windows_hotspot_17.0.21.1_2\jdk-17.0.21.1+2'
$env:Path = "$env:JAVA_HOME\bin;C:\Users\mochouhan\Software\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin;$env:Path"

mvn spring-boot:run                 # dev, http://localhost:8080
mvn test                            # 35 tests
mvn package; java -Xmx256m -jar target/pfy-be-hub-1.0.0.jar
```

First start creates `./data/pfy.mv.db` (H2) and seeds the demo data from the Angular mock:

| email | role | password |
|---|---|---|
| admin@pfy.com | admin | password123 |
| seller@pfy.com | seller | password123 |
| buyer@pfy.com | buyer | password123 |

plus the 12 posters. Delete `./data` to reset.

## API

All responses are JSON; ids are strings (matches the Angular models). Send `Authorization: Bearer <token>`.
Errors: `{ timestamp, status, error, message, errors? }`.

| | Endpoint | Who |
|---|---|---|
| **Auth** | `POST /api/auth/register` `{name,email,password,role: buyer\|seller}` | public |
| | `POST /api/auth/login` `{email,password}` → `{user, token}` | public |
| | `GET /api/auth/me` · `PUT /api/auth/me` · `POST /api/auth/change-password` | any user |
| **Catalogue** | `GET /api/products?category&search&minPrice&maxPrice&sort&page&limit` → `{products,total,page,limit}` | public |
| | `sort` = `newest` \| `price-asc` \| `price-desc` \| `rating` \| `popular`; `limit` ≤ 48 | |
| | `GET /api/products/featured` · `GET /api/products/categories` · `GET /api/products/{id}` | public |
| **Seller** | `POST /api/products` · `PUT /api/products/{id}` (partial) · `DELETE /api/products/{id}` | seller (own) / admin |
| | `GET /api/seller/products` · `GET /api/seller/orders` | seller |
| **Orders** | `POST /api/orders` `{items:[{productId,quantity,size}], shippingAddress, paymentMethod: card\|paypal}` | buyer |
| | `GET /api/orders/mine` · `GET /api/orders/{id}` · `POST /api/orders/{id}/cancel` | buyer |
| | `PATCH /api/orders/{id}/status` `{status, trackingNumber?}` | seller (processing/shipped/delivered) / admin |
| **Reviews** | `GET /api/products/{id}/reviews` | public |
| | `POST /api/products/{id}/reviews` `{rating 1-5, comment}` — only after a *delivered* order, once per product | buyer |
| | `DELETE /api/reviews/{id}` | author / admin |
| **Admin** | `GET /api/admin/stats` · `GET /api/admin/users?role=&status=&search=&page=&limit=` · `GET /api/admin/users/{id}` (orders placed / posters listed / orders for their posters) | admin |
| | `PATCH /api/admin/users/{id}/status` `{status: active\|inactive\|blocked, reason?}` (reason required for blocked; cannot change your own) | admin |
| | `GET/POST /api/admin/coupons` · `PATCH /api/admin/coupons/{id}/active` · `GET /api/admin/traffic?days=` · `GET /api/admin/audit` | admin |
| | `GET/POST /api/admin/payouts` · `GET /api/admin/reports?status=` · `PATCH /api/admin/reports/{id}` · `GET /api/admin/export/users.csv` · `.../orders.csv` | admin |
| **Seller** | `GET /api/seller/stats?days=` (sales per day, best sellers, low stock) · `GET /api/seller/payouts` (earned, fee, paid, owed) | seller / admin |
| **Artists** | `GET /api/sellers/{id}` (public artist page with their live posters) | public |
| **Search** | `GET /api/products/suggest?q=` (type-ahead) · `GET /api/sitemap.xml` | public |
| **Reports** | `POST /api/products/{id}/report` `{reason, details?}` | signed in |
| **Timeline** | `GET /api/orders/{id}/events` (status history) | order owner / seller / admin |
| **Wishlist** | `GET /api/wishlist` · `PUT/DELETE /api/wishlist/{productId}` | buyer |
| **Coupons** | `POST /api/coupons/validate` `{code, subtotal}` (preview; `couponCode` on `POST /api/orders` applies it) | buyer |
| | `GET /api/coupons/active` (codes usable right now: code, kind, value, minOrder, expiresAt) · `GET /api/shipping` (`{fee, freeOver}`) | public |
| **Password reset** | `POST /api/auth/forgot` `{email}` (always 204) · `POST /api/auth/reset` `{token, newPassword}` | public |
| **Emails** | Sent in the background after the database commit, so a slow provider never delays or breaks a request: welcome, password reset / changed, order confirmed (buyer receipt + a "ship this" note per seller), shipped (with tracking), delivered, cancelled, refunded, unpaid order expired, seller payout, account blocked / inactive / reinstated, poster taken down, new poster report (to admins), payment-after-cancel alert (to admins), daily low-stock digest (sellers, 09:00 IST) | |
| **Review photos** | `POST /api/reviews/{id}/photos` (multipart `file`, buyer, own review, max 3, JPEG/PNG/WebP up to 700 KB, type checked from the bytes) · `GET /api/review-photos/{id}` (public). Reviews carry `verified` (delivered order) and `photos` ids | buyer / public |
| **Cart sync** | `PUT /api/cart` `{items:[{productId,size,quantity}]}` (buyer). One reminder email per cart left a day (`app.cart-reminder-hours`), with a signed unsubscribe link `GET /api/email/unsubscribe?u=&t=` | buyer |
| **Invoice** | `GET /api/orders/{id}/invoice` → PDF for a paid order (buyer who owns it, or admin) | buyer, admin |
| **Stock alerts** | `GET/POST/DELETE /api/products/{id}/stock-alert` (buyer; only while sold out). The email goes out within ~2 minutes of restock | buyer |
| **Traffic** | `POST /api/track` `{path, visitor}` (anonymous page view) | public |
| | `GET /api/admin/products` · `PATCH /api/admin/products/{id}/featured` · `GET /api/admin/orders?status=` | admin |
| | `GET /api/health` is **not** provided; use `GET /api/products/categories` as a cheap liveness probe | |

List endpoints other than `/products` return `{items,total,page,limit}`.

### Order lifecycle
`pending → confirmed → processing → shipped → delivered → refunded`, with `cancelled` possible before shipping.
Razorpay orders start as `pending` (stock is held) and become `confirmed` when the payment signature is verified; an order unpaid after 30 minutes is cancelled and its stock released. With `app.payments.demo=true` (local only) the pretend card/PayPal methods confirm instantly. Cancelling restores stock exactly once.

## Rate limiting

In-memory token buckets (`app.rate-limit` in `application.yml`). A client is the user id when logged in, otherwise the IP.

| Bucket | Applies to | Default |
|---|---|---|
| `general` | every `/api` request | burst 120, then 10/s (~600/min) |
| `auth` | login, register, change-password | burst 10, then 10/min |
| `write` | every other POST/PUT/PATCH/DELETE | burst 30, then 30/min |

Over the limit → `429` with `Retry-After`; every response carries `X-RateLimit-Limit/Remaining`.
Memory is bounded (idle buckets evicted, 100k-client cap).
Behind a reverse proxy set `PFY_TRUST_PROXY=true` so the real client IP is read from `X-Forwarded-For`
(leave it **false** when the app is directly exposed, otherwise clients could spoof their IP).
`PFY_RATE_LIMIT=false` disables it (e.g. for load tests).

## How it handles 10,000 users

Measured on a laptop with the load generator on the same machine, 256 MB heap, rate limit off:
**10,000 distinct users × 3 page loads = 30,000 requests, all 200, ~3,100 req/s, p95 316 ms** at 500 concurrent connections.

What makes that possible:
- Anonymous catalogue reads are served from a 10 s in-process cache and send `Cache-Control: public, max-age=30`, so a traffic spike is mostly absorbed before it reaches the database. (A CDN or nginx in front multiplies this.)
- Stock is decremented with one atomic `UPDATE … WHERE stock >= ?` inside the order transaction: no overselling under concurrency.
- Ratings are maintained incrementally; listings never scan reviews. Indexes cover list/filter/sort paths.
- Tomcat tuned for many keep-alive connections (`max-connections 10000`, 200 workers, accept queue 500), gzip on, HikariCP pool 20.
- No per-request DB lookup for auth: the JWT is verified with HMAC; disabled users are blocked via a small in-memory set.

## Production checklist

1. **PostgreSQL**: `PFY_DB_URL=jdbc:postgresql://host:5432/pfy PFY_DB_USER=… PFY_DB_PASSWORD=…` and run with `--spring.profiles.active=prod`. The schema is portable and created on start. H2 is for dev only.
2. **`PFY_JWT_SECRET`** (≥ 32 random chars). Without it a random key is used per start and everyone is logged out on restart.
3. **`PFY_CORS_ORIGINS`** = your site origin(s), comma separated (default `http://localhost:4200`).
4. **`PFY_ADMIN_EMAIL` / `PFY_ADMIN_PASSWORD`** to create the first admin; the `prod` profile disables demo seeding.
5. Terminate TLS at a proxy/load balancer (nginx, ALB…) and set `PFY_TRUST_PROXY=true`.
6. More than one instance: rate-limit buckets and the disabled-user set are per instance. Use sticky routing or limit at the proxy; move those two things to Redis if you need exact global limits.

## Not included (deliberately, to stay light)

- **Poster image upload**: products store external image URLs (as the Angular form does). Review photos are stored in the database; use S3/Supabase Storage if you need more.
- **Refunds and automatic seller payouts**: refunds are done by hand in the Razorpay dashboard; seller payouts are tracked manually (Razorpay Route could split payments).
- **Poster approval** before a poster goes live.
- Refresh tokens.

The cart lives in the browser; signed-in buyers' carts are also copied to the server only to send one reminder email. Prices and totals are always recomputed on the server at checkout.
