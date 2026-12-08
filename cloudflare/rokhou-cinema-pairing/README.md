# ROKHOU CINEMA — Cloudflare pairing

The single Wrangler configuration for this Worker is `wrangler.jsonc`. Do not add a second `wrangler.toml`.

## Android integration status

The active Android app now uses the HTTPS Worker flow:
- TV calls `POST /api/session` to create a short-lived session.
- The TV receives and keeps the receiver token locally.
- The QR code contains the phone URL with a short-lived, single-use phone token.
- The phone page submits one subscription to `POST /api/submit`.
- The TV polls `GET /api/poll` with its receiver Bearer token and saves the received subscription through the encrypted subscription store.

The phone page is limited to sending a subscription. It does not expose app settings, editing, or deletion.

Android client endpoint configured in source:
`https://rokhou-cinema-pairing.rokhoualin.workers.dev`

**Deployment and real-device status:** the repository contains the Worker source and Android client integration, but this documentation does not assert that the deployed Worker matches the current source or that cross-network transfer has passed a real-device test. Those must be verified separately before release.

## Deploy or update the Worker

From this directory:

```sh
npm install
npx wrangler login
npx wrangler deploy
```

The Worker uses the Durable Object binding `PAIRING_SESSIONS`, configured in `wrangler.jsonc`, with the SQLite Durable Object migration declared there. Confirm the migration succeeds and use the exact workers.dev URL printed by Wrangler. If it differs from the Android endpoint above, update the Android endpoint deliberately and test it before release.

## Worker endpoints

- `POST /api/session` creates a short-lived session and returns a phone URL plus a receiver token to the TV.
- `GET /?session=<id>&token=<phone-token>` serves the phone add-subscription page.
- `POST /api/submit?session=<id>&token=<phone-token>` accepts one subscription.
- `GET /api/poll?session=<id>` requires `Authorization: Bearer <receiver-token>` and returns the subscription once.

Supported input types are Xtream, Stalker, M3U, and M3U8. M3U8 is normalized to the app's internal M3U type.

## Validation before release

1. Run `npm test` in this directory.
2. Deploy the Worker and confirm the Durable Object migration succeeds.
3. Verify session creation, expiry, invalid tokens, duplicate submissions, and one-time polling.
4. Test a disposable subscription from a phone on a different internet connection than the TV.
5. Confirm the TV saves the subscription and can load its catalogue.
6. Verify credentials are not exposed in logs or URLs.
