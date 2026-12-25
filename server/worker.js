import { DurableObject } from "cloudflare:workers";

// Two numbers for the whole world: how many people, how many letters. Nothing else is stored.
export class Counter extends DurableObject {
  async add(users, letters) {
    this.ctx.storage.kv.put("users", (this.ctx.storage.kv.get("users") ?? 0) + users);
    this.ctx.storage.kv.put("letters", (this.ctx.storage.kv.get("letters") ?? 0) + letters);
  }

  async read() {
    return {
      users: this.ctx.storage.kv.get("users") ?? 0,
      letters: this.ctx.storage.kv.get("letters") ?? 0,
    };
  }
}

const whole = (n, max) => Number.isInteger(n) && n >= 0 && n <= max;

export default {
  async fetch(request, env) {
    const counter = env.COUNTER.getByName("world");

    if (request.method === "GET" || request.method === "HEAD") {
      // Everything but the numbers is the landing page in public/.
      if (new URL(request.url).pathname !== "/count") return env.ASSETS.fetch(request);
      return Response.json(await counter.read(), {
        headers: { "Access-Control-Allow-Origin": "*", "Cache-Control": "public, max-age=60" },
      });
    }
    if (request.method !== "POST") return new Response(null, { status: 405 });

    // The address is only used to slow down abuse. It is never written anywhere.
    const { success } = await env.LIMIT.limit({ key: request.headers.get("CF-Connecting-IP") ?? "" });
    if (!success) return new Response(null, { status: 429 });

    const body = await request.json().catch(() => null);
    if (!whole(body?.users, 1) || !whole(body?.letters, 20)) return new Response(null, { status: 400 });
    await counter.add(body.users, body.letters);
    return new Response(null, { status: 204 });
  },
};
