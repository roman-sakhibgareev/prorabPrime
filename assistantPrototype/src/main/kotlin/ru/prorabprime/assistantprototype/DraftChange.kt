package ru.prorabprime.assistantprototype

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

internal sealed interface DraftChange {
    data class Target(
        val name: String,
    ) : DraftChange
    data class Schedule(
        val date: LocalDate,
        val time: LocalTime,
    ) : DraftChange
}

internal fun parseTaskRevision(text: String, today: LocalDate): DraftChange.Schedule? {
    val match = scheduleReply.matchEntire(text.trim().lowercase().trimEnd('.', '!', '?')) ?: return null
    val date = when (val day = match.groupValues[1]) {
        "сегодня" -> today

        "завтра" -> today.plusDays(1)

        "послезавтра" -> today.plusDays(2)

        else -> {
            val weekday = weekdays.indexOf(day)
            if (weekday < 0) return null
            today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(weekday + 1)))
        }
    }
    val clock = match.groupValues[2]
    val hour = afternoonHours[clock]
    val time = if (hour != null) LocalTime.of(hour, 0) else runCatching { LocalTime.parse(clock) }.getOrNull()
    return time?.let { DraftChange.Schedule(date, it) }
}

private val scheduleReply = Regex("""(?:перенеси )?(?:на )?([а-яё]+) в (\d{2}:\d{2}|[а-яё]+)""")
private val weekdays = listOf("понедельник", "вторник", "среду", "четверг", "пятницу", "субботу", "воскресенье")
private val afternoonHours = listOf("час", "два", "три", "четыре", "пять", "шесть", "семь", "восемь")
    .withIndex()
    .associate { (index, word) -> word to FIRST_AFTERNOON_HOUR + index }

private const val FIRST_AFTERNOON_HOUR = 13
