# ROKHOU CINEMA — Cloudflare Pairing Worker

This Worker provides short-lived, one-time subscription transfer sessions.

## Deploy

From this directory:

```sh
npx wrangler login
npx wrangler deploy
```

Wrangler creates the `PAIRING_SESSIONS` Durable Object namespace from the migration in `wrangler.toml`. After deployment, copy the Worker URL printed by Wrangler (usually `https://rokhou-cinema-pairing.<your-account-subdomain>.workers.dev`).

## API

- `POST /api/session` — create a 10-minute session; returns `phoneUrl` and a receiver token.
- `GET /?session=<id>&token=<phone-token>` — phone-only add-subscription page.
- `POST /api/submit?session=<id>&token=<phone-token>` — submit one subscription.
- `GET /api/poll?session=<id>` with `Authorization: Bearer <receiver-token>` — TV retrieves the submitted subscription once.

The phone token is single-use. The receiver token is only returned to the TV when it creates the session. The phone page has no edit/delete or app-control endpoints.

## Important

Keep the Worker URL as the app's pairing endpoint configuration. Do not expose the receiver token in the QR code or phone page. Test with a non-sensitive test subscription before using real credentials.
