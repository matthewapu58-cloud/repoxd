const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_glow_123";
const BOB_UID = "bob_glow_456";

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

test("Unauthenticated access is denied across all user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("routines").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("mealPlans").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("goals").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("alarms").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("calendarEvents").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("chatMessages").get());
});

test("Owner can create and partially update UserProfile, while cross-user and invalid writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Sofía",
      age: 24,
      fitnessLevel: "INTERMEDIO",
      primaryGoal: "Glow-Up y Tonificación",
      glowFocusList: ["Ejercicio", "Skincare", "Hidratación"],
      streakDays: 0,
      totalWorkouts: 0,
      totalMinutes: 0,
      xpPoints: 0,
      waterGlassesToday: 0,
      lastWorkoutDate: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      waterGlassesToday: 4,
      xpPoints: 50,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject cross-user read & write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ age: 30, updatedAt: now }));
});

test("Owner can CRUD routines, mealPlans, goals, alarms, calendarEvents, and chatMessages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("routines").doc("routine_1").set({
      userId: ALICE_UID,
      title: "Rutina Glow Matutina",
      focusArea: "Cuerpo Completo",
      durationMinutes: 25,
      difficulty: "PRINCIPIANTE",
      caloriesEstimate: 210,
      glowHabits: ["Tomar 500ml de agua", "Protector solar"],
      exercises: [{ name: "Sentadillas", sets: 3, repsOrSeconds: "15 reps", durationSec: 45, restSec: 20, instruction: "Espalda recta" }],
      scheduledDays: ["LUN", "MIE", "VIE"],
      scheduledTime: "07:30",
      alarmEnabled: true,
      calendarSynced: true,
      calendarEventId: 101,
      completedCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject @DocumentId "id" key inside doc body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("routines").doc("routine_2").set({
      id: "routine_2",
      userId: ALICE_UID,
      title: "Bad Routine",
      focusArea: "Core",
      durationMinutes: 20,
      difficulty: "PRINCIPIANTE",
      caloriesEstimate: 150,
      glowHabits: [],
      exercises: [{ name: "Plancha" }],
      scheduledDays: ["MAR"],
      scheduledTime: "08:00",
      alarmEnabled: false,
      calendarSynced: false,
      calendarEventId: 0,
      completedCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mealPlans").doc("meal_1").set({
      userId: ALICE_UID,
      title: "Menú Glow Antioxidante",
      dailyCalories: 1900,
      waterTargetLiters: 2.5,
      glowNutrientsFocus: "Omega-3 y Vitamina C",
      meals: [{ mealType: "Desayuno", title: "Avena con frutos rojos", time: "08:30", calories: 420, description: "Avena, chía y arándanos", glowBenefit: "Antioxidantes para la piel" }],
      scheduledDate: "2026-11-27",
      calendarSynced: true,
      calendarEventId: 102,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("goals").doc("goal_1").set({
      userId: ALICE_UID,
      title: "Entrenar 4 veces por semana",
      category: "EJERCICIO",
      targetValue: 4,
      currentValue: 1,
      unit: "sesiones",
      targetDate: "2026-12-04",
      reminderTime: "07:00",
      alarmEnabled: true,
      calendarSynced: true,
      calendarEventId: 103,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alarms").doc("alarm_1").set({
      userId: ALICE_UID,
      label: "Empezar rutina GlowUp",
      alarmType: "RUTINA",
      hour: 7,
      minute: 30,
      daysOfWeek: [1, 3, 5],
      enabled: true,
      linkedRoutineId: "routine_1",
      calendarSynced: true,
      calendarEventId: 104,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("calendarEvents").doc("evt_1").set({
      userId: ALICE_UID,
      title: "Rutina Glow Matutina",
      description: "25 min · Cuerpo Completo",
      eventType: "RUTINA",
      dateIso: "2026-11-27",
      startTime: "07:30",
      durationMinutes: 25,
      completed: false,
      deviceCalendarEventId: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chatMessages").doc("msg_1").set({
      userId: ALICE_UID,
      sender: "USER",
      text: "Hola coach, arma mi rutina para hoy",
      viaVoiceCall: false,
      actionTag: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // List queries succeed for owner and fail for Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("routines").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("routines").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("goals").get());
});
