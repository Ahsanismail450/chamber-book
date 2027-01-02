const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const fs = require('fs');
const { doc, getDoc, setDoc, updateDoc, collection, query, where, getDocs, serverTimestamp, writeBatch, arrayUnion, arrayRemove } = require('firebase/firestore');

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

    // 6. Chamber Pack Seat Management & Invite Codes
    const clerkC = testEnv.authenticatedContext('clerkC', {
      email: 'clerkc@example.com',
      email_verified: true,
    }).firestore();
    const wrongUserD = testEnv.authenticatedContext('wrongD', {
      email: 'wrongd@example.com',
      email_verified: true,
    }).firestore();

    // Free/Pro user cannot create a chamber without Chamber Pack quota
    await assertFails(setDoc(doc(lawyerB, 'chambers/ch_b'), {
      ownerUid: 'lawyerB',
      name: 'No Quota Chamber',
      seatLimit: 5,
      memberUids: ['lawyerB'],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));

    // Grant Chamber Pack (2 seats for testing full-seat enforcement) to lawyerA
    await assertSucceeds(updateDoc(doc(admin, 'subscriptions/lawyerA'), {
      planCode: 'CHAMBER_MONTHLY',
      status: 'ACTIVE',
      seatLimit: 2,
      updatedAt: serverTimestamp(),
    }));

    // Owner creates chamber + owner member doc atomically in a single WriteBatch
    const createBatch = writeBatch(lawyerA);
    createBatch.set(doc(lawyerA, 'chambers/ch_a'), {
      ownerUid: 'lawyerA',
      name: 'Ahsan Law Chamber',
      city: 'Rawalpindi',
      seatLimit: 2,
      memberUids: ['lawyerA'],
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    createBatch.set(doc(lawyerA, 'chambers/ch_a/members/lawyerA'), {
      uid: 'lawyerA',
      email: 'lawyera@example.com',
      displayName: 'Adv. Ahsan',
      role: 'OWNER',
      status: 'ACTIVE',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await assertSucceeds(createBatch.commit());

    // Non-member cannot read chamber metadata
    await assertFails(getDoc(doc(clerkC, 'chambers/ch_a')));
    await assertFails(getDoc(doc(unauth, 'chamber_invites/ABCD2345')));

    // Owner creates email-locked invite for clerkC
    const futureExpiry = Date.now() + 7 * 24 * 60 * 60 * 1000;
    await assertSucceeds(setDoc(doc(lawyerA, 'chamber_invites/CLRK2345'), {
      code: 'CLRK2345',
      chamberId: 'ch_a',
      chamberName: 'Ahsan Law Chamber',
      ownerUid: 'lawyerA',
      role: 'CLERK',
      inviteeEmail: 'clerkc@example.com',
      status: 'OPEN',
      expiresAtMillis: futureExpiry,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));

    // Wrong email cannot claim email-locked invite
    const wrongJoinBatch = writeBatch(wrongUserD);
    wrongJoinBatch.update(doc(wrongUserD, 'chambers/ch_a'), {
      memberUids: arrayUnion('wrongD'),
      lastJoinCode: 'CLRK2345',
      updatedAt: serverTimestamp(),
    });
    wrongJoinBatch.set(doc(wrongUserD, 'chambers/ch_a/members/wrongD'), {
      uid: 'wrongD',
      email: 'wrongd@example.com',
      displayName: 'Wrong User',
      role: 'CLERK',
      status: 'ACTIVE',
      joinCode: 'CLRK2345',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    wrongJoinBatch.update(doc(wrongUserD, 'chamber_invites/CLRK2345'), {
      status: 'CLAIMED',
      claimedByUid: 'wrongD',
      updatedAt: serverTimestamp(),
    });
    await assertFails(wrongJoinBatch.commit());

    // Cannot burn an invite code without actually joining the chamber
    await assertFails(updateDoc(doc(clerkC, 'chamber_invites/CLRK2345'), {
      status: 'CLAIMED',
      claimedByUid: 'clerkC',
      updatedAt: serverTimestamp(),
    }));

    // Valid clerkC joins atomically using invite code
    const joinBatch = writeBatch(clerkC);
    joinBatch.update(doc(clerkC, 'chambers/ch_a'), {
      memberUids: arrayUnion('clerkC'),
      lastJoinCode: 'CLRK2345',
      updatedAt: serverTimestamp(),
    });
    joinBatch.set(doc(clerkC, 'chambers/ch_a/members/clerkC'), {
      uid: 'clerkC',
      email: 'clerkc@example.com',
      displayName: 'Clerk Ali',
      role: 'CLERK',
      status: 'ACTIVE',
      joinCode: 'CLRK2345',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    joinBatch.update(doc(clerkC, 'chamber_invites/CLRK2345'), {
      status: 'CLAIMED',
      claimedByUid: 'clerkC',
      updatedAt: serverTimestamp(),
    });
    await assertSucceeds(joinBatch.commit());

    // Joined member can read chamber and team members list
    await assertSucceeds(getDoc(doc(clerkC, 'chambers/ch_a')));
    await assertSucceeds(getDocs(collection(clerkC, 'chambers/ch_a/members')));

    // Member cannot self-promote role; owner can switch CLERK -> ASSOCIATE
    await assertFails(updateDoc(doc(clerkC, 'chambers/ch_a/members/clerkC'), {
      role: 'ASSOCIATE',
      updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(doc(lawyerA, 'chambers/ch_a/members/clerkC'), {
      role: 'ASSOCIATE',
      updatedAt: serverTimestamp(),
    }));

    // Full-chamber enforcement: open invite cannot exceed seatLimit=2
    await assertSucceeds(setDoc(doc(lawyerA, 'chamber_invites/OPEN6789'), {
      code: 'OPEN6789',
      chamberId: 'ch_a',
      chamberName: 'Ahsan Law Chamber',
      ownerUid: 'lawyerA',
      role: 'ASSOCIATE',
      status: 'OPEN',
      expiresAtMillis: futureExpiry,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    }));
    const fullJoinBatch = writeBatch(wrongUserD);
    fullJoinBatch.update(doc(wrongUserD, 'chambers/ch_a'), {
      memberUids: arrayUnion('wrongD'),
      lastJoinCode: 'OPEN6789',
      updatedAt: serverTimestamp(),
    });
    fullJoinBatch.set(doc(wrongUserD, 'chambers/ch_a/members/wrongD'), {
      uid: 'wrongD',
      email: 'wrongd@example.com',
      displayName: 'Extra User',
      role: 'ASSOCIATE',
      status: 'ACTIVE',
      joinCode: 'OPEN6789',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    fullJoinBatch.update(doc(wrongUserD, 'chamber_invites/OPEN6789'), {
      status: 'CLAIMED',
      claimedByUid: 'wrongD',
      updatedAt: serverTimestamp(),
    });
    await assertFails(fullJoinBatch.commit());

    // Owner revokes invite
    await assertSucceeds(updateDoc(doc(lawyerA, 'chamber_invites/OPEN6789'), {
      status: 'REVOKED',
      updatedAt: serverTimestamp(),
    }));

    // Expired owner can still remove a member to free seats
    await assertSucceeds(updateDoc(doc(admin, 'subscriptions/lawyerA'), {
      status: 'EXPIRED',
      updatedAt: serverTimestamp(),
    }));
    const removeBatch = writeBatch(lawyerA);
    removeBatch.update(doc(lawyerA, 'chambers/ch_a'), {
      memberUids: arrayRemove('clerkC'),
      updatedAt: serverTimestamp(),
    });
    removeBatch.delete(doc(lawyerA, 'chambers/ch_a/members/clerkC'));
    await assertSucceeds(removeBatch.commit());

    console.log('ALL FIRESTORE RULE TESTS PASSED');
  } finally {
    await testEnv.cleanup();
  }
})().catch((err) => {
  console.error(err);
  process.exit(1);
});
