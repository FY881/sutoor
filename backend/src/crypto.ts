// WebCrypto helpers — identical behaviour in Cloudflare Workers and Node 22 (tests).

const enc = new TextEncoder();

export function b64(bytes: ArrayBuffer | Uint8Array): string {
  const u = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let s = "";
  for (let i = 0; i < u.length; i++) s += String.fromCharCode(u[i]);
  return btoa(s);
}

export function unb64(s: string): Uint8Array<ArrayBuffer> {
  try {
    const clean = s.replace(/-/g, "+").replace(/_/g, "/").replace(/\s/g, "");
    const pad = clean.length % 4 === 0 ? clean : clean + "=".repeat(4 - (clean.length % 4));
    const bin = atob(pad);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  } catch {
    return new Uint8Array(0);
  }
}

export function hex(bytes: ArrayBuffer | Uint8Array): string {
  const u = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  return Array.from(u, (b) => b.toString(16).padStart(2, "0")).join("");
}

export async function sha256hex(data: string | Uint8Array<ArrayBuffer>): Promise<string> {
  const d = typeof data === "string" ? enc.encode(data) : data;
  return hex(await crypto.subtle.digest("SHA-256", d));
}

export function randomToken(bytes = 32): string {
  const u = new Uint8Array(bytes);
  crypto.getRandomValues(u);
  return b64(u).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

/** Verify an Ed25519 signature. publicKey = raw 32 bytes (base64), sig = 64 bytes (base64). Never throws. */
export async function verifyEd25519(publicKeyB64: string, message: string, sigB64: string): Promise<boolean> {
  try {
    const pk = unb64(publicKeyB64);
    const sig = unb64(sigB64);
    if (pk.length !== 32 || sig.length !== 64) return false;
    const key = await crypto.subtle.importKey("raw", pk, { name: "Ed25519" }, false, ["verify"]);
    return await crypto.subtle.verify({ name: "Ed25519" }, key, sig, enc.encode(message));
  } catch {
    return false;
  }
}

/** Constant-time string compare (pairing codes / token hashes). */
export function safeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let r = 0;
  for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}

/** Stable JSON (sorted keys, undefined dropped) — the admin app implements the same function for signatures. */
export function canonicalJson(v: unknown): string {
  if (v === null || v === undefined || typeof v !== "object") return JSON.stringify(v ?? null);
  if (Array.isArray(v)) return "[" + v.map(canonicalJson).join(",") + "]";
  const o = v as Record<string, unknown>;
  return "{" + Object.keys(o).filter((k) => o[k] !== undefined).sort().map((k) => JSON.stringify(k) + ":" + canonicalJson(o[k])).join(",") + "}";
}

/** Deterministic 0..99 bucket for staged rollouts. */
export async function bucket(seed: string): Promise<number> {
  const u = new Uint8Array(await crypto.subtle.digest("SHA-256", enc.encode(seed)));
  return ((u[0] << 8) | u[1]) % 100;
}
