package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

class MemberProfilePayloadTest {

    @Test
    fun testPayloadBuilderWhenEqual() {
        val payload = buildMemberProfileUpdatePayload("Dr. Smith", "test@example.com", "Dr. Smith", "test@example.com")
        assertNull(payload)
    }

    @Test
    fun testPayloadBuilderWhenDifferent() {
        val payload = buildMemberProfileUpdatePayload("Dr. Alice", "TEST@EXAMPLE.com", "Dr. Bob", "other@example.com")
        assertNotNull(payload)
        assertTrue(payload!!.keys.all { it == "name" || it == "email" || it == "updatedAt" })
        assertEquals("Dr. Alice", payload["name"])
        assertEquals("test@example.com", payload["email"])
        assertTrue(payload.containsKey("updatedAt"))
    }

    @Test
    fun testPayloadBuilderBlankNameOmitted() {
        val payload = buildMemberProfileUpdatePayload("   ", "new@example.com", "Dr. Bob", "old@example.com")
        assertNotNull(payload)
        assertFalse(payload!!.containsKey("name"))
        assertTrue(payload.containsKey("email"))
        assertEquals("new@example.com", payload["email"])
    }

    @Test
    fun testPayloadBuilderEmailLowercased() {
        val payload = buildMemberProfileUpdatePayload("Dr. Smith", "CAPS@Example.COM", "Dr. Smith", "caps@example.com")
        assertNull(payload) // equal when lowercased
    }

    @Test
    fun testResolveCurrentNamePriority() {
        // 1. Profile name prioritized over auth display name
        assertEquals("Profile Name", resolveCurrentName("Profile Name", "Auth Display Name"))
        // 2. Auth display name used when profile name is blank
        assertEquals("Auth Display Name", resolveCurrentName("   ", "Auth Display Name"))
        // 3. Blank when both are blank
        assertEquals("", resolveCurrentName(null, "   "))
        assertEquals("", resolveCurrentName("", ""))
    }
}
