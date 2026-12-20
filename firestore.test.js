const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_dealer_1";
const BOB_UID = "bob_dealer_2";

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

test("Unauthenticated user cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v1").set({
      userId: ALICE_UID,
      brand: "Volkswagen",
      model: "Golf",
      year: 2020,
      mileageKm: 72000,
      fuel: "Essence",
      originCountry: "DE",
      sellerType: "DEALER",
      askingPrice: 17500,
      negotiatedPrice: 16500,
      crmStatus: "TO_CONTACT",
      riskScore: 85,
      riskLevel: "LOW",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and partially update User profile and Vehicles matching Kotlin payload", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // User profile create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Nordine Pro",
      email: "dealer@example.com",
      defaultMarket: "BE",
      targetMarginPercent: 14.5,
      createdAt: now,
      updatedAt: now,
    })
  );

  // User profile update (only allowed keys)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultMarket: "DE",
      targetMarginPercent: 16.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Vehicle create without @DocumentId `id` field
  const vehicleRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("vehicles")
    .doc("veh_1");
  await assertSucceeds(
    vehicleRef.set({
      userId: ALICE_UID,
      brand: "BMW",
      model: "320d",
      version: "Touring M Sport",
      year: 2021,
      mileageKm: 88000,
      engine: "2.0d 190ch",
      fuel: "Diesel",
      powerHp: 190,
      gearbox: "Automatique",
      euroStandard: "Euro 6d",
      originCountry: "DE",
      location: "Aachen",
      sellerType: "DEALER",
      askingPrice: 23900,
      negotiatedPrice: 22500,
      resalePrudent: 26200,
      resaleRealistic: 27400,
      resaleAmbitious: 28900,
      travelCost: 150,
      transportCost: 450,
      registrationCost: 350,
      inspectionCost: 90,
      carPassCost: 12,
      repairCost: 600,
      cleaningCost: 150,
      adminCost: 80,
      sellingFees: 200,
      otherCost: 0,
      crmStatus: "NEGOTIATING",
      riskScore: 88,
      riskLevel: "LOW",
      equipment: ["LED", "CarPlay", "Attelage"],
      missingFields: ["vin"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update on vehicle
  await assertSucceeds(
    vehicleRef.update({
      crmStatus: "PURCHASED",
      finalPurchasePrice: 22400,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / @DocumentId `id` injection
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicles")
      .doc("veh_bad")
      .set({
        id: "veh_bad",
        userId: ALICE_UID,
        brand: "Audi",
        model: "A3",
        year: 2020,
        mileageKm: 50000,
        fuel: "Essence",
        originCountry: "BE",
        sellerType: "PRIVATE",
        askingPrice: 18000,
        negotiatedPrice: 17000,
        crmStatus: "TO_CONTACT",
        riskScore: 80,
        riskLevel: "LOW",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    vehicleRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notes")
      .doc("note_future")
      .set({
        userId: ALICE_UID,
        vehicleId: "veh_1",
        noteType: "NOTE",
        content: "Future timestamp test",
        createdAt: new Date(Date.now() + 120000),
        updatedAt: new Date(Date.now() + 120000),
      })
  );
});

test("Strict cross-user isolation across all subcollections", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("vehicles")
      .doc("bob_veh")
      .set({
        userId: BOB_UID,
        brand: "Mercedes",
        model: "A200",
        year: 2020,
        mileageKm: 64000,
        fuel: "Essence",
        originCountry: "BE",
        sellerType: "PRIVATE",
        askingPrice: 21000,
        negotiatedPrice: 20000,
        crmStatus: "TO_CONTACT",
        riskScore: 75,
        riskLevel: "MODERATE",
        createdAt: now,
        updatedAt: now,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("vehicles").doc("bob_veh").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("vehicles").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("vehicles")
      .doc("bob_veh")
      .update({ crmStatus: "SOLD", updatedAt: new Date(Date.now() - 1000) })
  );
});

test("Owner can write and list supporting collections (listings, comparables, risk, checks, expenses, transactions, documents, notes, notifications)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("listings").doc("l1").set({
      userId: ALICE_UID,
      vehicleId: "veh_1",
      sourcePlatform: "AutoScout24 BE",
      sourceFormat: "TEXT",
      rawContent: "VW Golf 8 GTI 2021 45000km 26900 EUR",
      extractionMode: "GEMINI",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("marketComparables")
      .doc("mc1")
      .set({
        userId: ALICE_UID,
        vehicleId: "veh_1",
        market: "BE",
        title: "BMW 320d Touring 2021",
        year: 2021,
        mileageKm: 85000,
        price: 27900,
        sourceName: "Import CSV utilisateur",
        importedDate: "2026-12-13",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("riskAssessments")
      .doc("ra1")
      .set({
        userId: ALICE_UID,
        vehicleId: "veh_1",
        vigilanceScore: 88,
        riskLevel: "LOW",
        recommendation: "PROCEED",
        detectedFlags: [],
        triggeredMotifs: [],
        pendingVerifications: ["Essai routier à réaliser"],
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicleChecks")
      .doc("chk1")
      .set({
        userId: ALICE_UID,
        vehicleId: "veh_1",
        checkKey: "vin_physical",
        label: "VIN vérifié sur le véhicule",
        completed: true,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp1").set({
      userId: ALICE_UID,
      vehicleId: "veh_1",
      category: "TRANSPORT",
      label: "Plateau Aachen -> Liège",
      amount: 450,
      country: "DE",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx1")
      .set({
        userId: ALICE_UID,
        vehicleId: "veh_1",
        txType: "PURCHASE",
        amount: 22400,
        counterparty: "Autohaus Aachen GmbH",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc1").set({
      userId: ALICE_UID,
      vehicleId: "veh_1",
      docType: "PHOTO",
      title: "Car-Pass_recto.jpg",
      uriString: "content://media/picker/1234",
      mimeType: "image/jpeg",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("n1").set({
      userId: ALICE_UID,
      vehicleId: "veh_1",
      noteType: "NEGOTIATION_NL",
      content: "Beste verkoper, is de wagen nog beschikbaar?",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notifications")
      .doc("notif1")
      .set({
        userId: ALICE_UID,
        vehicleId: "veh_1",
        severity: "INFO",
        title: "Rappel visite",
        message: "Confirmer rendez-vous vendeur à 14h",
        readFlag: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").get()
  );
});

test("All six sourcing markets (BE, NL, LU, FR, DE, ES) are accepted, others are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const user = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    user.set({
      userId: ALICE_UID,
      displayName: "Import NL",
      defaultMarket: "NL",
      targetMarginPercent: 15,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(user.update({ defaultMarket: "IT", updatedAt: new Date(Date.now() - 1000) }));

  const vehicle = (id, originCountry) => ({
    userId: ALICE_UID,
    brand: "Seat",
    model: "Leon",
    year: 2020,
    mileageKm: 70000,
    fuel: "Essence",
    originCountry,
    sellerType: "DEALER",
    askingPrice: 14000,
    negotiatedPrice: 0,
    crmStatus: "TO_CONTACT",
    riskScore: 80,
    riskLevel: "LOW",
    createdAt: now,
    updatedAt: now,
  });
  for (const code of ["ES", "LU", "NL"]) {
    await assertSucceeds(user.collection("vehicles").doc(`veh_${code}`).set(vehicle(`veh_${code}`, code)));
  }
  await assertFails(user.collection("vehicles").doc("veh_IT").set(vehicle("veh_IT", "IT")));

  await assertSucceeds(
    user.collection("marketComparables").doc("mc_lu").set({
      userId: ALICE_UID,
      vehicleId: "veh_LU",
      market: "LU",
      title: "Seat Leon 2020",
      year: 2020,
      mileageKm: 65000,
      price: 15900,
      sourceName: "Luxauto.lu",
      importedDate: "2026-12-19",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Signed-in users can read the backend listing mirror but cannot write it", async () => {
  const docId = "2dehands_m2478674161";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("autoflip_listings").doc(docId).set({
      id: "2dehands:m2478674161",
      source: "2dehands",
      sourceId: "m2478674161",
      title: "Volkswagen Golf 7",
      price: 14900,
      isActive: true,
      lastSeen: "2026-12-20T10:00:00+00:00",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("autoflip_listings").doc(docId).get());
  await assertSucceeds(
    aliceDb.collection("autoflip_listings").orderBy("lastSeen", "desc").limit(10).get()
  );
  await assertFails(aliceDb.collection("autoflip_listings").doc(docId).set({ title: "tampered" }));
  await assertFails(aliceDb.collection("autoflip_listings").doc(docId).delete());

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("autoflip_listings").doc(docId).get());
  await assertFails(unauthDb.collection("autoflip_listings").doc(docId).update({ title: "tampered" }));
});

test("Monetization: entitlement is owner-read-only and usage counters are owner-managed", async () => {
  const now = new Date(Date.now() - 1000);
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceUser = alice.collection("users").doc(ALICE_UID);
  const entitlementRef = aliceUser.collection("entitlements").doc("current");
  const usageRef = aliceUser.collection("usage").doc("2026-12-20");

  // The billing backend writes the plan (rules disabled here); clients can only read it.
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID)
      .collection("entitlements").doc("current")
      .set({ plan: "PRO", updatedAt: now });
  });
  await assertSucceeds(entitlementRef.get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("entitlements").doc("current").get()
  );
  await assertFails(entitlementRef.set({ plan: "BUSINESS", updatedAt: now }));

  const usage = {
    userId: ALICE_UID,
    dayKey: "2026-12-20",
    aiAnalyses: 1,
    negotiationDrafts: 0,
    alertChecks: 0,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(usageRef.set(usage));
  await assertSucceeds(usageRef.update({ aiAnalyses: 2, negotiationDrafts: 1, updatedAt: now }));
  await assertFails(usageRef.update({ aiAnalyses: 1, updatedAt: now }));
  await assertFails(usageRef.update({ userId: BOB_UID, updatedAt: now }));
  await assertFails(usageRef.set({ ...usage, aiAnalyses: -1 }));
  await assertFails(usageRef.set({ ...usage, negotiationDrafts: 5 }));
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("usage").doc("2026-12-20").set(usage)
  );
  // A client cannot delete its daily counter to reset the quota.
  await assertFails(usageRef.delete());
});
