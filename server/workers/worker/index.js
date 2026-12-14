// The JavaScript the Workers runtime requires around the Kotlin backend (plan 05b): a stateless Worker that
// forwards every request to the one Durable Object, and the Durable Object class that hands each request,
// WebSocket event and alarm to `WorkerServer` (src/jsMain). The rules all live in Kotlin; keep this file thin.
import { DurableObject } from "cloudflare:workers";
import { WorkerServer } from "./kotlin/ajedrez-worker.mjs";

/** Moves and events are tiny; nothing legitimate comes close (as the Ktor host's frame limit). */
const MAX_BODY_BYTES = 64 * 1024;
const JSON_HEADERS = { "Content-Type": "application/json; charset=UTF-8" };

export class ServerObject extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.server = new WorkerServer(ctx, env);
    ctx.blockConcurrencyWhile(async () => this.server.start());
  }

  async fetch(request) {
    const url = new URL(request.url);
    if (url.pathname === "/v1/events") return this.openEvents(url);
    if (url.pathname === "/v1/admin/backup" || url.pathname === "/v1/admin/restore") {
      return this.adminBackup(request, url.pathname);
    }
    const length = Number(request.headers.get("Content-Length") ?? "0");
    if (length > MAX_BODY_BYTES) return error(413, "bad_request");
    const body = ["GET", "HEAD", "OPTIONS"].includes(request.method) ? null : await request.text();
    if (body !== null && body.length > MAX_BODY_BYTES) return error(413, "bad_request");
    const answer = this.server.handle({
      method: request.method,
      path: url.pathname,
      query: Object.fromEntries(url.searchParams),
      headers: Object.fromEntries(request.headers),
      body,
      clientAddress: request.headers.get("CF-Connecting-IP") ?? "",
    });
    await this.scheduleAlarm();
    const status = answer.status;
    return new Response(status === 204 ? null : answer.body, { status, headers: answer.headers });
  }

  /** `WS /v1/events?ticket=…`, with the Hibernation API: the object can sleep while sockets stay open. */
  async openEvents(url) {
    const [client, server] = Object.values(new WebSocketPair());
    const accepted = this.server.acceptSocket(url.searchParams.get("ticket") ?? "");
    if (accepted === null) {
      server.accept();
      server.close(1008, "unauthorized");
      return new Response(null, { status: 101, webSocket: client });
    }
    this.ctx.acceptWebSocket(server, accepted.tags);
    server.serializeAttachment(accepted.attachment);
    server.send(accepted.ready);
    await this.scheduleAlarm();
    return new Response(null, { status: 101, webSocket: client });
  }

  // The app sends nothing that matters on the stream.
  async webSocketMessage() {}

  async webSocketClose(ws, code, reason) {
    this.server.socketClosed(ws.deserializeAttachment());
    try {
      ws.close(code, reason);
    } catch {
      // Already closed.
    }
    await this.scheduleAlarm();
  }

  async webSocketError(ws) {
    this.server.socketClosed(ws.deserializeAttachment());
    await this.scheduleAlarm();
  }

  async alarm() {
    const backup = this.server.alarm();
    if (backup !== null && this.env.BACKUPS) {
      await this.env.BACKUPS.put(this.server.backupKey(), backup, {
        httpMetadata: { contentType: "application/sql; charset=UTF-8" },
      });
    }
    await this.scheduleAlarm();
  }

  async scheduleAlarm() {
    const next = this.server.nextAlarm();
    if (next === null) {
      await this.ctx.storage.deleteAlarm();
    } else if ((await this.ctx.storage.getAlarm()) !== next) {
      await this.ctx.storage.setAlarm(next);
    }
  }

  /**
   * `POST /v1/admin/backup` writes a backup to R2 now; `POST /v1/admin/restore?key=…` loads one into a new,
   * empty object. Both need the admin token.
   */
  async adminBackup(request, path) {
    if (request.method !== "POST") return error(404, "not_found");
    if (!this.server.isAdmin(request.headers.get("Authorization"))) return error(401, "unauthorized");
    if (!this.env.BACKUPS) return error(404, "not_found");
    if (path === "/v1/admin/backup") {
      const key = this.server.backupKey();
      await this.env.BACKUPS.put(key, this.server.backupNow());
      return Response.json({ key });
    }
    const key = new URL(request.url).searchParams.get("key");
    const object = key ? await this.env.BACKUPS.get(key) : null;
    if (object === null) return error(404, "not_found");
    this.server.restore(await object.text());
    return Response.json({ restored: key });
  }
}

function error(status, code) {
  return new Response(JSON.stringify({ error: code }), { status, headers: JSON_HEADERS });
}

export default {
  /** Every request goes to the one object holding the database, in the EU (`JURISDICTION`, docs/SAFETY_PRIVACY.md). */
  async fetch(request, env) {
    const namespace = env.JURISDICTION ? env.SERVER.jurisdiction(env.JURISDICTION) : env.SERVER;
    return namespace.get(namespace.idFromName("main")).fetch(request);
  },
};
