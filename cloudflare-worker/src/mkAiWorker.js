/**
 * Dedicated MK Intelligence Worker.
 * Separate from the R2 media Worker so adding Workers AI cannot disturb media bindings.
 */
import { handleMcpRequest } from "./mcp.js";
import { handleMkWorkersAiChatRequest } from "./workersAiGateway.js";
import { verifyFirebaseIdToken } from "./index.js";

function json(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return json({
        ok: true,
        service: "frontmk-mk-ai",
        workersAiConfigured: Boolean(env.AI && typeof env.AI.run === "function"),
        catalogSource: "Firestore public offers / price_history via existing MCP tools",
      });
    }
    if (url.pathname === "/mcp" || url.pathname === "/mcp/" || url.pathname === "/mcp/manifest.json") {
      return handleMcpRequest(request, env);
    }
    if (url.pathname === "/ai/mk-chat" && request.method === "POST") {
      return handleMkWorkersAiChatRequest(request, env, verifyFirebaseIdToken);
    }
    return json({ ok: false, error: "Route not found" }, 404);
  },
};
