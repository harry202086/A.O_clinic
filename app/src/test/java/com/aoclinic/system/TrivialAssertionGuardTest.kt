package com.aoclinic.system

import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class TrivialAssertionGuardTest {

    @Test
    fun scanTestsForTrivialAssertions() {
        val foundDirs: List<File> = listOf(
            File("src/test"),
            File("app/src/test"),
            File("../app/src/test"),
            File("src/androidTest"),
            File("app/src/androidTest"),
            File("../app/src/androidTest")
        ).filter { it.exists() }

        if (foundDirs.isEmpty()) {
            fail("Could not find test directories")
            return
        }

        val violations = mutableListOf<String>()

        foundDirs.forEach { dir ->
            dir.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
                val lines = file.readLines()

                lines.forEachIndexed { index, line ->
                    val trimmed = line.trim()
                    val lineNum = index + 1

                    if (trimmed.matches(Regex("assertTrue\\s*\\(\\s*true\\s*\\).*"))) {
                        violations.add("${file.name}:$lineNum: assertTrue(true) is forbidden")
                    }
                    if (trimmed.matches(Regex("assertFalse\\s*\\(\\s*false\\s*\\).*"))) {
                        violations.add("${file.name}:$lineNum: assertFalse(false) is forbidden")
                    }
                    val literalCompareRegex = Regex("assertEquals\\s*\\(\\s*(['\"].*?['\"]|\\d+(?:\\.\\d+)?|true|false)\\s*,\\s*\\1\\s*\\)")
                    if (literalCompareRegex.containsMatchIn(trimmed)) {
                        violations.add("${file.name}:$lineNum: comparing a literal with itself is forbidden: $trimmed")
                    }
                }
            }
        }

        if (violations.isNotEmpty()) {
            fail("Trivial assertion guard failed:\n" + violations.joinToString("\n"))
        }
    }
}
