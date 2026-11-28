"use strict";
/**
 * Trusted Invitation Service Layer (Server-Authoritative)
 */
Object.defineProperty(exports, "__esModule", { value: true });
exports.InvitationService = void 0;
const firestore_1 = require("firebase-admin/firestore");
const membership_model_1 = require("../membership/membership.model");
const invitation_model_1 = require("./invitation.model");
class InvitationService {
    constructor() {
        this.db = (0, firestore_1.getFirestore)();
    }
    /**
     * Normalizes target email for secure identity matching.
     */
    normalizeEmail(email) {
        if (!email || typeof email !== 'string') {
            throw new Error('INVALID_ARGUMENT: Invalid target email.');
        }
        return email.trim().toLowerCase();
    }
    /**
     * Revokes a pending invitation. Caller must be an authorized OWNER.
     */
    async revokeInvitation(callerUid, clinicId, invitationId) {
        if (!clinicId || !invitationId) {
            throw new Error('INVALID_ARGUMENT: Missing clinicId or invitationId.');
        }
        const isAuthorized = await this.validateOwnerAuthorization(callerUid, clinicId);
        if (!isAuthorized) {
            throw new Error('PERMISSION_DENIED: Caller is not authorized as OWNER of this clinic.');
        }
        const invitationRef = this.db.collection('clinics').doc(clinicId).collection('invitations').doc(invitationId);
        const now = Date.now();
        return await this.db.runTransaction(async (transaction) => {
            const inviteSnap = await transaction.get(invitationRef);
            if (!inviteSnap.exists) {
                throw new Error('NOT_FOUND: Invitation does not exist.');
            }
            const invitation = inviteSnap.data();
            if (invitation.status !== invitation_model_1.InvitationStatus.PENDING) {
                throw new Error(`INVALID_STATE: Invitation cannot be revoked because its status is ${invitation.status}.`);
            }
            transaction.update(invitationRef, {
                status: invitation_model_1.InvitationStatus.REVOKED,
                revokedAt: now
            });
            return { success: true };
        });
    }
    async validateOwnerAuthorization(callerUid, clinicId) {
        if (!callerUid || typeof callerUid !== 'string' || !clinicId || typeof clinicId !== 'string')
            return false;
        const memberRef = this.db.collection('clinics').doc(clinicId).collection('members').doc(callerUid);
        const memberSnap = await memberRef.get();
        if (!memberSnap.exists)
            return false;
        const membership = memberSnap.data();
        return membership.status === membership_model_1.MembershipStatus.ACTIVE && membership.role === membership_model_1.MembershipRole.OWNER && membership.clinicId === clinicId;
    }
}
exports.InvitationService = InvitationService;
//# sourceMappingURL=invitation.service.js.map