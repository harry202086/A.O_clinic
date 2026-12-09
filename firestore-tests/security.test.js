const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const fs = require('fs');
const path = require('path');

describe('AO Clinic Firestore Security Rules', () => {
  let testEnv;

  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: 'demo-ao-clinic',
      firestore: {
        rules: fs.readFileSync(path.resolve(__dirname, '../firestore.rules'), 'utf8'),
        host: '127.0.0.1',
        port: 8080
      }
    });
  });

  after(async () => {
    if (testEnv) {
      await testEnv.cleanup();
    }
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  const clinicId = 'clinic_12345678901234567890';
  const otherClinicId = 'clinic_98765432109876543210';

  const ownerAuth = { sub: 'owner_uid', email: 'owner@example.com', email_verified: true };
  const specAuth = { sub: 'spec_uid', email: 'spec@example.com', email_verified: true };
  const asstAuth = { sub: 'asst_uid', email: 'asst@example.com', email_verified: true };
  const receptAuth = { sub: 'recept_uid', email: 'recept@example.com', email_verified: true };
  const suspendedAuth = { sub: 'suspended_uid', email: 'suspended@example.com', email_verified: true };
  const revokedAuth = { sub: 'revoked_uid', email: 'revoked@example.com', email_verified: true };

  const otherOwnerAuth = { sub: 'other_owner_uid', email: 'other_owner@example.com', email_verified: true };
  const verifiedUserAuth = { sub: 'user_uid', email: 'user@example.com', email_verified: true };
  const unverifiedUserAuth = { sub: 'user_uid', email: 'user@example.com', email_verified: false };

  describe('1. Clinic Creation', () => {
    it('should succeed for authenticated user creating clinic with valid fields and OWNER membership in batch', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const batch = db.batch();

      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Test Clinic',
        ownerUid: ownerAuth.sub,
        createdAt: 1000,
        updatedAt: 1000
      });

      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: ownerAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });

      await assertSucceeds(batch.commit());
    });

    it('should fail creating clinic when user email is unverified (email_verified = false)', async () => {
      const db = testEnv.authenticatedContext(unverifiedUserAuth.sub, unverifiedUserAuth).firestore();
      const batch = db.batch();

      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Unverified Clinic',
        ownerUid: unverifiedUserAuth.sub,
        createdAt: 1000,
        updatedAt: 1000
      });

      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(unverifiedUserAuth.sub), {
        uid: unverifiedUserAuth.sub,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: unverifiedUserAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });

      await assertFails(batch.commit());
    });

    it('should succeed creating clinic when user email is verified (email_verified = true)', async () => {
      const db = testEnv.authenticatedContext(verifiedUserAuth.sub, verifiedUserAuth).firestore();
      const batch = db.batch();

      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Verified Clinic',
        ownerUid: verifiedUserAuth.sub,
        createdAt: 1000,
        updatedAt: 1000
      });

      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(verifiedUserAuth.sub), {
        uid: verifiedUserAuth.sub,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: verifiedUserAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });

      await assertSucceeds(batch.commit());
    });

    it('should succeed for full bootstrap batch including users document creation', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const batch = db.batch();

      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Full Bootstrap Clinic',
        ownerUid: ownerAuth.sub,
        createdAt: 1000,
        updatedAt: 1000
      });

      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: ownerAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });

      batch.set(db.collection('users').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        email: ownerAuth.email,
        createdAt: 1000,
        updatedAt: 1000
      });

      await assertSucceeds(batch.commit());
    });

    it('should succeed for full bootstrap batch updating users document with appended clinicId', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('users').doc(ownerAuth.sub).set({
          uid: ownerAuth.sub,
          email: ownerAuth.email,
          clinicIds: [],
          createdAt: 1000,
          updatedAt: 1000
        });
      });

      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const batch = db.batch();

      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Full Bootstrap Clinic 2',
        ownerUid: ownerAuth.sub,
        createdAt: 1000,
        updatedAt: 1000
      });

      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: ownerAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });

      batch.update(db.collection('users').doc(ownerAuth.sub), {
        clinicIds: [clinicId],
        updatedAt: 1000
      });

      await assertSucceeds(batch.commit());
    });

    it('should fail when unauthenticated', async () => {
      const db = testEnv.unauthenticatedContext().firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Test Clinic',
        ownerUid: 'some_uid',
        createdAt: 1000,
        updatedAt: 1000
      });
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc('some_uid'), {
        uid: 'some_uid',
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: 'some_uid',
        source: 'CLINIC_BOOTSTRAP'
      });
      await assertFails(batch.commit());
    });

    it('should fail when ownerUid does not match auth.uid', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Test Clinic',
        ownerUid: 'wrong_uid',
        createdAt: 1000,
        updatedAt: 1000
      });
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: ownerAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });
      await assertFails(batch.commit());
    });

    it('should fail when role is not OWNER', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Test Clinic',
        ownerUid: ownerAuth.sub,
        createdAt: 1000,
        updatedAt: 1000
      });
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        clinicId: clinicId,
        role: 'SPECIALIST',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: ownerAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });
      await assertFails(batch.commit());
    });

    it('should fail when clinicId is too short (< 20 chars)', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const shortId = 'short_id';
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(shortId), {
        id: shortId,
        name: 'Test Clinic',
        ownerUid: ownerAuth.sub,
        createdAt: 1000,
        updatedAt: 1000
      });
      batch.set(db.collection('clinics').doc(shortId).collection('members').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        clinicId: shortId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: ownerAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });
      await assertFails(batch.commit());
    });

    it('should fail when clinic is created without membership document', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).set({
          id: clinicId,
          name: 'Test Clinic',
          ownerUid: ownerAuth.sub,
          createdAt: 1000,
          updatedAt: 1000
        })
      );
    });

    it('should fail when extra fields are provided on clinic creation', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId), {
        id: clinicId,
        name: 'Test Clinic',
        ownerUid: ownerAuth.sub,
        createdAt: 1000,
        updatedAt: 1000,
        extraHackerField: true
      });
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub), {
        uid: ownerAuth.sub,
        clinicId: clinicId,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        createdBy: ownerAuth.sub,
        source: 'CLINIC_BOOTSTRAP'
      });
      await assertFails(batch.commit());
    });

    it('should fail when trying to create a new OWNER membership for an existing clinic (theft attempt)', async () => {
      // Seed existing clinic
      await testEnv.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        await db.collection('clinics').doc(clinicId).set({
          id: clinicId,
          name: 'Existing Clinic',
          ownerUid: ownerAuth.sub,
          createdAt: 1000,
          updatedAt: 1000
        });
      });

      const db = testEnv.authenticatedContext('hacker_uid', { sub: 'hacker_uid', email: 'hacker@example.com', email_verified: true }).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('members').doc('hacker_uid').set({
          uid: 'hacker_uid',
          clinicId: clinicId,
          role: 'OWNER',
          status: 'ACTIVE',
          createdAt: 1000,
          updatedAt: 1000,
          createdBy: 'hacker_uid',
          source: 'CLINIC_BOOTSTRAP'
        })
      );
    });
  });

  describe('2. Members Management', () => {
    beforeEach(async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        await db.collection('clinics').doc(clinicId).set({
          id: clinicId,
          name: 'Clinic A',
          ownerUid: ownerAuth.sub,
          createdAt: 1000,
          updatedAt: 1000
        });
        await db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub).set({
          uid: ownerAuth.sub,
          clinicId: clinicId,
          role: 'OWNER',
          status: 'ACTIVE',
          createdAt: 1000,
          updatedAt: 1000
        });
        await db.collection('clinics').doc(clinicId).collection('members').doc(asstAuth.sub).set({
          uid: asstAuth.sub,
          clinicId: clinicId,
          role: 'ASSISTANT',
          status: 'ACTIVE',
          createdAt: 1000,
          updatedAt: 1000
        });
        await db.collection('clinics').doc(clinicId).collection('members').doc(suspendedAuth.sub).set({
          uid: suspendedAuth.sub,
          clinicId: clinicId,
          role: 'ASSISTANT',
          status: 'SUSPENDED',
          createdAt: 1000,
          updatedAt: 1000
        });

        // Other clinic setup
        await db.collection('clinics').doc(otherClinicId).set({
          id: otherClinicId,
          name: 'Clinic B',
          ownerUid: otherOwnerAuth.sub,
          createdAt: 1000,
          updatedAt: 1000
        });
        await db.collection('clinics').doc(otherClinicId).collection('members').doc(otherOwnerAuth.sub).set({
          uid: otherOwnerAuth.sub,
          clinicId: otherClinicId,
          role: 'OWNER',
          status: 'ACTIVE',
          createdAt: 1000,
          updatedAt: 1000
        });
      });
    });

    it('should allow owner to update staff role and status', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertSucceeds(
        db.collection('clinics').doc(clinicId).collection('members').doc(asstAuth.sub).update({
          role: 'SPECIALIST',
          status: 'ACTIVE',
          updatedAt: 2000
        })
      );
    });

    it('should forbid owner from changing owner role', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub).update({
          role: 'ASSISTANT',
          updatedAt: 2000
        })
      );
    });

    it('should forbid owner from promoting a member to OWNER role', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('members').doc(asstAuth.sub).update({
          role: 'OWNER',
          status: 'ACTIVE',
          updatedAt: 2000
        })
      );
    });

    it('should allow owner to restore a REVOKED member to ACTIVE', async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        await context.firestore().collection('clinics').doc(clinicId).collection('members').doc(revokedAuth.sub).set({
          uid: revokedAuth.sub,
          clinicId: clinicId,
          role: 'ASSISTANT',
          status: 'REVOKED',
          createdAt: 1000,
          updatedAt: 1000
        });
      });

      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertSucceeds(
        db.collection('clinics').doc(clinicId).collection('members').doc(revokedAuth.sub).update({
          role: 'ASSISTANT',
          status: 'ACTIVE',
          updatedAt: 2000
        })
      );
    });

    it('should forbid member from editing self', async () => {
      const db = testEnv.authenticatedContext(asstAuth.sub, asstAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('members').doc(asstAuth.sub).update({
          role: 'OWNER',
          updatedAt: 2000
        })
      );
    });

    it('should forbid owner of another clinic from editing member', async () => {
      const db = testEnv.authenticatedContext(otherOwnerAuth.sub, otherOwnerAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('members').doc(asstAuth.sub).update({
          status: 'SUSPENDED',
          updatedAt: 2000
        })
      );
    });

    it('should forbid deleting any member document', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('members').doc(asstAuth.sub).delete()
      );
    });

    it('should allow SUSPENDED member to read own document but forbid reading patients', async () => {
      const db = testEnv.authenticatedContext(suspendedAuth.sub, suspendedAuth).firestore();
      await assertSucceeds(
        db.collection('clinics').doc(clinicId).collection('members').doc(suspendedAuth.sub).get()
      );
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('patients').get()
      );
    });
  });

  describe('3. Invitations & Acceptance', () => {
    const inviteId = 'inv_12345';
    beforeEach(async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        await db.collection('clinics').doc(clinicId).set({
          id: clinicId,
          name: 'Clinic A',
          ownerUid: ownerAuth.sub,
          createdAt: 1000,
          updatedAt: 1000
        });
        await db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub).set({
          uid: ownerAuth.sub,
          clinicId: clinicId,
          role: 'OWNER',
          status: 'ACTIVE',
          createdAt: 1000,
          updatedAt: 1000
        });
        await db.collection('clinics').doc(clinicId).collection('invitations').doc(inviteId).set({
          invitationId: inviteId,
          clinicId: clinicId,
          role: 'ASSISTANT',
          status: 'PENDING',
          targetEmailNormalized: verifiedUserAuth.email.toLowerCase(),
          expiresAt: Date.now() + 86400000,
          createdAt: 1000,
          createdBy: ownerAuth.sub,
          source: 'FIRESTORE_NATIVE'
        });
      });
    });

    it('should allow verified user with matching email to accept invitation in batch', async () => {
      const db = testEnv.authenticatedContext(verifiedUserAuth.sub, verifiedUserAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(verifiedUserAuth.sub), {
        uid: verifiedUserAuth.sub,
        clinicId: clinicId,
        invitationId: inviteId,
        role: 'ASSISTANT',
        status: 'ACTIVE',
        createdAt: 2000,
        updatedAt: 2000,
        source: 'INVITATION_ACCEPTANCE'
      });
      batch.update(db.collection('clinics').doc(clinicId).collection('invitations').doc(inviteId), {
        status: 'ACCEPTED',
        acceptedByUid: verifiedUserAuth.sub,
        acceptedAt: 2000
      });
      await assertSucceeds(batch.commit());
    });

    it('should fail invitation acceptance if user email is unverified', async () => {
      const db = testEnv.authenticatedContext(unverifiedUserAuth.sub, unverifiedUserAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(unverifiedUserAuth.sub), {
        uid: unverifiedUserAuth.sub,
        clinicId: clinicId,
        invitationId: inviteId,
        role: 'ASSISTANT',
        status: 'ACTIVE',
        createdAt: 2000,
        updatedAt: 2000,
        source: 'INVITATION_ACCEPTANCE'
      });
      batch.update(db.collection('clinics').doc(clinicId).collection('invitations').doc(inviteId), {
        status: 'ACCEPTED',
        acceptedByUid: unverifiedUserAuth.sub,
        acceptedAt: 2000
      });
      await assertFails(batch.commit());
    });

    it('should fail invitation acceptance if user email does not match target email', async () => {
      const wrongAuth = { sub: 'wrong_user', email: 'wrong@example.com', email_verified: true };
      const db = testEnv.authenticatedContext(wrongAuth.sub, wrongAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(wrongAuth.sub), {
        uid: wrongAuth.sub,
        clinicId: clinicId,
        invitationId: inviteId,
        role: 'ASSISTANT',
        status: 'ACTIVE',
        createdAt: 2000,
        updatedAt: 2000,
        source: 'INVITATION_ACCEPTANCE'
      });
      batch.update(db.collection('clinics').doc(clinicId).collection('invitations').doc(inviteId), {
        status: 'ACCEPTED',
        acceptedByUid: wrongAuth.sub,
        acceptedAt: 2000
      });
      await assertFails(batch.commit());
    });

    it('should fail invitation acceptance if invitation is expired', async () => {
      const expiredInviteId = 'inv_expired';
      await testEnv.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        await db.collection('clinics').doc(clinicId).collection('invitations').doc(expiredInviteId).set({
          invitationId: expiredInviteId,
          clinicId: clinicId,
          role: 'ASSISTANT',
          status: 'PENDING',
          targetEmailNormalized: verifiedUserAuth.email.toLowerCase(),
          expiresAt: Date.now() - 1000, // Expired
          createdAt: 1000,
          createdBy: ownerAuth.sub,
          source: 'FIRESTORE_NATIVE'
        });
      });

      const db = testEnv.authenticatedContext(verifiedUserAuth.sub, verifiedUserAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(verifiedUserAuth.sub), {
        uid: verifiedUserAuth.sub,
        clinicId: clinicId,
        invitationId: expiredInviteId,
        role: 'ASSISTANT',
        status: 'ACTIVE',
        createdAt: 2000,
        updatedAt: 2000,
        source: 'INVITATION_ACCEPTANCE'
      });
      batch.update(db.collection('clinics').doc(clinicId).collection('invitations').doc(expiredInviteId), {
        status: 'ACCEPTED',
        acceptedByUid: verifiedUserAuth.sub,
        acceptedAt: 2000
      });
      await assertFails(batch.commit());
    });

    it('should fail when creating invitation with OWNER role', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('invitations').doc('inv_owner').set({
          invitationId: 'inv_owner',
          clinicId: clinicId,
          role: 'OWNER',
          status: 'PENDING',
          targetEmailNormalized: 'target@example.com',
          expiresAt: Date.now() + 86400000,
          createdAt: Date.now(),
          createdBy: ownerAuth.sub,
          source: 'FIRESTORE_NATIVE'
        })
      );
    });

    it('should allow owner to cancel invitation', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      await assertSucceeds(
        db.collection('clinics').doc(clinicId).collection('invitations').doc(inviteId).update({
          status: 'CANCELLED',
          cancelledAt: 2000
        })
      );
    });

    it('should fail invitation acceptance if invitation status is already ACCEPTED', async () => {
      const alreadyAcceptedInviteId = 'inv_already_accepted';
      await testEnv.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        await db.collection('clinics').doc(clinicId).collection('invitations').doc(alreadyAcceptedInviteId).set({
          invitationId: alreadyAcceptedInviteId,
          clinicId: clinicId,
          role: 'ASSISTANT',
          status: 'ACCEPTED',
          targetEmailNormalized: verifiedUserAuth.email.toLowerCase(),
          expiresAt: Date.now() + 86400000,
          createdAt: 1000,
          createdBy: ownerAuth.sub,
          source: 'FIRESTORE_NATIVE'
        });
      });

      const db = testEnv.authenticatedContext(verifiedUserAuth.sub, verifiedUserAuth).firestore();
      const batch = db.batch();
      batch.set(db.collection('clinics').doc(clinicId).collection('members').doc(verifiedUserAuth.sub), {
        uid: verifiedUserAuth.sub,
        clinicId: clinicId,
        invitationId: alreadyAcceptedInviteId,
        role: 'ASSISTANT',
        status: 'ACTIVE',
        createdAt: 2000,
        updatedAt: 2000,
        source: 'INVITATION_ACCEPTANCE'
      });
      batch.update(db.collection('clinics').doc(clinicId).collection('invitations').doc(alreadyAcceptedInviteId), {
        status: 'ACCEPTED',
        acceptedByUid: verifiedUserAuth.sub,
        acceptedAt: 2000
      });
      await assertFails(batch.commit());
    });

    it('should fail updating an expired invitation directly', async () => {
      const expiredInviteId = 'inv_expired_direct';
      await testEnv.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        await db.collection('clinics').doc(clinicId).collection('invitations').doc(expiredInviteId).set({
          invitationId: expiredInviteId,
          clinicId: clinicId,
          role: 'ASSISTANT',
          status: 'PENDING',
          targetEmailNormalized: verifiedUserAuth.email.toLowerCase(),
          expiresAt: Date.now() - 1000, // Expired
          createdAt: 1000,
          createdBy: ownerAuth.sub,
          source: 'FIRESTORE_NATIVE'
        });
      });

      const db = testEnv.authenticatedContext(verifiedUserAuth.sub, verifiedUserAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('invitations').doc(expiredInviteId).update({
          status: 'ACCEPTED',
          acceptedByUid: verifiedUserAuth.sub,
          acceptedAt: 2000
        })
      );
    });

    it('should forbid regular authenticated user from reading invitations of another clinic', async () => {
      const otherAuth = { sub: 'unrelated_uid', email: 'unrelated@example.com', email_verified: true };
      const db = testEnv.authenticatedContext(otherAuth.sub, otherAuth).firestore();
      await assertFails(
        db.collection('clinics').doc(clinicId).collection('invitations').doc(inviteId).get()
      );
    });

    it('should allow fetching invitations by email via collectionGroup for matching email only', async () => {
      const db = testEnv.authenticatedContext(verifiedUserAuth.sub, verifiedUserAuth).firestore();
      await assertSucceeds(
        db.collectionGroup('invitations')
          .where('targetEmailNormalized', '==', verifiedUserAuth.email.toLowerCase())
          .where('status', '==', 'PENDING')
          .get()
      );

      await assertFails(
        db.collectionGroup('invitations')
          .where('targetEmailNormalized', '==', 'someoneelse@example.com')
          .where('status', '==', 'PENDING')
          .get()
      );
    });
  });

  describe('4. Regression Tests & Operational Collections', () => {
    beforeEach(async () => {
      await testEnv.withSecurityRulesDisabled(async (context) => {
        const db = context.firestore();
        // Setup Clinic A
        await db.collection('clinics').doc(clinicId).set({ id: clinicId, name: 'Clinic A', ownerUid: ownerAuth.sub, createdAt: 1000, updatedAt: 1000 });
        await db.collection('clinics').doc(clinicId).collection('members').doc(ownerAuth.sub).set({ uid: ownerAuth.sub, clinicId, role: 'OWNER', status: 'ACTIVE' });
        await db.collection('clinics').doc(clinicId).collection('members').doc(specAuth.sub).set({ uid: specAuth.sub, clinicId, role: 'SPECIALIST', status: 'ACTIVE' });
        await db.collection('clinics').doc(clinicId).collection('members').doc(asstAuth.sub).set({ uid: asstAuth.sub, clinicId, role: 'ASSISTANT', status: 'ACTIVE' });
        await db.collection('clinics').doc(clinicId).collection('members').doc(receptAuth.sub).set({ uid: receptAuth.sub, clinicId, role: 'RECEPTION', status: 'ACTIVE' });
        await db.collection('clinics').doc(clinicId).collection('members').doc(suspendedAuth.sub).set({ uid: suspendedAuth.sub, clinicId, role: 'ASSISTANT', status: 'SUSPENDED' });
        await db.collection('clinics').doc(clinicId).collection('members').doc(revokedAuth.sub).set({ uid: revokedAuth.sub, clinicId, role: 'ASSISTANT', status: 'REVOKED' });

        // Setup Clinic B (isolation test)
        await db.collection('clinics').doc(otherClinicId).set({ id: otherClinicId, name: 'Clinic B', ownerUid: otherOwnerAuth.sub, createdAt: 1000, updatedAt: 1000 });
        await db.collection('clinics').doc(otherClinicId).collection('members').doc(otherOwnerAuth.sub).set({ uid: otherOwnerAuth.sub, clinicId: otherClinicId, role: 'OWNER', status: 'ACTIVE' });
      });
    });

    const collections = [
      { name: 'patients', memberRead: true, ownerOnlyWrite: false },
      { name: 'appointments', memberRead: true, ownerOnlyWrite: false },
      { name: 'visits', memberRead: true, ownerOnlyWrite: false },
      { name: 'tooth_records', memberRead: false, ownerOnlyWrite: false }, // Specialist or Owner
      { name: 'ledger_entries', memberRead: false, ownerOnlyWrite: false }, // Owner read, Member create
      { name: 'lab_orders', memberRead: true, ownerOnlyWrite: false },
      { name: 'expenses', memberRead: false, ownerOnlyWrite: true }, // Owner only
      { name: 'price_list', memberRead: false, ownerOnlyWrite: true } // Owner only
    ];

    it('should allow OWNER full access to all collections in own clinic', async () => {
      const db = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      for (const col of collections) {
        const docRef = db.collection('clinics').doc(clinicId).collection(col.name).doc('doc_1');
        if (col.name === 'ledger_entries') {
          await assertSucceeds(docRef.set({ clinicId, patientId: 'p1', type: 'PAYMENT', amount: 100 }), `OWNER write to ${col.name}`);
        } else {
          await assertSucceeds(docRef.set({ clinicId, sample: 'data' }), `OWNER write to ${col.name}`);
        }
        await assertSucceeds(docRef.get(), `OWNER read from ${col.name}`);
        await assertSucceeds(docRef.delete(), `OWNER delete from ${col.name}`);
      }
    });

    it('should correctly enforce SPECIALIST role permissions across collections', async () => {
      const db = testEnv.authenticatedContext(specAuth.sub, specAuth).firestore();

      // Allowed read/write: patients, appointments, visits, tooth_records, lab_orders
      for (const colName of ['patients', 'appointments', 'visits', 'tooth_records', 'lab_orders']) {
        const docRef = db.collection('clinics').doc(clinicId).collection(colName).doc('doc_spec');
        await assertSucceeds(docRef.set({ clinicId, data: 'spec' }), `SPECIALIST set ${colName}`);
        await assertSucceeds(docRef.get(), `SPECIALIST get ${colName}`);
        await assertFails(docRef.delete(), `SPECIALIST delete ${colName}`); // Only OWNER deletes
      }

      // ledger_entries: create with valid data allowed, read allowed
      const ledgerRef = db.collection('clinics').doc(clinicId).collection('ledger_entries').doc('doc_spec_ledger');
      await assertSucceeds(ledgerRef.set({ clinicId, patientId: 'p1', type: 'PAYMENT', amount: 100 }), 'SPECIALIST create ledger_entries');
      await assertSucceeds(ledgerRef.get(), 'SPECIALIST read ledger_entries');

      // expenses & price_list: all forbidden
      for (const colName of ['expenses', 'price_list']) {
        const docRef = db.collection('clinics').doc(clinicId).collection(colName).doc('doc_spec_priv');
        await assertFails(docRef.get(), `SPECIALIST read ${colName}`);
        await assertFails(docRef.set({ clinicId, val: 1 }), `SPECIALIST write ${colName}`);
      }
    });

    it('should enforce negative amount rules on ledger_entries (cases a-i)', async () => {
      const dbOwner = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const dbSpec = testEnv.authenticatedContext(specAuth.sub, specAuth).firestore();
      const dbAsst = testEnv.authenticatedContext(asstAuth.sub, asstAuth).firestore();

      // a. OWNER, amount -500, plain id: succeeds.
      const refA = dbOwner.collection('clinics').doc(clinicId).collection('ledger_entries').doc('ledger_a');
      await assertSucceeds(refA.set({ clinicId, patientId: 'p1', type: 'REFUND', amount: -500 }), 'a. OWNER negative amount plain id');

      // b. SPECIALIST, amount -500, plain id: succeeds.
      const refB = dbSpec.collection('clinics').doc(clinicId).collection('ledger_entries').doc('ledger_b');
      await assertSucceeds(refB.set({ clinicId, patientId: 'p1', type: 'REFUND', amount: -500 }), 'b. SPECIALIST negative amount plain id');

      // c. ASSISTANT, amount -500, plain id: fails.
      const refC = dbAsst.collection('clinics').doc(clinicId).collection('ledger_entries').doc('ledger_c');
      await assertFails(refC.set({ clinicId, patientId: 'p1', type: 'PAYMENT', amount: -500 }), 'c. ASSISTANT negative amount plain id');

      // d. ASSISTANT, amount -500, id starting REV_: fails.
      const refD = dbAsst.collection('clinics').doc(clinicId).collection('ledger_entries').doc('REV_ledger_d');
      await assertFails(refD.set({ clinicId, patientId: 'p1', type: 'PAYMENT', amount: -500 }), 'd. ASSISTANT negative amount REV_ id');

      // e. OWNER writes a valid PAYMENT, then a byte-identical retry: succeeds.
      const refE = dbOwner.collection('clinics').doc(clinicId).collection('ledger_entries').doc('ledger_e');
      const payloadE = { clinicId, patientId: 'p1', type: 'PAYMENT', amount: 100 };
      await assertSucceeds(refE.set(payloadE), 'e. OWNER create PAYMENT');
      await assertSucceeds(refE.set(payloadE), 'e. OWNER byte-identical retry');

      // f. OWNER creates a CHARGE then updates its amount to -500: fails.
      const refF = dbOwner.collection('clinics').doc(clinicId).collection('ledger_entries').doc('ledger_f');
      await assertSucceeds(refF.set({ clinicId, patientId: 'p1', type: 'CHARGE', amount: 100 }), 'f. OWNER create CHARGE');
      await assertFails(refF.update({ amount: -500 }), 'f. OWNER update CHARGE amount to negative');

      // g. OWNER creates id REV_proc_1, type CHARGE, amount -500: succeeds.
      const refG = dbOwner.collection('clinics').doc(clinicId).collection('ledger_entries').doc('REV_proc_1');
      await assertSucceeds(refG.set({ clinicId, patientId: 'p1', type: 'CHARGE', amount: -500 }), 'g. OWNER create REV_ CHARGE');

      // h. OWNER creates id REV_dsc_1, type DISCOUNT, amount -500: succeeds.
      const refH = dbOwner.collection('clinics').doc(clinicId).collection('ledger_entries').doc('REV_dsc_1');
      await assertSucceeds(refH.set({ clinicId, patientId: 'p1', type: 'DISCOUNT', amount: -500 }), 'h. OWNER create REV_ DISCOUNT');

      // i. OWNER creates id REV_proc_2, type CHARGE, amount -500, then updates it to amount -600: succeeds.
      const refI = dbOwner.collection('clinics').doc(clinicId).collection('ledger_entries').doc('REV_proc_2');
      await assertSucceeds(refI.set({ clinicId, patientId: 'p1', type: 'CHARGE', amount: -500 }), 'i. OWNER create REV_ CHARGE for update');
      await assertSucceeds(refI.update({ amount: -600 }), 'i. OWNER update REV_ CHARGE to negative amount');
    });

    it('should correctly enforce ASSISTANT & RECEPTION role permissions across collections', async () => {
      const dbAsst = testEnv.authenticatedContext(asstAuth.sub, asstAuth).firestore();
      const dbRecept = testEnv.authenticatedContext(receptAuth.sub, receptAuth).firestore();

      const staff = [
        { role: 'ASSISTANT', db: dbAsst, id: 'asst' },
        { role: 'RECEPTION', db: dbRecept, id: 'recept' }
      ];

      for (const member of staff) {
        const db = member.db;
        const uid = member.id;

        // Patients & Appointments: read, create, update allowed
        for (const colName of ['patients', 'appointments']) {
          const docRef = db.collection('clinics').doc(clinicId).collection(colName).doc(`doc_staff_${uid}`);
          await assertSucceeds(docRef.set({ clinicId, name: 'Test' }), `${member.role} set ${colName}`);
          await assertSucceeds(docRef.get(), `${member.role} get ${colName}`);
          await assertFails(docRef.delete(), `${member.role} delete ${colName}`);
        }

        // Visits: read and create allowed, update/delete forbidden
        const visitRef = db.collection('clinics').doc(clinicId).collection('visits').doc(`doc_visit_${uid}`);
        await assertSucceeds(visitRef.set({ clinicId, note: 'new' }), `${member.role} create visit`);
        await assertSucceeds(visitRef.get(), `${member.role} get visit`);

        // Pre-populate visit for update test
        const visitExistId = `doc_visit_exist_${uid}`;
        await testEnv.withSecurityRulesDisabled(async (context) => {
          await context.firestore().collection('clinics').doc(clinicId).collection('visits').doc(visitExistId).set({ clinicId, note: 'old' });
        });
        await assertFails(db.collection('clinics').doc(clinicId).collection('visits').doc(visitExistId).update({ note: 'updated' }), `${member.role} update visit`);

        // Tooth_records & Expenses & Price_list: forbidden completely
        for (const colName of ['tooth_records', 'expenses', 'price_list']) {
          const docRef = db.collection('clinics').doc(clinicId).collection(colName).doc(`doc_blocked_${uid}`);
          await assertFails(docRef.get(), `${member.role} get ${colName}`);
          await assertFails(docRef.set({ clinicId, x: 1 }), `${member.role} set ${colName}`);
        }

        // Lab_orders: read allowed, create/update forbidden
        const labRef = db.collection('clinics').doc(clinicId).collection('lab_orders').doc(`doc_lab_${uid}`);
        await assertSucceeds(labRef.get(), `${member.role} get lab_orders`);
        await assertFails(labRef.set({ clinicId, test: 'blood' }), `${member.role} create lab_orders`);
      }
    });

    it('should enforce cross-clinic isolation (Clinic B owner cannot access Clinic A data)', async () => {
      const db = testEnv.authenticatedContext(otherOwnerAuth.sub, otherOwnerAuth).firestore();
      for (const col of collections) {
        const docRef = db.collection('clinics').doc(clinicId).collection(col.name).doc('doc_1');
        await assertFails(docRef.get(), `Cross-clinic read from ${col.name}`);
        await assertFails(docRef.set({ clinicId, sample: 'data' }), `Cross-clinic write to ${col.name}`);
      }
    });

    it('should forbid SUSPENDED and REVOKED members from accessing operational collections', async () => {
      const suspDb = testEnv.authenticatedContext(suspendedAuth.sub, suspendedAuth).firestore();
      const revDb = testEnv.authenticatedContext(revokedAuth.sub, revokedAuth).firestore();

      for (const col of collections) {
        await assertFails(suspDb.collection('clinics').doc(clinicId).collection(col.name).doc('doc_1').get(), `SUSPENDED read ${col.name}`);
        await assertFails(revDb.collection('clinics').doc(clinicId).collection(col.name).doc('doc_1').get(), `REVOKED read ${col.name}`);
      }
    });

    it('should harden audit_logs create path with strict validation, allow cases and deny cases', async () => {
      const dbAsst = testEnv.authenticatedContext(asstAuth.sub, asstAuth).firestore();
      const dbOwner = testEnv.authenticatedContext(ownerAuth.sub, ownerAuth).firestore();
      const dbSpec = testEnv.authenticatedContext(specAuth.sub, specAuth).firestore();

      const baseLog = {
        id: 'aud_1',
        clinicId: clinicId,
        doctorId: asstAuth.sub,
        doctorName: 'Assistant',
        patientId: 'p1',
        action: 'LAB_ORDER_CREATED',
        entityType: 'LAB_ORDER',
        entityId: 'lab_1',
        oldValue: null,
        newValue: 'New',
        timestamp: Date.now(),
        deviceName: 'TestDevice',
        version: 0
      };

      // 4 Allow cases (original):
      // 1. Assistant writes a valid row
      await assertSucceeds(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_1').set(baseLog),
        'audit_logs allow create for assistant with valid fields and own doctorId'
      );

      // 2. Owner writes a valid row
      const ownerLog = Object.assign({}, baseLog, { id: 'aud_owner', doctorId: ownerAuth.sub, action: 'RECORD_PAYMENT' });
      await assertSucceeds(
        dbOwner.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_owner').set(ownerLog),
        'audit_logs allow create for owner with valid fields and own doctorId'
      );

      // 3. Doctor/Specialist writes a valid row
      const specLog = Object.assign({}, baseLog, { id: 'aud_spec', doctorId: specAuth.sub, action: 'ACTIVATE_PROCEDURE' });
      await assertSucceeds(
        dbSpec.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_spec').set(specLog),
        'audit_logs allow create for specialist with valid fields and own doctorId'
      );

      // 4. SYSTEM case
      const systemLog = Object.assign({}, baseLog, { id: 'aud_system', doctorId: 'SYSTEM', action: 'SOFT_DELETE_REVERSAL' });
      await assertSucceeds(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_system').set(systemLog),
        'audit_logs allow create for SYSTEM actor with allowed action'
      );

      // Additional Allow cases for interpolated action families & empty doctorId (historical re-push):
      const interpActions = [
        'PATIENT_CONDITION_RESOLVED',
        'PATIENT_ALLERGY_VERIFIED',
        'PATIENT_MEDICATION_STOPPED',
        'PATIENT_RISK_SYSTEM_DERIVED_CLEARED',
        'PATIENT_SURGICAL_HISTORY_ENTERED_IN_ERROR',
        'LAB_ORDER_STATUS_RECEIVED',
        'LAB_ORDER_STATUS_RETURNED_TO_LAB',
        'SAVE_PROCEDURE'
      ];
      for (let i = 0; i < interpActions.length; i++) {
        const actLog = Object.assign({}, baseLog, { id: `aud_interp_${i}`, action: interpActions[i] });
        await assertSucceeds(
          dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc(`aud_interp_${i}`).set(actLog),
          `audit_logs allow create for action ${interpActions[i]}`
        );
      }

      // Allowed row with doctorId == "" (historical re-push)
      const historicalLog = Object.assign({}, baseLog, { id: 'aud_historical', doctorId: '' });
      await assertSucceeds(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_historical').set(historicalLog),
        'audit_logs allow create with empty doctorId for historical re-push'
      );

      // 6 Deny cases:
      // 1. ClinicId mismatch
      const mismatchLog = Object.assign({}, baseLog, { id: 'aud_mismatch', clinicId: 'wrong_clinic' });
      await assertFails(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_mismatch').set(mismatchLog),
        'audit_logs deny create when clinicId mismatches route'
      );

      // 2. Extra unknown key
      const extraKeyLog = Object.assign({}, baseLog, { id: 'aud_extra', extraKey: true });
      await assertFails(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_extra').set(extraKeyLog),
        'audit_logs deny create when extra unknown key is present'
      );

      // 3. Missing required field (timestamp omitted)
      const missingFieldLog = Object.assign({}, baseLog, { id: 'aud_missing' });
      delete missingFieldLog.timestamp;
      await assertFails(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_missing').set(missingFieldLog),
        'audit_logs deny create when required field is missing'
      );

      // 4. Unknown action
      const unknownActionLog = Object.assign({}, baseLog, { id: 'aud_action', action: 'HACK_ACTION' });
      await assertFails(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_action').set(unknownActionLog),
        'audit_logs deny create when action is unknown'
      );

      // 5. DoctorId set to another user's uid
      const otherDoctorLog = Object.assign({}, baseLog, { id: 'aud_other_doc', doctorId: ownerAuth.sub });
      await assertFails(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_other_doc').set(otherDoctorLog),
        'audit_logs deny create when doctorId is set to another user\'s uid'
      );

      // 6. Assistant writing a RECORD_PAYMENT row naming the owner as the doctor
      const spoofPaymentLog = Object.assign({}, baseLog, { id: 'aud_spoof', doctorId: ownerAuth.sub, action: 'RECORD_PAYMENT' });
      await assertFails(
        dbAsst.collection('clinics').doc(clinicId).collection('audit_logs').doc('aud_spoof').set(spoofPaymentLog),
        'audit_logs deny create when assistant writes RECORD_PAYMENT naming owner as doctor'
      );
    });
  });
});
