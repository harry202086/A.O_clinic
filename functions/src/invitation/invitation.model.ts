/**
 * Canonical Invitation Domain Model & Types
 */

import { MembershipRole } from '../membership/membership.model';

export enum InvitationStatus {
    PENDING = 'PENDING',
    ACCEPTED = 'ACCEPTED',
    EXPIRED = 'EXPIRED',
    REVOKED = 'REVOKED'
}

export interface InvitationDocument {
    invitationId: string;
    clinicId: string;
    clinicName?: string;
    role: MembershipRole; // ASSISTANT | SPECIALIST (OWNER rejected)
    status: InvitationStatus;
    createdAt: number;
    expiresAt: number;
    createdBy: string;
    targetEmailNormalized: string; // Target identity binding
    tokenHash?: string; // Optional legacy hash
    acceptedByUid?: string;
    acceptedAt?: number;
    revokedAt?: number;
    source: string;
}

export interface RevokeInvitationRequest {
    clinicId: string;
    invitationId: string;
}
