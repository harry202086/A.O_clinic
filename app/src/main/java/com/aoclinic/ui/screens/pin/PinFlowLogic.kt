package com.aoclinic.ui.screens.pin

enum class PinStep { CURRENT, NEW, CONFIRM, SUCCESS }

enum class PinError { WRONG_CURRENT, MISMATCH, SAME_AS_CURRENT, TOO_SIMPLE, SAVE_FAILED }

data class PinFlowState(
    val step: PinStep,
    val entered: String = "",
    val currentPin: String = "",
    val newPin: String = "",
    val error: PinError? = null,
    val isVerifying: Boolean = false,
    val hasPasscode: Boolean = false
) {
    val stepCount: Int get() = if (hasPasscode) 3 else 2

    fun onDigit(digit: String): PinFlowState {
        if (isVerifying || entered.length >= 4) return this
        val newEntered = entered + digit
        return copy(entered = newEntered, error = null)
    }

    fun onBackspace(): PinFlowState {
        if (isVerifying) return this
        if (entered.isNotEmpty()) {
            return copy(entered = entered.dropLast(1), error = null)
        }
        return when {
            step == PinStep.CONFIRM -> copy(step = PinStep.NEW, entered = "", newPin = "", error = null)
            step == PinStep.NEW && hasPasscode -> copy(step = PinStep.CURRENT, entered = "", currentPin = "", error = null)
            else -> this
        }
    }

    fun withVerify(): PinFlowState = copy(isVerifying = true, error = null)

    fun verifyFailed(error: PinError): PinFlowState = copy(
        isVerifying = false,
        entered = "",
        error = error
    )

    fun currentAccepted(validCurrentPin: String): PinFlowState = copy(
        step = PinStep.NEW,
        entered = "",
        currentPin = validCurrentPin,
        error = null,
        isVerifying = false
    )

    fun confirmMismatch(): PinFlowState = copy(
        step = PinStep.NEW,
        entered = "",
        newPin = "",
        error = PinError.MISMATCH,
        isVerifying = false
    )

    fun refusedAsSame(): PinFlowState = copy(
        step = PinStep.NEW,
        entered = "",
        newPin = "",
        error = PinError.SAME_AS_CURRENT,
        isVerifying = false
    )

    fun refusedAsTooSimple(): PinFlowState = copy(
        step = PinStep.NEW,
        entered = "",
        newPin = "",
        error = PinError.TOO_SIMPLE,
        isVerifying = false
    )

    fun saved(): PinFlowState = copy(
        step = if (hasPasscode) PinStep.SUCCESS else step,
        entered = "",
        isVerifying = false,
        error = null
    )
}

suspend fun PinFlowState.saveWith(setPasscode: suspend (String) -> Unit): PinFlowState {
    return try {
        setPasscode(newPin)
        saved()
    } catch (e: Exception) {
        copy(isVerifying = false, entered = "", error = PinError.SAVE_FAILED)
    }
}

suspend fun PinFlowState.verifyCurrent(
    verify: suspend (String) -> Boolean,
    recordFailure: suspend () -> Int
): PinFlowState {
    val valid = verify(entered)
    return if (valid) {
        currentAccepted(entered)
    } else {
        recordFailure()
        verifyFailed(PinError.WRONG_CURRENT)
    }
}

fun startPinFlow(hasPasscode: Boolean): PinFlowState {
    return if (hasPasscode) {
        PinFlowState(step = PinStep.CURRENT, hasPasscode = true)
    } else {
        PinFlowState(step = PinStep.NEW, hasPasscode = false)
    }
}

fun isTrivialPin(p: String): Boolean {
    if (p == "0000" || p == "1111" || p == "2222" || p == "3333" || p == "4444" ||
        p == "5555" || p == "6666" || p == "7777" || p == "8888" || p == "9999" ||
        p == "1234" || p == "4321" || p == "0123" || p == "3210") return true
    return false
}
