const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function validUserPayload(uid, username) {
  const ts = pastDate(5000);
  return {
    userId: uid,
    username,
    usernameLower: username,
    displayName: username,
    bio: "Short video creator",
    videoCount: 0,
    likeCount: 0,
    followerCount: 0,
    followingCount: 0,
    reportCount: 0,
    suspended: false,
    verified: false,
    privateProfile: false,
    messagePermission: "everyone",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validVideoPayload(uid, username, overrides = {}) {
  const ts = pastDate(5000);
  return {
    userId: uid,
    username,
    userVerified: false,
    videoUrl: "https://example.com/video.mp4",
    thumbnailUrl: "https://example.com/thumb.jpg",
    title: "My first short",
    description: "Testing #myshorts",
    durationMs: 45000,
    sizeBytes: 10485760,
    soundName: "Original sound",
    visibility: "public",
    tags: ["myshorts"],
    likeCount: 0,
    commentCount: 0,
    reportCount: 0,
    deleted: false,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").where("suspended", "==", false).get());
  await assertFails(unauth.collection("videos").where("visibility", "==", "public").where("deleted", "==", false).get());
  await assertFails(unauth.collection("chats").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "alice_01")));
});

test("User onboarding, PII isolation, and privilege escalation prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Claim unique username and create user profile
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_01").set({
      userId: ALICE_UID,
      username: "alice_01",
      createdAt: pastDate(5000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "alice_01"))
  );

  // Private PII doc is owner-only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      dailyReportCount: 0,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get()
  );

  // Cannot self-verify or alter reportCount
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      verified: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      reportCount: 0,
      suspended: true,
      updatedAt: pastDate(1000),
    })
  );

  // Valid partial bio update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Updated bio",
      updatedAt: pastDate(1000),
    })
  );

  // Filtered user search query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("users").where("suspended", "==", false).get()
  );
  await assertFails(bobDb.collection("users").get());
});

test("Video upload rules: duration <= 180s, size <= 500MB, and atomic like batch", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Reject > 3 minutes (180,000 ms)
  await assertFails(
    aliceDb.collection("videos").doc("vid_long").set(
      validVideoPayload(ALICE_UID, "alice_01", { durationMs: 180001 })
    )
  );
  // Reject > 500 MB (524,288,000 bytes)
  await assertFails(
    aliceDb.collection("videos").doc("vid_huge").set(
      validVideoPayload(ALICE_UID, "alice_01", { sizeBytes: 524288001 })
    )
  );
  // Valid video succeeds
  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_1").set(validVideoPayload(ALICE_UID, "alice_01"))
  );

  // Filtered public feed query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("videos").where("visibility", "==", "public").where("deleted", "==", false).get()
  );
  await assertFails(bobDb.collection("videos").get());

  // Bob cannot delete Alice's video
  await assertFails(bobDb.collection("videos").doc("vid_1").delete());

  // Atomic batch like (+1 paired with /likes/{bob}) succeeds, standalone likeCount inflation fails
  await assertFails(
    bobDb.collection("videos").doc("vid_1").update({ likeCount: 100, updatedAt: pastDate(1000) })
  );
  const batch = bobDb.batch();
  batch.set(bobDb.collection("videos").doc("vid_1").collection("likes").doc(BOB_UID), {
    userId: BOB_UID,
    videoId: "vid_1",
    createdAt: pastDate(1000),
  });
  batch.update(bobDb.collection("videos").doc("vid_1"), {
    likeCount: 1,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());
});

test("DM chats and mutual blocking enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const participants = [ALICE_UID, BOB_UID];
  const ts = pastDate(3000);

  // Alice starts chat with Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participants,
      lastMessage: "Hey Bob!",
      lastMessageAt: ts,
      lastSenderId: ALICE_UID,
      unreadBy: [BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      senderId: ALICE_UID,
      participants,
      text: "Hey Bob!",
      type: "text",
      readBy: [ALICE_UID],
      createdAt: ts,
    })
  );

  // Charlie cannot read Alice-Bob chat or its messages
  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertFails(charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").get());
  await assertFails(charlieDb.collection("chats").doc(chatId).collection("messages").get());

  // Bob blocks Alice (writes /users/bob/blocked/alice and /users/alice/blockedBy/bob)
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("blocked").doc(ALICE_UID).set({
      blockerId: BOB_UID,
      blockedId: ALICE_UID,
      blockedUsername: "alice_01",
      blockedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("blockedBy").doc(BOB_UID).set({
      blockerId: BOB_UID,
      blockedId: ALICE_UID,
      blockedAt: pastDate(2000),
    })
  );

  // Alice can no longer send DM to Bob or follow Bob
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_2").set({
      chatId,
      senderId: ALICE_UID,
      participants,
      text: "Are you there?",
      type: "text",
      readBy: [ALICE_UID],
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("follows").doc(`${ALICE_UID}_${BOB_UID}`).set({
      followerId: ALICE_UID,
      followingId: BOB_UID,
      createdAt: pastDate(1000),
    })
  );
});

test("Reports creation and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const reportId = `${ALICE_UID}_video_vid_1`;
  await assertSucceeds(
    aliceDb.collection("reports").doc(reportId).set({
      reporterId: ALICE_UID,
      targetType: "video",
      targetId: "vid_1",
      reason: "spam",
      createdAt: pastDate(1000),
    })
  );

  // Bob cannot read Alice's report
  await assertFails(bobDb.collection("reports").doc(reportId).get());
  await assertSucceeds(
    aliceDb.collection("reports").where("reporterId", "==", ALICE_UID).get()
  );
});
