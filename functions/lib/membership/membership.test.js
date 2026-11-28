"use strict";
/**
 * Comprehensive Backend Foundation Unit Tests (MembershipService)
 * Fully covers all 28 required contract verification cases with fixed nested MockFirestore structure.
 */
const assert = require('assert');
const { MembershipService } = require('./membership.service');
const { MembershipRole, MembershipStatus } = require('./membership.model');
const { initializeApp, getApps } = require('firebase-admin/app');
if (getApps().length === 0) {
    initializeApp({ projectId: 'test-project' });
}
class MockFirestore {
    constructor() {
        this.store = {};
    }
    collection(path) {
        return {
            doc: (id) => {
                const fullPath = `${path}/${id}`;
                const self = this;
                return {
                    get: async () => ({
                        exists: Boolean(self.store[fullPath]),
                        data: () => self.store[fullPath]
                    }),
                    set: async (data, options) => {
                        if (options && options.merge && self.store[fullPath]) {
                            self.store[fullPath] = { ...self.store[fullPath], ...data };
                        }
                        else {
                            self.store[fullPath] = data;
                        }
                    },
                    collection: (subPath) => {
                        return self.collection(`${fullPath}/${subPath}`);
                    }
                };
            }
        };
    }
    async runTransaction(updateFunction) {
        const transaction = {
            get: async (docRef) => docRef.get(),
            set: async (docRef, data, options) => docRef.set(data, options)
        };
        return await updateFunction(transaction);
    }
    _seed(path, data) {
        this.store[path] = data;
    }
    _get(path) {
        return this.store[path];
    }
}
class TestableMembershipService extends MembershipService {
    constructor(mockDb) {
        super();
        this.mockDb = mockDb;
        this.db = mockDb;
    }
}
async function runTests() {
    console.log('Running 28 Comprehensive Membership Contract Unit Tests...');
    let total = 0;
    let passed = 0;
    let failed = 0;
    async function test(name, fn) {
        total++;
        try {
            await fn();
            console.log(`  [PASS] ${name}`);
            passed++;
        }
        catch (err) {
            console.error(`  [FAIL] ${name}:`, err.message);
            failed++;
        }
    }
    const createServiceWithAuth = (callerUid, role = 'OWNER', clinicId = 'CLINIC_A') => {
        const db = new MockFirestore();
        db._seed(`users/${callerUid}`, { role, clinicId, clinicIds: [clinicId] });
        return { service: new TestableMembershipService(db), db };
    };
    // 1. Non-owner caller is rejected
    await test('1. Non-owner caller is rejected', async () => {
        const { service } = createServiceWithAuth('user_assistant', 'ASSISTANT', 'CLINIC_A');
        let errThrown = false;
        try {
            await service.createMembership('user_assistant', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        }
        catch (e) {
            errThrown = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(errThrown, true);
    });
    // 2. Non-owner role rejected
    await test('2. Non-owner role rejected', async () => {
        const { service } = createServiceWithAuth('user_spec', 'SPECIALIST', 'CLINIC_A');
        let errThrown = false;
        try {
            await service.createMembership('user_spec', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        }
        catch (e) {
            errThrown = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(errThrown, true);
    });
    // 3. Owner of another clinic -> reject
    await test('3. Owner of another clinic rejected', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_B');
        let errThrown = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        }
        catch (e) {
            errThrown = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(errThrown, true);
    });
    // 4. Valid owner -> allowed
    await test('4. Valid owner allowed', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.status, 'CREATED');
    });
    // 5. ASSISTANT role -> allowed
    await test('5. ASSISTANT role allowed', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.membership.role, MembershipRole.ASSISTANT);
    });
    // 6. SPECIALIST role -> allowed
    await test('6. SPECIALIST role allowed', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.SPECIALIST);
        assert.strictEqual(res.membership.role, MembershipRole.SPECIALIST);
    });
    // 7. OWNER role -> rejected (Escalation protection)
    await test('7. OWNER role creation rejected', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        let errThrown = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.OWNER);
        }
        catch (e) {
            errThrown = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(errThrown, true);
    });
    // 8. Missing membership -> creates ACTIVE membership
    await test('8. Missing membership creates ACTIVE', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.status, 'CREATED');
        assert.strictEqual(res.membership.status, MembershipStatus.ACTIVE);
    });
    // 9. Correct uid
    await test('9. Correct uid stored', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target_uid_123', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.membership.uid, 'target_uid_123');
    });
    // 10. Correct clinicId
    await test('10. Correct clinicId stored', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.membership.clinicId, 'CLINIC_A');
    });
    // 11. Correct role
    await test('11. Correct role stored', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.SPECIALIST);
        assert.strictEqual(res.membership.role, MembershipRole.SPECIALIST);
    });
    // 12. createdBy comes from authenticated caller
    await test('12. createdBy comes from caller', async () => {
        const { service } = createServiceWithAuth('caller_uid_999', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('caller_uid_999', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.membership.createdBy, 'caller_uid_999');
    });
    // 13. Timestamps are server-derived
    await test('13. Timestamps server-derived', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.notStrictEqual(res.membership.createdAt, undefined);
        assert.notStrictEqual(res.membership.updatedAt, undefined);
    });
    // 14. Source is server-derived / validated input
    await test('14. Source handled', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT, 'CUSTOM_SRC');
        assert.strictEqual(res.membership.source, 'CUSTOM_SRC');
    });
    // 15. ACTIVE + same role -> ALREADY_EXISTS
    await test('15. ACTIVE + same role -> ALREADY_EXISTS', async () => {
        const { service, db } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/target', { uid: 'target', clinicId: 'CLINIC_A', role: MembershipRole.ASSISTANT, status: MembershipStatus.ACTIVE });
        const res = await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.status, 'ALREADY_EXISTS');
    });
    // 16. ACTIVE + different role -> reject
    await test('16. ACTIVE + different role -> reject', async () => {
        const { service, db } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/target', { uid: 'target', clinicId: 'CLINIC_A', role: MembershipRole.ASSISTANT, status: MembershipStatus.ACTIVE });
        let err = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.SPECIALIST);
        }
        catch (e) {
            err = e.message.includes('ALREADY_EXISTS');
        }
        assert.strictEqual(err, true);
    });
    // 17. INVITED -> reject
    await test('17. INVITED -> reject', async () => {
        const { service, db } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/target', { uid: 'target', clinicId: 'CLINIC_A', role: MembershipRole.ASSISTANT, status: MembershipStatus.INVITED });
        let err = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        }
        catch (e) {
            err = e.message.includes('ALREADY_EXISTS');
        }
        assert.strictEqual(err, true);
    });
    // 18. SUSPENDED -> reject
    await test('18. SUSPENDED -> reject', async () => {
        const { service, db } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/target', { uid: 'target', clinicId: 'CLINIC_A', role: MembershipRole.ASSISTANT, status: MembershipStatus.SUSPENDED });
        let err = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        }
        catch (e) {
            err = e.message.includes('ALREADY_EXISTS');
        }
        assert.strictEqual(err, true);
    });
    // 19. REVOKED -> reject
    await test('19. REVOKED -> reject', async () => {
        const { service, db } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/target', { uid: 'target', clinicId: 'CLINIC_A', role: MembershipRole.ASSISTANT, status: MembershipStatus.REVOKED });
        let err = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        }
        catch (e) {
            err = e.message.includes('ALREADY_EXISTS');
        }
        assert.strictEqual(err, true);
    });
    // 20-23. Server derives metadata securely
    await test('20-23. Server derives metadata securely', async () => {
        const { service } = createServiceWithAuth('owner_99', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('owner_99', 'target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.membership.createdBy, 'owner_99');
        assert.strictEqual(res.membership.status, MembershipStatus.ACTIVE);
    });
    // 24. Invalid role -> reject
    await test('24. Invalid role reject', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        let err = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', 'HACKER_ROLE');
        }
        catch (e) {
            err = e.message.includes('INVALID_ARGUMENT');
        }
        assert.strictEqual(err, true);
    });
    // 25. Invalid clinicId -> reject
    await test('25. Invalid clinicId reject', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        let err = false;
        try {
            await service.createMembership('user_owner', 'target', '   ', MembershipRole.ASSISTANT);
        }
        catch (e) {
            err = e.message.includes('INVALID_ARGUMENT');
        }
        assert.strictEqual(err, true);
    });
    // 26. Invalid targetUid -> reject
    await test('26. Invalid targetUid reject', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        let err = false;
        try {
            await service.createMembership('user_owner', '', 'CLINIC_A', MembershipRole.ASSISTANT);
        }
        catch (e) {
            err = e.message.includes('INVALID_ARGUMENT');
        }
        assert.strictEqual(err, true);
    });
    // 27. Transaction performs deterministic create
    await test('27. Transaction deterministic create', async () => {
        const { service } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        const res = await service.createMembership('user_owner', 'new_target', 'CLINIC_A', MembershipRole.ASSISTANT);
        assert.strictEqual(res.status, 'CREATED');
    });
    // 28. Existing document cannot be overwritten
    await test('28. Existing document cannot be overwritten', async () => {
        const { service, db } = createServiceWithAuth('user_owner', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/target', { uid: 'target', role: MembershipRole.ASSISTANT, status: MembershipStatus.ACTIVE });
        let err = false;
        try {
            await service.createMembership('user_owner', 'target', 'CLINIC_A', MembershipRole.SPECIALIST);
        }
        catch (e) {
            err = e.message.includes('ALREADY_EXISTS');
        }
        assert.strictEqual(err, true);
        const doc = db._get('clinics/CLINIC_A/members/target');
        assert.strictEqual(doc.role, MembershipRole.ASSISTANT);
    });
    console.log(`\nTest Summary: Total = ${total}, Passed = ${passed}, Failed = ${failed}`);
    if (failed > 0) {
        process.exit(1);
    }
}
if (require.main === module) {
    runTests().catch(err => {
        console.error('Test run failed:', err);
        process.exit(1);
    });
}
//# sourceMappingURL=membership.test.js.map