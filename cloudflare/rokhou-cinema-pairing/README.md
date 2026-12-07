# ROKHOU CINEMA — Cloudflare pairing

This Worker provides short-lived QR pairing over HTTPS. The phone can be on a different internet connection from the TV. The phone page accepts only one IPTV subscription and exposes no app settings, editing, deletion, or remote-control actions.

## Deploy once

1. Create or sign in to a Cloudflare account.
2. Open a terminal in this folder: `cloudflare/rokhou-cinema-pairing`.
3. Run:

```sh
npx wrangler login
npx wrangler deploy
```

4. Keep the exact HTTPS `workers.dev` URL printed by Wrangler.
5. In ROKHOU CINEMA, open **Paramètres → Ajouter depuis le téléphone** and paste that URL once. The app saves it on the TV.

The only Wrangler configuration is `wrangler.jsonc`. It binds the SQLite Durable Object namespace `PAIRING_SESSIONS`; do not create a second Wrangler config file.

## Transfer flow

- TV: `POST /api/session` creates a random, 10-minute session and returns a phone URL plus a receiver token.
- Phone: `GET /?session=<id>&token=<phone-token>` opens the add-only form.
- Phone: `POST /api/submit` sends one Xtream, Stalker, M3U, or M3U8 subscription.
- TV: `GET /api/poll?session=<id>` with `Authorization: Bearer <receiver-token>` retrieves the one-time subscription.
- The phone token is invalidated after a successful submission; the Durable Object expires and deletes the session after 10 minutes.

The receiver token stays on the TV. Subscription credentials are sent only in the HTTPS request body and are not placed in the QR URL.

## Validation before real use

After deployment, test:
- session creation and QR opening from mobile data (not the TV Wi-Fi);
- one successful transfer for each supported format;
- invalid and reused phone tokens;
- expiry after 10 minutes;
- no access to app settings or other TV controls;
- a disposable subscription before entering real credentials.

Cloudflare deployment requires the user's Cloudflare account. The Android HTTPS client and TV-side polling are integrated in the app; the Worker still must be deployed and its URL configured once on the TV.
