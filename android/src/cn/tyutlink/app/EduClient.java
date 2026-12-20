package cn.tyutlink.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.Cipher;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

public final class EduClient {
  public static final String BASE = "http://192.168.200.100";
  public static final String CAPTCHA_BASE =
      "http://219.226.102.176:8069/api/exam/LazyCaptcha";
  private static final String RSA_PUBLIC_KEY =
      "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQCoZG+2JfvUXe2P19IJfjH+iLmpVSBX7ErSKnN2rx40EekJ4HEmQpa+vZ76PkHa+5b8L5eTHmT4gFVSukaqwoDjVAVRTufRBzy0ghfFUMfOZ8WluH42luJlEtbv9/dMqixikUrd3H7llf79QIb3gRhIIZT8TcpN6LUbX8noVcBKuwIDAQAB";

  private static final CookieManager COOKIES =
      new CookieManager(null, CookiePolicy.ACCEPT_ALL);
  private static volatile boolean loggedIn = false;

  static {
    if (CookieHandler.getDefault() == null) {
      CookieHandler.setDefault(COOKIES);
    }
  }

  public static boolean isLoggedIn() { return loggedIn; }

  public static void clearSession() {
    loggedIn = false;
    COOKIES.getCookieStore().removeAll();
  }

  public static List<HttpCookie> cookies() {
    try {
      return COOKIES.getCookieStore().get(URI.create(BASE));
    } catch (Exception e) {
      return List.of();
    }
  }

  static String rsaEncrypt(String plain) throws Exception {
    byte[] keyBytes = Base64.getDecoder().decode(RSA_PUBLIC_KEY);
    PublicKey key = KeyFactory.getInstance("RSA")
                        .generatePublic(new X509EncodedKeySpec(keyBytes));
    Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
    cipher.init(Cipher.ENCRYPT_MODE, key);
    byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
    if (encrypted.length < 128) {
      byte[] padded = new byte[128];
      System.arraycopy(encrypted, 0, padded, 128 - encrypted.length, encrypted.length);
      encrypted = padded;
    }
    return Base64.getEncoder().encodeToString(encrypted);
  }

  static final class LoginResult {
    final boolean ok;
    final String message;
    final int type;
    LoginResult(boolean ok, int type, String message) {
      this.ok = ok;
      this.type = type;
      this.message = message;
    }
  }

  public static byte[] fetchCaptcha(String captchaId) throws IOException {
    String url = CAPTCHA_BASE + "?id=" + URLEncoder.encode(captchaId, "UTF-8");
    HttpURLConnection conn = open(url, "GET", 10000);
    conn.setRequestProperty("Referer", BASE + "/Login/Index");
    int code = conn.getResponseCode();
    if (code < 200 || code >= 300) {
      throw new IOException("验证码接口返回 HTTP " + code);
    }
    try (InputStream in = conn.getInputStream()) {
      return readAll(in);
    } finally {
      conn.disconnect();
    }
  }

  public static LoginResult login(String user, String password,
                                  String captchaId, String code) throws Exception {
    // Warm up session cookies on Login/Index if empty.
    if (cookies().isEmpty()) {
      try {
        HttpURLConnection warm = open(BASE + "/Login/Index", "GET", 8000);
        warm.getResponseCode();
        warm.disconnect();
      } catch (IOException ignored) {
      }
    }
    String form = "username=" + enc(rsaEncrypt(user)) +
        "&password=" + enc(rsaEncrypt(password)) +
        "&captchaId=" + enc(captchaId) +
        "&code=" + enc(code) +
        "&isautologin=0";
    String body = postForm(BASE + "/Login/CheckLogin", form);
    JSONObject json = new JSONObject(body);
    int type = json.optInt("type", -1);
    String msg = json.optString("message", type == 1 ? "登录成功" : "登录失败");
    loggedIn = (type == 1);
    return new LoginResult(loggedIn, type, msg);
  }

  public static int fetchCurrentWeek() {
    try {
      HttpURLConnection conn = open(BASE + "/Tresources/A1Xskb/XsKbIndex", "GET", 10000);
      conn.setRequestProperty("Referer", BASE + "/Home/Default");
      int code = conn.getResponseCode();
      if (code < 200 || code >= 300) {
        conn.disconnect();
        return 0;
      }
      String html;
      try (InputStream in = conn.getInputStream()) {
        html = new String(readAll(in), StandardCharsets.UTF_8);
      } finally {
        conn.disconnect();
      }
      java.util.regex.Matcher m =
          java.util.regex.Pattern.compile("var\\s+currentZc\\s*=\\s*[\"']?(\\d+)[\"']?").matcher(html);
      if (m.find()) {
        int wk = Integer.parseInt(m.group(1));
        if (wk >= 1 && wk <= 30) return wk;
      }
    } catch (Exception ignored) {
    }
    return 0;
  }

  public static JSONArray fetchSchedule() throws Exception {
    String cond = "{\"zxjxjhh\":\"\",\"isshowllkb\":\"1\",\"isshowsykb\":\"1\"}";
    String form = "pagination%5Brows%5D=200" +
        "&pagination%5Bpage%5D=1" +
        "&pagination%5Bsidx%5D=" +
        "&pagination%5Bsord%5D=asc" +
        "&pagination%5BconditionJson%5D=" + enc(cond);
    String body = postForm(BASE + "/Tresources/A1Xskb/GetXsKb", form);
    JSONObject json = new JSONObject(body);
    JSONArray rows = json.optJSONArray("rows");
    if (rows == null) {
      throw new IOException("课表数据格式异常，请重新登录");
    }
    return rows;
  }

  public static JSONArray fetchExams() throws Exception {
    String form = "limit=100&offset=0&sort=&order=asc&conditionJson=" + enc("{}");
    String body = postForm(BASE + "/Tschedule/C5KwBkks/GetKsxxByXhListPage", form);
    JSONObject json = new JSONObject(body);
    JSONArray rows = json.optJSONArray("rows");
    if (rows == null) {
      throw new IOException("考试数据格式异常，请重新登录");
    }
    return rows;
  }

  public static JSONArray fetchGrades() throws Exception {
    String html = postForm(BASE + "/Tschedule/C6Cjgl/GetKccjResult",
                           "order=" + enc("zxjxjhh desc,kch"));
    return parseGrades(html);
  }

  public static JSONArray fetchBuildings(String xqh) throws Exception {
    String form = "queryJson=" + enc("{\"xqh\":\"" + (xqh == null ? "" : xqh) + "\"}");
    String body = postForm(BASE + "/Tschedule/Zhcx/GetJxlhByXqh", form);
    return new JSONArray(body);
  }

  public static JSONArray fetchFreeRooms(int zc, int xq, int ksjc, int jsjc,
                                         String xqh, String jxlh) throws Exception {
    JSONObject cond = new JSONObject();
    cond.put("zc", String.valueOf(zc));
    cond.put("xq", String.valueOf(xq));
    cond.put("ksjc", String.valueOf(ksjc));
    cond.put("jsjc", String.valueOf(jsjc));
    cond.put("xqh", xqh == null ? "" : xqh);
    cond.put("jxlh", jxlh == null ? "" : jxlh);
    String form = "limit=200&offset=0&sort=&order=asc&conditionJson=" + enc(cond.toString());
    String body = postForm(BASE + "/Tschedule/Zhcx/GetPageListJson", form);
    JSONObject json = new JSONObject(body);
    JSONArray rows = json.optJSONArray("rows");
    if (rows != null) return rows;
    return new JSONArray();
  }

  public static JSONArray fetchPlan() throws Exception {
    String html = postForm(BASE + "/Tschedule/C6Cjgl/GetFakcResult", "");
    return parseGenericTable(html);
  }

  public static JSONArray fetchFailing(boolean ever) throws Exception {
    String path = ever ? "/Jxgl/Xyyj/CbjgkcxxList" : "/Jxgl/Xyyj/SbjgkcxxList";
    String form = "limit=100&offset=0&sort=&order=asc&conditionJson=" + enc("{}");
    String body = postForm(BASE + path, form);
    try {
      JSONObject json = new JSONObject(body);
      JSONArray rows = json.optJSONArray("rows");
      if (rows != null) return rows;
    } catch (JSONException ignored) {
    }
    return parseGenericTable(body);
  }

  static JSONArray parseGenericTable(String html) {
    JSONArray out = new JSONArray();
    if (html == null || html.isEmpty()) return out;
    Document doc = Jsoup.parse(html);
    for (Element tr : doc.select("table tr")) {
      Elements cols = tr.select("td");
      if (cols.size() < 2) continue;
      StringBuilder detail = new StringBuilder();
      String title = cols.get(0).text().trim();
      if (cols.size() >= 2 && title.matches("[0-9A-Za-z-]+")) {
        title = cols.get(1).text().trim();
      }
      for (int i = 0; i < cols.size(); i++) {
        String v = cols.get(i).text().trim();
        if (!v.isEmpty()) {
          if (detail.length() > 0) detail.append(" · ");
          detail.append(v);
        }
      }
      if (title.isEmpty() || title.contains("课程名") || title.contains("课程号")) continue;
      try {
        out.put(new JSONObject().put("title", title).put("detail", detail.toString()));
      } catch (JSONException ignored) {
      }
    }
    return out;
  }

  static JSONArray parseGrades(String html) {
    JSONArray out = new JSONArray();
    if (html == null || html.isEmpty()) return out;
    Document doc = Jsoup.parse(html);
    Elements tables = doc.select("table");
    String currentTerm = "";
    for (Element table : tables) {
      Element prev = table.previousElementSibling();
      if (prev != null && !prev.text().trim().isEmpty() && prev.text().length() < 40) {
        currentTerm = prev.text().trim();
      }
      Elements rows = table.select("tr");
      for (Element tr : rows) {
        Elements cols = tr.select("td");
        if (cols.size() < 4) continue;
        String c0 = cols.get(0).text().trim();
        String c1 = cols.get(1).text().trim();
        if (c0.isEmpty() && c1.isEmpty()) continue;
        if (c0.contains("课程号") || c1.contains("课程名")) continue;
        // Build a resilient row array: [term, code, name, credit, attr, score]
        String name = cols.size() >= 3 && c0.matches("[0-9A-Za-z-]+")
            ? cols.get(2).text().trim() : c1;
        String code = c0.matches("[0-9A-Za-z-]+") ? c0 : "";
        String credit = cols.size() >= 5 ? cols.get(cols.size() - 3).text().trim() : "";
        String attr = cols.size() >= 6 ? cols.get(cols.size() - 2).text().trim() : "";
        String score = cols.get(cols.size() - 1).text().trim();
        try {
          out.put(new JSONObject()
              .put("term", currentTerm)
              .put("code", code)
              .put("name", name.isEmpty() ? c1 : name)
              .put("credit", credit)
              .put("attr", attr)
              .put("score", score));
        } catch (JSONException ignored) {
        }
      }
    }
    return out;
  }

  static boolean isSummer(java.time.LocalDate date) {
    int m = date.getMonthValue();
    return m >= 5 && m <= 9;
  }

  static String periodStart(int jc) {
    return periodStart(jc, java.time.LocalDate.now());
  }

  static String periodStart(int jc, java.time.LocalDate date) {
    boolean summer = isSummer(date);
    switch (jc) {
      case 1: return "08:00";
      case 2: return "09:00";
      case 3: return "10:10";
      case 4: return "11:10";
      case 5: return summer ? "14:30" : "14:00";
      case 6: return summer ? "15:30" : "15:00";
      case 7: return summer ? "16:40" : "16:10";
      case 8: return summer ? "17:40" : "17:10";
      case 9: return "19:00";
      case 10: return "20:00";
      case 11: return "21:00";
      default: return "08:00";
    }
  }

  static String periodEnd(int jc, java.time.LocalDate date) {
    boolean summer = isSummer(date);
    switch (jc) {
      case 1: return "08:50";
      case 2: return "09:50";
      case 3: return "11:00";
      case 4: return "12:00";
      case 5: return summer ? "15:20" : "14:50";
      case 6: return summer ? "16:20" : "15:50";
      case 7: return summer ? "17:30" : "17:00";
      case 8: return summer ? "18:30" : "18:00";
      case 9: return "19:50";
      case 10: return "20:50";
      case 11: return "21:50";
      default: return "08:50";
    }
  }

  // Returns true if a course's Skzc bitstring (or Zcsm fallback) is active in teaching week `week` (1-based).
  static boolean isWeekActive(String skzc, String zcsm, int week) {
    if (week < 1) return true;
    if (skzc != null && !skzc.isEmpty()) {
      int idx = week - 1;
      if (idx >= 0 && idx < skzc.length()) {
        return skzc.charAt(idx) == '1';
      }
      return false;
    }
    if (zcsm == null || zcsm.trim().isEmpty()) return true;
    if (zcsm.contains("单") && week % 2 == 0) return false;
    if (zcsm.contains("双") && week % 2 == 1) return false;
    return true;
  }

  private static String postForm(String url, String form) throws IOException {
    HttpURLConnection conn = open(url, "POST", 15000);
    conn.setDoOutput(true);
    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
    conn.setRequestProperty("X-Requested-With", "XMLHttpRequest");
    conn.setRequestProperty("Referer", BASE + "/Home/Default");
    byte[] payload = form.getBytes(StandardCharsets.UTF_8);
    conn.setFixedLengthStreamingMode(payload.length);
    try (OutputStream os = conn.getOutputStream()) {
      os.write(payload);
    }
    int code = conn.getResponseCode();
    InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
    if (in == null) {
      conn.disconnect();
      throw new IOException("HTTP " + code);
    }
    String text;
    try (InputStream stream = in) {
      text = new String(readAll(stream), StandardCharsets.UTF_8);
    } finally {
      conn.disconnect();
    }
    if (code >= 400) {
      throw new IOException("HTTP " + code);
    }
    return text;
  }

  private static HttpURLConnection open(String url, String method, int timeoutMs) throws IOException {
    HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
    conn.setRequestMethod(method);
    conn.setConnectTimeout(timeoutMs);
    conn.setReadTimeout(timeoutMs);
    conn.setUseCaches(false);
    conn.setInstanceFollowRedirects(true);
    conn.setRequestProperty("User-Agent",
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36");
    return conn;
  }

  private static byte[] readAll(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[4096];
    int n;
    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
    return out.toByteArray();
  }

  private static String enc(String s) throws IOException {
    return URLEncoder.encode(s == null ? "" : s, "UTF-8");
  }
}
