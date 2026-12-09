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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("appointments").get());
  await assertFails(unauthDb.collection("provider_reviews").where("publicListing", "==", true).get());
});

test("Owner can create and update user profile and appointments; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredSpecialty: "Cardiology",
      maxDistanceKm: 15,
      budgetTier: "MODERATE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user profile read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Appointment lifecycle
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appointments").doc("appt_1").set({
      userId: ALICE_UID,
      facilityId: "place_1",
      facilityName: "City General Hospital",
      facilityAddress: "100 Main St",
      specialization: "Cardiology",
      preferredDate: "2026-12-15",
      preferredTimeWindow: "Morning (9 AM - 12 PM)",
      visitType: "IN_PERSON",
      reason: "Routine cardiology checkup",
      status: "REQUESTED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cancel appointment (valid)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appointments").doc("appt_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state locking: cannot modify cancelled appointment
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("appointments").doc("appt_1").update({
      status: "REQUESTED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Saved providers, chat messages, and public provider reviews enforce parity and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_providers").doc("prov_1").set({
      userId: ALICE_UID,
      providerId: "prov_1",
      name: "Metro Care Clinic",
      category: "CLINIC",
      address: "250 Oak Ave",
      specialization: "General Medicine",
      rating: 4.5,
      reviewCount: 42,
      latitude: 37.7749,
      longitude: -122.4194,
      source: "Google Places",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "USER",
      text: "Find a nearby cardiology clinic",
      recommendedFacilityNames: ["Metro Care Clinic"],
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("provider_reviews").doc("rev_1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      providerId: "prov_1",
      providerName: "Metro Care Clinic",
      rating: 5,
      comment: "Helpful staff and transparent intake.",
      visitType: "IN_PERSON",
      publicListing: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Aligned filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("provider_reviews")
      .where("publicListing", "==", true)
      .where("providerId", "==", "prov_1")
      .get()
  );
  await assertFails(bobDb.collection("provider_reviews").get());

  // Cross-user cannot edit Alice's review
  await assertFails(
    bobDb.collection("provider_reviews").doc("rev_1").update({
      rating: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
