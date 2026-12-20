package cn.tyutlink.app;

import java.time.LocalDate;
import java.util.Base64;

public class EduClientTest {
  public static void main(String[] args) throws Exception {
    // RSA encryption matches 1024-bit key and outputs 128-byte padded payload
    String enc = EduClient.rsaEncrypt("2025000001");
    byte[] raw = Base64.getDecoder().decode(enc);
    if (raw.length != 128) throw new AssertionError("Expected 128 bytes, got " + raw.length);

    LocalDate winter = LocalDate.of(2026, 12, 20);
    LocalDate summer = LocalDate.of(2026, 7, 1);
    if (!"08:00".equals(EduClient.periodStart(1, winter))) throw new AssertionError();
    if (!"08:50".equals(EduClient.periodEnd(1, winter))) throw new AssertionError();
    if (!"09:00".equals(EduClient.periodStart(2, winter))) throw new AssertionError();
    if (!"09:50".equals(EduClient.periodEnd(2, winter))) throw new AssertionError();
    if (!"11:10".equals(EduClient.periodStart(4, winter))) throw new AssertionError();
    if (!"12:00".equals(EduClient.periodEnd(4, winter))) throw new AssertionError();
    if (!"14:00".equals(EduClient.periodStart(5, winter))) throw new AssertionError();
    if (!"14:30".equals(EduClient.periodStart(5, summer))) throw new AssertionError();
    if (!"15:30".equals(EduClient.periodStart(6, summer))) throw new AssertionError();
    if (!"16:40".equals(EduClient.periodStart(7, summer))) throw new AssertionError();
    if (!"17:40".equals(EduClient.periodStart(8, summer))) throw new AssertionError();
    if (!"18:30".equals(EduClient.periodEnd(8, summer))) throw new AssertionError();
    if (!"19:00".equals(EduClient.periodStart(9, winter))) throw new AssertionError();
    if (!"21:50".equals(EduClient.periodEnd(11, winter))) throw new AssertionError();

    if (!EduClient.isWeekActive("1010", "", 1)) throw new AssertionError();
    if (EduClient.isWeekActive("1010", "", 2)) throw new AssertionError();
    if (!EduClient.isWeekActive("1010", "", 3)) throw new AssertionError();
  }
}
