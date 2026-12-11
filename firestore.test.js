const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated access is denied across user profile and ledger subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ledger_entries").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transaction_audit_logs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("idempotency_locks").get());
});

test("Cross-user access and root /users list are strictly denied", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "بوب",
      countryCode: "YE",
      defaultCurrency: "YER",
      yerRegion: "SANAA",
      onboardingCompleted: true,
      biometricEnabled: false,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("users").doc(BOB_UID).collection("ledger_entries").doc("le_bob").set({
      userId: BOB_UID,
      transactionId: "tx_bob",
      accountId: "acc_bob",
      currency: "YER",
      entryKind: "DEBIT",
      signedDeltaMinor: -350000,
      balanceBeforeMinor: 1000000,
      balanceAfterMinor: 650000,
      reason: "POST",
      idempotencyKey: "k_bob",
      occurredAtMillis: Date.now() - 1000,
      createdAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("ledger_entries").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("ledger_entries").doc("le_bob").delete());
});

test("Ledger entries, audit logs, and idempotency locks are strictly immutable for normal postings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  // Regular ledger entry create succeeds, update & delete fail
  const entryRef = userRef.collection("ledger_entries").doc("le_1");
  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      transactionId: "tx_1",
      accountId: "acc_1",
      currency: "YER",
      entryKind: "DEBIT",
      signedDeltaMinor: -500000,
      balanceBeforeMinor: 2000000,
      balanceAfterMinor: 1500000,
      reason: "POST",
      idempotencyKey: "idem_1",
      occurredAtMillis: Date.now() - 1000,
      createdAt: created,
    })
  );
  await assertFails(entryRef.update({ signedDeltaMinor: 0 }));
  await assertFails(entryRef.delete());

  // Migration-tagged ledger entry allows rollback delete ONLY, never update
  const migEntryRef = userRef.collection("ledger_entries").doc("le_mig_1");
  await assertSucceeds(
    migEntryRef.set({
      userId: ALICE_UID,
      transactionId: "tx_old",
      accountId: "acc_1",
      currency: "YER",
      entryKind: "CREDIT",
      signedDeltaMinor: 2000000,
      balanceBeforeMinor: 0,
      balanceAfterMinor: 2000000,
      reason: "MIGRATION_OPENING",
      idempotencyKey: "legacy_tx_old",
      migrationBatchId: "batch_v2_1",
      occurredAtMillis: Date.now() - 2000,
      createdAt: created,
    })
  );
  await assertFails(migEntryRef.update({ signedDeltaMinor: 100 }));
  await assertSucceeds(migEntryRef.delete());

  // Audit log is immutable
  const auditRef = userRef.collection("transaction_audit_logs").doc("aud_1");
  await assertSucceeds(
    auditRef.set({
      userId: ALICE_UID,
      transactionId: "tx_1",
      action: "CREATE",
      summaryBefore: "",
      summaryAfter: "EXPENSE 5000 YER",
      reason: "تسجيل يدوي",
      actorUid: ALICE_UID,
      createdAt: created,
    })
  );
  await assertFails(auditRef.update({ reason: "tampered" }));
  await assertFails(auditRef.delete());

  // Idempotency lock is write-once
  const lockRef = userRef.collection("idempotency_locks").doc("lock_abc");
  await assertSucceeds(
    lockRef.set({
      userId: ALICE_UID,
      transactionId: "tx_1",
      idempotencyKey: "idem_1",
      createdAt: created,
    })
  );
  await assertFails(lockRef.update({ transactionId: "tx_2" }));
  await assertFails(lockRef.delete());
});

test("Owner can create & update v2 accounts, transactions (including TRANSFER, REFUND, VOIDED), and migration checkpoints", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    userRef.collection("accounts").doc("acc_sav").set({
      userId: ALICE_UID,
      name: "حساب الادخار",
      type: "SAVINGS",
      provider: "KURAIMI",
      currency: "SAR",
      balance: 1000.0,
      balanceMinor: 100000,
      openingBalanceMinor: 100000,
      ledgerVersion: 1,
      schemaVersion: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  const txRef = userRef.collection("transactions").doc("tx_v2");
  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      accountId: "acc_sav",
      targetAccountId: "acc_jaib",
      type: "TRANSFER",
      status: "POSTED",
      amount: 100.0,
      amountMinor: 10000,
      adjustmentSignedMinor: 0,
      targetAmountMinor: 1410000,
      targetCurrency: "YER",
      currency: "SAR",
      baseCurrencyAtTime: "YER",
      yerRegionAtTime: "SANAA",
      exchangeRateToBaseScaled: 141000000000,
      baseAmountMinorAtTime: 1410000,
      category: "تحويلات",
      subcategory: "",
      description: "تحويل لمحفظة جيب",
      merchant: "جيب",
      note: "",
      source: "MANUAL",
      providerName: "الكريمي",
      syncState: "SYNCED",
      idempotencyKey: "idem_v2_1",
      revision: 1,
      recurring: false,
      schemaVersion: 2,
      occurredAtMillis: Date.now() - 3000,
      recordedAtMillis: Date.now() - 3000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    txRef.update({
      status: "VOIDED",
      revision: 2,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    userRef.collection("migrations").doc("v2_ledger_migration").set({
      userId: ALICE_UID,
      targetVersion: 2,
      status: "COMPLETED",
      migrationBatchId: "batch_v2_1",
      migratedAccountCount: 2,
      migratedTxCount: 5,
      preBalancesJson: "{\"acc_sav\":100000}",
      errorMessage: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(userRef.collection("migrations").doc("v2_ledger_migration").delete());
});
