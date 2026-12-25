package app.opentodo.wear

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WearScheduleDisplayTest {
    @Test
    fun usesTheDevicesDateOrder() {
        assertEquals("11.12.26", display(Locale.GERMANY, "HH:mm").dateLabel("2026-12-11"))
        assertEquals("12/11/26", display(Locale.US, "h:mm a").dateLabel("2026-12-11"))
    }

    @Test
    fun usesTheDevicesClockFormat() {
        assertEquals("17:05", display(Locale.GERMANY, "HH:mm").timeLabel("17:05"))
        assertEquals("5:05 PM", display(Locale.US, "h:mm a").timeLabel("17:05:00"))
        assertEquals("12:00 AM", display(Locale.US, "h:mm a").timeLabel("00:00"))
    }

    @Test
    fun doesNotShiftAStoredDayOrHourEvenWithDaylightSaving() {
        val format = display(Locale.US, "HH:mm")
        assertEquals("3/8/26", format.dateLabel("2026-03-08"))
        assertEquals("02:30", format.timeLabel("02:30"))
    }

    @Test
    fun omitsEmptyOrMalformedValuesInsteadOfShowingTheWireFormat() {
        val format = display(Locale.GERMANY, "HH:mm")
        assertNull(format.dateLabel(null))
        assertNull(format.dateLabel("2026-02-29"))
        assertNull(format.dateLabel("2026-12-11T00:00:00Z"))
        assertNull(format.timeLabel(null))
        assertNull(format.timeLabel(""))
        assertNull(format.timeLabel("24:00"))
    }

    private fun display(locale: Locale, clockPattern: String): WearScheduleDisplay {
        val differentZone = TimeZone.getTimeZone("America/Los_Angeles")
        val date = DateFormat.getDateInstance(DateFormat.SHORT, locale).apply { timeZone = differentZone }
        val time = SimpleDateFormat(clockPattern, locale).apply { timeZone = differentZone }
        return WearScheduleDisplay(date, time)
    }
}
