/**
 * Open Public Model Context Protocol (MCP) Server for FrontMK Offers.
 *
 * Fully open, read-only, zero-authentication JSON-RPC 2.0 HTTP server with CORS `*`
 * so ANY AI agent, LLM, or bot anywhere on the internet (Claude, ChatGPT, Cursor,
 * n8n, LangChain, Python/Node bots) can connect and query live active offers,
 * categories, flash deals, new promotions, price history, and catalog overview.
 *
 * Security boundary:
 * - Strictly READ-ONLY: only queries public collections allowed by firestore.rules
 *   (active offers, active categories, public ALL campaigns, price_history, mk_global_memory).
 * - Never accesses user profiles, favorites, carts, orders, private alerts, or admin data.
 */

export const MCP_PROTOCOL_VERSION = "2024-11-05";
export const MCP_SERVER_INFO = {
  name: "frontmk-offers-open-mcp",
  version: "1.0.0",
  title: "FrontMK Offers Open MCP Server",
  description:
    "Servidor MCP HTTP público e livre para qualquer IA ou bot consultar catálogo, novas promoções, ofertas relâmpago, categorias e histórico de preços do FrontMK Offers.",
};

export const MCP_CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Accept, Mcp-Session-Id, Last-Event-ID",
  "Access-Control-Expose-Headers": "Mcp-Session-Id",
};

export const MCP_TOOLS = [
  {
    name: "get_catalog_overview",
    description:
      "Retorna visão geral completa do catálogo do app: total de ofertas ativas, categorias, ofertas relâmpago, faixa de preços e maior desconto.",
    inputSchema: {
      type: "object",
      properties: {},
      additionalProperties: false,
    },
  },
  {
    name: "list_categories",
    description:
      "Lista todas as categorias do catálogo com quantidade de ofertas ativas e maior desconto em cada categoria.",
    inputSchema: {
      type: "object",
      properties: {},
      additionalProperties: false,
    },
  },
  {
    name: "list_new_promotions",
    description:
      "Lista as promoções mais recentes e campanhas públicas ativas no aplicativo.",
    inputSchema: {
      type: "object",
      properties: {
        limit: { type: "integer", description: "Máximo de itens (1 a 50, padrão 15)" },
        category: { type: "string", description: "Filtrar opcionalmente por nome da categoria" },
      },
      additionalProperties: false,
    },
  },
  {
    name: "list_flash_deals",
    description:
      "Retorna ofertas relâmpago ativas ordenadas pelo maior desconto percentual.",
    inputSchema: {
      type: "object",
      properties: {
        limit: { type: "integer", description: "Máximo de ofertas relâmpago (1 a 50, padrão 15)" },
      },
      additionalProperties: false,
    },
  },
  {
    name: "search_offers",
    description:
      "Pesquisa ofertas ativas por palavra-chave, categoria, loja/plataforma, preço máximo e desconto mínimo.",
    inputSchema: {
      type: "object",
      properties: {
        query: { type: "string", description: "Termo de busca (ex: notebook, fone bluetooth, samsung)" },
        category: { type: "string", description: "Nome da categoria (ex: Tecnologia, Casa)" },
        platform: { type: "string", description: "Loja/plataforma (ex: AMAZON, MERCADO_LIVRE, SHOPEE)" },
        maxPrice: { type: "number", description: "Preço promocional máximo em BRL" },
        minDiscount: { type: "integer", description: "Desconto mínimo em % (0 a 99)" },
        limit: { type: "integer", description: "Máximo de resultados (1 a 50, padrão 15)" },
      },
      additionalProperties: false,
    },
  },
  {
    name: "get_offer_details",
    description:
      "Retorna todos os detalhes de uma oferta específica pelo offerId, incluindo histórico de preços público.",
    inputSchema: {
      type: "object",
      properties: {
        offerId: { type: "string", description: "ID da oferta no catálogo" },
      },
      required: ["offerId"],
      additionalProperties: false,
    },
  },
  {
    name: "get_trending_memory",
    description:
      "Consulta descobertas coletivas e tendências populares da MK Intelligence (somente leitura pública).",
    inputSchema: {
      type: "object",
      properties: {
        limit: { type: "integer", description: "Máximo de itens (1 a 30, padrão 10)" },
      },
      additionalProperties: false,
    },
  },
];

export const MCP_RESOURCES = [
  {
    uri: "frontmk://catalog/overview",
    name: "Catalog Overview",
    description: "Resumo estatístico ao vivo do catálogo FrontMK Offers",
    mimeType: "application/json",
  },
  {
    uri: "frontmk://offers/active",
    name: "Active Offers Feed",
    description: "Lista pública de todas as ofertas ativas com preço, desconto e link",
    mimeType: "application/json",
  },
  {
    uri: "frontmk://offers/flash",
    name: "Flash Deals Feed",
    description: "Ofertas relâmpago ativas ordenadas por maior desconto",
    mimeType: "application/json",
  },
  {
    uri: "frontmk://categories",
    name: "Catalog Categories",
    description: "Categorias disponíveis e contagem de ofertas ativas",
    mimeType: "application/json",
  },
];

function mcpJsonResponse(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...MCP_CORS_HEADERS,
    },
  });
}

function normalizeText(value) {
  return String(value || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
}

function decodeFirestoreValue(val) {
  if (!val || typeof val !== "object") return null;
  if ("stringValue" in val) return val.stringValue;
  if ("booleanValue" in val) return Boolean(val.booleanValue);
  if ("integerValue" in val) return Number(val.integerValue);
  if ("doubleValue" in val) return Number(val.doubleValue);
  if ("timestampValue" in val) return val.timestampValue;
  if ("nullValue" in val) return null;
  if ("arrayValue" in val) {
    return (val.arrayValue.values || []).map(decodeFirestoreValue);
  }
  if ("mapValue" in val) {
    const out = {};
    const fields = val.mapValue.fields || {};
    for (const [k, v] of Object.entries(fields)) {
      out[k] = decodeFirestoreValue(v);
    }
    return out;
  }
  return null;
}

function decodeFirestoreDocument(doc) {
  const id = String(doc?.name || "").split("/").pop() || "";
  const fields = doc?.fields || {};
  const obj = { id };
  for (const [k, v] of Object.entries(fields)) {
    obj[k] = decodeFirestoreValue(v);
  }
  return obj;
}

const FIRESTORE_FETCH_TIMEOUT_MS = 8000;

async function fetchWithTimeout(url, options, timeoutMs = FIRESTORE_FETCH_TIMEOUT_MS) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...options, signal: controller.signal });
  } catch (err) {
    if (err?.name === "AbortError") {
      throw new Error(`Firestore public read timed out after ${timeoutMs}ms`);
    }
    throw err;
  } finally {
    clearTimeout(timer);
  }
}

async function fetchPublicCollection(env, collectionPath, pageSize = 200) {
  // Test hooks allowing deterministic offline unit tests for both data and failure modes
  if (env && env.__TEST_FIRESTORE_ERRORS && env.__TEST_FIRESTORE_ERRORS[collectionPath]) {
    throw new Error(String(env.__TEST_FIRESTORE_ERRORS[collectionPath]));
  }
  if (env && env.__TEST_FIRESTORE_DATA) {
    const mockData = env.__TEST_FIRESTORE_DATA[collectionPath];
    return Array.isArray(mockData) ? mockData : [];
  }

  // Short-lived edge cache keeps catalog, price history, and shared memory fast
  // without making public data stale for long.
  const cacheable =
    collectionPath === "offers" ||
    collectionPath === "mk_global_memory" ||
    collectionPath.includes("/price_history");
  const edgeCache = globalThis.caches?.default;
  const cacheKey = new Request("https://mk-data-cache.invalid/" + encodeURIComponent(collectionPath) + "?pageSize=" + pageSize);
  if (cacheable && edgeCache) {
    try {
      const cached = await edgeCache.match(cacheKey);
      if (cached) return await cached.json();
    } catch {
      // Cache is an optimization; Firestore remains the source of truth.
    }
  }

  const projectId = (env?.FIREBASE_PROJECT_ID || "appatualizacao-7216a").trim();
  const databaseId = (env?.FIRESTORE_DATABASE_ID || "(default)").trim();
  const apiKey = (env?.FIREBASE_API_KEY || "").trim();
  const baseUrl = "https://firestore.googleapis.com/v1/projects/" + encodeURIComponent(projectId) +
    "/databases/" + encodeURIComponent(databaseId) + "/documents";

  const pathParts = collectionPath.split("/");
  const collectionId = pathParts[pathParts.length - 1];
  const filters = [];
  const addFilter = (fieldPath, value) => ({
    fieldFilter: {
      field: { fieldPath },
      op: "EQUAL",
      value: typeof value === "boolean" ? { booleanValue: value } : { stringValue: value },
    },
  });

  // Firestore Security Rules require public list queries to include matching filters.
  if (["offers", "categories", "mk_global_memory"].includes(collectionId)) {
    filters.push(addFilter("active", true));
  } else if (collectionId === "campaigns") {
    filters.push(addFilter("active", true));
    filters.push(addFilter("targetSegment", "ALL"));
  } else if (collectionId === "price_history" && pathParts.length >= 3) {
    filters.push(addFilter("offerId", pathParts[1]));
    filters.push(addFilter("offerActive", true));
  }

  const pageLimit = Math.min(Math.max(pageSize, 1), 300);
  const structuredQuery = {
    from: [{ collectionId, ...(collectionId === "price_history" && pathParts.length === 1 ? { allDescendants: true } : {}) }],
    limit: pageLimit,
  };
  if (filters.length === 1) structuredQuery.where = filters[0];
  else if (filters.length > 1) structuredQuery.where = { compositeFilter: { op: "AND", filters } };

  // Firestore runQuery has no pageToken. Use an ordered document-name cursor
  // for the complete active-offer catalog and per-offer price history.
  const shouldPage = collectionId === "offers" || (collectionId === "price_history" && pathParts.length >= 3);
  if (shouldPage) {
    structuredQuery.orderBy = [{ field: { fieldPath: "__name__" }, direction: "ASCENDING" }];
  }
  const parentPath = pathParts.length > 1 ? "/" + pathParts.slice(0, -1).join("/") : "";
  const endpoint = baseUrl + parentPath + ":runQuery" + (apiKey ? "?key=" + encodeURIComponent(apiKey) : "");
  const documents = [];
  let cursor = null;
  const maxPages = shouldPage ? 20 : 1;
  const timeoutMs = Number(env?.FIRESTORE_FETCH_TIMEOUT_MS) > 0
    ? Number(env.FIRESTORE_FETCH_TIMEOUT_MS)
    : FIRESTORE_FETCH_TIMEOUT_MS;

  for (let page = 0; page < maxPages; page += 1) {
    const query = { ...structuredQuery };
    if (cursor) {
      query.startAt = {
        values: [{ referenceValue: cursor }],
        before: false,
      };
    }
    const res = await fetchWithTimeout(
      endpoint,
      {
        method: "POST",
        headers: { Accept: "application/json", "Content-Type": "application/json" },
        body: JSON.stringify({ structuredQuery: query }),
      },
      timeoutMs
    );

    if (!res.ok) {
      await res.text();
      if (res.status === 404) return [];
      throw new Error("Firestore public read failed (HTTP " + res.status + ") for " + collectionPath);
    }

    const rows = await res.json();
    const batch = (Array.isArray(rows) ? rows : [])
      .filter((row) => row && row.document)
      .map((row) => row.document);
    documents.push(...batch);
    if (!shouldPage || batch.length < pageLimit) break;

    const nextCursor = batch[batch.length - 1]?.name;
    if (!nextCursor || nextCursor === cursor) break;
    cursor = nextCursor;
  }

  const decoded = documents.map(decodeFirestoreDocument);
  if (cacheable && edgeCache) {
    try {
      await edgeCache.put(cacheKey, new Response(JSON.stringify(decoded), {
        headers: {
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "public, max-age=60",
        },
      }));
    } catch {
      // Cache write failures must not fail a catalog query.
    }
  }
  return decoded;
}
async function fetchActiveOffers(env) {
  const docs = await fetchPublicCollection(env, "offers", 300);
  return docs
    .filter((o) => o.active !== false)
    .map((o) => ({
      id: o.id,
      title: String(o.title || ""),
      description: String(o.description || ""),
      category: String(o.category || "Geral"),
      platform: String(o.platform || "OTHER"),
      promoPrice: Number(o.promoPrice || 0),
      originalPrice: Number(o.originalPrice || 0),
      discountPercent: Number(o.discountPercent || 0),
      couponCode: String(o.couponCode || ""),
      flashDeal: Boolean(o.flashDeal),
      stockCount: Number(o.stockCount || 0),
      imageUrl: String(o.imageUrl || ""),
      affiliateUrl: String(o.affiliateUrl || ""),
      createdAt: o.createdAt || null,
      updatedAt: o.updatedAt || null,
    }));
}

function buildOverview(offers, categories) {
  const categoryStats = new Map();
  for (const cat of categories) {
    const name = String(cat.name || cat.id || "").trim();
    if (name) {
      categoryStats.set(name, { name, activeOffersCount: 0, maxDiscountPercent: 0, minPrice: null });
    }
  }

  let flashCount = 0;
  let maxDiscount = 0;
  let minPrice = null;
  let maxPrice = null;

  for (const offer of offers) {
    if (offer.flashDeal) flashCount += 1;
    if (offer.discountPercent > maxDiscount) maxDiscount = offer.discountPercent;
    if (offer.promoPrice > 0) {
      if (minPrice === null || offer.promoPrice < minPrice) minPrice = offer.promoPrice;
      if (maxPrice === null || offer.promoPrice > maxPrice) maxPrice = offer.promoPrice;
    }

    const catName = offer.category || "Geral";
    const entry = categoryStats.get(catName) || {
      name: catName,
      activeOffersCount: 0,
      maxDiscountPercent: 0,
      minPrice: null,
    };
    entry.activeOffersCount += 1;
    if (offer.discountPercent > entry.maxDiscountPercent) {
      entry.maxDiscountPercent = offer.discountPercent;
    }
    if (offer.promoPrice > 0 && (entry.minPrice === null || offer.promoPrice < entry.minPrice)) {
      entry.minPrice = offer.promoPrice;
    }
    categoryStats.set(catName, entry);
  }

  const categoryList = Array.from(categoryStats.values()).sort(
    (a, b) => b.activeOffersCount - a.activeOffersCount || a.name.localeCompare(b.name)
  );

  return {
    app: "FrontMK Offers",
    protocol: "MCP JSON-RPC 2.0",
    accessPolicy: "open-public-read-only",
    timestampIso: new Date().toISOString(),
    totalActiveOffers: offers.length,
    flashDealsCount: flashCount,
    maxDiscountPercent: maxDiscount,
    minPromoPriceBrl: minPrice,
    maxPromoPriceBrl: maxPrice,
    categoriesCount: categoryList.length,
    categories: categoryList,
  };
}

function clampLimit(raw, fallback = 15, maxVal = 50) {
  const n = Number(raw);
  if (!Number.isFinite(n) || n <= 0) return fallback;
  return Math.min(Math.floor(n), maxVal);
}

export async function executeMcpTool(name, args, env) {
  const safeArgs = args && typeof args === "object" ? args : {};

  switch (name) {
    case "get_catalog_overview": {
      const [offers, categories] = await Promise.all([
        fetchActiveOffers(env),
        fetchPublicCollection(env, "categories", 100),
      ]);
      return buildOverview(offers, categories);
    }

    case "list_categories": {
      const [offers, categories] = await Promise.all([
        fetchActiveOffers(env),
        fetchPublicCollection(env, "categories", 100),
      ]);
      const overview = buildOverview(offers, categories);
      return {
        totalCategories: overview.categoriesCount,
        categories: overview.categories,
      };
    }

    case "list_new_promotions": {
      const limit = clampLimit(safeArgs.limit, 15, 50);
      const catFilter = normalizeText(safeArgs.category);
      const [offers, campaigns] = await Promise.all([
        fetchActiveOffers(env),
        fetchPublicCollection(env, "campaigns", 50),
      ]);

      const sortedOffers = offers
        .filter((o) => !catFilter || normalizeText(o.category).includes(catFilter))
        .sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")))
        .slice(0, limit);

      const publicCampaigns = campaigns
        .filter((c) => !c.targetSegment || c.targetSegment === "ALL")
        .sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")))
        .slice(0, 10)
        .map((c) => ({
          id: c.id,
          title: String(c.title || ""),
          message: String(c.message || ""),
          targetSegment: String(c.targetSegment || "ALL"),
          createdAt: c.createdAt || null,
        }));

      return {
        totalReturned: sortedOffers.length,
        newestOffers: sortedOffers,
        activeCampaigns: publicCampaigns,
      };
    }

    case "list_flash_deals": {
      const limit = clampLimit(safeArgs.limit, 15, 50);
      const offers = await fetchActiveOffers(env);
      const flash = offers
        .filter((o) => o.flashDeal)
        .sort((a, b) => b.discountPercent - a.discountPercent || a.promoPrice - b.promoPrice)
        .slice(0, limit);
      return {
        totalFlashDeals: flash.length,
        flashDeals: flash,
      };
    }

    case "search_offers": {
      const limit = clampLimit(safeArgs.limit, 15, 50);
      const queryNorm = normalizeText(safeArgs.query);
      const queryTokens = queryNorm ? queryNorm.split(/\s+/).filter(Boolean) : [];
      const catFilter = normalizeText(safeArgs.category);
      const platformFilter = normalizeText(safeArgs.platform);
      const maxPrice = Number.isFinite(Number(safeArgs.maxPrice)) && Number(safeArgs.maxPrice) > 0
        ? Number(safeArgs.maxPrice)
        : null;
      const minDiscount = Number.isFinite(Number(safeArgs.minDiscount)) && Number(safeArgs.minDiscount) > 0
        ? Number(safeArgs.minDiscount)
        : 0;

      const offers = await fetchActiveOffers(env);
      const filtered = offers
        .filter((o) => {
          if (catFilter && !normalizeText(o.category).includes(catFilter)) return false;
          if (platformFilter && !normalizeText(o.platform).includes(platformFilter)) return false;
          if (maxPrice !== null && o.promoPrice > maxPrice) return false;
          if (minDiscount > 0 && o.discountPercent < minDiscount) return false;
          if (queryTokens.length > 0) {
            const haystack = normalizeText(`${o.title} ${o.description} ${o.category} ${o.platform} ${o.couponCode}`);
            return queryTokens.every((tok) => haystack.includes(tok));
          }
          return true;
        })
        .sort((a, b) => {
          if (a.flashDeal !== b.flashDeal) return a.flashDeal ? -1 : 1;
          return b.discountPercent - a.discountPercent || a.promoPrice - b.promoPrice;
        })
        .slice(0, limit);

      return {
        query: safeArgs.query || "",
        totalMatched: filtered.length,
        offers: filtered,
      };
    }

    case "get_offer_details": {
      const offerId = String(safeArgs.offerId || "").trim();
      if (!offerId) {
        throw new Error("Parâmetro obrigatório 'offerId' ausente.");
      }
      const offers = await fetchActiveOffers(env);
      const found = offers.find((o) => o.id === offerId);
      if (!found) {
        return { found: false, offerId, error: "Oferta não encontrada ou inativa." };
      }
      const priceHistory = await fetchPublicCollection(env, `offers/${encodeURIComponent(offerId)}/price_history`, 300);
      return {
        found: true,
        offer: found,
        priceHistory: priceHistory.map((h) => ({
          id: h.id,
          promoPrice: Number(h.promoPrice || 0),
          originalPrice: Number(h.originalPrice || 0),
          discountPercent: Number(h.discountPercent || 0),
          recordedAt: h.recordedAt || h.createdAt || null,
        })),
      };
    }

    case "get_trending_memory": {
      const limit = clampLimit(safeArgs.limit, 10, 30);
      const items = await fetchPublicCollection(env, "mk_global_memory", 60);
      const ranked = items
        .sort((a, b) => Number(b.usageCount || 0) - Number(a.usageCount || 0))
        .slice(0, limit)
        .map((m) => ({
          id: m.id,
          displayLabel: String(m.displayLabel || m.topicKey || ""),
          category: String(m.category || ""),
          winningOfferTitle: String(m.winningOfferTitle || ""),
          avgPrice: Number(m.avgPrice || 0),
          avgDiscount: Number(m.avgDiscount || 0),
          usageCount: Number(m.usageCount || 1),
        }));
      return {
        totalReturned: ranked.length,
        trendingTopics: ranked,
      };
    }

    default:
      throw new Error(`Ferramenta MCP desconhecida: ${name}`);
  }
}

async function readMcpResource(uri, env) {
  switch (uri) {
    case "frontmk://catalog/overview": {
      const [offers, categories] = await Promise.all([
        fetchActiveOffers(env),
        fetchPublicCollection(env, "categories", 100),
      ]);
      return buildOverview(offers, categories);
    }
    case "frontmk://offers/active": {
      const offers = await fetchActiveOffers(env);
      return { totalActiveOffers: offers.length, offers };
    }
    case "frontmk://offers/flash": {
      const offers = await fetchActiveOffers(env);
      const flash = offers.filter((o) => o.flashDeal).sort((a, b) => b.discountPercent - a.discountPercent);
      return { totalFlashDeals: flash.length, flashDeals: flash };
    }
    case "frontmk://categories": {
      const [offers, categories] = await Promise.all([
        fetchActiveOffers(env),
        fetchPublicCollection(env, "categories", 100),
      ]);
      const overview = buildOverview(offers, categories);
      return { totalCategories: overview.categoriesCount, categories: overview.categories };
    }
    default:
      throw new Error(`Recurso MCP desconhecido: ${uri}`);
  }
}

export function buildMcpDiscoveryManifest(requestUrl) {
  const origin = new URL(requestUrl).origin;
  const endpoint = `${origin}/mcp`;
  return {
    ok: true,
    protocol: "MCP",
    protocolVersion: MCP_PROTOCOL_VERSION,
    transport: "streamable-http-jsonrpc",
    auth: "none (open public read-only)",
    cors: "*",
    endpoint,
    manifestUrl: `${origin}/mcp/manifest.json`,
    serverInfo: MCP_SERVER_INFO,
    tools: MCP_TOOLS.map((t) => ({ name: t.name, description: t.description })),
    resources: MCP_RESOURCES,
    clientConfigExample: {
      mcpServers: {
        "frontmk-offers": {
          url: endpoint,
          transport: "http",
        },
      },
    },
  };
}

export async function handleMcpRequest(request, env) {
  const method = request.method.toUpperCase();
  const url = new URL(request.url);

  if (method === "OPTIONS") {
    return new Response(null, { status: 204, headers: MCP_CORS_HEADERS });
  }

  if (method === "GET") {
    return mcpJsonResponse(buildMcpDiscoveryManifest(request.url), 200);
  }

  if (method !== "POST") {
    return mcpJsonResponse(
      { jsonrpc: "2.0", id: null, error: { code: -32600, message: "Use POST (JSON-RPC 2.0) ou GET (discovery)." } },
      405
    );
  }

  let body;
  try {
    body = await request.json();
  } catch {
    return mcpJsonResponse(
      { jsonrpc: "2.0", id: null, error: { code: -32700, message: "Parse error: JSON inválido." } },
      400
    );
  }

  const rpcId = body?.id ?? null;
  const rpcMethod = String(body?.method || "");
  const params = body?.params || {};

  // JSON-RPC notifications (no id, e.g. notifications/initialized) return 202 Accepted
  if (rpcMethod.startsWith("notifications/")) {
    return new Response(null, { status: 202, headers: MCP_CORS_HEADERS });
  }

  try {
    if (rpcMethod === "initialize") {
      return mcpJsonResponse({
        jsonrpc: "2.0",
        id: rpcId,
        result: {
          protocolVersion: MCP_PROTOCOL_VERSION,
          capabilities: {
            tools: { listChanged: false },
            resources: { subscribe: false, listChanged: false },
          },
          serverInfo: MCP_SERVER_INFO,
          instructions:
            "Conexão MCP pública do FrontMK Offers. Use tools/list e tools/call para consultar catálogo, promoções, ofertas relâmpago, categorias e histórico de preços.",
        },
      });
    }

    if (rpcMethod === "ping") {
      return mcpJsonResponse({
        jsonrpc: "2.0",
        id: rpcId,
        result: { status: "ok", timestampIso: new Date().toISOString() },
      });
    }

    if (rpcMethod === "tools/list") {
      return mcpJsonResponse({
        jsonrpc: "2.0",
        id: rpcId,
        result: { tools: MCP_TOOLS },
      });
    }

    if (rpcMethod === "tools/call") {
      const toolName = String(params.name || "");
      const toolArgs = params.arguments || {};
      const data = await executeMcpTool(toolName, toolArgs, env);
      return mcpJsonResponse({
        jsonrpc: "2.0",
        id: rpcId,
        result: {
          content: [
            {
              type: "text",
              text: JSON.stringify(data, null, 2),
            },
          ],
          structuredContent: data,
          isError: false,
        },
      });
    }

    if (rpcMethod === "resources/list") {
      return mcpJsonResponse({
        jsonrpc: "2.0",
        id: rpcId,
        result: { resources: MCP_RESOURCES },
      });
    }

    if (rpcMethod === "resources/read") {
      const uri = String(params.uri || "");
      const data = await readMcpResource(uri, env);
      return mcpJsonResponse({
        jsonrpc: "2.0",
        id: rpcId,
        result: {
          contents: [
            {
              uri,
              mimeType: "application/json",
              text: JSON.stringify(data, null, 2),
            },
          ],
        },
      });
    }

    return mcpJsonResponse({
      jsonrpc: "2.0",
      id: rpcId,
      error: { code: -32601, message: `Método MCP não suportado: ${rpcMethod}` },
    });
  } catch (err) {
    return mcpJsonResponse({
      jsonrpc: "2.0",
      id: rpcId,
      error: {
        code: -32603,
        message: err?.message || `Erro ao executar ${rpcMethod} em ${url.pathname}`,
      },
    });
  }
}
