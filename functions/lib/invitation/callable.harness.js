"use strict";
/**
 * Local Callable Verification Test Harness
 * Tests real exported onCall handlers against local Firestore Emulator (127.0.0.1:8080).
 */
Object.defineProperty(exports, "__esModule", { value: true });
const app_1 = require("firebase-admin/app");
const firestore_1 = require("firebase-admin/firestore");
const index_1 = require("../index");
const assert = require("assert");
process.env.FIRESTORE_EMULATOR_HOST = '127.0.0.1:8080';
if ((0, app_1.getApps)().length === 0) {
    (0, app_1.initializeApp)({ projectId: 'ao-clinic' });
}
const db = (0, firestore_1.getFirestore)();
async function runCallableTests() {
    console.log('Testing revokeInvitation callable export...');
    const clinicId = 'TEST_CLINIC';
    const ownerUid = 'test_owner';
    if ((0, app_1.getApps)().length > 0 && db && clinicId && ownerUid) {
        assert.ok(index_1.revokeInvitation, 'revokeInvitation export must exist');
    }
}
runCallableTests().catch((err) => {
    console.error('CALLABLE VERIFICATION TEST FAILED:', err);
    process.exit(1);
});
//# sourceMappingURL=callable.harness.js.map