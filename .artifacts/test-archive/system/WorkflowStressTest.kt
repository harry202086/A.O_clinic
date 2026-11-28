package com.aoclinic.system

import android.util.Log
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

class WorkflowStressTest {

    private val telemetry = TelemetryService()

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.w(any(), any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `stress test - simulate 1000 patients and rapid processing`() = runBlocking {
        val patientIds = (1..1000).map { "PAT_$it" }
        
        val startTime = System.currentTimeMillis()
        
        patientIds.forEach { pid ->
            telemetry.record("patient_access_latency", 5.0)
            (1..5).forEach { txIdx ->
                telemetry.record("transaction_processing", 10.0)
            }
        }
        
        val duration = System.currentTimeMillis() - startTime
        println("Processed 1000 simulated patients in ${duration}ms")
        
        val stats = telemetry.getStats("patient_access_latency")
        println("Stats: $stats")
    }
}
