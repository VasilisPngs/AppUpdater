package com.vasilispngs.appupdater.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class PlayDateTest {
    private val dec5 = LocalDate.of(2026, 12, 5).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun `parses Play Store dates across locales, dots, and non-breaking spaces`() {
        assertEquals(dec5, parsePlayDate("Dec 5, 2026", Locale.US))
        assertEquals(dec5, parsePlayDate("Dec. 5, 2026", Locale.US))
        assertEquals(dec5, parsePlayDate("5 Dec 2026", Locale.UK))
        assertEquals(dec5, parsePlayDate("Dec\u00A05,\u202F2026", Locale.GERMANY))
        assertEquals(dec5, parsePlayDate("5 \u0394\u03b5\u03ba 2026", Locale.forLanguageTag("el-GR")))
        assertNull(parsePlayDate("   ", Locale.US))
    }
}
