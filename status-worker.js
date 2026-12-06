
const ALLOWED_ORIGINS = [
  "https://play-warcontry.com",
  "https://www.play-warcontry.com"
];

const SERVICES = [
  { id: "minecraft", name: "Serveur Minecraft", description: "Connexion au serveur de jeu" },
  { id: "website", name: "Site Internet", description: "play-warcontry.com" },
  { id: "accounts", name: "Worker des comptes", description: "Connexion et authentification" },
  { id: "votes", name: "Worker des votes", description: "Votes et récompenses" }
];

const json = (data, status = 200, headers = {}) =>
  new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...headers
    }
  });

function cors(request) {
  const origin = request.headers.get("Origin") || "";
  return ALLOWED_ORIGINS.includes(origin)
    ? {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Methods": "GET,POST,DELETE,OPTIONS",
        "Access-Control-Allow-Headers": "Content-Type,Authorization",
        "Vary": "Origin"
      }
    : {};
}

async function probe(url, options = {}, fetcher = fetch) {
  try {
    const response = await fetcher(url, {
      headers: {
        "Cache-Control": "no-cache",
        "User-Agent": "WarContryStatusBot/1.0 (https://play-warcontry.com)"
      },
      signal: AbortSignal.timeout(8000)
    });

    const accepted = options.accept401 && response.status === 401;

    return {
      ok: response.ok || accepted,
      detail: accepted
        ? "HTTP 401 · Authentification requise (normal)"
        : "HTTP " + response.status
    };
  } catch {
    return {
      ok: false,
      detail: "Délai dépassé ou service inaccessible"
    };
  }
}

async function probeMinecraft() {
  try {
    const response = await fetch(
      "https://api.mcsrvstat.us/3/play-warcontry.fr",
      {
        headers: {
          "Cache-Control": "no-cache",
          "User-Agent": "WarContryStatusBot/1.0 (https://play-warcontry.com)"
        },
        signal: AbortSignal.timeout(10000)
      }
    );

    if (!response.ok) {
      return {
        ok: false,
        detail: "Service de vérification indisponible (HTTP " + response.status + ")"
      };
    }

    const data = await response.json();

    return {
      ok: data.online === true,
      detail: data.online === true
        ? "En ligne · " + (data.players?.online ?? 0) + " joueur(s) connecté(s)"
        : "Serveur hors ligne ou inaccessible"
    };
  } catch {
    return {
      ok: false,
      detail: "Vérification Minecraft impossible"
    };
  }
}

async function getIncidents(env) {
  try {
    return JSON.parse(await env.STATUS_KV.get("incidents") || "[]");
  } catch {
    return [];
  }
}

async function getOverrides(env) {
  try {
    return JSON.parse(await env.STATUS_KV.get("overrides") || "{}");
  } catch {
    return {};
  }
}

async function handle(request, env) {
  const headers = cors(request);

  if (request.method === "OPTIONS") {
    return new Response(null, { status: 204, headers });
  }

  const url = new URL(request.url);

  if (url.pathname === "/health") {
    return json({ ok: true, service: "warcontry-status" }, 200, headers);
  }

  if (url.pathname === "/status" && request.method === "GET") {
    const [mc, site, accounts, votes] = await Promise.all([
  probeMinecraft(),

  probe("https://play-warcontry.com/"),

  probe(
    "https://warcontry-accounts.mr-mystermm.workers.dev/me",
    { accept401: true },
    (url, init) => env.ACCOUNTS.fetch(url, init)
  ),

  probe(
    "https://warcontry-votes.mr-mystermm.workers.dev/leaderboard",
    {},
    (url, init) => env.VOTES.fetch(url, init)
  )
]);

    const checks = {
      minecraft: mc,
      website: site,
      accounts,
      votes
    };

    const overrides = await getOverrides(env);

    const services = SERVICES.map(service => {
      const check = checks[service.id];
      const override = overrides[service.id];

      return {
        ...service,
        status: override?.status || (
          check.ok
            ? "operational"
            : "outage"
        ),
        detail: override?.message || check.detail,
        manual: Boolean(override)
      };
    });

    return json({
      ok: true,
      checkedAt: new Date().toISOString(),
      services,
      incidents: (await getIncidents(env)).slice(0, 20)
    }, 200, headers);
  }

  if (url.pathname.startsWith("/admin/")) {
    const token = (request.headers.get("Authorization") || "")
      .replace(/^Bearer\s+/i, "");

    if (!env.STATUS_ADMIN_TOKEN || token !== env.STATUS_ADMIN_TOKEN) {
      return json({ ok: false, error: "Non autorisé" }, 401, headers);
    }

    if (!env.STATUS_KV) {
      return json({ ok: false, error: "Binding STATUS_KV manquant" }, 500, headers);
    }

    if (url.pathname === "/admin/override" && request.method === "POST") {
      const body = await request.json().catch(() => null);

      if (
        !body ||
        !SERVICES.some(s => s.id === body.service) ||
        !["operational", "maintenance", "outage", "degraded"].includes(body.status)
      ) {
        return json({ ok: false, error: "Paramètres invalides" }, 400, headers);
      }

      const overrides = await getOverrides(env);

      if (body.status === "operational" && !body.message) {
        delete overrides[body.service];
      } else {
        overrides[body.service] = {
          status: body.status,
          message: String(body.message || "").slice(0, 240),
          updatedAt: new Date().toISOString()
        };
      }

      await env.STATUS_KV.put("overrides", JSON.stringify(overrides));

      const incidents = await getIncidents(env);
      incidents.unshift({
        title: SERVICES.find(s => s.id === body.service).name,
        message: String(body.message || "Statut mis à jour").slice(0, 240),
        status: body.status,
        createdAt: new Date().toISOString()
      });

      await env.STATUS_KV.put("incidents", JSON.stringify(incidents.slice(0, 50)));

      return json({ ok: true }, 200, headers);
    }

    if (url.pathname === "/admin/incident" && request.method === "POST") {
      const body = await request.json().catch(() => null);

      if (
        !body ||
        !body.title ||
        !body.message ||
        !["operational", "maintenance", "outage", "degraded"].includes(body.status)
      ) {
        return json({ ok: false, error: "Paramètres invalides" }, 400, headers);
      }

      const incidents = await getIncidents(env);

      incidents.unshift({
        title: String(body.title).slice(0, 120),
        message: String(body.message).slice(0, 500),
        status: body.status,
        createdAt: new Date().toISOString()
      });

      await env.STATUS_KV.put("incidents", JSON.stringify(incidents.slice(0, 50)));

      return json({ ok: true }, 200, headers);
    }

    if (url.pathname === "/admin/incident" && request.method === "DELETE") {
      await env.STATUS_KV.put("incidents", "[]");
      return json({ ok: true }, 200, headers);
    }
  }

  return json({ ok: false, error: "Route introuvable" }, 404, headers);
}

export default {
  async fetch(request, env) {
    try {
      return await handle(request, env);
    } catch (e) {
      return json({
        ok: false,
        error: "Erreur interne"
      }, 500, cors(request));
    }
  }
};
