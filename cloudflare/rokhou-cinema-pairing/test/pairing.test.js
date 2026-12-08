import test from "node:test";
import assert from "node:assert/strict";
import { PairingSession } from "../src/index.js";

function makeSession() {
  const values = new Map();
  const storage = {
    async get(key) { return values.get(key); },
    async put(key, value) { values.set(key, structuredClone(value)); },
    async deleteAll() { values.clear(); },
    async setAlarm() {}
  };
  const session = new PairingSession({ storage });
  return { session, storage };
}

async function initialize(session, phone = "phone-secret", receiver = "receiver-secret") {
  const response = await session.fetch(new Request("https://do/init", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ phone, receiver, expires: Date.now() + 60_000 })
  }));
  assert.equal(response.status, 200);
}

test("accepts one valid Xtream subscription and returns it once to the TV", async () => {
  const { session, storage } = makeSession();
  await initialize(session);
  const submit = await session.fetch(new Request("https://do/submit?token=phone-secret", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      name: "Test IPTV",
      type: "Xtream",
      address: "https://provider.example:8443",
      username: "demo",
      password: "secret"
    })
  }));
  assert.equal(submit.status, 200);
  assert.deepEqual(await submit.json(), { ok: true });

  const poll = await session.fetch(new Request("https://do/poll", {
    headers: { authorization: "Bearer receiver-secret" }
  }));
  const result = await poll.json();
  assert.equal(result.pending, false);
  assert.equal(result.subscription.type, "Xtream");
  assert.equal(result.subscription.username, "demo");

  const secondPoll = await session.fetch(new Request("https://do/poll", {
    headers: { authorization: "Bearer receiver-secret" }
  }));
  assert.equal(secondPoll.status, 410);
  assert.equal(await storage.get("s"), undefined);
});

test("rejects invalid schemes and embedded URL credentials", async () => {
  for (const address of ["ftp://provider.example/list.m3u", "https://user:pass@provider.example"]) {
    const { session } = makeSession();
    await initialize(session);
    const response = await session.fetch(new Request("https://do/submit?token=phone-secret", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ name: "Bad", type: "M3U", address })
    }));
    assert.equal(response.status, 400);
    assert.equal((await response.json()).error, "invalid_subscription");
  }
});

test("rejects an oversized submission body", async () => {
  const { session } = makeSession();
  await initialize(session);
  const response = await session.fetch(new Request("https://do/submit?token=phone-secret", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ name: "x".repeat(17_000), type: "M3U", address: "https://provider.example/list.m3u" })
  }));
  assert.equal(response.status, 413);
  assert.equal((await response.json()).error, "body_too_large");
});

test("rejects reused or incorrect phone tokens", async () => {
  const { session } = makeSession();
  await initialize(session);
  const response = await session.fetch(new Request("https://do/submit?token=wrong", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ name: "Test", type: "M3U", address: "https://provider.example/list.m3u" })
  }));
  assert.equal(response.status, 403);
  assert.equal((await response.json()).error, "invalid_or_used_code");
});

test("rejects malformed JSON without storing subscription data", async () => {
  const { session, storage } = makeSession();
  await initialize(session);
  const response = await session.fetch(new Request("https://do/submit?token=phone-secret", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: "{"
  }));
  assert.equal(response.status, 400);
  assert.equal((await response.json()).error, "invalid_json");
  assert.equal((await storage.get("s")).used, false);
});


test("serves the phone pairing form without leaking QR tokens through referrers", async () => {
  const { session } = makeSession();
  await initialize(session);
  const response = await session.fetch(new Request("https://do/form?token=phone-secret"));
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("referrer-policy"), "no-referrer");
  assert.equal(response.headers.get("x-content-type-options"), "nosniff");
  assert.match(await response.text(), /Envoyez uniquement un abonnement/);
});

test("TV session endpoint creates a Durable Object session and returns a phone QR URL", async () => {
  const { default: worker } = await import("../src/index.js");
  let initialized = null;
  const env = {
    PAIRING_SESSIONS: {
      idFromName(name) { return name; },
      get(id) {
        return {
          async fetch(url, init) {
            initialized = { id, url, init };
            return new Response("OK", { status: 200 });
          }
        };
      }
    }
  };

  const response = await worker.fetch(new Request("https://rokhou-cinema-pairing.rokhoualin.workers.dev/api/session", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: "{}"
  }), env);
  assert.equal(response.status, 200);
  const result = await response.json();
  assert.match(result.session, /^[0-9a-f-]{36}$/i);
  assert.equal(typeof result.receiver, "string");
  assert.ok(result.receiver.length >= 40);
  assert.ok(result.expires > Date.now());
  const phoneUrl = new URL(result.phoneUrl);
  assert.equal(phoneUrl.origin, "https://rokhou-cinema-pairing.rokhoualin.workers.dev");
  assert.equal(phoneUrl.searchParams.get("session"), result.session);
  assert.ok(phoneUrl.searchParams.get("token"));
  assert.equal(initialized.id, result.session);
  assert.equal(initialized.url, "https://do/init");
  assert.equal(initialized.init.method, "POST");
  assert.equal(JSON.parse(initialized.init.body).receiver, result.receiver);
});
