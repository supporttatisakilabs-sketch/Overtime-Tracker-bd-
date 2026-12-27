package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FirestoreRulesContractTest {

    private fun loadRules(): String {
        val f = File("firestore.rules").let {
            if (it.exists()) it else File("../firestore.rules")
        }
        assertTrue("firestore.rules must exist at ${f.absolutePath}", f.exists())
        return f.readText()
    }

    @Test
    fun firestoreRules_matchesMinimalSpecWithAdminUidAndAllFiveAppConfigDocs() {
        val rules = loadRules()

        assertTrue(rules.contains("rules_version = '2';"))
        // isAdmin pins exact UID + verified email
        assertTrue(rules.contains("request.auth.uid == 'J51IP26d1kbXst8cf7VFe9SI4xJ2'"))
        assertTrue(rules.contains("request.auth.token.email == 'freefiremahmud072@gmail.com'"))
        assertTrue(rules.contains("request.auth.token.email_verified == true"))

        // Users + all 9 private subcollections
        assertTrue(rules.contains("allow get, create, update, delete: if isOwner(userId);"))
        assertTrue(rules.contains("allow list: if isAdmin();"))
        listOf(
            "overtime_records",
            "piece_rate_records",
            "monthly_salary_settings",
            "deduction_records",
            "trash_records",
            "festival_bonuses",
            "deleted_records",
            "personal_expenses",
            "cleared_months"
        ).forEach { sub ->
            assertTrue("Missing subcollection $sub", rules.contains("match /$sub/"))
        }

        // All 6 app_config docs readable via get; write/list admin-only; delete forbidden
        listOf(
            "'version_control'",
            "'remote_flags'",
            "'in_app_notices'",
            "'support_links'",
            "'domain_presets'",
            "'sync_manifest'"
        ).forEach { docId ->
            assertTrue("Missing app_config doc $docId", rules.contains(docId))
        }
        assertTrue(rules.contains("allow list, create, update: if isAdmin();"))
        assertTrue(rules.contains("allow delete: if false;"))

        // All 5 OT Admin collections
        listOf(
            "match /admin_announcements/{announcementId}",
            "match /admin_metrics_snapshots/{dateId}",
            "match /admin_config_history/{historyId}",
            "match /admin_audit_logs/{logId}",
            "match /admin_security/{uid}"
        ).forEach { col ->
            assertTrue("Missing admin collection $col", rules.contains(col))
        }
        assertTrue(rules.contains("allow read, write: if isAdmin() && request.auth.uid == uid;"))

        // Default deny & no extra custom field validation functions
        assertTrue(rules.contains("match /{document=**}"))
        assertTrue(rules.contains("allow read, write: if false;"))
        assertFalse("Should not contain removed extra field validation", rules.contains("consentAuditAllowedKeys"))
        assertFalse("Should not contain removed extra field validation", rules.contains("overtimeAllowedKeys"))
    }
}
