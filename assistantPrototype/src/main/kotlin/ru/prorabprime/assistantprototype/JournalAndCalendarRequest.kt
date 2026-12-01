package ru.prorabprime.assistantprototype

import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import org.json.JSONObject

internal fun journalAndCalendarRequest(request: String, today: LocalDate): JournalAndCalendarRequest? {
    val match = journalAndCalendar.matchEntire(request.trim().trimEnd('.', '!', '?')) ?: return null
    val groups = match.groups
    val date = requestDate(
        groups["day"]?.value.orEmpty().lowercase(),
        groups["month"]?.value.orEmpty().lowercase(),
        today,
    )
    val time = requestTime(groups["hour"]?.value.orEmpty().lowercase(), groups["period"]?.value.orEmpty().lowercase())
    if (date == null || time == null) return null
    return JournalAndCalendarRequest(
        target = groups["target"]?.value.orEmpty().trim(),
        note = groups["note"]?.value.orEmpty().trim(),
        task = groups["task"]?.value.orEmpty().trim(),
        date = date,
        time = time,
    )
}

internal data class JournalAndCalendarRequest(
    val target: String,
    val note: String,
    val task: String,
    val date: LocalDate,
    val time: LocalTime,
) {
    fun toJson() = JSONObject()
        .put("object", target)
        .put("journal_note", note)
        .put("task_title", task)
        .put("due_phrase", date.toString())
        .put("task_time", time.toString())
}

private fun requestDate(
    day: String,
    month: String,
    today: LocalDate,
): LocalDate? {
    val monthNumber = months.indexOf(month) + 1
    val dayNumber = day.toIntOrNull() ?: ordinalDays.indexOf(day.replace('ё', 'е')) + 1
    if (monthNumber == 0 || dayNumber == 0) return null
    val monthDay = runCatching { MonthDay.of(monthNumber, dayNumber) }.getOrNull() ?: return null
    var year = today.year
    while (!monthDay.isValidYear(year) || monthDay.atYear(year).isBefore(today)) year++
    return monthDay.atYear(year)
}

private fun requestTime(hour: String, period: String): LocalTime? {
    val clockHour = hour.toIntOrNull() ?: spokenNumbers[hour] ?: return null
    if (clockHour !in 1..HOURS_ON_CLOCK) return null
    val afternoon = period == "дня" || period == "вечера"
    val time = clockHour % HOURS_ON_CLOCK + if (afternoon) HOURS_ON_CLOCK else 0
    return LocalTime.of(time, 0)
}

private val journalAndCalendar = Regex(
    """в объект(?:е)? (?<target>.+?) (?:в )?журнал добавь (?:сообщение|запись) (?<note>.+?)[, ]+и """ +
        """(?:заодно )?(?:запланируй|создай|добавь) задачу (?<task>.+?) на (?<day>\S+) (?<month>\S+) """ +
        """(?:на |в )(?<hour>\S+) час(?:а|ов)? (?<period>утра|дня|вечера|ночи)""",
    RegexOption.IGNORE_CASE,
)

private const val HOURS_ON_CLOCK = 12
private val spokenNumbers = listOf(
    "один", "два", "три", "четыре", "пять", "шесть",
    "семь", "восемь", "девять", "десять", "одиннадцать", "двенадцать",
).withIndex().associate { (index, word) -> word to index + 1 }

private val ordinalDays = listOf(
    "первое", "второе", "третье", "четвертое", "пятое", "шестое", "седьмое", "восьмое", "девятое", "десятое",
)

private val months = listOf(
    "января", "февраля", "марта", "апреля", "мая", "июня", "июля",
    "августа", "сентября", "октября", "ноября", "декабря",
)
