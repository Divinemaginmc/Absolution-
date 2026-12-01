# Absolution · Owner Dashboard

Static, dependency-free owner dashboard (users, online now, last seen, sign-ups per day,
AI/NVIDIA usage, crashes, broadcast announcements). Deployed on Vercel as `absolution-owner`.

* Data lives in Supabase (`app_users`, `app_events`, `app_crashes`, `app_announcements`), all with
  Row Level Security and **no read policies** — the publishable key can't read anything.
* Every read/write goes through `admin_*` SECURITY DEFINER RPCs that check the owner passphrase
  (bcrypt hash in the private `admin_private` schema; 10 wrong tries → 15-minute lockout).
* The same passphrase unlocks the hidden in-app Owner Console (Settings → tap the version line 7×).
* Change the passphrase from the dashboard's **Security** tab.

Deploy layout: `public/index.html` + `vercel.json` (project settings: install `echo skip-install`,
build `echo static-site`, output `public`). Live at https://absolution-owner.vercel.app
