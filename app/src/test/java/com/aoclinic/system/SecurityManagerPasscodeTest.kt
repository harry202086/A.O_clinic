package com.aoclinic.system

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val Context.testDataStore by preferencesDataStore(name = "security_prefs")

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SecurityManagerPasscodeTest {

    private lateinit var context: Context
    private lateinit var securityManager: SecurityManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        securityManager = SecurityManager(context)
    }

    @Test
    fun testSetPasscodeAndVerifyPasscodePbkdf2() = runBlocking {
        securityManager.setPasscode("1234")

        assertTrue(securityManager.verifyPasscode("1234"))
        assertFalse(securityManager.verifyPasscode("4321"))

        val stored: String? = securityManager.passcodeFlow.first()
        assertTrue(stored != null && stored.startsWith("pbkdf2:v1:"))
    }

    @Test
    fun testLegacySha256Migration() = runBlocking {
        val bytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest("1234".toByteArray(Charsets.UTF_8))
        val legacyHash = bytes.joinToString("") { "%02x".format(it) }

        val key = stringPreferencesKey("app_passcode")
        context.testDataStore.edit { prefs ->
            prefs[key] = legacyHash
        }

        assertTrue(securityManager.verifyPasscode("1234"))

        val upgraded: String? = securityManager.passcodeFlow.first()
        assertTrue(upgraded != null && upgraded.startsWith("pbkdf2:v1:"))
    }
}
