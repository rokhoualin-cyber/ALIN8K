// ROKHOU CINEMA phone pairing Worker: QR sessions are short-lived and single-use.

const TTL = 10 * 60 * 1000;
const MAX_SUBMISSION_BYTES = 16 * 1024;

async function readLimitedBody(request, limit) {
  const declared = Number(request.headers.get("content-length") || 0);
  if (declared > limit) throw new RangeError("body_too_large");
  if (!request.body) return "";
  const reader = request.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > limit) {
        await reader.cancel();
        throw new RangeError("body_too_large");
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const joined = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    joined.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder().decode(joined);
}

const json = (data, status = 200) =>
  new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store"
    }
  });

function token() {
  const b = crypto.getRandomValues(new Uint8Array(32));
  return btoa(String.fromCharCode(...b))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

export default {
  async fetch(request, env) {
    const u = new URL(request.url);

    if (request.method === "POST" && u.pathname === "/api/session") {
      const session = crypto.randomUUID();
      const phone = token();
      const receiver = token();
      const expires = Date.now() + TTL;

      const stub = env.PAIRING_SESSIONS.get(
        env.PAIRING_SESSIONS.idFromName(session)
      );

      const r = await stub.fetch("https://do/init", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ phone, receiver, expires })
      });

      if (!r.ok) return json({ error: "session_creation_failed" }, 500);

      return json({
        session,
        receiver,
        expires,
        phoneUrl:
          u.origin +
          "/?session=" + encodeURIComponent(session) +
          "&token=" + encodeURIComponent(phone)
      });
    }

    if (
      request.method === "GET" &&
      u.pathname === "/" &&
      !u.searchParams.has("session")
    ) {
      return new Response(
        "ROKHOU CINEMA Pairing service is online. Create a pairing session from your TV app.",
        {
          status: 200,
          headers: {
            "content-type": "text/plain; charset=utf-8",
            "cache-control": "no-store"
          }
        }
      );
    }

    const session = u.searchParams.get("session");

    if (!session || !/^[0-9a-f-]{36}$/i.test(session)) {
      return new Response("Not found", { status: 404 });
    }

    const stub = env.PAIRING_SESSIONS.get(
      env.PAIRING_SESSIONS.idFromName(session)
    );

    if (request.method === "GET" && u.pathname === "/") {
      return stub.fetch(
        "https://do/form?token=" +
        encodeURIComponent(u.searchParams.get("token") || "")
      );
    }

    if (request.method === "POST" && u.pathname === "/api/submit") {
      if (!request.headers.get("content-type")?.toLowerCase().includes("application/json")) {
        return json({ error: "json_required" }, 415);
      }
      let body;
      try {
        body = await readLimitedBody(request, MAX_SUBMISSION_BYTES);
      } catch (error) {
        return json({ error: error instanceof RangeError ? "body_too_large" : "invalid_body" }, error instanceof RangeError ? 413 : 400);
      }
      return stub.fetch(
        "https://do/submit?token=" +
        encodeURIComponent(u.searchParams.get("token") || ""),
        {
          method: "POST",
          headers: { "content-type": "application/json" },
          body
        }
      );
    }

    if (request.method === "GET" && u.pathname === "/api/poll") {
      return stub.fetch("https://do/poll", {
        headers: {
          authorization: request.headers.get("authorization") || ""
        }
      });
    }

    return new Response("Not found", { status: 404 });
  }
};

export class PairingSession {
  constructor(ctx) {
    this.ctx = ctx;
  }

  async fetch(request) {
    const u = new URL(request.url);
    const state = await this.ctx.storage.get("s");

    if (request.method === "POST" && u.pathname === "/init") {
      if (state) return new Response("Conflict", { status: 409 });

      const x = await request.json();

      await this.ctx.storage.put("s", {
        phone: x.phone,
        receiver: x.receiver,
        expires: x.expires,
        used: false,
        subscription: null
      });

      await this.ctx.storage.setAlarm(x.expires);
      return new Response("OK");
    }

    if (!state || Date.now() >= state.expires) {
      await this.ctx.storage.deleteAll();
      return json({ error: "expired" }, 410);
    }

    if (request.method === "GET" && u.pathname === "/form") {
      if (u.searchParams.get("token") !== state.phone || state.used) {
        return new Response(
          "QR code invalide, expiré ou déjà utilisé.",
          { status: 403 }
        );
      }

      const page = `<!doctype html>
<html lang="fr">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>ROKHOU CINEMA</title>
<style>
*{box-sizing:border-box}
body{margin:0;padding:22px;background:#080d20;color:white;font:16px Arial}
main{max-width:520px;margin:24px auto;background:#141b35;padding:24px;border-radius:20px}
h2{color:#e7c66a}
label{display:block;margin:14px 0 6px}
input,select{width:100%;padding:14px;border-radius:10px;border:1px solid #455276;background:#0b1228;color:white;font-size:16px}
button{margin-top:22px;width:100%;padding:15px;border:0;border-radius:10px;background:#e7c66a;font-weight:bold;font-size:16px}
small{color:#aab4d0}
</style>
<main>
<h2>ROKHOU CINEMA</h2>
<p>Envoyez uniquement un abonnement vers votre téléviseur. Cette page ne permet ni modification, ni suppression, ni contrôle de l’application.</p>
<form id="subscription-form">
<label>Nom de l’abonnement</label>
<input name="name" required maxlength="80">
<label>Format</label>
<select name="type">
<option>Xtream</option>
<option>Stalker</option>
<option>M3U</option>
<option>M3U8</option>
</select>
<label>Adresse du serveur / URL M3U / portail</label>
<input name="address" required maxlength="2048">
<label>Nom d’utilisateur / MAC</label>
<input name="username" maxlength="256">
<label>Mot de passe</label>
<input name="password" type="password" maxlength="256">
<button type="submit">Envoyer l’abonnement</button>
<p id="status"><small>Code à usage unique • expiration après 10 minutes.</small></p>
</form>
</main>
<script>
const subscriptionForm = document.getElementById('subscription-form');
const statusElement = document.getElementById('status');
subscriptionForm.addEventListener('submit', async event => {
  event.preventDefault();
  const submitButton = subscriptionForm.querySelector('button[type="submit"]');
  submitButton.disabled = true;
  statusElement.textContent = 'Envoi en cours…';
  try {
    const params = new URLSearchParams(window.location.search);
    const session = params.get('session');
    const token = params.get('token');
    if (!session || !token) throw new Error('Lien QR incomplet ou invalide.');
    const response = await fetch('/api/submit?session=' + encodeURIComponent(session) +
      '&token=' + encodeURIComponent(token), {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify(Object.fromEntries(new FormData(subscriptionForm)))
    });
    const result = await response.json();
    if (!response.ok) throw new Error(result.error || 'Échec de l’envoi.');
    document.querySelector('main').innerHTML =
      '<h2>Abonnement envoyé ✓</h2><p>Retournez à votre téléviseur ROKHOU CINEMA.</p>';
  } catch (error) {
    statusElement.textContent = 'Erreur : ' + (error.message || 'Échec de l’envoi.');
    submitButton.disabled = false;
  }
});
</script>
</html>`;

      return new Response(page, {
        headers: {
          "content-type": "text/html; charset=utf-8",
          "cache-control": "no-store",
          "referrer-policy": "no-referrer",
          "x-content-type-options": "nosniff"
        }
      });
    }

    if (request.method === "POST" && u.pathname === "/submit") {
      if (u.searchParams.get("token") !== state.phone || state.used) {
        return json({ error: "invalid_or_used_code" }, 403);
      }

      let x;
      try {
        const raw = await readLimitedBody(request, MAX_SUBMISSION_BYTES);
        x = JSON.parse(raw);
        if (!x || typeof x !== "object" || Array.isArray(x)) throw new Error("invalid_object");
      } catch (error) {
        return json({ error: error instanceof RangeError ? "body_too_large" : "invalid_json" }, error instanceof RangeError ? 413 : 400);
      }

      const name = String(x.name || "").trim().slice(0, 80);
      const type = String(x.type || "");
      const address = String(x.address || "").trim().slice(0, 2048);
      const username = String(x.username || "").trim().slice(0, 256);
      const password = String(x.password || "").slice(0, 256);

      let parsedAddress;
      try {
        parsedAddress = new URL(address);
      } catch {
        return json({ error: "invalid_subscription" }, 400);
      }
      if (
        !name ||
        !address ||
        !["Xtream", "Stalker", "M3U", "M3U8"].includes(type) ||
        !["http:", "https:"].includes(parsedAddress.protocol) ||
        !parsedAddress.hostname ||
        parsedAddress.username ||
        parsedAddress.password
      ) {
        return json({ error: "invalid_subscription" }, 400);
      }

      if (type === "Xtream" && (!username || !password)) {
        return json({ error: "xtream_credentials_required" }, 400);
      }

      if (type === "Stalker" && !username) {
        return json({ error: "stalker_mac_required" }, 400);
      }

      state.subscription = {
        name,
        type: type === "M3U8" ? "M3U" : type,
        address,
        username,
        password
      };

      state.used = true;
      state.phone = null;

      await this.ctx.storage.put("s", state);
      return json({ ok: true });
    }

    if (request.method === "GET" && u.pathname === "/poll") {
      if (
        request.headers.get("authorization") !==
        "Bearer " + state.receiver
      ) {
        return json({ error: "unauthorized" }, 401);
      }

      if (!state.subscription) return json({ pending: true });

      const subscription = state.subscription;
      await this.ctx.storage.deleteAll();

      return json({ pending: false, subscription });
    }

    return new Response("Not found", { status: 404 });
  }

  async alarm() {
    await this.ctx.storage.deleteAll();
  }
}
