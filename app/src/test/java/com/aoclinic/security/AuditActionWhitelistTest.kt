package com.aoclinic.security

import com.aoclinic.data.repo.AuditActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

fun findRawActionViolations(root: File): List<String> {
    val violations = mutableListOf<String>()
    if (!root.exists()) return violations

    val kotlinFiles = root.walkTopDown().filter { it.isFile && it.extension == "kt" && !it.name.equals("AuditActions.kt") }
    for (file in kotlinFiles) {
        var text = file.readText()
        text = text.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
        text = text.lines().map { line ->
            val commentIdx = line.indexOf("//")
            if (commentIdx != -1) line.substring(0, commentIdx) else line
        }.joinToString("\n")

        val normalized = text.replace(Regex("\\s+"), " ")

        val actionAssignmentRegex = Regex("""action\s*=\s*("[^"]+")""")
        for (match in actionAssignmentRegex.findAll(normalized)) {
            val rhs = match.groupValues[1]
            violations.add(rhs)
        }

        val putActionRegex = Regex("""put\(\s*"action"\s*,\s*("[^"]+")\s*\)""")
        for (match in putActionRegex.findAll(normalized)) {
            val rhs = match.groupValues[1]
            violations.add(rhs)
        }
    }
    return violations
}

class AuditActionWhitelistTest {
    @Test
    fun testAllAuditActionsAreWhitelistedInRulesAndNoRawStringsInMain() {
        var rulesFile = File("firestore.rules")
        if (!rulesFile.exists()) { rulesFile = File("../firestore.rules") }
        if (!rulesFile.exists()) { rulesFile = File("../../firestore.rules") }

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
        if (!mainDir.exists()) { mainDir = File("../app/src/main") }
        if (!mainDir.exists()) { mainDir = File("../../app/src/main") }

        val violations = findRawActionViolations(mainDir)
        assertTrue("No raw action string literals or interpolated strings should be assigned directly in app/src/main. Violations: $violations", violations.isEmpty())
    }

    @Test
    fun testGuardFailsOnUnknownLiteral() {
        val tempDir = Files.createTempDirectory("audit_test_fixture").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText("""
                package com.aoclinic.test
                class TestRepo {
                    val action = "UNKNOWN_HACK_ACTION" // comment
                }
            """.trimIndent())

            val violations = findRawActionViolations(tempDir)
            assertTrue("Guard must detect unknown literal violation", violations.contains("\"UNKNOWN_HACK_ACTION\""))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testGuardFailsOnInterpolatedString() {
        val tempDir = Files.createTempDirectory("audit_test_fixture").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText(
                "package com.aoclinic.test\n" +
                "class TestRepo {\n" +
                "    val eventType = \"VERIFIED\"\n" +
                "    val action = \"PATIENT_ALLERGY_\$eventType\"\n" +
                "}\n"
            )

            val violations = findRawActionViolations(tempDir)
            assertTrue("Guard must detect interpolated action string violation", violations.any { it.contains("PATIENT_ALLERGY_") })
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
