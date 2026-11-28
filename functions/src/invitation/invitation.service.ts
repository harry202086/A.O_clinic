/**
 * Trusted Invitation Service Layer (Server-Authoritative)
 */

import { getFirestore } from 'firebase-admin/firestore';
import { MembershipDocument, MembershipRole, MembershipStatus } from '../membership/membership.model';
import { InvitationDocument, InvitationStatus } from './invitation.model';

export class InvitationService {
    private db = getFirestore();

    /**
     * Normalizes target email for secure identity matching.
     */
    public normalizeEmail(email: string): string {
        if (!email || typeof email !== 'string') {
            throw new Error('INVALID_ARGUMENT: Invalid target email.');
        }
        return email.trim().toLowerCase();
    }

    /**
     * Revokes a pending invitation. Caller must be an authorized OWNER.
     */
    async revokeInvitation(callerUid: string, clinicId: string, invitationId: string): Promise<{ success: boolean }> {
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

            const invitation = inviteSnap.data() as InvitationDocument;
            if (invitation.status !== InvitationStatus.PENDING) {
                throw new Error(`INVALID_STATE: Invitation cannot be revoked because its status is ${invitation.status}.`);
            }

            transaction.update(invitationRef, {
                status: InvitationStatus.REVOKED,
                revokedAt: now
            });

            return { success: true };
        });
    }

    private async validateOwnerAuthorization(callerUid: string, clinicId: string): Promise<boolean> {
        if (!callerUid || typeof callerUid !== 'string' || !clinicId || typeof clinicId !== 'string') return false;
        const memberRef = this.db.collection('clinics').doc(clinicId).collection('members').doc(callerUid);
        const memberSnap = await memberRef.get();
        if (!memberSnap.exists) return false;
        const membership = memberSnap.data() as MembershipDocument;
        return membership.status === MembershipStatus.ACTIVE && membership.role === MembershipRole.OWNER && membership.clinicId === clinicId;
    }
}
