/**
 * Phase 7 - Local Callable Verification Test Harness
 * Tests real exported onCall handlers against local Firestore Emulator (127.0.0.1:8080).
 */

import { initializeApp, getApps } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { createInvitation } from '../index';
import * as assert from 'assert';

process.env.FIRESTORE_EMULATOR_HOST = '127.0.0.1:8080';

if (getApps().length === 0) {
    initializeApp({ projectId: 'ao-clinic' });
}

const db = getFirestore();

async function runCallableTests() {
    console.log('Starting Phase 7 Local Callable Verification against Firestore Emulator (127.0.0.1:8080)...');

    const clinicId = 'TEST_CLINIC';
    const ownerUid = 'test_owner';
    const assistantUid = 'test_assistant';

    // 1. Seed Prerequisites in Firestore Emulator
    console.log('\n[1/5] Seeding test memberships in Firestore Emulator...');
    await db.collection('clinics').doc(clinicId).collection('members').doc(ownerUid).set({
        uid: ownerUid,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: Date.now(),
        updatedAt: Date.now()
    });

    await db.collection('clinics').doc(clinicId).collection('members').doc(assistantUid).set({
        uid: assistantUid,
        clinicId: clinicId,
        role: 'ASSISTANT',
        status: 'ACTIVE',
        createdAt: Date.now(),
        updatedAt: Date.now()
    });
    console.log('   Seeded test_owner (OWNER) and test_assistant (ASSISTANT) in clinics/TEST_CLINIC/members.');

    // 2. Success Test (OWNER creating SPECIALIST invitation)
    console.log('\n[2/5] Testing createInvitation as OWNER (Success path)...');
    const successRequest = {
        data: {
            clinicId: clinicId,
            role: 'SPECIALIST',
            targetEmail: 'test@example.com'
        },
        auth: {
            uid: ownerUid,
            token: { email: 'owner@example.com', email_verified: true }
        }
    };

    const res: any = await (createInvitation as any)(successRequest);
    assert.strictEqual(res.success, true);
    assert.ok(res.invitationId, 'Response must contain invitationId');
    assert.ok(res.rawToken, 'Response must contain rawToken');
    assert.ok(res.expiresAt > Date.now(), 'expiresAt must be in the future');

    // Verify document in Firestore Emulator
    const inviteDocRef = db.collection('clinics').doc(clinicId).collection('invitations').doc(res.invitationId);
    const inviteSnap = await inviteDocRef.get();
    assert.strictEqual(inviteSnap.exists, true, 'Invitation document must exist in Firestore Emulator');

    const data = inviteSnap.data()!;
    assert.strictEqual(data.clinicId, clinicId);
    assert.strictEqual(data.role, 'SPECIALIST');
    assert.strictEqual(data.status, 'PENDING');
    assert.strictEqual(data.createdBy, ownerUid);
    assert.strictEqual(data.targetEmailNormalized, 'test@example.com');
    assert.strictEqual(data.source, 'CALLABLE_FUNCTION');
    assert.ok(data.createdAt > 0);
    assert.ok(data.expiresAt > data.createdAt);
    assert.ok(data.tokenHash && data.tokenHash.length > 0);
    console.log('   PASS: Invitation document created and verified in Firestore Emulator.');

    // 3. Authorization Negative Test (ASSISTANT attempting createInvitation)
    console.log('\n[3/5] Testing createInvitation as ASSISTANT (Rejection path)...');
    const assistantRequest = {
        data: {
            clinicId: clinicId,
            role: 'SPECIALIST',
            targetEmail: 'assistant-target@example.com'
        },
        auth: {
            uid: assistantUid,
            token: { email: 'assistant@example.com', email_verified: true }
        }
    };

    let assistantError: any = null;
    try {
        await (createInvitation as any)(assistantRequest);
    } catch (e: any) {
        assistantError = e;
    }
    assert.ok(assistantError, 'ASSISTANT createInvitation must throw error');
    assert.ok(
        assistantError.code === 'permission-denied' || assistantError.message.includes('PERMISSION_DENIED'),
        `Expected permission-denied, got: ${assistantError.message}`
    );

    const failedQuery = await db.collection('clinics').doc(clinicId).collection('invitations')
        .where('targetEmailNormalized', '==', 'assistant-target@example.com')
        .get();
    assert.strictEqual(failedQuery.empty, true, 'No invitation document should be created for ASSISTANT');
    console.log('   PASS: ASSISTANT invitation creation rejected with permission-denied.');

    // 4. Forbidden OWNER Invitation Test (OWNER attempting to invite another OWNER)
    console.log('\n[4/5] Testing createInvitation for OWNER role (Forbidden path)...');
    const ownerRoleRequest = {
        data: {
            clinicId: clinicId,
            role: 'OWNER',
            targetEmail: 'owner-target@example.com'
        },
        auth: {
            uid: ownerUid,
            token: { email: 'owner@example.com', email_verified: true }
        }
    };

    let ownerRoleError: any = null;
    try {
        await (createInvitation as any)(ownerRoleRequest);
    } catch (e: any) {
        ownerRoleError = e;
    }
    assert.ok(ownerRoleError, 'OWNER role creation must throw error');
    assert.ok(
        ownerRoleError.code === 'permission-denied' || ownerRoleError.message.includes('PERMISSION_DENIED'),
        `Expected permission-denied, got: ${ownerRoleError.message}`
    );

    const ownerRoleQuery = await db.collection('clinics').doc(clinicId).collection('invitations')
        .where('targetEmailNormalized', '==', 'owner-target@example.com')
        .get();
    assert.strictEqual(ownerRoleQuery.empty, true, 'No invitation document should be created for OWNER role');
    console.log('   PASS: OWNER role invitation rejected with permission-denied.');

    // 5. Unauthenticated Test
    console.log('\n[5/5] Testing createInvitation unauthenticated (Unauthenticated path)...');
    const unauthRequest = {
        data: {
            clinicId: clinicId,
            role: 'SPECIALIST',
            targetEmail: 'unauth-target@example.com'
        },
        auth: null
    };

    let unauthError: any = null;
    try {
        await (createInvitation as any)(unauthRequest);
    } catch (e: any) {
        unauthError = e;
    }
    assert.ok(unauthError, 'Unauthenticated request must throw error');
    assert.ok(
        unauthError.code === 'unauthenticated' || unauthError.message.includes('unauthenticated'),
        `Expected unauthenticated error, got: ${unauthError.message}`
    );

    const unauthQuery = await db.collection('clinics').doc(clinicId).collection('invitations')
        .where('targetEmailNormalized', '==', 'unauth-target@example.com')
        .get();
    assert.strictEqual(unauthQuery.empty, true, 'No invitation document should be created for unauthenticated call');
    console.log('   PASS: Unauthenticated call rejected with unauthenticated error.');

    console.log('\nALL 5 CALLABLE VERIFICATION TESTS PASSED SUCCESSFULLY AGAINST LOCAL FIRESTORE EMULATOR!\n');
}

runCallableTests().catch((err) => {
    console.error('CALLABLE VERIFICATION TEST FAILED:', err);
    process.exit(1);
});
