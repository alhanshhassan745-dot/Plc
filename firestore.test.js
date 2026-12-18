const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "alhanshhassan745@gmail.com";
const ADMIN_UID = "admin_hassan_uid";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const ALICE_DEVICE = "482910375";
const BOB_DEVICE = "917362548";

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

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("app_config").doc("global").get());
  await assertFails(unauthDb.collection("devices").doc(ALICE_DEVICE).get());
  await assertFails(unauthDb.collection("devices").get());
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  await assertFails(
    spoofDb.collection("app_config").doc("global").set({
      openForAll: true,
      adminWhatsApp: "963939545761",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(spoofDb.collection("devices").get());
});

test("Admin can manage app_config/global; regular user can only read it", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("app_config").doc("global").set({
      openForAll: true,
      adminWhatsApp: "963939545761",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("app_config").doc("global").set({
      openForAll: false,
      adminWhatsApp: "963939545761",
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("app_config").doc("global").get());
  await assertFails(aliceDb.collection("app_config").get());

  await assertSucceeds(
    adminDb.collection("app_config").doc("global").update({
      openForAll: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Device registration enforces deterministic 9-digit ID, locked initial state, and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com" }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com" }).firestore();
  const now = new Date(Date.now() - 2000);

  // Regular user cannot self-activate on create
  await assertFails(
    aliceDb.collection("devices").doc(ALICE_DEVICE).set({
      deviceCode: ALICE_DEVICE,
      ownerUid: ALICE_UID,
      ownerEmail: "alice@example.com",
      ownerName: "Alice",
      deviceModel: "Pixel 8",
      activated: true,
      planType: "PERMANENT",
      activationCode: "FAKE12345",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid initial registration
  await assertSucceeds(
    aliceDb.collection("devices").doc(ALICE_DEVICE).set({
      deviceCode: ALICE_DEVICE,
      ownerUid: ALICE_UID,
      ownerEmail: "alice@example.com",
      ownerName: "Alice",
      deviceModel: "Pixel 8",
      activated: false,
      planType: "NONE",
      activationCode: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-existent doc check returns null without permission error for any signed-in user
  await assertSucceeds(bobDb.collection("devices").doc("111222333").get());

  // Cross-user read and unfiltered list fail
  await assertFails(bobDb.collection("devices").doc(ALICE_DEVICE).get());
  await assertFails(bobDb.collection("devices").get());

  // Owner filtered list succeeds
  await assertSucceeds(
    aliceDb.collection("devices").where("ownerUid", "==", ALICE_UID).get()
  );

  // Owner cannot escalate activation status
  await assertFails(
    aliceDb.collection("devices").doc(ALICE_DEVICE).update({
      activated: true,
      planType: "ONE_YEAR",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner can update metadata only
  await assertSucceeds(
    aliceDb.collection("devices").doc(ALICE_DEVICE).update({
      ownerName: "Alice Updated",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin can list all devices, activate with duration or permanent, and revoke", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("devices").doc(ALICE_DEVICE).set({
      deviceCode: ALICE_DEVICE,
      ownerUid: ALICE_UID,
      ownerEmail: "alice@example.com",
      ownerName: "Alice",
      deviceModel: "Samsung S24",
      activated: false,
      planType: "NONE",
      activationCode: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(adminDb.collection("devices").get());

  await assertSucceeds(
    adminDb.collection("devices").doc(ALICE_DEVICE).update({
      activated: true,
      planType: "ONE_MONTH",
      activationCode: "1M-849201735",
      expiresAt: new Date(Date.now() + 30 * 86400 * 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    adminDb.collection("devices").doc(ALICE_DEVICE).update({
      activated: false,
      planType: "NONE",
      expiresAt: null,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Submissions allow owner write & read, admin full inspection, and block cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("devices").doc(ALICE_DEVICE).set({
      deviceCode: ALICE_DEVICE,
      ownerUid: ALICE_UID,
      ownerEmail: "alice@example.com",
      ownerName: "Alice",
      deviceModel: "Samsung S24",
      activated: false,
      planType: "NONE",
      activationCode: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("devices")
      .doc(ALICE_DEVICE)
      .collection("submissions")
      .doc("sub_1")
      .set({
        deviceCode: ALICE_DEVICE,
        ownerUid: ALICE_UID,
        equation: "+C1 -C1 +C2 -C2",
        university: "جامعة دمشق",
        studentName: "أحمد",
        supervisorName: "م. باسل راشد",
        reportDate: "2026/12/18",
        createdAt: now,
      })
  );

  // Owner filtered query succeeds
  await assertSucceeds(
    aliceDb
      .collection("devices")
      .doc(ALICE_DEVICE)
      .collection("submissions")
      .where("ownerUid", "==", ALICE_UID)
      .get()
  );

  // Admin can inspect all submissions of any device
  await assertSucceeds(
    adminDb
      .collection("devices")
      .doc(ALICE_DEVICE)
      .collection("submissions")
      .get()
  );

  // Cross-user submission read/write rejected
  await assertFails(
    bobDb
      .collection("devices")
      .doc(ALICE_DEVICE)
      .collection("submissions")
      .doc("sub_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("devices")
      .doc(ALICE_DEVICE)
      .collection("submissions")
      .where("ownerUid", "==", ALICE_UID)
      .get()
  );
});
