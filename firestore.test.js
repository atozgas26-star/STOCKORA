const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_company_a_owner";
const BOB_UID = "bob_company_b_owner";
const STAFF_A_UID = "staff_company_a";
const SUPER_ADMIN_UID = "super_admin_uid";
const COMPANY_A = "comp_alpha_001";
const COMPANY_B = "comp_beta_002";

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

async function seedCompany(companyId, ownerUid, memberUids, adminUids) {
  const now = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("companies").doc(companyId).set({
      ownerId: ownerUid,
      memberUids,
      adminUids,
      name: `Company ${companyId}`,
      businessType: "WHOLESALE",
      industry: "Logistics",
      country: "United States",
      currencyCode: "USD",
      currencySymbol: "$",
      timeZone: "UTC",
      dateFormat: "yyyy-MM-dd",
      languageDefault: "en",
      taxName: "VAT",
      taxRatePercent: 5,
      taxInclusive: false,
      invoicePrefix: "STK",
      primaryColorHex: "#1E40AF",
      secondaryColorHex: "#0F172A",
      accentColorHex: "#0EA5E9",
      darkThemeDefault: false,
      enableQrTracking: true,
      enableExchangeEngine: true,
      enableFinancialModule: true,
      planTier: "PRO",
      subscriptionStatus: "ACTIVE",
      maxUsers: 25,
      maxProducts: 5000,
      maxWarehouses: 10,
      dashboardWidgets: ["TOTAL_PRODUCTS", "TOTAL_STOCK", "TODAY_SALES"],
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated users cannot read or write users, companies, or products", async () => {
  await seedCompany(COMPANY_A, ALICE_UID, [ALICE_UID], [ALICE_UID]);
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("companies").doc(COMPANY_A).get());
  await assertFails(unauthDb.collection("companies").get());
  await assertFails(
    unauthDb.collection("companies").doc(COMPANY_A).collection("products").get()
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("User profile PII isolation: owner succeeds, cross-user and list denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Owner",
      email: "alice@alpha.com",
      languageCode: "en",
      themeMode: "LIGHT",
      activeCompanyId: COMPANY_A,
      dashboardWidgets: ["TOTAL_PRODUCTS", "LOW_STOCK"],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" })
  );
  // Listing /users blocked
  await assertFails(aliceDb.collection("users").get());
  // Shadow field injection blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isSuperAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Multi-tenant isolation: Company A and Company B cannot access each other's data", async () => {
  await seedCompany(COMPANY_A, ALICE_UID, [ALICE_UID, STAFF_A_UID], [ALICE_UID]);
  await seedCompany(COMPANY_B, BOB_UID, [BOB_UID], [BOB_UID]);

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  // Alice creates a product in Company A
  await assertSucceeds(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("products")
      .doc("prod_a1")
      .set({
        companyId: COMPANY_A,
        memberUids: [ALICE_UID, STAFF_A_UID],
        name: "Industrial Valve X1",
        sku: "VAL-001",
        stockModel: "QUANTITY",
        unit: "pcs",
        purchasePrice: 12.5,
        sellingPrice: 24.0,
        taxRatePercent: 5,
        currentStock: 100,
        emptyStock: 0,
        minStockLevel: 10,
        maxStockLevel: 500,
        reorderLevel: 20,
        archived: false,
        createdBy: ALICE_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Alice's scoped query succeeds
  await assertSucceeds(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("products")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Unfiltered query without memberUids fails
  await assertFails(
    aliceDb.collection("companies").doc(COMPANY_A).collection("products").get()
  );

  // Bob (Company B) CANNOT read, list, create, update, or delete Company A data
  await assertFails(bobDb.collection("companies").doc(COMPANY_A).get());
  await assertFails(
    bobDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("products")
      .doc("prod_a1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("products")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    bobDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("products")
      .doc("prod_a1")
      .update({ currentStock: 0, updatedAt: pastDate(500) })
  );
  await assertFails(
    bobDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("products")
      .doc("prod_spoof")
      .set({
        companyId: COMPANY_A,
        memberUids: [BOB_UID],
        name: "Spoofed",
        sku: "SPF-1",
        stockModel: "QUANTITY",
        unit: "pcs",
        purchasePrice: 1,
        sellingPrice: 2,
        currentStock: 10,
        minStockLevel: 1,
        archived: false,
        createdBy: BOB_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );
});

test("RBAC enforcement: staff cannot modify company settings or warehouses, admins can", async () => {
  await seedCompany(COMPANY_A, ALICE_UID, [ALICE_UID, STAFF_A_UID], [ALICE_UID]);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_A_UID).firestore();
  const ts = pastDate();

  // Admin creates warehouse -> succeeds
  await assertSucceeds(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("warehouses")
      .doc("wh_main")
      .set({
        companyId: COMPANY_A,
        memberUids: [ALICE_UID, STAFF_A_UID],
        name: "Central Hub",
        code: "WH-01",
        locationType: "WAREHOUSE",
        active: true,
        createdBy: ALICE_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Staff tries to create warehouse -> denied
  await assertFails(
    staffDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("warehouses")
      .doc("wh_rogue")
      .set({
        companyId: COMPANY_A,
        memberUids: [ALICE_UID, STAFF_A_UID],
        name: "Rogue WH",
        code: "WH-99",
        locationType: "WAREHOUSE",
        active: true,
        createdBy: STAFF_A_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Staff tries to alter company branding/settings -> denied
  await assertFails(
    staffDb.collection("companies").doc(COMPANY_A).update({
      name: "Hijacked Corp",
      updatedAt: pastDate(500),
    })
  );

  // Admin updates company branding -> succeeds
  await assertSucceeds(
    aliceDb.collection("companies").doc(COMPANY_A).update({
      primaryColorHex: "#0D9488",
      updatedAt: pastDate(500),
    })
  );
});

test("Terminal state locking on transfers & append-only audit logs", async () => {
  await seedCompany(COMPANY_A, ALICE_UID, [ALICE_UID, STAFF_A_UID], [ALICE_UID]);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate();

  // Create transfer IN_TRANSIT
  await assertSucceeds(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("transfers")
      .doc("tr_001")
      .set({
        companyId: COMPANY_A,
        memberUids: [ALICE_UID, STAFF_A_UID],
        transferNumber: "TRF-1001",
        fromWarehouseId: "wh_1",
        fromWarehouseName: "Main Hub",
        toWarehouseId: "wh_2",
        toWarehouseName: "Branch North",
        productId: "prod_1",
        productName: "Cylinder 12kg",
        sentQuantity: 50,
        receivedQuantity: 0,
        differenceQuantity: 50,
        status: "IN_TRANSIT",
        createdBy: ALICE_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Complete receiving -> succeeds
  await assertSucceeds(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("transfers")
      .doc("tr_001")
      .update({
        receivedQuantity: 50,
        differenceQuantity: 0,
        status: "RECEIVED",
        approvedBy: ALICE_UID,
        updatedAt: pastDate(500),
      })
  );

  // Duplicate receiving on already RECEIVED transfer -> DENIED!
  await assertFails(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("transfers")
      .doc("tr_001")
      .update({
        receivedQuantity: 40,
        differenceQuantity: 10,
        status: "PARTIAL_RECEIVED",
        updatedAt: pastDate(100),
      })
  );

  // Audit log creation succeeds, update & delete DENIED
  await assertSucceeds(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("auditLogs")
      .doc("log_001")
      .set({
        companyId: COMPANY_A,
        memberUids: [ALICE_UID, STAFF_A_UID],
        actorUid: ALICE_UID,
        actorName: "Alice Owner",
        action: "TRANSFER_RECEIVED",
        module: "TRANSFERS",
        summary: "Received TRF-1001 (50 units)",
        createdAt: ts,
      })
  );

  await assertFails(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("auditLogs")
      .doc("log_001")
      .update({ summary: "Tampered" })
  );
  await assertFails(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("auditLogs")
      .doc("log_001")
      .delete()
  );
});

test("Super Admin email spoofing blocked; verified Super Admin permitted", async () => {
  await seedCompany(COMPANY_A, ALICE_UID, [ALICE_UID], [ALICE_UID]);
  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "atozgas26@gmail.com",
      email_verified: false,
    })
    .firestore();

  await assertFails(spoofedDb.collection("companies").doc(COMPANY_A).get());

  const superAdminDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, {
      email: "atozgas26@gmail.com",
      email_verified: true,
    })
    .firestore();

  await assertSucceeds(superAdminDb.collection("companies").doc(COMPANY_A).get());
  await assertSucceeds(
    superAdminDb.collection("companies").doc(COMPANY_A).update({
      subscriptionStatus: "SUSPENDED",
      updatedAt: pastDate(500),
    })
  );
});

test("Validation bounds reject future timestamps and @DocumentId id fields", async () => {
  await seedCompany(COMPANY_A, ALICE_UID, [ALICE_UID], [ALICE_UID]);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const futureTs = new Date(Date.now() + 120000);

  await assertFails(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("categories")
      .doc("cat_bad_ts")
      .set({
        companyId: COMPANY_A,
        memberUids: [ALICE_UID],
        name: "Future Cat",
        sortOrder: 0,
        createdBy: ALICE_UID,
        createdAt: futureTs,
        updatedAt: futureTs,
      })
  );

  await assertFails(
    aliceDb
      .collection("companies")
      .doc(COMPANY_A)
      .collection("categories")
      .doc("cat_with_id")
      .set({
        id: "cat_with_id",
        companyId: COMPANY_A,
        memberUids: [ALICE_UID],
        name: "Bad ID Field",
        sortOrder: 0,
        createdBy: ALICE_UID,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("Configurable SaaS tiers & negative-stock policy allowed; suspended admin cannot self-reactivate", async () => {
  await seedCompany(COMPANY_A, ALICE_UID, [ALICE_UID], [ALICE_UID]);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const superAdminDb = testEnv
    .authenticatedContext(SUPER_ADMIN_UID, {
      email: "atozgas26@gmail.com",
      email_verified: true,
    })
    .firestore();

  // Company Admin enables negative-stock policy & updates to STANDARD tier while ACTIVE -> succeeds
  await assertSucceeds(
    aliceDb.collection("companies").doc(COMPANY_A).update({
      allowNegativeStock: true,
      planTier: "STANDARD",
      maxStorageMb: 5120,
      updatedAt: pastDate(600),
    })
  );

  // Super Admin suspends Company A -> succeeds
  await assertSucceeds(
    superAdminDb.collection("companies").doc(COMPANY_A).update({
      subscriptionStatus: "SUSPENDED",
      subscriptionExpiryIso: "2027-01-01",
      updatedAt: pastDate(400),
    })
  );

  // Suspended Company Admin CANNOT self-reactivate or modify company settings
  await assertFails(
    aliceDb.collection("companies").doc(COMPANY_A).update({
      subscriptionStatus: "ACTIVE",
      updatedAt: pastDate(200),
    })
  );

  // Verified Super Admin CAN reactivate Company A on PROFESSIONAL tier
  await assertSucceeds(
    superAdminDb.collection("companies").doc(COMPANY_A).update({
      subscriptionStatus: "ACTIVE",
      planTier: "PROFESSIONAL",
      updatedAt: pastDate(100),
    })
  );
});

