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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

function validUserProfilePayload(uid, extra = {}) {
  const now = pastDate(5000);
  return {
    userId: uid,
    displayName: "Elena Morales",
    email: "elena@example.com",
    playbackSpeed: 1.0,
    voicePitch: 1.0,
    themeMode: "DARK",
    textScale: 1.25,
    hapticFeedback: true,
    spokenFeedback: false,
    preferredLanguage: "es",
    createdAt: now,
    updatedAt: now,
    ...extra,
  };
}

function validBookPayload(uid, extra = {}) {
  const now = pastDate(5000);
  return {
    userId: uid,
    title: "Platero y yo",
    author: "Juan Ramón Jiménez",
    synopsis: "Obra lírica clásica sobre la amistad y la ternura.",
    coverKey: "classic",
    sourceType: "CATALOG",
    catalogId: "platero_y_yo",
    language: "es",
    category: "Prosa poética",
    tags: ["clásico", "poesía"],
    favorite: false,
    chapterCount: 2,
    currentChapterIndex: 0,
    currentParagraphIndex: 0,
    progressPercent: 0,
    totalDurationSeconds: 240,
    createdAt: now,
    updatedAt: now,
    ...extra,
  };
}

function validChapterPayload(uid, bookId, chapterNumber = 1, extra = {}) {
  const now = pastDate(5000);
  return {
    userId: uid,
    bookId,
    chapterNumber,
    title: `Capítulo ${chapterNumber}: Platero`,
    content: "Platero es pequeño, peludo, suave; tan blando por fuera, que se diría todo de algodón.",
    durationSeconds: 120,
    lastParagraphIndex: 0,
    completed: false,
    createdAt: now,
    updatedAt: now,
    ...extra,
  };
}

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("books").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("books").doc("book_1").set(validBookPayload(ALICE_UID)));
});

test("UserProfile: owner can create, read, and update; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfilePayload(ALICE_UID))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Update accessibility & playback preferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "HIGH_CONTRAST",
      textScale: 1.5,
      playbackSpeed: 1.25,
      spokenFeedback: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field & immutable createdAt/userId tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // Reject invalid themeMode or future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "NEON_INVALID",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      playbackSpeed: 1.5,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user isolation (PII email protection)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Bob", updatedAt: pastDate(500) }));
  await assertFails(aliceDb.collection("users").get());
});

test("Books & Chapters: atomic batch creation, list query, progress sync, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const bookRef = aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("book_platero");
  const ch1Ref = bookRef.collection("chapters").doc("ch_1");
  const ch2Ref = bookRef.collection("chapters").doc("ch_2");

  // Batch create book + chapters (uses existsAfter in rules)
  const batch = aliceDb.batch();
  batch.set(bookRef, validBookPayload(ALICE_UID));
  batch.set(ch1Ref, validChapterPayload(ALICE_UID, "book_platero", 1));
  batch.set(ch2Ref, validChapterPayload(ALICE_UID, "book_platero", 2));
  await assertSucceeds(batch.commit());

  // List books and chapters (owner)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("books").get());
  await assertSucceeds(bookRef.collection("chapters").orderBy("chapterNumber").get());

  // Sync playback progress on book & chapter
  await assertSucceeds(
    bookRef.update({
      currentChapterIndex: 1,
      currentParagraphIndex: 2,
      progressPercent: 65,
      lastPlayedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    ch1Ref.update({
      lastParagraphIndex: 3,
      completed: true,
      updatedAt: pastDate(500),
    })
  );

  // Edit scanned chapter title & content
  await assertSucceeds(
    ch2Ref.update({
      title: "Capítulo 2 (Editado)",
      content: "Texto corregido tras escaneo OCR.",
      durationSeconds: 95,
      updatedAt: pastDate(500),
    })
  );

  // Reject extra @DocumentId 'id' field in create payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("book_bad").set({
      ...validBookPayload(ALICE_UID),
      id: "book_bad",
    })
  );

  // Reject invalid ID poisoning
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("bad id!").set(validBookPayload(ALICE_UID))
  );

  // Reject orphan chapter (non-existent parent book)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("missing_book")
      .collection("chapters").doc("ch_orphan")
      .set(validChapterPayload(ALICE_UID, "missing_book", 1))
  );

  // Toggle favorite and update category/tags
  await assertSucceeds(
    bookRef.update({
      favorite: true,
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    bookRef.update({
      category: "Poesía clásica",
      tags: ["favorito", "andalucía"],
      updatedAt: pastDate(300),
    })
  );

  // Create, list, and delete bookmark
  const bookmarkRef = bookRef.collection("bookmarks").doc("bm_1");
  await assertSucceeds(
    bookmarkRef.set({
      userId: ALICE_UID,
      bookId: "book_platero",
      chapterId: "ch_1",
      chapterNumber: 1,
      chapterTitle: "Capítulo 1: Platero",
      paragraphIndex: 0,
      snippet: "Platero es pequeño, peludo, suave.",
      note: "Inicio favorito",
      createdAt: pastDate(300),
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(bookRef.collection("bookmarks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("books").doc("book_platero").collection("bookmarks").get());
  await assertSucceeds(bookmarkRef.delete());

  // Cross-user isolation on books and chapters
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("books").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("books").doc("book_platero").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("books").doc("book_platero").collection("chapters").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("books").doc("book_platero").update({
      progressPercent: 100,
      updatedAt: pastDate(500),
    })
  );
});
