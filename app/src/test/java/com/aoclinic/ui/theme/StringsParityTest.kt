package com.aoclinic.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StringsParityTest {

    @Test
    fun testStringsParityAndNonBlank() {
        verifyObjectStrings(EnglishStrings, ArabicStrings, "AppStrings")
    }

    private fun verifyObjectStrings(enObj: Any, arObj: Any, path: String) {
        val enGetters = enObj.javaClass.declaredMethods
            .filter { it.parameterCount == 0 && !it.name.contains("$") && it.name != "hashCode" && it.name != "toString" && it.name != "getClass" }
            .associateBy { it.name }
        val arGetters = arObj.javaClass.declaredMethods
            .filter { it.parameterCount == 0 && !it.name.contains("$") && it.name != "hashCode" && it.name != "toString" && it.name != "getClass" }
            .associateBy { it.name }

        assertEquals("Getters count mismatch at $path (${enGetters.keys} vs ${arGetters.keys})", enGetters.keys, arGetters.keys)

        enGetters.forEach { (name, enMethod) ->
            val arMethod = arGetters[name]!!
            enMethod.isAccessible = true
            arMethod.isAccessible = true
            val enVal = enMethod.invoke(enObj)
            val arVal = arMethod.invoke(arObj)
            val currentPath = "$path.$name"

            assertNotNull("English value for $currentPath is null", enVal)
            assertNotNull("Arabic value for $currentPath is null", arVal)

            if (enVal is String || arVal is String) {
                assertTrue("English value for $currentPath is not a String", enVal is String)
                assertTrue("Arabic value for $currentPath is not a String", arVal is String)
                assertFalse("English string at $currentPath is blank", (enVal as String).isBlank())
                assertFalse("Arabic string at $currentPath is blank", (arVal as String).isBlank())
            } else if (enVal != null && arVal != null && isDataClass(enVal.javaClass)) {
                verifyObjectStrings(enVal, arVal, currentPath)
            }
        }
    }

    private fun isDataClass(clazz: Class<*>): Boolean {
        return clazz.name.startsWith("com.aoclinic.ui.theme.")
    }
}
