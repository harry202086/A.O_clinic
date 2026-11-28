package com.aoclinic.data.repo

import com.aoclinic.domain.AppResult
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.UUID

class ClinicBootstrapRepositoryTest {

    private val firestore = mockk<FirebaseFirestore>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private lateinit var repo: ClinicBootstrapRepository

    @Before
    fun setUp() {
        repo = ClinicBootstrapRepository(firestore, sessionManager)
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "test_uid", email = "test@example.com")
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testValidationRules() = runBlocking {
        val validId = UUID.randomUUID().toString()

        // 1. Short clinicId (< 20 chars) is rejected
        val resShort = repo.createClinic("Valid Clinic", "short_id")
        assertTrue(resShort is AppResult.Error)

        // 2. Blank name is rejected
        val resBlank = repo.createClinic("   ", validId)
        assertTrue(resBlank is AppResult.Error)

        // 3. Name > 100 chars is rejected
        val longName = "a".repeat(101)
        val resLong = repo.createClinic(longName, validId)
        assertTrue(resLong is AppResult.Error)
    }
}
