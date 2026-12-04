/**
 * Dedicated MK Intelligence Worker (`frontmk-mk-ai`).
 * Separate from the R2 media Worker so Workers AI updates cannot disturb media bindings.
 *
 * Access policy:
 * - Public read-only chat (`POST /ai/mk-chat`) without requiring user authentication.
 * - Protected by per-IP rate limiting, strict payload size cap (24 KB), read-only public MCP
 *   data scope (never accesses private user collections), and strict CORS allowlist for web origins.
 */
import { handleMcpRequest } from "./mcp.js";
import {
  MK_WORKERS_AI_MODEL,
  handleMkWorkersAiChatRequest,
  handleMkWorkersAiPreflight,
} from "./workersAiGateway.js";

function json(payload, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      ...extraHeaders,
    },
  });
}

export default {
  async fetch(request, env) {
    try {
      const url = new URL(request.url);
      const method = request.method.toUpperCase();

      if (url.pathname === "/health") {
        if (method === "GET" || method === "HEAD") {
          const payload = {
            ok: true,
            service: "frontmk-mk-ai",
            status: "healthy",
            authRequired: false,
            model: MK_WORKERS_AI_MODEL,
            workersAiConfigured: Boolean(env?.AI && typeof env.AI.run === "function"),
            catalogSource: "mcp-read-only",
          };
          if (method === "HEAD") {
            return new Response(null, {
              status: 200,
              headers: {
                "Content-Type": "application/json; charset=utf-8",
                "Cache-Control": "no-store",
                "X-Content-Type-Options": "nosniff",
              },
            });
          }
          return json(payload, 200);
        }
        return json({ ok: false, error: "Method not allowed" }, 405, { Allow: "GET, HEAD" });
      }

      if (url.pathname === "/mcp" || url.pathname === "/mcp/" || url.pathname === "/mcp/manifest.json") {
        return await handleMcpRequest(request, env);
      }

      if (url.pathname === "/ai/mk-chat") {
        if (method === "OPTIONS") {
          return handleMkWorkersAiPreflight(request, env);
        }
        if (method === "POST") {
          return await handleMkWorkersAiChatRequest(request, env);
        }
        return json({ ok: false, error: "Method not allowed" }, 405, { Allow: "POST, OPTIONS" });
      }

      return json({ ok: false, error: "Route not found" }, 404);
    } catch {
      return json({ ok: false, error: "Internal MK Intelligence Worker error" }, 500);
    }
  },
};
