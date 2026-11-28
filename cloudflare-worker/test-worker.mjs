import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import worker from "./src/index.js";

const PROJECT_ID = "appatualizacao-7216a";
const ADMIN_EMAIL = "dejogos082@gmail.com";
const KID = "test-rsa-key-1";

// Generate ephemeral RSA-2048 keypair in memory for real RS256 Firebase JWT verification
const { privateKey, publicKey } = crypto.generateKeyPairSync("rsa", { modulusLength: 2048 });
const publicJwk = publicKey.export({ format: "jwk" });

function base64UrlEncode(input) {
  const buf = Buffer.isBuffer(input) ? input : Buffer.from(input);
  return buf.toString("base64").replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function signTestFirebaseJwt({ uid, email, emailVerified = true, expOffsetSec = 3600 }) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT", kid: KID }));
  const payload = base64UrlEncode(
    JSON.stringify({
      iss: `https://securetoken.google.com/${PROJECT_ID}`,
      aud: PROJECT_ID,
      sub: uid,
      user_id: uid,
      email,
      email_verified: emailVerified,
      iat: now - 10,
      exp: now + expOffsetSec,
    })
  );
  const signer = crypto.createSign("RSA-SHA256");
  signer.update(`${header}.${payload}`);
  const sig = base64UrlEncode(signer.sign(privateKey));
  return `${header}.${payload}.${sig}`;
}

function createMemoryR2Bucket() {
  const store = new Map();
  return {
    async put(key, value, options = {}) {
      const bytes = value instanceof Uint8Array ? new Uint8Array(value) : new Uint8Array(value);
      const etag = `"${crypto.createHash("md5").update(bytes).digest("hex")}"`;
      store.set(key, {
        key,
        bytes,
        size: bytes.byteLength,
        etag,
        httpEtag: etag,
        uploaded: new Date(),
        httpMetadata: options.httpMetadata || {},
        customMetadata: options.customMetadata || {},
      });
    },
    async get(key) {
      const entry = store.get(key);
      if (!entry) return null;
      return {
        ...entry,
        body: entry.bytes,
        writeHttpMetadata(headers) {
          if (entry.httpMetadata.contentType) {
            headers.set("Content-Type", entry.httpMetadata.contentType);
          }
          if (entry.httpMetadata.cacheControl) {
            headers.set("Cache-Control", entry.httpMetadata.cacheControl);
          }
        },
      };
    },
    async head(key) {
      const entry = store.get(key);
      if (!entry) return null;
      return {
        ...entry,
        writeHttpMetadata(headers) {
          if (entry.httpMetadata.contentType) {
            headers.set("Content-Type", entry.httpMetadata.contentType);
          }
        },
      };
    },
    async list({ prefix = "", limit = 100 } = {}) {
      const objects = [];
      for (const entry of store.values()) {
        if (!prefix || entry.key.startsWith(prefix)) {
          objects.push(entry);
        }
      }
      return {
        objects: objects.slice(0, limit),
        truncated: objects.length > limit,
        cursor: null,
      };
    },
    async delete(key) {
      store.delete(key);
    },
  };
}

// Valid minimal 1x1 PNG binary with exact PNG magic bytes
const VALID_PNG_BYTES = Uint8Array.from([
  0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52,
  0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1f, 0x15, 0xc4,
  0x89,
]);

function makeEnv() {
  return {
    APPOFFER_MEDIA: createMemoryR2Bucket(),
    R2_BUCKET_NAME: "appoffer-media",
    R2_REGION: "auto",
    R2_LOCATION: "ENAM",
    R2_STORAGE_CLASS: "Standard",
    FIREBASE_PROJECT_ID: PROJECT_ID,
    ADMIN_EMAIL,
    __TEST_JWKS_MAP: { [KID]: publicJwk },
  };
}

test("Health endpoint reports private bucket policy and exposes zero secrets", async () => {
  const env = makeEnv();
  const res = await worker.fetch(new Request("https://media.example.workers.dev/health"), env);
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.ok, true);
  assert.equal(body.bucket, "appoffer-media");
  assert.equal(body.bucketPrivacy, "private");
  assert.equal(body.readPolicy, "controlled-public-read");
  assert.equal(body.writePolicy, "firebase-auth-or-worker-token");
  assert.equal(body.workerTokenConfigured, false);
  assert.equal(JSON.stringify(body).includes("cfat_"), false);
});

test("Full lifecycle: admin uploads cutout, guest reads without login, admin lists & deletes", async () => {
  const env = makeEnv();
  const adminToken = signTestFirebaseJwt({ uid: "admin_uid_1", email: ADMIN_EMAIL });

  // 1. Unauthenticated upload must fail with 401
  const unauthUpload = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: { "Content-Type": "image/png", "X-Media-Folder": "products/cutouts" },
      body: VALID_PNG_BYTES,
    }),
    env
  );
  assert.equal(unauthUpload.status, 401);

  // 2. Admin uploads valid PNG cutout
  const uploadRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${adminToken}`,
        "Content-Type": "image/png",
        "X-Media-Folder": "products/cutouts",
      },
      body: VALID_PNG_BYTES,
    }),
    env
  );
  assert.equal(uploadRes.status, 201);
  const uploaded = await uploadRes.json();
  assert.equal(uploaded.ok, true);
  assert.equal(uploaded.objectKey.startsWith("products/cutouts/cut_"), true);
  assert.equal(uploaded.sizeBytes, VALID_PNG_BYTES.byteLength);

  // 3. Guest (NO Authorization header) can read/download the stored object
  const guestRead = await worker.fetch(
    new Request(`https://media.example.workers.dev${uploaded.deliveryPath}`, { method: "GET" }),
    env
  );
  assert.equal(guestRead.status, 200);
  assert.equal(guestRead.headers.get("content-type"), "image/png");
  assert.equal(guestRead.headers.get("x-content-type-options"), "nosniff");
  const downloadedBytes = new Uint8Array(await guestRead.arrayBuffer());
  assert.deepEqual(downloadedBytes, VALID_PNG_BYTES);

  // 4. Admin lists objects under products/cutouts/
  const listRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/list?prefix=products/cutouts/", {
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env
  );
  assert.equal(listRes.status, 200);
  const listBody = await listRes.json();
  assert.equal(listBody.objects.length, 1);
  assert.equal(listBody.objects[0].objectKey, uploaded.objectKey);

  // 5. Admin deletes object and verifies 404 afterwards
  const delRes = await worker.fetch(
    new Request(`https://media.example.workers.dev${uploaded.deliveryPath}`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env
  );
  assert.equal(delRes.status, 200);
  const afterDel = await worker.fetch(
    new Request(`https://media.example.workers.dev${uploaded.deliveryPath}`, { method: "GET" }),
    env
  );
  assert.equal(afterDel.status, 404);
});

test("RBAC: regular user can upload/delete own profile & ai-media, blocked from admin/other users", async () => {
  const env = makeEnv();
  const aliceToken = signTestFirebaseJwt({ uid: "alice_123", email: "alice@example.com" });
  const bobToken = signTestFirebaseJwt({ uid: "bob_456", email: "bob@example.com" });

  // Alice cannot upload to products/cutouts (admin only)
  const forbiddenProduct = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${aliceToken}`,
        "Content-Type": "image/png",
        "X-Media-Folder": "products/cutouts",
      },
      body: VALID_PNG_BYTES,
    }),
    env
  );
  assert.equal(forbiddenProduct.status, 403);

  // Alice CAN upload to profiles (automatically scoped to profiles/alice_123/)
  const profileRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${aliceToken}`,
        "Content-Type": "image/png",
        "X-Media-Folder": "profiles",
      },
      body: VALID_PNG_BYTES,
    }),
    env
  );
  assert.equal(profileRes.status, 201);
  const profileBody = await profileRes.json();
  assert.equal(profileBody.objectKey.startsWith("profiles/alice_123/"), true);

  // Bob CANNOT delete Alice's profile photo
  const bobDelete = await worker.fetch(
    new Request(`https://media.example.workers.dev${profileBody.deliveryPath}`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${bobToken}` },
    }),
    env
  );
  assert.equal(bobDelete.status, 403);

  // Alice CAN delete her own profile photo
  const aliceDelete = await worker.fetch(
    new Request(`https://media.example.workers.dev${profileBody.deliveryPath}`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${aliceToken}` },
    }),
    env
  );
  assert.equal(aliceDelete.status, 200);
});

test("Security: rejects spoofed MIME magic bytes, oversized payloads, and path traversal", async () => {
  const env = makeEnv();
  const adminToken = signTestFirebaseJwt({ uid: "admin_uid_1", email: ADMIN_EMAIL });

  // Spoofed PNG containing plain text
  const spoofedRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${adminToken}`,
        "Content-Type": "image/png",
        "X-Media-Folder": "products/photos",
      },
      body: new TextEncoder().encode("not a real png payload at all"),
    }),
    env
  );
  assert.equal(spoofedRes.status, 415);

  // Oversized image (> 5 MB)
  const hugeBytes = new Uint8Array(5 * 1024 * 1024 + 64);
  hugeBytes.set(VALID_PNG_BYTES, 0);
  const hugeRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${adminToken}`,
        "Content-Type": "image/png",
        "X-Media-Folder": "products/photos",
      },
      body: hugeBytes,
    }),
    env
  );
  assert.equal(hugeRes.status, 413);

  // Path traversal attempt on read
  const traversalRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/object/products/..%2Fsecrets.txt"),
    env
  );
  assert.equal(traversalRes.status, 400);
});

test("Service token (X-Worker-Token): authorizes server-side upload/list/delete, rejects invalid token, never leaks", async () => {
  const testSecret = crypto.randomBytes(32).toString("hex");
  const env = { ...makeEnv(), R2_MEDIA_WORKER_TOKEN: testSecret };

  // Health reports boolean only and never exposes the secret value
  const healthRes = await worker.fetch(new Request("https://media.example.workers.dev/health"), env);
  const healthBody = await healthRes.json();
  assert.equal(healthBody.workerTokenConfigured, true);
  assert.equal(JSON.stringify(healthBody).includes(testSecret), false);

  // Wrong token is rejected with 401
  const badRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: {
        "X-Worker-Token": "0".repeat(64),
        "Content-Type": "image/png",
        "X-Media-Folder": "admin/attachments",
      },
      body: VALID_PNG_BYTES,
    }),
    env
  );
  assert.equal(badRes.status, 401);

  // Valid token uploads, lists, and deletes cleanly
  const uploadRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/upload", {
      method: "POST",
      headers: {
        "X-Worker-Token": testSecret,
        "Content-Type": "image/png",
        "X-Media-Folder": "admin/attachments",
      },
      body: VALID_PNG_BYTES,
    }),
    env
  );
  assert.equal(uploadRes.status, 201);
  const uploaded = await uploadRes.json();
  assert.equal(uploaded.objectKey.startsWith("admin/attachments/adm_"), true);

  const listRes = await worker.fetch(
    new Request("https://media.example.workers.dev/media/list?prefix=admin/attachments/", {
      headers: { "X-Worker-Token": testSecret },
    }),
    env
  );
  assert.equal(listRes.status, 200);
  const listed = await listRes.json();
  assert.equal(listed.objects.length, 1);

  const delRes = await worker.fetch(
    new Request(`https://media.example.workers.dev${uploaded.deliveryPath}`, {
      method: "DELETE",
      headers: { "X-Worker-Token": testSecret },
    }),
    env
  );
  assert.equal(delRes.status, 200);
});
