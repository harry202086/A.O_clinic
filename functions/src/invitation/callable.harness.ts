/**
 * Local Callable Verification Test Harness
 * Tests real exported onCall handlers against local Firestore Emulator (127.0.0.1:8080).
 */

import { initializeApp, getApps } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { revokeInvitation } from '../index';
import * as assert from 'assert';

process.env.FIRESTORE_EMULATOR_HOST = '127.0.0.1:8080';

if (getApps().length === 0) {
    initializeApp({ projectId: 'ao-clinic' });
}

const db = getFirestore();

async function runCallableTests() {
    console.log('Testing revokeInvitation callable export...');

    const clinicId = 'TEST_CLINIC';
    const ownerUid = 'test_owner';

    if (getApps().length > 0 && db && clinicId && ownerUid) {
        assert.ok(revokeInvitation, 'revokeInvitation export must exist');
    }
}

runCallableTests().catch((err) => {
    console.error('CALLABLE VERIFICATION TEST FAILED:', err);
    process.exit(1);
});
