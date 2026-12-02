import test from "node:test";
import assert from "node:assert/strict";
import { handleAiChatRequest } from "./src/aiGateway.js";

const authenticate = async () => ({ ok: true, user: { uid: "test-user" } });
const makeRequest = (body, headers = {}) =>
  new Request("https://worker.example/ai/chat", {
    method: "POST",
    headers: { "Content-Type": "application/json", ...headers },
    body: typeof body === "string" ? body : JSON.stringify(body),
  });

test("AI gateway streams normalized text using current Gemini model IDs", async () => {
  const originalFetch = globalThis.fetch;
  const calls = [];
  globalThis.fetch = async (url, options) => {
    calls.push({ url: String(url), options });
    return new Response(
      'data: {"candidates":[{"content":{"parts":[{"text":"Hello from Gemini"}]}}]}\n\n',
      { headers: { "Content-Type": "text/event-stream" } },
    );
  };
  try {
    const response = await handleAiChatRequest(
      makeRequest({ prompt: "Say hello" }),
      { GEMINI_API_KEY: "test-api-key" },
      authenticate,
    );
    assert.equal(response.status, 200);
    assert.equal(response.headers.get("content-type"), "text/event-stream; charset=utf-8");
    const output = await response.text();
    assert.match(output, /Hello from Gemini/);
    assert.match(output, /gemini-3\.8-flash/);
    assert.match(calls[0].url, /gemini-3\.8-flash:streamGenerateContent/);
    assert.equal(calls[0].options.headers["x-goog-api-key"], "test-api-key");
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("AI gateway rejects oversized body from Content-Length before reading it", async () => {
  const response = await handleAiChatRequest(
    makeRequest({ prompt: "small" }, { "Content-Length": "24577" }),
    { GEMINI_API_KEY: "test-api-key" },
    authenticate,
  );
  assert.equal(response.status, 413);
});

test("AI gateway never returns raw upstream error details", async () => {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async () => new Response("private provider diagnostic", { status: 403 });
  try {
    const response = await handleAiChatRequest(
      makeRequest({ prompt: "hello" }),
      { GEMINI_API_KEY: "test-api-key" },
      authenticate,
    );
    assert.equal(response.status, 403);
    const output = await response.text();
    assert.match(output, /HTTP 403/);
    assert.doesNotMatch(output, /private provider diagnostic/);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("AI gateway returns 503 when Gemini secret is not bound", async () => {
  const response = await handleAiChatRequest(
    makeRequest({ prompt: "hello" }),
    {},
    authenticate,
  );
  assert.equal(response.status, 503);
});
