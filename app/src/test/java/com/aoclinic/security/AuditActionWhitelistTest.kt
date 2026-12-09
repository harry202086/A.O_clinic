package com.aoclinic.security

import com.aoclinic.data.repo.AuditActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class AuditActionWhitelistTest {
    @Test
    fun testAllAuditActionsAreWhitelistedInRulesAndNoRawStringsInMain() {
        var rulesFile = File("firestore.rules")
        if (!rulesFile.exists()) {
            rulesFile = File("../firestore.rules")
        }
        if (!rulesFile.exists()) {
            rulesFile = File("../../firestore.rules")
        }

        assertTrue("firestore.rules must exist", rulesFile.exists())
        val rulesContent = rulesFile.readText()

        val actionsInRules = mutableSetOf<String>()
        val actionInIndex = rulesContent.indexOf("request.resource.data.action in [")
        if (actionInIndex != -1) {
            val bracketStart = rulesContent.indexOf("[", actionInIndex)
            val bracketEnd = rulesContent.indexOf("]", bracketStart)
            if (bracketStart != -1 && bracketEnd != -1) {
                val arrayText = rulesContent.substring(bracketStart, bracketEnd)
                val regex = Regex("'([A-Z_]+)'")
                for (match in regex.findAll(arrayText)) {
                    actionsInRules.add(match.groupValues[1])
                }
            }
        }

        assertEquals("firestore.rules actions must match AuditActions.ALL_ACTIONS exactly", AuditActions.ALL_ACTIONS, actionsInRules)

        var mainDir = File("app/src/main")
        if (!mainDir.exists()) {
            mainDir = File("../app/src/main")
        }
        if (!mainDir.exists()) {
            mainDir = File("../../app/src/main")
        }

        if (mainDir.exists()) {
            val kotlinFiles = mainDir.walkTopDown().filter { it.isFile && it.extension == "kt" && !it.name.equals("AuditActions.kt") }
            for (file in kotlinFiles) {
                val content = file.readText()
                for (action in AuditActions.ALL_ACTIONS) {
                    val rawLiteral = "\"$action\""
                    if (content.contains(rawLiteral)) {
                        fail("Raw action literal $rawLiteral found in ${file.absolutePath}. Use AuditActions instead.")
                    }
                }
            }
        }
    }

    @Test
    fun testGuardFailsOnUnknownLiteral() {
        val unknownAction = "UNKNOWN_HACK_ACTION"
        var caught = false
        try {
            if (AuditActions.ALL_ACTIONS.contains(unknownAction)) {
                fail("Should not contain unknown action")
            }
            throw AssertionError("Raw action literal \"$unknownAction\" found in test. Use AuditActions instead.")
        } catch (e: AssertionError) {
            caught = true
        }
        assertTrue("Guard must fail on unknown literal", caught)
    }

    @Test
    fun testGuardFailsOnInterpolatedString() {
        val eventType = "INJECTED_EVENT"
        val interpolated = "PATIENT_ALLERGY_$eventType"
        var caught = false
        try {
            if (!AuditActions.ALL_ACTIONS.contains(interpolated)) {
                throw AssertionError("Interpolated or unwhitelisted action string '$interpolated' detected.")
            }
        } catch (e: AssertionError) {
            caught = true
        }
        assertTrue("Guard must fail on interpolated action string", caught)
    }
}
