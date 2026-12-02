const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_01";
const BOB_UID = "bob_user_02";
const ADMIN_UID = "admin_pin_03";
const VALID_PIN_DIGEST = "75909dede1abea4b18a98770494d55871996839da970a54065de9dbd1a09674e";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

function validOfferPayload(creatorUid, overrides = {}) {
  const now = pastDate(3000);
  return {
    title: "Fone ANC Studio Pro",
    description: "Cancelamento de ruído ativo com 40h de bateria.",
    platform: "MERCADO_LIVRE",
    category: "Áudio",
    originalPrice: 1299.9,
    promoPrice: 849.9,
    discountPercent: 35,
    imageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
    affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
    couponCode: "LUME35",
    stockCount: 42,
    flashDeal: true,
    flashEndsAtMillis: Date.now() + 7200000,
    targetSegment: "TECH",
    active: true,
    clickCount: 0,
    conversionCount: 0,
    commissionRate: 0.08,
    externalId: "MLB123456789",
    createdBy: creatorUid,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validUserPayload(uid, overrides = {}) {
  const now = pastDate(3000);
  return {
    userId: uid,
    displayName: "Alice Costa",
    email: "alice@example.com",
    segment: "NEW",
    accountStatus: "ACTIVE",
    totalClicks: 0,
    totalConversions: 0,
    favoriteCategory: "Tecnologia",
    flashAlertsEnabled: true,
    orderAlertsEnabled: true,
    promoAlertsEnabled: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated guests can browse active offers & global campaigns, but are denied on private data and all writes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("offers").doc("offer_pub").set(validOfferPayload(ADMIN_UID, { active: true }));
    await ctx.firestore().collection("offers").doc("offer_hidden").set(validOfferPayload(ADMIN_UID, { active: false }));
    await ctx.firestore().collection("campaigns").doc("camp_all").set({
      title: "Semana Tech",
      message: "Descontos em toda loja",
      targetSegment: "ALL",
      offerId: "offer_pub",
      platform: "MERCADO_LIVRE",
      active: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(2000),
    });
    await ctx.firestore().collection("campaigns").doc("camp_vip").set({
      title: "VIP Exclusivo",
      message: "Cupom VIP",
      targetSegment: "VIP",
      offerId: "offer_pub",
      platform: "MERCADO_LIVRE",
      active: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(2000),
    });
  });

  const db = testEnv.unauthenticatedContext().firestore();
  // Allowed public catalog reads
  await assertSucceeds(db.collection("offers").where("active", "==", true).get());
  await assertSucceeds(
    db.collection("campaigns").where("active", "==", true).where("targetSegment", "==", "ALL").get()
  );
  // Denied hidden/segmented reads
  await assertFails(db.collection("offers").get());
  await assertFails(db.collection("offers").doc("offer_hidden").get());
  await assertFails(db.collection("campaigns").where("active", "==", true).get());
  // Strictly denied on all private collections and all writes
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("product_alerts").get());
  await assertFails(db.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(db.collection("analytics_events").get());
  await assertFails(
    db.collection("offers").doc("offer_pub").update({ clickCount: 1, updatedAt: pastDate(500) })
  );
});

test("User profile creation, self-update, PII isolation, and privilege escalation prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  // Owner updates allowed preferences & segment
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      segment: "TECH",
      flashAlertsEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Owner cannot suspend/escalate own accountStatus or inject ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Bob cannot read Alice's PII or list all users
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

test("Admin PIN session rejects wrong digest and grants admin control on valid SHA-256 digest", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Wrong PIN digest rejected
  await assertFails(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: "0000000000000000000000000000000000000000000000000000000000000000",
      grantedAt: pastDate(1000),
    })
  );

  // Valid PIN digest succeeds
  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  // Regular user cannot create offers
  await assertFails(
    aliceDb.collection("offers").doc("offer_1").set(validOfferPayload(ALICE_UID))
  );

  // Verified admin creates offer and updates stock
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_1").set(validOfferPayload(ADMIN_UID))
  );
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_1").update({
      stockCount: 15,
      updatedAt: pastDate(500),
    })
  );

  // Reject unsafe non-https affiliateUrl
  await assertFails(
    adminDb.collection("offers").doc("offer_bad").set(
      validOfferPayload(ADMIN_UID, { affiliateUrl: "javascript:alert(1)" })
    )
  );
});

test("Email spoofing test: unverified owner email cannot act as admin", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", { email: "dejogos082@gmail.com", email_verified: false })
    .firestore();

  await assertFails(
    spoofDb.collection("offers").doc("spoof_offer").set(validOfferPayload("spoof_uid"))
  );
});

test("Offer queries, user click increment (+1 only), favorites, and history subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("offers").doc("offer_active").set(validOfferPayload(ADMIN_UID));
    await ctx.firestore().collection("offers").doc("offer_paused").set(
      validOfferPayload(ADMIN_UID, { active: false })
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Filtered active query succeeds; unfiltered query fails for regular user
  await assertSucceeds(aliceDb.collection("offers").where("active", "==", true).get());
  await assertFails(aliceDb.collection("offers").get());

  // User increments clickCount by +1
  await assertSucceeds(
    aliceDb.collection("offers").doc("offer_active").update({
      clickCount: 1,
      updatedAt: pastDate(500),
    })
  );

  // User cannot tamper with price or jump clickCount by +100
  await assertFails(
    aliceDb.collection("offers").doc("offer_active").update({
      promoPrice: 1.0,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("offers").doc("offer_active").update({
      clickCount: 100,
      updatedAt: pastDate(500),
    })
  );

  // Favorites & History isolation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("offer_active").set({
      offerId: "offer_active",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      promoPrice: 849.9,
      originalPrice: 1299.9,
      discountPercent: 35,
      imageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      savedAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("hist_1").set({
      offerId: "offer_active",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      promoPrice: 849.9,
      actionType: "CLICK",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      visitedAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("history").get());

  // Cart & Product Alerts ownership and validation
  const cartNow = pastDate(1500);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("offer_active").set({
      offerId: "offer_active",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      promoPrice: 849.9,
      originalPrice: 1299.9,
      discountPercent: 35,
      quantity: 1,
      imageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      addedAt: cartNow,
      updatedAt: cartNow,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("offer_active").update({
      quantity: 2,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("offer_active").update({
      quantity: 0,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cart").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("product_alerts").doc("offer_active").set({
      offerId: "offer_active",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      watchedPrice: 849.9,
      originalPrice: 1299.9,
      notifyPriceDrop: true,
      notifyFlashDeal: true,
      notifyLowStock: true,
      imageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("product_alerts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("product_alerts").get());
});

test("Analytics events, orders lifecycle, and targeted campaigns", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  // Analytics event append-only
  await assertSucceeds(
    aliceDb.collection("analytics_events").doc("ev_1").set({
      userId: ALICE_UID,
      offerId: "offer_active",
      offerTitle: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      eventType: "CLICK",
      promoPrice: 849.9,
      estimatedCommission: 67.99,
      dayBucket: 20780,
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("analytics_events").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("analytics_events").get());
  await assertSucceeds(adminDb.collection("analytics_events").get());

  // Orders creation & status transition
  const now = pastDate(2000);
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_1").set({
      userId: ALICE_UID,
      offerId: "offer_active",
      offerTitle: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      amount: 849.9,
      status: "PENDING",
      trackingNote: "Clique rastreado, aguardando confirmação",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Owner cannot self-confirm order to DELIVERED
  await assertFails(
    aliceDb.collection("orders").doc("ord_1").update({
      status: "DELIVERED",
      trackingNote: "Fake",
      updatedAt: pastDate(500),
    })
  );
  // Admin updates order to SHIPPED
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_1").update({
      status: "SHIPPED",
      trackingNote: "Objeto em trânsito - BR99201",
      updatedAt: pastDate(500),
    })
  );
  // Owner can list own orders; Bob cannot
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("orders").doc("ord_1").get());

  // Campaigns: only admin creates, signed-in users query active
  await assertFails(
    aliceDb.collection("campaigns").doc("camp_1").set({
      title: "Fake Promo",
      message: "Test",
      targetSegment: "ALL",
      offerId: "offer_active",
      platform: "MERCADO_LIVRE",
      active: true,
      createdBy: ALICE_UID,
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("campaigns").doc("camp_1").set({
      title: "Relâmpago Áudio 35% OFF",
      message: "Exclusivo para o grupo Tech por 2 horas!",
      targetSegment: "TECH",
      offerId: "offer_active",
      platform: "MERCADO_LIVRE",
      active: true,
      createdBy: ADMIN_UID,
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("campaigns").where("active", "==", true).get());
});

test("User interestCategories, ProductAlert targetPrice, and Offer price_history snapshots rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  // User creates profile with interestCategories and updates them
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      validUserPayload(ALICE_UID, { interestCategories: ["Áudio", "Tecnologia"] })
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      interestCategories: ["Áudio", "Games", "Casa Inteligente"],
      updatedAt: pastDate(500),
    })
  );
  // Reject too many interestCategories (> 12)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      interestCategories: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13"],
      updatedAt: pastDate(400),
    })
  );

  // ProductAlert with valid targetPrice succeeds; invalid targetPrice <= 0 fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("product_alerts").doc("offer_hist").set({
      offerId: "offer_hist",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      watchedPrice: 849.9,
      targetPrice: 749.9,
      originalPrice: 1299.9,
      notifyPriceDrop: true,
      notifyFlashDeal: true,
      notifyLowStock: false,
      imageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("product_alerts").doc("offer_bad_target").set({
      offerId: "offer_bad_target",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      watchedPrice: 849.9,
      targetPrice: 0,
      originalPrice: 1299.9,
      notifyPriceDrop: true,
      notifyFlashDeal: true,
      notifyLowStock: false,
      imageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      createdAt: pastDate(1000),
    })
  );

  // Admin writes offer & price_history snapshot
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_hist").set(validOfferPayload(ADMIN_UID))
  );
  const validSnapshot = {
    offerId: "offer_hist",
    promoPrice: 849.9,
    originalPrice: 1299.9,
    discountPercent: 35,
    source: "ADMIN_CREATE",
    offerActive: true,
    recordedAt: pastDate(1000),
  };
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_hist").collection("price_history").doc("snap_1").set(validSnapshot)
  );
  // Non-admin cannot create price_history snapshot
  await assertFails(
    aliceDb.collection("offers").doc("offer_hist").collection("price_history").doc("snap_2").set(validSnapshot)
  );
  // Invalid promoPrice > originalPrice rejected even for admin
  await assertFails(
    adminDb.collection("offers").doc("offer_hist").collection("price_history").doc("snap_bad").set({
      ...validSnapshot,
      promoPrice: 1500.0,
      originalPrice: 1299.9,
    })
  );
  // Guest can query active price_history snapshots
  await assertSucceeds(
    guestDb.collection("offers").doc("offer_hist").collection("price_history").where("offerActive", "==", true).get()
  );
  // Immutable: cannot update existing snapshot
  await assertFails(
    adminDb.collection("offers").doc("offer_hist").collection("price_history").doc("snap_1").update({
      promoPrice: 700.0,
    })
  );
});

test("Dynamic categories collection: public active read, admin-only CRUD, icon validation, and immutability", async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Grant admin session via valid PIN digest
  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  const now = pastDate(2000);
  const validCat = {
    name: "Notebooks",
    iconKey: "LAPTOP",
    active: true,
    displayOrder: 9,
    createdBy: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  // Regular user and guest cannot create categories
  await assertFails(aliceDb.collection("categories").doc("cat_alice").set({ ...validCat, createdBy: ALICE_UID }));
  await assertFails(guestDb.collection("categories").doc("cat_guest").set(validCat));

  // Admin creates active and paused categories
  await assertSucceeds(adminDb.collection("categories").doc("cat_laptops").set(validCat));
  await assertSucceeds(
    adminDb.collection("categories").doc("cat_paused").set({
      ...validCat,
      name: "Automotivo",
      iconKey: "DIRECTIONS_CAR",
      active: false,
      displayOrder: 10,
    })
  );

  // Invalid iconKey and tampered future timestamp rejected even for admin
  await assertFails(
    adminDb.collection("categories").doc("cat_bad_icon").set({
      ...validCat,
      iconKey: "UNKNOWN_ICON",
    })
  );
  await assertFails(
    adminDb.collection("categories").doc("cat_future").set({
      ...validCat,
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // Guests and users can query active categories, but not paused or unfiltered list
  await assertSucceeds(guestDb.collection("categories").where("active", "==", true).get());
  await assertSucceeds(aliceDb.collection("categories").where("active", "==", true).get());
  await assertFails(guestDb.collection("categories").get());
  await assertFails(aliceDb.collection("categories").doc("cat_paused").get());

  // Admin can list all categories, update allowed fields, and delete
  await assertSucceeds(adminDb.collection("categories").get());
  await assertSucceeds(
    adminDb.collection("categories").doc("cat_laptops").update({
      name: "Notebooks & PCs",
      iconKey: "DEVICES",
      displayOrder: 2,
      updatedAt: pastDate(500),
    })
  );

  // Cannot mutate immutable createdBy
  await assertFails(
    adminDb.collection("categories").doc("cat_laptops").update({
      createdBy: ALICE_UID,
      updatedAt: pastDate(400),
    })
  );

  // Non-admin cannot delete; admin can delete
  await assertFails(aliceDb.collection("categories").doc("cat_paused").delete());
  await assertSucceeds(adminDb.collection("categories").doc("cat_paused").delete());
});

test("MK Intelligence collective cloud memory (mk_global_memory) and personal memory (users/mk_memories)", async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  const now = pastDate(2000);
  const validGlobal = {
    topicKey: "notebook_gamer",
    displayLabel: "Notebooks Gamer em promoção",
    category: "Tecnologia",
    preferredTerms: ["notebook", "gamer", "rtx", "ssd"],
    winningOfferId: "offer_nb_1",
    winningOfferTitle: "Notebook Gamer RTX 4050",
    avgPrice: 4499.9,
    avgDiscount: 28,
    usageCount: 1,
    confidenceScore: 86.5,
    active: true,
    lastContributorUid: ALICE_UID,
    createdAt: now,
    updatedAt: now,
  };

  // Guests cannot write collective memory
  await assertFails(guestDb.collection("mk_global_memory").doc("mem_nb_gamer").set(validGlobal));

  // Alice creates collective memory
  await assertSucceeds(aliceDb.collection("mk_global_memory").doc("mem_nb_gamer").set(validGlobal));

  // Guests and Bob can read active collective memory in real time
  await assertSucceeds(guestDb.collection("mk_global_memory").where("active", "==", true).get());
  await assertSucceeds(bobDb.collection("mk_global_memory").doc("mem_nb_gamer").get());

  // Bob reinforces collective memory with non-decreasing usageCount
  await assertSucceeds(
    bobDb.collection("mk_global_memory").doc("mem_nb_gamer").update({
      usageCount: 2,
      confidenceScore: 91.0,
      avgDiscount: 31,
      lastContributorUid: BOB_UID,
      updatedAt: pastDate(500),
    })
  );

  // Cannot decrease usageCount or deactivate or delete as non-admin
  await assertFails(
    bobDb.collection("mk_global_memory").doc("mem_nb_gamer").update({
      usageCount: 1,
      lastContributorUid: BOB_UID,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    bobDb.collection("mk_global_memory").doc("mem_nb_gamer").update({
      active: false,
      lastContributorUid: BOB_UID,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(bobDb.collection("mk_global_memory").doc("mem_nb_gamer").delete());

  // Admin can delete collective memory
  await assertSucceeds(adminDb.collection("mk_global_memory").doc("mem_nb_gamer").delete());

  // Personal memory strictly isolated per user
  const validPersonal = {
    userId: ALICE_UID,
    memoryType: "TAUGHT_FACT",
    title: "Preferência de notebook",
    content: "Prefiro notebooks com 16GB de RAM e tela Full HD",
    category: "Tecnologia",
    keywords: ["notebook", "16gb", "ram"],
    priceReference: 4200.0,
    reinforcements: 1,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mk_memories").doc("pref_1").set(validPersonal)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mk_memories").doc("pref_1").update({
      reinforcements: 2,
      updatedAt: pastDate(400),
    })
  );
  // Bob and guests denied on Alice's personal memories
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("mk_memories").doc("pref_1").get()
  );
  await assertFails(
    guestDb.collection("users").doc(ALICE_UID).collection("mk_memories").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("mk_memories").doc("pref_1").delete()
  );
  // Alice can delete her own personal memory
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mk_memories").doc("pref_1").delete()
  );
});

test("Offer cutouts collection (/offer_cutouts) and cutout:// URIs in offers, favorites, cart, and alerts", async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  const validCutout = {
    imageBase64: "iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAYAAAAf8/9hAAAAE0lEQVR42mP8z8BQz0BAwMDAwAAABhAA/W6x6AAAAABJRU5ErkJggg==",
    mimeType: "image/png",
    width: 512,
    height: 512,
    sourceImageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
    active: true,
    createdBy: ADMIN_UID,
    createdAt: pastDate(1500),
  };

  // Non-admin and guest cannot create cutouts
  await assertFails(
    aliceDb.collection("offer_cutouts").doc("cut_alice_01").set({ ...validCutout, createdBy: ALICE_UID })
  );
  await assertFails(
    guestDb.collection("offer_cutouts").doc("cut_guest_01").set(validCutout)
  );

  // Admin creates valid transparent PNG cutout
  await assertSucceeds(
    adminDb.collection("offer_cutouts").doc("cut_test_1234").set(validCutout)
  );

  // Invalid mimeType, non-https sourceImageUrl, or invalid dimensions rejected even for admin
  await assertFails(
    adminDb.collection("offer_cutouts").doc("cut_bad_mime").set({
      ...validCutout,
      mimeType: "image/jpeg",
    })
  );
  await assertFails(
    adminDb.collection("offer_cutouts").doc("cut_bad_src").set({
      ...validCutout,
      sourceImageUrl: "http://insecure.example.com/img.png",
    })
  );
  await assertFails(
    adminDb.collection("offer_cutouts").doc("cut_bad_dim").set({
      ...validCutout,
      width: 2048,
    })
  );

  // Guests and signed-in users can read active cutouts by ID, but cannot list all cutouts
  await assertSucceeds(guestDb.collection("offer_cutouts").doc("cut_test_1234").get());
  await assertSucceeds(aliceDb.collection("offer_cutouts").doc("cut_test_1234").get());
  await assertFails(guestDb.collection("offer_cutouts").get());
  await assertFails(aliceDb.collection("offer_cutouts").get());
  await assertSucceeds(adminDb.collection("offer_cutouts").get());

  // Cutouts are immutable (update denied even for admin)
  await assertFails(
    adminDb.collection("offer_cutouts").doc("cut_test_1234").update({
      active: false,
    })
  );

  // Admin can save an offer using persistent cutout:// URI, and reject blob:/javascript:/traversal URIs
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_cutout_ok").set(
      validOfferPayload(ADMIN_UID, { imageUrl: "cutout://cut_test_1234" })
    )
  );
  await assertFails(
    adminDb.collection("offers").doc("offer_blob_bad").set(
      validOfferPayload(ADMIN_UID, { imageUrl: "blob:https://example.com/12345" })
    )
  );
  await assertFails(
    adminDb.collection("offers").doc("offer_traversal_bad").set(
      validOfferPayload(ADMIN_UID, { imageUrl: "cutout://../secret" })
    )
  );

  // Users can favorite, add to cart, and create alerts for offers with cutout:// imageUrl
  const now = pastDate(1000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("offer_cutout_ok").set({
      offerId: "offer_cutout_ok",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      promoPrice: 849.9,
      originalPrice: 1299.9,
      discountPercent: 35,
      imageUrl: "cutout://cut_test_1234",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      savedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("offer_cutout_ok").set({
      offerId: "offer_cutout_ok",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      promoPrice: 849.9,
      originalPrice: 1299.9,
      discountPercent: 35,
      quantity: 1,
      imageUrl: "cutout://cut_test_1234",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      addedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("product_alerts").doc("offer_cutout_ok").set({
      offerId: "offer_cutout_ok",
      title: "Fone ANC Studio Pro",
      platform: "MERCADO_LIVRE",
      category: "Áudio",
      watchedPrice: 849.9,
      originalPrice: 1299.9,
      notifyPriceDrop: true,
      notifyFlashDeal: true,
      notifyLowStock: true,
      imageUrl: "cutout://cut_test_1234",
      affiliateUrl: "https://mercadolivre.com.br/sec/lume123",
      createdAt: now,
    })
  );

  // Non-admin cannot delete cutout; admin can delete cutout
  await assertFails(aliceDb.collection("offer_cutouts").doc("cut_test_1234").delete());
  await assertSucceeds(adminDb.collection("offer_cutouts").doc("cut_test_1234").delete());
});

test("Cloudflare R2 /media_assets metadata-only rules and r2:// URIs", async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  const validHash = "a".repeat(64);
  const now = pastDate(1000);

  const productAsset = {
    mediaId: "cut_r2_1001",
    bucket: "appoffer-media",
    objectKey: "products/cutouts/cut_r2_1001.png",
    folder: "products/cutouts",
    mimeType: "image/png",
    sizeBytes: 42100,
    sha256: validHash,
    sourceImageUrl: "https://http2.mlstatic.com/D_NQ_NP_123456.jpg",
    deliveryUrl: "https://media.example.workers.dev/media/object/products/cutouts/cut_r2_1001.png",
    syncStatus: "SYNCED_R2",
    active: true,
    ownerUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  // Guest cannot create media asset metadata
  await assertFails(guestDb.collection("media_assets").doc("cut_r2_1001").set(productAsset));

  // Regular user cannot create product/admin media asset
  await assertFails(
    aliceDb.collection("media_assets").doc("cut_r2_1001").set({
      ...productAsset,
      ownerUid: ALICE_UID,
    })
  );

  // Admin can create product cutout metadata (zero binary fields allowed)
  await assertSucceeds(adminDb.collection("media_assets").doc("cut_r2_1001").set(productAsset));

  // Extra binary field (e.g., imageBase64) must be strictly rejected
  await assertFails(
    adminDb.collection("media_assets").doc("cut_r2_bad_bin").set({
      ...productAsset,
      mediaId: "cut_r2_bad_bin",
      imageBase64: "iVBORw0KGgoAAAANSUhEUg==",
    })
  );

  // Guest can get active media asset metadata without login
  await assertSucceeds(guestDb.collection("media_assets").doc("cut_r2_1001").get());

  // Offer can reference r2://<mediaId>
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_r2_ok").set(
      validOfferPayload(ADMIN_UID, { imageUrl: "r2://cut_r2_1001" })
    )
  );

  // Regular user can create & delete own profile media asset, Bob cannot delete Alice's
  const aliceProfileAsset = {
    mediaId: "prf_alice_01",
    bucket: "appoffer-media",
    objectKey: `profiles/${ALICE_UID}/prf_alice_01.jpg`,
    folder: "profiles",
    mimeType: "image/jpeg",
    sizeBytes: 28500,
    sha256: validHash,
    sourceImageUrl: "",
    deliveryUrl: "",
    syncStatus: "LOCAL_PENDING",
    active: true,
    ownerUid: ALICE_UID,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(aliceDb.collection("media_assets").doc("prf_alice_01").set(aliceProfileAsset));
  await assertFails(bobDb.collection("media_assets").doc("prf_alice_01").delete());
  await assertSucceeds(
    aliceDb.collection("media_assets").doc("prf_alice_01").update({
      syncStatus: "SYNCED_R2",
      deliveryUrl: `https://media.example.workers.dev/media/object/profiles/${ALICE_UID}/prf_alice_01.jpg`,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(aliceDb.collection("media_assets").doc("prf_alice_01").delete());
  await assertSucceeds(adminDb.collection("media_assets").doc("cut_r2_1001").delete());
});

test("Offers optional videoUrl accepts valid HTTPS video links or empty string, and rejects unsafe schemes", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("admin_sessions").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      pinDigest: VALID_PIN_DIGEST,
      grantedAt: pastDate(1000),
    })
  );

  // Valid HTTPS videoUrl on create
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_with_video").set(
      validOfferPayload(ADMIN_UID, {
        videoUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
      })
    )
  );

  // Admin can update videoUrl to another valid HTTPS URL or clear it to empty string
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_with_video").update({
      videoUrl: "https://youtu.be/dQw4w9WgXcQ",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    adminDb.collection("offers").doc("offer_with_video").update({
      videoUrl: "",
      updatedAt: pastDate(300),
    })
  );

  // Reject unsafe non-HTTPS schemes (http:// and javascript:)
  await assertFails(
    adminDb.collection("offers").doc("offer_video_http").set(
      validOfferPayload(ADMIN_UID, {
        videoUrl: "http://www.youtube.com/watch?v=dQw4w9WgXcQ",
      })
    )
  );
  await assertFails(
    adminDb.collection("offers").doc("offer_video_xss").set(
      validOfferPayload(ADMIN_UID, {
        videoUrl: "javascript:alert(1)",
      })
    )
  );
});




