package app.opentodo.wear

import java.text.DateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import java.util.TimeZone

/** Formats the bridge's floating date and time for display, without shifting them to another zone. */
internal class WearScheduleDisplay(dateFormat: DateFormat, timeFormat: DateFormat) {
    private val date = dateFormat.inUtc()
    private val time = timeFormat.inUtc()

    fun dateLabel(iso: String?): String? = try {
        iso?.let { date.format(LocalDate.parse(it).toEpochDay() * 86_400_000L) }
    } catch (_: DateTimeParseException) {
        null
    }

    fun timeLabel(iso: String?): String? = try {
        iso?.let { time.format(LocalTime.parse(it).toNanoOfDay() / 1_000_000L) }
    } catch (_: DateTimeParseException) {
        null
    }

    private fun DateFormat.inUtc(): DateFormat = (clone() as DateFormat).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
}
