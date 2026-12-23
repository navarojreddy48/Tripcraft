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

  const batch = adminDb.batch();
  batch.set(adminDb.collection("groups").doc("grp_tokyo"), {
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
  });
  batch.set(adminDb.collection("inviteCodes").doc("TOKYO27"), {
    groupId: "grp_tokyo",
    adminUid: ADMIN_UID,
    createdAt: now,
  });
  batch.set(adminDb.collection("groups").doc("grp_tokyo").collection("members").doc(ADMIN_UID), {
    userId: ADMIN_UID,
    name: "Alice Admin",
    email: "alice@example.com",
    role: "admin",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Outsider cannot hijack an inviteCode for Alice's group
  await assertFails(
    outsiderDb.collection("inviteCodes").doc("FAKE999").set({
      groupId: "grp_tokyo",
      adminUid: OUTSIDER_UID,
      createdAt: now,
    })
  );

  // Admin cannot create an inviteCode that does not match the group's inviteCode
  await assertFails(
    adminDb.collection("inviteCodes").doc("MISMATCH").set({
      groupId: "grp_tokyo",
      adminUid: ADMIN_UID,
      createdAt: now,
    })
  );

  // Filtered query succeeds, unfiltered fails
  await assertSucceeds(
    adminDb.collection("groups").where("memberUids", "array-contains", ADMIN_UID).get()
  );
  await assertFails(adminDb.collection("groups").get());

  // Invite code lookup works by exact ID, cannot be listed
  await assertSucceeds(outsiderDb.collection("inviteCodes").doc("TOKYO27").get());
  await assertFails(outsiderDb.collection("inviteCodes").get());

  // Joining without member doc (no joinCode) fails
  await assertFails(
    outsiderDb.collection("groups").doc("grp_tokyo").update({
      memberUids: [ADMIN_UID, OUTSIDER_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Joining via batch with wrong joinCode fails
  const wrongJoinBatch = outsiderDb.batch();
  wrongJoinBatch.update(outsiderDb.collection("groups").doc("grp_tokyo"), {
    memberUids: [ADMIN_UID, OUTSIDER_UID],
    updatedAt: pastDate(1000),
  });
  wrongJoinBatch.set(outsiderDb.collection("groups").doc("grp_tokyo").collection("members").doc(OUTSIDER_UID), {
    userId: OUTSIDER_UID,
    name: "Dave",
    email: "dave@example.com",
    joinCode: "WRONG12",
    role: "member",
    createdAt: now,
    updatedAt: now,
  });
  await assertFails(wrongJoinBatch.commit());

  // Joining with extra unauthorized field fails
  const extraFieldBatch = outsiderDb.batch();
  extraFieldBatch.update(outsiderDb.collection("groups").doc("grp_tokyo"), {
    memberUids: [ADMIN_UID, OUTSIDER_UID],
    autoApproveExpenses: true,
    updatedAt: pastDate(1000),
  });
  extraFieldBatch.set(outsiderDb.collection("groups").doc("grp_tokyo").collection("members").doc(OUTSIDER_UID), {
    userId: OUTSIDER_UID,
    name: "Dave",
    email: "dave@example.com",
    joinCode: "TOKYO27",
    role: "member",
    createdAt: now,
    updatedAt: now,
  });
  await assertFails(extraFieldBatch.commit());

  // Joining via batch attempting to self-assign admin role fails
  const badRoleBatch = outsiderDb.batch();
  badRoleBatch.update(outsiderDb.collection("groups").doc("grp_tokyo"), {
    memberUids: [ADMIN_UID, OUTSIDER_UID],
    updatedAt: pastDate(1000),
  });
  badRoleBatch.set(outsiderDb.collection("groups").doc("grp_tokyo").collection("members").doc(OUTSIDER_UID), {
    userId: OUTSIDER_UID,
    name: "Dave",
    email: "dave@example.com",
    joinCode: "TOKYO27",
    role: "admin",
    createdAt: now,
    updatedAt: now,
  });
  await assertFails(badRoleBatch.commit());

  // Outsider joins group and creates 'member' doc with matching joinCode in ONE batch
  const joinBatch = outsiderDb.batch();
  joinBatch.update(outsiderDb.collection("groups").doc("grp_tokyo"), {
    memberUids: [ADMIN_UID, OUTSIDER_UID],
    updatedAt: pastDate(1000),
  });
  joinBatch.set(outsiderDb.collection("groups").doc("grp_tokyo").collection("members").doc(OUTSIDER_UID), {
    userId: OUTSIDER_UID,
    name: "Dave",
    email: "dave@example.com",
    joinCode: "TOKYO27",
    role: "member",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(joinBatch.commit());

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

test("Invite code reset, member removal rotation, and removed member blocked from rejoining", async () => {
  await seedGroupWithMembers("grp_rotate");
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate(10000);
    await db.collection("inviteCodes").doc("KYOTO26").set({
      groupId: "grp_rotate",
      adminUid: ADMIN_UID,
      createdAt: now,
    });
    await db.collection("groups").doc("grp_rotate").collection("members").doc(COADMIN_UID).set({
      userId: COADMIN_UID,
      name: "Bob CoAdmin",
      email: "bob@example.com",
      role: "co-admin",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("groups").doc("grp_rotate").collection("members").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      name: "Charlie Member",
      email: "charlie@example.com",
      role: "member",
      createdAt: now,
      updatedAt: now,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const now = pastDate();

  // Co-admin and member cannot change inviteCode
  await assertFails(
    coAdminDb.collection("groups").doc("grp_rotate").update({
      inviteCode: "BOBCODE",
      updatedAt: now,
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_rotate").update({
      inviteCode: "CHCODE1",
      updatedAt: now,
    })
  );

  // Admin resets invite code in one batch
  const resetBatch = adminDb.batch();
  resetBatch.update(adminDb.collection("groups").doc("grp_rotate"), {
    inviteCode: "RESET01",
    updatedAt: now,
  });
  resetBatch.delete(adminDb.collection("inviteCodes").doc("KYOTO26"));
  resetBatch.set(adminDb.collection("inviteCodes").doc("RESET01"), {
    groupId: "grp_rotate",
    adminUid: ADMIN_UID,
    createdAt: now,
  });
  await assertSucceeds(resetBatch.commit());

  // Co-admin cannot remove a member and rotate code
  const badRemoveBatch = coAdminDb.batch();
  badRemoveBatch.delete(coAdminDb.collection("groups").doc("grp_rotate").collection("members").doc(MEMBER_UID));
  badRemoveBatch.update(coAdminDb.collection("groups").doc("grp_rotate"), {
    memberUids: [ADMIN_UID, COADMIN_UID],
    coAdminUids: [COADMIN_UID],
    inviteCode: "BADROT1",
    updatedAt: pastDate(500),
  });
  await assertFails(badRemoveBatch.commit());

  // Admin removes Bob (co-admin) and rotates invite code atomically in one batch
  const removeBatch = adminDb.batch();
  removeBatch.delete(adminDb.collection("groups").doc("grp_rotate").collection("members").doc(COADMIN_UID));
  removeBatch.update(adminDb.collection("groups").doc("grp_rotate"), {
    memberUids: [ADMIN_UID, MEMBER_UID],
    coAdminUids: [],
    inviteCode: "AFTER22",
    updatedAt: pastDate(400),
  });
  removeBatch.delete(adminDb.collection("inviteCodes").doc("RESET01"));
  removeBatch.set(adminDb.collection("inviteCodes").doc("AFTER22"), {
    groupId: "grp_rotate",
    adminUid: ADMIN_UID,
    createdAt: pastDate(400),
  });
  await assertSucceeds(removeBatch.commit());

  // Another user (outsider Dave) joins successfully using the new rotated code (AFTER22)
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const daveJoinBatch = outsiderDb.batch();
  daveJoinBatch.update(outsiderDb.collection("groups").doc("grp_rotate"), {
    memberUids: [ADMIN_UID, MEMBER_UID, OUTSIDER_UID],
    updatedAt: pastDate(300),
  });
  daveJoinBatch.set(outsiderDb.collection("groups").doc("grp_rotate").collection("members").doc(OUTSIDER_UID), {
    userId: OUTSIDER_UID,
    name: "Dave New",
    email: "dave@example.com",
    joinCode: "AFTER22",
    role: "member",
    createdAt: pastDate(300),
    updatedAt: pastDate(300),
  });
  await assertSucceeds(daveJoinBatch.commit());

  // Removed member cannot rejoin with NO code (group update only)
  await assertFails(
    coAdminDb.collection("groups").doc("grp_rotate").update({
      memberUids: [ADMIN_UID, MEMBER_UID, OUTSIDER_UID, COADMIN_UID],
      updatedAt: pastDate(200),
    })
  );

  // Removed member cannot rejoin with NO joinCode on member doc
  const noCodeBatch = coAdminDb.batch();
  noCodeBatch.update(coAdminDb.collection("groups").doc("grp_rotate"), {
    memberUids: [ADMIN_UID, MEMBER_UID, OUTSIDER_UID, COADMIN_UID],
    updatedAt: pastDate(200),
  });
  noCodeBatch.set(coAdminDb.collection("groups").doc("grp_rotate").collection("members").doc(COADMIN_UID), {
    userId: COADMIN_UID,
    name: "Bob CoAdmin",
    email: "bob@example.com",
    role: "member",
    createdAt: pastDate(200),
    updatedAt: pastDate(200),
  });
  await assertFails(noCodeBatch.commit());

  // Removed member cannot rejoin using the old code (RESET01) or original code (KYOTO26)
  const oldResetBatch = coAdminDb.batch();
  oldResetBatch.update(coAdminDb.collection("groups").doc("grp_rotate"), {
    memberUids: [ADMIN_UID, MEMBER_UID, OUTSIDER_UID, COADMIN_UID],
    updatedAt: pastDate(200),
  });
  oldResetBatch.set(coAdminDb.collection("groups").doc("grp_rotate").collection("members").doc(COADMIN_UID), {
    userId: COADMIN_UID,
    name: "Bob CoAdmin",
    email: "bob@example.com",
    joinCode: "RESET01",
    role: "member",
    createdAt: pastDate(200),
    updatedAt: pastDate(200),
  });
  await assertFails(oldResetBatch.commit());

  const originalCodeBatch = coAdminDb.batch();
  originalCodeBatch.update(coAdminDb.collection("groups").doc("grp_rotate"), {
    memberUids: [ADMIN_UID, MEMBER_UID, OUTSIDER_UID, COADMIN_UID],
    updatedAt: pastDate(200),
  });
  originalCodeBatch.set(coAdminDb.collection("groups").doc("grp_rotate").collection("members").doc(COADMIN_UID), {
    userId: COADMIN_UID,
    name: "Bob CoAdmin",
    email: "bob@example.com",
    joinCode: "KYOTO26",
    role: "member",
    createdAt: pastDate(200),
    updatedAt: pastDate(200),
  });
  await assertFails(originalCodeBatch.commit());
});

test("Group totalExpenses/pendingApprovalsCount cannot be edited by members or admin", async () => {
  await seedGroupWithMembers("grp_counters");
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();

  await assertFails(
    memberDb.collection("groups").doc("grp_counters").update({
      totalExpenses: 99999,
      pendingApprovalsCount: 5,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    adminDb.collection("groups").doc("grp_counters").update({
      totalExpenses: 100,
      updatedAt: pastDate(1000),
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

test("Leader self-approval blocked when multiple leaders exist, allowed when sole leader", async () => {
  await seedGroupWithMembers("grp_multi_lead", false);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate(10000);
    await db.collection("groups").doc("grp_solo_lead").set({
      name: "Solo Leader Trip",
      destination: "Goa",
      description: "",
      startDate: "2026-12-01",
      endDate: "2026-12-05",
      inviteCode: "SOLO01",
      currency: "INR",
      adminUid: ADMIN_UID,
      autoApproveExpenses: false,
      memberUids: [ADMIN_UID, MEMBER_UID],
      coAdminUids: [],
      totalExpenses: 0,
      pendingApprovalsCount: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const now = pastDate();

  // Co-admin creates own expense -> cannot self-approve, Admin can approve
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_multi_lead").collection("expenses").doc("exp_bob").set({
      groupId: "grp_multi_lead",
      groupName: "Kyoto Trip",
      description: "Bob Ramen",
      amount: 500,
      currency: "INR",
      category: "Food",
      paidById: COADMIN_UID,
      paidByName: "Bob",
      splitBetween: [ADMIN_UID, COADMIN_UID],
      perPersonShare: 250,
      status: "pending",
      createdByUid: COADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    coAdminDb.collection("groups").doc("grp_multi_lead").collection("expenses").doc("exp_bob").update({
      status: "approved",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_multi_lead").collection("expenses").doc("exp_bob").update({
      status: "approved",
      updatedAt: pastDate(1000),
    })
  );

  // Member creates expense paid by Admin -> Admin cannot approve (paidById == Admin) when co-admin exists
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_multi_lead").collection("expenses").doc("exp_paid_admin").set({
      groupId: "grp_multi_lead",
      groupName: "Kyoto Trip",
      description: "Hotel paid by Alice",
      amount: 5000,
      currency: "INR",
      category: "Accommodation",
      paidById: ADMIN_UID,
      paidByName: "Alice",
      splitBetween: [ADMIN_UID, COADMIN_UID, MEMBER_UID],
      perPersonShare: 1666.67,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("groups").doc("grp_multi_lead").collection("expenses").doc("exp_paid_admin").update({
      status: "approved",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_multi_lead").collection("expenses").doc("exp_paid_admin").update({
      status: "approved",
      updatedAt: pastDate(1000),
    })
  );

  // Sole leader CAN approve their own expense
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_solo_lead").collection("expenses").doc("exp_solo").set({
      groupId: "grp_solo_lead",
      groupName: "Solo Leader Trip",
      description: "Cab",
      amount: 1200,
      currency: "INR",
      category: "Transportation",
      paidById: ADMIN_UID,
      paidByName: "Alice",
      splitBetween: [ADMIN_UID, MEMBER_UID],
      perPersonShare: 600,
      status: "pending",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_solo_lead").collection("expenses").doc("exp_solo").update({
      status: "approved",
      updatedAt: pastDate(1000),
    })
  );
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

  // Non-recipient leader (Co-admin) CANNOT confirm settlement meant for Admin
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  await assertFails(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("settlements").doc("set_1").update({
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

  // Polls: member creates poll, cannot rewrite poll doc options, votes via votes/{uid}, changes vote, leader closes poll, closed poll rejects votes
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").set({
      groupId: "grp_kyoto",
      question: "Dinner spot?",
      status: "open",
      allowMultiple: false,
      resultsVisibility: "always",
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

  // Direct overwrite of embedded options/voterUids on poll document is blocked
  await assertFails(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").update({
      options: [
        { id: "opt_1", text: "Ramen", voterUids: [COADMIN_UID] },
        { id: "opt_2", text: "Sushi", voterUids: [] },
      ],
      voterUids: [COADMIN_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Voting under another user's vote document ID is blocked
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").collection("votes").doc(COADMIN_UID).set({
      userId: COADMIN_UID,
      optionIds: ["opt_1"],
      updatedAt: now,
    })
  );

  // Co-admin casts own vote, then changes vote while poll is open
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").collection("votes").doc(COADMIN_UID).set({
      userId: COADMIN_UID,
      optionIds: ["opt_1"],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").collection("votes").doc(COADMIN_UID).set({
      userId: COADMIN_UID,
      optionIds: ["opt_2"],
      updatedAt: pastDate(1000),
    })
  );

  // Leader closes poll; further votes in subcollection are rejected
  await assertSucceeds(
    coAdminDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").update({
      status: "closed",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_1").collection("votes").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      optionIds: ["opt_1"],
      updatedAt: pastDate(400),
    })
  );

  // Legacy poll with embedded voterUids remains readable
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("groups").doc("grp_kyoto").collection("polls").doc("poll_legacy").set({
      groupId: "grp_kyoto",
      question: "Legacy Poll?",
      status: "closed",
      allowMultiple: false,
      createdByUid: ADMIN_UID,
      createdByName: "Alice",
      options: [
        { id: "opt_1", text: "Yes", voterUids: [ADMIN_UID] },
        { id: "opt_2", text: "No", voterUids: [MEMBER_UID] },
      ],
      voterUids: [ADMIN_UID, MEMBER_UID],
      createdAt: now,
      updatedAt: now,
    });
  });
  await assertSucceeds(memberDb.collection("groups").doc("grp_kyoto").collection("polls").doc("poll_legacy").get());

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

test("Poll resultsVisibility rules enforce always, after_vote, and after_close", async () => {
  await seedGroupWithMembers("grp_vis");
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const now = pastDate();

  // after_vote poll
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").set({
      groupId: "grp_vis",
      question: "After Vote Poll",
      status: "open",
      allowMultiple: false,
      resultsVisibility: "after_vote",
      createdByUid: ADMIN_UID,
      createdByName: "Alice",
      options: [
        { id: "opt_1", text: "A", voterUids: [] },
        { id: "opt_2", text: "B", voterUids: [] },
      ],
      voterUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").collection("votes").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      optionIds: ["opt_1"],
      updatedAt: now,
    })
  );

  // Member who hasn't voted cannot read Admin's vote or list votes, but CAN read own (non-existent) vote doc
  await assertFails(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").collection("votes").doc(ADMIN_UID).get()
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").collection("votes").get()
  );
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").collection("votes").doc(MEMBER_UID).get()
  );

  // After voting, member CAN read Admin's vote and list all votes
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").collection("votes").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      optionIds: ["opt_2"],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").collection("votes").doc(ADMIN_UID).get()
  );
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_vote").collection("votes").get()
  );

  // after_close poll
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").set({
      groupId: "grp_vis",
      question: "After Close Poll",
      status: "open",
      allowMultiple: false,
      resultsVisibility: "after_close",
      createdByUid: ADMIN_UID,
      createdByName: "Alice",
      options: [
        { id: "opt_1", text: "A", voterUids: [] },
        { id: "opt_2", text: "B", voterUids: [] },
      ],
      voterUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").collection("votes").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      optionIds: ["opt_1"],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").collection("votes").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      optionIds: ["opt_2"],
      updatedAt: now,
    })
  );
  // Even after voting, member CANNOT see Admin's vote while poll is open
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").collection("votes").doc(MEMBER_UID).get()
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").collection("votes").doc(ADMIN_UID).get()
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").collection("votes").get()
  );

  // Once closed, member CAN read all votes
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").update({
      status: "closed",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_vis").collection("polls").doc("p_after_close").collection("votes").get()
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
    pollRef(memberDb).collection("votes").doc(MEMBER_UID).set({
      userId: MEMBER_UID,
      optionIds: ["opt_1"],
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
      reopened: false,
      completedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Admin can reopen trip with reopened: true; co-admin and member cannot
  await assertFails(
    coAdminDb.collection("groups").doc("grp_goa").update({
      status: "active",
      reopened: true,
      completedAt: null,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_goa").update({
      reopened: true,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_goa").update({
      status: "active",
      reopened: true,
      completedAt: null,
      updatedAt: pastDate(500),
    })
  );
});

test("Pending settlement cancellation by creator only and cross-member notification delivery", async () => {
  await seedGroupWithMembers("grp_settle_notif");
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  // Member creates a pending settlement
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_settle_notif").collection("settlements").doc("s_pending").set({
      groupId: "grp_settle_notif",
      fromUserId: MEMBER_UID,
      fromUserName: "Charlie",
      toUserId: ADMIN_UID,
      toUserName: "Alice",
      amount: 500,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin (non-creator) and outsider cannot delete member's pending settlement
  await assertFails(
    adminDb.collection("groups").doc("grp_settle_notif").collection("settlements").doc("s_pending").delete()
  );
  await assertFails(
    outsiderDb.collection("groups").doc("grp_settle_notif").collection("settlements").doc("s_pending").delete()
  );

  // Creator CAN delete their pending settlement
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_settle_notif").collection("settlements").doc("s_pending").delete()
  );

  // Completed settlement CANNOT be deleted even by creator
  await assertSucceeds(
    memberDb.collection("groups").doc("grp_settle_notif").collection("settlements").doc("s_done").set({
      groupId: "grp_settle_notif",
      fromUserId: MEMBER_UID,
      fromUserName: "Charlie",
      toUserId: ADMIN_UID,
      toUserName: "Alice",
      amount: 200,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_settle_notif").collection("settlements").doc("s_done").update({
      status: "completed",
      confirmedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    memberDb.collection("groups").doc("grp_settle_notif").collection("settlements").doc("s_done").delete()
  );

  // Cross-member notification delivery allowed inside same group, blocked for outsider
  await assertSucceeds(
    memberDb.collection("users").doc(ADMIN_UID).collection("notifications").doc("n_exp").set({
      type: "expense",
      title: "Pending Expense",
      message: "Charlie added an expense",
      groupId: "grp_settle_notif",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    outsiderDb.collection("users").doc(ADMIN_UID).collection("notifications").doc("n_bad").set({
      type: "expense",
      title: "Spoof",
      message: "Should fail",
      groupId: "grp_settle_notif",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    coAdminDb.collection("users").doc(OUTSIDER_UID).collection("notifications").doc("n_out").set({
      type: "expense",
      title: "Bad target",
      message: "Target not in group",
      groupId: "grp_settle_notif",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Group destination coordinates are optional, validated, admin-only, and blocked on join", async () => {
  await seedGroupWithMembers("grp_dest_coords", false);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = pastDate();

  // Admin can save valid destination coordinates
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_dest_coords").update({
      destination: "Goa, India",
      destinationLatitude: 15.4909,
      destinationLongitude: 73.8278,
      updatedAt: now,
    })
  );

  // Admin can clear coordinates to null
  await assertSucceeds(
    adminDb.collection("groups").doc("grp_dest_coords").update({
      destinationLatitude: null,
      destinationLongitude: null,
      updatedAt: pastDate(500),
    })
  );

  // Out-of-range coordinates rejected
  await assertFails(
    adminDb.collection("groups").doc("grp_dest_coords").update({
      destinationLatitude: 95.0,
      destinationLongitude: 73.8278,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    adminDb.collection("groups").doc("grp_dest_coords").update({
      destinationLatitude: 15.4909,
      destinationLongitude: 190.0,
      updatedAt: pastDate(400),
    })
  );

  // Co-admin cannot update destination coordinates
  await assertFails(
    coAdminDb.collection("groups").doc("grp_dest_coords").update({
      destinationLatitude: 15.4909,
      destinationLongitude: 73.8278,
      updatedAt: pastDate(300),
    })
  );

  // Outsider joining cannot modify destination coordinates
  await assertFails(
    outsiderDb.collection("groups").doc("grp_dest_coords").update({
      memberUids: [ADMIN_UID, COADMIN_UID, MEMBER_UID, OUTSIDER_UID],
      destinationLatitude: 10.0,
      updatedAt: pastDate(200),
    })
  );

  // Admin can create a group with destination coordinates in a batch
  const batch = adminDb.batch();
  const groupRef = adminDb.collection("groups").doc("grp_with_coords");
  batch.set(groupRef, {
    name: "Goa Retreat",
    destination: "Goa, India",
    destinationLatitude: 15.4909,
    destinationLongitude: 73.8278,
    description: "Beach trip",
    startDate: "2026-12-20",
    endDate: "2026-12-25",
    inviteCode: "GOA999",
    currency: "INR",
    status: "active",
    adminUid: ADMIN_UID,
    autoApproveExpenses: false,
    memberUids: [ADMIN_UID],
    coAdminUids: [],
    totalExpenses: 0,
    pendingApprovalsCount: 0,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(adminDb.collection("inviteCodes").doc("GOA999"), {
    groupId: "grp_with_coords",
    adminUid: ADMIN_UID,
    createdAt: now,
  });
  batch.set(groupRef.collection("members").doc(ADMIN_UID), {
    userId: ADMIN_UID,
    name: "Alice",
    email: "alice@example.com",
    role: "admin",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());
});

test("Pending expense edit/delete by creator, admin delete any expense, and unequal splits", async () => {
  await seedGroupWithMembers("grp_exp_crud", false);
  const now = pastDate(10000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const groupRef = "groups/grp_exp_crud";

  // Creator creates a pending expense with unequal split fields
  await assertSucceeds(
    memberDb.doc(`${groupRef}/expenses/exp_pending`).set({
      groupId: "grp_exp_crud",
      groupName: "Kyoto Trip",
      description: "Initial Taxi",
      amount: 1000,
      currency: "INR",
      category: "Transportation",
      paidById: MEMBER_UID,
      paidByName: "Charlie",
      splitBetween: [ADMIN_UID, MEMBER_UID],
      splitType: "exact",
      splitShares: { [ADMIN_UID]: 600, [MEMBER_UID]: 400 },
      splitInputs: { [ADMIN_UID]: 600, [MEMBER_UID]: 400 },
      perPersonShare: 0,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid splitType fails
  await assertFails(
    memberDb.doc(`${groupRef}/expenses/exp_bad_split`).set({
      groupId: "grp_exp_crud",
      groupName: "Kyoto Trip",
      description: "Bad Split",
      amount: 100,
      currency: "INR",
      category: "Food",
      paidById: MEMBER_UID,
      paidByName: "Charlie",
      splitBetween: [MEMBER_UID],
      splitType: "bogus",
      perPersonShare: 100,
      status: "pending",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Creator can edit their own pending expense (including amount and split)
  await assertSucceeds(
    memberDb.doc(`${groupRef}/expenses/exp_pending`).update({
      description: "Airport Taxi",
      amount: 1200,
      splitType: "percentage",
      splitShares: { [ADMIN_UID]: 600, [MEMBER_UID]: 600 },
      splitInputs: { [ADMIN_UID]: 50, [MEMBER_UID]: 50 },
      perPersonShare: 0,
      updatedAt: pastDate(2000),
    })
  );

  // Co-admin (not creator) cannot edit creator's pending expense fields
  await assertFails(
    coAdminDb.doc(`${groupRef}/expenses/exp_pending`).update({
      description: "Tampered",
      amount: 9999,
      updatedAt: pastDate(1500),
    })
  );

  // Creator cannot self-approve while editing
  await assertFails(
    memberDb.doc(`${groupRef}/expenses/exp_pending`).update({
      description: "Sneaky approve",
      status: "approved",
      updatedAt: pastDate(1500),
    })
  );

  // Seed receipt + comment from another user on pending expense
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`${groupRef}/receipts/rec_pending`).set({
      groupId: "grp_exp_crud",
      expenseId: "exp_pending",
      fileName: "taxi.jpg",
      mimeType: "image/jpeg",
      sizeBytes: 1024,
      dataBase64: "AAAA",
      uploadedByUid: COADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
    await db.doc(`${groupRef}/expenses/exp_pending/comments/c1`).set({
      groupId: "grp_exp_crud",
      expenseId: "exp_pending",
      senderId: ADMIN_UID,
      senderName: "Alice",
      text: "Please confirm fare",
      createdAt: now,
      updatedAt: now,
    });
    // Legacy approved expense (no splitType/splitShares)
    await db.doc(`${groupRef}/expenses/exp_approved`).set({
      groupId: "grp_exp_crud",
      groupName: "Kyoto Trip",
      description: "Old Dinner",
      amount: 900,
      currency: "INR",
      category: "Food",
      paidById: ADMIN_UID,
      paidByName: "Alice",
      splitBetween: [ADMIN_UID, MEMBER_UID],
      perPersonShare: 450,
      status: "approved",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Creator cannot edit or delete an already approved expense
  await assertFails(
    memberDb.doc(`${groupRef}/expenses/exp_approved`).update({
      description: "Edited approved",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(memberDb.doc(`${groupRef}/expenses/exp_approved`).delete());

  // Creator CAN delete their own pending expense along with its receipt & comments
  await assertSucceeds(memberDb.doc(`${groupRef}/expenses/exp_pending/comments/c1`).delete());
  await assertSucceeds(memberDb.doc(`${groupRef}/receipts/rec_pending`).delete());
  await assertSucceeds(memberDb.doc(`${groupRef}/expenses/exp_pending`).delete());

  // Co-admin cannot delete an approved expense, Admin CAN delete any expense
  await assertFails(coAdminDb.doc(`${groupRef}/expenses/exp_approved`).delete());
  await assertSucceeds(adminDb.doc(`${groupRef}/expenses/exp_approved`).delete());
});

test("Itinerary move to another day and delete; task editing by leaders", async () => {
  await seedGroupWithMembers("grp_plan_ops", false);
  const now = pastDate(10000);
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc("groups/grp_plan_ops/itinerary/stop_1").set({
      dayNumber: 1,
      title: "Fushimi Inari",
      description: "Torii gates",
      location: "Kyoto",
      startTime: "09:00",
      durationMinutes: 90,
      type: "place",
      status: "planned",
      order: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.doc("groups/grp_plan_ops/tasks/task_1").set({
      groupId: "grp_plan_ops",
      title: "Book JR Pass",
      description: "7-day pass",
      assignedToUid: MEMBER_UID,
      assignedToName: "Charlie",
      createdByUid: ADMIN_UID,
      createdByName: "Alice",
      dueDate: "2026-10-15",
      priority: "medium",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    });
  });

  // Member cannot move/delete itinerary stop or edit full task details
  await assertFails(
    memberDb.doc("groups/grp_plan_ops/itinerary/stop_1").update({
      dayNumber: 2,
      order: 0,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(memberDb.doc("groups/grp_plan_ops/itinerary/stop_1").delete());
  await assertFails(
    memberDb.doc("groups/grp_plan_ops/tasks/task_1").update({
      title: "Tampered Title",
      updatedAt: pastDate(1000),
    })
  );

  // Co-admin (leader) can move itinerary stop to Day 2, delete it, and edit task details
  await assertSucceeds(
    coAdminDb.doc("groups/grp_plan_ops/itinerary/stop_1").update({
      dayNumber: 2,
      order: 1,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(coAdminDb.doc("groups/grp_plan_ops/itinerary/stop_1").delete());
  await assertSucceeds(
    coAdminDb.doc("groups/grp_plan_ops/tasks/task_1").update({
      title: "Book Regional Rail Pass",
      priority: "high",
      status: "in_progress",
      updatedAt: pastDate(1000),
    })
  );
});

test("Group leave, ownership transfer, and cascading group deletion", async () => {
  await seedGroupWithMembers("grp_lifecycle", false);
  const now = pastDate(10000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc("inviteCodes/KYOTO26").set({
      groupId: "grp_lifecycle",
      adminUid: ADMIN_UID,
      createdAt: now,
    });
    await db.doc(`groups/grp_lifecycle/members/${ADMIN_UID}`).set({
      userId: ADMIN_UID,
      name: "Alice",
      email: "alice@example.com",
      role: "admin",
      createdAt: now,
      updatedAt: now,
    });
    await db.doc(`groups/grp_lifecycle/members/${COADMIN_UID}`).set({
      userId: COADMIN_UID,
      name: "Bob",
      email: "bob@example.com",
      role: "co-admin",
      createdAt: now,
      updatedAt: now,
    });
    await db.doc(`groups/grp_lifecycle/members/${MEMBER_UID}`).set({
      userId: MEMBER_UID,
      name: "Charlie",
      email: "charlie@example.com",
      role: "member",
      createdAt: now,
      updatedAt: now,
    });
    await db.doc("groups/grp_lifecycle/messages/m1").set({
      groupId: "grp_lifecycle",
      senderId: MEMBER_UID,
      senderName: "Charlie",
      content: "Hello!",
      createdAt: now,
    });
    await db.doc("groups/grp_lifecycle/activities/a1").set({
      groupId: "grp_lifecycle",
      groupName: "Kyoto Trip",
      type: "group",
      userId: ADMIN_UID,
      userName: "Alice",
      description: "Created group",
      createdAt: now,
    });
  });

  // Paginated chat query ordered descending works for members
  await assertSucceeds(
    memberDb.collection("groups/grp_lifecycle/messages").orderBy("createdAt", "desc").limit(50).get()
  );

  // Admin cannot leave without transferring ownership first
  await assertFails(
    adminDb.doc("groups/grp_lifecycle").update({
      memberUids: [COADMIN_UID, MEMBER_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Non-admin member CAN leave atomically
  const leaveBatch = memberDb.batch();
  leaveBatch.delete(memberDb.doc(`groups/grp_lifecycle/members/${MEMBER_UID}`));
  leaveBatch.update(memberDb.doc("groups/grp_lifecycle"), {
    memberUids: [ADMIN_UID, COADMIN_UID],
    coAdminUids: [COADMIN_UID],
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(leaveBatch.commit());

  // Non-admin cannot transfer ownership
  await assertFails(
    coAdminDb.doc("groups/grp_lifecycle").update({
      adminUid: COADMIN_UID,
      updatedAt: pastDate(900),
    })
  );

  // Messages and activities cannot be deleted while group is active
  await assertFails(adminDb.doc("groups/grp_lifecycle/messages/m1").delete());
  await assertFails(adminDb.doc("groups/grp_lifecycle/activities/a1").delete());

  // Admin transfers ownership to Bob in one atomic batch (with invite code rotation)
  const transferBatch = adminDb.batch();
  transferBatch.update(adminDb.doc("groups/grp_lifecycle"), {
    adminUid: COADMIN_UID,
    coAdminUids: [ADMIN_UID],
    inviteCode: "NEWCODE1",
    updatedAt: pastDate(800),
  });
  transferBatch.update(adminDb.doc(`groups/grp_lifecycle/members/${COADMIN_UID}`), {
    role: "admin",
    updatedAt: pastDate(800),
  });
  transferBatch.update(adminDb.doc(`groups/grp_lifecycle/members/${ADMIN_UID}`), {
    role: "co-admin",
    updatedAt: pastDate(800),
  });
  transferBatch.delete(adminDb.doc("inviteCodes/KYOTO26"));
  transferBatch.set(adminDb.doc("inviteCodes/NEWCODE1"), {
    groupId: "grp_lifecycle",
    adminUid: COADMIN_UID,
    createdAt: pastDate(800),
  });
  await assertSucceeds(transferBatch.commit());

  // Old admin can no longer delete the group; new admin (Bob) marks deleting and purges subcollections
  await assertFails(adminDb.doc("groups/grp_lifecycle").delete());
  await assertSucceeds(
    coAdminDb.doc("groups/grp_lifecycle").update({
      status: "deleting",
      updatedAt: pastDate(700),
    })
  );
  await assertSucceeds(coAdminDb.doc("groups/grp_lifecycle/messages/m1").delete());
  await assertSucceeds(coAdminDb.doc("groups/grp_lifecycle/activities/a1").delete());
  const deleteFinalBatch = coAdminDb.batch();
  deleteFinalBatch.delete(coAdminDb.doc(`groups/grp_lifecycle/members/${ADMIN_UID}`));
  deleteFinalBatch.delete(coAdminDb.doc(`groups/grp_lifecycle/members/${COADMIN_UID}`));
  deleteFinalBatch.delete(coAdminDb.doc("inviteCodes/NEWCODE1"));
  deleteFinalBatch.delete(coAdminDb.doc("groups/grp_lifecycle"));
  await assertSucceeds(deleteFinalBatch.commit());
});


