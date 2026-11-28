/**
 * Real live verification script for Cloudflare R2 (`appoffer-media`) via official Cloudflare API v4.
 *
 * Security guarantees:
 * - Reads `CLOUDFLARE_API_TOKEN` exclusively from `process.env`.
 * - NEVER logs, prints, or persists the token value.
 * - NEVER derives or invents AWS/S3 Access Key ID or Secret Access Key from the API token.
 * - Reports real HTTP responses honestly without simulating or mocking any operation.
 */

const ACCOUNT_ID = process.env.R2_ACCOUNT_ID || "7b6b27d12265ebd16b19f2cf1577f778";
const BUCKET_NAME = process.env.R2_BUCKET_NAME || "appoffer-media";
const API_TOKEN = process.env.CLOUDFLARE_API_TOKEN || "";

if (!API_TOKEN) {
  console.error("ERROR: Set CLOUDFLARE_API_TOKEN in the environment before running verify-r2-live.mjs");
  process.exit(1);
}

const API_BASE = `https://api.cloudflare.com/client/v4/accounts/${ACCOUNT_ID}/r2/buckets/${BUCKET_NAME}`;

async function cfRequest(url, options = {}) {
  const headers = {
    Authorization: `Bearer ${API_TOKEN}`,
    ...(options.headers || {}),
  };
  const response = await fetch(url, { ...options, headers });
  const contentType = response.headers.get("content-type") || "";
  let parsed = null;
  let rawText = "";
  if (contentType.includes("application/json")) {
    parsed = await response.json();
  } else {
    rawText = await response.text();
  }
  return {
    status: response.status,
    ok: response.ok,
    contentType,
    json: parsed,
    text: rawText.slice(0, 300),
  };
}

async function main() {
  const report = {
    accountId: ACCOUNT_ID,
    bucketName: BUCKET_NAME,
    checks: {},
  };

  // 1. Validate API Token Authentication
  const tokenVerify = await cfRequest("https://api.cloudflare.com/client/v4/user/tokens/verify");
  const accountTokenVerify = await cfRequest(
    `https://api.cloudflare.com/client/v4/accounts/${ACCOUNT_ID}/tokens/verify`
  );
  report.checks.tokenAuthentication = {
    userEndpointStatus: tokenVerify.status,
    userEndpointSuccess: Boolean(tokenVerify.json?.success),
    accountEndpointStatus: accountTokenVerify.status,
    accountEndpointSuccess: Boolean(accountTokenVerify.json?.success),
    status:
      accountTokenVerify.json?.result?.status ||
      tokenVerify.json?.result?.status ||
      "unknown",
    expiresOn:
      accountTokenVerify.json?.result?.expires_on ||
      tokenVerify.json?.result?.expires_on ||
      null,
  };

  // 2. Validate Bucket Connection & Metadata
  const bucketInfo = await cfRequest(API_BASE);
  report.checks.bucketConnection = {
    status: bucketInfo.status,
    success: Boolean(bucketInfo.json?.success),
    bucket: bucketInfo.json?.result || null,
    errors: bucketInfo.json?.errors || [],
  };

  // 3. Validate Bucket Privacy (r2.dev disabled + CORS empty)
  const managedDomain = await cfRequest(`${API_BASE}/domains/managed`);
  const corsCheck = await cfRequest(`${API_BASE}/cors`);
  report.checks.bucketPrivacy = {
    r2DevStatus: managedDomain.status,
    r2DevEnabled: managedDomain.json?.result?.enabled ?? null,
    r2DevErrors: managedDomain.json?.errors || [],
    corsStatus: corsCheck.status,
    corsRulesCount: Array.isArray(corsCheck.json?.result?.rules)
      ? corsCheck.json.result.rules.length
      : null,
    corsErrors: corsCheck.json?.errors || [],
  };

  // 4. Real Object Lifecycle Probe via Cloudflare v4 REST API (never fakes S3 keys!)
  const testKey = `diagnostics/live-probe-${Date.now()}.txt`;
  const testPayload = `frontmk-r2-live-probe-${Date.now()}`;

  const putProbe = await cfRequest(`${API_BASE}/objects/${encodeURIComponent(testKey)}`, {
    method: "PUT",
    headers: { "Content-Type": "text/plain; charset=utf-8" },
    body: testPayload,
  });

  let getProbe = null;
  let deleteProbe = null;
  if (putProbe.ok) {
    getProbe = await cfRequest(`${API_BASE}/objects/${encodeURIComponent(testKey)}`, {
      method: "GET",
    });
    deleteProbe = await cfRequest(`${API_BASE}/objects/${encodeURIComponent(testKey)}`, {
      method: "DELETE",
    });
  }

  report.checks.restObjectLifecycle = {
    testKey,
    putStatus: putProbe.status,
    putOk: putProbe.ok,
    putErrors: putProbe.json?.errors || (putProbe.ok ? [] : [putProbe.text]),
    getStatus: getProbe?.status ?? null,
    getMatchedPayload: getProbe ? getProbe.text === testPayload : null,
    deleteStatus: deleteProbe?.status ?? null,
    deleteOk: deleteProbe?.ok ?? null,
    note: putProbe.ok
      ? "Direct Cloudflare API v4 object PUT/GET/DELETE succeeded."
      : "Cloudflare R2 REST API v4 returned non-2xx for direct object PUT; object operations run via the Cloudflare Worker R2 binding (APPOFFER_MEDIA) or require dedicated R2 S3 Access Key ID + Secret Access Key (never derived from the API token).",
  };

  // 5. List Buckets or Objects probe
  const listBuckets = await cfRequest(
    `https://api.cloudflare.com/client/v4/accounts/${ACCOUNT_ID}/r2/buckets`
  );
  report.checks.listBuckets = {
    status: listBuckets.status,
    success: Boolean(listBuckets.json?.success),
    bucketCount: Array.isArray(listBuckets.json?.result?.buckets)
      ? listBuckets.json.result.buckets.length
      : null,
    errors: listBuckets.json?.errors || [],
  };

  console.log(JSON.stringify(report, null, 2));
}

main().catch((err) => {
  console.error("Verification error:", err.message);
  process.exit(1);
});
