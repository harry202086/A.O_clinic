package com.aoclinic.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LockScreenNoBackHandlerTest {

    @Test
    fun testLockScreenHasNoBackHandlerAndKeepsForgotPin() {
        val file1 = File("src/main/java/com/aoclinic/ui/screens/LockScreen.kt")
        val file2 = File("app/src/main/java/com/aoclinic/ui/screens/LockScreen.kt")
        val source = when {
            file1.exists() -> file1.readText()
            file2.exists() -> file2.readText()
            else -> throw IllegalStateException("LockScreen.kt not found")
        }

        assertFalse("LockScreen must not contain BackHandler", source.contains("BackHandler"))
        assertTrue("LockScreen must still contain forgot_pin", source.contains("forgot_pin"))
    }
}
