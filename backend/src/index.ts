// Cloudflare Worker entry: every request goes to ONE SQLite-backed Durable Object ("main") so config, audit chain
// and rate limits are strongly consistent. Free plan: Workers 100k req/day, SQLite DOs included.
import { DurableObject } from "cloudflare:workers";
import { Core, type Env as CoreEnv } from "./core";
import { doSql } from "./sql";

export interface Env extends CoreEnv {
  SUTOOR: DurableObjectNamespace<SutoorControl>;
}

export class SutoorControl extends DurableObject<Env> {
  private core: Core;
  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    this.core = new Core(doSql(ctx.storage.sql), env);
  }
  async fetch(req: Request): Promise<Response> {
    return this.core.handle(req);
  }
  /** #196 Cron Trigger entry (RPC, not reachable over HTTP): rollups, pruning, alert evaluation, A/B auto-stop. */
  async cron(): Promise<string> {
    return JSON.stringify(await this.core.cron());
  }
}

const FAIL_OPEN = { ok: false, failOpen: true, error: "backend_unavailable" };

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    const url = new URL(req.url);
    try {
      const stub = env.SUTOOR.get(env.SUTOOR.idFromName("main"));
      return await stub.fetch(req);
    } catch {
      // The reader must keep working: public endpoints never surface an error that could block reading.
      if (url.pathname.startsWith("/v1/")) return new Response(JSON.stringify(FAIL_OPEN), { status: 200, headers: { "content-type": "application/json" } });
      return new Response(JSON.stringify({ ok: false, error: "unavailable" }), { status: 503, headers: { "content-type": "application/json" } });
    }
  },
  async scheduled(_event: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    const stub = env.SUTOOR.get(env.SUTOOR.idFromName("main"));
    ctx.waitUntil(stub.cron().then(() => undefined, () => undefined));
  },
} satisfies ExportedHandler<Env>;
