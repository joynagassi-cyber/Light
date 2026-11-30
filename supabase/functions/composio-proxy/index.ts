import { createRemoteJWKSet, jwtVerify } from "npm:jose@5";

/**
 * Light — passerelle Composio.
 * La clé COMPOSIO_API_KEY vit uniquement dans les secrets Supabase du projet.
 * Chaque appelant doit présenter un jeton Firebase ID valide (aud = FIREBASE_PROJECT_ID) ;
 * l'identité Composio (user_id) est dérivée du jeton vérifié (sub), jamais du client.
 * Déployée avec verify_jwt = false ; l'auth est assurée ici (Firebase, pas Supabase).
 */
const COMPOSIO_API_KEY = Deno.env.get("COMPOSIO_API_KEY") ?? "";
const FIREBASE_PROJECT_ID = Deno.env.get("FIREBASE_PROJECT_ID") ?? "";
const BASE = "https://backend.composio.dev/api/v3.1";

const JWKS = createRemoteJWKSet(
  new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"),
);

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const TOOL_SLUG_REGEX = /^[A-Z0-9_]{3,80}$/;
const ALLOWED_TOOLKITS = new Set(["googlesuper", "notion"]);
const ALLOWED_PREFIXES = ["NOTION_", "GOOGLESUPER_"];
const MAX_RESULT_CHARS = 3000;

function jsonResponse(status: number, data: unknown): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS_HEADERS, "Content-Type": "application/json" },
  });
}

async function firebaseUid(req: Request): Promise<Response | string> {
  const auth = req.headers.get("authorization") ?? "";
  const token = auth.toLowerCase().startsWith("bearer ") ? auth.slice(7).trim() : "";
  if (!token) return jsonResponse(401, { success: false, error: "Jeton Firebase manquant." });
  if (!FIREBASE_PROJECT_ID) {
    return jsonResponse(500, { success: false, error: "FIREBASE_PROJECT_ID n'est pas configuré dans la passerelle." });
  }
  try {
    const { payload } = await jwtVerify(token, JWKS, {
      issuer: `https://securetoken.google.com/${FIREBASE_PROJECT_ID}`,
      audience: FIREBASE_PROJECT_ID,
    });
    if (typeof payload.sub !== "string" || payload.sub.length === 0) {
      return jsonResponse(401, { success: false, error: "Jeton Firebase sans identifiant (sub)." });
    }
    return payload.sub;
  } catch {
    return jsonResponse(401, { success: false, error: "Jeton Firebase invalide ou expiré." });
  }
}

function extractItems(body: any): any[] {
  if (!body) return [];
  const direct = body?.items ?? body?.connected_accounts ?? body?.auth_configs ?? body?.accounts;
  if (Array.isArray(direct)) return direct;
  const dataItems = body?.data?.items ?? body?.data?.connected_accounts ?? body?.data?.auth_configs;
  if (Array.isArray(dataItems)) return dataItems;
  if (Array.isArray(body?.data)) return body.data;
  return [];
}

function extractError(body: any): string | null {
  if (!body?.error) return null;
  const err = body.error;
  return typeof err === "string" ? err : JSON.stringify(err).slice(0, 500);
}

async function composio(path: string, init: RequestInit = {}): Promise<[number, any]> {
  const resp = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      "x-api-key": COMPOSIO_API_KEY,
      "Accept": "application/json",
      "Content-Type": "application/json",
    },
  });
  const text = await resp.text();
  let parsed: any = null;
  try {
    parsed = JSON.parse(text);
  } catch {
    parsed = { raw: text.slice(0, 400) };
  }
  return [resp.status, parsed];
}

function toolkitFromSlug(entry: any): string {
  const t = entry?.toolkit;
  if (t && typeof t === "object") {
    return String(t.slug ?? t.name ?? t.toolkit_slug ?? "").toLowerCase();
  }
  if (typeof t === "string") return t.toLowerCase();
  return String(entry?.toolkit_slug ?? entry?.appName ?? "").toLowerCase();
}

async function handleListConnectedAccounts(uid: string): Promise<Response> {
  const [code, body] = await composio(
    `/connected_accounts?user_ids=${encodeURIComponent(uid)}&statuses=ACTIVE`,
  );
  if (code < 200 || code > 299) {
    return jsonResponse(502, { success: false, error: `Composio a répondu HTTP ${code} (liste des comptes).` });
  }
  const accounts = extractItems(body)
    .map((entry: any) => {
      const id = typeof entry?.id === "string" ? entry.id : "";
      if (!id) return null;
      return {
        id,
        toolkit: toolkitFromSlug(entry),
        status: String(entry?.status ?? "UNKNOWN").toUpperCase(),
      };
    })
    .filter(Boolean);
  return jsonResponse(200, { success: true, accounts });
}

async function findAuthConfigId(toolkit: string): Promise<string> {
  const [code, body] = await composio(`/auth_configs?toolkit_slug=${encodeURIComponent(toolkit)}&limit=20`);
  if (code < 200 || code > 299) {
    throw new Error(`Composio a répondu HTTP ${code} pour les auth configs (${toolkit}).`);
  }
  const candidates = extractItems(body);
  const usable = candidates.find((entry: any) => {
    const match = toolkitFromSlug(entry);
    const status = String(entry?.status ?? entry?.enabled ?? "").toUpperCase();
    const id = entry?.id;
    return typeof id === "string" && id &&
      (match === "" || match === toolkit) &&
      (status === "" || status === "ENABLED" || status === "ACTIVE" || status === "TRUE");
  }) ?? candidates.find((entry: any) => typeof entry?.id === "string" && entry.id);
  if (!usable) {
    throw new Error(`Aucune auth config pour « ${toolkit} ». Créez-en une dans le dashboard Composio (Auth Configs → ${toolkit}).`);
  }
  return usable.id as string;
}

async function handleConnectLink(uid: string, toolkitRaw: unknown, callbackUrlRaw: unknown): Promise<Response> {
  const toolkit = String(toolkitRaw ?? "").toLowerCase().trim();
  if (!ALLOWED_TOOLKITS.has(toolkit)) {
    return jsonResponse(400, { success: false, error: "Connecteur non pris en charge." });
  }
  let callbackUrl = String(callbackUrlRaw ?? "");
  try {
    const parsed = new URL(callbackUrl);
    if (parsed.protocol !== "light:") throw new Error("schéma interdit");
    callbackUrl = parsed.toString();
  } catch {
    return jsonResponse(400, { success: false, error: "callback_url invalide (schéma light:// requis)." });
  }
  try {
    const authConfigId = await findAuthConfigId(toolkit);
    const [code, body] = await composio("/connected_accounts/link", {
      method: "POST",
      body: JSON.stringify({ user_id: uid, auth_config_id: authConfigId, callback_url: callbackUrl }),
    });
    if (code < 200 || code > 299) {
      const detail = extractError(body) ?? JSON.stringify(body).slice(0, 300);
      return jsonResponse(502, { success: false, error: `Composio a refusé le lien (HTTP ${code}) : ${detail}` });
    }
    const find = (obj: any, keys: string[]): string | null => {
      for (const key of keys) {
        const v = obj?.[key];
        if (typeof v === "string" && v.startsWith("http")) return v;
      }
      return null;
    };
    const keys = ["redirect_url", "redirectUrl", "url", "link_url", "connect_url"];
    const redirectUrl = find(body, keys) ?? find(body?.data, keys) ?? find(body?.link, keys) ?? find(body?.connected_account, keys) ??
      (typeof body?.link_token === "string" ? `https://connect.composio.dev/link/${body.link_token}` : null);
    if (!redirectUrl) {
      return jsonResponse(502, { success: false, error: "Réponse Composio sans URL de redirection." });
    }
    return jsonResponse(200, { success: true, authConfigId, redirectUrl });
  } catch (e) {
    return jsonResponse(502, { success: false, error: e instanceof Error ? e.message : "Lien de connexion impossible." });
  }
}

async function handleExecuteTool(uid: string, body: any, restrictToAllowlist: boolean): Promise<Response> {
  const toolSlug = String(body?.toolSlug ?? "").trim().toUpperCase();
  if (!TOOL_SLUG_REGEX.test(toolSlug)) {
    return jsonResponse(400, { success: false, error: "Slug d'outil invalide." });
  }
  if (restrictToAllowlist && !ALLOWED_PREFIXES.some((p) => toolSlug.startsWith(p)) && toolSlug !== "COMPOSIO_SEARCH_TOOLS") {
    return jsonResponse(403, { success: false, error: "Outil hors de la liste autorisée (NOTION_*, GOOGLESUPER_*, COMPOSIO_SEARCH_TOOLS)." });
  }
  const args = body?.arguments && typeof body.arguments === "object" ? body.arguments : {};
  const connectedAccountId = typeof body?.connectedAccountId === "string" && body.connectedAccountId.trim() ? body.connectedAccountId.trim() : null;
  const [code, parsed] = await composio(`/tools/execute/${toolSlug}`, {
    method: "POST",
    body: JSON.stringify({
      user_id: uid,
      version: "latest",
      ...(connectedAccountId ? { connected_account_id: connectedAccountId } : {}),
      arguments: args,
    }),
  });
  if (code < 200 || code > 299) {
    return jsonResponse(200, {
      success: false,
      httpStatus: code,
      tool: toolSlug,
      error: `Composio a répondu HTTP ${code}. ${JSON.stringify(parsed).slice(0, 300)}`,
    });
  }
  const error = extractError(parsed);
  const successful = parsed?.successful === true || (error === null && parsed?.successful !== false);
  return jsonResponse(200, {
    success: successful && error === null,
    tool: toolSlug,
    ...(error ? { error: error.slice(0, 500) } : {}),
    result: JSON.stringify(parsed).slice(0, MAX_RESULT_CHARS),
  });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS_HEADERS });
  if (req.method !== "POST") return jsonResponse(405, { success: false, error: "POST requis." });
  if (!COMPOSIO_API_KEY) {
    return jsonResponse(500, { success: false, error: "COMPOSIO_API_KEY n'est pas configuré dans la passerelle." });
  }
  let body: any;
  try {
    body = await req.json();
  } catch {
    return jsonResponse(400, { success: false, error: "Corps JSON invalide." });
  }
  const uid = await firebaseUid(req);
  if (uid instanceof Response) return uid;

  switch (body?.action) {
    case "health":
      return jsonResponse(200, { success: true, configured: true });
    case "listConnectedAccounts":
      return await handleListConnectedAccounts(uid);
    case "connectLink":
      return await handleConnectLink(uid, body?.toolkit, body?.callbackUrl);
    case "searchTools":
      return await handleExecuteTool(uid, { toolSlug: "COMPOSIO_SEARCH_TOOLS", arguments: { query: String(body?.query ?? "").trim().slice(0, 300) } }, false);
    case "executeTool":
      return await handleExecuteTool(uid, body, true);
    default:
      return jsonResponse(400, { success: false, error: "action inconnue." });
  }
});
