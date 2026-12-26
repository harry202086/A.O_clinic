package com.aoclinic.ui.screens.pin

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinFlowLogicTest {

    @Test
    fun testSetupFlowStepCountAndTransition() {
        var state = startPinFlow(hasPasscode = false)
        assertEquals(2, state.stepCount)
        assertEquals(PinStep.NEW, state.step)

        // Enter 4 digits on NEW
        state = state.onDigit("5").onDigit("6").onDigit("7").onDigit("8")
        assertEquals("5678", state.entered)

        // Advance to CONFIRM
        state = state.copy(step = PinStep.CONFIRM, newPin = state.entered, entered = "")
        assertEquals(PinStep.CONFIRM, state.step)

        // Confirm digits
        state = state.onDigit("5").onDigit("6").onDigit("7").onDigit("8")
        assertEquals("5678", state.entered)
    }

    @Test
    fun testChangeFlowStepCountAndTransition() {
        var state = startPinFlow(hasPasscode = true)
        assertEquals(3, state.stepCount)
        assertEquals(PinStep.CURRENT, state.step)

        // Enter current PIN
        state = state.onDigit("1").onDigit("2").onDigit("3").onDigit("4")
        state = state.currentAccepted("1234")
        assertEquals(PinStep.NEW, state.step)
        assertEquals("1234", state.currentPin)

        // Enter new PIN
        state = state.onDigit("5").onDigit("6").onDigit("7").onDigit("8")
        state = state.copy(step = PinStep.CONFIRM, newPin = state.entered, entered = "")
        assertEquals(PinStep.CONFIRM, state.step)

        // Save
        state = state.saved()
        assertEquals(PinStep.SUCCESS, state.step)
    }

    @Test
    fun testWrongCurrentPin() {
        var state = startPinFlow(hasPasscode = true)
        state = state.onDigit("1").onDigit("1").onDigit("1").onDigit("1")
        state = state.verifyFailed(PinError.WRONG_CURRENT)
        assertEquals(PinStep.CURRENT, state.step)
        assertEquals(PinError.WRONG_CURRENT, state.error)
        assertEquals("", state.entered)
    }

    @Test
    fun testConfirmMismatchReturnsToNew() {
        var state = startPinFlow(hasPasscode = true)
        state = state.currentAccepted("1234")
        state = state.copy(step = PinStep.CONFIRM, newPin = "5678", entered = "9999")
        state = state.confirmMismatch()

        assertEquals(PinStep.NEW, state.step)
        assertEquals(PinError.MISMATCH, state.error)
        assertEquals("1234", state.currentPin)
        assertEquals("", state.entered)
    }

    @Test
    fun testSameAsCurrentRefused() {
        var state = startPinFlow(hasPasscode = true)
        state = state.currentAccepted("1234")
        state = state.copy(step = PinStep.CONFIRM, newPin = "1234", entered = "1234")
        state = state.refusedAsSame()

        assertEquals(PinStep.NEW, state.step)
        assertEquals(PinError.SAME_AS_CURRENT, state.error)
        assertEquals("", state.entered)
    }

    @Test
    fun testBackspaceWalksStepBack() {
        var state = startPinFlow(hasPasscode = true)
        state = state.currentAccepted("1234")
        state = state.copy(step = PinStep.CONFIRM, newPin = "5678", entered = "")

        state = state.onBackspace()
        assertEquals(PinStep.NEW, state.step)
        assertEquals("", state.entered)

        state = state.onBackspace()
        assertEquals(PinStep.CURRENT, state.step)
    }

    @Test
    fun testDigitIgnoredWhenVerifyingOrFull() {
        var state = startPinFlow(hasPasscode = false)
        state = state.onDigit("1").onDigit("2").onDigit("3").onDigit("4")
        assertEquals("1234", state.entered)
        val state5 = state.onDigit("5")
        assertEquals("1234", state5.entered)

        val verState = state.withVerify()
        val stateVerDigit = verState.onDigit("5")
        assertEquals("1234", stateVerDigit.entered)
    }

    @Test
    fun testTrivialPinRefused() {
        assertTrue(isTrivialPin("1234"))
        assertTrue(isTrivialPin("0000"))
        var state = startPinFlow(hasPasscode = false)
        state = state.onDigit("1").onDigit("2").onDigit("3").onDigit("4")
        if (isTrivialPin(state.entered)) {
            state = state.refusedAsTooSimple()
        }
        assertEquals(PinStep.NEW, state.step)
        assertEquals(PinError.TOO_SIMPLE, state.error)
    }

    @Test
    fun testSaveWithSuccess() = runBlocking {
        val state = PinFlowState(step = PinStep.CONFIRM, newPin = "1234", hasPasscode = true, isVerifying = true)
        val result = state.saveWith { passcode ->
            assertEquals("1234", passcode)
        }
        assertEquals(PinStep.SUCCESS, result.step)
        assertEquals(false, result.isVerifying)
        assertNull(result.error)
    }

    @Test
    fun testSaveWithSuccessRegardlessOfSubsequentOperations() = runBlocking {
        val state = PinFlowState(step = PinStep.CONFIRM, newPin = "1234", hasPasscode = true, isVerifying = true)
        val result = state.saveWith { passcode ->
            assertEquals("1234", passcode)
        }
        assertEquals(PinStep.SUCCESS, result.step)
        assertEquals(false, result.isVerifying)
        assertNull(result.error)
    }

    @Test
    fun testSaveWithFailure() = runBlocking {
        val state = PinFlowState(step = PinStep.CONFIRM, newPin = "1234", hasPasscode = true, isVerifying = true)
        val result = state.saveWith { passcode ->
            throw RuntimeException("Database error")
        }
        assertEquals(PinStep.CONFIRM, result.step)
        assertEquals(false, result.isVerifying)
        assertEquals(PinError.SAVE_FAILED, result.error)
    }

    @Test
    fun testVerifyCurrentFailure() = runBlocking {
        var state = startPinFlow(hasPasscode = true)
        state = state.onDigit("1").onDigit("2").onDigit("3").onDigit("4")
        var failureCalled = 0
        val result = state.verifyCurrent(
            verify = { false },
            recordFailure = {
                failureCalled++
                1
            }
        )
        assertEquals(1, failureCalled)
        assertEquals(PinStep.CURRENT, result.step)
        assertEquals(PinError.WRONG_CURRENT, result.error)
        assertEquals("", result.entered)
    }

    @Test
    fun testVerifyCurrentSuccess() = runBlocking {
        var state = startPinFlow(hasPasscode = true)
        state = state.onDigit("1").onDigit("2").onDigit("3").onDigit("4")
        var failureCalled = 0
        val result = state.verifyCurrent(
            verify = { true },
            recordFailure = {
                failureCalled++
                1
            }
        )
        assertEquals(0, failureCalled)
        assertEquals(PinStep.NEW, result.step)
        assertEquals("1234", result.currentPin)
        assertNull(result.error)
    }
}
