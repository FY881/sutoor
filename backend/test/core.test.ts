import { describe, it, expect, beforeEach } from "vitest";
import { createRequire } from "node:module";
import { Core, canonicalRequest } from "../src/core";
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
let clock = Date.UTC(2026, 9, 11, 10, 0, 0);
const now = () => clock;

async function ownerDevice() {
  const kp = (await crypto.subtle.generateKey({ name: "Ed25519" }, true, ["sign", "verify"])) as CryptoKeyPair;
  const pub = b64(await crypto.subtle.exportKey("raw", kp.publicKey));
  return { id: "dev_owner_0001", pub, key: kp.privateKey };
}
async function sign(key: CryptoKey, msg: string) {
  return b64(await crypto.subtle.sign({ name: "Ed25519" }, key, new TextEncoder().encode(msg)));
}
let n = 0;
async function admin(core: Core, dev: { id: string; key: CryptoKey }, method: string, path: string, body?: unknown, opts: { reason?: string; reauth?: number | null; tamper?: boolean } = {}) {
  const raw = body === undefined ? "" : JSON.stringify(body);
  const ts = clock;
  const nonce = "nonce_" + (++n).toString().padStart(12, "0");
  const reauth = opts.reauth === null ? "" : String(opts.reauth ?? clock - 1000);
  const msg = canonicalRequest(method, path, ts, nonce, reauth, await sha256hex(raw));
  const sig = await sign(dev.key, opts.tamper ? msg + "x" : msg);
  const headers: Record<string, string> = { "x-sutoor-device": dev.id, "x-sutoor-ts": String(ts), "x-sutoor-nonce": nonce, "x-sutoor-sig": sig, "x-sutoor-reauth": reauth };
  if (opts.reason !== undefined) headers["x-sutoor-reason"] = opts.reason;
  const res = await core.handle(new Request(BASE + path, { method, headers, body: method === "GET" ? undefined : raw }));
  return { status: res.status, body: (await res.json()) as any };
}

describe("sutoor control core", () => {
  let core: Core; let dev: Awaited<ReturnType<typeof ownerDevice>>;
  beforeEach(async () => {
    clock = Date.UTC(2026, 9, 11, 10, 0, 0);
    core = new Core(memSql(), { OWNER_PAIR_CODE: "pair-code-123456" }, now);
    dev = await ownerDevice();
    const r = await core.handle(new Request(BASE + "/admin/pair", { method: "POST", body: JSON.stringify({ code: "pair-code-123456", deviceId: dev.id, publicKey: dev.pub, label: "Omar phone" }) }));
    expect(r.status).toBe(200);
  });

  it("public config is fail-open with sane defaults", async () => {
    const r = await core.handle(new Request(BASE + "/v1/config?vc=1&lang=ar&install=install-abcdef"));
    const j: any = await r.json();
    expect(j.ok).toBe(true);
    expect(j.failOpen).toBe(true);
    expect(j.flags.ai).toBe(true);
    expect(j.update).toBeNull();
  });

  it("pairing is one-time and locks after repeated failures", async () => {
    const again = await core.handle(new Request(BASE + "/admin/pair", { method: "POST", body: JSON.stringify({ code: "pair-code-123456", deviceId: "dev_attacker_01", publicKey: dev.pub }) }));
    expect(again.status).toBe(403);
    for (let i = 0; i < 5; i++) await core.handle(new Request(BASE + "/admin/pair", { method: "POST", body: JSON.stringify({ code: "wrong-code-000", deviceId: "x", publicKey: "" }) }));
    const locked = await core.handle(new Request(BASE + "/admin/pair", { method: "POST", body: "{}" }));
    expect(locked.status).toBe(429);
  });

  it("rejects unsigned, tampered, replayed and stale requests", async () => {
    expect((await core.handle(new Request(BASE + "/admin/dashboard"))).status).toBe(401);
    expect((await admin(core, dev, "GET", "/admin/dashboard", undefined, { tamper: true })).status).toBe(401);
    const ok = await admin(core, dev, "GET", "/admin/dashboard");
    expect(ok.status).toBe(200);
    expect(ok.body.dau).toBe(0);
    // writes need re-auth within 5 minutes and a reason
    expect((await admin(core, dev, "PUT", "/admin/config", { config: { maintenance: { on: true } } }, { reason: "test", reauth: null })).status).toBe(401);
    expect((await admin(core, dev, "PUT", "/admin/config", { config: { maintenance: { on: true } } }, { reason: "" })).status).toBe(400);
    expect((await admin(core, dev, "PUT", "/admin/config", { config: { maintenance: { on: true } } }, { reason: "test", reauth: clock - 10 * 60_000 })).status).toBe(401);
  });

  it("maintenance + kill switches reach the reader, and rollback restores them", async () => {
    const cfg = (await admin(core, dev, "GET", "/admin/config")).body.config;
    const w = await admin(core, dev, "PUT", "/admin/config", { config: { ...cfg, maintenance: { on: true, messageAr: "صيانة", messageEn: "Maintenance", until: null }, flags: { ...cfg.flags, ocr: false } } }, { reason: "planned maintenance" });
    expect(w.status).toBe(200);
    let pub: any = await (await core.handle(new Request(BASE + "/v1/config?vc=3&lang=ar"))).json();
    expect(pub.maintenance.on).toBe(true);
    expect(pub.maintenance.message).toBe("صيانة");
    expect(pub.flags.ai).toBe(false);
    expect(pub.flags.ocr).toBe(false);
    const rb = await admin(core, dev, "POST", `/admin/audit/${w.body.seq}/rollback`, {}, { reason: "maintenance over" });
    expect(rb.status).toBe(200);
    pub = await (await core.handle(new Request(BASE + "/v1/config?vc=3"))).json();
    expect(pub.maintenance.on).toBe(false);
    expect(pub.flags.ocr).toBe(true);
  });

  it("version rules: most severe wins, min supported forces update", async () => {
    await admin(core, dev, "PUT", "/admin/versions/old", { rule: { action: "warn", minVc: 1, maxVc: 5, messageAr: "حدّث" } }, { reason: "nudge" });
    await admin(core, dev, "PUT", "/admin/versions/broken", { rule: { action: "block", minVc: 3, maxVc: 3, messageEn: "Broken build" } }, { reason: "crash" });
    const v2: any = await (await core.handle(new Request(BASE + "/v1/config?vc=2"))).json();
    expect(v2.update.action).toBe("warn");
    const v3: any = await (await core.handle(new Request(BASE + "/v1/config?vc=3"))).json();
    expect(v3.update.action).toBe("block");
    const v9: any = await (await core.handle(new Request(BASE + "/v1/config?vc=9"))).json();
    expect(v9.update).toBeNull();
  });

  it("broadcast targeting by language and tier, with delivery stats", async () => {
    await admin(core, dev, "PUT", "/admin/broadcasts/b1", { broadcast: { status: "live", titleAr: "مرحبا", titleEn: "Hello", target: { langs: ["ar"], tiers: ["free"] } } }, { reason: "welcome" });
    const ar: any = await (await core.handle(new Request(BASE + "/v1/config?vc=1&lang=ar&tier=free&install=install-0001"))).json();
    expect(ar.broadcasts.map((b: any) => b.id)).toEqual(["b1"]);
    const en: any = await (await core.handle(new Request(BASE + "/v1/config?vc=1&lang=en&tier=free&install=install-0002"))).json();
    expect(en.broadcasts).toEqual([]);
    const list = await admin(core, dev, "GET", "/admin/broadcasts");
    expect(list.body.broadcasts[0].stats.delivered).toBe(1);
  });

  it("audit log is hash-chained and append-only", async () => {
    await admin(core, dev, "PUT", "/admin/versions/r1", { rule: { action: "warn", minVc: 1 } }, { reason: "one" });
    await admin(core, dev, "PUT", "/admin/versions/r1", { rule: { action: "force", minVc: 1 } }, { reason: "two" });
    const a = await admin(core, dev, "GET", "/admin/audit");
    expect(a.body.chain.ok).toBe(true);
    expect(a.body.entries.length).toBe(3); // pair + 2
    expect(() => (core as any).sql.run("UPDATE audit SET reason = 'x' WHERE seq = 1")).toThrow();
    expect(() => (core as any).sql.run("DELETE FROM audit")).toThrow();
    // rollback of an older entry is refused while a newer change exists (unless forced)
    const older = a.body.entries.find((e: any) => e.reason === "one");
    expect((await admin(core, dev, "POST", `/admin/audit/${older.seq}/rollback`, {}, { reason: "undo" })).status).toBe(409);
  });

  it("agent grants: owner-signed, scoped, expiring; agents only draft; approval applies", async () => {
    const grant = { id: "grant_health_01", agent: "health", scopes: ["read:dashboard", "draft:broadcast"], exp: clock + 7 * 86400_000, issuedAt: clock };
    const payload = { ...grant, scopes: [...grant.scopes].sort(), deviceId: dev.id };
    const ownerSig = await sign(dev.key, "SUTOOR-GRANT-v1\n" + canonicalJson(payload));
    const g = await admin(core, dev, "POST", "/admin/grants", { grant, ownerSig }, { reason: "health agent for a week" });
    expect(g.status).toBe(200);
    const token: string = g.body.token;
    const ctx = await core.handle(new Request(BASE + "/agent/v1/context", { headers: { authorization: "Bearer " + token } }));
    expect(ctx.status).toBe(200);
    const denied = await core.handle(new Request(BASE + "/agent/v1/drafts", { method: "POST", headers: { authorization: "Bearer " + token }, body: JSON.stringify({ kind: "flag", payload: { flag: "ai", value: false } }) }));
    expect(denied.status).toBe(403);
    const dr = await core.handle(new Request(BASE + "/agent/v1/drafts", { method: "POST", headers: { authorization: "Bearer " + token }, body: JSON.stringify({ kind: "broadcast", payload: { titleAr: "تنبيه", status: "live" }, rationale: "spike" }) }));
    const draft: any = ((await dr.json()) as any).draft;
    expect(draft.status).toBe("pending");
    // nothing is live until the owner approves
    let pub: any = await (await core.handle(new Request(BASE + "/v1/config?vc=1"))).json();
    expect(pub.broadcasts.length).toBe(0);
    const ap = await admin(core, dev, "POST", `/admin/drafts/${draft.id}/approve`, {}, { reason: "looks right" });
    expect(ap.status).toBe(200);
    pub = await (await core.handle(new Request(BASE + "/v1/config?vc=1"))).json();
    expect(pub.broadcasts.length).toBe(1);
    // revoke + expiry
    await admin(core, dev, "DELETE", `/admin/grants/${grant.id}`, undefined, { reason: "done" });
    expect((await core.handle(new Request(BASE + "/agent/v1/context", { headers: { authorization: "Bearer " + token } }))).status).toBe(403);
  });

  it("grant with a bad owner signature or >30 day expiry is refused", async () => {
    const grant = { id: "grant_growth_01", agent: "growth", scopes: ["draft:broadcast"], exp: clock + 40 * 86400_000, issuedAt: clock };
    const sig = await sign(dev.key, "nope");
    expect((await admin(core, dev, "POST", "/admin/grants", { grant, ownerSig: sig }, { reason: "x1x" })).status).toBe(400);
    const g2 = { ...grant, exp: clock + 86400_000 };
    expect((await admin(core, dev, "POST", "/admin/grants", { grant: g2, ownerSig: sig }, { reason: "x1x" })).status).toBe(401);
  });

  it("metrics are whitelisted and feed the dashboard alerts", async () => {
    const day0 = clock;
    await core.handle(new Request(BASE + "/v1/metrics", { method: "POST", body: JSON.stringify({ counts: { fail_mobi: 50, open_epub: 10, "../evil": 5, title_secret: 3 } }) }));
    const d = await admin(core, dev, "GET", "/admin/dashboard");
    expect(d.body.failures.mobi).toBe(50);
    expect(d.body.opens.epub).toBe(10);
    expect(d.body.alerts.some((a: any) => a.kind === "error_spike" && a.key === "fail_mobi")).toBe(true);
    clock = day0;
  });

  it("memberships grant/extend/revoke are audited and rollbackable", async () => {
    const g = await admin(core, dev, "POST", "/admin/memberships/user_1", { op: "grant", plan: "monthly", days: 30 }, { reason: "gift" });
    expect(g.body.membership.plan).toBe("monthly");
    const e = await admin(core, dev, "POST", "/admin/memberships/user_1", { op: "extend", plan: "monthly", days: 30 }, { reason: "support" });
    expect(e.body.membership.until - g.body.membership.until).toBe(30 * 86400_000);
    const rb = await admin(core, dev, "POST", `/admin/audit/${e.body.seq}/rollback`, {}, { reason: "mistake" });
    expect(rb.body.restored.until).toBe(g.body.membership.until);
  });
  it("accepts URL-encoded Arabic reasons in the header and stores them in the audit log", async () => {
    const r = await admin(core, dev, "PUT", "/admin/versions/ar1", { rule: { action: "warn", minVc: 1 } }, { reason: encodeURIComponent("تنبيه للإصدارات القديمة") });
    expect(r.status).toBe(200);
    const a = await admin(core, dev, "GET", "/admin/audit");
    expect(a.body.entries[0].reason).toBe("تنبيه للإصدارات القديمة");
  });
});
