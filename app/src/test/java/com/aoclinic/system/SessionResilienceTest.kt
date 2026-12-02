package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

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
}
