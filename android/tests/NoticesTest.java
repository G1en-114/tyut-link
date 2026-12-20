package cn.tyutlink.app;
import java.nio.file.*;
public class NoticesTest {
  public static void main(String[] args) throws Exception {
    String base = "https://jwc.tyut.edu.cn/";
    String sample = "<a href='info/1054/124.htm'>本科生教学通知</a><a " +
                    "href='https://other.example/info/1/1.htm'>不展示外链</" +
                    "a><a href='info/1054/124.htm'>重复的标题</a>";
    if (Notices.parse(sample, base).size() != 1)
      throw new AssertionError();
    if (!Notices
             .body(
                 "<div " +
                 "class='v_news_content'><p>第一个段落</p><p>下一段</p></div>")
             .equals("第一个段落\n\n下一段"))
      throw new AssertionError();
    for (String name : args) {
      String host =
          name.equals("jwc") ? base : "https://" + name + ".tyut.edu.cn/";
      var list = Notices.parse(
          Files.readString(Path.of("build/" + name + ".html")), host);
      if (list.isEmpty())
        throw new AssertionError(name);
      System.out.println(name + " " + list.size() + " " + list.get(0).title);
    }
  }
}
