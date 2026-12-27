package com.example

import com.example.data.repository.OvertimeRepository
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrivacyConsentAndRetentionPolicyTest {

    @Test
    fun privacyPolicyVersionAndConsentDeclaration_matchLivePolicy() {
        assertEquals("2026-12-27", OvertimeRepository.PRIVACY_POLICY_VERSION)
        assertTrue(OvertimeRepository.CONSENT_DECLARATION.contains("Privacy Policy"))
        assertFalse(OvertimeRepository.CONSENT_DECLARATION.contains("Terms", ignoreCase = true))

        val now = 1_798_358_400_000L
        val audit = OvertimeRepository.buildConsentAuditMap(
            isGiven = true,
            consentMillis = now,
            includeServerTimestamp = false
        )
        assertEquals(true, audit["isConsentGiven"])
        assertEquals("2026-12-27", audit["policyVersion"])
        assertEquals(OvertimeRepository.CONSENT_DECLARATION, audit["consentDeclaration"])
        assertEquals(now, audit["consentTimestamp"])
        assertNotNull(audit["consentDateTimeBD"])
        assertNotNull(audit["consentDateTimeIso"])
    }

    @Test
    fun preserveExistingConsentAudit_keepsHistoricalValuesImmutable() {
        val originalServerTs = Timestamp(1_760_000_000L, 0)
        val existingAudit = mapOf<String, Any?>(
            "isConsentGiven" to true,
            "policyVersion" to "2026-10-30",
            "appVersion" to "1.1.10",
            "consentDeclaration" to "Original historical declaration",
            "consentTimestamp" to 1_760_000_000_000L,
            "consentDateTimeBD" to "2025-10-09 05:06:40 PM (Asia/Dhaka, UTC+06:00)",
            "consentDateTimeIso" to "2025-10-09T11:06:40Z",
            "consentServerTimestamp" to originalServerTs
        )
        val preserved = OvertimeRepository.preserveExistingConsentAudit(
            existingCloudAudit = existingAudit,
            fallbackConsentMillis = 1_798_358_400_000L
        )
        assertEquals("2026-10-30", preserved["policyVersion"])
        assertEquals("1.1.10", preserved["appVersion"])
        assertEquals("Original historical declaration", preserved["consentDeclaration"])
        assertEquals(1_760_000_000_000L, preserved["consentTimestamp"])
        assertEquals(originalServerTs, preserved["consentServerTimestamp"])

        // When fields are missing, only missing fields are backfilled
        val partial = mapOf<String, Any?>("isConsentGiven" to true, "policyVersion" to "2026-10-30")
        val backfilled = OvertimeRepository.preserveExistingConsentAudit(
            existingCloudAudit = partial,
            fallbackConsentMillis = 1_798_358_400_000L
        )
        assertEquals("2026-10-30", backfilled["policyVersion"])
        assertEquals(OvertimeRepository.CONSENT_DECLARATION, backfilled["consentDeclaration"])
        assertEquals(1_798_358_400_000L, backfilled["consentTimestamp"])
        assertNotNull(backfilled["consentServerTimestamp"])
    }

    @Test
    fun tombstoneData_emitsLegacyExpireAtLongAndFirestoreTimestamp() {
        val writeTime = 1_798_358_400_000L
        val data = OvertimeRepository.buildTombstoneData(
            collectionType = "OT",
            targetId = "2026-12-27",
            writeSyncTime = writeTime
        )
        val expectedExpireMs = writeTime + 30L * 24L * 60L * 60L * 1000L
        assertEquals("OT", data["collectionType"])
        assertEquals("2026-12-27", data["targetId"])
        assertEquals(writeTime, data["deletedAt"])
        assertEquals(writeTime, data["updatedAt"])
        assertEquals(expectedExpireMs, data["expireAt"])

        val ts = data["expireAtTimestamp"] as? Timestamp
        assertNotNull(ts)
        assertEquals(expectedExpireMs / 1000L, ts!!.seconds)
    }

    @Test
    fun expiredTombstoneSweep_enforces24HourThrottleAndHandlesClockSkew() {
        val dayMs = OvertimeRepository.EXPIRED_TOMBSTONE_SWEEP_INTERVAL_MS
        assertEquals(24L * 60L * 60L * 1000L, dayMs)

        assertTrue(OvertimeRepository.shouldRunExpiredTombstoneSweep(nowMs = 10_000L, lastSweepMs = 0L))
        assertFalse(OvertimeRepository.shouldRunExpiredTombstoneSweep(nowMs = 10_000L + dayMs - 1L, lastSweepMs = 10_000L))
        assertTrue(OvertimeRepository.shouldRunExpiredTombstoneSweep(nowMs = 10_000L + dayMs, lastSweepMs = 10_000L))
        // Clock skewed backward -> recover safely instead of stalling forever
        assertTrue(OvertimeRepository.shouldRunExpiredTombstoneSweep(nowMs = 5_000L, lastSweepMs = 10_000L))
    }

    @Test
    fun profileToMap_doesNotOverwriteConsentAudit_andTrashIncludesTimestampTtl() {
        val repoFile = sequenceOf(
            File("src/main/java/com/example/data/repository/OvertimeRepository.kt"),
            File("app/src/main/java/com/example/data/repository/OvertimeRepository.kt")
        ).firstOrNull { it.exists() }
        assertNotNull("OvertimeRepository.kt must be readable for contract test", repoFile)
        val source = repoFile!!.readText()

        val profileToMapBlock = source.substringAfter("internal fun profileToMap(").substringBefore("internal fun overtimeToMap(")
        assertFalse(
            "profileToMap must not rewrite consentAudit during routine profile syncs",
            profileToMapBlock.contains("map[\"consentAudit\"]")
        )

        val trashToMapBlock = source.substringAfter("internal fun trashToMap(").substringBefore("internal fun mapToTrash(")
        assertTrue(
            "trashToMap must include expireAtTimestamp for Firestore native TTL Policy",
            trashToMapBlock.contains("\"expireAtTimestamp\" to Timestamp(Date(expireAt))")
        )
    }
}
