// V2-1 RBAC: role × route matrix, invites, staff grants, the two-person rule, signed audit verification, rollback perms.
import { describe, it, expect, beforeEach } from "vitest";
import { createRequire } from "node:module";
import { Core, canonicalRequest } from "../src/core";
import { b64, canonicalJson, sha256hex } from "../src/crypto";
import { ROLES, ROLE_PERMS, ROUTE_PERMS, inviteHash, inviteProofMessage, type Role } from "../src/rbac";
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
const DAY = 86400_000;
let clock = 0;
const now = () => clock;
let n = 0;
type Dev = { id: string; pub: string; key: CryptoKey };

async function newDevice(id: string): Promise<Dev> {
  const kp = (await crypto.subtle.generateKey({ name: "Ed25519" }, true, ["sign", "verify"])) as CryptoKeyPair;
  return { id, pub: b64(await crypto.subtle.exportKey("raw", kp.publicKey)), key: kp.privateKey };
}
const sign = async (key: CryptoKey, msg: string) => b64(await crypto.subtle.sign({ name: "Ed25519" }, key, new TextEncoder().encode(msg)));

async function admin(core: Core, dev: Dev, method: string, path: string, body?: unknown, reason = "rbac test") {
  const raw = body === undefined ? "" : JSON.stringify(body);
  const nonce = "nonce_" + (++n).toString().padStart(12, "0");
  const reauth = String(clock - 1000);
  const sig = await sign(dev.key, canonicalRequest(method, path, clock, nonce, reauth, await sha256hex(raw)));
  const headers = { "x-sutoor-device": dev.id, "x-sutoor-ts": String(clock), "x-sutoor-nonce": nonce, "x-sutoor-sig": sig, "x-sutoor-reauth": reauth, "x-sutoor-reason": reason };
  const res = await core.handle(new Request(BASE + path, { method, headers, body: method === "GET" ? undefined : raw }));
  return { status: res.status, body: (await res.json()) as any };
}

async function accept(core: Core, code: string, dev: Dev, opts: { badProof?: boolean } = {}) {
  const h = await inviteHash(code);
  const sig = await sign(dev.key, inviteProofMessage(h, dev.id, dev.pub) + (opts.badProof ? "x" : ""));
  const res = await core.handle(new Request(BASE + "/admin/invites/accept", {
    method: "POST", headers: { "cf-connecting-ip": "10.0.0." + (++n % 250) },
    body: JSON.stringify({ code, deviceId: dev.id, publicKey: dev.pub, sig, label: "test " + dev.id }),
  }));
  return { status: res.status, body: (await res.json()) as any };
}

/** Owner invites `role`, a fresh device accepts. Returns the member device + member id. */
async function join(core: Core, owner: Dev, role: Exclude<Role, "owner">): Promise<{ dev: Dev; id: string }> {
  const inv = await admin(core, owner, "POST", "/admin/invites", { role, name: role + " member" }, "invite " + role);
  expect(inv.status, JSON.stringify(inv.body)).toBe(200);
  const dev = await newDevice("dev_" + role + "_" + (++n).toString().padStart(6, "0"));
  const a = await accept(core, inv.body.code, dev);
  expect(a.status, JSON.stringify(a.body)).toBe(200);
  return { dev, id: a.body.member.id };
}

async function setup() {
  clock = Date.UTC(2026, 10, 14, 10, 0, 0);
  const core = new Core(memSql(), { OWNER_PAIR_CODE: "pair-code-123456" }, now);
  const owner = await newDevice("dev_owner_0001");
  const r = await core.handle(new Request(BASE + "/admin/pair", { method: "POST", body: JSON.stringify({ code: "pair-code-123456", deviceId: owner.id, publicKey: owner.pub, label: "Omar phone" }) }));
  expect(r.status).toBe(200);
  return { core, owner };
}
const MAINT_ON = { config: { maintenance: { on: true, messageAr: "صيانة", messageEn: "Maintenance", until: null } } };

describe("RBAC route matrix (6 roles × every ROUTE_PERMS entry)", () => {
  it("403 exactly when the role lacks the route's permission", async () => {
    const { core, owner } = await setup();
    const devs: Partial<Record<Role, Dev>> = { owner };
    for (const r of ["gm", "sales", "content", "support", "analyst"] as const) devs[r] = (await join(core, owner, r)).dev;
    // precondition for POST /admin/agents/health/run (it answers 403 no_active_grant without an agent grant)
    const grant = { id: "grant_health_01", agent: "health", scopes: ["read:dashboard"], exp: clock + 7 * DAY, issuedAt: clock };
    const ownerSig = await sign(owner.key, "SUTOOR-GRANT-v1\n" + canonicalJson({ ...grant, deviceId: owner.id }));
    expect((await admin(core, owner, "POST", "/admin/grants", { grant, ownerSig }, "health agent")).status).toBe(200);
    const wrong: string[] = [];
    for (const role of ROLES) {
      for (const rp of ROUTE_PERMS) {
        clock += 600; // stay well under the per-device rate limit
        const res = await admin(core, devs[role]!, rp.m, rp.sample, rp.m === "GET" ? undefined : rp.body ?? {});
        const has = role === "owner" || rp.perm === "self" || (ROLE_PERMS[role] as readonly string[]).includes(rp.perm);
        if ((res.status === 403) === has) wrong.push(`${role} ${rp.m} ${rp.sample} → ${res.status} ${res.body.error}`);
        if (res.status >= 500) wrong.push(`${role} ${rp.m} ${rp.sample} → 5xx ${res.body.message}`);
      }
    }
    expect(wrong).toEqual([]);
  }, 60_000);

  it("unlisted admin routes are denied to members (default deny) but reach the owner", async () => {
    const { core, owner } = await setup();
    const { dev } = await join(core, owner, "gm");
    expect((await admin(core, dev, "GET", "/admin/not-a-route")).status).toBe(403);
    expect((await admin(core, owner, "GET", "/admin/not-a-route")).status).toBe(404);
  });
});

describe("invites", () => {
  let core: Core; let owner: Dev;
  beforeEach(async () => ({ core, owner } = await setup()));

  it("one-time, device-bound: works once, second use and bad proof fail", async () => {
    const inv = await admin(core, owner, "POST", "/admin/invites", { role: "support", name: "Sara" }, "hire support");
    expect(inv.status).toBe(200);
    expect(inv.body.code).toMatch(/^[0-9A-Z]{4}(-[0-9A-Z]{4}){3}$/);
    const bad = await accept(core, inv.body.code, await newDevice("dev_badproof_01"), { badProof: true });
    expect(bad.status).toBe(401);
    expect(bad.body.error).toBe("bad_device_proof");
    const dev = await newDevice("dev_support_0001");
    const ok = await accept(core, inv.body.code, dev);
    expect(ok.status).toBe(200);
    expect(ok.body.member.role).toBe("support");
    const me = await admin(core, dev, "GET", "/admin/me");
    expect(me.body.principal).toMatchObject({ kind: "member", role: "support" });
    const again = await accept(core, inv.body.code, await newDevice("dev_second_0001"));
    expect(again.status).toBe(403);
    expect(again.body.ok).toBe(false);
    expect((await accept(core, "AAAA-BBBB-CCCC-DDDD", await newDevice("dev_guess_00001"))).status).toBe(403);
    const list = await admin(core, owner, "GET", "/admin/invites");
    expect(list.body.invites[0].status).toBe("used");
  });

  it("an expired invite fails; members cannot invite above their rank", async () => {
    const inv = await admin(core, owner, "POST", "/admin/invites", { role: "analyst", ttlHours: 1 }, "short invite");
    clock += 2 * 3600_000;
    expect((await accept(core, inv.body.code, await newDevice("dev_late_000001"))).body.error).toBe("invite_expired");
    const gm = await join(core, owner, "gm");
    expect((await admin(core, gm.dev, "POST", "/admin/invites", { role: "gm" }, "another gm")).status).toBe(403);
    expect((await admin(core, gm.dev, "POST", "/admin/invites", { role: "sales" }, "sales hire")).status).toBe(200);
  });
});

describe("staff grants", () => {
  it("add a permission, expire it, revoke instantly; refuse non-grantable or >90d", async () => {
    const { core, owner } = await setup();
    const sup = await join(core, owner, "support");
    expect((await admin(core, sup.dev, "GET", "/admin/dashboard")).status).toBe(403);
    const g = await admin(core, owner, "POST", "/admin/staff-grants", { memberId: sup.id, perms: ["dashboard.read"], exp: clock + DAY }, "on-call day");
    expect(g.status).toBe(200);
    expect((await admin(core, sup.dev, "GET", "/admin/dashboard")).status).toBe(200);
    clock += DAY + 1000;
    expect((await admin(core, sup.dev, "GET", "/admin/dashboard")).status).toBe(403);
    const g2 = await admin(core, owner, "POST", "/admin/staff-grants", { memberId: sup.id, perms: ["dashboard.read"], exp: clock + 7 * DAY }, "on-call week");
    expect((await admin(core, sup.dev, "GET", "/admin/dashboard")).status).toBe(200);
    expect((await admin(core, owner, "DELETE", "/admin/staff-grants/" + g2.body.grant.id, undefined, "done early")).status).toBe(200);
    expect((await admin(core, sup.dev, "GET", "/admin/dashboard")).status).toBe(403);
    const bad = [
      [{ perms: ["prices.write"], exp: clock + DAY }, 403],
      [{ perms: ["members.manage"], exp: clock + DAY }, 403],
      [{ perms: ["dashboard.read"], exp: clock + 91 * DAY }, 400],
      [{ perms: ["dashboard.read"], exp: clock - 1 }, 400],
      [{ perms: [], exp: clock + DAY }, 400],
    ] as const;
    for (const [b, st] of bad) expect((await admin(core, owner, "POST", "/admin/staff-grants", { memberId: sup.id, ...b }, "bad grant")).status).toBe(st);
  });
});

describe("two-person rule", () => {
  it("non-owner danger → 202; same device refused; owner from another device executes", async () => {
    const { core, owner } = await setup();
    const gm = await join(core, owner, "gm");
    const r = await admin(core, gm.dev, "PUT", "/admin/config", MAINT_ON, "outage");
    expect(r.status).toBe(202);
    expect(r.body.approval).toMatchObject({ kind: "killswitch", status: "pending" });
    expect((await admin(core, owner, "GET", "/admin/config")).body.config.maintenance.on).toBe(false);
    const self = await admin(core, gm.dev, "POST", `/admin/approvals/${r.body.approval.id}/approve`, {}, "me too");
    expect(self.status).toBe(403);
    expect(self.body.error).toBe("same_device");
    const ok = await admin(core, owner, "POST", `/admin/approvals/${r.body.approval.id}/approve`, {}, "confirmed outage");
    expect(ok.status).toBe(200);
    expect(ok.body.approval.status).toBe("executed");
    expect((await admin(core, owner, "GET", "/admin/config")).body.config.maintenance.on).toBe(true);
    expect((await admin(core, owner, "POST", `/admin/approvals/${r.body.approval.id}/approve`, {}, "twice")).status).toBe(409);
  });

  it("a non-owner price change needs the owner (not the GM)", async () => {
    const { core, owner } = await setup();
    const gm = await join(core, owner, "gm");
    const sales = await join(core, owner, "sales");
    const r = await admin(core, sales.dev, "PUT", "/admin/plus", { plus: { trialDays: 14 } }, "longer trial");
    expect(r.status).toBe(202);
    expect(r.body.approval).toMatchObject({ kind: "price", approver: "owner" });
    const byGm = await admin(core, gm.dev, "POST", `/admin/approvals/${r.body.approval.id}/approve`, {}, "fine by me");
    expect(byGm.body.error).toBe("owner_approval_required");
    const byOwner = await admin(core, owner, "POST", `/admin/approvals/${r.body.approval.id}/approve`, {}, "approved");
    expect(byOwner.status).toBe(200);
    expect((await admin(core, owner, "GET", "/admin/config")).body.plus.trialDays).toBe(14);
  });

  it("auto mode: owner alone executes and the audit entry is marked waived", async () => {
    const { core, owner } = await setup();
    const r = await admin(core, owner, "PUT", "/admin/config", MAINT_ON, "emergency");
    expect(r.status).toBe(200);
    const a = await admin(core, owner, "GET", "/admin/audit");
    const e = a.body.entries.find((x: any) => x.seq === r.body.seq);
    expect(e.sig.twoPerson).toBe("waived:no_second_approver");
    expect(a.body.chain.ok).toBe(true);
  });

  it("strict mode: owner alone is blocked (pending, cannot self-approve)", async () => {
    const { core, owner } = await setup();
    expect((await admin(core, owner, "PUT", "/admin/rbac/settings", { settings: { twoPerson: "strict" } }, "strict mode")).status).toBe(200);
    const r = await admin(core, owner, "PUT", "/admin/config", MAINT_ON, "emergency");
    expect(r.status).toBe(202);
    expect((await admin(core, owner, "GET", "/admin/config")).body.config.maintenance.on).toBe(false);
    expect((await admin(core, owner, "POST", `/admin/approvals/${r.body.approval.id}/approve`, {}, "self")).body.error).toBe("same_device");
  });
});

describe("audit verification", () => {
  it("signed entries verify; a tampered entry is detected", async () => {
    const { core, owner } = await setup();
    const gm = await join(core, owner, "gm");
    const w = await admin(core, owner, "PUT", "/admin/versions/r1", { rule: { action: "warn", minVc: 1 } }, "nudge");
    const p = await admin(core, gm.dev, "PUT", "/admin/config", MAINT_ON, "outage");
    expect((await admin(core, owner, "POST", `/admin/approvals/${p.body.approval.id}/approve`, {}, "confirmed")).status).toBe(200);
    const v = await admin(core, owner, "GET", "/admin/audit/verify");
    expect(v.body.verify).toMatchObject({ ok: true, badSignatures: [] });
    expect(v.body.verify.signed).toBeGreaterThan(3);
    const sql = (core as any).sql as Sql;
    sql.run("DROP TRIGGER audit_no_update");
    const row = sql.all<any>("SELECT sig FROM audit WHERE seq = ?", w.body.seq)[0];
    const env = JSON.parse(row.sig); env.p = "/admin/versions/evil";
    sql.run("UPDATE audit SET sig = ? WHERE seq = ?", JSON.stringify(env), w.body.seq);
    const t = await admin(core, owner, "GET", "/admin/audit/verify");
    expect(t.body.verify.ok).toBe(false);
    expect(t.body.verify.chain.brokenAt).toBe(w.body.seq);
    expect(t.body.verify.badSignatures).toContain(w.body.seq);
  });

  it("a tampered reason breaks the hash chain", async () => {
    const { core, owner } = await setup();
    const w = await admin(core, owner, "PUT", "/admin/versions/r1", { rule: { action: "warn", minVc: 1 } }, "nudge");
    const sql = (core as any).sql as Sql;
    sql.run("DROP TRIGGER audit_no_update");
    sql.run("UPDATE audit SET reason = 'nothing happened' WHERE seq = ?", w.body.seq);
    const t = await admin(core, owner, "GET", "/admin/audit/verify");
    expect(t.body.verify.ok).toBe(false);
    expect(t.body.verify.chain.brokenAt).toBe(w.body.seq);
  });
});

describe("rollback permissions", () => {
  it("needs audit.rollback and the write permission of the entry's collection", async () => {
    const { core, owner } = await setup();
    const gm = await join(core, owner, "gm");
    const an = await join(core, owner, "analyst");
    const v = await admin(core, owner, "PUT", "/admin/versions/r1", { rule: { action: "warn", minVc: 1 } }, "nudge");
    const pr = await admin(core, owner, "PUT", "/admin/promos/RAMADAN", { promo: { days: 30 } }, "promo");
    expect((await admin(core, an.dev, "POST", `/admin/audit/${v.body.seq}/rollback`, {}, "undo")).status).toBe(403);
    expect((await admin(core, gm.dev, "POST", `/admin/audit/${v.body.seq}/rollback`, {}, "undo")).status).toBe(200);
    const denied = await admin(core, gm.dev, "POST", `/admin/audit/${pr.body.seq}/rollback`, {}, "undo");
    expect(denied.status).toBe(403);
    expect(denied.body.perm).toBe("promos.write");
    await admin(core, owner, "POST", "/admin/staff-grants", { memberId: gm.id, perms: ["promos.write"], exp: clock + DAY }, "promo week");
    expect((await admin(core, gm.dev, "POST", `/admin/audit/${pr.body.seq}/rollback`, {}, "undo")).status).toBe(200);
  });
});
