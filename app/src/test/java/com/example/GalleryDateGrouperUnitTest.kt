package com.example

import com.example.data.GalleryDateGrouper
import com.example.ui.components.SectionedScrollLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class GalleryDateGrouperUnitTest {

    private fun epochSeconds(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        tz: TimeZone = TimeZone.getTimeZone("UTC")
    ): Long {
        val cal = Calendar.getInstance(tz).apply {
            set(year, month - 1, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 1000L
    }

    @Test
    fun `formatSectionHeader formats today yesterday same year past year and unknown`() {
        val tz = TimeZone.getTimeZone("UTC")
        val nowMillis = epochSeconds(2026, 12, 8, 12, tz) * 1000L

        val todayFmt = GalleryDateGrouper.formatSectionHeader(
            timestampSeconds = epochSeconds(2026, 12, 8, 9, tz),
            todayLabel = "Tänään",
            yesterdayLabel = "Eilen",
            unknownLabel = "Tuntematon päivämäärä",
            nowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals("Tänään", todayFmt.primaryLabel)
        assertEquals("8.12.2026", todayFmt.secondaryDateLabel)
        assertEquals("8.12.", todayFmt.compactPillSecondary)

        val yesterdayFmt = GalleryDateGrouper.formatSectionHeader(
            timestampSeconds = epochSeconds(2026, 12, 7, 18, tz),
            todayLabel = "Tänään",
            yesterdayLabel = "Eilen",
            unknownLabel = "Tuntematon päivämäärä",
            nowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals("Eilen", yesterdayFmt.primaryLabel)
        assertEquals("7.12.2026", yesterdayFmt.secondaryDateLabel)

        val sameYearFmt = GalleryDateGrouper.formatSectionHeader(
            timestampSeconds = epochSeconds(2026, 11, 20, 10, tz),
            todayLabel = "Tänään",
            yesterdayLabel = "Eilen",
            unknownLabel = "Tuntematon päivämäärä",
            nowMillis = nowMillis,
            timeZone = tz
        )
        assertTrue(sameYearFmt.primaryLabel.contains("marraskuuta", ignoreCase = true))
        assertEquals("20.11.2026", sameYearFmt.secondaryDateLabel)
        assertEquals("20.11.", sameYearFmt.compactPillPrimary)

        val pastYearFmt = GalleryDateGrouper.formatSectionHeader(
            timestampSeconds = epochSeconds(2025, 5, 1, 10, tz),
            todayLabel = "Tänään",
            yesterdayLabel = "Eilen",
            unknownLabel = "Tuntematon päivämäärä",
            nowMillis = nowMillis,
            timeZone = tz
        )
        assertTrue(pastYearFmt.primaryLabel.contains("2025"))
        assertEquals("1.5.", pastYearFmt.compactPillPrimary)
        assertEquals("2025", pastYearFmt.compactPillSecondary)

        val unknownFmt = GalleryDateGrouper.formatSectionHeader(
            timestampSeconds = 0L,
            todayLabel = "Tänään",
            yesterdayLabel = "Eilen",
            unknownLabel = "Tuntematon päivämäärä",
            nowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals("Tuntematon päivämäärä", unknownFmt.primaryLabel)
        assertEquals("?", unknownFmt.compactPillPrimary)
    }

    @Test
    fun `sectioned scroll lookup maps offsets back to first item of row and photo index`() {
        // Header at y=0, 3 items in row 1 at y=50, header at y=200, 1 item at y=260
        val lookup = SectionedScrollLookup(
            itemTops = floatArrayOf(0f, 50f, 50f, 50f, 200f, 260f),
            itemPhotoIndices = intArrayOf(0, 0, 1, 2, 3, 3),
            totalHeightPx = 400f
        )

        assertEquals(0, lookup.findItemIndexAtY(10f))
        assertEquals(1, lookup.findItemIndexAtY(60f))
        assertEquals(4, lookup.findItemIndexAtY(210f))
        assertEquals(5, lookup.findItemIndexAtY(300f))
        assertEquals(3, lookup.photoIndexForFraction(1.0f, viewportHeightPx = 100f))
    }
}
