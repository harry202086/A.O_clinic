/**
 * Trusted Membership Service Layer (Server-Authoritative)
 * Updated to fix Create vs Update Semantics and Owner Escalation Protection.
 */

import { getFirestore } from 'firebase-admin/firestore';
import { MembershipDocument, MembershipRole, MembershipStatus } from './membership.model';

export class MembershipService {
    private db = getFirestore();

    async createMembership(
        callerUid: string,
        targetUid: string,
        clinicId: string,
        role: MembershipRole,
        source: string = 'ADMIN_PROVISIONING'
    ): Promise<{ status: 'CREATED' | 'ALREADY_EXISTS'; membership: MembershipDocument }> {
        // 1. Validate inputs
        if (!targetuidValidation(targetUid) || !clinicIdValidation(clinicId) || !Object.values(MembershipRole).includes(role)) {
            throw new Error('INVALID_ARGUMENT: Invalid targetUid, clinicId, or role.');
        }

        // 2. OWNER ESCALATION PROTECTION: /createMembership cannot grant OWNER role
        if (role === MembershipRole.OWNER) {
            throw new Error('PERMISSION_DENIED: Creating OWNER memberships via createMembership is strictly forbidden.');
        }

        // 3. Validate caller authorization (Legacy Bridge)
        const isAuthorized = await this.validateOwnerAuthorization(callerUid, clinicId);
        if (!isAuthorized) {
            throw new Error('PERMISSION_DENIED: Caller is not authorized as OWNER of this clinic.');
        }

        const memberRef = this.db.collection('clinics').doc(clinicId).collection('members').doc(targetUid);
        const now = Date.now();

        // 4. Strict Create-Only Transaction with Idempotency and State Rejection
        return await this.db.runTransaction(async (transaction) => {
            const docSnap = await transaction.get(memberRef);

            if (docSnap.exists) {
                const existing = docSnap.data() as MembershipDocument;

                // Idempotent success: if already ACTIVE with exact same role, return ALREADY_EXISTS without mutation
                if (existing.status === MembershipStatus.ACTIVE && existing.role === role) {
                    return { status: 'ALREADY_EXISTS', membership: existing };
                }

                // Strict rejection for any conflict, different role, or non-active states (INVITED, SUSPENDED, REVOKED)
                throw new Error(`ALREADY_EXISTS: Membership already exists with status '${existing.status}' and role '${existing.role}'. Implicit updates or reactivations are forbidden.`);
            }

            // Create brand new ACTIVE membership with server-derived audit fields
            const newMember: MembershipDocument = {
                uid: targetUid,
                clinicId,
                role,
                status: MembershipStatus.ACTIVE,
                createdAt: now,
                updatedAt: now,
                createdBy: callerUid,
                source
            };

            transaction.set(memberRef, newMember);
            return { status: 'CREATED', membership: newMember };
        });
    }

    public async validateOwnerAuthorization(callerUid: string, clinicId: string): Promise<boolean> {
        if (!targetuidValidation(callerUid) || !clinicIdValidation(clinicId)) return false;
        const memberRef = this.db.collection('clinics').doc(clinicId).collection('members').doc(callerUid);
        const memberSnap = await memberRef.get();
        if (!memberSnap.exists) return false;
        const membership = memberSnap.data() as MembershipDocument;
        return membership.status === MembershipStatus.ACTIVE && membership.role === MembershipRole.OWNER && membership.clinicId === clinicId;
    }
}

function targetuidValidation(uid: string): boolean {
    return typeof uid === 'string' && uid.trim().length > 0;
}

function clinicIdValidation(clinicId: string): boolean {
    return typeof clinicId === 'string' && clinicId.trim().length > 0;
}
