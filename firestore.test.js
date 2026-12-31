const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_private_01";
const BOB_UID = "bob_private_02";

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

test("Unauthenticated users cannot read or write any PrivateCall collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("virtual_numbers").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("call_logs").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      defaultCallerIdMode: "PRIVATE_NUMBER",
      themePreference: "DARK",
      callNotificationsEnabled: true,
      voipEncryptionEnabled: true,
      indiaComplianceAccepted: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Owner can create, update, and delete UserProfile; listing /users is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Privacy",
      email: "alice@example.com",
      defaultCallerIdMode: "PRIVATE_NUMBER",
      themePreference: "DARK",
      callNotificationsEnabled: true,
      voipEncryptionEnabled: true,
      indiaComplianceAccepted: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultCallerIdMode: "VIRTUAL_NUMBER",
      themePreference: "LIGHT",
      updatedAt: updated,
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Spoof", updatedAt: updated }));

  // Reject listing /users collection
  await assertFails(aliceDb.collection("users").get());

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Owner can delete own account profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("VirtualNumber CRUD, validation, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("virtual_numbers").doc("vn_01").set({
      userId: ALICE_UID,
      e164Number: "+912250914400",
      label: "Mumbai Business",
      countryCode: "IN",
      region: "Mumbai, India",
      provider: "EXOTEL_IN",
      status: "ACTIVE",
      supportsPrivateId: false,
      supportsInternational: false,
      defaultNumber: true,
      capabilities: ["voice_out", "voice_in"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Listing own collection succeeds (including empty/filtered)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("virtual_numbers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("virtual_numbers").get());

  // Partial update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("virtual_numbers").doc("vn_01").update({
      label: "Primary Desk",
      status: "PAUSED",
      updatedAt: updated,
    })
  );

  // Reject invalid E.164 format or @DocumentId 'id' leakage
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("virtual_numbers").doc("vn_02").set({
      id: "vn_02",
      userId: ALICE_UID,
      e164Number: "+912250914401",
      label: "Bad ID Field",
      countryCode: "IN",
      region: "Delhi",
      provider: "PLIVO_IN",
      status: "ACTIVE",
      supportsPrivateId: false,
      supportsInternational: false,
      defaultNumber: false,
      capabilities: ["voice_out"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("virtual_numbers").doc("vn_03").set({
      userId: ALICE_UID,
      e164Number: "not-a-number",
      label: "Invalid Phone",
      countryCode: "IN",
      region: "Delhi",
      provider: "PLIVO_IN",
      status: "ACTIVE",
      supportsPrivateId: false,
      supportsInternational: false,
      defaultNumber: false,
      capabilities: ["voice_out"],
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("CallLog, BlockedNumber, and PrivateContact parity & isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // Call log create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("call_logs").doc("call_01").set({
      userId: ALICE_UID,
      remoteNumber: "+919820011223",
      remoteDisplayName: "Courier Support",
      direction: "OUTGOING",
      callerIdMode: "PRIVATE_NUMBER",
      virtualNumberId: "vn_01",
      virtualNumberMasked: "+91 •••• ••4400",
      durationSeconds: 142,
      status: "COMPLETED",
      routeType: "GATEWAY_PREVIEW",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("call_logs").doc("call_01").update({
      encryptedNote: "ENC:v1:sampleciphertext",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("call_logs").doc("call_01").get());

  // Blocked number create & cross-user block
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_numbers").doc("blk_01").set({
      userId: ALICE_UID,
      phoneNumber: "+918000112233",
      label: "Telemarketer",
      reason: "Spam",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blocked_numbers").doc("blk_01").delete());

  // Private contact create & favorite update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc("ct_01").set({
      userId: ALICE_UID,
      name: "Dr. Meera Nair",
      phoneNumber: "+919876543210",
      favorite: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc("ct_01").update({
      favorite: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("contacts").get());
});
