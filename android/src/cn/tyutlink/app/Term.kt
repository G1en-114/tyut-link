package cn.tyutlink.app

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Persisted patterns: 0 every week, 1 odd weeks, 2 even weeks. */
internal object Term {
    @JvmStatic fun monday(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)

    @JvmStatic fun week(first: LocalDate, day: LocalDate): Int =
        1 + ChronoUnit.WEEKS.between(monday(first), monday(day)).toInt()

    @JvmStatic fun matches(week: Int, pattern: Int): Boolean = when (pattern) {
        0 -> true
        1 -> week > 0 && week % 2 == 1
        2 -> week > 0 && week % 2 == 0
        else -> false
    }

    @JvmStatic fun overlaps(first: Int, second: Int): Boolean =
        first == 0 || second == 0 || first == second
}
