package com.aoclinic.security

import com.aoclinic.data.repo.AuditActions
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AuditActionWhitelistTest {
    @Test
    fun testAllAuditActionsAreWhitelistedInRules() {
        var rulesFile = File("firestore.rules")
        if (!rulesFile.exists()) {
            rulesFile = File("../firestore.rules")
        }
        if (!rulesFile.exists()) {
            rulesFile = File("../../firestore.rules")
        }

        assertTrue("firestore.rules must exist (found at ${rulesFile.absolutePath})", rulesFile.exists())
        val rulesContent = rulesFile.readText()

        for (action in AuditActions.ALL_ACTIONS) {
            assertTrue("Action '$action' from AuditActions must be present in firestore.rules", rulesContent.contains("'$action'"))
        }
    }
}
