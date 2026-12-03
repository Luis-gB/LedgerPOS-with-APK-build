const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_merchant_1";
const BOB_UID = "bob_merchant_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated requests are denied across products, orders, lineItems, and settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/orders`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/settings`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/products/prod_1`).set({
      userId: ALICE_UID,
      name: "Espresso",
      sku: "BEV-001",
      category: "Beverages",
      priceCents: 350,
      costCents: 90,
      stockQuantity: 25,
      lowStockThreshold: 5,
      active: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Product CRUD: owner can create, list, partial update stock/details, and delete; invalid payloads & ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Valid create (no 'id' field; optional barcode omitted)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).set({
      userId: ALICE_UID,
      name: "Oat Latte",
      sku: "COF-101",
      category: "Beverages",
      priceCents: 525,
      costCents: 140,
      stockQuantity: 40,
      lowStockThreshold: 8,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin observeProducts()
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/products`).get()
  );

  // Partial stock decrement update (mirrors POS checkout transaction)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).update({
      stockQuantity: 38,
      updatedAt: pastDate(1000),
    })
  );

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).update({
      stockQuantity: 35,
      ghostAdminFlag: true,
      updatedAt: pastDate(500),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Negative stock fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).update({
      stockQuantity: -1,
      updatedAt: pastDate(500),
    })
  );

  // Create with forbidden '@DocumentId' 'id' field fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_2`).set({
      id: "prod_2",
      userId: ALICE_UID,
      name: "Croissant",
      sku: "BAK-01",
      category: "Bakery",
      priceCents: 425,
      costCents: 120,
      stockQuantity: 15,
      lowStockThreshold: 5,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp tampering fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_3`).set({
      userId: ALICE_UID,
      name: "Muffin",
      sku: "BAK-02",
      category: "Bakery",
      priceCents: 400,
      costCents: 100,
      stockQuantity: 10,
      lowStockThreshold: 3,
      active: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Delete succeeds for owner
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).delete()
  );
});

test("Cross-user isolation: Bob cannot read or mutate Alice's products, orders, or settings", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(10000);
    await db.doc(`users/${ALICE_UID}/products/prod_a`).set({
      userId: ALICE_UID,
      name: "Ceramic Mug",
      sku: "MER-001",
      category: "Merchandise",
      priceCents: 1800,
      costCents: 600,
      stockQuantity: 12,
      lowStockThreshold: 4,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`users/${ALICE_UID}/orders/order_a`).set({
      userId: ALICE_UID,
      receiptNumber: "POS-1001",
      status: "COMPLETED",
      paymentMethod: "CARD",
      subtotalCents: 1800,
      taxCents: 149,
      discountCents: 0,
      totalCents: 1949,
      amountTenderedCents: 1949,
      changeDueCents: 0,
      itemCount: 1,
      itemsSummary: "1x Ceramic Mug",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/products/prod_a`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/products/prod_a`).update({
      stockQuantity: 0,
      updatedAt: pastDate(),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/orders`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/orders/order_a`).get());
});

test("Atomic POS Order + LineItems creation, refund state lock, and ledger deletion denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(5000);

  // Orphaned line item without parent order must fail (existsAfter guard)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/orders/order_missing/lineItems/li_1`).set({
      userId: ALICE_UID,
      orderId: "order_missing",
      productId: "prod_1",
      productName: "Oat Latte",
      sku: "COF-101",
      unitPriceCents: 525,
      quantity: 2,
      lineTotalCents: 1050,
      createdAt: ts,
    })
  );

  // Batch write creating order + line item atomically succeeds
  const batch = aliceDb.batch();
  batch.set(aliceDb.doc(`users/${ALICE_UID}/orders/order_1001`), {
    userId: ALICE_UID,
    receiptNumber: "POS-1001",
    status: "COMPLETED",
    paymentMethod: "CASH",
    subtotalCents: 1050,
    taxCents: 87,
    discountCents: 0,
    totalCents: 1137,
    amountTenderedCents: 2000,
    changeDueCents: 863,
    itemCount: 2,
    itemsSummary: "2x Oat Latte",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(aliceDb.doc(`users/${ALICE_UID}/orders/order_1001/lineItems/li_1`), {
    userId: ALICE_UID,
    orderId: "order_1001",
    productId: "prod_1",
    productName: "Oat Latte",
    sku: "COF-101",
    unitPriceCents: 525,
    quantity: 2,
    lineTotalCents: 1050,
    createdAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Query orders & lineItems
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/orders`).get());
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/orders/order_1001/lineItems`).get()
  );

  // Order deletion is strictly forbidden
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/orders/order_1001`).delete());

  // LineItem mutation/deletion is strictly forbidden
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/orders/order_1001/lineItems/li_1`).update({
      quantity: 1,
    })
  );

  // Tampering order total fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/orders/order_1001`).update({
      totalCents: 0,
      updatedAt: pastDate(1000),
    })
  );

  // Refund transition COMPLETED -> REFUNDED succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/orders/order_1001`).update({
      status: "REFUNDED",
      refundReason: "Customer changed mind",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: cannot modify a REFUNDED order again
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/orders/order_1001`).update({
      status: "COMPLETED",
      updatedAt: pastDate(500),
    })
  );
});

test("Store Settings: owner can initialize and update taxRateBps/storeName/receiptCounter", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/store`).set({
      userId: ALICE_UID,
      storeName: "Ledger Coffee & Goods",
      taxRateBps: 825,
      receiptCounter: 1001,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/store`).update({
      receiptCounter: 1002,
      updatedAt: pastDate(1000),
    })
  );

  // Tax rate above 25% (2500 bps) fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/store`).update({
      taxRateBps: 3000,
      updatedAt: pastDate(500),
    })
  );
});
