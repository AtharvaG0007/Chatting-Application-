const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const path = require("node:path");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

// Resolve FieldValue.serverTimestamp from @firebase/rules-unit-testing's own compat Firebase SDK
// so strict `ts == request.time` rules are tested against real server timestamp sentinels.
const rutDir = path.dirname(require.resolve("@firebase/rules-unit-testing/package.json"));
const compatApp = require(path.join(rutDir, "node_modules/firebase/compat/app")).default;
require(path.join(rutDir, "node_modules/firebase/compat/firestore"));
const serverTs = () => compatApp.firestore.FieldValue.serverTimestamp();

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 24 * 60 * 60 * 1000) {
  return new Date(Date.now() + offsetMs);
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

async function seedDirectConversation(_alice, _bob, dmId = `dm_${ALICE_UID}_${BOB_UID}`) {
  const ts = pastDate(10000);
  // Seeded as a grandfathered pre-migration accepted DM (no requestId field).
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("conversations").doc(dmId).set({
      type: "direct",
      title: "Bob",
      description: "",
      avatarGradient: "slate",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessageText: "",
      lastMessageAt: ts,
      messageCount: 0,
      mediaCount: 0,
      pinnedMessageText: "",
      disappearingHours: 0,
      createdAt: ts,
      updatedAt: ts,
    });
  });
  return { dmId, ts };
}

test("1. Unauthenticated users denied across all collections and removed /calls denied", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(unauth.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("friend_requests").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("message_requests").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("status_updates").where("audienceUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("games").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(alice.collection("calls").doc("call_1").get());
});

test("2. Cross-user private data isolation (users, chat_prefs, bookmarks, blocked)", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      notificationsEnabled: true,
      readReceiptsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("chat_prefs").doc("dm_1").set({
      conversationId: "dm_1",
      pinned: true,
      muted: false,
      archived: false,
      workLabel: false,
      wallpaperType: "picture",
      wallpaperValue: "aurora_peaks",
      wallpaperDim: 0.42,
      chatTheme: "emerald",
      mediaVisible: true,
      unreadCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("chat_prefs").doc("dm_1").update({
      wallpaperValue: "midnight_rain",
      wallpaperDim: 0.55,
      chatTheme: "sapphire",
      updatedAt: serverTs(),
    })
  );

  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("chat_prefs").doc("dm_1").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("chat_prefs").doc("dm_1").update({
      wallpaperValue: "mocha_silk",
      updatedAt: serverTs(),
    })
  );
});

test("3. Group security: non-member denial, member self-promotion denial, and clean leave", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    alice.collection("conversations").doc("grp_denpasar").set({
      type: "group",
      title: "Visit Denpasar",
      description: "Trip chat",
      avatarGradient: "olive",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessageText: "",
      lastMessageAt: ts,
      messageCount: 0,
      mediaCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-member denied
  await assertFails(charlie.collection("conversations").doc("grp_denpasar").get());
  await assertFails(
    charlie.collection("conversations").doc("grp_denpasar").update({
      lastMessageText: "hack",
      updatedAt: serverTs(),
    })
  );

  // Member self-promotion denied
  await assertFails(
    bob.collection("conversations").doc("grp_denpasar").update({
      adminUids: [ALICE_UID, BOB_UID],
      updatedAt: serverTs(),
    })
  );

  // Admin can rename
  await assertSucceeds(
    alice.collection("conversations").doc("grp_denpasar").update({
      title: "Visit Denpasar 2026",
      updatedAt: serverTs(),
    })
  );

  // Bob can cleanly leave
  await assertSucceeds(
    bob.collection("conversations").doc("grp_denpasar").update({
      memberUids: [ALICE_UID],
      adminUids: [ALICE_UID],
      updatedAt: serverTs(),
    })
  );
});

test("4. Sender & typing spoofing denied across conversations, messages, and typing subcollection", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const { dmId, ts } = await seedDirectConversation(alice, bob);

  // Spoofing lastMessageSenderId on conversation denied
  await assertFails(
    bob.collection("conversations").doc(dmId).update({
      lastMessageSenderId: ALICE_UID,
      lastMessageText: "Pretending to be Alice",
      updatedAt: serverTs(),
    })
  );

  // Spoofing typingUid on conversation denied
  await assertFails(
    bob.collection("conversations").doc(dmId).update({
      typingUid: ALICE_UID,
      typingName: "Fake Alice",
      typingUpdatedAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Spoofing typingUpdatedAt with backdated timestamp denied
  await assertFails(
    bob.collection("conversations").doc(dmId).update({
      typingUid: BOB_UID,
      typingName: "Bob",
      typingUpdatedAt: pastDate(60_000),
      updatedAt: serverTs(),
    })
  );

  // Valid typing update on conversation succeeds with serverTimestamp
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).update({
      typingUid: BOB_UID,
      typingName: "Bob",
      typingUpdatedAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Spoofing message senderId denied
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_spoof").set({
      conversationId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "msg_spoof",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Fake!",
      messageType: "text",
      reactions: {},
      reactionByUid: {},
      readByUids: [BOB_UID],
      deliveredToUids: [BOB_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Pre-populating another user's readByUids on create denied
  await assertFails(
    alice.collection("conversations").doc(dmId).collection("messages").doc("msg_fake_read").set({
      conversationId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "msg_fake_read",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Fake read!",
      messageType: "text",
      reactions: {},
      reactionByUid: {},
      readByUids: [ALICE_UID, BOB_UID],
      deliveredToUids: [ALICE_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid typing subcollection write succeeds with serverTs(), backdated/future fails, spoofing fails
  await assertSucceeds(
    alice.collection("conversations").doc(dmId).collection("typing").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      avatarConfig: "v1:2,3,1,0,1,2,0,1,4,2",
      isTyping: true,
      updatedAt: serverTs(),
    })
  );
  await assertFails(
    alice.collection("conversations").doc(dmId).collection("typing").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      isTyping: true,
      updatedAt: pastDate(5000),
    })
  );
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("typing").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Fake Alice",
      isTyping: true,
      updatedAt: serverTs(),
    })
  );
  await assertFails(charlie.collection("conversations").doc(dmId).collection("typing").get());
  await assertSucceeds(
    alice.collection("conversations").doc(dmId).collection("typing").doc(ALICE_UID).delete()
  );
});

test("5. Strict self-only reactions, receipts, immutable receipt subcollection, and tie-breaker pagination query", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const { dmId, ts } = await seedDirectConversation(alice, bob);
  const msgRef = alice.collection("conversations").doc(dmId).collection("messages").doc("msg_1");

  await assertSucceeds(
    msgRef.set({
      conversationId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "msg_1",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Hello!",
      messageType: "text",
      reactions: {},
      reactionByUid: {},
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can add ONLY his own reactionByUid key
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1").update({
      [`reactionByUid.${BOB_UID}`]: "🔥",
      updatedAt: serverTs(),
    })
  );

  // Bob CANNOT modify Alice's reactionByUid key or overwrite legacy reactions map
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1").update({
      [`reactionByUid.${ALICE_UID}`]: "💀",
      updatedAt: serverTs(),
    })
  );
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1").update({
      reactions: { "❤️": [ALICE_UID] },
      updatedAt: serverTs(),
    })
  );

  // Bob CANNOT remove Alice from readByUids or add Charlie
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1").update({
      readByUids: [BOB_UID],
      updatedAt: serverTs(),
    })
  );
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1").update({
      readByUids: [ALICE_UID, CHARLIE_UID],
      updatedAt: serverTs(),
    })
  );

  // Bob CAN append himself to readByUids/deliveredToUids and create his own receipt doc
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveredToUids: [ALICE_UID, BOB_UID],
      updatedAt: serverTs(),
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1")
      .collection("receipts").doc(BOB_UID).set({
        userId: BOB_UID,
        deliveredAt: serverTs(),
        readAt: serverTs(),
        updatedAt: serverTs(),
      })
  );

  // Bob CANNOT tamper with Alice's receipt doc or mutate/delete his own immutable readAt
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1")
      .collection("receipts").doc(ALICE_UID).set({
        userId: ALICE_UID,
        deliveredAt: serverTs(),
        readAt: serverTs(),
        updatedAt: serverTs(),
      })
  );
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1")
      .collection("receipts").doc(BOB_UID).update({
        readAt: serverTs(),
        updatedAt: serverTs(),
      })
  );
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_1")
      .collection("receipts").doc(BOB_UID).delete()
  );

  // Deterministic tie-breaker pagination query (createdAt DESC + __name__ DESC)
  await assertSucceeds(
    alice.collection("conversations").doc(dmId).collection("messages")
      .orderBy("createdAt", "desc")
      .orderBy("__name__", "desc")
      .limit(40)
      .get()
  );
  await assertFails(
    charlie.collection("conversations").doc(dmId).collection("messages")
      .orderBy("createdAt", "desc")
      .orderBy("__name__", "desc")
      .limit(40)
      .get()
  );
});

test("6. View-once integrity: monotonic, receiver-only, and properly attributed", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const { dmId, ts } = await seedDirectConversation(alice, bob);
  const voRef = alice.collection("conversations").doc(dmId).collection("messages").doc("msg_vo");

  // Cannot create pre-opened view-once
  await assertFails(
    voRef.set({
      conversationId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "msg_vo",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Secret",
      messageType: "view_once",
      mediaItems: ["data:image/jpeg;base64,/9j/4AAQ"],
      reactions: {},
      reactionByUid: {},
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      viewOnceOpened: true,
      viewOnceOpenedBy: BOB_UID,
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    voRef.set({
      conversationId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "msg_vo",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Secret",
      messageType: "view_once",
      mediaItems: ["data:image/jpeg;base64,/9j/4AAQ"],
      reactions: {},
      reactionByUid: {},
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Sender Alice CANNOT mark her own view-once opened
  await assertFails(
    voRef.update({
      viewOnceOpened: true,
      viewOnceOpenedBy: ALICE_UID,
      updatedAt: serverTs(),
    })
  );

  // Bob CANNOT misattribute viewOnceOpenedBy to Alice
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_vo").update({
      viewOnceOpened: true,
      viewOnceOpenedBy: ALICE_UID,
      updatedAt: serverTs(),
    })
  );

  // Bob validly opens view-once with proper attribution
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_vo").update({
      viewOnceOpened: true,
      viewOnceOpenedBy: BOB_UID,
      readByUids: [ALICE_UID, BOB_UID],
      deliveredToUids: [ALICE_UID, BOB_UID],
      updatedAt: serverTs(),
    })
  );

  // View-once CANNOT be reverted back to unopened
  await assertFails(
    bob.collection("conversations").doc(dmId).collection("messages").doc("msg_vo").update({
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      updatedAt: serverTs(),
    })
  );
});

test("7. Removed group member loses read and update access to old messages", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    alice.collection("conversations").doc("grp_rm").set({
      type: "group",
      title: "Temp Group",
      avatarGradient: "olive",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      lastMessageText: "",
      lastMessageAt: ts,
      messageCount: 0,
      mediaCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("conversations").doc("grp_rm").collection("messages").doc("msg_old").set({
      conversationId: "grp_rm",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "msg_old",
      memberUids: [ALICE_UID, BOB_UID], // Historical denormalized list still has Bob
      body: "Old message",
      messageType: "text",
      reactions: {},
      reactionByUid: {},
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin Alice removes Bob
  await assertSucceeds(
    alice.collection("conversations").doc("grp_rm").update({
      memberUids: [ALICE_UID],
      updatedAt: serverTs(),
    })
  );

  // Removed Bob can NO LONGER read OR update msg_old
  await assertFails(
    bob.collection("conversations").doc("grp_rm").collection("messages").doc("msg_old").get()
  );
  await assertFails(
    bob.collection("conversations").doc("grp_rm").collection("messages").doc("msg_old").update({
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: serverTs(),
    })
  );
});

test("8. Multi-device presence_sessions & strict server-timestamp heartbeat enforcement", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  // Forged past or future heartbeat timestamp on profile creation denied
  await assertFails(
    alice.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_sec",
      displayName: "Alice",
      avatarGradient: "caramel",
      online: true,
      discoverable: true,
      lastHeartbeatAt: pastDate(1000),
      activeSessionId: "s_dev_a",
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_sec",
      displayName: "Alice",
      avatarGradient: "caramel",
      online: true,
      discoverable: true,
      lastHeartbeatAt: futureDate(60_000),
      activeSessionId: "s_dev_a",
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid creation starts offline (or uses serverTs)
  await assertSucceeds(
    alice.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_sec",
      displayName: "Alice",
      avatarGradient: "caramel",
      online: false,
      discoverable: true,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Device A writes valid presence session with serverTs()
  await assertSucceeds(
    alice.collection("public_profiles").doc(ALICE_UID)
      .collection("presence_sessions").doc("s_dev_a").set({
        sessionId: "s_dev_a",
        userId: ALICE_UID,
        active: true,
        platform: "android",
        lastHeartbeatAt: serverTs(),
        updatedAt: serverTs(),
      })
  );

  // Backdated presence session heartbeat denied
  await assertFails(
    alice.collection("public_profiles").doc(ALICE_UID)
      .collection("presence_sessions").doc("s_dev_b").set({
        sessionId: "s_dev_b",
        userId: ALICE_UID,
        active: true,
        platform: "android",
        lastHeartbeatAt: pastDate(2000),
        updatedAt: serverTs(),
      })
  );

  // Bob CANNOT read, modify, or delete Alice's presence session
  await assertFails(
    bob.collection("public_profiles").doc(ALICE_UID)
      .collection("presence_sessions").doc("s_dev_a").get()
  );
  await assertFails(
    bob.collection("public_profiles").doc(ALICE_UID)
      .collection("presence_sessions").doc("s_dev_a").delete()
  );

  // Valid heartbeat update with serverTs() succeeds; Alice can release own device session
  await assertSucceeds(
    alice.collection("public_profiles").doc(ALICE_UID).update({
      online: true,
      activeSessionId: "s_dev_a",
      lastHeartbeatAt: serverTs(),
      lastSeenAt: serverTs(),
      updatedAt: serverTs(),
    })
  );
  await assertSucceeds(
    alice.collection("public_profiles").doc(ALICE_UID)
      .collection("presence_sessions").doc("s_dev_a").delete()
  );
});

test("9. Games: participant isolation, monotonic revision enforcement, and outsider denial", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    alice.collection("games").doc("game_tug_1").set({
      gameType: "tug_of_war",
      status: "invited",
      hostUid: ALICE_UID,
      guestUid: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      hostName: "Alice",
      guestName: "Bob",
      currentTurnUid: ALICE_UID,
      winnerUid: "",
      round: 1,
      hostScore: 0,
      guestScore: 0,
      stateJson: "{\"hp\":\"0\",\"gp\":\"0\",\"st\":\"0\",\"w\":\"\"}",
      revision: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(unauth.collection("games").doc("game_tug_1").get());
  await assertFails(charlie.collection("games").doc("game_tug_1").get());
  await assertFails(
    charlie.collection("games").doc("game_tug_1").update({
      status: "active",
      revision: 1,
      updatedAt: serverTs(),
    })
  );

  // Monotonic revision increment succeeds
  await assertSucceeds(
    bob.collection("games").doc("game_tug_1").update({
      status: "active",
      guestScore: 3,
      revision: 1,
      stateJson: "{\"hp\":\"0\",\"gp\":\"3\",\"st\":\"0\",\"w\":\"\"}",
      updatedAt: serverTs(),
    })
  );

  // Stale / rolled-back revision is REJECTED
  await assertFails(
    alice.collection("games").doc("game_tug_1").update({
      hostScore: 2,
      revision: 1,
      updatedAt: serverTs(),
    })
  );

  // Immutable hostUid change rejected
  await assertFails(
    bob.collection("games").doc("game_tug_1").update({
      hostUid: BOB_UID,
      revision: 2,
      updatedAt: serverTs(),
    })
  );

  await assertSucceeds(alice.collection("games").doc("game_tug_1").delete());
});

test("10. Status updates: self-only viewedByUids append and audience isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    alice.collection("status_updates").doc("upd_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorGradient: "caramel",
      body: "Heading to Denpasar!",
      backgroundStyle: "mocha_dusk",
      audienceUids: [ALICE_UID, BOB_UID],
      viewedByUids: [ALICE_UID],
      createdAt: ts,
      expiresAt: futureDate(24 * 60 * 60 * 1000),
      updatedAt: ts,
    })
  );

  // Bob can append ONLY himself
  await assertSucceeds(
    bob.collection("status_updates").doc("upd_1").update({
      viewedByUids: [ALICE_UID, BOB_UID],
      updatedAt: serverTs(),
    })
  );

  // Bob CANNOT spoof Charlie or drop Alice
  await assertFails(
    bob.collection("status_updates").doc("upd_1").update({
      viewedByUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      updatedAt: serverTs(),
    })
  );
  await assertFails(charlie.collection("status_updates").doc("upd_1").get());
});

test("11. Message requests: strict creation, no self-accept, no unsorted duplicates, atomic batch accept", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const mrId = `mr_${ALICE_UID}_${BOB_UID}`; // alice < bob
  const dmId = `dm_${ALICE_UID}_${BOB_UID}`;
  const ts = pastDate(5000);

  // Creating a direct DM without an accepted request is DENIED
  await assertFails(
    alice.collection("conversations").doc(dmId).set({
      type: "direct",
      title: "Bob",
      description: "",
      avatarGradient: "slate",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessageText: "",
      lastMessageAt: ts,
      messageCount: 0,
      mediaCount: 0,
      pinnedMessageText: "",
      disappearingHours: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Client-created pre-accepted message request is DENIED
  await assertFails(
    alice.collection("message_requests").doc(mrId).set({
      requestId: mrId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderUsername: "alice",
      senderGradient: "caramel",
      receiverId: BOB_UID,
      receiverName: "Bob",
      receiverUsername: "bob",
      receiverGradient: "slate",
      participantUids: [ALICE_UID, BOB_UID],
      introMessage: "Hey Bob!",
      status: "accepted",
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Unsorted duplicate doc ID (bob before alice) is DENIED
  await assertFails(
    alice.collection("message_requests").doc(`mr_${BOB_UID}_${ALICE_UID}`).set({
      requestId: `mr_${BOB_UID}_${ALICE_UID}`,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderUsername: "alice",
      senderGradient: "caramel",
      receiverId: BOB_UID,
      receiverName: "Bob",
      receiverUsername: "bob",
      receiverGradient: "slate",
      participantUids: [ALICE_UID, BOB_UID],
      introMessage: "Duplicate!",
      status: "pending",
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Valid pending request from Alice -> Bob SUCCEEDS
  await assertSucceeds(
    alice.collection("message_requests").doc(mrId).set({
      requestId: mrId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderUsername: "alice",
      senderGradient: "caramel",
      receiverId: BOB_UID,
      receiverName: "Bob",
      receiverUsername: "bob",
      receiverGradient: "slate",
      participantUids: [ALICE_UID, BOB_UID],
      introMessage: "Hey Bob, want to connect?",
      status: "pending",
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Outsider Charlie CANNOT read; sender Alice CANNOT self-accept
  await assertFails(charlie.collection("message_requests").doc(mrId).get());
  await assertFails(
    alice.collection("message_requests").doc(mrId).update({
      status: "accepted",
      updatedAt: serverTs(),
    })
  );

  // Atomic WriteBatch: recipient Bob accepts request AND creates dm_* with requestId
  const batch = bob.batch();
  batch.update(bob.collection("message_requests").doc(mrId), {
    status: "accepted",
    updatedAt: serverTs(),
  });
  batch.set(bob.collection("conversations").doc(dmId), {
    type: "direct",
    title: "Alice",
    description: "",
    avatarGradient: "caramel",
    createdBy: BOB_UID,
    memberUids: [BOB_UID, ALICE_UID],
    adminUids: [BOB_UID],
    memberNames: { [BOB_UID]: "Bob", [ALICE_UID]: "Alice" },
    lastMessageText: "",
    lastMessageAt: serverTs(),
    messageCount: 0,
    mediaCount: 0,
    pinnedMessageText: "",
    disappearingHours: 0,
    requestId: mrId,
    createdAt: serverTs(),
    updatedAt: serverTs(),
  });
  await assertSucceeds(batch.commit());

  // Both participants can now exchange messages
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).collection("messages").doc("m_after_accept").set({
      conversationId: dmId,
      senderId: BOB_UID,
      senderName: "Bob",
      senderGradient: "slate",
      clientMessageId: "m_after_accept",
      memberUids: [BOB_UID, ALICE_UID],
      body: "Welcome!",
      messageType: "text",
      reactions: {},
      reactionByUid: {},
      readByUids: [BOB_UID],
      deliveredToUids: [BOB_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );
});

test("12. Message requests: block enforcement in both directions & decline cooldown tamper resistance", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const mrId = `mr_${ALICE_UID}_${BOB_UID}`;
  const ts = pastDate(5000);

  // Alice sends pending request to Bob
  await assertSucceeds(
    alice.collection("message_requests").doc(mrId).set({
      requestId: mrId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderUsername: "alice",
      senderGradient: "caramel",
      receiverId: BOB_UID,
      receiverName: "Bob",
      receiverUsername: "bob",
      receiverGradient: "slate",
      participantUids: [ALICE_UID, BOB_UID],
      introMessage: "Hi there!",
      status: "pending",
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Bob declines with 24h cooldown
  await assertSucceeds(
    bob.collection("message_requests").doc(mrId).update({
      status: "declined",
      cooldownUntil: futureDate(24 * 60 * 60 * 1000),
      updatedAt: serverTs(),
    })
  );

  // Alice CANNOT bypass cooldown via update OR delete
  await assertFails(
    alice.collection("message_requests").doc(mrId).update({
      status: "pending",
      introMessage: "Spam again",
      cooldownUntil: compatApp.firestore.FieldValue.delete(),
      updatedAt: serverTs(),
    })
  );
  await assertFails(alice.collection("message_requests").doc(mrId).delete());

  // Block test: Bob blocks Alice; Alice cannot send new request or direct message on existing DM
  await assertSucceeds(
    bob.collection("users").doc(BOB_UID).collection("blocked").doc(ALICE_UID).set({
      blockedUid: ALICE_UID,
      blockedName: "Alice",
      createdAt: ts,
    })
  );

  const mrAC = `mr_${ALICE_UID}_${CHARLIE_UID}`;
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertSucceeds(
    charlie.collection("users").doc(CHARLIE_UID).collection("blocked").doc(ALICE_UID).set({
      blockedUid: ALICE_UID,
      blockedName: "Alice",
      createdAt: ts,
    })
  );
  await assertFails(
    alice.collection("message_requests").doc(mrAC).set({
      requestId: mrAC,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderUsername: "alice",
      senderGradient: "caramel",
      receiverId: CHARLIE_UID,
      receiverName: "Charlie",
      receiverUsername: "charlie",
      receiverGradient: "olive",
      participantUids: [ALICE_UID, CHARLIE_UID],
      introMessage: "Blocked!",
      status: "pending",
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );

  // Existing grandfathered DM: blocked Alice CANNOT send new message
  const { dmId } = await seedDirectConversation(alice, bob);
  await assertFails(
    alice.collection("conversations").doc(dmId).collection("messages").doc("msg_blocked").set({
      conversationId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "msg_blocked",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Should be blocked",
      messageType: "text",
      reactions: {},
      reactionByUid: {},
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: serverTs(),
      updatedAt: serverTs(),
    })
  );
});

test("13. Grandfathered DM (no requestId) preserves full messaging, reading, and receipts", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const { dmId, ts } = await seedDirectConversation(alice, bob);

  await assertSucceeds(
    alice.collection("conversations").doc(dmId).collection("messages").doc("m_legacy").set({
      conversationId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderGradient: "caramel",
      clientMessageId: "m_legacy",
      memberUids: [ALICE_UID, BOB_UID],
      body: "Legacy chat still works!",
      messageType: "text",
      reactions: {},
      reactionByUid: {},
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      viewOnceOpened: false,
      viewOnceOpenedBy: "",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).collection("messages").doc("m_legacy").get()
  );
  await assertSucceeds(
    bob.collection("conversations").doc(dmId).collection("messages").doc("m_legacy").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveredToUids: [ALICE_UID, BOB_UID],
      updatedAt: serverTs(),
    })
  );
});

