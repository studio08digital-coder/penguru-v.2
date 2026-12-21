const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "teacher_alice_001";
const BOB_UID = "teacher_bob_002";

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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

// --- 1. UNAUTHENTICATED ACCESS DENIED ---

test("Unauthenticated user: denied all reads and writes on students, assessments, grades", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/students`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/assessments`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/grades`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/journals`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/attendance`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/schedules`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/alarms`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/settings/general`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/settings/holidays`).get());

  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/students/st_1`).set({
      userId: ALICE_UID,
      name: "Ahmad Fauzi",
      nis: "202401",
      className: "X IPA 1",
      orderIndex: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

// --- 2. STUDENTS CRUD & SECURITY BOUNDS ---

test("Students: owner create, list, partial update, delete succeed; invalid payloads rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Empty subcollection list query (mirrors GradebookRepository.observeStudents)
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/students`).get());

  // Valid create (mirrors GradebookRepository.addStudent — NO "id" field)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/students/st_1`).set({
      userId: ALICE_UID,
      name: "Siti Nurhaliza",
      nis: "2024001",
      className: "X IPA 1",
      orderIndex: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update (mirrors GradebookRepository.updateStudent)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/students/st_1`).update({
      name: "Siti Nurhaliza Putri",
      nis: "2024001",
      className: "X IPA 2",
      orderIndex: 0,
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost / shadow field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/st_2`).set({
      userId: ALICE_UID,
      name: "Budi",
      nis: "",
      className: "X IPA 1",
      orderIndex: 1,
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject @DocumentId "id" key inside body
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/st_3`).set({
      id: "st_3",
      userId: ALICE_UID,
      name: "Budi",
      nis: "",
      className: "X IPA 1",
      orderIndex: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/st_1`).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/students/st_future`).set({
      userId: ALICE_UID,
      name: "Future Student",
      nis: "",
      className: "X IPA 1",
      orderIndex: 2,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/students/st_1`).delete());
});

// --- 3. ASSESSMENTS CRUD & SCALE VALIDATION ---

test("Assessments: valid categories & scales succeed; invalid enum or oversized criteria rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/assessments`).get());

  // Valid CHECKLIST_CRITERIA assessment with description
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/assessments/asm_1`).set({
      userId: ALICE_UID,
      title: "Tugas 1",
      description: "Hakikat Fisika",
      category: "TUGAS",
      scaleType: "CHECKLIST_CRITERIA",
      criteriaLabels: ["Tepat Waktu", "Lengkap", "Rapi"],
      weight: 1.0,
      kkm: 75.0,
      className: "X IPA 1",
      orderIndex: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid SCALE_1_5 UH assessment (backward-compatible without description key)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/assessments/asm_2`).set({
      userId: ALICE_UID,
      title: "UH 1",
      category: "UH",
      scaleType: "SCALE_1_5",
      criteriaLabels: [],
      weight: 1.0,
      kkm: 75.0,
      className: "",
      orderIndex: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid update adding/modifying description
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/assessments/asm_1`).update({
      title: "Tugas 1 (Revisi)",
      description: "Bab 1 Hakikat Fisika & Metode Ilmiah",
      category: "TUGAS",
      scaleType: "CHECKLIST_YES_NO",
      criteriaLabels: [],
      weight: 2.0,
      kkm: 80.0,
      className: "X IPA 1",
      orderIndex: 0,
      updatedAt: pastDate(1000),
    })
  );

  // Reject oversized description (> 150 chars)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/assessments/asm_1`).update({
      description: "x".repeat(151),
      updatedAt: pastDate(500),
    })
  );

  // Reject invalid category enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/assessments/asm_bad`).set({
      userId: ALICE_UID,
      title: "Invalid",
      category: "QUIZ_UNKNOWN",
      scaleType: "SCALE_100",
      criteriaLabels: [],
      weight: 1.0,
      kkm: 75.0,
      className: "",
      orderIndex: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid scaleType enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/assessments/asm_bad_scale`).set({
      userId: ALICE_UID,
      title: "Invalid Scale",
      category: "UTS",
      scaleType: "SCALE_999",
      criteriaLabels: [],
      weight: 1.0,
      kkm: 75.0,
      className: "",
      orderIndex: 3,
      createdAt: created,
      updatedAt: created,
    })
  );
});

// --- 4. GRADES CRUD & SCORE BOUNDS ---

test("Grades: valid upsert (create + update) succeeds; out-of-range score & immutable keys rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/grades`).get());

  // Valid create with deterministic ID asm_1_st_1
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/grades/asm_1_st_1`).set({
      userId: ALICE_UID,
      assessmentId: "asm_1",
      studentId: "st_1",
      rawValue: "4",
      normalizedScore: 80.0,
      notes: "Bagus sekali",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update (mirrors GradebookRepository.upsertGrade when existsInStore = true)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/grades/asm_1_st_1`).update({
      rawValue: "5",
      normalizedScore: 100.0,
      notes: "Sempurna",
      updatedAt: pastDate(1000),
    })
  );

  // Reject score > 100
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/grades/asm_1_st_1`).update({
      rawValue: "120",
      normalizedScore: 120.0,
      updatedAt: pastDate(500),
    })
  );

  // Reject mutating studentId on existing grade
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/grades/asm_1_st_1`).update({
      studentId: "st_other",
      updatedAt: pastDate(500),
    })
  );
});

// --- 5. CROSS-USER ISOLATION ---

test("Cross-user isolation: Bob cannot read or write Alice's students, assessments, or grades", async () => {
  const created = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${ALICE_UID}/students/st_1`).set({
      userId: ALICE_UID,
      name: "Siswa Alice",
      nis: "101",
      className: "X IPA 1",
      orderIndex: 0,
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/assessments/asm_1`).set({
      userId: ALICE_UID,
      title: "UTS",
      category: "UTS",
      scaleType: "SCALE_100",
      criteriaLabels: [],
      weight: 1.0,
      kkm: 75.0,
      className: "",
      orderIndex: 0,
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/grades/asm_1_st_1`).set({
      userId: ALICE_UID,
      assessmentId: "asm_1",
      studentId: "st_1",
      rawValue: "90",
      normalizedScore: 90.0,
      notes: "",
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/journals/jrn_1`).set({
      userId: ALICE_UID,
      dateMillis: Date.now() - 86400000,
      className: "X IPA 1",
      lessonHour: "1-2",
      material: "Hakikat Fisika",
      activity: "Diskusi kelompok dan praktikum sederhana",
      activityPhotos: [],
      notes: "2 siswa izin",
      notesPhotos: [],
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/attendance/2026-12-19_st_1`).set({
      userId: ALICE_UID,
      dateKey: "2026-12-19",
      dateMillis: Date.now() - 86400000,
      className: "X IPA 1",
      studentId: "st_1",
      studentName: "Siswa Alice",
      status: "HADIR",
      notes: "",
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/schedules/sch_1`).set({
      userId: ALICE_UID,
      dayOfWeek: 1,
      className: "X IPA 1",
      lessonHour: "1-2",
      subject: "Fisika",
      reminderHour: 8,
      reminderMinute: 30,
      reminderEnabled: true,
      notes: "Lab Fisika",
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/settings/bell_schedule`).set({
      userId: ALICE_UID,
      maxPeriods: 10,
      periodSlots: ["1|07:00|07:45", "2|07:45|08:30"],
      breakSlots: ["Istirahat 1|3|09:15|09:30"],
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/settings/general`).set({
      userId: ALICE_UID,
      schoolName: "MAN 1 Contoh",
      schoolIdentifier: "20200001",
      schoolAddress: "Jl. Madrasah No. 1",
      logoBase64: "",
      principalName: "Drs. H. Ahmad",
      principalNip: "197001011998031001",
      teacherName: "Siti Aminah, S.Pd",
      teacherNip: "199002022015032002",
      subjectTaught: "Fisika",
      classesTaught: "X IPA 1, X IPA 2",
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/students`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/students/st_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/students/st_1`).update({ name: "Hijack", updatedAt: pastDate(500) }));
  await assertFails(bobDb.collection(`users/${ALICE_UID}/assessments`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/grades`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/grades/asm_1_st_1`).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/journals`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/journals/jrn_1`).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/attendance`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/attendance/2026-12-19_st_1`).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/schedules`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/schedules/sch_1`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/general`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/general`).delete());
});

// --- 6. TEACHER JOURNALS CRUD & PHOTO BOUNDS ---

test("Teacher Journals: owner CRUD with photos succeeds; invalid fields or >2 photos rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const sampleDate = Date.now() - 3600000;

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/journals`).get());

  // Valid create with activity & notes photos
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/journals/jrn_1`).set({
      userId: ALICE_UID,
      dateMillis: sampleDate,
      className: "X IPA 1",
      lessonHour: "1-2",
      material: "Bab 1 Hakikat Fisika",
      activity: "Penjelasan konsep dan praktikum pengukuran panjang dengan jangka sorong.",
      activityPhotos: ["base64_photo_1"],
      notes: "Semua siswa hadir dan aktif.",
      notesPhotos: ["base64_note_photo_1"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/journals/jrn_1`).update({
      dateMillis: sampleDate,
      className: "X IPA 1",
      lessonHour: "1-3",
      material: "Bab 1 Hakikat Fisika & Pengukuran",
      activity: "Praktikum lanjutan",
      activityPhotos: ["base64_photo_1", "base64_photo_2"],
      notes: "1 siswa izin sakit",
      notesPhotos: [],
      updatedAt: pastDate(1000),
    })
  );

  // Reject > 2 photos in activityPhotos
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/journals/jrn_1`).update({
      activityPhotos: ["p1", "p2", "p3"],
      updatedAt: pastDate(500),
    })
  );

  // Reject empty material
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/journals/jrn_bad`).set({
      userId: ALICE_UID,
      dateMillis: sampleDate,
      className: "X IPA 1",
      lessonHour: "1",
      material: "",
      activity: "Belajar",
      activityPhotos: [],
      notes: "",
      notesPhotos: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/journals/jrn_ghost`).set({
      userId: ALICE_UID,
      dateMillis: sampleDate,
      className: "X IPA 1",
      lessonHour: "1",
      material: "Fisika",
      activity: "",
      activityPhotos: [],
      notes: "",
      notesPhotos: [],
      extraField: "hack",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/journals/jrn_1`).delete());
});

// --- 7. ATTENDANCE CRUD & STATUS ENUM BOUNDS ---

test("Attendance: owner CRUD with 5 statuses & notes succeeds; invalid status/dateKey rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const sampleDate = Date.now() - 3600000;

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/attendance`).get());

  // Valid create
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-12-19_st_1`).set({
      userId: ALICE_UID,
      dateKey: "2026-12-19",
      dateMillis: sampleDate,
      className: "X IPA 1",
      studentId: "st_1",
      studentName: "Ahmad Fauzi",
      status: "SAKIT",
      notes: "Demam, ada surat dokter",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update to TERLAMBAT
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-12-19_st_1`).update({
      dateMillis: sampleDate,
      className: "X IPA 1",
      studentName: "Ahmad Fauzi",
      status: "TERLAMBAT",
      notes: "Datang terlambat 10 menit",
      updatedAt: pastDate(1000),
    })
  );

  // Reject invalid status enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-12-19_st_1`).update({
      status: "BOLOS",
      updatedAt: pastDate(500),
    })
  );

  // Reject malformed dateKey
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/attendance/bad_date_st_2`).set({
      userId: ALICE_UID,
      dateKey: "19/12/2026",
      dateMillis: sampleDate,
      className: "X IPA 1",
      studentId: "st_2",
      studentName: "Budi",
      status: "HADIR",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject mutating immutable studentId
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/attendance/2026-12-19_st_1`).update({
      studentId: "st_other",
      updatedAt: pastDate(500),
    })
  );

  // Delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/attendance/2026-12-19_st_1`).delete());
});

// --- 8. TEACHING SCHEDULES CRUD & BOUNDS ---

test("Teaching Schedules: owner CRUD & reminder toggle succeed; out-of-range day/time rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/schedules`).get());

  // Valid create with startPeriod and endPeriod
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_1`).set({
      userId: ALICE_UID,
      dayOfWeek: 1,
      className: "X IPA 1",
      lessonHour: "1-2",
      startPeriod: 1,
      endPeriod: 2,
      subject: "Fisika",
      reminderHour: 8,
      reminderMinute: 30,
      reminderEnabled: true,
      notes: "Lab Fisika",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial toggle update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_1`).update({
      reminderEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Valid full edit update with period range up to 11
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_1`).update({
      dayOfWeek: 3,
      className: "X IPA 2",
      lessonHour: "9-11",
      startPeriod: 9,
      endPeriod: 11,
      subject: "Fisika Terapan",
      reminderHour: 15,
      reminderMinute: 15,
      reminderEnabled: true,
      notes: "Ruang 204",
      updatedAt: pastDate(500),
    })
  );

  // Reject endPeriod > 11
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_bad_period`).set({
      userId: ALICE_UID,
      dayOfWeek: 1,
      className: "X IPA 1",
      lessonHour: "10-12",
      startPeriod: 10,
      endPeriod: 12,
      subject: "",
      reminderHour: 15,
      reminderMinute: 0,
      reminderEnabled: true,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject endPeriod < startPeriod
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_reversed_period`).set({
      userId: ALICE_UID,
      dayOfWeek: 1,
      className: "X IPA 1",
      lessonHour: "4-2",
      startPeriod: 4,
      endPeriod: 2,
      subject: "",
      reminderHour: 10,
      reminderMinute: 0,
      reminderEnabled: true,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid dayOfWeek (8)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_bad_day`).set({
      userId: ALICE_UID,
      dayOfWeek: 8,
      className: "X IPA 1",
      lessonHour: "1",
      startPeriod: 1,
      endPeriod: 1,
      subject: "",
      reminderHour: 8,
      reminderMinute: 0,
      reminderEnabled: true,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid reminderHour (25)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_1`).update({
      reminderHour: 25,
      updatedAt: pastDate(200),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_ghost`).set({
      userId: ALICE_UID,
      dayOfWeek: 2,
      className: "X IPA 1",
      lessonHour: "1",
      startPeriod: 1,
      endPeriod: 1,
      subject: "",
      reminderHour: 7,
      reminderMinute: 30,
      reminderEnabled: true,
      notes: "",
      injected: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid create with Jam ke-0..1
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sch_zero`).set({
      userId: ALICE_UID,
      dayOfWeek: 1,
      className: "X IPA 1",
      lessonHour: "0-1",
      startPeriod: 0,
      endPeriod: 1,
      subject: "Upacara & Fisika",
      reminderHour: 7,
      reminderMinute: 45,
      reminderEnabled: true,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/schedules/sch_zero`).delete());

  // Delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/schedules/sch_1`).delete());
});

// --- 9. BELL SCHEDULE SETTINGS CRUD & BOUNDS ---

test("Bell Schedule Settings: owner CRUD (Jam ke-0..11 + 2 breaks) succeeds; >11 periods or invalid docId rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Valid create for bell_schedule including Jam ke-0 and Jam ke-1..11 (12 items) + 2 breaks
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).set({
      userId: ALICE_UID,
      maxPeriods: 11,
      periodSlots: [
        "0|06:45|07:00",
        "1|07:00|07:45",
        "2|07:45|08:30",
        "3|08:30|09:15",
        "4|09:30|10:15",
        "5|10:15|11:00",
        "6|11:00|11:45",
        "7|12:15|13:00",
        "8|13:00|13:45",
        "9|13:45|14:30",
        "10|14:30|15:15",
        "11|15:15|16:00",
      ],
      breakSlots: ["Istirahat 1|3|09:15|09:30", "Istirahat 2|6|11:45|12:15"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid read & partial update
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).get());
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).update({
      maxPeriods: 8,
      periodSlots: [
        "0|06:40|07:00",
        "1|07:00|07:40",
        "2|07:40|08:20",
        "3|08:20|09:00",
        "4|09:20|10:00",
        "5|10:00|10:40",
        "6|10:40|11:20",
        "7|11:50|12:30",
        "8|12:30|13:10",
      ],
      breakSlots: ["Istirahat 1|3|09:00|09:20", "Istirahat 2|6|11:20|11:50"],
      updatedAt: pastDate(1000),
    })
  );

  // Valid update with dayOverrides (Senin apel & Jumat 9 jam + Sholat Jumat)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).update({
      dayOverrides: [
        "1;10;1;0|07:00|07:45,1|07:45|08:30,2|08:30|09:15;Istirahat 1|3|10:00|10:15",
        "5;9;0;1|07:00|07:40,2|07:40|08:20,9|13:50|14:30;Istirahat 1|3|09:00|09:15,Istirahat 2 Sholat Jumat|6|11:15|12:45",
      ],
      updatedAt: pastDate(700),
    })
  );

  // Reject > 7 dayOverrides
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).update({
      dayOverrides: ["1", "2", "3", "4", "5", "6", "7", "8"],
      updatedAt: pastDate(600),
    })
  );

  // Reject maxPeriods > 11
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).update({
      maxPeriods: 12,
      updatedAt: pastDate(500),
    })
  );

  // Reject arbitrary settingId other than bell_schedule / general
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/other_doc`).set({
      userId: ALICE_UID,
      maxPeriods: 5,
      periodSlots: ["1|07:00|07:45"],
      breakSlots: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/bell_schedule`).delete());
});

// --- 10. GENERAL SETTINGS (MADRASAH & GURU PROFILE) CRUD & BOUNDS ---

test("General Settings: owner CRUD succeeds; oversized fields or ghost keys rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/general`).set({
      userId: ALICE_UID,
      schoolName: "MAN 1 Kota Bandung",
      schoolIdentifier: "20219234 / 131132730001",
      schoolAddress: "Jl. H. Alpi No. 40, Cijerah, Bandung",
      logoBase64: "sample_logo_base64_payload",
      principalName: "Drs. H. Ahmad Fauzi, M.Pd.",
      principalNip: "196805121995031002",
      teacherName: "Azizi Hikmah, S.Pd.",
      teacherNip: "199208142019032005",
      subjectTaught: "Fisika",
      classesTaught: "X IPA 1, X IPA 2, XI IPA 1",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/general`).get());

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/general`).update({
      schoolName: "MAN 1 Kota Bandung (Terakreditasi A)",
      schoolIdentifier: "20219234",
      schoolAddress: "Jl. H. Alpi No. 40, Bandung",
      logoBase64: "",
      principalName: "Drs. H. Ahmad Fauzi, M.Pd.",
      principalNip: "196805121995031002",
      teacherName: "Azizi Hikmah, S.Pd.",
      teacherNip: "199208142019032005",
      subjectTaught: "Fisika, Matematika",
      classesTaught: "X IPA 1, X IPA 2, XI IPA 1",
      subjectAssignments: [
        "Fisika|X IPA 1;X IPA 2",
        "Matematika|X IPA 1;XI IPA 1",
      ],
      academicYear: "2025/2026",
      semester: "Genap",
      updatedAt: pastDate(1000),
    })
  );

  // Reject oversized academicYear (> 25 chars)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/general`).update({
      academicYear: "2025/2026 ".repeat(4),
      updatedAt: pastDate(900),
    })
  );

  // Reject > 15 subjectAssignments
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/general`).update({
      subjectAssignments: Array.from({ length: 16 }, (_, i) => `Mapel ${i + 1}|X IPA 1`),
      updatedAt: pastDate(800),
    })
  );

  // Reject oversized schoolName (> 120 chars)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/general`).update({
      schoolName: "M".repeat(121),
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field on general settings
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/general`).update({
      role: "admin",
      updatedAt: pastDate(400),
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/general`).delete());
});

// --- 11. HOLIDAY SETTINGS (LIBUR PEKAN, TANGGAL MERAH, SEMESTER, KEGIATAN) ---

test("Holiday Settings: owner CRUD succeeds; bounds, ghost keys, and cross-user writes rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).set({
      userId: ALICE_UID,
      weeklyOffDays: [6, 7],
      entries: [
        "h1|2026-08-17|2026-08-17|NASIONAL|HUT RI ke-81|Upacara bendera tetap dilaksanakan",
        "h2|2026-06-15|2026-06-28|SEMESTER|Libur Akhir Semester Genap|Masuk kembali 29 Juni",
      ],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).get());

  // Cross-user read & write denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/holidays`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/settings/holidays`).update({
      weeklyOffDays: [7],
      updatedAt: pastDate(1000),
    })
  );

  // Valid update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).update({
      weeklyOffDays: [7],
      entries: [
        "h1|2026-08-17|2026-08-17|NASIONAL|HUT RI ke-81|Upacara bendera",
        "h3|2026-09-10|2026-09-10|KEGIATAN|Rapat Dinas Guru|Siswa belajar mandiri",
      ],
      updatedAt: pastDate(1000),
    })
  );

  // Reject out-of-range weeklyOffDays (0 or 8)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).update({
      weeklyOffDays: [8],
      updatedAt: pastDate(800),
    })
  );

  // Reject > 7 weeklyOffDays
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).update({
      weeklyOffDays: [1, 2, 3, 4, 5, 6, 7, 7],
      updatedAt: pastDate(700),
    })
  );

  // Reject > 100 entries
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).update({
      entries: Array.from({ length: 101 }, (_, i) => `h${i}|2026-08-17|2026-08-17|NASIONAL|Libur ${i}|`),
      updatedAt: pastDate(600),
    })
  );

  // Reject oversized entry string (> 300 chars)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).update({
      entries: ["X".repeat(301)],
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).update({
      extraFlag: true,
      updatedAt: pastDate(400),
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/settings/holidays`).delete());
});

// --- 12. TEACHER ALARMS (BERANGKAT, ABSENSI PUSAKA, SNOOZE 10 MENIT) ---

test("Teacher Alarms: owner CRUD succeeds; bounds, invalid category, ghost keys, and cross-user writes rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/alarms`).get());

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).set({
      userId: ALICE_UID,
      title: "Absensi Masuk Pusaka",
      category: "ABSEN_MASUK",
      hour: 6,
      minute: 45,
      activeDays: [1, 2, 3, 4, 5, 6],
      enabled: true,
      snoozeMinutes: 10,
      soundUri: "content://media/internal/audio/media/42",
      soundTitle: "Alarm Pagi",
      skipHolidays: true,
      vibrate: true,
      notes: "Buka aplikasi Pusaka Kemenag sebelum jam 07.00",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).update({
      enabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Valid partial toggle & update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).update({
      enabled: false,
      snoozeMinutes: 10,
      updatedAt: pastDate(1000),
    })
  );

  // Reject invalid snoozeMinutes (0 or 61)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).update({
      snoozeMinutes: 0,
      updatedAt: pastDate(800),
    })
  );

  // Reject invalid category
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).update({
      category: "INVALID_CAT",
      updatedAt: pastDate(700),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).update({
      isAdmin: true,
      updatedAt: pastDate(600),
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).delete());
});



