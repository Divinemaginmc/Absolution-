# maginx-apps

Live links for apps built in MAGIN X **Vibe Studio** (`https://maginx-apps.vercel.app/api/a/<slug>`).

- The phone publishes with the Supabase RPC `mx_app_publish` (rate-limited, edit token hashed); this site reads `mx_app_get`.
- Separate Vercel project and domain on purpose: user-built pages never share an origin with absolution-app.vercel.app.
- Deploy: Vercel project `maginx-apps` (files deployment of this folder, no config file: `api/a/[slug].js` is a zero-config dynamic route).
