package com.example.avitomp4converter.telemetry

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import org.junit.Test

class VersionTelemetryManagerTest {

    @Test
    fun shouldReport_returnsTrueOnFirstRunAndVersionUpgrade() {
        val now = 1_700_000_000_000L

        assertTrue(
            VersionTelemetryManager.shouldReport(
                currentVersionCode = 7,
                lastReportedVersionCode = -1,
                lastReportedAtMs = 0L,
                nowMs = now
            )
        )

        assertTrue(
            VersionTelemetryManager.shouldReport(
                currentVersionCode = 7,
                lastReportedVersionCode = 6,
                lastReportedAtMs = now - 60_000L,
                nowMs = now
            )
        )
    }

    @Test
    fun shouldReport_throttlesSameVersionWithinIntervalAndAllowsAfter() {
        val now = 1_700_000_000_000L
        val sixHoursMs = 6L * 60L * 60L * 1000L
        val twelveHoursMs = VersionTelemetryManager.HEARTBEAT_INTERVAL_MS

        assertFalse(
            VersionTelemetryManager.shouldReport(
                currentVersionCode = 7,
                lastReportedVersionCode = 7,
                lastReportedAtMs = now - sixHoursMs,
                nowMs = now
            )
        )

        assertTrue(
            VersionTelemetryManager.shouldReport(
                currentVersionCode = 7,
                lastReportedVersionCode = 7,
                lastReportedAtMs = now - twelveHoursMs,
                nowMs = now
            )
        )
    }

    @Test
    fun buildHeartbeatPayload_clampsAndMatchesExpectedFields() {
        val payload = VersionTelemetryManager.buildHeartbeatPayload(
            versionName = "  1.5.1  ",
            versionCode = 7,
            androidSdk = 35,
            languageCode = "tr"
        )

        assertEquals(setOf("versionName", "versionCode", "androidSdk", "language"), payload.keys)
        assertEquals("1.5.1", payload["versionName"])
        assertEquals(7, payload["versionCode"])
        assertEquals(35, payload["androidSdk"])
        assertEquals("tr", payload["language"])
    }
}
