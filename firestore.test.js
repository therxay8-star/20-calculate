const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_owner_123";
const BOB_UID = "bob_other_user_456";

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

function validStudentPayload(uid, ts) {
  return {
    userId: uid,
    name: "小明",
    grade: "一年级2班",
    avatarIndex: 2,
    totalGames: 5,
    bestScore: 95,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRecordPayload(uid, studentId, ts) {
  return {
    userId: uid,
    studentId,
    difficulty: "mid",
    mode: "normal",
    score: 95,
    correctCount: 19,
    wrongCount: 1,
    totalQuestions: 20,
    accuracy: 95,
    maxCombo: 12,
    avgTimeMs: 2400,
    playedAtMs: Date.now() - 2000,
    dateLabel: "2026-12-04",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validWrongItemPayload(uid, studentId, ts) {
  return {
    userId: uid,
    studentId,
    problemKey: "7+8",
    a: 7,
    b: 8,
    opSym: "+",
    answer: 15,
    wrongCount: 2,
    correctStreak: 1,
    lastWrongTs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated user: denied across students, records, and wrongItems", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/students`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/records`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/wrongItems`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/students/stu_default`).set(validStudentPayload(ALICE_UID, ts))
  );
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/records/rec_1`).set(validRecordPayload(ALICE_UID, "stu_default", ts))
  );
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/wrongItems/stu_default_add_7_8`).set(validWrongItemPayload(ALICE_UID, "stu_default", ts))
  );
});

test("Students: Kotlin-aligned create, list, partial update, delete succeed; ghost/immutable/poisoned writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // List empty subcollection succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/students`).get());

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_default`).set(validStudentPayload(ALICE_UID, created))
  );

  // Valid partial update matching MathRepository.updateStudentInCloud
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_default`).update({
      name: "张小明",
      grade: "二年级1班",
      avatarIndex: 4,
      totalGames: 6,
      bestScore: 100,
      updatedAt: updated,
    })
  );

  // Reject ghost field / @DocumentId `id` field on create
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_ghost`).set({
      ...validStudentPayload(ALICE_UID, created),
      id: "stu_ghost",
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_default`).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject value poisoning (bestScore > 100)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_default`).update({
      bestScore: 150,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/stu_future`).set(
      validStudentPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Valid delete
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/students/stu_default`).delete());
});

test("ChallengeRecords: Kotlin-aligned create, list, delete succeed; updates and invalid enums fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/records/rec_1001`).set(validRecordPayload(ALICE_UID, "stu_default", ts))
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/records`).get());

  // Records are immutable after creation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/records/rec_1001`).update({ score: 100 })
  );

  // Invalid difficulty rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/records/rec_bad`).set({
      ...validRecordPayload(ALICE_UID, "stu_default", ts),
      difficulty: "extreme",
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/records/rec_1001`).delete());
});

test("WrongItems: Kotlin-aligned create, partial update, delete succeed; problem tampering fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb
      .doc(`users/${ALICE_UID}/wrongItems/stu_default_add_7_8`)
      .set(validWrongItemPayload(ALICE_UID, "stu_default", created))
  );

  // Valid partial update matching MathRepository.updateWrongItemInCloud
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/wrongItems/stu_default_add_7_8`).update({
      wrongCount: 3,
      correctStreak: 0,
      lastWrongTs: Date.now() - 500,
      updatedAt: updated,
    })
  );

  // Reject mutating immutable problem equation fields
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/wrongItems/stu_default_add_7_8`).update({
      answer: 99,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/wrongItems/stu_default_add_7_8`).delete()
  );
});

test("Cross-user isolation: Alice cannot read or write Bob's students, records, or wrongItems", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc(`users/${BOB_UID}/students/stu_bob`).set(validStudentPayload(BOB_UID, ts));
    await adminDb.doc(`users/${BOB_UID}/records/rec_bob`).set(validRecordPayload(BOB_UID, "stu_bob", ts));
    await adminDb.doc(`users/${BOB_UID}/wrongItems/stu_bob_sub_15_6`).set({
      ...validWrongItemPayload(BOB_UID, "stu_bob", ts),
      problemKey: "15−6",
      a: 15,
      b: 6,
      opSym: "−",
      answer: 9,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/students`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/students/stu_bob`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/students/stu_bob`).update({ name: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.doc(`users/${BOB_UID}/students/stu_bob`).delete());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/records`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/records/rec_bob`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/wrongItems`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/wrongItems/stu_bob_sub_15_6`).delete());
});
