const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_arsyx_01";
const BOB_UID = "bob_arsyx_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validConversationPayload(uid, createdDate = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    encryptedTitle: "v1:AQIDBAUGBwgJCgsM:ZW5jcnlwdGVkX3RpdGxl",
    encryptedPreview: "v1:AQIDBAUGBwgJCgsM:ZW5jcnlwdGVkX3ByZXZpZXc=",
    persona: "COMPANION",
    cipherSuite: "AES-256-GCM",
    keyVersion: 1,
    messageCount: 0,
    createdAt: createdDate,
    updatedAt: createdDate,
  };
}

function validMessagePayload(
  uid,
  conversationId,
  role = "user",
  createdDate = new Date(Date.now() - 2000)
) {
  return {
    userId: uid,
    conversationId,
    role,
    encryptedText: "v1:AQIDBAUGBwgJCgsM:SGVsbG8gQXJzeXg=",
    hasAttachment: false,
    cipherSuite: "AES-256-GCM",
    keyVersion: 1,
    createdAt: createdDate,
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

test("Unauthenticated user cannot read, list, or write conversations or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set(validConversationPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_1")
      .set(validMessagePayload(ALICE_UID, "conv_1"))
  );
});

test("Owner can atomically create conversation + message, list, and partially update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_1");
  const msgRef = convRef.collection("messages").doc("msg_1");

  const batch = aliceDb.batch();
  batch.set(convRef, validConversationPayload(ALICE_UID));
  batch.set(msgRef, validMessagePayload(ALICE_UID, "conv_1", "user"));
  await assertSucceeds(batch.commit());

  // Mirror Kotlin list queries (including empty/ordered queries)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .orderBy("updatedAt", "desc")
      .get()
  );
  await assertSucceeds(
    convRef.collection("messages").orderBy("createdAt", "asc").get()
  );

  // Append model response
  await assertSucceeds(
    convRef
      .collection("messages")
      .doc("msg_2")
      .set(validMessagePayload(ALICE_UID, "conv_1", "model"))
  );

  // Partial update on mutable fields succeeds
  await assertSucceeds(
    convRef.update({
      encryptedTitle: "v1:AQIDBAUGBwgJCgsM:dXBkYXRlZF90aXRsZQ==",
      encryptedPreview: "v1:AQIDBAUGBwgJCgsM:dXBkYXRlZF9wcmV2aWV3",
      persona: "ANALYST",
      messageCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Rejects immutable field mutation, ghost fields, @DocumentId id field, and message updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_1");

  await assertSucceeds(convRef.set(validConversationPayload(ALICE_UID)));
  await assertSucceeds(
    convRef
      .collection("messages")
      .doc("msg_1")
      .set(validMessagePayload(ALICE_UID, "conv_1"))
  );

  // Reject immutable createdAt update
  await assertFails(
    convRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject ghost field
  await assertFails(
    convRef.update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject writing explicit `id` field when @DocumentId is used
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_2")
      .set({
        ...validConversationPayload(ALICE_UID),
        id: "conv_2",
      })
  );

  // Reject message update (append-only)
  await assertFails(
    convRef
      .collection("messages")
      .doc("msg_1")
      .update({ encryptedText: "tampered" })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const convRef = ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_alice");
    await convRef.set(validConversationPayload(ALICE_UID));
    await convRef
      .collection("messages")
      .doc("msg_alice")
      .set(validMessagePayload(ALICE_UID, "conv_alice"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceConv = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_alice");

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(aliceConv.get());
  await assertFails(aliceConv.collection("messages").get());
  await assertFails(
    aliceConv.update({
      messageCount: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceConv.delete());
});

test("Rejects orphan messages, invalid cipherSuite, invalid persona, future timestamps, and bad IDs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Orphan message without parent conversation
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("nonexistent_conv")
      .collection("messages")
      .doc("msg_1")
      .set(validMessagePayload(ALICE_UID, "nonexistent_conv"))
  );

  // Invalid persona
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_bad_persona")
      .set({
        ...validConversationPayload(ALICE_UID),
        persona: "HACKER",
      })
  );

  // Invalid cipherSuite
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_bad_cipher")
      .set({
        ...validConversationPayload(ALICE_UID),
        cipherSuite: "NONE",
      })
  );

  // Future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_future")
      .set(validConversationPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Invalid document ID characters
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("bad id with spaces")
      .set(validConversationPayload(ALICE_UID))
  );
});
