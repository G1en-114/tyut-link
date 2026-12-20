package cn.tyutlink.app;
import java.io.*;
import java.net.*;
import java.util.*;
import org.jsoup.*;
import org.jsoup.nodes.*;

final class Notices {
  static final class Item {
    final String title, url;
    Item(String title, String url) {
      this.title = title;
      this.url = url;
    }
  }
  static List<Item> parse(String html, String base) {
    Document doc = Jsoup.parse(html, base);
    List<Item> entries = new ArrayList<>();
    Set<String> known = new HashSet<>();
    for (Element a : doc.select("a[href*=/info/], a[href^=info/]")) {
      String url = a.absUrl("href");
      try {
        URI u = URI.create(url);
        if (!"https".equals(u.getScheme()) ||
            !URI.create(base).getHost().equals(u.getHost()) ||
            u.getUserInfo() != null || u.getPort() != -1 ||
            !u.getPath().matches("/info/[0-9]+/[0-9]+\\.htm[l]?"))
          continue;
      } catch (IllegalArgumentException e) {
        continue;
      }
      String title = a.attr("title").trim();
      if (title.isEmpty())
        title =
            a.selectFirst("h3") == null ? a.text() : a.selectFirst("h3").text();
      if (title.length() < 5 || title.length() > 180 || !known.add(url))
        continue;
      entries.add(new Item(title, url));
      if (entries.size() == 40)
        break;
    }
    return entries;
  }
  static String body(String html) {
    StringBuilder result = new StringBuilder();
    for (Element p : Jsoup.parse(html).select(".v_news_content p,article p")) {
      String t = p.text().trim();
      if (!t.isEmpty())
        result.append(t).append("\n\n");
    }
    return result.toString().trim();
  }
  static String fetch(String url) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setInstanceFollowRedirects(false);
    c.setConnectTimeout(9000);
    c.setReadTimeout(12000);
    try {
      if (c.getResponseCode() != 200)
        throw new IOException();
      try (InputStream stream = c.getInputStream();
           ByteArrayOutputStream data = new ByteArrayOutputStream()) {
        byte[] buffer = new byte[8192];
        int n;
        while ((n = stream.read(buffer)) != -1) {
          if (data.size() + n > 3000000)
            throw new IOException();
          data.write(buffer, 0, n);
        }
        return data.toString("UTF-8");
      }
    } finally {
      c.disconnect();
    }
  }
}
