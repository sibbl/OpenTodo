package app.opentodo.wear

import java.time.LocalTime

internal enum class DayPart(val wire: String, val label: Int) {
    MORNING("morning", R.string.wear_morning),
    AFTERNOON("afternoon", R.string.wear_afternoon),
    EVENING("evening", R.string.wear_evening);

    companion object {
        fun parse(value: String?) = entries.firstOrNull { it.wire == value }
    }
}

/** The composer's two controls stage a single due field, including during voice input. */
internal data class ComposerDue(val token: String?, val time: LocalTime? = null, val part: DayPart? = null) {
    fun withDate(value: String?) = if (value == null) ComposerDue(null) else copy(token = value)
    fun withTime(value: LocalTime?) = ComposerDue(token ?: value?.let { "today" }, value)

    fun withPart(value: DayPart) = ComposerDue(token ?: "today", part = value)

    companion object {
        fun from(token: String?, time: String?, part: String? = null): ComposerDue {
            if (token != null && time == null) return ComposerDue(token, part = DayPart.parse(part))
            val parsed = if (token == null || time == null) null else runCatching { LocalTime.parse(time) }.getOrNull()
            return ComposerDue(token, parsed?.withSecond(0)?.withNano(0))
        }
    }
}
