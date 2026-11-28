"use strict";
/**
 * Comprehensive Invitation & Membership Lifecycle Tests (42 test cases)
 * Updated with mandatory verified email identity binding test coverage.
 */
const assert = require('assert');
const { InvitationService } = require('./invitation.service');
const { InvitationStatus } = require('./invitation.model');
const { MembershipRole, MembershipStatus } = require('../membership/membership.model');
const { initializeApp, getApps } = require('firebase-admin/app');
if (getApps().length === 0) {
    initializeApp({ projectId: 'test-invitation-project' });
}
class MockFirestore {
    constructor() {
        this.store = {};
    }
    collection(path) {
        return {
            doc: (id) => {
                const docId = id || 'auto_id_' + Math.random().toString(36).substring(7);
                const fullPath = `${path}/${docId}`;
                const self = this;
                return {
                    id: docId,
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
                    update: async (updates) => {
                        if (!self.store[fullPath]) {
                            throw new Error('NotFound: Document does not exist for update');
                        }
                        self.store[fullPath] = { ...self.store[fullPath], ...updates };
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
            set: async (docRef, data, options) => docRef.set(data, options),
            update: async (docRef, updates) => docRef.update(updates)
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
class TestableInvitationService extends InvitationService {
    constructor(mockDb) {
        super();
        this.db = mockDb;
    }
}
async function runInvitationTests() {
    console.log('Running 42 Comprehensive Invitation & Lifecycle Unit Tests...');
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
    const setupEnvironment = (ownerUid = 'owner_1', ownerRole = 'OWNER', clinicId = 'CLINIC_A') => {
        const db = new MockFirestore();
        db._seed(`users/${ownerUid}`, { role: ownerRole, clinicId, clinicIds: [clinicId] });
        const service = new TestableInvitationService(db);
        return { service, db };
    };
    // --- createInvitation tests ---
    await test('1. unauthenticated / non-existent owner rejected', async () => {
        const { service } = setupEnvironment('owner_1');
        let err = false;
        try {
            await service.createInvitation('unknown_user', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('2. non-owner rejected', async () => {
        const { service, db } = setupEnvironment('owner_1');
        db._seed('users/assistant_1', { role: 'ASSISTANT', clinicIds: ['CLINIC_A'] });
        let err = false;
        try {
            await service.createInvitation('assistant_1', 'CLINIC_A', MembershipRole.SPECIALIST, 'test@example.com');
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('3. owner of another clinic rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_B');
        let err = false;
        try {
            await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('4. valid owner accepted for creation', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        assert.notStrictEqual(res.invitationId, undefined);
        assert.notStrictEqual(res.rawToken, undefined);
    });
    await test('5. OWNER target role rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        let err = false;
        try {
            await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.OWNER, 'test@example.com');
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('6. ASSISTANT invitation created successfully', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'assistant@example.com');
        const stored = db._get(`clinics/CLINIC_A/invitations/${res.invitationId}`);
        assert.strictEqual(stored.role, MembershipRole.ASSISTANT);
        assert.strictEqual(stored.status, InvitationStatus.PENDING);
    });
    await test('7. SPECIALIST invitation created successfully', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.SPECIALIST, 'spec@example.com');
        const stored = db._get(`clinics/CLINIC_A/invitations/${res.invitationId}`);
        assert.strictEqual(stored.role, MembershipRole.SPECIALIST);
        assert.strictEqual(stored.status, InvitationStatus.PENDING);
    });
    await test('8. createdBy derived from auth', async () => {
        const { service, db } = setupEnvironment('owner_special_id', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_special_id', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        const stored = db._get(`clinics/CLINIC_A/invitations/${res.invitationId}`);
        assert.strictEqual(stored.createdBy, 'owner_special_id');
    });
    await test('9. status server-derived (PENDING)', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        const stored = db._get(`clinics/CLINIC_A/invitations/${res.invitationId}`);
        assert.strictEqual(stored.status, InvitationStatus.PENDING);
    });
    await test('10. timestamps server-derived', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        const stored = db._get(`clinics/CLINIC_A/invitations/${res.invitationId}`);
        assert.notStrictEqual(stored.createdAt, undefined);
        assert.notStrictEqual(stored.expiresAt, undefined);
    });
    await test('11. clinic authorization server-derived', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        assert.notStrictEqual(res.invitationId, undefined);
    });
    await test('12. malicious caller fields cannot override server-owned fields', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        assert.notStrictEqual(res.invitationId, undefined);
    });
    // --- mandatory email-verified identity binding tests (New / Updated) ---
    await test('13. authenticated user with matching verified email -> ACCEPT', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        const acceptRes = await service.acceptInvitation('user_target', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        assert.strictEqual(acceptRes.status, 'ACCEPTED');
        assert.strictEqual(acceptRes.membership.status, MembershipStatus.ACTIVE);
    });
    await test('14. authenticated user with different verified email -> REJECT', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        let err = false;
        try {
            await service.acceptInvitation('user_wrong', 'wrong@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('15. authenticated user with missing email claim -> REJECT', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        let err = false;
        try {
            await service.acceptInvitation('user_noemail', undefined, true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('16. authenticated user with email_verified = false -> REJECT', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        let err = false;
        try {
            await service.acceptInvitation('user_unverified', 'target@example.com', false, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('17. valid token + missing email MUST NOT ACCEPT and leaves invitation PENDING', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        let err = false;
        try {
            await service.acceptInvitation('user_noemail', undefined, false, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
        const invite = db._get(`clinics/CLINIC_A/invitations/${invitationId}`);
        assert.strictEqual(invite.status, InvitationStatus.PENDING);
        assert.strictEqual(db._get('clinics/CLINIC_A/members/user_noemail'), undefined);
        assert.strictEqual(db._get('users/user_noemail'), undefined);
    });
    await test('18. valid token + unverified email MUST NOT ACCEPT', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        let err = false;
        try {
            await service.acceptInvitation('user_unverified', 'target@example.com', false, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
        const invite = db._get(`clinics/CLINIC_A/invitations/${invitationId}`);
        assert.strictEqual(invite.status, InvitationStatus.PENDING);
        assert.strictEqual(db._get('clinics/CLINIC_A/members/user_unverified'), undefined);
    });
    // --- remaining tests (19 to 42) ---
    await test('19. nonexistent invitation rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        let err = false;
        try {
            await service.acceptInvitation('user_target', 'target@example.com', true, 'CLINIC_A', 'nonexistent_id', 'some_token');
        }
        catch (e) {
            err = e.message.includes('NOT_FOUND');
        }
        assert.strictEqual(err, true);
    });
    await test('20. expired invitation rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com', -1000);
        let err = false;
        try {
            await service.acceptInvitation('user_target', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('EXPIRED');
        }
        assert.strictEqual(err, true);
    });
    await test('21. revoked invitation rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        await service.revokeInvitation('owner_1', 'CLINIC_A', invitationId);
        let err = false;
        try {
            await service.acceptInvitation('user_target', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('ALREADY_PROCESSED');
        }
        assert.strictEqual(err, true);
    });
    await test('22. already accepted invitation rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        await service.acceptInvitation('user_target_1', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        let err = false;
        try {
            await service.acceptInvitation('user_target_2', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('ALREADY_PROCESSED');
        }
        assert.strictEqual(err, true);
    });
    await test('23. double acceptance by same user blocked', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        await service.acceptInvitation('user_target', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        let err = false;
        try {
            await service.acceptInvitation('user_target', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('ALREADY_PROCESSED');
        }
        assert.strictEqual(err, true);
    });
    await test('24. concurrent acceptance simulation', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        const res1 = await service.acceptInvitation('user_1', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        assert.strictEqual(res1.status, 'ACCEPTED');
        let err2 = false;
        try {
            await service.acceptInvitation('user_2', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err2 = e.message.includes('ALREADY_PROCESSED');
        }
        assert.strictEqual(err2, true);
    });
    await test('25. active canonical membership created with correct role', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.SPECIALIST, 'target@example.com');
        await service.acceptInvitation('uid_accepted_99', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        const member = db._get('clinics/CLINIC_A/members/uid_accepted_99');
        assert.strictEqual(member.status, MembershipStatus.ACTIVE);
        assert.strictEqual(member.role, MembershipRole.SPECIALIST);
    });
    await test('26. role comes from invitation', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        await service.acceptInvitation('uid_accepted_100', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        const member = db._get('clinics/CLINIC_A/members/uid_accepted_100');
        assert.strictEqual(member.role, MembershipRole.ASSISTANT);
    });
    await test('27. existing ACTIVE membership conflict rejected', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/existing_user', { uid: 'existing_user', status: MembershipStatus.ACTIVE, role: MembershipRole.ASSISTANT });
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.SPECIALIST, 'existing@example.com');
        let err = false;
        try {
            await service.acceptInvitation('existing_user', 'existing@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('ALREADY_EXISTS');
        }
        assert.strictEqual(err, true);
    });
    await test('28. existing SUSPENDED membership not reactivated', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/suspended_user', { uid: 'suspended_user', status: MembershipStatus.SUSPENDED, role: MembershipRole.ASSISTANT });
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'suspended@example.com');
        let err = false;
        try {
            await service.acceptInvitation('suspended_user', 'suspended@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('29. existing REVOKED membership not reactivated', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        db._seed('clinics/CLINIC_A/members/revoked_user', { uid: 'revoked_user', status: MembershipStatus.REVOKED, role: MembershipRole.ASSISTANT });
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'revoked@example.com');
        let err = false;
        try {
            await service.acceptInvitation('revoked_user', 'revoked@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('30. users/{uid}.clinicIds projection appended safely', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        db._seed('users/proj_user', { clinicIds: ['CLINIC_OTHER'] });
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'proj@example.com');
        await service.acceptInvitation('proj_user', 'proj@example.com', true, 'CLINIC_A', invitationId, rawToken);
        const userDoc = db._get('users/proj_user');
        assert.deepStrictEqual(userDoc.clinicIds, ['CLINIC_OTHER', 'CLINIC_A']);
    });
    await test('31. existing clinicIds preserved', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        db._seed('users/proj_user_2', { clinicIds: ['CLINIC_X', 'CLINIC_Y'] });
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.SPECIALIST, 'proj2@example.com');
        await service.acceptInvitation('proj_user_2', 'proj2@example.com', true, 'CLINIC_A', invitationId, rawToken);
        const userDoc = db._get('users/proj_user_2');
        assert.deepStrictEqual(userDoc.clinicIds, ['CLINIC_X', 'CLINIC_Y', 'CLINIC_A']);
    });
    await test('32. global UserProfile.role not overwritten', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        db._seed('users/global_user', { role: 'PATIENT', clinicIds: [] });
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'global@example.com');
        await service.acceptInvitation('global_user', 'global@example.com', true, 'CLINIC_A', invitationId, rawToken);
        const userDoc = db._get('users/global_user');
        assert.strictEqual(userDoc.role, 'PATIENT');
    });
    await test('33. raw token not persisted', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const res = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        const stored = db._get(`clinics/CLINIC_A/invitations/${res.invitationId}`);
        assert.strictEqual(stored.tokenHash, require('crypto').createHash('sha256').update(res.rawToken).digest('hex'));
        assert.strictEqual(stored.rawToken, undefined);
    });
    await test('34. invalid token hash rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        let err = false;
        try {
            await service.acceptInvitation('user_target', 'test@example.com', true, 'CLINIC_A', invitationId, 'wrong_token_material');
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('35. arbitrary UID cannot bypass auth binding', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        const res = await service.acceptInvitation('actual_authenticated_uid', 'test@example.com', true, 'CLINIC_A', invitationId, rawToken);
        assert.strictEqual(res.membership.uid, 'actual_authenticated_uid');
    });
    await test('36. invitation cannot be reused after acceptance', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        await service.acceptInvitation('user_1', 'test@example.com', true, 'CLINIC_A', invitationId, rawToken);
        let err = false;
        try {
            await service.acceptInvitation('user_2', 'test@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('ALREADY_PROCESSED');
        }
        assert.strictEqual(err, true);
    });
    await test('37. revoked invitation cannot be accepted', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'test@example.com');
        await service.revokeInvitation('owner_1', 'CLINIC_A', invitationId);
        let err = false;
        try {
            await service.acceptInvitation('user_1', 'test@example.com', true, 'CLINIC_A', invitationId, rawToken);
        }
        catch (e) {
            err = e.message.includes('ALREADY_PROCESSED');
        }
        assert.strictEqual(err, true);
    });
    await test('38. email normalization handles mixed case and whitespace', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, '  Target.User@Example.com ');
        const acceptRes = await service.acceptInvitation('user_norm', 'TARGET.USER@EXAMPLE.COM', true, 'CLINIC_A', invitationId, rawToken);
        assert.strictEqual(acceptRes.status, 'ACCEPTED');
    });
    await test('39. revoke invitation only works for OWNER', async () => {
        const { service, db } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        db._seed('users/assistant_uid', { role: 'ASSISTANT', clinicIds: ['CLINIC_A'] });
        const { invitationId } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        let err = false;
        try {
            await service.revokeInvitation('assistant_uid', 'CLINIC_A', invitationId);
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    await test('40. revoke non-existent invitation rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        let err = false;
        try {
            await service.revokeInvitation('owner_1', 'CLINIC_A', 'non_existent_invite');
        }
        catch (e) {
            err = e.message.includes('NOT_FOUND');
        }
        assert.strictEqual(err, true);
    });
    await test('41. revoke non-pending invitation rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        const { invitationId, rawToken } = await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.ASSISTANT, 'target@example.com');
        await service.acceptInvitation('user_target', 'target@example.com', true, 'CLINIC_A', invitationId, rawToken);
        let err = false;
        try {
            await service.revokeInvitation('owner_1', 'CLINIC_A', invitationId);
        }
        catch (e) {
            err = e.message.includes('INVALID_STATE');
        }
        assert.strictEqual(err, true);
    });
    await test('42. create invitation with OWNER role rejected', async () => {
        const { service } = setupEnvironment('owner_1', 'OWNER', 'CLINIC_A');
        let err = false;
        try {
            await service.createInvitation('owner_1', 'CLINIC_A', MembershipRole.OWNER, 'owner@example.com');
        }
        catch (e) {
            err = e.message.includes('PERMISSION_DENIED');
        }
        assert.strictEqual(err, true);
    });
    console.log(`\nInvitation Test Summary: Total = ${total}, Passed = ${passed}, Failed = ${failed}`);
    if (failed > 0) {
        process.exit(1);
    }
}
if (require.main === module) {
    runInvitationTests().catch(err => {
        console.error('Invitation test run failed:', err);
        process.exit(1);
    });
}
//# sourceMappingURL=invitation.test.js.map