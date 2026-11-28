/**
 * Canonical Membership Domain Model
 */

export enum MembershipRole {
    OWNER = 'OWNER',
    SPECIALIST = 'SPECIALIST',
    ASSISTANT = 'ASSISTANT'
}

export enum MembershipStatus {
    ACTIVE = 'ACTIVE',
    INVITED = 'INVITED',
    SUSPENDED = 'SUSPENDED',
    REVOKED = 'REVOKED'
}

export interface MembershipDocument {
    uid: string;
    clinicId: string;
    role: MembershipRole;
    status: MembershipStatus;
    createdAt: number;
    updatedAt: number;
    createdBy: string;
    source: string;
}
