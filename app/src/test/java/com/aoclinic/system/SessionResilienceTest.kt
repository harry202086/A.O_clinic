package com.aoclinic.system

import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SessionResilienceTest {

    @Test
    fun testDecideOnResolveFailureCases() {
        val cached = CachedSession("uid-1", "clinic-A", UserRole.OWNER, "Dr. Smith", 1000L)

        // 1. transient + matching uid = USE_CACHE
        assertEquals(ResolveFailureAction.USE_CACHE, decideOnResolveFailure(cached, "uid-1", ErrorKind.TRANSIENT))

        // 2. transient + other uid = ERROR
        assertEquals(ResolveFailureAction.ERROR, decideOnResolveFailure(cached, "uid-2", ErrorKind.TRANSIENT))

        // 3. permission denied = ERROR
        assertEquals(ResolveFailureAction.ERROR, decideOnResolveFailure(cached, "uid-1", ErrorKind.PERMISSION_DENIED))

        // 4. null cache or authUid = ERROR
        assertEquals(ResolveFailureAction.ERROR, decideOnResolveFailure(null, "uid-1", ErrorKind.TRANSIENT))
        assertEquals(ResolveFailureAction.ERROR, decideOnResolveFailure(cached, null, ErrorKind.TRANSIENT))
    }

    @Test
    fun testDecideOnMemberSnapshotCases() {
        // 1. cache snapshot = NO_CHANGE
        assertEquals(MemberSnapshotAction.NO_CHANGE, decideOnMemberSnapshot(UserRole.OWNER, true, true, "ACTIVE", "OWNER"))

        // 2. server missing doc = REVOKE
        assertEquals(MemberSnapshotAction.REVOKE, decideOnMemberSnapshot(UserRole.OWNER, false, false, null, null))

        // 3. server SUSPENDED = REVOKE
        assertEquals(MemberSnapshotAction.REVOKE, decideOnMemberSnapshot(UserRole.OWNER, false, true, "SUSPENDED", "OWNER"))

        // 4. role change = UPDATE_ROLE
        assertEquals(MemberSnapshotAction.UPDATE_ROLE, decideOnMemberSnapshot(UserRole.ASSISTANT, false, true, "ACTIVE", "SPECIALIST"))

        // 5. role same = NO_CHANGE
        assertEquals(MemberSnapshotAction.NO_CHANGE, decideOnMemberSnapshot(UserRole.ASSISTANT, false, true, "ACTIVE", "ASSISTANT"))
    }

    @Test
    fun testClassifyErrorCases() {
        val exUnavailable = FirebaseFirestoreException("Unavailable", FirebaseFirestoreException.Code.UNAVAILABLE)
        assertEquals(ErrorKind.TRANSIENT, classifyError(exUnavailable))

        val exDeadline = FirebaseFirestoreException("Deadline", FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
        assertEquals(ErrorKind.TRANSIENT, classifyError(exDeadline))

        val exPermission = FirebaseFirestoreException("Permission", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        assertEquals(ErrorKind.PERMISSION_DENIED, classifyError(exPermission))

        val exUnauth = FirebaseFirestoreException("Unauth", FirebaseFirestoreException.Code.UNAUTHENTICATED)
        assertEquals(ErrorKind.OTHER, classifyError(exUnauth))

        val exNotFound = FirebaseFirestoreException("Not found", FirebaseFirestoreException.Code.NOT_FOUND)
        assertEquals(ErrorKind.OTHER, classifyError(exNotFound))

        val exCancelled = FirebaseFirestoreException("Cancelled", FirebaseFirestoreException.Code.CANCELLED)
        assertEquals(ErrorKind.OTHER, classifyError(exCancelled))

        val exUnknownHost = UnknownHostException("host")
        assertEquals(ErrorKind.TRANSIENT, classifyError(exUnknownHost))

        val exBoom = Exception("boom")
        assertEquals(ErrorKind.OTHER, classifyError(exBoom))
    }
}
