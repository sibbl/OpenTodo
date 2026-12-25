package app.opentodo.wear

import java.time.LocalTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ComposerDueTest {
    @Test fun changingAndClearingTimeStagesOnlyTheNewSchedule() {
        val blank = ComposerDue(null)
        val midnight = blank.withTime(LocalTime.MIDNIGHT)
        assertEquals(ComposerDue("today", LocalTime.MIDNIGHT), midnight)
        val original = ComposerDue.from("tomorrow", "00:00")
        assertEquals(original, midnight.withDate("tomorrow"))
        val changed = original.withTime(LocalTime.of(14, 35))
        assertNotEquals(original, changed)
        assertEquals(original, changed.withTime(LocalTime.MIDNIGHT))
        assertEquals(ComposerDue("tomorrow"), changed.withTime(null))
        assertEquals(blank, changed.withDate(null))
        assertEquals(blank, ComposerDue.from(null, "07:00"))
        assertEquals(ComposerDue("today"), ComposerDue.from("today", "25:00"))
    }

    @Test fun dayPartsRoundTripAndReplaceTheClock() {
        val snapshot = WearSnapshot.parse("""{"wearDayParts":true,"tasks":[{"id":"a","due":"2026-12-23","dayPart":"morning"}]}""")!!
        assertEquals(true, snapshot.dayParts)
        val row = snapshot.tasks.single()
        val before = ComposerDue.from(row.date, row.time, row.dayPart)
        assertEquals(DayPart.MORNING, before.part)
        val timed = before.withTime(LocalTime.NOON)
        assertEquals(null, timed.part)
        val evening = timed.withPart(DayPart.EVENING)
        assertEquals(null, evening.time)
        assertEquals(row.date, evening.token)
        assertEquals(ComposerDue(null), evening.withDate(null))
        val action = JSONObject(WearSnapshot.encodeAddAction("Coffee", "request", null, null, "morning", row.date))
        assertEquals("morning", action.getString("dayPart"))
        assertEquals(row.date, action.getString("dueDate"))
    }

    @Test fun capturesKeepThePickedDayEvenWhenDeliveredLate() {
        val line = WearSnapshot.composeQuickAddText(
            "Coffee 14:30", "tomorrow", priority = 2,
            today = "2026-12-31", time = LocalTime.MIDNIGHT,
        )
        assertEquals("2027-01-01 00:00 Coffee 14:30 p2", line)
        val payload = JSONObject(WearSnapshot.encodeAddAction(line, "request", null, null))
        assertEquals(line, payload.getString("text"))
        assertEquals("request", payload.getString("id"))
        assertEquals("Coffee tomorrow", WearSnapshot.composeQuickAddText("Coffee", "tomorrow"))
        val long = WearSnapshot.composeQuickAddText("a".repeat(510), today = "2026-12-31", time = LocalTime.NOON)
        assertEquals("2026-12-31 12:00 " + "a".repeat(483), long)
    }
}
