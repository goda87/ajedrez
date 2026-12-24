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
    const shape = requestShape(request, url, null);
    if (url.pathname === "/v1/events") return this.openEvents(request, url, shape);
    if (url.pathname === "/v1/admin/backup" || url.pathname === "/v1/admin/restore") {
      return this.adminBackup(request, url, shape);
    }
    let body = null;
    if (!["GET", "HEAD", "OPTIONS"].includes(request.method)) {
      body = await readBody(request);
      if (body === null) return respond(this.server.refuse(shape, 413, "bad_request"));
    }
    const answer = this.server.handle({ ...shape, body });
    await this.scheduleAlarm();
    return respond(answer);
  }

  /** `WS /v1/events?ticket=…`, with the Hibernation API: the object can sleep while sockets stay open. */
  async openEvents(request, url, shape) {
    // Only a WebSocket upgrade: a plain request would burn the ticket and then fail to answer 101.
    if (request.method !== "GET" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return respond(this.server.refuse(shape, 426, "bad_request"));
    }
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
    try {
      const backup = this.server.alarm();
      if (backup !== null) await this.storeBackup(this.server.backupKey(), backup);
    } finally {
      // Whatever failed, the next alarm is set: without one, live clocks and backups would stop for good.
      await this.scheduleAlarm();
    }
  }

  /** Puts a backup in R2; only once it is there does the day count as backed up. */
  async storeBackup(key, backup) {
    if (!this.env.BACKUPS) {
      // No bucket bound (a local run without R2): nothing to store, nothing to retry.
      this.server.backupStored();
      return;
    }
    try {
      await this.env.BACKUPS.put(key, backup, { httpMetadata: { contentType: "application/sql; charset=UTF-8" } });
    } catch (failure) {
      this.server.backupFailed();
      throw failure;
    }
    this.server.backupStored();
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
  async adminBackup(request, url, shape) {
    if (request.method !== "POST") return respond(this.server.refuse(shape, 404, "not_found"));
    // Rate limits and the token, as `POST /v1/admin/command`: a token cannot be guessed here faster than there.
    const refused = this.server.admitAdmin(shape);
    if (refused !== null) return respond(refused);
    if (!this.env.BACKUPS) return error(404, "not_found");
    if (url.pathname === "/v1/admin/backup") {
      const key = this.server.backupKey();
      await this.env.BACKUPS.put(key, this.server.backupNow());
      return Response.json({ key });
    }
    const key = url.searchParams.get("key");
    const object = key ? await this.env.BACKUPS.get(key) : null;
    if (object === null) return error(404, "not_found");
    const why = this.server.restore(await object.text());
    if (why !== null) return Response.json({ error: "bad_request", reason: why }, { status: 409 });
    // A restored object has live games and a backup to schedule.
    await this.scheduleAlarm();
    return Response.json({ restored: key });
  }
}

/** What `WorkerServer` reads of a request; the body is read apart, within its limit. */
function requestShape(request, url, body) {
  return {
    method: request.method,
    path: url.pathname,
    query: Object.fromEntries(url.searchParams),
    headers: Object.fromEntries(request.headers),
    body,
    clientAddress: request.headers.get("CF-Connecting-IP") ?? "",
  };
}

/**
 * The body as text, or `null` past MAX_BODY_BYTES. Read in chunks and counted in bytes, whatever Content-Length
 * says (a chunked request has none): a large body never sits whole in the object's memory.
 */
async function readBody(request) {
  const declared = Number(request.headers.get("Content-Length") ?? "0");
  if (!Number.isFinite(declared) || declared > MAX_BODY_BYTES) return null;
  if (request.body === null) return "";
  const reader = request.body.getReader();
  const chunks = [];
  let size = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > MAX_BODY_BYTES) {
      await reader.cancel();
      return null;
    }
    chunks.push(value);
  }
  const bytes = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder().decode(bytes);
}

function respond(answer) {
  const status = answer.status;
  return new Response(status === 204 ? null : answer.body, { status, headers: answer.headers });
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
