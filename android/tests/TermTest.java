package cn.tyutlink.app;
import java.time.LocalDate;
public class TermTest {
  public static void main(String[] args) {
    if (Term.overlaps(1, 2) || Term.overlaps(2, 1) || !Term.overlaps(0, 2) ||
        !Term.overlaps(1, 0) || !Term.overlaps(2, 2))
      throw new AssertionError();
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
