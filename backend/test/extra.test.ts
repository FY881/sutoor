import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { createRequire } from "node:module";
import { Core, canonicalRequest, type Env } from "../src/core";
import { b64, canonicalJson, sha256hex } from "../src/crypto";
import type { Sql } from "../src/sql";

const { DatabaseSync } = createRequire(import.meta.url)("node:sqlite");
function memSql(): Sql {
  const db = new DatabaseSync(":memory:");
  return {
    all: (q: string, ...p: unknown[]) => db.prepare(q).all(...p) as any[],
    run: (q: string, ...p: unknown[]) => { if (p.length) db.prepare(q).run(...p); else db.exec(q); },
  };
}
const BASE = "https://sutoor.test";
let clock = Date.UTC(2026, 9, 12, 10, 0, 0);
const now = () => clock;
let n = 0;
type Dev = { id: string; pub: string; key: CryptoKey };
async function sign(key: CryptoKey, msg: string) { return b64(await crypto.subtle.sign({ name: "Ed25519" }, key, new TextEncoder().encode(msg))); }
async function admin(core: Core, dev: Dev, method: string, path: string, body?: unknown, reason = "test change") {
  const raw = body === undefined ? "" : JSON.stringify(body);
  const nonce = "nonce_" + (++n).toString().padStart(12, "0");
  const reauth = String(clock - 1000);
  const sig = await sign(dev.key, canonicalRequest(method, path, clock, nonce, reauth, await sha256hex(raw)));
  const headers: Record<string, string> = { "x-sutoor-device": dev.id, "x-sutoor-ts": String(clock), "x-sutoor-nonce": nonce, "x-sutoor-sig": sig, "x-sutoor-reauth": reauth, "x-sutoor-reason": reason };
  const res = await core.handle(new Request(BASE + path, { method, headers, body: method === "GET" ? undefined : raw }));
  return { status: res.status, body: (await res.json()) as any };
}
async function pub(core: Core, method: string, path: string, body?: unknown, headers: Record<string, string> = {}) {
  const res = await core.handle(new Request(BASE + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) }));
  return { status: res.status, body: (await res.json()) as any };
}
async function grant(core: Core, dev: Dev, agent: string, scopes: string[]) {
  const g = { id: "grant_" + agent + "_" + (++n), agent, scopes, exp: clock + 7 * 86400_000, issuedAt: clock };
  const ownerSig = await sign(dev.key, "SUTOOR-GRANT-v1\n" + canonicalJson({ ...g, scopes: [...scopes].sort(), deviceId: dev.id }));
  return admin(core, dev, "POST", "/admin/grants", { grant: g, ownerSig }, "grant for test");
}
/** A signed-in Plus account session, created the way /v1/account/session stores it. */
async function fakeSession(core: Core, email = "reader@example.com") {
  const id = "u_" + (await sha256hex("acct:" + email)).slice(0, 16);
  core.writeDoc("users", id, { id, email, tier: "free", devices: 1, lastSeen: clock, syncBytes: 0, suspended: false, sessionsEpoch: 0 });
  const token = "sat_" + id + ".abcdefghijklmnopqrstuvwxyz012345";
  const h = await sha256hex(token);
  core.writeDoc("sessions", h.slice(0, 32), { userId: id, tokenHash: h, epoch: 0, exp: clock + 86400_000 });
  return { id, token, auth: { authorization: "Bearer " + token } };
}

describe("sutoor 1.0 backend additions", () => {
  let core: Core; let dev: Dev; let env: Env;
  const realFetch = globalThis.fetch;
  beforeEach(async () => {
    clock = Date.UTC(2026, 9, 12, 10, 0, 0);
    env = { OWNER_PAIR_CODE: "pair-code-123456" };
    core = new Core(memSql(), env, now);
    const kp = (await crypto.subtle.generateKey({ name: "Ed25519" }, true, ["sign", "verify"])) as CryptoKeyPair;
    dev = { id: "dev_owner_0001", pub: b64(await crypto.subtle.exportKey("raw", kp.publicKey)), key: kp.privateKey };
    const r = await pub(core, "POST", "/admin/pair", { code: "pair-code-123456", deviceId: dev.id, publicKey: dev.pub, label: "Omar phone" });
    expect(r.status).toBe(200);
  });
  afterEach(() => { globalThis.fetch = realFetch; });

  it("#198 closed CORS, body caps and per-IP token bucket", async () => {
    expect((await core.handle(new Request(BASE + "/v1/config", { method: "OPTIONS" }))).status).toBe(403);
    expect((await pub(core, "GET", "/v1/config?vc=1", undefined, { origin: "https://evil.example" })).status).toBe(403);
    expect((await pub(core, "POST", "/v1/feedback", { install: "install-abcdef" }, { "content-length": "999999" })).status).toBe(413);
    let limited = 0;
    for (let i = 0; i < 130; i++) if ((await pub(core, "GET", "/v1/config?vc=1", undefined, { "cf-connecting-ip": "1.2.3.4" })).status === 429) limited++;
    expect(limited).toBeGreaterThan(0);
    const other = await pub(core, "GET", "/v1/config?vc=1", undefined, { "cf-connecting-ip": "5.6.7.8" });
    expect(other.status).toBe(200);
  });

  it("#162 per-version / per-tier overrides are validated and resolved", async () => {
    const bad = await admin(core, dev, "PUT", "/admin/config", { config: { overrides: [{ flag: "nope", value: false }, { flag: "converters", value: false, minVc: 4, maxVc: 4 }, { flag: "ai", value: false, tier: "free" }] } });
    expect(bad.status).toBe(200);
    expect(bad.body.config.overrides).toHaveLength(2);
    expect((await pub(core, "GET", "/v1/config?vc=4&tier=plus")).body.flags.converters).toBe(false);
    expect((await pub(core, "GET", "/v1/config?vc=5&tier=plus")).body.flags.converters).toBe(true);
    expect((await pub(core, "GET", "/v1/config?vc=5&tier=free")).body.flags.ai).toBe(false);
    expect((await pub(core, "GET", "/v1/config?vc=5&tier=plus")).body.flags.ai).toBe(true);
  });

  it("#197 broadcasts and what's new pick the device language, then English, then Arabic", async () => {
    await admin(core, dev, "PUT", "/admin/broadcasts/hello", { broadcast: { status: "live", titleAr: "مرحبًا", titleEn: "Hello", bodyAr: "نص", bodyEn: "Text", i18n: { fr: { title: "Bonjour", body: "Texte" }, xx: { title: "bad" } } } });
    const fr = await pub(core, "GET", "/v1/config?vc=1&lang=fr");
    expect(fr.body.broadcasts[0].title).toBe("Bonjour");
    expect((await pub(core, "GET", "/v1/config?vc=1&lang=de")).body.broadcasts[0].title).toBe("Hello");
    await admin(core, dev, "PUT", "/admin/releases/7", { release: { name: "1.0", notesAr: "ميزات جديدة", notesEn: "New features", i18n: { tr: { notes: "Yeni" } } } });
    await admin(core, dev, "PUT", "/admin/releases/6", { release: { notesAr: "إصلاحات" } });
    const w = await pub(core, "GET", "/v1/whatsnew?vc=7&since=5&lang=tr");
    expect(w.body.entries.map((e: any) => e.notes)).toEqual(["Yeni", "إصلاحات"]);
    expect((await pub(core, "GET", "/v1/whatsnew?vc=7&since=6&lang=ja")).body.entries[0].notes).toBe("New features");
  });

  it("#192 AI gateway: kill switch, not configured, per-install quota, Plus quota with a session", async () => {
    const body = { install: "install-abcdef", task: "summary", system: "s", prompt: "p" };
    expect((await pub(core, "POST", "/v1/ai", body)).body.error).toBe("ai_not_configured");
    env.AI_API_KEY = "k"; env.AI_BASE_URL = "https://ai.example/v1";
    globalThis.fetch = vi.fn(async () => new Response(JSON.stringify({ choices: [{ message: { content: "ملخص" } }] }), { status: 200 })) as any;
    for (let i = 0; i < 3; i++) { const r = await pub(core, "POST", "/v1/ai", body); expect(r.status).toBe(200); expect(r.body.text).toBe("ملخص"); clock += 20_000; }
    const q = await pub(core, "POST", "/v1/ai", body);
    expect(q.status).toBe(429); expect(q.body.error).toBe("quota");
    const s = await fakeSession(core);
    await admin(core, dev, "POST", `/admin/memberships/${s.id}`, { op: "grant", plan: "monthly" });
    expect((await pub(core, "POST", "/v1/ai", body, s.auth)).status).toBe(200);
    await admin(core, dev, "PUT", "/admin/config", { config: { flags: { ai: false } } });
    expect((await pub(core, "POST", "/v1/ai", { ...body, install: "install-zzzzzz" })).body.error).toBe("ai_paused");
  });

  it("#193 promo redemption and #199 self-service deletion keep only an email hash", async () => {
    await admin(core, dev, "PUT", "/admin/promos/LAUNCH", { promo: { plan: "monthly", days: 30, maxUses: 1 } });
    const s = await fakeSession(core);
    expect((await pub(core, "POST", "/v1/redeem", { code: "LAUNCH" })).status).toBe(401);
    const r = await pub(core, "POST", "/v1/redeem", { code: "launch" }, s.auth);
    expect(r.status).toBe(200); expect(r.body.membership.plan).toBe("monthly");
    expect((await pub(core, "POST", "/v1/redeem", { code: "LAUNCH" }, s.auth)).status).toBe(409);
    const s2 = await fakeSession(core, "other@example.com");
    expect((await pub(core, "POST", "/v1/redeem", { code: "LAUNCH" }, s2.auth)).status).toBe(404); // max uses reached
    expect((await pub(core, "GET", "/v1/account/me", undefined, s.auth)).body.user.tier).toBe("plus");
    expect((await pub(core, "POST", "/v1/account/delete", {}, s.auth)).status).toBe(400);
    const d = await pub(core, "POST", "/v1/account/delete", { confirm: "DELETE", install: "install-abcdef" }, s.auth);
    expect(d.status).toBe(200);
    expect(core.getDoc("users", s.id)).toBeNull();
    expect((await pub(core, "GET", "/v1/account/me", undefined, s.auth)).status).toBe(401);
    const audit = await admin(core, dev, "GET", "/admin/audit");
    const e = audit.body.entries.find((x: any) => x.action === "user.self_delete");
    expect(JSON.stringify(e)).not.toContain("reader@example.com");
    expect(audit.body.chain.ok).toBe(true);
    expect((await pub(core, "POST", "/v1/account/session", { idToken: "x" })).body.error).toBe("accounts_not_configured");
    expect((await pub(core, "POST", "/v1/play/verify", {})).status).toBe(501);
  });

  it("#182/#194 pack manifest must be owner-signed, versions only grow, reader gets sig + key", async () => {
    const manifest = { version: 1, packs: [{ id: "font.vazirmatn", kind: "font", name: "Vazirmatn", lang: "fa", url: "https://cdn.example/vazirmatn.zip", sha256: "a".repeat(64), size: 123456, license: "OFL-1.1" }] };
    const clean = { version: 1, packs: [{ ...manifest.packs[0], source: "", minVc: 0 }] };
    const sig = await sign(dev.key, "SUTOOR-PACKS-v1\n" + canonicalJson(clean));
    expect((await admin(core, dev, "PUT", "/admin/packs", { manifest, sig: sig.replace(/^./, (ch) => (ch === "A" ? "B" : "A")) })).status).toBe(401);
    expect((await admin(core, dev, "PUT", "/admin/packs", { manifest: { version: 1, packs: [{ ...manifest.packs[0], url: "http://x" }] }, sig })).status).toBe(400);
    expect((await admin(core, dev, "PUT", "/admin/packs", { manifest, sig })).status).toBe(200);
    expect((await admin(core, dev, "PUT", "/admin/packs", { manifest, sig })).status).toBe(409);
    const p = await pub(core, "GET", "/v1/packs");
    expect(p.body.manifest.packs[0].id).toBe("font.vazirmatn");
    expect(p.body.publicKey).toBe(dev.pub);
    const key = await crypto.subtle.importKey("raw", Buffer.from(p.body.publicKey, "base64"), { name: "Ed25519" }, false, ["verify"]);
    expect(await crypto.subtle.verify({ name: "Ed25519" }, key, Buffer.from(p.body.sig, "base64"), new TextEncoder().encode("SUTOOR-PACKS-v1\n" + canonicalJson(p.body.manifest)))).toBe(true);
    expect((await pub(core, "GET", "/v1/config?vc=1")).body.packsVersion).toBe(1);
  });

  it("#195 feedback inbox is rate limited and never exposes install ids; #180 crash breakdown", async () => {
    const fb = { install: "install-abcdef", vc: 5, sdk: 34, model: "Pixel 8", format: "MOBI", category: "bug", message: "الملف لا يفتح" };
    for (let i = 0; i < 3; i++) expect((await pub(core, "POST", "/v1/feedback", fb)).status).toBe(200);
    expect((await pub(core, "POST", "/v1/feedback", fb)).status).toBe(429);
    const list = await admin(core, dev, "GET", "/admin/feedback");
    expect(list.body.feedback).toHaveLength(3);
    expect(JSON.stringify(list.body)).not.toContain("installHash");
    const id = list.body.feedback[0].id;
    expect((await admin(core, dev, "POST", `/admin/feedback/${id}`, { status: "answered" })).status).toBe(200);
    for (const [format, model] of [["mobi", "Pixel 8"], ["mobi", "Pixel 8"], ["djvu", "SM-A515F"]])
      await pub(core, "POST", "/v1/crash", { install: "install-" + format + "xx", vc: 4, sdk: 33, model, format, kind: "open_fail" });
    const c = await admin(core, dev, "GET", "/admin/crashes?days=7");
    expect(c.body.byFormat[0]).toEqual({ key: "mobi", n: 2 });
    expect(c.body.byModel.map((x: any) => x.key)).toContain("SM-A515F");
    expect((await admin(core, dev, "GET", "/admin/dashboard")).body.crashesToday).toBe(3);
  });

  it("rc3 ai_report: reason whitelisted, note optional, answer kept, install never exposed", async () => {
    const base = { install: "install-aireport1", vc: 103, sdk: 35, model: "Pixel 8", lang: "ar", category: "ai_report", task: "Explain!", answer: "x".repeat(1500) };
    expect((await pub(core, "POST", "/v1/feedback", { ...base, reason: "offensive", message: "" })).status).toBe(200);
    expect((await pub(core, "POST", "/v1/feedback", { ...base, reason: "hack", message: "  غلط  " })).status).toBe(200);
    const list = (await admin(core, dev, "GET", "/admin/feedback")).body.feedback;
    const reps = list.filter((f: any) => f.category === "ai_report");
    expect(reps).toHaveLength(2);
    const off = reps.find((f: any) => f.reason === "offensive");
    expect(off.message).toBe("[offensive]");
    expect(off.task).toBe("explain");
    expect(off.answer).toHaveLength(1000);
    expect(reps.find((f: any) => f.reason === "other").message).toBe("[other] غلط");
    expect(JSON.stringify(list)).not.toContain("installHash");
    // ordinary feedback still needs a message
    expect((await pub(core, "POST", "/v1/feedback", { install: "install-aireport2", category: "bug", message: "" })).status).toBe(400);
  });

  it("#183 experiments assign stable variants and #196 cron auto-stops a failing one", async () => {
    const e = await admin(core, dev, "PUT", "/admin/experiments/new_pager", { experiment: { name: "Pager", variants: [{ name: "a", pct: 50 }, { name: "b", pct: 50 }], status: "running", autoStop: { maxErrRate: 0.1, minSamples: 20 } } });
    expect(e.status).toBe(200);
    expect((await admin(core, dev, "PUT", "/admin/experiments/bad_one", { experiment: { variants: [{ name: "a", pct: 80 }, { name: "b", pct: 80 }] } })).status).toBe(400);
    const v1 = (await pub(core, "GET", "/v1/config?vc=1&install=install-abcdef")).body.experiments.new_pager;
    const v2 = (await pub(core, "GET", "/v1/config?vc=1&install=install-abcdef")).body.experiments.new_pager;
    expect(["a", "b"]).toContain(v1); expect(v2).toBe(v1);
    await pub(core, "POST", "/v1/metrics", { counts: { exp_new_pager_b_ok: 10, exp_new_pager_b_err: 15, exp_new_pager_a_ok: 30 } });
    const out = await core.cron();
    expect(out.experimentsStopped).toEqual(["new_pager"]);
    const list = await admin(core, dev, "GET", "/admin/experiments");
    expect(list.body.experiments[0].status).toBe("stopped");
    expect(list.body.experiments[0].stoppedReason).toContain("variant b");
    expect((await pub(core, "GET", "/v1/config?vc=1&install=install-abcdef")).body.experiments).toEqual({});
  });

  it("#196 cron prunes, rolls up yesterday and stores alerts once; #186 owner alerts endpoint", async () => {
    clock -= 86400_000;
    await pub(core, "GET", "/v1/config?vc=3&install=install-abcdef");
    clock += 86400_000;
    await pub(core, "POST", "/v1/metrics", { counts: { fail_mobi: 50 } });
    const a = await core.cron();
    expect(a.newAlerts).toBe(1);
    expect((await core.cron()).newAlerts).toBe(0);
    expect(core.getDoc<any>("rollups", "2026-10-11").dau).toBe(1);
    const al = await admin(core, dev, "GET", "/admin/alerts?since=0");
    expect(al.body.alerts[0].key).toBe("fail_mobi");
    expect((await admin(core, dev, "GET", "/admin/alerts?since=" + clock)).body.alerts).toHaveLength(0);
  });

  it("#184 coverage report, #185 l10n agent drafts translations that apply on approval", async () => {
    const rep = { generatedAt: "2026-10-12", base: "ar", total: 10, locales: [{ locale: "fr", translated: 9, pct: 90, missing: ["x"] }] };
    expect((await admin(core, dev, "PUT", "/admin/i18n-coverage", { report: rep })).status).toBe(200);
    expect((await admin(core, dev, "GET", "/admin/i18n-coverage")).body.report.locales[0].pct).toBe(90);
    await admin(core, dev, "PUT", "/admin/broadcasts/hello", { broadcast: { status: "live", titleAr: "مرحبًا", titleEn: "Hello" } });
    expect((await admin(core, dev, "POST", "/admin/agents/l10n/run", { target: { coll: "broadcasts", id: "hello" } })).status).toBe(403);
    expect((await grant(core, dev, "l10n", ["draft:translation"])).status).toBe(200);
    const run = await admin(core, dev, "POST", "/admin/agents/l10n/run", { target: { coll: "broadcasts", id: "hello" } });
    expect(run.status).toBe(200);
    const d = run.body.drafts[0];
    expect(d.payload.machine).toBe(false);
    expect(Object.keys(d.payload.i18n)).toHaveLength(15);
    const appr = await admin(core, dev, "POST", `/admin/drafts/${d.id}/approve`, {}, "reviewed");
    expect(appr.status).toBe(200);
    expect(Object.keys(core.getDoc<any>("broadcasts", "hello").i18n)).toContain("ja");
  });

  it("#200 backup snapshot excludes secrets and hashes; #133 install forget", async () => {
    await grant(core, dev, "health", ["read:dashboard"]);
    await pub(core, "GET", "/v1/config?vc=3&install=install-abcdef");
    const b = await admin(core, dev, "GET", "/admin/backup");
    expect(b.status).toBe(200);
    expect(JSON.stringify(b.body.snapshot)).not.toContain("tokenHash");
    expect(b.body.sha256).toBe(await sha256hex(canonicalJson(b.body.snapshot)));
    expect(b.body.snapshot.chain.ok).toBe(true);
    expect((await admin(core, dev, "GET", "/admin/dashboard")).body.dau).toBe(1);
    expect((await pub(core, "POST", "/v1/install/forget", { install: "install-abcdef" })).status).toBe(200);
    expect((await admin(core, dev, "GET", "/admin/dashboard")).body.dau).toBe(0);
  });
});
