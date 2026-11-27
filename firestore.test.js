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
const ADMIN_UID = "admin_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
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

async function seedUser(uid, displayName = "Alice Dev") {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(uid).set({
      userId: uid,
      displayName,
      planSlug: "free",
      accountStatus: "active",
      profileCompleted: true,
      createdAt: pastTime(20000),
      updatedAt: pastTime(10000),
    });
  });
}

async function seedAdmin(uid) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(uid).set({ role: "super_admin" });
  });
}

test("Unauthenticated requests are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("bots").get());
  await assertFails(unauth.collection("support_tickets").get());
  await assertFails(unauth.collection("announcements").get());
});

test("User profile creation, update, anti-privilege-escalation, and cross-user isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(10000);

  // Valid create matching Kotlin payload (no @DocumentId `id` field)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Dev",
      email: "alice@example.com",
      planSlug: "free",
      accountStatus: "active",
      profileCompleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost field / privilege escalation / wrong initial plan
  await assertFails(
    bob.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      planSlug: "premium",
      accountStatus: "active",
      profileCompleted: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bob.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      planSlug: "free",
      accountStatus: "active",
      profileCompleted: true,
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Updated",
      telegramHandle: "@alice_botdev",
      profileCompleted: true,
      updatedAt: pastTime(1000),
    })
  );

  // Reject immutable createdAt mutation and cross-user read
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
});

test("User bots subcollection: valid create, update, list, and cross-user denial", async () => {
  await seedUser(ALICE_UID);
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(15000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("bots").doc("bot_1").set({
      userId: ALICE_UID,
      name: "NotifyBot",
      runtime: "javascript",
      executionMode: "local_android",
      entryFile: "bot.js",
      fileName: "bot.js",
      fileExtension: ".js",
      fileSizeBytes: 128,
      sha256Checksum: "abc123",
      scriptContent: "console.log('hi');",
      dependencies: ["telegraf"],
      envVars: { BOT_ENV: "prod" },
      status: "validated",
      autoRestart: true,
      monitoringPaused: false,
      cpuPercent: 0,
      ramMb: 0,
      uptimeSeconds: 0,
      restartCount: 0,
      version: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Subcollection list succeeds for owner (including empty or populated)
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("bots").get());

  // Partial update succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("bots").doc("bot_1").update({
      status: "running",
      cpuPercent: 12.5,
      ramMb: 42.1,
      uptimeSeconds: 120,
      updatedAt: pastTime(1000),
    })
  );

  // Bob cannot list, read, or mutate Alice's bots
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("bots").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("bots").doc("bot_1").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("bots").doc("bot_1").update({
      status: "stopped",
      updatedAt: pastTime(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("bots").doc("bot_future").set({
      userId: ALICE_UID,
      name: "FutureBot",
      runtime: "python",
      executionMode: "cloud_sync",
      entryFile: "main.py",
      fileName: "main.py",
      fileExtension: ".py",
      fileSizeBytes: 64,
      sha256Checksum: "def",
      dependencies: [],
      envVars: {},
      status: "validated",
      autoRestart: true,
      monitoringPaused: false,
      cpuPercent: 0,
      ramMb: 0,
      uptimeSeconds: 0,
      restartCount: 0,
      version: 1,
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Bot logs and notifications: owner scoped queries and writes", async () => {
  await seedUser(ALICE_UID);
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("bot_logs").doc("log_1").set({
      userId: ALICE_UID,
      botId: "bot_1",
      botName: "NotifyBot",
      stream: "stdout",
      severity: "INFO",
      message: "Connected to Telegram API",
      createdAt: pastTime(1000),
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("bot_logs").where("botId", "==", "bot_1").get()
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("bot_logs").get());

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "Bot Started",
      body: "NotifyBot is active",
      severity: "info",
      unread: true,
      createdAt: pastTime(1000),
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({
      unread: false,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("notifications").get());
});

test("Support tickets & messages: filtered owner queries succeed, unfiltered fails, admin can reply", async () => {
  await seedAdmin(ADMIN_UID);
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const admin = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const created = pastTime(8000);

  await assertSucceeds(
    alice.collection("support_tickets").doc("ticket_1").set({
      userId: ALICE_UID,
      userName: "Alice",
      subject: "Bot runtime question",
      status: "open",
      unreadByUser: false,
      unreadByAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    alice.collection("support_tickets").doc("ticket_1").collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      senderRole: "user",
      body: "How do I set webhook env vars?",
      createdAt: pastTime(4000),
    })
  );

  // Filtered query matching Kotlin repo succeeds
  await assertSucceeds(alice.collection("support_tickets").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(
    alice.collection("support_tickets").doc("ticket_1").collection("messages").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered query or Bob reading Alice's ticket fails
  await assertFails(alice.collection("support_tickets").get());
  await assertFails(bob.collection("support_tickets").doc("ticket_1").get());
  await assertFails(bob.collection("support_tickets").doc("ticket_1").collection("messages").where("userId", "==", ALICE_UID).get());

  // Admin can reply and update status
  await assertSucceeds(
    admin.collection("support_tickets").doc("ticket_1").collection("messages").doc("msg_2").set({
      userId: ALICE_UID,
      senderRole: "admin",
      body: "Add them inside Bot Configuration -> Environment Variables.",
      createdAt: pastTime(1000),
    })
  );
  await assertSucceeds(
    admin.collection("support_tickets").doc("ticket_1").update({
      status: "answered",
      unreadByUser: true,
      unreadByAdmin: false,
      updatedAt: pastTime(1000),
    })
  );
});

test("Announcements: signed-in users can read, only verified admin can write", async () => {
  await seedAdmin(ADMIN_UID);
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admin = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const spoofedEmail = testEnv.authenticatedContext("spoof_uid", {
    email: "p.dileepvashist3686@gmail.com",
    email_verified: false,
  }).firestore();

  // Spoofed unverified email rejected
  await assertFails(
    spoofedEmail.collection("announcements").doc("ann_1").set({
      title: "Fake Notice",
      body: "Spoof",
      severity: "info",
      createdAt: pastTime(1000),
    })
  );

  // Non-admin write rejected
  await assertFails(
    alice.collection("announcements").doc("ann_1").set({
      title: "User Notice",
      body: "No",
      severity: "info",
      createdAt: pastTime(1000),
    })
  );

  // Admin write succeeds, Alice read succeeds
  await assertSucceeds(
    admin.collection("announcements").doc("ann_1").set({
      title: "Rhino Engine 1.7.15",
      body: "On-device JS bots now support ES6.",
      severity: "info",
      createdAt: pastTime(1000),
    })
  );
  await assertSucceeds(alice.collection("announcements").get());
});
