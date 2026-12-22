const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_reader_1";
const BOB_UID = "bob_reader_2";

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

function sampleProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alice",
    themeMode: "NIGHT",
    fontFamily: "LITERATA",
    fontSizeSp: 18,
    lineHeightScale: 1.6,
    marginMode: "BALANCED",
    autoCoverDisplay: true,
    comicRtl: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

function sampleProgress(uid, bookKey, ts) {
  return {
    userId: uid,
    bookKey,
    title: "The Saltwater Almanac",
    author: "Eleanor Vance",
    format: "EPUB",
    currentChapter: 1,
    currentPage: 4,
    totalPages: 24,
    progressPercent: 16.7,
    readingStatus: "READING",
    favorite: true,
    lastDeviceName: "Galaxy Z Fold 8",
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any user path", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(sampleProfile(ALICE_UID, ts)));
  await assertFails(db.collection("users").doc(ALICE_UID).collection("progress").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("shelves").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("bookmarks").get());
});

test("Owner can create, read, and partially update profile; rejects ghost fields & future ts", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(db.collection("users").doc(ALICE_UID).set(sampleProfile(ALICE_UID, ts)));
  await assertSucceeds(db.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).update({
      fontSizeSp: 22,
      themeMode: "AMOLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    db.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    db.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid font size
  await assertFails(
    db.collection("users").doc(ALICE_UID).update({
      fontSizeSp: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    db.collection("users").doc(ALICE_UID).update({
      fontSizeSp: 20,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user access is strictly denied across all subcollections", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(sampleProfile(BOB_UID, ts));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("progress")
      .doc("book_1")
      .set(sampleProgress(BOB_UID, "book_1", ts));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("shelves")
      .doc("shelf_1")
      .set({
        userId: BOB_UID,
        name: "Sci-Fi",
        colorKey: "SLATE",
        sortOrder: 0,
        createdAt: ts,
        updatedAt: ts,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("progress").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("progress").doc("book_1").update({
      currentPage: 10,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("shelves").get());
});

test("Owner can CRUD progress, shelves, and bookmarks matching Kotlin payloads", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Progress create, list, update (with optional shelfId), reject @DocumentId 'id'
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("progress").doc("atlas_epub").set(
      sampleProgress(ALICE_UID, "atlas_epub", ts)
    )
  );
  await assertSucceeds(db.collection("users").doc(ALICE_UID).collection("progress").get());
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("progress").doc("atlas_epub").update({
      currentPage: 12,
      progressPercent: 50.0,
      shelfId: "coastal_reads",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("progress").doc("bad_doc").set({
      ...sampleProgress(ALICE_UID, "bad_doc", ts),
      id: "bad_doc",
    })
  );

  // Shelf create & update
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("shelves").doc("coastal_reads").set({
      userId: ALICE_UID,
      name: "Coastal Fiction",
      colorKey: "SAGE",
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("shelves").doc("coastal_reads").update({
      name: "Favorite Reads",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bookmark create, list, delete
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").set({
      userId: ALICE_UID,
      bookKey: "atlas_epub",
      chapterIndex: 1,
      pageIndex: 4,
      label: "The lighthouse beacon swept the dusk fog.",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(db.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_1").delete()
  );
});
