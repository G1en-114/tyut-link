package cn.tyutlink.app;
import java.time.*;
import java.time.temporal.ChronoUnit;

final class Term {
  static LocalDate monday(LocalDate date) {
    return date.with(DayOfWeek.MONDAY);
  }
  static int week(LocalDate first, LocalDate day) {
    return 1 + (int)ChronoUnit.WEEKS.between(monday(first), monday(day));
  }
  static boolean matches(int week, int pattern) {
    return pattern == 0 || (week > 0 && (week % 2 == 1 ? 1 : 2) == pattern);
  }
}
