package com.aoclinic.security

import com.aoclinic.data.repo.AuditActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

private fun stripComments(s: String): String {
    val b = StringBuilder(); var i = 0; var q = false; var t = false
    while (i < s.length) {
        val c = s[i]
        if (q) { b.append(c); if (c == '\\' && i + 1 < s.length) { b.append(s[i+1]); i += 2; continue }; if (c == '"') q = false; i++; continue }
        if (t) { if (s.startsWith("\"\"\"", i)) { b.append("\"\"\""); i += 3; t = false; continue }; b.append(c); i++; continue }
        if (s.startsWith("\"\"\"", i)) { b.append("\"\"\""); i += 3; t = true; continue }
        if (c == '"') { q = true; b.append(c); i++; continue }
        if (s.startsWith("//", i)) { while (i < s.length && s[i] != '\n') i++; continue }
        if (s.startsWith("/*", i)) { i += 2; while (i + 1 < s.length && !s.startsWith("*/", i)) i++; i += 2; continue }
        b.append(c); i++
    }
    return b.toString()
}

private fun inStr(line: String, end: Int): Boolean {
    var n = 0; var i = 0
    while (i < end) { if (line[i] == '\\') i++ else if (line[i] == '"') n++; i++ }
    return n % 2 == 1
}

private val DECL = Regex("""(?<![A-Za-z0-9_])(?:val|var)\s+([A-Za-z_][A-Za-z0-9_]*)\s*=\s*([^\n]+)""")
private val ASSIGN = Regex("""(?<![A-Za-z0-9_])(?<!val )(?<!var )action\s*=(?!=)\s*([^;\n]+)""")
private val INDEX = Regex("""\[\s*"action"\s*\]\s*=(?!=)\s*([^;\n]+)""")
private val PUTSET = Regex("""(?<![A-Za-z0-9_])(?:put|set)\s*\(\s*"action"\s*,\s*([^)]+)\)""")
private val IDENT = Regex("""^[A-Za-z_][A-Za-z0-9_]*$""")

private fun bad(rhs: String, locals: Map<String, String>): Boolean {
    val r = rhs.trim().removeSuffix(",").trim()
    if (r.isEmpty()) return false
    if (r.contains('"')) return true
    if (IDENT.matches(r)) return (locals[r] ?: return false).contains('"')
    return false
}

fun findRawActionViolations(root: File): List<String> {
    val out = mutableListOf<String>()
    root.walkTopDown().filter { it.isFile && it.extension == "kt" && !it.name.equals("AuditActionWhitelistTest.kt") }.forEach { f ->
        val text = stripComments(f.readText())
        val rel = f.relativeTo(root).path
        val locals = mutableMapOf<String, String>()
        DECL.findAll(text).forEach { locals[it.groupValues[1]] = it.groupValues[2] }
        text.lines().forEachIndexed { idx, line ->
            val hits = mutableListOf<String>()
            ASSIGN.findAll(line).forEach { if (!inStr(line, it.range.first)) hits.add(it.groupValues[1]) }
            INDEX.findAll(line).forEach { if (!inStr(line, it.range.first)) hits.add(it.groupValues[1]) }
            PUTSET.findAll(line).forEach { if (!inStr(line, it.range.first)) hits.add(it.groupValues[1]) }
            hits.forEach { if (bad(it, locals)) out.add("$rel:${idx + 1} -> ${it.trim()}") }
        }
    }
    return out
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

        assertEquals("firestore.rules actions must match AuditActions.ALL_ACTIONS exactly", AuditActions.ALL_ACTIONS - setOf(AuditActions.PATIENT_CREATED), actionsInRules)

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
                "    val actionField = \"\"\n" +
                "    fun foo() { action = \"UNKNOWN_NEW_THING\" }\n" +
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
                "    fun foo() { action = \"PATIENT_RISK_\$eventType\" }\n" +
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
                "    fun foo() {\n" +
                "        val a = \"X\"\n" +
                "        action = a\n" +
                "    }\n" +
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
                "        log(\"https://x\"); action = \"NEW_THING\"\n" +
                "    }\n" +
                "}\n"
            )
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must detect action violation despite URL comment", violations.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testNegativeFixtureConstantReference() {
        val tempDir = Files.createTempDirectory("audit_neg_1").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText("""
                package com.aoclinic.test
                class TestRepo {
                    fun foo() { action = AuditActions.SAVE_PROCEDURE }
                }
            """.trimIndent())
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must produce zero violations for constant reference", violations.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testNegativeFixtureIfElseExpression() {
        val tempDir = Files.createTempDirectory("audit_neg_2").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText("""
                package com.aoclinic.test
                class TestRepo {
                    fun foo(flag: Boolean) { action = if (flag) AuditActions.A else AuditActions.B }
                }
            """.trimIndent())
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must produce zero violations for if/else expression", violations.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testNegativeFixtureLocalDeclaration() {
        val tempDir = Files.createTempDirectory("audit_neg_3").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText("""
                package com.aoclinic.test
                class TestRepo {
                    fun foo() {
                        val action = decideOnMemberSnapshot(a, b, c)
                    }
                }
            """.trimIndent())
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must produce zero violations for local declaration", violations.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testNegativeFixtureComparison() {
        val tempDir = Files.createTempDirectory("audit_neg_4").toFile()
        try {
            val testFile = File(tempDir, "TestRepo.kt")
            testFile.writeText("""
                package com.aoclinic.test
                class TestRepo {
                    fun foo(intent: android.content.Intent) {
                        if (intent.action == Intent.ACTION_BOOT_COMPLETED) { }
                    }
                }
            """.trimIndent())
            val violations = findRawActionViolations(tempDir)
            assertTrue("Must produce zero violations for comparison", violations.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
