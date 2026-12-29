# Admin panel — private access (not a public web app)

OLDB MVP-1 is an **iOS App Store** product. `oldb-frontend` remains the staff tooling UI (catalog, approvals, reports) but must **not** be published as a public user website.

## Recommended access patterns (pick one)

1. **SSH tunnel (simplest)**  
   On the VPS, leave `oldb-frontend` unexposed. From your laptop:
   ```bash
   ssh -L 3000:127.0.0.1:3000 user@vps
   ```
   Run the admin CRA locally pointed at `https://$OLD_B_DOMAIN` (API only), or serve a built admin bundle bound to `127.0.0.1` on the VPS and tunnel to it.

2. **Tailscale / WireGuard**  
   Join the VPS to a private mesh. Serve the admin static build only on the Tailscale IP (e.g. Caddy `bind` to that IP). Never put it on the public `:443` vhost used by the API.

3. **IP allowlist**  
   If you must terminate TLS publicly for admin, use a **separate hostname** and allowlist office/VPN CIDRs in Caddy. Do not reuse the public API host document root for the SPA.

## What not to do

- Do not point Netlify / public DNS at `oldb-frontend` for end users.
- Do not open PostgreSQL ports.
- Do not put admin static files on the public `{$OLD_B_DOMAIN}` site root (API + legal pages only).

## Roles

Staff routes remain gated by `ADMIN` / `MODERATOR` JWT roles on the API (`/admin/**`, approvals, reports). Network privacy is an extra layer, not a substitute for authz.

## Local panel URL

1. Backend: `http://localhost:8080`
2. Web admin (`oldb-frontend`): `http://localhost:3000/admin`
3. Local bootstrap staff login (created on API startup if missing; **disabled in prod**):
   - email: `admin@oldb.local`
   - password: `admin`

Menu: signed-in avatar → **OLDB Admin Paneli**.
