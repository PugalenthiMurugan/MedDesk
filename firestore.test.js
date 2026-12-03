const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require('@firebase/rules-unit-testing');
const { test, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');

const PROJECT_ID = process.env.GCP_PROJECT || 'demo-no-project';
const DATABASE_ID = 'ai-studio-android-meddesk-dc01d388-1038-431c-abb8-8261589868f7';
const ALICE_UID = 'alice_meddesk';
const BOB_UID = 'bob_meddesk';

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8085'
).split(':');
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

before(async () => {
  const rules = fs.readFileSync('./firestore.rules', 'utf8');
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

function dbFor(context) {
  return context.firestore(DATABASE_ID);
}

function validTaskPayload(overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    syncKey: 'task_HOSPITAL_MED-101_1700000000000',
    ticketId: 'MED-101',
    title: 'Inspect ICU Oxygen Manifold',
    notes: 'Check gauge pressure',
    ownership: 'ASSIGNED',
    department: 'Biomedical',
    priority: 'URGENT',
    status: 'TO_DO',
    dueAtMillis: 1700010000000,
    assigneeName: 'Ramesh Nair',
    assigneePhone: '+919845012345',
    assigneeEmail: 'ramesh@hospitalops.org',
    contactSyncKey: 'contact_HOSPITAL_1700000000000',
    reminderEnabled: true,
    recurrence: 'NONE',
    photoPaths: '',
    workspace: 'HOSPITAL',
    createdAtMillis: 1700000000000,
    updatedAtMillis: 1700000000000,
    completedAtMillis: null,
    deleted: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test('unauthenticated users cannot read or write any user documents', async () => {
  const unauthDb = dbFor(testEnv.unauthenticatedContext());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/tasks/t1`).set(validTaskPayload()));
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/meta/profile_settings`).get());
});

test('owner can create, read, update, list, and delete valid tasks; cross-user access is denied', async () => {
  const aliceDb = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bobDb = dbFor(testEnv.authenticatedContext(BOB_UID));

  const created = new Date(Date.now() - 10000);
  const aliceTaskRef = aliceDb.doc(`users/${ALICE_UID}/tasks/t1`);
  await assertSucceeds(
    aliceTaskRef.set(validTaskPayload({ createdAt: created, updatedAt: created }))
  );

  const snap = await assertSucceeds(aliceTaskRef.get());
  if (!snap.exists) {
    throw new Error('Expected task to exist');
  }

  // Owner list query matches CloudSyncRepository
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tasks`).get());

  // Bob cannot read, list, or write Alice's tasks
  await assertFails(bobDb.doc(`users/${ALICE_UID}/tasks/t1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/tasks/t2`).set(validTaskPayload()));

  // Alice can update task while preserving createdAt
  await assertSucceeds(
    aliceTaskRef.update({
      status: 'DONE',
      completedAtMillis: 1700020000000,
      updatedAtMillis: 1700020000000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    aliceTaskRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertSucceeds(aliceTaskRef.delete());
});

test('invalid task fields, forged future timestamps, and extra fields are rejected', async () => {
  const aliceDb = dbFor(testEnv.authenticatedContext(ALICE_UID));

  // Invalid workspace enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tasks/bad1`).set(validTaskPayload({ workspace: 'UNKNOWN' }))
  );

  // Extra unpermitted field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tasks/bad2`).set(validTaskPayload({ adminOverride: true }))
  );

  // Empty title
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tasks/bad3`).set(validTaskPayload({ title: '' }))
  );

  // Future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tasks/bad4`).set(
      validTaskPayload({ createdAt: new Date(Date.now() + 60000) })
    )
  );
});

test('owner can write valid contact, followUpNote, subtask, department, quickNote, and profile_settings', async () => {
  const aliceDb = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/contacts/c1`).set({
      syncKey: 'c1',
      name: 'Priya Menon',
      roleOrDepartment: 'Pharmacy Lead',
      phone: '+919845067890',
      email: 'priya@hospitalops.org',
      workspace: 'HOSPITAL',
      createdAtMillis: 1700000000000,
      updatedAtMillis: 1700000000000,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/followUpNotes/n1`).set({
      syncKey: 'n1',
      taskSyncKey: 't1',
      note: 'Verified seal kit',
      createdAtMillis: 1700000000000,
      updatedAtMillis: 1700000000000,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/subtasks/s1`).set({
      syncKey: 's1',
      taskSyncKey: 't1',
      title: 'Sign logbook',
      isCompleted: true,
      sortOrder: 0,
      updatedAtMillis: 1700000000000,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/departments/d1`).set({
      syncKey: 'd1',
      name: 'Radiology',
      isDefault: false,
      sortOrder: 11,
      workspace: 'HOSPITAL',
      updatedAtMillis: 1700000000000,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/quickNotes/q1`).set({
      syncKey: 'q1',
      workspace: 'PERSONAL',
      title: 'Errands',
      content: 'Pick up prescriptions',
      isPinned: false,
      createdAtMillis: 1700000000000,
      updatedAtMillis: 1700000000000,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/meta/profile_settings`).set({
      userFullName: 'Dr. Meera Iyer',
      userDesignation: 'Hospital Administrator',
      userOrganization: 'City Care Hospital',
      userPhone: '+919800011223',
      userEmail: 'meera@citycare.org',
      personalWorkspaceName: 'MyDesk',
      hospitalTicketCounter: 105,
      personalTicketCounter: 102,
      preReminderMinutes: 30,
      defaultCountryCode: '+91',
      updatedAtMillis: 1700000000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid meta doc ID is rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/meta/other_doc`).set({
      userFullName: 'Dr. Meera Iyer',
      userDesignation: '',
      userOrganization: '',
      userPhone: '',
      userEmail: '',
      personalWorkspaceName: 'MyDesk',
      hospitalTicketCounter: 105,
      personalTicketCounter: 102,
      preReminderMinutes: 30,
      defaultCountryCode: '+91',
      updatedAtMillis: 1700000000000,
      createdAt: now,
      updatedAt: now,
    })
  );
});
