package app.declic.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Day {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val dowFmt = DateTimeFormatter.ofPattern("EEE", Locale.FRENCH)
    private val longFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    private val shortFmt = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

    fun today(): Long = LocalDate.now().toEpochDay()
    fun start(epochDay: Long): Long = LocalDate.ofEpochDay(epochDay).atStartOfDay(zone).toInstant().toEpochMilli()
    fun of(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
    fun weekStart(epochDay: Long): Long = LocalDate.ofEpochDay(epochDay).with(DayOfWeek.MONDAY).toEpochDay()
    fun monthStart(epochDay: Long): Long = LocalDate.ofEpochDay(epochDay).withDayOfMonth(1).toEpochDay()
    fun dayOfWeek(epochDay: Long): Int = LocalDate.ofEpochDay(epochDay).dayOfWeek.value
    fun minuteOf(ms: Long): Int = Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }
    fun hour(): Int = LocalTime.now().hour

    fun dow(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dowFmt).replace(".", "").take(3)
    fun long(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(longFmt).replaceFirstChar { it.uppercase() }
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
    fun month(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(monthFmt).replaceFirstChar { it.uppercase() }
    fun short(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(shortFmt)
    fun dateTime(ms: Long): String {
        val z = Instant.ofEpochMilli(ms).atZone(zone)
        return z.format(DateTimeFormatter.ofPattern("EEE d MMM 'à' HH'h'mm", Locale.FRENCH))
    }
}

fun fmtMin(m: Int): String {
    if (m < 60) return "$m\u00A0min"
    val h = m / 60
    val r = m % 60
    return if (r == 0) "$h\u00A0h" else "$h\u00A0h\u00A0${r.toString().padStart(2, '0')}"
}

/** "de TikTok", "d'Instagram". */
fun deLabel(label: String): String = if (label.firstOrNull()?.lowercaseChar() in "aeiouyàâéèêëîïôùûœ".toList() && !label.startsWith("You")) "d'$label" else "de $label"

fun fmtMs(ms: Long): String = fmtMin((ms / 60_000L).toInt().coerceAtLeast(0))

fun fmtClock(minuteOfDay: Int): String {
    val m = ((minuteOfDay % 1440) + 1440) % 1440
    return "${m / 60}h${(m % 60).toString().padStart(2, '0')}"
}

fun fmtDuration(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0)
    val d = totalMin / 1440
    val h = (totalMin % 1440) / 60
    val m = totalMin % 60
    return when {
        d > 0 -> "$d\u00A0j\u00A0$h\u00A0h"
        h > 0 -> "$h\u00A0h\u00A0${m.toString().padStart(2, '0')}"
        else -> "$m\u00A0min"
    }
}
