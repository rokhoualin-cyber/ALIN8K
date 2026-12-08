# ROKHOU CINEMA — Cloudflare pairing

The single Wrangler configuration for this Worker is `wrangler.jsonc`. Do not add a second `wrangler.toml`, because two configuration files can conflict and make deployments ambiguous.

## Deploy

From `cloudflare/rokhou-cinema-pairing`:

```sh
npx wrangler login
npx wrangler deploy
```

The Worker uses a Durable Object binding named `PAIRING_SESSIONS`, configured in `wrangler.jsonc`.

After deployment, copy the exact `workers.dev` URL printed by Wrangler. The Android application creates sessions and polls the receiver endpoint over HTTPS using its configured Worker URL. The phone token is embedded only in the QR phone URL; the receiver token stays in TV memory.

## Worker endpoints

- `POST /api/session` creates a short-lived session and returns a phone URL plus a receiver token to the TV.
- `GET /?session=<id>&token=<phone-token>` serves the phone add-subscription page.
- `POST /api/submit?session=<id>&token=<phone-token>` accepts one subscription.
- `GET /api/poll?session=<id>` requires `Authorization: Bearer <receiver-token>` and returns the pending subscription once.

The phone token is single-use. The phone page is intended only for adding a subscription; it does not expose app settings, editing, or deletion.

## Security and release checklist

Before using real subscription credentials:
1. Deploy the Worker and confirm the Durable Object migration succeeds.
2. Test creation, expiry, invalid token, duplicate submission, and one-time polling.
3. Verify credentials are not written to logs or URLs.
4. Confirm the Android release uses the same permanent signing key so it updates the installed app.
5. Test a transfer with a disposable subscription from a different network before treating the feature as production-verified.
