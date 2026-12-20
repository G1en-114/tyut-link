package cn.tyutlink.app;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

final class WeekGrid {
  // Soft vibrant palette inspired by modern campus timetable apps.
  private static final int[] PALETTE = {
      0xff75c34f, // green
      0xff2cb3f0, // sky blue
      0xffd6a64c, // warm gold
      0xffd88ca8, // rose pink
      0xff5c8ef0, // indigo blue
      0xff3fb8a8, // teal
      0xff9b7ede, // lavender
      0xffe88d5a, // coral orange
  };
  private static final String[] DAYS = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

  static final class Slot {
    final int day; // 0..6
    final int startPeriod; // 1..11
    final int span; // >=1
    final String name;
    final String room;
    final String teacher;
    final String weeksLabel;
    final boolean active;

    Slot(int day, int startPeriod, int span, String name, String room,
         String teacher, String weeksLabel, boolean active) {
      this.day = day;
      this.startPeriod = Math.max(1, Math.min(11, startPeriod));
      this.span = Math.max(1, Math.min(12 - this.startPeriod, span));
      this.name = name;
      this.room = room == null ? "" : room;
      this.teacher = teacher == null ? "" : teacher;
      this.weeksLabel = weeksLabel == null ? "" : weeksLabel;
      this.active = active;
    }
  }

  static int dp(Context ctx, float v) {
    return Math.round(v * ctx.getResources().getDisplayMetrics().density);
  }

  static GradientDrawable pill(Context ctx, int color, float radiusDp) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(ctx, radiusDp));
    return d;
  }

  static List<Slot> fromCache(String scheduleJson, int teachingWeek) {
    List<Slot> out = new ArrayList<>();
    if (scheduleJson == null || scheduleJson.isEmpty()) return out;
    try {
      JSONArray rows = new JSONArray(scheduleJson);
      for (int i = 0; i < rows.length(); i++) {
        JSONObject c = rows.optJSONObject(i);
        if (c == null) continue;
        int day = c.optInt("Skxq", 1) - 1;
        if (day < 0 || day > 6) continue;
        int jc = c.optInt("Skjc", 1);
        int cx = c.optInt("Cxjc", 2);
        String name = c.optString("Kcm", "").trim();
        if (name.isEmpty()) continue;
        String room = c.optString("Dd", "").trim();
        String teacher = c.optString("Jsm", "").trim();
        String zcsm = c.optString("Zcsm", "").trim();
        String skzc = c.optString("Skzc", "");
        boolean active = EduClient.isWeekActive(skzc, zcsm, teachingWeek);
        out.add(new Slot(day, jc, cx, name, room, teacher, zcsm, active));
      }
    } catch (Exception ignored) {
    }
    return out;
  }

  static View build(Context ctx, LocalDate weekMonday, int teachingWeek,
                    List<Slot> slots, Runnable onRefresh) {
    int width = ctx.getResources().getDisplayMetrics().widthPixels;
    int timeColW = dp(ctx, 42);
    int gap = dp(ctx, 2);
    int rowH = dp(ctx, 64);
    int headerH = dp(ctx, 46);
    int available = Math.max(dp(ctx, 280), width - timeColW - dp(ctx, 4));
    int dayW = available / 7;

    LinearLayout root = new LinearLayout(ctx);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Color.WHITE);

    // Header row: blank corner + 周一..周日
    LinearLayout header = new LinearLayout(ctx);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setBackgroundColor(0xfffafbfd);
    TextView month = new TextView(ctx);
    month.setText(weekMonday.getMonthValue() + "月");
    month.setTextSize(10);
    month.setTextColor(0xff586984);
    month.setGravity(Gravity.CENTER);
    header.addView(month, new LinearLayout.LayoutParams(timeColW, headerH));

    LocalDate today = LocalDate.now();
    for (int d = 0; d < 7; d++) {
      LocalDate date = weekMonday.plusDays(d);
      boolean isToday = date.equals(today);
      TextView cell = new TextView(ctx);
      cell.setText(String.format(Locale.ROOT, "%s\n%d.%02d",
          DAYS[d], date.getMonthValue(), date.getDayOfMonth()));
      cell.setTextSize(11);
      cell.setGravity(Gravity.CENTER);
      cell.setTextColor(isToday ? 0xff2f5ad7 : 0xff475569);
      if (isToday) {
        cell.setTypeface(Typeface.DEFAULT_BOLD);
        cell.setBackground(pill(ctx, 0xffe6efff, 8));
      }
      header.addView(cell, new LinearLayout.LayoutParams(dayW, headerH));
    }
    root.addView(header);

    // Grid body: FrameLayout with time column, subtle grid lines, red lunch divider, and course cards
    int totalH = rowH * 11;
    FrameLayout body = new FrameLayout(ctx);
    body.setLayoutParams(new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, totalH));

    // Left time column (1..11) + horizontal hairlines
    for (int p = 1; p <= 11; p++) {
      int top = (p - 1) * rowH;
      LinearLayout tc = new LinearLayout(ctx);
      tc.setOrientation(LinearLayout.VERTICAL);
      tc.setGravity(Gravity.CENTER);
      TextView num = new TextView(ctx);
      num.setText(String.valueOf(p));
      num.setTextSize(13);
      num.setTypeface(Typeface.DEFAULT_BOLD);
      num.setTextColor(0xff1e293b);
      num.setGravity(Gravity.CENTER);
      TextView times = new TextView(ctx);
      times.setText(EduClient.periodStart(p, weekMonday) + "\n" +
                    EduClient.periodEnd(p, weekMonday));
      times.setTextSize(8.5f);
      times.setTextColor(0xff64748b);
      times.setGravity(Gravity.CENTER);
      times.setIncludeFontPadding(false);
      tc.addView(num);
      tc.addView(times);
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(timeColW, rowH);
      lp.topMargin = top;
      body.addView(tc, lp);

      View line = new View(ctx);
      line.setBackgroundColor(p == 5 ? 0xffe04f4f : 0xffeeeff4);
      FrameLayout.LayoutParams lineLp = new FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, p == 5 ? 1.5f : 0.7f));
      lineLp.topMargin = top;
      body.addView(line, lineLp);
    }

    // Group overlapping slots per (day, startPeriod) so active courses win visually
    Map<String, List<Slot>> grouped = new HashMap<>();
    for (Slot s : slots) {
      String key = s.day + ":" + s.startPeriod;
      grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(s);
    }

    Map<String, Integer> colorMap = new HashMap<>();
    int colorIdx = 0;
    for (List<Slot> group : grouped.values()) {
      group.sort((a, b) -> Boolean.compare(b.active, a.active));
      Slot primary = group.get(0);
      int bg;
      if (primary.active) {
        Integer chosen = colorMap.get(primary.name);
        if (chosen == null) {
          chosen = PALETTE[colorIdx++ % PALETTE.length];
          colorMap.put(primary.name, chosen);
        }
        bg = chosen;
      } else {
        bg = 0xffeceff4;
      }

      TextView card = new TextView(ctx);
      String label = (primary.active ? "" : "[非本周]\n") + primary.name +
          (primary.room.isEmpty() ? "" : "\n@" + primary.room) +
          (group.size() > 1 ? "\n(" + group.size() + "门)" : "");
      card.setText(label);
      card.setTextSize(10.5f);
      card.setLineSpacing(dp(ctx, 1.5f), 1f);
      card.setTextColor(primary.active ? Color.WHITE : 0xff8c96a6);
      if (primary.active) card.setTypeface(Typeface.DEFAULT_BOLD);
      card.setEllipsize(TextUtils.TruncateAt.END);
      card.setBackground(pill(ctx, bg, 6));
      card.setPadding(dp(ctx, 3.5f), dp(ctx, 4), dp(ctx, 3.5f), dp(ctx, 4));
      final int cardColor = primary.active ? bg : 0xff64748b;
      card.setOnClickListener(v -> showDetail(ctx, group, cardColor));

      FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
          dayW - gap * 2, primary.span * rowH - gap * 2);
      clp.leftMargin = timeColW + primary.day * dayW + gap;
      clp.topMargin = (primary.startPeriod - 1) * rowH + gap;
      body.addView(card, clp);
    }

    root.addView(body);
    return root;
  }

  private static void showDetail(Context ctx, List<Slot> group, int accentColor) {
    android.app.Dialog dialog = new android.app.Dialog(ctx);
    dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);

    LinearLayout sheet = new LinearLayout(ctx);
    sheet.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.WHITE);
    float r = dp(ctx, 22);
    bg.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
    sheet.setBackground(bg);
    sheet.setPadding(dp(ctx, 20), dp(ctx, 12), dp(ctx, 20), dp(ctx, 24));

    // Handle bar
    View handle = new View(ctx);
    handle.setBackground(pill(ctx, 0xffdde3ee, 3));
    LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(ctx, 38), dp(ctx, 4));
    hlp.gravity = Gravity.CENTER_HORIZONTAL;
    hlp.bottomMargin = dp(ctx, 12);
    sheet.addView(handle, hlp);

    // Header showing slot count when multiple courses overlap
    if (group.size() > 1) {
      TextView countHead = new TextView(ctx);
      countHead.setText("该时段共有 " + group.size() + " 门课程（上下滑动查看全部）");
      countHead.setTextSize(12);
      countHead.setTypeface(Typeface.DEFAULT_BOLD);
      countHead.setTextColor(0xff586984);
      LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      chlp.bottomMargin = dp(ctx, 10);
      sheet.addView(countHead, chlp);
    }

    // Scrollable container so many overlapping courses never overflow off-screen
    android.widget.ScrollView scroller = new android.widget.ScrollView(ctx);
    scroller.setVerticalScrollBarEnabled(true);
    LinearLayout list = new LinearLayout(ctx);
    list.setOrientation(LinearLayout.VERTICAL);

    for (int i = 0; i < group.size(); i++) {
      Slot s = group.get(i);
      if (i > 0) {
        View div = new View(ctx);
        div.setBackgroundColor(0xffeeeff4);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1));
        dlp.topMargin = dp(ctx, 14);
        dlp.bottomMargin = dp(ctx, 14);
        list.addView(div, dlp);
      }

      // Colored accent bar + course title
      LinearLayout titleRow = new LinearLayout(ctx);
      titleRow.setOrientation(LinearLayout.HORIZONTAL);
      titleRow.setGravity(Gravity.CENTER_VERTICAL);
      View dot = new View(ctx);
      int dotColor = s.active ? accentColor : 0xff94a3b8;
      dot.setBackground(pill(ctx, dotColor, 4));
      LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(ctx, 5), dp(ctx, 22));
      dlp.rightMargin = dp(ctx, 10);
      titleRow.addView(dot, dlp);

      TextView title = new TextView(ctx);
      title.setText(s.name);
      title.setTextSize(17);
      title.setTypeface(Typeface.DEFAULT_BOLD);
      title.setTextColor(0xff152448);
      titleRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
      list.addView(titleRow);

      // Pill badges row
      LinearLayout pills = new LinearLayout(ctx);
      pills.setOrientation(LinearLayout.HORIZONTAL);
      LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      plp.topMargin = dp(ctx, 8);
      plp.bottomMargin = dp(ctx, 10);
      pills.addView(badge(ctx, s.active ? "本周上课" : "非本周",
          s.active ? (accentColor & 0xffffff) | 0x22000000 : 0xfff1f5f9,
          s.active ? accentColor : 0xff64748b));
      View sp = new View(ctx);
      pills.addView(sp, new LinearLayout.LayoutParams(dp(ctx, 8), 1));
      pills.addView(badge(ctx,
          "第 " + s.startPeriod + "-" + (s.startPeriod + s.span - 1) + " 节",
          0xffeaf0ff, 0xff3156d6));
      list.addView(pills, plp);

      if (!s.room.isEmpty()) list.addView(detailRow(ctx, "上课地点", s.room));
      if (!s.teacher.isEmpty()) list.addView(detailRow(ctx, "任课教师", s.teacher));
      if (!s.weeksLabel.isEmpty()) list.addView(detailRow(ctx, "教学周次", s.weeksLabel));
    }

    scroller.addView(list);
    int maxH = Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.56f);
    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, group.size() > 2 ? maxH : ViewGroup.LayoutParams.WRAP_CONTENT);
    sheet.addView(scroller, slp);

    TextView close = new TextView(ctx);
    close.setText("关闭");
    close.setTextSize(15);
    close.setTypeface(Typeface.DEFAULT_BOLD);
    close.setTextColor(0xff3156d6);
    close.setGravity(Gravity.CENTER);
    close.setBackground(pill(ctx, 0xffeef2ff, 12));
    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 44));
    clp.topMargin = dp(ctx, 18);
    close.setOnClickListener(v -> dialog.dismiss());
    sheet.addView(close, clp);

    dialog.setContentView(sheet);
    if (dialog.getWindow() != null) {
      dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
      dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      dialog.getWindow().setGravity(Gravity.BOTTOM);
    }
    dialog.show();
  }

  private static TextView badge(Context ctx, String text, int bgColor, int fgColor) {
    TextView v = new TextView(ctx);
    v.setText(text);
    v.setTextSize(11);
    v.setTypeface(Typeface.DEFAULT_BOLD);
    v.setTextColor(fgColor);
    v.setBackground(pill(ctx, bgColor, 10));
    v.setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4));
    return v;
  }

  private static LinearLayout detailRow(Context ctx, String label, String value) {
    LinearLayout row = new LinearLayout(ctx);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(0, dp(ctx, 5), 0, dp(ctx, 5));
    TextView l = new TextView(ctx);
    l.setText(label);
    l.setTextSize(13);
    l.setTextColor(0xff64748b);
    row.addView(l, new LinearLayout.LayoutParams(dp(ctx, 72), ViewGroup.LayoutParams.WRAP_CONTENT));
    TextView v = new TextView(ctx);
    v.setText(value);
    v.setTextSize(14);
    v.setTextColor(0xff152448);
    row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    return row;
  }
}
