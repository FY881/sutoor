/** Minimal SQL surface shared by the Durable Object (ctx.storage.sql) and the Node test harness (node:sqlite). */
export interface Sql {
  all<T = Record<string, unknown>>(query: string, ...params: unknown[]): T[];
  run(query: string, ...params: unknown[]): void;
}

/** Adapter for Cloudflare's SqlStorage (Durable Object, SQLite backend). */
export function doSql(storage: { exec: (q: string, ...p: any[]) => { toArray(): unknown[] } }): Sql {
  return {
    all: <T>(q: string, ...p: unknown[]) => storage.exec(q, ...p).toArray() as T[],
    run: (q: string, ...p: unknown[]) => { storage.exec(q, ...p).toArray(); },
  };
}

export const SCHEMA = [
  `CREATE TABLE IF NOT EXISTS docs (coll TEXT NOT NULL, id TEXT NOT NULL, json TEXT NOT NULL, updated INTEGER NOT NULL, PRIMARY KEY (coll, id))`,
  `CREATE TABLE IF NOT EXISTS audit (seq INTEGER PRIMARY KEY, ts INTEGER NOT NULL, actor TEXT NOT NULL, action TEXT NOT NULL, coll TEXT, doc_id TEXT, reason TEXT NOT NULL, before TEXT, after TEXT, ref INTEGER, prev TEXT NOT NULL, hash TEXT NOT NULL)`,
  // Append-only: the database itself refuses UPDATE and DELETE on the audit table.
  `CREATE TRIGGER IF NOT EXISTS audit_no_update BEFORE UPDATE ON audit BEGIN SELECT RAISE(ABORT, 'audit log is append-only'); END`,
  `CREATE TRIGGER IF NOT EXISTS audit_no_delete BEFORE DELETE ON audit BEGIN SELECT RAISE(ABORT, 'audit log is append-only'); END`,
  `CREATE TABLE IF NOT EXISTS metrics (day TEXT NOT NULL, key TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, key))`,
  `CREATE TABLE IF NOT EXISTS seen (day TEXT NOT NULL, h TEXT NOT NULL, vc INTEGER, PRIMARY KEY (day, h))`,
  `CREATE TABLE IF NOT EXISTS bstat (bid TEXT NOT NULL, h TEXT NOT NULL, kind TEXT NOT NULL, PRIMARY KEY (bid, h, kind))`,
  `CREATE TABLE IF NOT EXISTS nonces (nonce TEXT PRIMARY KEY, ts INTEGER NOT NULL)`,
  // #180 crash breakdown: counters only (format × version × Android SDK × device model), never content.
  `CREATE TABLE IF NOT EXISTS crash (day TEXT NOT NULL, format TEXT NOT NULL, vc INTEGER NOT NULL, sdk INTEGER NOT NULL, model TEXT NOT NULL, kind TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, format, vc, sdk, model, kind))`,
  // #192 AI gateway: per-install (hashed) daily request counter.
  `CREATE TABLE IF NOT EXISTS quota (day TEXT NOT NULL, h TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, h))`,
];
