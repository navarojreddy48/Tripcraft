const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_alice";
const COADMIN_UID = "coadmin_bob";
const MEMBER_UID = "member_charlie";
const OUTSIDER_UID = "outsider_dave";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

async function seedGroupWithMembers(groupId = "grp_kyoto", autoApprove = false) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate(10000);
    await db.collection("groups").doc(groupId).set({
      name: "Kyoto Trip",
      destination: "Kyoto, Japan",
      description: "Autumn trip",
      startDate: "2026-11-10",
      endDate: "2026-11-16",
      inviteCode: "KYOTO26",
      currency: "USD",
      adminUid: ADMIN_UID,
      autoApproveExpenses: autoApprove,
      memberUids: [ADMIN_UID, COADMIN_UID, MEMBER_UID],
      coAdminUids: [COADMIN_UID],
      totalExpenses: 0,
      pendingApprovalsCount: 0,
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated users cannot read or write any Travel Planner collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("groups").get());
  await assertFails(unauthDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(
    unauthDb.collection("groups").doc("grp_unauth").set({
      name: "Hack",
      destination: "Nowhere",
      description: "",
      startDate: "2026-01-01",
      endDate: "2026-01-02",
      inviteCode: "HACK01",
      currency: "USD",
      adminUid: ADMIN_UID,
      autoApproveExpenses: false,
      memberUids: [ADMIN_UID],
      coAdminUids: [],
      totalExpenses: 0,
      pendingApprovalsCount: 0,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile PII isolation and notification ownership", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      name: "Alice Admin",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost field ("shadow update")
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      name: "Alice",
      isSuperAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Outsider cannot read Alice's PII or list users
  await assertFails(outsiderDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(outsiderDb.collection("users").get());

  // User-scoped notifications
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).collection("notifications").doc("n1").set({
      type: "expense",
      title: "Expense Approved",
      message: "Dinner approved",
      groupId: "grp_kyoto",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(adminDb.collection("users").doc(ADMIN_UID).collection("notifications").get());
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).collection("notifications").doc("n1").update({
      read: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(outsiderDb.collection("users").doc(ADMIN_UID).collection("notifications").get());
});

test("Group creation, invite code lookup, join flow, member roles, and query filter enforcement", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    adminDb.collection("groups").doc("grp_tokyo").set({
      name: "Tokyo Spring",
      destination: "Tokyo",
      description: "Cherry blossoms",
      startDate: "2027-04-01",
      endDate: "2027-04-07",
      inviteCode: "TOKYO27",
      currency: "USD",
      adminUid: ADMIN_UID,
      autoApproveExpenses: false,
      memberUids: [ADMIN_UID],
      coAdminUids: [],
      totalExpenses: 0,
      pendingApprovalsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin creates their own member doc
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_tokyo").collection("members").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      name: "Alice Admin",
      email: "alice@example.com",
      role: "admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds, unfiltered fails
  await assertSucceeds(
    adminDb.collection("groups").where("memberUids", "array-contains", ADMIN_UID).get()
  );
  await assertFails(adminDb.collection("groups").get());

  // Invite code lookup works by exact ID, cannot be listed
  await assertSucceeds(
    adminDb.collection("inviteCodes").doc("TOKYO27").set({
      groupId: "grp_tokyo",
      adminUid: ADMIN_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(outsiderDb.collection("inviteCodes").doc("TOKYO27").get());
  await assertFails(outsiderDb.collection("inviteCodes").get());

  // Outsider joins group by appending self to memberUids
  await assertSucceeds(
    outsiderDb.collection("groups").doc("grp_tokyo").update({
      memberUids: [ADMIN_UID, OUTSIDER_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Newly joined user cannot self-assign admin role in members subcollection
  await assertFails(
    outsiderDb.collection("groups").doc("grp_tokyo").collection("members").doc(OUTSIDER_UID).set({
      userId: OUTSIDER_UID,
      name: "Dave",
      email: "dave@example.com",
      role: "admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Newly joined user creates member record as 'member'
  await assertSucceeds(
    outsiderDb.collection("groups").doc("grp_tokyo").collection("members").doc(OUTSIDER_UID).set({
      userId: OUTSIDER_UID,
      name: "Dave",
      email: "dave@example.com",
      role: "member",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Member cannot toggle autoApproveExpenses
  await assertFails(
    outsiderDb.collection("groups").doc("grp_tokyo").update({
      autoApproveExpenses: true,
      updatedAt: pastDate(500),
    })
  );

  // Admin promotes Dave to co-admin
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_tokyo").collection("members").doc(OUTSIDER_UID).update({
      role: "co-admin",
      updatedAt: pastDate(400),
    })
  );
});

test("Expense submission, Admin/Co-admin verification, terminal lock, and outsider block", async () => {
  await seedGroupWithMembers("grp_kyoto", false);
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  // Member cannot self-approve when autoApproveExpenses is false
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("expenses").doc("exp_bad").set({
      groupId: "grp_kyoto",
      groupName: "Kyoto Trip",
      description: "Sushi",
      amount: 50,
      category: "Food",
      paidById: MEMBER_UID,
      paidByName: "Charlie",
      splitBetween: [ADMIN_UID, MEMBER_UID],
      perPersonShare: 25,
      status: "approved",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Member submits pending expense
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_kyoto").collection("expenses").doc("exp_1").set({
      groupId: "grp_kyoto",
      groupName: "Kyoto Trip",
      description: "Sushi",
      amount: 50,
      category: "Food",
      paidById: MEMBER_UID,
      paidByName: "Charlie",
      splitBetween: [ADMIN_UID, MEMBER_UID],
      perPersonShare: 25,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Member cannot approve own expense
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("expenses").doc("exp_1").update({
      status: "approved",
      updatedAt: pastDate(1000),
    })
  );

  // Co-admin approves pending expense
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("expenses").doc("exp_1").update({
      status: "approved",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: once approved, cannot be flipped to rejected
  await assertFails(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("expenses").doc("exp_1").update({
      status: "rejected",
      updatedAt: pastDate(500),
    })
  );

  // Outsider cannot get or list group expenses; group member can
  await assertFails(outsiderDb.collection("groups").doc("grp_kyoto").collection("expenses").get());
  await assertFails(outsiderDb.collection("groups").doc("grp_kyoto").collection("expenses").doc("exp_1").get());
  await assertSucceeds(memberDb.collection("groups").doc("grp_kyoto").collection("expenses").get());
});

test("Itinerary and Movement operations restricted to Admin and Co-admin", async () => {
  await seedGroupWithMembers("grp_kyoto");
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const now = pastDate();

  // Member blocked from adding itinerary meal
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("itinerary").doc("it_1").set({
      dayNumber: 1,
      title: "Breakfast / Tiffin",
      description: "Flexible morning meal",
      location: "Kyoto Station",
      startTime: "08:30 AM",
      durationMinutes: 45,
      type: "breakfast",
      status: "planned",
      order: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Co-admin allowed to add flexible meal
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("itinerary").doc("it_1").set({
      dayNumber: 1,
      title: "Breakfast / Tiffin",
      description: "Flexible morning meal",
      location: "Kyoto Station",
      startTime: "08:30 AM",
      durationMinutes: 45,
      type: "breakfast",
      status: "planned",
      order: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Co-admin starts and ends movement (terminal lock after completion)
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_1").set({
      groupId: "grp_kyoto",
      origin: "Hotel",
      destination: "Arashiyama",
      status: "ongoing",
      startedByUid: COADMIN_UID,
      startedByName: "Bob",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_1").update({
      status: "completed",
      endedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_1").update({
      status: "ongoing",
      updatedAt: pastDate(500),
    })
  );

  // Co-admin starts an itinerary-linked movement with coordinates & route estimates
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_linked").set({
      groupId: "grp_kyoto",
      origin: "Hyderabad Airport",
      destination: "Charminar",
      status: "ongoing",
      startedByUid: COADMIN_UID,
      startedByName: "Bob",
      originItineraryItemId: "it_origin",
      destinationItineraryItemId: "it_dest",
      itineraryDay: 1,
      destinationTitle: "Charminar",
      destinationPlannedTime: "04:00 PM",
      estimatedDistanceKm: 22.4,
      estimatedDurationMinutes: 45,
      originLatitude: 17.2403,
      originLongitude: 78.4294,
      destinationLatitude: 17.3616,
      destinationLongitude: 78.4747,
      notes: "Taking airport shuttle",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject identical origin and destination itinerary item IDs
  await assertFails(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_same_stop").set({
      groupId: "grp_kyoto",
      origin: "Charminar",
      destination: "Charminar",
      status: "ongoing",
      startedByUid: COADMIN_UID,
      startedByName: "Bob",
      originItineraryItemId: "it_dest",
      destinationItineraryItemId: "it_dest",
      itineraryDay: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject out-of-range coordinates on movement
  await assertFails(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_bad_coords").set({
      groupId: "grp_kyoto",
      origin: "Airport",
      destination: "Charminar",
      status: "ongoing",
      startedByUid: COADMIN_UID,
      startedByName: "Bob",
      destinationLatitude: 120.0,
      destinationLongitude: 78.4747,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular member cannot start movement even with valid itinerary fields
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_member_blocked").set({
      groupId: "grp_kyoto",
      origin: "Airport",
      destination: "Charminar",
      status: "ongoing",
      startedByUid: MEMBER_UID,
      startedByName: "Charlie",
      originItineraryItemId: "it_origin",
      destinationItineraryItemId: "it_dest",
      itineraryDay: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular member can view the itinerary-linked movement
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_kyoto").collection("movements").doc("mv_linked").get()
  );
});

test("Settlement confirmation terminal lock and future timestamp rejection", async () => {
  await seedGroupWithMembers("grp_kyoto");
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = pastDate();

  // Future timestamp rejected
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("settlements").doc("set_future").set({
      groupId: "grp_kyoto",
      fromUserId: MEMBER_UID,
      fromUserName: "Charlie",
      toUserId: ADMIN_UID,
      toUserName: "Alice",
      amount: 25,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    memberDb.collection("groups").doc("grp_kyoto").collection("settlements").doc("set_1").set({
      groupId: "grp_kyoto",
      fromUserId: MEMBER_UID,
      fromUserName: "Charlie",
      toUserId: ADMIN_UID,
      toUserName: "Alice",
      amount: 25,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Payer (member) cannot confirm own payment to Admin
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("settlements").doc("set_1").update({
      status: "completed",
      confirmedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Recipient (Admin) confirms once
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_kyoto").collection("settlements").doc("set_1").update({
      status: "completed",
      confirmedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Second confirmation blocked (terminal lock)
  await assertFails(
    adminDb.collection("groups").doc("grp_kyoto").collection("settlements").doc("set_1").update({
      status: "completed",
      confirmedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Chat messages, Voting Polls, and Activity Timeline security invariants", async () => {
  await seedGroupWithMembers("grp_kyoto");
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  // Chat: member sends message, cannot impersonate another sender, messages are immutable
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_kyoto").collection("messages").doc("msg_1").set({
      groupId: "grp_kyoto",
      senderId: MEMBER_UID,
      senderName: "Charlie",
      content: "Ready for breakfast!",
      createdAt: now,
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("messages").doc("msg_spoof").set({
      groupId: "grp_kyoto",
      senderId: ADMIN_UID,
      senderName: "Alice",
      content: "Spoofed",
      createdAt: now,
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("messages").doc("msg_1").update({
      content: "Edited",
    })
  );
  await assertFails(outsiderDb.collection("groups").doc("grp_kyoto").collection("messages").get());

  // Polls: member creates poll, casts vote, leader closes poll, closed poll cannot accept votes
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").set({
      groupId: "grp_kyoto",
      question: "Dinner spot?",
      status: "open",
      allowMultiple: false,
      createdByUid: MEMBER_UID,
      createdByName: "Charlie",
      options: [
        { id: "opt_1", text: "Ramen", voterUids: [] },
        { id: "opt_2", text: "Sushi", voterUids: [] },
      ],
      voterUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").update({
      options: [
        { id: "opt_1", text: "Ramen", voterUids: [COADMIN_UID] },
        { id: "opt_2", text: "Sushi", voterUids: [] },
      ],
      voterUids: [COADMIN_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").update({
      status: "closed",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").update({
      options: [
        { id: "opt_1", text: "Ramen", voterUids: [COADMIN_UID, MEMBER_UID] },
        { id: "opt_2", text: "Sushi", voterUids: [] },
      ],
      voterUids: [COADMIN_UID, MEMBER_UID],
      updatedAt: pastDate(400),
    })
  );

  // Activity timeline: append-only, cannot edit or delete
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_kyoto").collection("activities").doc("act_1").set({
      groupId: "grp_kyoto",
      groupName: "Kyoto Trip",
      type: "poll",
      userId: MEMBER_UID,
      userName: "Charlie",
      description: "Created poll: Dinner spot?",
      createdAt: now,
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("activities").doc("act_1").delete()
  );
});

test("Trip Budget permissions: Admin manages budget, member only appends threshold dedup keys", async () => {
  await seedGroupWithMembers("grp_goa");
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  const budgetRef = (db) => db.collection("groups").doc("grp_goa").collection("budgets").doc("summary");

  // Member cannot create budget
  await assertFails(
    budgetRef(memberDb).set({
      groupId: "grp_goa",
      totalBudget: 50000,
      currency: "INR",
      memberLimits: {},
      notifiedThresholds: [],
      updatedByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin creates INR budget with member limits
  await assertSucceeds(
    budgetRef(adminDb).set({
      groupId: "grp_goa",
      totalBudget: 125000,
      currency: "INR",
      memberLimits: { [MEMBER_UID]: 35000 },
      notifiedThresholds: [],
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Member can read budget and append notified threshold dedup key, cannot modify totalBudget
  await assertSucceeds(budgetRef(memberDb).get());
  await assertFails(outsiderDb.collection("groups").doc("grp_goa").collection("budgets").doc("summary").get());
  await assertFails(
    budgetRef(memberDb).update({
      totalBudget: 999999,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    budgetRef(memberDb).update({
      notifiedThresholds: ["75"],
      updatedAt: pastDate(1000),
    })
  );
});

test("Expense Receipts & Comments security invariants", async () => {
  await seedGroupWithMembers("grp_goa");
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  // Member creates pending expense with INR and receipt reference
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_goa").collection("expenses").doc("exp_r1").set({
      groupId: "grp_goa",
      groupName: "Goa Trip",
      description: "Beach Shack Dinner",
      amount: 4500,
      currency: "INR",
      category: "Food",
      paidById: MEMBER_UID,
      paidByName: "Charlie",
      splitBetween: [ADMIN_UID, COADMIN_UID, MEMBER_UID],
      perPersonShare: 1500,
      status: "pending",
      receiptId: "rcpt_1",
      receiptFileName: "bill.jpg",
      receiptMimeType: "image/jpeg",
      receiptSizeBytes: 12000,
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject unsupported receipt mime type
  await assertFails(
    memberDb.collection("groups").doc("grp_goa").collection("receipts").doc("rcpt_bad").set({
      groupId: "grp_goa",
      expenseId: "exp_r1",
      fileName: "malware.exe",
      mimeType: "application/octet-stream",
      sizeBytes: 1000,
      dataBase64: "AAAA",
      uploadedByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Upload valid receipt, outsider cannot read it
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_goa").collection("receipts").doc("rcpt_1").set({
      groupId: "grp_goa",
      expenseId: "exp_r1",
      fileName: "bill.jpg",
      mimeType: "image/jpeg",
      sizeBytes: 12000,
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(coAdminDb.collection("groups").doc("grp_goa").collection("receipts").doc("rcpt_1").get());
  await assertFails(outsiderDb.collection("groups").doc("grp_goa").collection("receipts").doc("rcpt_1").get());

  // Expense comments: member comments, edits own, co-admin cannot delete member's comment, Admin can delete
  const commentPath = (db) =>
    db.collection("groups").doc("grp_goa").collection("expenses").doc("exp_r1").collection("comments").doc("c_1");

  await assertSucceeds(
    commentPath(memberDb).set({
      groupId: "grp_goa",
      expenseId: "exp_r1",
      senderId: MEMBER_UID,
      senderName: "Charlie",
      text: "Includes GST and service charge",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    commentPath(memberDb).update({
      text: "Includes 5% GST",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(commentPath(coAdminDb).delete());
  await assertSucceeds(commentPath(adminDb).delete());
});

test("Announcements, Tasks, Emergency Contacts, Itinerary Coordinates, & Poll Deadlines", async () => {
  await seedGroupWithMembers("grp_goa");
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  // Announcements: member cannot create, co-admin creates & pins, member marks read
  const annRef = (db) => db.collection("groups").doc("grp_goa").collection("announcements").doc("ann_1");
  await assertFails(
    annRef(memberDb).set({
      groupId: "grp_goa",
      title: "Fake Alert",
      description: "Nope",
      priority: "urgent",
      pinned: true,
      createdByUid: MEMBER_UID,
      createdByName: "Charlie",
      readByUids: [MEMBER_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    annRef(coAdminDb).set({
      groupId: "grp_goa",
      title: "Flight Boarding Gate Changed",
      description: "Meet at Gate 14B by 6:00 AM",
      priority: "urgent",
      pinned: true,
      createdByUid: COADMIN_UID,
      createdByName: "Bob",
      readByUids: [COADMIN_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    annRef(memberDb).update({
      readByUids: [COADMIN_UID, MEMBER_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    annRef(memberDb).update({
      title: "Hijacked",
      updatedAt: pastDate(900),
    })
  );

  // Tasks: co-admin assigns to member; member updates status only; member cannot create or delete
  const taskRef = (db) => db.collection("groups").doc("grp_goa").collection("tasks").doc("task_1");
  await assertFails(
    taskRef(memberDb).set({
      groupId: "grp_goa",
      title: "Book cabs",
      description: "Airport pickup",
      assignedToUid: MEMBER_UID,
      assignedToName: "Charlie",
      createdByUid: MEMBER_UID,
      createdByName: "Charlie",
      dueDate: "2026-12-20",
      priority: "high",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    taskRef(coAdminDb).set({
      groupId: "grp_goa",
      title: "Book cabs",
      description: "Airport pickup",
      assignedToUid: MEMBER_UID,
      assignedToName: "Charlie",
      createdByUid: COADMIN_UID,
      createdByName: "Bob",
      dueDate: "2026-12-20",
      priority: "high",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    taskRef(memberDb).update({
      status: "completed",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(taskRef(memberDb).delete());

  // Emergency Contacts: Admin only write, all group members read, co-admin & outsider blocked from writing
  const emRef = (db) => db.collection("groups").doc("grp_goa").collection("emergencyContacts").doc("em_1");
  await assertFails(
    emRef(coAdminDb).set({
      groupId: "grp_goa",
      name: "Dr. Rao",
      relationship: "Local Hospital",
      phoneNumber: "+919876543210",
      description: "24x7 clinic",
      isPrimary: true,
      createdByUid: COADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    emRef(adminDb).set({
      groupId: "grp_goa",
      name: "Goa Police Helpline",
      relationship: "Emergency Services",
      phoneNumber: "112",
      description: "National Emergency Number",
      isPrimary: true,
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(emRef(memberDb).get());
  await assertFails(emRef(outsiderDb).get());

  // Itinerary with map coordinates
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_goa").collection("itinerary").doc("it_map").set({
      dayNumber: 1,
      title: "Baga Beach",
      description: "Sunset point",
      location: "North Goa",
      startTime: "05:00 PM",
      durationMinutes: 90,
      type: "place",
      status: "planned",
      order: 1,
      latitude: 15.5553,
      longitude: 73.7517,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Poll with expired deadline: voting blocked, member auto-close allowed
  const pollRef = (db) => db.collection("groups").doc("grp_goa").collection("polls").doc("poll_exp");
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_goa").collection("polls").doc("poll_exp").set({
      groupId: "grp_goa",
      question: "Scooter or SUV?",
      status: "open",
      allowMultiple: false,
      closesAtMillis: Date.now() - 60000,
      resultsVisibility: "after_vote",
      createdByUid: ADMIN_UID,
      createdByName: "Alice",
      options: [
        { id: "opt_1", text: "Scooters", voterUids: [] },
        { id: "opt_2", text: "SUV", voterUids: [] },
      ],
      voterUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    pollRef(memberDb).update({
      options: [
        { id: "opt_1", text: "Scooters", voterUids: [MEMBER_UID] },
        { id: "opt_2", text: "SUV", voterUids: [] },
      ],
      voterUids: [MEMBER_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    pollRef(memberDb).update({
      status: "closed",
      updatedAt: pastDate(1000),
    })
  );

  // Admin marks trip completed without deleting data
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_goa").update({
      status: "completed",
      completedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

