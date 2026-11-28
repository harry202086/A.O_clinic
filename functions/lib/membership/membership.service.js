"use strict";
/**
 * Trusted Membership Service Layer (Server-Authoritative)
 * Updated to fix Create vs Update Semantics and Owner Escalation Protection.
 */
Object.defineProperty(exports, "__esModule", { value: true });
exports.MembershipService = void 0;
const firestore_1 = require("firebase-admin/firestore");
const membership_model_1 = require("./membership.model");
class MembershipService {
    constructor() {
        this.db = (0, firestore_1.getFirestore)();
    }
    async createMembership(callerUid, targetUid, clinicId, role, source = 'ADMIN_PROVISIONING') {
        // 1. Validate inputs
        if (!targetuidValidation(targetUid) || !clinicIdValidation(clinicId) || !Object.values(membership_model_1.MembershipRole).includes(role)) {
            throw new Error('INVALID_ARGUMENT: Invalid targetUid, clinicId, or role.');
        }
        // 2. OWNER ESCALATION PROTECTION: /createMembership cannot grant OWNER role
        if (role === membership_model_1.MembershipRole.OWNER) {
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
                const existing = docSnap.data();
                // Idempotent success: if already ACTIVE with exact same role, return ALREADY_EXISTS without mutation
                if (existing.status === membership_model_1.MembershipStatus.ACTIVE && existing.role === role) {
                    return { status: 'ALREADY_EXISTS', membership: existing };
                }
                // Strict rejection for any conflict, different role, or non-active states (INVITED, SUSPENDED, REVOKED)
                throw new Error(`ALREADY_EXISTS: Membership already exists with status '${existing.status}' and role '${existing.role}'. Implicit updates or reactivations are forbidden.`);
            }
            // Create brand new ACTIVE membership with server-derived audit fields
            const newMember = {
                uid: targetUid,
                clinicId,
                role,
                status: membership_model_1.MembershipStatus.ACTIVE,
                createdAt: now,
                updatedAt: now,
                createdBy: callerUid,
                source
            };
            transaction.set(memberRef, newMember);
            return { status: 'CREATED', membership: newMember };
        });
    }
    async validateOwnerAuthorization(callerUid, clinicId) {
        if (!targetuidValidation(callerUid) || !clinicIdValidation(clinicId))
            return false;
        const memberRef = this.db.collection('clinics').doc(clinicId).collection('members').doc(callerUid);
        const memberSnap = await memberRef.get();
        if (!memberSnap.exists)
            return false;
        const membership = memberSnap.data();
        return membership.status === membership_model_1.MembershipStatus.ACTIVE && membership.role === membership_model_1.MembershipRole.OWNER && membership.clinicId === clinicId;
    }
}
exports.MembershipService = MembershipService;
function targetuidValidation(uid) {
    return typeof uid === 'string' && uid.trim().length > 0;
}
function clinicIdValidation(clinicId) {
    return typeof clinicId === 'string' && clinicId.trim().length > 0;
}
//# sourceMappingURL=membership.service.js.map