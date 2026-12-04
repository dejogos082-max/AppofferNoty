import test from "node:test";
import assert from "node:assert/strict";
import { handleMkWorkersAiChatRequest } from "./src/workersAiGateway.js";

const offer = {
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

function makeEnv() {
  let lastMessages = null;
  return {
    env: {
      __TEST_FIRESTORE_DATA: {
        offers: [offer],
        "offers/offer-notebook-1/price_history": [
          { id: "h1", offerId: offer.id, offerActive: true, promoPrice: 5799, originalPrice: 6499, discountPercent: 11, recordedAt: "2026-11-20T00:00:00Z" },
          { id: "h2", offerId: offer.id, offerActive: true, promoPrice: 5299, originalPrice: 6499, discountPercent: 18, recordedAt: "2026-12-01T00:00:00Z" },
        ],
        mk_global_memory: [
          { id: "mem1", active: true, topicKey: "notebook-gamer", displayLabel: "Notebooks gamer", category: "Tecnologia", winningOfferTitle: "Notebook Gamer", avgPrice: 5400, avgDiscount: 16, usageCount: 7 },
        ],
      },
      AI: {
        run: async (model, input) => {
          lastMessages = input.messages;
          assert.equal(model, "@cf/ibm-granite/granite-4.0-h-micro");
          return { response: "Encontrei o notebook no catálogo e consultei o histórico." };
        },
      },
    },
    getMessages: () => lastMessages,
  };
}

function request(payload) {
  return new Request("https://worker.example/ai/mk-chat", {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: "Bearer test" },
    body: JSON.stringify(payload),
  });
}

const authOk = async () => ({ ok: true, user: { uid: "test-user", isAdmin: false } });

test("rejects unauthenticated requests before model inference", async () => {
  const env = makeEnv().env;
  const response = await handleMkWorkersAiChatRequest(request({ query: "hello", prompt: "hello" }), env, async () => ({ ok: false, status: 401, error: "Unauthorized" }));
  assert.equal(response.status, 401);
});

test("retrieves catalog and price history and returns existing SSE contract", async () => {
  const fixture = makeEnv();
  const response = await handleMkWorkersAiChatRequest(
    request({ query: "Quero histórico do notebook gamer RTX 5060 Ti", prompt: "Mensagem atual do usuário: Quero histórico do notebook gamer RTX 5060 Ti" }),
    fixture.env,
    authOk
  );
  assert.equal(response.status, 200);
  assert.match(response.headers.get("content-type") || "", /text\/event-stream/);
  const body = await response.text();
  assert.match(body, /"text":"Encontrei o notebook no catálogo/);
  assert.match(body, /"model":"@cf\/meta\/llama-3\.1-8b-instruct-fast"/);
  const messages = fixture.getMessages();
  assert.ok(messages);
  const system = messages[0].content;
  assert.match(system, /Notebook Gamer RTX 5060 Ti/);
  assert.match(system, /priceHistory/);
  assert.match(system, /Notebooks gamer/);
});

test("returns service unavailable when AI binding is missing", async () => {
  const response = await handleMkWorkersAiChatRequest(
    request({ query: "oi", prompt: "oi" }),
    {},
    authOk
  );
  assert.equal(response.status, 503);
});
