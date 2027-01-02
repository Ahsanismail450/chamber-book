const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const fs = require('fs');
const { doc, getDoc, setDoc, updateDoc, collection, query, where, getDocs, serverTimestamp } = require('firebase/firestore');

const PROJECT_ID = 'gen-lang-client-0514883015';
const DATABASE_ID = 'ai-studio-android-chamberb-31fc4d02-bf33-4abb-b103-18d34660c40a';

(async () => {
  const testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules: fs.readFileSync('firestore.rules', 'utf8'),
      host: '127.0.0.1',
      port: 8085,
    },
  });

  try {
    const lawyerA = testEnv.authenticatedContext('lawyerA', {
      email: 'lawyera@example.com',
      email_verified: true,
    }).firestore();
    const lawyerB = testEnv.authenticatedContext('lawyerB', {
      email: 'lawyerb@example.com',
      email_verified: true,
    }).firestore();
    const admin = testEnv.authenticatedContext('adminUid', {
      email: 'ahsanismail675@gmail.com',
      email_verified: true,
    }).firestore();
    const spoofAdmin = testEnv.authenticatedContext('spoofUid', {
      email: 'ahsanismail675@gmail.com',
      email_verified: false,
    }).firestore();
    const unauth = testEnv.unauthenticatedContext().firestore();

    // 1. Unauthenticated denied
    await assertFails(getDoc(doc(unauth, 'users/lawyerA')));
    await assertFails(getDocs(collection(unauth, 'payment_requests')));

    // 2. Owner profile create + cross-user denied
    await assertSucceeds(setDoc(doc(lawyerA, 'users/lawyerA'), {
      uid: 'lawyerA',
      email: 'lawyera@example.com',
      displayName: 'Adv. Ahsan',
      lawyerName: 'Adv. Ahsan',
      role: 'OWNER',
      language: 'en',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));
    await assertFails(getDoc(doc(lawyerB, 'users/lawyerA')));

    // 3. Subscriptions are strictly admin-only write
    await assertFails(setDoc(doc(lawyerA, 'subscriptions/lawyerA'), {
      userId: 'lawyerA',
      planCode: 'PRO_ANNUAL',
      status: 'ACTIVE',
      seatLimit: 1,
      provider: 'DIRECT_MANUAL',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));
    await assertFails(setDoc(doc(spoofAdmin, 'subscriptions/lawyerA'), {
      userId: 'lawyerA',
      planCode: 'PRO_ANNUAL',
      status: 'ACTIVE',
      seatLimit: 1,
      provider: 'ADMIN_GRANT',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(setDoc(doc(admin, 'subscriptions/lawyerA'), {
      userId: 'lawyerA',
      planCode: 'PRO_MONTHLY',
      status: 'ACTIVE',
      seatLimit: 1,
      provider: 'DIRECT_MANUAL',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(getDoc(doc(lawyerA, 'subscriptions/lawyerA')));
    await assertFails(getDoc(doc(lawyerB, 'subscriptions/lawyerA')));

    // 4. Payment request flow
    await assertSucceeds(setDoc(doc(lawyerA, 'payment_requests/req_1'), {
      userId: 'lawyerA',
      userEmail: 'lawyera@example.com',
      userName: 'Adv. Ahsan',
      planCode: 'PRO_MONTHLY',
      amountPkr: 1499,
      method: 'JAZZCASH',
      referenceNo: 'JC-998877',
      proofNote: 'Paid from 0300-0000000',
      status: 'PENDING',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));
    await assertFails(updateDoc(doc(lawyerA, 'payment_requests/req_1'), {
      status: 'APPROVED',
      updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(getDocs(query(collection(lawyerA, 'payment_requests'), where('userId', '==', 'lawyerA'))));
    await assertFails(getDocs(collection(lawyerA, 'payment_requests')));
    await assertSucceeds(updateDoc(doc(admin, 'payment_requests/req_1'), {
      status: 'APPROVED',
      reviewedBy: 'ahsanismail675@gmail.com',
      reviewedAtMillis: Date.now(),
      updatedAt: serverTimestamp(),
    }));

    // 5. Private case sync per user
    await assertSucceeds(setDoc(doc(lawyerA, 'users/lawyerA/cases/c_30_12345'), {
      userId: 'lawyerA',
      caseNo: '12345',
      districtId: 30,
      districtName: 'Rawalpindi',
      caseUuid: 'abc-uuid-123',
      titleEn: 'State VS Ali',
      status: 'Pending',
      verificationState: 'SYNCED',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));
    await assertFails(getDoc(doc(lawyerB, 'users/lawyerA/cases/c_30_12345')));

    console.log('ALL FIRESTORE RULE TESTS PASSED');
  } finally {
    await testEnv.cleanup();
  }
})().catch((err) => {
  console.error(err);
  process.exit(1);
});
