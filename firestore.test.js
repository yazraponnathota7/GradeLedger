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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(overrides = {}) {
  return {
    name: "Surya Ponna",
    studentId: "N210456",
    branch: "CSE",
    email: "ponnasurya8@gmail.com",
    autoSendEnabled: true,
    ...overrides,
  };
}

function validAcademicYears() {
  return [
    {
      id: 1,
      title: "E1 – 2026-27",
      sortOrder: 1,
      completed: false,
      sem1: {
        id: 11,
        academicYearId: 1,
        semesterNumber: 1,
        sgpaText: "9.15",
        sgpa: 9.15,
        completed: true,
        subjects: [
          {
            id: 101,
            semesterId: 11,
            name: "ALGORITHMS",
            lab: false,
            sortOrder: 0,
            mid1: "19",
            mid2: "20",
            mid3: "18",
            semMarks: "55",
            grade: "Ex",
          },
        ],
      },
      sem2: {
        id: 12,
        academicYearId: 1,
        semesterNumber: 2,
        sgpaText: "",
        completed: false,
        subjects: [],
      },
    },
  ];
}

function validCalculatorEntries() {
  return {
    "101": {
      credits: "4",
      grade: "Ex",
    },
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

test("Unauthenticated user: cannot read, create, update, or list workspaces", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      profile: validProfile(),
      academicYears: [],
      calculatorEntries: {},
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: valid workspace create, partial updates, and clean empty state succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Clean empty initial workspace
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      profile: validProfile({ name: "", studentId: "", branch: "", email: "", autoSendEnabled: false }),
      academicYears: [],
      calculatorEntries: {},
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update of academicYears & profile & calculatorEntries
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profile: validProfile(),
      academicYears: validAcademicYears(),
      calculatorEntries: validCalculatorEntries(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner single-doc read and user-scoped query succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").where("userId", "==", ALICE_UID).get()
  );
});

test("Authenticated user: cannot read, list, create, update, or delete another user's workspace", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      profile: validProfile({ name: "Bob" }),
      academicYears: [],
      calculatorEntries: {},
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("users").where("userId", "==", BOB_UID).get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: ALICE_UID,
      profile: validProfile(),
      academicYears: [],
      calculatorEntries: {},
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      profile: validProfile({ name: "Hijacked" }),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).delete());
});

test("Security bounds: reject shadow fields, tampered userId/createdAt, future timestamps, and oversized payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Shadow extra field on create rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      isAdmin: true,
      profile: validProfile(),
      academicYears: [],
      calculatorEntries: {},
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      profile: validProfile(),
      academicYears: [],
      calculatorEntries: {},
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      profile: validProfile(),
      academicYears: [],
      calculatorEntries: {},
      createdAt: created,
      updatedAt: created,
    })
  );

  // Tampering immutable createdAt or userId on update rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid profile type / oversized string rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      profile: validProfile({ name: "x".repeat(200) }),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Timetable and timetableSettings: merge updates succeed and invalid day keys or reminder bounds fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      profile: validProfile(),
      academicYears: validAcademicYears(),
      calculatorEntries: validCalculatorEntries(),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Merge timetable without touching profile/academicYears/calculatorEntries
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        timetable: {
          MONDAY: [
            { subject: "Maths", startTime: "09:00", endTime: "10:00", customReminderMinutes: 10 },
            { subject: "Free", startTime: "10:00", endTime: "11:00" },
          ],
          TUESDAY: [],
          WEDNESDAY: [],
          THURSDAY: [],
          FRIDAY: [],
          SATURDAY: [],
        },
        updatedAt: new Date(Date.now() - 1000),
      },
      { merge: true }
    )
  );

  // Merge timetableSettings (integer and null both valid)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        timetableSettings: { globalReminderMinutes: 15 },
        updatedAt: new Date(Date.now() - 900),
      },
      { merge: true }
    )
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        timetableSettings: { globalReminderMinutes: null },
        updatedAt: new Date(Date.now() - 800),
      },
      { merge: true }
    )
  );

  // Reject invalid day key (SUNDAY)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        timetable: { SUNDAY: [] },
        updatedAt: new Date(Date.now() - 700),
      },
      { merge: true }
    )
  );

  // Reject out-of-range reminder minutes
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        timetableSettings: { globalReminderMinutes: 999 },
        updatedAt: new Date(Date.now() - 600),
      },
      { merge: true }
    )
  );

  // Reject shadow field inside timetableSettings
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        timetableSettings: { globalReminderMinutes: 10, extra: true },
        updatedAt: new Date(Date.now() - 500),
      },
      { merge: true }
    )
  );
});

