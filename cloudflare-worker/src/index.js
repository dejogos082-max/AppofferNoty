import { handleMcpRequest } from "./mcp.js";
import { handleAiChatRequest } from "./aiGateway.js";
import { handleMkWorkersAiChatRequest } from "./workersAiGateway.js";

/**
 * FrontMK Offers — Private Cloudflare R2 Media Gateway Worker (`appoffer-media`).
 *
 * Security & Access Policy:
 * - Private R2 bucket (`r2.dev` disabled, no bucket-level CORS) accessed strictly via
 *   the native `env.APPOFFER_MEDIA` Worker binding.
 * - Read / Delivery (`GET` / `HEAD` `/media/object/:key`): Publicly readable without login,
 *   restricted strictly to validated media prefixes (`products/`, `profiles/`, `ai-media/`, `admin/`).
 * - Write / Upload / List / Delete: Requires a verified Firebase Auth ID token
 *   (`Authorization: Bearer <firebase_id_token>`) verified via RS256 against Google's
 *   official x509 certificates (`securetoken.google.com/<FIREBASE_PROJECT_ID>`).
 * - Folder RBAC:
 *   - `profiles/<uid>/...` and `ai-media/<uid>/...`: Owner (`uid`) or Admin (`ADMIN_EMAIL`).
 *   - `products/cutouts/...`, `products/photos/...`, `admin/attachments/...`: Admin only.
 * - Strict MIME + magic-byte validation, max file size enforcement, unique UUID keys,
 *   SHA-256 integrity hashing, and zero secrets/tokens ever logged or returned.
 */

const GOOGLE_CERTS_URL =
  "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";

const ALLOWED_TOP_PREFIXES = ["products/", "profiles/", "ai-media/", "admin/"];
const VALID_FOLDERS = new Set([
  "products/cutouts",
  "products/photos",
  "profiles",
  "ai-media",
  "admin/attachments",
]);

const MAX_IMAGE_BYTES = 5 * 1024 * 1024; // 5 MB for images
const MAX_DOCUMENT_BYTES = 10 * 1024 * 1024; // 10 MB for admin PDF attachments

const MIME_TO_EXT = {
  "image/png": "png",
  "image/jpeg": "jpg",
  "image/webp": "webp",
  "application/pdf": "pdf",
};

const certCache = {
  keys: new Map(),
  expiresAt: 0,
};

function jsonResponse(payload, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "X-Content-Type-Options": "nosniff",
      "Cache-Control": "no-store",
      ...extraHeaders,
    },
  });
}

function base64UrlToUint8Array(input) {
  const normalized = input.replace(/-/g, "+").replace(/_/g, "/");
  const pad = normalized.length % 4 === 0 ? "" : "=".repeat(4 - (normalized.length % 4));
  const binary = atob(normalized + pad);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function pemCertToDer(pem) {
  const b64 = pem
    .replace(/-----BEGIN CERTIFICATE-----/g, "")
    .replace(/-----END CERTIFICATE-----/g, "")
    .replace(/\s+/g, "");
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

/**
 * Extracts SubjectPublicKeyInfo (SPKI) bytes from an X.509 DER certificate so WebCrypto
 * `crypto.subtle.importKey("spki", ...)` can verify Firebase RS256 ID tokens natively.
 */
function extractSpkiFromX509Der(der) {
  function readTagLength(buf, offset) {
    const tag = buf[offset];
    let lenByte = buf[offset + 1];
    let headerLen = 2;
    let length = lenByte;
    if ((lenByte & 0x80) !== 0) {
      const count = lenByte & 0x7f;
      length = 0;
      for (let i = 0; i < count; i += 1) {
        length = (length << 8) | buf[offset + 2 + i];
      }
      headerLen = 2 + count;
    }
    return { tag, headerLen, length, totalLen: headerLen + length };
  }

  // Outer Certificate SEQUENCE -> TBS Certificate SEQUENCE
  const certSeq = readTagLength(der, 0);
  let pos = certSeq.headerLen;
  const tbsSeq = readTagLength(der, pos);
  pos += tbsSeq.headerLen;

  // Optional [0] version
  if (der[pos] === 0xa0) {
    pos += readTagLength(der, pos).totalLen;
  }
  // serialNumber, signature, issuer, validity, subject (5 fields)
  for (let i = 0; i < 5; i += 1) {
    pos += readTagLength(der, pos).totalLen;
  }
  // subjectPublicKeyInfo SEQUENCE
  const spki = readTagLength(der, pos);
  return der.slice(pos, pos + spki.totalLen);
}

async function importVerificationKey(pemOrJwk) {
  if (typeof pemOrJwk === "object" && pemOrJwk !== null) {
    return crypto.subtle.importKey(
      "jwk",
      pemOrJwk,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"]
    );
  }
  const der = pemCertToDer(pemOrJwk);
  const spki = extractSpkiFromX509Der(der);
  return crypto.subtle.importKey(
    "spki",
    spki,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
}

async function fetchGoogleCertKey(kid, env) {
  // Support deterministic local unit-test verification key injection (test harness only)
  if (env && env.__TEST_JWKS_MAP && env.__TEST_JWKS_MAP[kid]) {
    return importVerificationKey(env.__TEST_JWKS_MAP[kid]);
  }

  const now = Date.now();
  if (certCache.expiresAt > now && certCache.keys.has(kid)) {
    return certCache.keys.get(kid);
  }

  const res = await fetch(GOOGLE_CERTS_URL);
  if (!res.ok) {
    throw new Error("Unable to fetch Firebase public verification keys");
  }
  const cacheControl = res.headers.get("cache-control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const ttlSec = maxAgeMatch ? Number(maxAgeMatch[1]) : 3600;
  const certsJson = await res.json();

  certCache.keys.clear();
  for (const [keyId, pem] of Object.entries(certsJson)) {
    certCache.keys.set(keyId, await importVerificationKey(pem));
  }
  certCache.expiresAt = now + Math.max(60, ttlSec) * 1000;

  return certCache.keys.get(kid) || null;
}

export async function verifyFirebaseIdToken(request, env) {
  const authHeader = request.headers.get("authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    return { ok: false, status: 401, error: "Authorization Bearer token is required" };
  }
  const token = authHeader.slice(7).trim();
  const parts = token.split(".");
  if (parts.length !== 3) {
    return { ok: false, status: 401, error: "Malformed JWT token" };
  }

  try {
    const header = JSON.parse(new TextDecoder().decode(base64UrlToUint8Array(parts[0])));
    const payload = JSON.parse(new TextDecoder().decode(base64UrlToUint8Array(parts[1])));
    const signature = base64UrlToUint8Array(parts[2]);

    if (header.alg !== "RS256" || typeof header.kid !== "string" || !header.kid) {
      return { ok: false, status: 401, error: "Unsupported JWT algorithm or missing kid" };
    }

    const projectId = env.FIREBASE_PROJECT_ID;
    if (!projectId) {
      return { ok: false, status: 500, error: "Worker FIREBASE_PROJECT_ID is not configured" };
    }

    const nowSec = Math.floor(Date.now() / 1000);
    if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
      return { ok: false, status: 401, error: "Token expired" };
    }
    if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) {
      return { ok: false, status: 401, error: "Invalid token issue time" };
    }
    if (payload.aud !== projectId) {
      return { ok: false, status: 401, error: "Invalid token audience" };
    }
    if (payload.iss !== `https://securetoken.google.com/${projectId}`) {
      return { ok: false, status: 401, error: "Invalid token issuer" };
    }
    if (typeof payload.sub !== "string" || !/^[a-zA-Z0-9_\-]{3,128}$/.test(payload.sub)) {
      return { ok: false, status: 401, error: "Invalid token subject" };
    }

    const key = await fetchGoogleCertKey(header.kid, env);
    if (!key) {
      return { ok: false, status: 401, error: "Unknown JWT signing key" };
    }

    const signingInput = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
    const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, signature, signingInput);
    if (!valid) {
      return { ok: false, status: 401, error: "Invalid JWT signature" };
    }

    const adminEmail = (env.ADMIN_EMAIL || "").trim().toLowerCase();
    const userEmail = typeof payload.email === "string" ? payload.email.trim().toLowerCase() : "";
    const emailVerified = payload.email_verified === true;
    const isAdmin =
      Boolean(adminEmail && userEmail === adminEmail && emailVerified) ||
      payload.admin === true;

    return {
      ok: true,
      user: {
        uid: payload.sub,
        email: userEmail,
        emailVerified,
        isAdmin,
        authMode: "firebase_jwt",
      },
    };
  } catch {
    return { ok: false, status: 401, error: "Token verification failed" };
  }
}

function timingSafeEqualStrings(a, b) {
  const enc = new TextEncoder();
  const aBytes = enc.encode(String(a));
  const bBytes = enc.encode(String(b));
  const maxLen = Math.max(aBytes.length, bBytes.length);
  let diff = aBytes.length ^ bBytes.length;
  for (let i = 0; i < maxLen; i += 1) {
    diff |= (aBytes[i] || 0) ^ (bBytes[i] || 0);
  }
  return diff === 0;
}

/**
 * Authenticates mutating/list requests using either:
 * 1) Server-side service secret (`X-Worker-Token` matched in constant time against
 *    Cloudflare Worker secret `env.R2_MEDIA_WORKER_TOKEN`) for trusted backend/admin tools, OR
 * 2) Verified Firebase Auth RS256 ID Token (`Authorization: Bearer <jwt>`) for Android app users.
 */
export async function authenticateWriteRequest(request, env) {
  const presentedWorkerToken = (request.headers.get("x-worker-token") || "").trim();
  if (presentedWorkerToken.length > 0) {
    const expectedWorkerToken = (env.R2_MEDIA_WORKER_TOKEN || "").trim();
    if (expectedWorkerToken.length < 32) {
      return { ok: false, status: 401, error: "Worker service token is not enabled" };
    }
    if (!timingSafeEqualStrings(presentedWorkerToken, expectedWorkerToken)) {
      return { ok: false, status: 401, error: "Invalid worker service token" };
    }
    return {
      ok: true,
      user: {
        uid: "worker_service",
        email: (env.ADMIN_EMAIL || "").trim().toLowerCase(),
        emailVerified: true,
        isAdmin: true,
        authMode: "worker_token",
      },
    };
  }
  return verifyFirebaseIdToken(request, env);
}

export function detectMimeFromMagicBytes(bytes) {
  if (!(bytes instanceof Uint8Array) || bytes.length < 12) return null;

  // PNG: 89 50 4E 47 0D 0A 1A 0A
  if (
    bytes[0] === 0x89 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x4e &&
    bytes[3] === 0x47 &&
    bytes[4] === 0x0d &&
    bytes[5] === 0x0a &&
    bytes[6] === 0x1a &&
    bytes[7] === 0x0a
  ) {
    return "image/png";
  }

  // JPEG: FF D8 FF
  if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) {
    return "image/jpeg";
  }

  // WEBP: RIFF....WEBP
  if (
    bytes[0] === 0x52 &&
    bytes[1] === 0x49 &&
    bytes[2] === 0x46 &&
    bytes[3] === 0x46 &&
    bytes[8] === 0x57 &&
    bytes[9] === 0x45 &&
    bytes[10] === 0x42 &&
    bytes[11] === 0x50
  ) {
    return "image/webp";
  }

  // PDF: %PDF-
  if (
    bytes[0] === 0x25 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x44 &&
    bytes[3] === 0x46 &&
    bytes[4] === 0x2d
  ) {
    return "application/pdf";
  }

  return null;
}

export function sanitizeObjectKey(rawKey) {
  if (typeof rawKey !== "string") return null;
  let decoded;
  try {
    decoded = decodeURIComponent(rawKey);
  } catch {
    return null;
  }
  const trimmed = decoded.replace(/^\/+/, "");
  if (
    trimmed.length < 5 ||
    trimmed.length > 240 ||
    trimmed.includes("..") ||
    trimmed.includes("\\") ||
    /[\x00-\x1f\x7f]/.test(trimmed) ||
    !/^[a-zA-Z0-9/_\-.]+$/.test(trimmed)
  ) {
    return null;
  }
  if (!ALLOWED_TOP_PREFIXES.some((prefix) => trimmed.startsWith(prefix))) {
    return null;
  }
  return trimmed;
}

function canMutateObjectKey(user, objectKey) {
  if (user.isAdmin) return true;
  if (objectKey.startsWith(`profiles/${user.uid}/`)) return true;
  if (objectKey.startsWith(`ai-media/${user.uid}/`)) return true;
  return false;
}

async function computeSha256Hex(bytes) {
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function generateUniqueMediaId(folder) {
  const tag = folder.startsWith("products/cutouts")
    ? "cut"
    : folder.startsWith("products/photos")
      ? "prd"
      : folder.startsWith("profiles")
        ? "prf"
        : folder.startsWith("ai-media")
          ? "aim"
          : "adm";
  const randomPart = crypto.randomUUID().replace(/-/g, "").slice(0, 20);
  return `${tag}_${randomPart}`;
}

async function handleUpload(request, env) {
  const authResult = await authenticateWriteRequest(request, env);
  if (!authResult.ok) {
    return jsonResponse({ ok: false, error: authResult.error }, authResult.status);
  }
  const user = authResult.user;

  const url = new URL(request.url);
  const rawFolder = (
    request.headers.get("x-media-folder") ||
    url.searchParams.get("folder") ||
    ""
  )
    .trim()
    .toLowerCase();

  if (!VALID_FOLDERS.has(rawFolder)) {
    return jsonResponse(
      {
        ok: false,
        error:
          "Invalid folder. Allowed: products/cutouts, products/photos, profiles, ai-media, admin/attachments",
      },
      400
    );
  }

  // Enforce admin-only vs owner-scoped virtual folders
  const isAdminFolder = rawFolder.startsWith("products/") || rawFolder.startsWith("admin/");
  if (isAdminFolder && !user.isAdmin) {
    return jsonResponse({ ok: false, error: "Admin permission required for this media folder" }, 403);
  }

  const declaredMime = (request.headers.get("content-type") || "")
    .split(";")[0]
    .trim()
    .toLowerCase();
  if (!MIME_TO_EXT[declaredMime]) {
    return jsonResponse(
      { ok: false, error: "Unsupported MIME type. Allowed: image/png, image/jpeg, image/webp, application/pdf" },
      415
    );
  }
  if (declaredMime === "application/pdf" && rawFolder !== "admin/attachments") {
    return jsonResponse({ ok: false, error: "PDF files are only permitted in admin/attachments" }, 415);
  }

  const rawBuffer = await request.arrayBuffer();
  const bytes = new Uint8Array(rawBuffer);
  if (bytes.byteLength === 0) {
    return jsonResponse({ ok: false, error: "Empty file payload" }, 400);
  }

  const maxAllowed = declaredMime === "application/pdf" ? MAX_DOCUMENT_BYTES : MAX_IMAGE_BYTES;
  if (bytes.byteLength > maxAllowed) {
    return jsonResponse(
      { ok: false, error: `File exceeds maximum allowed size of ${maxAllowed} bytes` },
      413
    );
  }

  const detectedMime = detectMimeFromMagicBytes(bytes);
  if (!detectedMime || detectedMime !== declaredMime) {
    return jsonResponse(
      { ok: false, error: "File binary signature does not match declared Content-Type" },
      415
    );
  }

  const requestedId = (request.headers.get("x-media-id") || "").trim();
  const mediaId = /^[a-zA-Z0-9_\-]{6,64}$/.test(requestedId)
    ? requestedId
    : generateUniqueMediaId(rawFolder);

  const ext = MIME_TO_EXT[detectedMime];
  const virtualPrefix =
    rawFolder === "profiles" || rawFolder === "ai-media"
      ? `${rawFolder}/${user.uid}`
      : rawFolder;
  const objectKey = `${virtualPrefix}/${mediaId}.${ext}`;

  const sha256 = await computeSha256Hex(bytes);
  const uploadedAt = new Date().toISOString();

  await env.APPOFFER_MEDIA.put(objectKey, bytes, {
    httpMetadata: {
      contentType: detectedMime,
      cacheControl: "public, max-age=86400, immutable",
    },
    customMetadata: {
      mediaId,
      folder: rawFolder,
      ownerUid: user.uid,
      sha256,
      uploadedAt,
    },
  });

  const baseOrigin = url.origin;
  return jsonResponse(
    {
      ok: true,
      mediaId,
      bucket: env.R2_BUCKET_NAME || "appoffer-media",
      objectKey,
      folder: rawFolder,
      mimeType: detectedMime,
      sizeBytes: bytes.byteLength,
      sha256,
      uploadedBy: user.uid,
      uploadedAt,
      deliveryPath: `/media/object/${objectKey}`,
      deliveryUrl: `${baseOrigin}/media/object/${objectKey}`,
    },
    201
  );
}

async function handleGetOrHeadObject(request, env, rawKey, headOnly) {
  const objectKey = sanitizeObjectKey(rawKey);
  if (!objectKey) {
    return jsonResponse({ ok: false, error: "Invalid media object key" }, 400);
  }

  const object = headOnly
    ? await env.APPOFFER_MEDIA.head(objectKey)
    : await env.APPOFFER_MEDIA.get(objectKey);

  if (!object) {
    return jsonResponse({ ok: false, error: "Media object not found" }, 404);
  }

  const headers = new Headers();
  if (typeof object.writeHttpMetadata === "function") {
    object.writeHttpMetadata(headers);
  }
  if (!headers.get("Content-Type")) {
    headers.set("Content-Type", object.httpMetadata?.contentType || "application/octet-stream");
  }
  headers.set("Cache-Control", object.httpMetadata?.cacheControl || "public, max-age=86400, immutable");
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("Content-Disposition", "inline");
  if (object.httpEtag) {
    headers.set("ETag", object.httpEtag);
  }
  if (typeof object.size === "number") {
    headers.set("Content-Length", String(object.size));
  }

  return new Response(headOnly ? null : object.body, { status: 200, headers });
}

async function handleListObjects(request, env) {
  const authResult = await authenticateWriteRequest(request, env);
  if (!authResult.ok) {
    return jsonResponse({ ok: false, error: authResult.error }, authResult.status);
  }
  const user = authResult.user;

  const url = new URL(request.url);
  const requestedPrefix = (url.searchParams.get("prefix") || "").trim().replace(/^\/+/, "");
  const limit = Math.min(Math.max(Number(url.searchParams.get("limit") || 50), 1), 100);
  const cursor = url.searchParams.get("cursor") || undefined;

  let effectivePrefix = requestedPrefix;
  if (!user.isAdmin) {
    const allowedUserPrefixes = [`profiles/${user.uid}/`, `ai-media/${user.uid}/`];
    if (!effectivePrefix) {
      effectivePrefix = `profiles/${user.uid}/`;
    } else if (!allowedUserPrefixes.some((p) => effectivePrefix.startsWith(p))) {
      return jsonResponse({ ok: false, error: "Forbidden prefix for current user" }, 403);
    }
  } else if (
    effectivePrefix &&
    !ALLOWED_TOP_PREFIXES.some((p) => effectivePrefix.startsWith(p.replace(/\/$/, "")))
  ) {
    return jsonResponse({ ok: false, error: "Unsupported prefix" }, 400);
  }

  const listing = await env.APPOFFER_MEDIA.list({
    prefix: effectivePrefix,
    limit,
    cursor,
  });

  const objects = (listing.objects || []).map((obj) => ({
    objectKey: obj.key,
    sizeBytes: obj.size,
    etag: obj.etag,
    uploadedAt: obj.uploaded instanceof Date ? obj.uploaded.toISOString() : obj.uploaded,
    mimeType: obj.httpMetadata?.contentType || "application/octet-stream",
    customMetadata: obj.customMetadata || {},
  }));

  return jsonResponse({
    ok: true,
    bucket: env.R2_BUCKET_NAME || "appoffer-media",
    prefix: effectivePrefix,
    truncated: Boolean(listing.truncated),
    cursor: listing.cursor || null,
    objects,
  });
}

async function handleDeleteObject(request, env, rawKey) {
  const authResult = await authenticateWriteRequest(request, env);
  if (!authResult.ok) {
    return jsonResponse({ ok: false, error: authResult.error }, authResult.status);
  }
  const user = authResult.user;

  const objectKey = sanitizeObjectKey(rawKey);
  if (!objectKey) {
    return jsonResponse({ ok: false, error: "Invalid media object key" }, 400);
  }
  if (!canMutateObjectKey(user, objectKey)) {
    return jsonResponse({ ok: false, error: "Forbidden: insufficient permission to delete object" }, 403);
  }

  await env.APPOFFER_MEDIA.delete(objectKey);
  return jsonResponse({
    ok: true,
    deleted: true,
    objectKey,
  });
}

export default {
  async fetch(request, env) {
    try {
      const url = new URL(request.url);
      const { pathname } = url;
      const method = request.method.toUpperCase();

      // Open Public MCP Server (JSON-RPC 2.0 + Discovery) — zero auth, CORS *, works independently of R2
      if (pathname === "/mcp" || pathname === "/mcp/" || pathname === "/mcp/manifest.json") {
        return await handleMcpRequest(request, env);
      }

      // MK Intelligence — Cloudflare Workers AI (authenticated, uses shared catalog/history)
      if (pathname === "/ai/mk-chat" && method === "POST") {
        return await handleMkWorkersAiChatRequest(request, env, authenticateWriteRequest);
      }

      // Authenticated Server-Side AI Streaming Gateway (POST /ai/chat) — keeps API key strictly in Worker Secrets
      if (pathname === "/ai/chat" && method === "POST") {
        return await handleAiChatRequest(request, env, authenticateWriteRequest);
      }

      if (!env || !env.APPOFFER_MEDIA) {
        return jsonResponse({ ok: false, error: "R2 bucket binding APPOFFER_MEDIA is missing" }, 500);
      }

      if (pathname === "/health" && method === "GET") {
        return jsonResponse({
          ok: true,
          service: "appoffer-media-worker",
          bucket: env.R2_BUCKET_NAME || "appoffer-media",
          region: env.R2_REGION || "auto",
          location: env.R2_LOCATION || "ENAM",
          storageClass: env.R2_STORAGE_CLASS || "Standard",
          bucketPrivacy: "private",
          readPolicy: "controlled-public-read",
          writePolicy: "firebase-auth-or-worker-token",
          workerTokenConfigured: Boolean(
            env.R2_MEDIA_WORKER_TOKEN && env.R2_MEDIA_WORKER_TOKEN.trim().length >= 32
          ),
          aiGatewayConfigured: Boolean(
            env.GEMINI_API_KEY && env.GEMINI_API_KEY.trim().length >= 10
          ),
        });
      }

      if (pathname === "/media/upload" && method === "POST") {
        return await handleUpload(request, env);
      }

      if (pathname === "/media/list" && method === "GET") {
        return await handleListObjects(request, env);
      }

      if (pathname.startsWith("/media/object/")) {
        const rawKey = pathname.slice("/media/object/".length);
        if (method === "GET") {
          return await handleGetOrHeadObject(request, env, rawKey, false);
        }
        if (method === "HEAD") {
          return await handleGetOrHeadObject(request, env, rawKey, true);
        }
        if (method === "DELETE") {
          return await handleDeleteObject(request, env, rawKey);
        }
      }

      return jsonResponse({ ok: false, error: "Route not found" }, 404);
    } catch {
      return jsonResponse({ ok: false, error: "Internal media gateway error" }, 500);
    }
  },
};
