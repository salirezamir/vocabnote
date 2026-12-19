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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validNotebookPayload(uid, name = "Vocabulary Notebook", ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validEntryPayload(uid, notebookId, word = "Opportunity", ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    notebookId,
    word,
    pronunciation: "/ˌɒp.əˈtjuː.nə.ti/",
    audioUrl: "https://api.dictionaryapi.dev/media/pronunciations/en/opportunity-uk.mp3",
    wordFamily: ["noun: opportunity", "adj: opportune", "adv: opportunely"],
    meaning: "(n.) A set of circumstances that makes it possible to do something.",
    synonyms: ["chance", "opening", "prospect"],
    antonyms: ["obstacle", "misfortune"],
    collocations: ["golden opportunity", "seize an opportunity"],
    example: "The fellowship gave her a golden opportunity to study linguistics abroad.",
    masteryStatus: "NEW",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user cannot read or write notebooks or entries", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notebooks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("entries").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notebooks")
      .doc("nb_1")
      .set(validNotebookPayload(ALICE_UID))
  );
});

test("Authenticated owner can create, list, rename, and delete notebooks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const nbRef = aliceDb.collection("users").doc(ALICE_UID).collection("notebooks").doc("nb_1");

  await assertSucceeds(nbRef.set(validNotebookPayload(ALICE_UID, "IELTS Prep")));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notebooks").get());
  await assertSucceeds(
    nbRef.update({
      name: "Academic IELTS Prep",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    nbRef.update({
      name: "Shadow",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    nbRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notebooks")
      .doc("nb_future")
      .set(validNotebookPayload(ALICE_UID, "Future", new Date(Date.now() + 60000)))
  );

  await assertSucceeds(nbRef.delete());
});

test("Authenticated owner can create entries in existing notebook and batch-seed notebook + entries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Orphaned entry without parent notebook must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_orphan")
      .set(validEntryPayload(ALICE_UID, "missing_nb"))
  );

  // Atomic batch creating notebook and entry together succeeds via existsAfter
  const batch = aliceDb.batch();
  const nbRef = aliceDb.collection("users").doc(ALICE_UID).collection("notebooks").doc("nb_main");
  const entryRef = aliceDb.collection("users").doc(ALICE_UID).collection("entries").doc("entry_1");
  batch.set(nbRef, validNotebookPayload(ALICE_UID, "Vocabulary Notebook"));
  batch.set(entryRef, validEntryPayload(ALICE_UID, "nb_main", "Opportunity"));
  await assertSucceeds(batch.commit());

  // List queries matching Kotlin repository
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("entries").get());
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .where("notebookId", "==", "nb_main")
      .get()
  );

  // Action 1: Mastery status update
  await assertSucceeds(
    entryRef.update({
      masteryStatus: "MASTERED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action 2: Cell inline edit / auto-fill update
  await assertSucceeds(
    entryRef.update({
      meaning: "(n.) A favorable juncture of circumstances.",
      synonyms: ["chance", "occasion"],
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Action 3: Anki SRS study review update on legacy entry without prior SRS fields
  await assertSucceeds(
    entryRef.update({
      masteryStatus: "LEARNING",
      srsIntervalDays: 1.0,
      srsEaseFactor: 2.5,
      srsRepetitions: 1,
      srsLapses: 0,
      srsDueAtMillis: Date.now() + 86400000,
      srsLastReviewedAtMillis: Date.now() - 250,
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Create new entry including initial SRS fields succeeds
  const srsEntryRef = aliceDb.collection("users").doc(ALICE_UID).collection("entries").doc("entry_srs");
  await assertSucceeds(
    srsEntryRef.set({
      ...validEntryPayload(ALICE_UID, "nb_main", "Resilient"),
      srsIntervalDays: 0.0,
      srsEaseFactor: 2.5,
      srsRepetitions: 0,
      srsLapses: 0,
      srsDueAtMillis: 0,
      srsLastReviewedAtMillis: 0,
    })
  );

  // Reject invalid SRS ease factor (< 1.3) or negative interval
  await assertFails(
    srsEntryRef.update({
      masteryStatus: "LEARNING",
      srsEaseFactor: 0.9,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    srsEntryRef.update({
      masteryStatus: "LEARNING",
      srsIntervalDays: -2.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject invalid masteryStatus enum
  await assertFails(
    entryRef.update({
      masteryStatus: "INVALID_STATE",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject including @DocumentId 'id' field in create payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_bad_id")
      .set({
        ...validEntryPayload(ALICE_UID, "nb_main", "Mobile"),
        id: "entry_bad_id",
      })
  );

  // Reject mutating notebookId on update
  await assertFails(
    entryRef.update({
      notebookId: "other_nb",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertSucceeds(srsEntryRef.delete());
  await assertSucceeds(entryRef.delete());
});

test("Cross-user isolation prevents Bob from reading or modifying Alice's notebooks and entries", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("notebooks")
      .doc("nb_alice")
      .set(validNotebookPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("entries")
      .doc("entry_alice")
      .set(validEntryPayload(ALICE_UID, "nb_alice"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("notebooks").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notebooks").doc("nb_alice").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notebooks")
      .doc("nb_alice")
      .update({ name: "Hijacked", updatedAt: new Date(Date.now() - 100) })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("entries").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("entries").doc("entry_alice").delete()
  );
});
