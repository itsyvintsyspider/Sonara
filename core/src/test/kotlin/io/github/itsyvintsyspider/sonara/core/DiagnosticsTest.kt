package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class DiagnosticsTest {
    @Test
    fun `report shows real state without naming apps`() {
        val report = diagnosticsReport(
            DiagnosticsInput(
                "0.1.0", "Phone", "16", enabled = true, bypassed = false, Mode.NON_LEGACY, 1, headphoneCorrection = true, quietListening = false,
                mapOf("DUMP" to false), dynamicsProcessingAvailable = true,
                listOf(EffectStatus(Target(9, "com.secret.player"), AttachState.NO_CONTROL)), emptyList(),
            ),
        )
        assertContains(report, "App 1, session 9: Another app has control")
        assertContains(report, "DUMP: missing")
        assertFalse("com.secret.player" in report)
    }
}
