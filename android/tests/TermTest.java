package cn.tyutlink.app;
import java.time.LocalDate;
public class TermTest {
  public static void main(String[] args) {
    LocalDate first = LocalDate.of(2026, 9, 2);
    if (Term.week(first, LocalDate.of(2026, 8, 30)) != 0 ||
        Term.week(first, LocalDate.of(2026, 9, 6)) != 1 ||
        Term.week(first, LocalDate.of(2026, 9, 7)) != 2)
      throw new AssertionError();
    if (!Term.matches(1, 1) || Term.matches(1, 2) || !Term.matches(2, 2) ||
        !Term.matches(2, 0) || Term.matches(0, 1))
      throw new AssertionError();
  }
}
