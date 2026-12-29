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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "BautiDH",
    countryCode: "AR",
    bikeFrameId: "frame_enduro_alu",
    bikeForkId: "fork_dual_180",
    bikeBrakesId: "brakes_hydro_2p",
    bikeWheelsId: "wheels_dh_29",
    bikeCockpitId: "cockpit_alloy_780",
    bikeLiveryId: "livery_sol_patagonia",
    bestRankPoints: 1200,
    totalRuns: 5,
    coins: 2400,
    controlMode: "BUTTONS",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validLeaderboard(uid, trackId, ts) {
  return {
    userId: uid,
    riderName: "BautiDH",
    countryCode: "AR",
    trackId,
    bikeLabel: "Enduro Alu · Dual 180",
    timeMs: 68420,
    maxSpeedKmh: 82,
    airTimeMs: 4200,
    crashes: 0,
    score: 9450,
    liveryHex: "#FFB703",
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauth.collection("leaderboard").where("trackId", "==", "villa_31").get());
  await assertFails(unauth.collection("rooms").where("status", "==", "waiting").get());
});

test("Rider profile: owner CRUD works, cross-user & ghost fields blocked", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      bikeForkId: "fork_pro_203",
      coins: 1600,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user access
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ coins: 99999 }));
  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({ updatedAt: new Date(Date.now() + 60000) })
  );
  // Reject listing users collection
  await assertFails(alice.collection("users").get());
});

test("Leaderboard: filtered list works, spoofing another user blocked", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("leaderboard").doc(`${ALICE_UID}_villa_31`).set(validLeaderboard(ALICE_UID, "villa_31", ts))
  );
  // Filtered query allowed for any signed-in rider
  await assertSucceeds(bob.collection("leaderboard").where("trackId", "==", "villa_31").get());
  // Unfiltered query denied
  await assertFails(bob.collection("leaderboard").get());
  // Cross-user overwrite denied
  await assertFails(
    bob.collection("leaderboard").doc(`${ALICE_UID}_villa_31`).update({
      timeMs: 10000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Mismatched document ID denied
  await assertFails(
    bob.collection("leaderboard").doc(`fake_doc`).set(validLeaderboard(BOB_UID, "villa_31", ts))
  );
});

test("Multiplayer rooms, racer telemetry & voice clips enforce invariants", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("rooms").doc("room_ar1").set({
      hostUid: ALICE_UID,
      hostName: "BautiDH",
      name: "Descenso Villa 31",
      trackId: "villa_31",
      status: "waiting",
      maxPlayers: 6,
      memberUids: [ALICE_UID],
      playerCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob joins waiting room
  await assertSucceeds(
    bob.collection("rooms").doc("room_ar1").update({
      memberUids: [ALICE_UID, BOB_UID],
      playerCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob publishes his own racer state
  await assertSucceeds(
    bob.collection("rooms").doc("room_ar1").collection("racers").doc(BOB_UID).set({
      roomId: "room_ar1",
      userId: BOB_UID,
      riderName: "TotoAR",
      liveryHex: "#FF3B30",
      progress: 0.25,
      lateralOffset: -1.5,
      altitude: 42.0,
      speedKmh: 64,
      elapsedMs: 12000,
      airborne: false,
      finished: false,
      speaking: true,
      updatedAt: ts,
    })
  );

  // Bob cannot overwrite Alice's racer doc
  await assertFails(
    bob.collection("rooms").doc("room_ar1").collection("racers").doc(ALICE_UID).set({
      roomId: "room_ar1",
      userId: ALICE_UID,
      riderName: "Hijack",
      liveryHex: "#FF3B30",
      progress: 0.99,
      lateralOffset: 0.0,
      altitude: 1.0,
      speedKmh: 120,
      elapsedMs: 1000,
      airborne: false,
      finished: true,
      speaking: false,
      updatedAt: ts,
    })
  );

  // Filtered racers query succeeds
  await assertSucceeds(
    alice.collection("rooms").doc("room_ar1").collection("racers").where("roomId", "==", "room_ar1").get()
  );

  // Voice clip creation succeeds & updates rejected
  await assertSucceeds(
    alice.collection("rooms").doc("room_ar1").collection("voice").doc("clip_1").set({
      roomId: "room_ar1",
      senderUid: ALICE_UID,
      senderName: "BautiDH",
      audioEncoding: "mulaw8k",
      durationMs: 1500,
      audioBase64: "AAAAAAAAAAAAAAAAAAAAAA==",
      createdAt: ts,
    })
  );
  await assertFails(
    alice.collection("rooms").doc("room_ar1").collection("voice").doc("clip_1").update({
      durationMs: 2000,
    })
  );
  await assertSucceeds(
    bob.collection("rooms").doc("room_ar1").collection("voice").where("roomId", "==", "room_ar1").get()
  );
});
