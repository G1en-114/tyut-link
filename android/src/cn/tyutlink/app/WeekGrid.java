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
      card.setOnClickListener(v -> showDetail(ctx, group));

      FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
          dayW - gap * 2, primary.span * rowH - gap * 2);
      clp.leftMargin = timeColW + primary.day * dayW + gap;
      clp.topMargin = (primary.startPeriod - 1) * rowH + gap;
      body.addView(card, clp);
    }

    root.addView(body);
    return root;
  }

  private static void showDetail(Context ctx, List<Slot> group) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < group.size(); i++) {
      Slot s = group.get(i);
      if (i > 0) sb.append("\n\n────────\n\n");
      sb.append(s.name);
      if (!s.active) sb.append("（非本周）");
      sb.append("\n节次：第 ").append(s.startPeriod).append("-")
        .append(s.startPeriod + s.span - 1).append(" 节");
      if (!s.room.isEmpty()) sb.append("\n地点：").append(s.room);
      if (!s.teacher.isEmpty()) sb.append("\n教师：").append(s.teacher);
      if (!s.weeksLabel.isEmpty()) sb.append("\n周次：").append(s.weeksLabel);
    }
    new AlertDialog.Builder(ctx)
        .setTitle(group.size() > 1 ? "该时段课程（" + group.size() + " 门）" : "课程详情")
        .setMessage(sb.toString())
        .setPositiveButton("知道了", null)
        .show();
  }
}
