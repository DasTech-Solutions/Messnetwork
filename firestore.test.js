const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_mesh_123";
const BOB_UID = "bob_mesh_456";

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

function validUserNodePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    meshId: "MESH-8F21A9",
    displayName: "Village Gateway A",
    publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEtestKeyPayload",
    nodeRole: "GATEWAY",
    relayEnabled: true,
    gatewayEnabled: true,
    gatewayDailyLimitMb: 150,
    verifiedTokenBalance: 0,
    deviceLabel: "Pixel 9",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any Hybrid Mesh collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserNodePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cloud_packets").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("relay_claims").get()
  );
});

test("User node profile: valid create/update succeeds; client cannot mint tokens or inject shadow fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      validUserNodePayload(ALICE_UID, { createdAt: created, updatedAt: created })
    )
  );

  // Valid partial update of hybrid role & gateway limit
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      nodeRole: "RELAY",
      gatewayEnabled: false,
      gatewayDailyLimitMb: 200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Anti-Fraud: client cannot tamper verifiedTokenBalance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      verifiedTokenBalance: 9999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow Update test: unexpected ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt cannot be modified
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Client cannot create a profile with non-zero starting token balance
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(
      validUserNodePayload(BOB_UID, { verifiedTokenBalance: 50 })
    )
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice's node, contacts, packets, or claims", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserNodePayload(ALICE_UID))
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cloud_contacts").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cloud_packets").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("relay_claims").get()
  );
});

test("Cloud contacts: owner CRUD works and enforces exact Kotlin schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const contactRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cloud_contacts")
    .doc("MESH-PEER01");

  await assertSucceeds(
    contactRef.set({
      userId: ALICE_UID,
      meshId: "MESH-PEER01",
      displayName: "Relay Node B",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEpeerKey",
      verified: true,
      blocked: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloud_contacts").get()
  );

  await assertSucceeds(
    contactRef.update({
      displayName: "Village Relay B",
      verified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra @DocumentId 'id' field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_contacts")
      .doc("MESH-PEER02")
      .set({
        id: "MESH-PEER02",
        userId: ALICE_UID,
        meshId: "MESH-PEER02",
        displayName: "Invalid",
        publicKeyBase64: "",
        verified: false,
        blocked: false,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Cloud relay packets: encrypted gateway bridge supports QUEUED_CLOUD -> DELIVERED_MESH with terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const pktRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cloud_packets")
    .doc("pkt_001");

  await assertSucceeds(
    pktRef.set({
      userId: ALICE_UID,
      senderMeshId: "MESH-VILL01",
      receiverMeshId: "MESH-CITY99",
      packetType: "LOCATION",
      encryptedPayload: "AESGCM_BASE64_CIPHERTEXT_PAYLOAD",
      hopCount: 2,
      ttl: 3,
      gatewayMeshId: "MESH-8F21A9",
      status: "QUEUED_CLOUD",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Transition to terminal DELIVERED_MESH succeeds
  await assertSucceeds(
    pktRef.update({
      status: "DELIVERED_MESH",
      hopCount: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state locking: cannot mutate after DELIVERED_MESH
  await assertFails(
    pktRef.update({
      status: "QUEUED_CLOUD",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_packets")
      .doc("pkt_future")
      .set({
        userId: ALICE_UID,
        senderMeshId: "MESH-VILL01",
        receiverMeshId: "MESH-CITY99",
        packetType: "TEXT",
        encryptedPayload: "CIPHER",
        hopCount: 1,
        ttl: 4,
        gatewayMeshId: "MESH-8F21A9",
        status: "QUEUED_CLOUD",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});

test("Relay claims: client submits PENDING_SERVER_VERIFY only and cannot self-verify or inflate rewards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 3000);
  const claimRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("relay_claims")
    .doc("claim_gw_001");

  await assertSucceeds(
    claimRef.set({
      userId: ALICE_UID,
      meshId: "MESH-8F21A9",
      claimType: "GATEWAY_REWARD",
      packetId: "pkt_001",
      hopCount: 2,
      bytesRelayed: 512,
      requestedAmount: 0.5,
      status: "PENDING_SERVER_VERIFY",
      description: "Bridged encrypted packet from offline mesh to cloud",
      createdAt: created,
    })
  );

  // Client cannot update or self-verify claim
  await assertFails(
    claimRef.update({
      status: "VERIFIED",
    })
  );

  // Client cannot submit pre-verified claim
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("relay_claims")
      .doc("claim_fake")
      .set({
        userId: ALICE_UID,
        meshId: "MESH-8F21A9",
        claimType: "GATEWAY_REWARD",
        packetId: "pkt_fake",
        hopCount: 1,
        bytesRelayed: 128,
        requestedAmount: 0.5,
        status: "VERIFIED",
        description: "Self verified attempt",
        createdAt: created,
      })
  );

  // Client cannot request unbounded reward (> 10 MESH)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("relay_claims")
      .doc("claim_huge")
      .set({
        userId: ALICE_UID,
        meshId: "MESH-8F21A9",
        claimType: "GATEWAY_REWARD",
        packetId: "pkt_huge",
        hopCount: 1,
        bytesRelayed: 128,
        requestedAmount: 500,
        status: "PENDING_SERVER_VERIFY",
        description: "Inflated reward",
        createdAt: created,
      })
  );
});

test("Public people directory: signed-in users can search and manage only their own @username", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Unauthenticated cannot read or write directory
  await assertFails(unauthDb.collection("directory").doc("rahim_dhaka").get());
  await assertFails(unauthDb.collection("directory").get());

  // Alice creates her human-friendly directory handle
  await assertSucceeds(
    aliceDb.collection("directory").doc("rahim_dhaka").set({
      userId: ALICE_UID,
      username: "rahim_dhaka",
      displayName: "Rahim Mia",
      displayNameLower: "rahim mia",
      villageArea: "Mirpur, Dhaka",
      meshId: "MESH-8F21A9",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaliceKey",
      updatedAt: now,
    })
  );

  // Bob (signed in) can look up and search Alice's directory entry
  await assertSucceeds(bobDb.collection("directory").doc("rahim_dhaka").get());
  await assertSucceeds(bobDb.collection("directory").get());

  // Bob CANNOT hijack or delete Alice's @username
  await assertFails(
    bobDb.collection("directory").doc("rahim_dhaka").update({
      displayName: "Hijacked",
      displayNameLower: "hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("directory").doc("rahim_dhaka").delete());

  // Alice can update and delete her own entry
  await assertSucceeds(
    aliceDb.collection("directory").doc("rahim_dhaka").update({
      villageArea: "Uttara, Dhaka",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(aliceDb.collection("directory").doc("rahim_dhaka").delete());

  // Invalid uppercase / mismatched handle rejected
  await assertFails(
    aliceDb.collection("directory").doc("BadHandle!").set({
      userId: ALICE_UID,
      username: "BadHandle!",
      displayName: "Bad",
      displayNameLower: "bad",
      villageArea: "",
      meshId: "MESH-8F21A9",
      publicKeyBase64: "",
      updatedAt: now,
    })
  );
});

