package com.aoclinic.security

import com.aoclinic.data.repo.AuditActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

fun stripCommentsPreservingStringsAndNewlines(text: String): String {
    val out = StringBuilder()
    var i = 0
    val len = text.length
    var inLineComment = false
    var inBlockComment = false
    var inString = false
    var tripleString = false

    while (i < len) {
        val c = text[i]
        val next = if (i + 1 < len) text[i + 1] else '\u0000'
        val next2 = if (i + 2 < len) text[i + 2] else '\u0000'

        if (inLineComment) {
            if (c == '\n') {
                inLineComment = false
                out.append(c)
            } else {
                out.append(' ')
            }
            i++
        } else if (inBlockComment) {
            if (c == '*' && next == '/') {
                inBlockComment = false
                out.append("  ")
                i += 2
            } else {
                if (c == '\n') out.append('\n') else out.append(' ')
                i++
            }
        } else if (tripleString) {
            if (c == '"' && next == '"' && next2 == '"') {
                tripleString = false
                out.append("\"\"\"")
                i += 3
            } else {
                out.append(c)
                i++
            }
        } else if (inString) {
            if (c == '"' && (i == 0 || text[i - 1] != '\\')) {
                inString = false
                out.append('"')
                i++
            } else {
                out.append(c)
                i++
            }
        } else {
            if (c == '/' && next == '/') {
                inLineComment = true
                out.append("  ")
                i += 2
            } else if (c == '/' && next == '*') {
                inBlockComment = true
                out.append("  ")
                i += 2
            } else if (c == '"' && next == '"' && next2 == '"') {
                tripleString = true
                out.append("\"\"\"")
                i += 3
            } else if (c == '"') {
                inString = true
                out.append('"')
                i++
            } else {
                out.append(c)
                i++
            }
        }
    }
    return out.toString()
}

fun findRawActionViolations(root: File): List<String> {
    val violations = mutableListOf<String>()
    if (!root.exists()) return violations

    val kotlinFiles = root.walkTopDown().filter { it.isFile && it.extension == "kt" && !it.name.equals("AuditActionWhitelistTest.kt") }
    for (file in kotlinFiles) {
        val rawText = file.readText()
        val text = stripCommentsPreservingStringsAndNewlines(rawText)

        val validLocalVars = mutableSetOf<String>()
        val valAssignRegex = Regex("val\\s+([a-zA-Z0-9_]+)\\s*=\\s*(AuditActions\\.[a-zA-Z0-9_\\(\\)]+)")
        for (match in valAssignRegex.findAll(text)) {
            validLocalVars.add(match.groupValues[1])
        }

        val patterns = listOf(
            Regex("(?<![A-Za-z0-9_])action\\s*=\\s*([^;\\n]+)"),
            Regex("put\\(\\s*\"action\"\\s*,\\s*([^;\\n\\)]+)"),
            Regex("\\.set\\(\\s*\"action\"\\s*,\\s*([^;\\n\\)]+)"),
            Regex("map\\s*\\[\\s*\"action\"\\s*\\]\\s*=\\s*([^;\\n]+)")
        )

        for (pattern in patterns) {
            for (match in pattern.findAll(text)) {
                val rhs = match.groupValues[1].trim()
                val isAuditActionRef = rhs.startsWith("AuditActions.") || validLocalVars.contains(rhs)
                if (!isAuditActionRef) {
                    violations.add(rhs)
                }
            }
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
    fun testFixtureRawLiteralViolation() {
        val tempDir = Files.createTempDirectory("audit_fixture_1").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText(
                "package com.aoclinic.test\n" +
                "class TestRepo {\n" +
                "    val action = \"UNKNOWN_NEW_THING\"\n" +
                "}\n"
            )
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must detect raw literal violation", violations.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testFixtureInterpolatedLiteralViolation() {
        val tempDir = Files.createTempDirectory("audit_fixture_2").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText(
                "package com.aoclinic.test\n" +
                "class TestRepo {\n" +
                "    val eventType = \"VERIFIED\"\n" +
                "    val action = \"PATIENT_RISK_\$eventType\"\n" +
                "}\n"
            )
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must detect interpolated literal violation", violations.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testFixtureLocalVarIndirectionViolation() {
        val tempDir = Files.createTempDirectory("audit_fixture_3").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText(
                "package com.aoclinic.test\n" +
                "class TestRepo {\n" +
                "    val a = \"X\"\n" +
                "    val action = a\n" +
                "}\n"
            )
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must detect local var indirection violation", violations.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testFixturePutActionViolation() {
        val tempDir = Files.createTempDirectory("audit_fixture_4").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText(
                "package com.aoclinic.test\n" +
                "class TestRepo {\n" +
                "    fun foo() { put(\"action\", \"X\") }\n" +
                "}\n"
            )
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must detect put action violation", violations.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testFixtureSetActionViolation() {
        val tempDir = Files.createTempDirectory("audit_fixture_5").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText(
                "package com.aoclinic.test\n" +
                "class TestRepo {\n" +
                "    fun foo(m: MutableMap<String, Any>) { m.set(\"action\", \"X\") }\n" +
                "}\n"
            )
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must detect set action violation", violations.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testFixtureUrlCommentHandling() {
        val tempDir = Files.createTempDirectory("audit_fixture_6").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText(
                "package com.aoclinic.test\n" +
                "class TestRepo {\n" +
                "    fun foo() {\n" +
                "        val url = \"https://x\"\n" +
                "        val action = \"NEW_THING\"\n" +
                "    }\n" +
                "}\n"
            )
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must detect action violation despite URL comment", violations.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
