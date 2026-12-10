# Deploying PosterForYou for free

| Part | Where | How it updates |
|---|---|---|
| Frontend (Angular) | **Netlify** | Netlify watches the GitHub repo and rebuilds on every push to `main` |
| Backend (Spring Boot) | **Render** free web service (Docker) | Render watches the repo and redeploys when `pfy-be-hub/` changes |
| Database | **Supabase** (already set up) | Flyway migrations run when the backend starts |

```
Browser ──► Netlify (static site, https://your-site.netlify.app)
   │
   └──────► https://pfy-api.onrender.com/api ──► Spring Boot (Docker, on Render) ──► Supabase
```

The browser talks to the API directly, so the backend sees each visitor's real IP (rate limiting needs that).
That is why the frontend uses its own build setting (`--configuration netlify`) instead of the same-origin `/api` used by `docker-compose.yml`.

> Free-tier limits change. Check Render's, Netlify's and Supabase's pricing pages before relying on them.
> No Render? The same backend can run on an Oracle Cloud Always Free VM: see **Appendix: Oracle** at the end (it needs an extra step in Part B).

**Render free tier, what to expect:** 512 MB RAM and a shared CPU, so the app needs about 1 to 2 minutes to start. The service **sleeps after 15 minutes without traffic** and the next request waits for it to wake. While asleep the timed jobs (cart reminders, back-in-stock alerts, unpaid-order expiry) and Razorpay webhooks do not run. Step A5 adds a free pinger that keeps it awake. Fine for a demo or soft launch; for real customers move to a paid always-on instance.

---

## Part A: Backend on Render

### A1. Account
Sign up at <https://render.com> with GitHub and allow it to read the `PosterForYouEcommerce` repo.

### A2. Create the service from the Blueprint
Dashboard → **New → Blueprint** → pick the repo. Render reads [`render.yaml`](render.yaml) and shows the service `pfy-api` (Free plan, Docker, Singapore). It asks for the secret values:

| Key | Value |
|---|---|
| `PFY_DB_URL`, `PFY_DB_USER`, `PFY_DB_PASSWORD` | Supabase **Session pooler** details (see the root README) |
| `PFY_ADMIN_EMAIL`, `PFY_ADMIN_PASSWORD` | your first admin login (strong password) |
| `PFY_CORS_ORIGINS` | the Netlify address, exactly, no trailing slash. Unknown yet: type `https://example.netlify.app` and fix it in B4 |
| `PFY_FRONTEND_URL` | same Netlify address (used in reset-password links) |
| `PFY_API_URL` | `https://pfy-api.onrender.com` (if the name `pfy-api` was taken, Render gives you another: use that one, see A3) |

`PFY_JWT_SECRET` is generated for you. Click **Apply**; the first build takes about 5 to 10 minutes.

### A3. Check it
Service page → copy the address at the top (like `https://pfy-api.onrender.com`). Open `<that address>/api/products`: you should see JSON.
If the address differs from what you typed for `PFY_API_URL`, fix it under **Environment** (Render redeploys by itself).

Other settings to add under **Environment** when you need them (same names as `pfy-be-hub/.env.example`):
`PFY_RAZORPAY_KEY_ID`, `PFY_RAZORPAY_KEY_SECRET`, `PFY_RAZORPAY_WEBHOOK_SECRET`, `BREVO_API_KEY` and `PFY_MAIL_FROM` (real email, see below), or the Mailtrap pair for testing. Do not use SMTP: Render blocks it on the free plan.

**Real email with Brevo (free, no domain):** Brevo dashboard -> Senders, domains, IPs -> add and confirm a sender address; SMTP & API -> create an API key. In Render set `BREVO_API_KEY` = the key and `PFY_MAIL_FROM` = `PosterForYou <that confirmed address>`, and remove the Mailtrap variables (Mailtrap wins when its token is set), or set `PFY_MAIL_PROVIDER=brevo`.

### A4. Auto-deploy
Nothing to set up: **Auto-Deploy** is on (`autoDeployTrigger: commit`) and `render.yaml` limits it to changes under `pfy-be-hub/`. The frontend redeploys on Netlify by itself. The GitHub Action `deploy-backend.yml` is only for the Oracle option and skips itself without secrets.

### A5. Keep it awake (free pinger)
1. Sign up at <https://uptimerobot.com> (free).
2. Add monitor → type **HTTP(s)**, URL `https://pfy-api.onrender.com/api/products`, interval **5 minutes**.

750 free instance hours a month cover one service running all month. Do not add a second always-on free service in the same workspace.

---

## Part B: Frontend on Netlify

### B1. Point the build at your API
Edit two files in the repo on your computer, replacing `YOUR-API-HOST` with your API host without `https://` (Render: `pfy-api.onrender.com`; Oracle: your DuckDNS name):

- `pfy-fe-hub/src/environments/environment.netlify.ts` → `apiUrl: 'https://pfy-api.onrender.com/api'`
- `pfy-fe-hub/netlify.toml` → the `/sitemap.xml` redirect target

Also replace `YOUR-DOMAIN` in `pfy-fe-hub/public/robots.txt` once you know your final address.
Commit and push to `main`.

### B2. Create the site
<https://app.netlify.com> → **Add new site → Import an existing project → GitHub** → pick `PosterForYouEcommerce`.
Netlify reads `netlify.toml` (base `pfy-fe-hub`, build `npm ci && npx ng build --configuration netlify`, publish `dist/pfy-fe-hub/browser`). Leave the fields as proposed and deploy.

### B3. (Optional) Rename the site
Site configuration → Change site name → `posterforyou` gives `https://posterforyou.netlify.app`.

### B4. Tell the backend the real address
- **Render:** service → **Environment** → set `PFY_CORS_ORIGINS` and `PFY_FRONTEND_URL` to the Netlify address (https, no trailing slash). Render redeploys by itself.
- **Oracle:** edit `pfy-be-hub/.env` on the VM, then `cd ~/PosterForYouEcommerce/deploy/oracle && docker compose up -d --force-recreate backend`.

Open the Netlify site, register, browse, place a test order. (If the Render service was asleep, the first call takes up to a minute.)

### B5. Razorpay webhook
Razorpay dashboard → Settings → Webhooks → URL `https://pfy-api.onrender.com/api/payments/webhook` (your API address), a secret of your choice (the same value as `PFY_RAZORPAY_WEBHOOK_SECRET`), event `payment.captured` (and the failed/refund events if offered).

---

## Operating it (Render)

- **Logs / restart / redeploy:** Render dashboard → the service → **Logs**, **Manual Deploy**.
- **Changing a setting:** **Environment** tab; saving redeploys.
- **Backups:** your data lives in Supabase; use its backup tools.
- **Supabase** free projects pause after about a week of no activity; real traffic keeps yours awake.
- **Cold starts:** if you skip the pinger, the first visitor after 15 idle minutes waits 1 to 2 minutes, and scheduled emails are delayed until the service wakes.
- **Moving off the free plan:** Render → the service → Settings → Instance Type → Starter, always on, no pinger needed.

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| Browser console: *blocked by CORS* | `PFY_CORS_ORIGINS` does not match the Netlify address exactly (scheme, no trailing slash). Fix it and let the backend redeploy |
| Browser console: *mixed content* | `environment.netlify.ts` has an `http://` address or the placeholder |
| Site loads but every API call fails | Placeholder `YOUR-API-HOST` still in `environment.netlify.ts`, or the backend is asleep or crashed (check Render logs) |
| Render deploy fails or restarts, "out of memory" | Free plan has 512 MB. Check **Logs**; the JVM settings in `render.yaml` are already small. A paid instance fixes it |
| Render deploy fails, "port scan timeout" | The app did not start in time: wrong Supabase password or pooler host/port, or a JWT secret under 32 chars. Read the logs above the timeout |
| Backend exits at start | Same as above: usually the database settings |
| Emails not arriving | Mailtrap only collects test mail. For real delivery use Resend with a verified domain |
| Oracle: Caddy cannot get a certificate | Ports 80/443 not open in **both** the Oracle security list and the VM firewall; DNS not pointing at the VM yet |
| Oracle: deploy action fails at SSH | Wrong `ORACLE_SSH_KEY` format (paste the whole file including BEGIN/END lines) or the public half is not in `authorized_keys` |

---

## Appendix: Backend on Oracle Cloud instead of Render

Only if you get an Oracle VM (free shapes are often "out of capacity"). The VM is always on, so no pinger is needed. Steps O1 to O8 replace Part A; then continue with Part B and use `https://<your-duckdns-name>` as the API address.

### O1. Account
Sign up at <https://www.oracle.com/cloud/free/>. A card is needed for identity checks and is not charged on Always Free resources.
Your **home region** is permanent. Pick one near your users (for India: Mumbai or Hyderabad).

### O2. Create the VM
Console → **Compute → Instances → Create instance**.

- **Image**: Canonical Ubuntu 22.04 or 24.04.
- **Shape**: *Change shape* → **Ampere** → `VM.Standard.A1.Flex`, **2 OCPU, 12 GB RAM** (the free allowance is 4 OCPU / 24 GB in total). Java and the Docker build run comfortably here.
  - If it says **"Out of host capacity"**, try another availability domain, retry later (it is common), or use `VM.Standard.E2.1.Micro` (1 GB: works, the first build is slow and relies on the swap file the setup script adds).
- **Networking**: keep the default VCN, and tick **Automatically assign public IPv4 address**.
- **SSH keys**: *Generate a key pair* and **download the private key**. Keep it safe, you cannot get it again.
- Create. Note the **public IP** when it is running.

### O3. Make the IP permanent
Instance → Attached VNICs → the VNIC → IPv4 addresses → edit → **Reserved public IP**. Otherwise the IP can change if the instance is recreated.

### O4. Open ports 80 and 443 in Oracle's firewall
VCN → Subnet → **Security List** → *Add ingress rules*, twice:
source CIDR `0.0.0.0/0`, protocol TCP, destination port `80`, then again for `443`.
(The VM has its own firewall too; the setup script opens it.)

### O5. Free HTTPS address
Netlify serves HTTPS, so the browser will refuse to call a plain `http://IP` API. You need a name:

1. Go to <https://www.duckdns.org>, sign in, create a subdomain, e.g. `posterforyou-api` → `posterforyou-api.duckdns.org`.
2. Set its **current ip** to the VM's public IP.

(Your own domain works the same way: add an `A` record pointing to the VM.)

### O6. Set up the server
From your computer (the key file you downloaded; on Windows use PowerShell):

```
ssh -i path\to\ssh-key.key ubuntu@<VM-PUBLIC-IP>
```

On the VM:

```bash
git clone https://github.com/Weebsenpai/PosterForYouEcommerce.git
bash PosterForYouEcommerce/deploy/oracle/bootstrap.sh     # Docker, swap, firewall
exit                                                       # log in again so the docker group applies
```

> Private repo? Create a read-only deploy key: `ssh-keygen -t ed25519` on the VM, add `~/.ssh/id_ed25519.pub` under GitHub repo → Settings → Deploy keys, and clone with the `git@github.com:...` address.

### O7. Configure the backend
Log in again, then:

```bash
cd ~/PosterForYouEcommerce
cp pfy-be-hub/.env.example pfy-be-hub/.env
nano pfy-be-hub/.env
cp deploy/oracle/.env.example deploy/oracle/.env
nano deploy/oracle/.env           # API_DOMAIN=posterforyou-api.duckdns.org
```

Fill in `pfy-be-hub/.env` (the root README has the full explanation of each value):

| Key | Value |
|---|---|
| `PFY_DB_URL`, `PFY_DB_USER`, `PFY_DB_PASSWORD` | Supabase **Session pooler** details |
| `PFY_JWT_SECRET` | 48+ random characters: `openssl rand -base64 48` |
| `PFY_ADMIN_EMAIL`, `PFY_ADMIN_PASSWORD` | your first admin login |
| `PFY_CORS_ORIGINS` | your Netlify address, exactly, no trailing slash: `https://your-site.netlify.app` |
| `PFY_FRONTEND_URL` | same Netlify address (used in reset-password links) |
| `PFY_API_URL` | `https://posterforyou-api.duckdns.org` (used in unsubscribe links) |
| `PFY_RAZORPAY_*` | test keys first |
| `RESEND_EMAIL_API_KEY`, `PFY_MAIL_FROM` | real email (Mailtrap only stores test emails) |

You do not need `PFY_TRUST_PROXY` or the profile line: the compose file sets them.
You do not know the Netlify address yet; put a placeholder and fix it in Part B step 4.

### O8. Start it

```bash
cd ~/PosterForYouEcommerce/deploy/oracle
docker compose up -d --build        # first build takes a few minutes
docker compose logs -f backend      # wait for "Started PfyApplication", Ctrl+C to leave
```

Check from your computer: open `https://posterforyou-api.duckdns.org/api/products`. You should see JSON.
(Caddy fetches the certificate on first request; if it fails, `docker compose logs caddy` says why. Usually ports 80/443 or the DuckDNS IP.)


### O9. Auto-deploy from GitHub (Oracle only)

Render and Netlify deploy by themselves. For the Oracle VM use a GitHub Action:

1. On your computer make a key used only for deploys:
   ```
   ssh-keygen -t ed25519 -f pfy_deploy -N ""
   ```
2. Add the **public** key (`pfy_deploy.pub`) to the VM: `echo "<contents>" >> ~/.ssh/authorized_keys`.
3. GitHub repo → Settings → Secrets and variables → Actions → add:
   - `ORACLE_HOST`: the VM public IP
   - `ORACLE_USER`: `ubuntu`
   - `ORACLE_SSH_KEY`: the full contents of the **private** file `pfy_deploy`
4. Delete the local `pfy_deploy` files afterwards or keep them somewhere private. Never commit them.

From now on a push to `main` that changes `pfy-be-hub/` or `deploy/oracle/` runs `.github/workflows/deploy-backend.yml`: it pulls the code on the VM and rebuilds the container. You can also run it by hand from the repo's **Actions** tab. Without the secrets it quietly does nothing.

CI (`ci.yml`) runs the tests on every push, but it does not block the deploy. If you want deploys to wait for green tests, protect `main` with a pull-request rule so only tested code reaches it.


### O10. Operating the VM

| Task | Command (on the VM, in `~/PosterForYouEcommerce/deploy/oracle`) |
|---|---|
| Logs | `docker compose logs -f backend` |
| Restart | `docker compose restart backend` |
| Changed `.env` | `docker compose up -d --force-recreate backend` |
| Update by hand | `git pull && docker compose up -d --build` |
| Disk cleanup | `docker system prune -f` |

- **Backups:** your data lives in Supabase; use its backup tools. The VM holds nothing you cannot rebuild.
- **Idle reclaim:** Oracle may reclaim Always Free instances that sit almost completely idle for a week. Upgrading the account to Pay As You Go (you stay at 0 cost while using only Always Free resources) removes that risk. Check Oracle's current policy.
- **Supabase** free projects pause after about a week of no activity; real traffic keeps yours awake.
- **Security:** keep the SSH key private, keep ports 80/443 as the only public ones (plus 22 for you), and never put `.env` in git.

