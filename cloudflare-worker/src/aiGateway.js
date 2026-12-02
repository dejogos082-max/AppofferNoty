/**
 * FrontMK Offers — Secure Server-Side AI Streaming Gateway (`POST /ai/chat`).
 *
 * Security model:
 * - Authenticates every request via verified Firebase Auth RS256 ID Token or Worker Service Token.
 * - Keeps `env.GEMINI_API_KEY` strictly server-side in Cloudflare Worker Secrets (never exposed to clients).
 * - Enforces strict model allowlist, bounded body size, and bounded conversation history.
 * - Streams real SSE text deltas (`data: {"text":"...","model":"..."}\n\n`) with automatic 404 fallback.
 */

const MAX_BODY_BYTES = 24 * 1024;
const MAX_HISTORY_TURNS = 8;
const MAX_MESSAGE_CHARS = 4000;
const MAX_SYSTEM_CHARS = 3000;

const ALLOWED_MODELS = [
  "gemini-3.8-flash",
  "gemini-3.5-flash-lite",
];

function jsonErr(message, status = 400) {
  return new Response(JSON.stringify({ ok: false, error: message }), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "X-Content-Type-Options": "nosniff",
      "Cache-Control": "no-store",
    },
  });
}

async function readBodyLimited(request, maxBytes) {
  const contentLength = request.headers.get("content-length");
  if (contentLength !== null) {
    const declaredLength = Number(contentLength);
    if (Number.isFinite(declaredLength) && declaredLength > maxBytes) {
      return { tooLarge: true, text: "" };
    }
  }

  if (!request.body) return { tooLarge: false, text: "" };

  const reader = request.body.getReader();
  const chunks = [];
  let totalBytes = 0;
  try {
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      totalBytes += value.byteLength;
      if (totalBytes > maxBytes) {
        await reader.cancel();
        return { tooLarge: true, text: "" };
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const bytes = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return { tooLarge: false, text: new TextDecoder().decode(bytes) };
}

function buildModelOrder(requestedModel) {
  if (typeof requestedModel === "string" && ALLOWED_MODELS.includes(requestedModel)) {
    return [requestedModel, ...ALLOWED_MODELS.filter((m) => m !== requestedModel)];
  }
  return [...ALLOWED_MODELS];
}

function sanitizeHistory(rawHistory) {
  if (!Array.isArray(rawHistory)) return [];
  return rawHistory
    .slice(-MAX_HISTORY_TURNS)
    .map((entry) => {
      if (!entry || typeof entry !== "object") return null;
      const role = entry.role === "model" ? "model" : "user";
      const text = typeof entry.text === "string" ? entry.text.trim().slice(0, 1200) : "";
      if (!text) return null;
      return { role, parts: [{ text }] };
    })
    .filter(Boolean);
}

export async function handleAiChatRequest(request, env, authenticateFn) {
  const authResult = await authenticateFn(request, env);
  if (!authResult.ok) {
    return jsonErr(authResult.error || "Unauthorized", authResult.status || 401);
  }

  const serverApiKey = (env.GEMINI_API_KEY || "").trim();
  if (!serverApiKey) {
    return jsonErr(
      "AI Gateway secret is not configured on this Worker. Set GEMINI_API_KEY via `wrangler secret put GEMINI_API_KEY`.",
      503
    );
  }

  const bodyRead = await readBodyLimited(request, MAX_BODY_BYTES);
  if (bodyRead.tooLarge) {
    return jsonErr("Request payload exceeds maximum allowed size.", 413);
  }
  const rawText = bodyRead.text;
  if (!rawText) {
    return jsonErr("Request payload is empty.", 400);
  }

  let body;
  try {
    body = JSON.parse(rawText);
  } catch {
    return jsonErr("Invalid JSON payload.", 400);
  }

  const prompt = typeof body.prompt === "string" ? body.prompt.trim().slice(0, MAX_MESSAGE_CHARS) : "";
  if (!prompt) {
    return jsonErr("Missing required `prompt` field.", 400);
  }

  const systemInstruction =
    typeof body.systemInstruction === "string"
      ? body.systemInstruction.trim().slice(0, MAX_SYSTEM_CHARS)
      : "";

  const history = sanitizeHistory(body.history);
  const contents = [...history, { role: "user", parts: [{ text: prompt }] }];

  const upstreamBody = {
    contents,
    generationConfig: {
      temperature: 0.72,
      topP: 0.92,
      topK: 40,
    },
  };
  if (systemInstruction) {
    upstreamBody.systemInstruction = {
      parts: [{ text: systemInstruction }],
    };
  }

  const candidateModels = buildModelOrder(body.model);
  let lastStatus = 502;
  let lastErrorText = "Upstream AI service unavailable";

  for (const model of candidateModels) {
    const upstreamUrl = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:streamGenerateContent?alt=sse`;
    let upstreamResponse;
    try {
      upstreamResponse = await fetch(upstreamUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": serverApiKey,
        },
        body: JSON.stringify(upstreamBody),
        signal: AbortSignal.timeout(45_000),
      });
    } catch {
      lastStatus = 502;
      lastErrorText = "Gemini request timed out or failed";
      continue;
    }

    if (upstreamResponse.status === 404) {
      lastStatus = 404;
      lastErrorText = `Model ${model} not found`;
      continue;
    }

    if (!upstreamResponse.ok || !upstreamResponse.body) {
      lastStatus = upstreamResponse.status || 502;
      lastErrorText = `Gemini returned HTTP ${lastStatus}`;
      return jsonErr(`Upstream AI gateway returned HTTP ${lastStatus}.`, lastStatus >= 400 && lastStatus <= 599 ? lastStatus : 502);
    }

    // Stream clean normalized SSE chunks to the Android client
    const encoder = new TextEncoder();
    const decoder = new TextDecoder();
    const reader = upstreamResponse.body.getReader();

    const stream = new ReadableStream({
      async start(controller) {
        let buffer = "";
        try {
          while (true) {
            const { value, done } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            const lines = buffer.split("\n");
            buffer = lines.pop() || "";

            for (const rawLine of lines) {
              const line = rawLine.trim();
              if (!line.startsWith("data:")) continue;
              const payloadStr = line.slice(5).trim();
              if (!payloadStr || payloadStr === "[DONE]") continue;
              try {
                const parsed = JSON.parse(payloadStr);
                const parts = parsed?.candidates?.[0]?.content?.parts || [];
                const delta = parts
                  .map((p) => (typeof p?.text === "string" ? p.text : ""))
                  .join("");
                if (delta) {
                  const frame = `data: ${JSON.stringify({ text: delta, model })}\n\n`;
                  controller.enqueue(encoder.encode(frame));
                }
              } catch {
                // Ignore partial/malformed SSE frames
              }
            }
          }
          controller.enqueue(encoder.encode("data: [DONE]\n\n"));
          controller.close();
        } catch (err) {
          controller.error(err);
        } finally {
          reader.releaseLock();
        }
      },
    });

    return new Response(stream, {
      status: 200,
      headers: {
        "Content-Type": "text/event-stream; charset=utf-8",
        "Cache-Control": "no-store",
        "X-Content-Type-Options": "nosniff",
        "X-FrontMK-Model": model,
      },
    });
  }

  return jsonErr(`No allowed AI model responded (${lastErrorText})`, lastStatus);
}
