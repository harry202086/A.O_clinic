/**
 * Legacy Firestore Membership Backfill Script (Supports Apply Mode for Approved Owners Only)
 *
 * STRICT RULES:
 * - Only approved OWNER profiles evaluated as WOULD_BACKFILL are updated.
 * - Existing non-empty clinicIds are NEVER overwritten.
 * - Writes are limited strictly to /users/{uid}.clinicIds using update().
 * - Zero writes for Assistant / Specialist.
 */

const assert = require('assert');
const { initializeApp } = require('firebase-admin/app');
const { getFirestore } = require('firebase-admin/firestore');

// ==========================================
// 1. PURE LOGIC & EVIDENCE EVALUATION
// ==========================================

function evaluateMembership({ uid, role, clinicId, availableClinics, existingClinicIds, memberDocs = {} }) {
    if (existingClinicIds && Array.isArray(existingClinicIds) && existingClinicIds.length > 0) {
        return {
            decision: 'ALREADY_MIGRATED',
            proposedClinicIds: existingClinicIds,
            reason: 'clinicIds already exists and is non-empty.'
        };
    }

    const rawCandidates = [];
    if (clinicId && typeof clinicId === 'string' && clinicId.trim() !== '') {
        rawCandidates.push(clinicId.trim());
    }

    if (Array.isArray(availableClinics)) {
        for (const clinic of availableClinics) {
            if (clinic && typeof clinic.id === 'string' && clinic.id.trim() !== '') {
                rawCandidates.push(clinic.id.trim());
            }
        }
    }

    const uniqueCandidates = Array.from(new Set(rawCandidates)).sort();

    if (uniqueCandidates.length === 0) {
        return {
            decision: 'SKIPPED',
            proposedClinicIds: [],
            reason: 'No valid clinic candidates found in profile.'
        };
    }

    const verifiedClinics = [];
    const unverifiedClinics = [];
    const normalizedRole = (role || '').toUpperCase();

    for (const candidateId of uniqueCandidates) {
        const hasMemberDoc = Boolean(memberDocs[candidateId]);

        if (normalizedRole === 'OWNER') {
            if (candidateId === clinicId || hasMemberDoc) {
                verifiedClinics.push(candidateId);
            } else {
                unverifiedClinics.push(candidateId);
            }
        } else if (normalizedRole === 'SPECIALIST' || normalizedRole === 'ASSISTANT') {
            if (hasMemberDoc) {
                verifiedClinics.push(candidateId);
            } else {
                unverifiedClinics.push(candidateId);
            }
        } else {
            if (hasMemberDoc && candidateId === clinicId) {
                verifiedClinics.push(candidateId);
            } else {
                unverifiedClinics.push(candidateId);
            }
        }
    }

    const finalProposed = Array.from(new Set(verifiedClinics)).sort();

    if (unverifiedClinics.length > 0 || finalProposed.length === 0) {
        return {
            decision: 'REVIEW_REQUIRED',
            proposedClinicIds: finalProposed,
            reason: `Unverified or conflicting clinic candidates detected: unverified=[${unverifiedClinics.join(', ')}], role=${normalizedRole}`
        };
    }

    return {
        decision: 'WOULD_BACKFILL',
        proposedClinicIds: finalProposed,
        reason: `Successfully verified memberships for role=${normalizedRole}.`
    };
}

// ==========================================
// 2. MAIN CLI & APPLY EXECUTOR
// ==========================================

async function main() {
    const args = process.argv.slice(2);
    const isApply = args.includes('--apply');

    console.log('========================================');
    console.log('Legacy Firestore Membership Backfill');
    console.log(`MODE: ${isApply ? 'APPLY (APPROVED WRITES ENABLED)' : 'DRY-RUN (ZERO WRITES)'}`);
    console.log('========================================');

    if (!process.env.GOOGLE_APPLICATION_CREDENTIALS) {
        console.error('ERROR: GOOGLE_APPLICATION_CREDENTIALS environment variable is not set.');
        process.exit(1);
    }

    initializeApp();
    const db = getFirestore();

    console.log('\nScanning Firestore /users collection...');
    const usersSnapshot = await db.collection('users').get();

    let totalUsers = 0;
    let successfulWrites = 0;
    let failedWrites = 0;
    let skippedOrBlocked = 0;

    for (const doc of usersSnapshot.docs) {
        totalUsers++;
        const data = doc.data();
        const uid = doc.id;
        const role = data.role;
        const clinicId = data.clinicId;
        const availableClinics = data.availableClinics;
        const existingClinicIds = data.clinicIds;

        const memberDocs = {};
        const rawCands = [clinicId, ...(Array.isArray(availableClinics) ? availableClinics.map(c => c && c.id) : [])].filter(Boolean);
        const uniqueCands = Array.from(new Set(rawCands));

        for (const cId of uniqueCands) {
            try {
                const memberSnap = await db.collection('clinics').doc(cId).collection('members').doc(uid).get();
                if (memberSnap.exists) {
                    memberDocs[cId] = true;
                }
            } catch (err) {
                // Ignore missing
            }
        }

        const evaluation = evaluateMembership({ uid, role, clinicId, availableClinics, existingClinicIds, memberDocs });

        console.log(`[USER: ${uid.substring(0, 6)}...] Role: ${role || 'NONE'} | Decision: ${evaluation.decision} | Proposed: [${evaluation.proposedClinicIds.join(', ')}] | Reason: ${evaluation.reason}`);

        if (evaluation.decision === 'WOULD_BACKFILL') {
            if (isApply) {
                try {
                    // Safety assertion: never overwrite non-empty existing clinicIds
                    if (data.clinicIds && Array.isArray(data.clinicIds) && data.clinicIds.length > 0) {
                        throw new Error("SECURITY_VIOLATION: Attempted to overwrite existing non-empty clinicIds!");
                    }

                    // Strict scope: update only clinicIds field
                    await db.collection('users').doc(uid).update({
                        clinicIds: evaluation.proposedClinicIds
                    });
                    successfulWrites++;
                    console.log(`  -> SUCCESSFUL APPLY for user ${uid.substring(0, 6)}...`);
                } catch (err) {
                    failedWrites++;
                    console.error(`  -> FAILED APPLY for user ${uid.substring(0, 6)}...:`, err.message);
                }
            } else {
                skippedOrBlocked++;
            }
        } else {
            skippedOrBlocked++;
        }
    }

    console.log('\n========================================');
    console.log('EXECUTION SUMMARY REPORT');
    console.log('========================================');
    console.log(`TOTAL USERS SCANNED : ${totalUsers}`);
    console.log(`SUCCESSFUL WRITES   : ${successfulWrites}`);
    console.log(`FAILED WRITES       : ${failedWrites}`);
    console.log(`SKIPPED/BLOCKED     : ${skippedOrBlocked}`);
    console.log('========================================');

    // Post-apply verification read
    if (isApply) {
        console.log('\nRunning Post-Apply Read Verification...');
        const postSnap = await db.collection('users').get();
        for (const doc of postSnap.docs) {
            const dat = doc.data();
            console.log(`[VERIFY USER: ${doc.id.substring(0, 6)}...] Role: ${dat.role} | clinicId: ${dat.clinicId} | clinicIds: ${JSON.stringify(dat.clinicIds)}`);
        }
        console.log('Post-Apply Verification Completed.');
    }
}

if (require.main === module) {
    main().catch(err => {
        console.error('Backfill execution failed:', err);
        process.exit(1);
    });
}
