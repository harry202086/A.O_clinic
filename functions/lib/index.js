"use strict";
/**
 * Firebase Cloud Functions Entry Point
 */
Object.defineProperty(exports, "__esModule", { value: true });
exports.createClinic = exports.revokeInvitation = exports.createMembership = void 0;
const app_1 = require("firebase-admin/app");
const firestore_1 = require("firebase-admin/firestore");
const https_1 = require("firebase-functions/v2/https");
const membership_service_1 = require("./membership/membership.service");
const membership_model_1 = require("./membership/membership.model");
const invitation_service_1 = require("./invitation/invitation.service");
(0, app_1.initializeApp)();
const membershipService = new membership_service_1.MembershipService();
const invitationService = new invitation_service_1.InvitationService();
exports.createMembership = (0, https_1.onCall)(async (request) => {
    if (!request.auth) {
        throw new https_1.HttpsError('unauthenticated', 'The function must be called while authenticated.');
    }
    const callerUid = request.auth.uid;
    const { targetUid, clinicId, role } = request.data;
    if (!targetUid || !clinicId || !role) {
        throw new https_1.HttpsError('invalid-argument', 'Missing targetUid, clinicId, or role.');
    }
    if (!Object.values(membership_model_1.MembershipRole).includes(role)) {
        throw new https_1.HttpsError('invalid-argument', 'Invalid role specified.');
    }
    try {
        const result = await membershipService.createMembership(callerUid, targetUid, clinicId, role, 'CALLABLE_FUNCTION');
        return { success: true, status: result.status, membership: result.membership };
    }
    catch (error) {
        const message = error.message || 'Internal error';
        if (message.startsWith('PERMISSION_DENIED')) {
            throw new https_1.HttpsError('permission-denied', message);
        }
        else if (message.startsWith('INVALID_ARGUMENT')) {
            throw new https_1.HttpsError('invalid-argument', message);
        }
        throw new https_1.HttpsError('internal', message);
    }
});
exports.revokeInvitation = (0, https_1.onCall)(async (request) => {
    if (!request.auth) {
        throw new https_1.HttpsError('unauthenticated', 'The function must be called while authenticated.');
    }
    const callerUid = request.auth.uid;
    const { clinicId, invitationId } = request.data;
    if (!clinicId || !invitationId) {
        throw new https_1.HttpsError('invalid-argument', 'Missing clinicId or invitationId.');
    }
    try {
        const result = await invitationService.revokeInvitation(callerUid, clinicId, invitationId);
        return result;
    }
    catch (error) {
        const message = error.message || 'Internal error';
        if (message.startsWith('PERMISSION_DENIED')) {
            throw new https_1.HttpsError('permission-denied', message);
        }
        else if (message.startsWith('NOT_FOUND')) {
            throw new https_1.HttpsError('not-found', message);
        }
        else if (message.startsWith('INVALID_STATE')) {
            throw new https_1.HttpsError('failed-precondition', message);
        }
        else if (message.startsWith('INVALID_ARGUMENT')) {
            throw new https_1.HttpsError('invalid-argument', message);
        }
        throw new https_1.HttpsError('internal', message);
    }
});
exports.createClinic = (0, https_1.onCall)(async (request) => {
    if (!request.auth) {
        throw new https_1.HttpsError('unauthenticated', 'The function must be called while authenticated.');
    }
    const callerUid = request.auth.uid;
    const { clinicName, requestId } = request.data;
    if (!clinicName || typeof clinicName !== 'string' || !clinicName.trim()) {
        throw new https_1.HttpsError('invalid-argument', 'Missing or invalid clinicName.');
    }
    if (!requestId || typeof requestId !== 'string' || !requestId.trim() || requestId.length > 128) {
        throw new https_1.HttpsError('invalid-argument', 'Missing or invalid requestId.');
    }
    const db = (0, firestore_1.getFirestore)();
    const idempotencyRef = db.collection('idempotency_records').doc(`${callerUid}_${requestId.trim()}`);
    const clinicRef = db.collection('clinics').doc();
    const clinicId = clinicRef.id;
    const memberRef = clinicRef.collection('members').doc(callerUid);
    const settingsRef = clinicRef.collection('settings').doc('config');
    const userRef = db.collection('users').doc(callerUid);
    const now = Date.now();
    const trimmedName = clinicName.trim();
    try {
        const result = await db.runTransaction(async (transaction) => {
            // 1. ALL READS FIRST (Strict Firestore transaction requirement)
            const idempotencySnap = await transaction.get(idempotencyRef);
            if (idempotencySnap.exists) {
                const data = idempotencySnap.data();
                return { success: true, clinicId: data?.clinicId, name: data?.clinicName, cached: true };
            }
            const userSnap = await transaction.get(userRef);
            // 2. ALL WRITES AFTER ALL READS
            const idempotencyDoc = {
                callerUid,
                requestId: requestId.trim(),
                clinicId,
                clinicName: trimmedName,
                createdAt: now
            };
            const clinicDoc = {
                id: clinicId,
                name: trimmedName,
                createdAt: now,
                updatedAt: now,
                ownerUid: callerUid
            };
            const ownerMembership = {
                uid: callerUid,
                clinicId,
                role: membership_model_1.MembershipRole.OWNER,
                status: membership_model_1.MembershipStatus.ACTIVE,
                createdAt: now,
                updatedAt: now,
                createdBy: callerUid,
                source: 'CLINIC_BOOTSTRAP'
            };
            const clinicSettings = {
                clinicId,
                name: trimmedName,
                createdAt: now,
                updatedAt: now
            };
            transaction.set(idempotencyRef, idempotencyDoc);
            transaction.set(clinicRef, clinicDoc);
            transaction.set(memberRef, ownerMembership);
            transaction.set(settingsRef, clinicSettings);
            if (userSnap.exists) {
                const userData = userSnap.data();
                const clinicIds = Array.isArray(userData?.clinicIds) ? [...userData.clinicIds] : [];
                if (!clinicIds.includes(clinicId)) {
                    clinicIds.push(clinicId);
                }
                transaction.update(userRef, {
                    clinicId,
                    clinicIds,
                    role: 'OWNER',
                    updatedAt: now
                });
            }
            else {
                transaction.set(userRef, {
                    uid: callerUid,
                    clinicId,
                    clinicIds: [clinicId],
                    role: 'OWNER',
                    createdAt: now,
                    updatedAt: now
                }, { merge: true });
            }
            return { success: true, clinicId, name: trimmedName, cached: false };
        });
        return result;
    }
    catch (error) {
        if (error instanceof https_1.HttpsError) {
            throw error;
        }
        const message = error.message || 'Internal error';
        if (message.startsWith('ALREADY_EXISTS') || message.startsWith('already-exists')) {
            throw new https_1.HttpsError('already-exists', message);
        }
        else if (message.startsWith('INVALID_ARGUMENT') || message.startsWith('invalid-argument')) {
            throw new https_1.HttpsError('invalid-argument', message);
        }
        else if (message.startsWith('PERMISSION_DENIED') || message.startsWith('permission-denied')) {
            throw new https_1.HttpsError('permission-denied', message);
        }
        else if (message.startsWith('UNAUTHENTICATED') || message.startsWith('unauthenticated')) {
            throw new https_1.HttpsError('unauthenticated', message);
        }
        else if (message.startsWith('FAILED_PRECONDITION') || message.startsWith('failed-precondition')) {
            throw new https_1.HttpsError('failed-precondition', message);
        }
        throw new https_1.HttpsError('internal', 'Internal error occurred during clinic creation.');
    }
});
//# sourceMappingURL=index.js.map