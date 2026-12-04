import test from "node:test";
import assert from "node:assert/strict";
import mkAiWorker from "./src/mkAiWorker.js";
import {
  MK_WORKERS_AI_MODEL,
  extractCardSelectionFromAnswer,
  handleMkWorkersAiChatRequest,
  resetRateLimiterForTests,
} from "./src/workersAiGateway.js";

const notebookOffer = {
  id: "offer-notebook-1",
  title: "Notebook Gamer RTX 5060 Ti",
  description: "Notebook com GPU RTX 5060 Ti, 16 GB RAM",
  category: "Tecnologia",
  platform: "AMAZON",
  promoPrice: 5299,
  originalPrice: 6499,
  discountPercent: 18,
  active: true,
  flashDeal: false,
  stockCount: 4,
};

const airFryerOffer = {
  id: "offer-airfryer-1",
  title: "Air Fryer Digital 5L Inox",
  description: "Fritadeira sem óleo 5 litros com painel touch",
  category: "Casa",
  platform: "MERCADO_LIVRE",
  promoPrice: 289.9,
  originalPrice: 499.9,
  discountPercent: 42,
  active: true,
  flashDeal: true,
  stockCount: 15,
};

function makeEnv(overrides = {}) {
  let lastMessages = null;
  let lastModel = null;
  const baseEnv = {
    FIREBASE_PROJECT_ID: "appatualizacao-7216a",
    __TEST_FIRESTORE_DATA: {
      offers: [notebookOffer, airFryerOffer],
      categories: [
        { id: "cat-1", name: "Tecnologia", active: true },
        { id: "cat-2", name: "Casa", active: true },
      ],
      "offers/offer-notebook-1/price_history": [
        { id: "h1", offerId: notebookOffer.id, offerActive: true, promoPrice: 5799, originalPrice: 6499, discountPercent: 11, recordedAt: "2026-11-20T00:00:00Z" },
        { id: "h2", offerId: notebookOffer.id, offerActive: true, promoPrice: 5299, originalPrice: 6499, discountPercent: 18, recordedAt: "2026-12-01T00:00:00Z" },
      ],
      mk_global_memory: [
        { id: "mem1", active: true, topicKey: "notebook-gamer", displayLabel: "Notebooks gamer", category: "Tecnologia", winningOfferTitle: "Notebook Gamer", avgPrice: 5400, avgDiscount: 16, usageCount: 7 },
      ],
    },
    AI: {
      run: async (model, input) => {
        lastModel = model;
        lastMessages = input.messages;
        return { response: "Encontrei o notebook no catálogo e consultei o histórico." };
      },
    },
    ...overrides,
  };
  return {
    env: baseEnv,
    getMessages: () => lastMessages,
    getModel: () => lastModel,
  };
}

function chatRequest(payload, headers = {}) {
  return new Request("https://frontmk-mk-ai.frontmk-rafael.workers.dev/ai/mk-chat", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      ...headers,
    },
    body: typeof payload === "string" ? payload : JSON.stringify(payload),
  });
}

test("GET /health reports healthy unauthenticated status without exposing secrets or private info", async () => {
  const fixture = makeEnv({ ADMIN_EMAIL: "private-admin@example.com", FIREBASE_API_KEY: "secret-key" });
  const res = await mkAiWorker.fetch(
    new Request("https://frontmk-mk-ai.frontmk-rafael.workers.dev/health", { method: "GET" }),
    fixture.env
  );
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.ok, true);
  assert.equal(body.service, "frontmk-mk-ai");
  assert.equal(body.authRequired, false);
  assert.equal(body.model, MK_WORKERS_AI_MODEL);
  assert.equal(body.workersAiConfigured, true);
  const serialized = JSON.stringify(body);
  assert.doesNotMatch(serialized, /private-admin|secret-key|appatualizacao/i);

  const methodNotAllowed = await mkAiWorker.fetch(
    new Request("https://frontmk-mk-ai.frontmk-rafael.workers.dev/health", { method: "POST" }),
    fixture.env
  );
  assert.equal(methodNotAllowed.status, 405);
});

test("POST /ai/mk-chat works directly without Authorization header on mkAiWorker", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv();
  const res = await mkAiWorker.fetch(
    chatRequest({ query: "oi", prompt: "Mensagem atual do usuário: oi" }),
    fixture.env
  );
  assert.equal(res.status, 200);
  assert.match(res.headers.get("content-type") || "", /text\/event-stream/);
  assert.equal(fixture.getModel(), "@cf/ibm-granite/granite-4.0-h-micro");
  const body = await res.text();
  assert.match(body, /data: \[DONE\]/);
});

test("retrieves catalog, price history, and mk_global_memory without auth and returns SSE contract", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv();
  const response = await handleMkWorkersAiChatRequest(
    chatRequest({
      query: "Quero histórico do notebook gamer RTX 5060 Ti",
      prompt: "Mensagem atual do usuário: Quero histórico do notebook gamer RTX 5060 Ti",
    }),
    fixture.env
  );
  assert.equal(response.status, 200);
  assert.match(response.headers.get("content-type") || "", /text\/event-stream/);
  assert.equal(response.headers.get("x-frontmk-model"), MK_WORKERS_AI_MODEL);
  const body = await response.text();
  assert.match(body, /"text":"Encontrei o notebook no catálogo/);
  assert.match(body, /"model":"@cf\/ibm-granite\/granite-4\.0-h-micro"/);
  assert.match(body, /data: \[DONE\]/);

  const messages = fixture.getMessages();
  assert.ok(messages);
  const system = messages[0].content;
  assert.match(system, /"catalog":"ok"/);
  assert.match(system, /"priceHistory":"ok"/);
  assert.match(system, /"sharedMemory":"ok"/);
  assert.match(system, /Notebook Gamer RTX 5060 Ti/);
  assert.match(system, /priceHistory/);
  assert.match(system, /Notebooks gamer/);
});

test("broad Portuguese shopping query matches air fryer and casual chat skips catalog lookup", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv();

  const airFryerRes = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "Tem air fryer em promoção?", prompt: "Tem air fryer em promoção?" }),
    fixture.env
  );
  assert.equal(airFryerRes.status, 200);
  assert.match(fixture.getMessages()[0].content, /Air Fryer Digital 5L Inox/);
  assert.match(fixture.getMessages()[0].content, /"catalog":"ok"/);

  const greetingRes = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "Olá, tudo bem?", prompt: "Olá, tudo bem?" }),
    fixture.env
  );
  assert.equal(greetingRes.status, 200);
  assert.match(fixture.getMessages()[0].content, /"catalog":"not_needed"/);
  assert.match(fixture.getMessages()[0].content, /"priceHistory":"not_needed"/);
});

test("reports unavailable catalog, price history, and shared memory transparently instead of hiding MCP errors", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv({
    __TEST_FIRESTORE_ERRORS: {
      offers: "Firestore unavailable 503",
      mk_global_memory: "Firestore permission/network error",
    },
  });

  const response = await handleMkWorkersAiChatRequest(
    chatRequest({
      query: "Qual o histórico de preço do notebook gamer?",
      prompt: "Qual o histórico de preço do notebook gamer?",
    }),
    fixture.env
  );
  assert.equal(response.status, 200);
  const system = fixture.getMessages()[0].content;
  assert.match(system, /"catalog":"unavailable"/);
  assert.match(system, /"priceHistory":"unavailable"/);
  assert.match(system, /"sharedMemory":"unavailable"/);
});

test("handles empty mk_global_memory cleanly without failing chat", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv({
    __TEST_FIRESTORE_DATA: {
      offers: [notebookOffer],
      mk_global_memory: [],
    },
  });
  const response = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "oi", prompt: "oi" }),
    fixture.env
  );
  assert.equal(response.status, 200);
  assert.match(fixture.getMessages()[0].content, /"sharedMemory":"empty"/);
});

test("enforces strict CORS without wildcard on chat route", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv({ ALLOWED_ORIGINS: "https://frontmk.example" });

  // Native Android call (no Origin header): allowed, no wildcard CORS header
  const nativeRes = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "oi", prompt: "oi" }),
    fixture.env
  );
  assert.equal(nativeRes.status, 200);
  assert.equal(nativeRes.headers.get("access-control-allow-origin"), null);

  // Unknown web origin rejected on preflight
  const blockedPreflight = await mkAiWorker.fetch(
    new Request("https://frontmk-mk-ai.frontmk-rafael.workers.dev/ai/mk-chat", {
      method: "OPTIONS",
      headers: { Origin: "https://evil.example" },
    }),
    fixture.env
  );
  assert.equal(blockedPreflight.status, 403);

  // Allowlisted web origin echoed on preflight
  const allowedPreflight = await mkAiWorker.fetch(
    new Request("https://frontmk-mk-ai.frontmk-rafael.workers.dev/ai/mk-chat", {
      method: "OPTIONS",
      headers: { Origin: "https://frontmk.example" },
    }),
    fixture.env
  );
  assert.equal(allowedPreflight.status, 204);
  assert.equal(allowedPreflight.headers.get("access-control-allow-origin"), "https://frontmk.example");
});

test("enforces per-IP rate limit with HTTP 429 and Retry-After without requiring login", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv({ MK_RATE_LIMIT_MAX: 2, MK_RATE_LIMIT_WINDOW_MS: 60_000 });
  const ipHeaders = { "CF-Connecting-IP": "203.0.113.42" };
  const r1 = await handleMkWorkersAiChatRequest(chatRequest({ query: "oi 1", prompt: "oi 1" }, ipHeaders), fixture.env);
  const r2 = await handleMkWorkersAiChatRequest(chatRequest({ query: "oi 2", prompt: "oi 2" }, ipHeaders), fixture.env);
  const r3 = await handleMkWorkersAiChatRequest(chatRequest({ query: "oi 3", prompt: "oi 3" }, ipHeaders), fixture.env);
  assert.equal(r1.status, 200);
  assert.equal(r2.status, 200);
  assert.equal(r3.status, 429);
  assert.ok(Number(r3.headers.get("retry-after")) >= 1);

  // Different IP is still allowed independently
  const otherIp = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "oi outro ip", prompt: "oi outro ip" }, { "CF-Connecting-IP": "203.0.113.99" }),
    fixture.env
  );
  assert.equal(otherIp.status, 200);
});

test("handles Workers AI missing binding (503), empty output (502), timeout (504), quota (429), and invalid payloads", async () => {
  resetRateLimiterForTests();

  // Missing AI binding -> 503
  const missingAi = await handleMkWorkersAiChatRequest(chatRequest({ query: "oi", prompt: "oi" }), {});
  assert.equal(missingAi.status, 503);

  // Empty AI output -> 502
  const emptyAi = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "oi", prompt: "oi" }),
    makeEnv({ AI: { run: async () => ({ response: "   " }) } }).env
  );
  assert.equal(emptyAi.status, 502);

  // Inference timeout -> 504
  const timedOutAi = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "oi", prompt: "oi" }),
    makeEnv({
      MK_AI_TIMEOUT_MS: 25,
      AI: { run: () => new Promise((resolve) => setTimeout(() => resolve({ response: "late" }), 200)) },
    }).env
  );
  assert.equal(timedOutAi.status, 504);

  // Model quota/rate limit error -> 429
  const quotaAi = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "oi", prompt: "oi" }),
    makeEnv({
      AI: { run: async () => { throw new Error("429 daily free neuron quota exceeded"); } },
    }).env
  );
  assert.equal(quotaAi.status, 429);

  // Invalid JSON -> 400
  const invalidJson = await handleMkWorkersAiChatRequest(
    chatRequest("{not-valid-json"),
    makeEnv().env
  );
  assert.equal(invalidJson.status, 400);

  // Oversized payload -> 413
  const oversized = await handleMkWorkersAiChatRequest(
    chatRequest({ query: "oi", prompt: "x".repeat(26 * 1024) }),
    makeEnv().env
  );
  assert.equal(oversized.status, 413);
});

test("extractCardSelectionFromAnswer parses NONE, 1-5 real IDs, caps at 5, and ignores hallucinated IDs", () => {
  const validIds = ["o1", "o2", "o3", "o4", "o5", "o6"];

  const noneResult = extractCardSelectionFromAnswer("Tudo bem! Como posso ajudar?\n[[MK_CARDS: NONE]]", validIds);
  assert.equal(noneResult.cleanText, "Tudo bem! Como posso ajudar?");
  assert.deepEqual(noneResult.cardSelection, {
    hasExplicitDirective: true,
    showCards: false,
    offerIds: [],
  });

  const mixedResult = extractCardSelectionFromAnswer(
    "Aqui estão os melhores itens.\n[[MK_CARDS: o3, fake_id, o1, o2, o4, o5, o6]]",
    validIds
  );
  assert.equal(mixedResult.cleanText, "Aqui estão os melhores itens.");
  assert.deepEqual(mixedResult.cardSelection, {
    hasExplicitDirective: true,
    showCards: true,
    offerIds: ["o3", "o1", "o2", "o4", "o5"],
  });
});

test("handleMkWorkersAiChatRequest emits validated cardSelection from MCP + client catalogCandidates and strips directive", async () => {
  resetRateLimiterForTests();
  const fixture = makeEnv({
    AI: {
      run: async () => ({
        response:
          "Comparei o notebook e o fone do catálogo e escolhi os dois melhores.\n[[MK_CARDS: offer-notebook-1, client-fone-9, invented-999]]",
      }),
    },
  });

  const response = await handleMkWorkersAiChatRequest(
    chatRequest({
      query: "Quero notebook ou fone em promoção",
      prompt: "Mensagem atual do usuário: Quero notebook ou fone em promoção",
      catalogCandidates: [
        {
          id: "client-fone-9",
          title: "Fone Bluetooth ANC Pro",
          promoPrice: 249.9,
          originalPrice: 399.9,
          discountPercent: 38,
          category: "Tecnologia",
          platform: "AMAZON",
          flashDeal: true,
          couponCode: "FONE20",
        },
      ],
    }),
    fixture.env
  );

  assert.equal(response.status, 200);
  const sseText = await response.text();
  assert.doesNotMatch(sseText, /\[\[MK_CARDS/);

  const firstDataLine = sseText
    .split("\n")
    .find((line) => line.startsWith("data: ") && !line.includes("[DONE]"));
  assert.ok(firstDataLine);
  const parsed = JSON.parse(firstDataLine.slice("data: ".length));
  assert.equal(parsed.text, "Comparei o notebook e o fone do catálogo e escolhi os dois melhores.");
  assert.deepEqual(parsed.cardSelection, {
    hasExplicitDirective: true,
    showCards: true,
    offerIds: ["offer-notebook-1", "client-fone-9"],
  });
});
