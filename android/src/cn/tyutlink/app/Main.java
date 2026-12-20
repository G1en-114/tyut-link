package cn.tyutlink.app;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Main extends Base {
  final List<String[]> services = new ArrayList<>();
  final ExecutorService worker = Executors.newFixedThreadPool(2);
  final String[] days = {"一", "二", "三", "四", "五", "六", "日"};
  final int[] accents = {blue,       0xff008775, 0xffbb5616,
                         0xff8743ad, 0xff266dba, 0xffb44670,
                         0xff067586, 0xff5656b4, 0xff955819};
  final int[] icons = {R.drawable.icon0, R.drawable.icon1, R.drawable.icon2,
                       R.drawable.icon3, R.drawable.icon4, R.drawable.icon5,
                       R.drawable.icon6, R.drawable.icon7, R.drawable.icon8};
  final ConnectivityManager.NetworkCallback callback =
      new ConnectivityManager.NetworkCallback() {
        public void onLost(Network network) {
          runOnUiThread(Main.this::updateNetwork);
        }
        public void onCapabilitiesChanged(Network network,
                                          NetworkCapabilities caps) {
          runOnUiThread(Main.this::updateNetwork);
        }
      };
  @Override
  public void onStart() {
    super.onStart();
    getSystemService(ConnectivityManager.class)
        .registerDefaultNetworkCallback(callback);
  }
  @Override
  public void onStop() {
    getSystemService(ConnectivityManager.class)
        .unregisterNetworkCallback(callback);
    super.onStop();
  }
  Drawable icon(int id, int color) {
    Drawable d = getDrawable(id).mutate();
    d.setTint(color);
    d.setBounds(0, 0, dp(21), dp(21));
    return d;
  }
  SharedPreferences prefs;
  LinearLayout nav, page, items;
  TextView status;
  ScrollView scroll;
  int tab = 0, channel = 2, day = LocalDate.now().getDayOfWeek().getValue() - 1;
  volatile int serial;
  int weekOffset;
  final String[] repeats = {"每周", "单周", "双周"};
  String articleUrl;
  boolean starred;
  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    prefs = getSharedPreferences("local", MODE_PRIVATE);
    try (BufferedReader r = new BufferedReader(new InputStreamReader(
             getAssets().open("services.tsv"), "UTF-8"))) {
      String line;
      while ((line = r.readLine()) != null)
        services.add(line.split("\t"));
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    if (state != null) {
      channel = state.getInt("channel", 2);
      day = state.getInt("day", day);
      weekOffset = state.getInt("offset");
      starred = state.getBoolean("starred");
      tab = state.getInt("tab");
    }
    scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    page = box(false);
    pad(page, 19, 20);
    scroll.addView(page);
    grow(root, scroll);
    nav = box(true);
    nav.setBackgroundColor(white);
    pad(nav, 6, 7);
    root.addView(nav);
    render(tab);
  }
  @Override
  public void onSaveInstanceState(Bundle b) {
    b.putInt("tab", tab);
    b.putInt("day", day);
    b.putInt("offset", weekOffset);
    b.putInt("channel", channel);
    b.putBoolean("starred", starred);
    super.onSaveInstanceState(b);
  }
  @Override
  public void onDestroy() {
    serial++;
    worker.shutdownNow();
    super.onDestroy();
  }
  @Override
  public void onResume() {
    super.onResume();
    updateNetwork();
  }
  @Override
  public void onBackPressed() {
    if (articleUrl != null)
      render(1);
    else if (tab != 0)
      render(0);
    else
      super.onBackPressed();
  }
  void render(int selection) {
    serial++;
    tab = selection;
    articleUrl = null;
    status = null;
    nav.removeAllViews();
    page.removeAllViews();
    scroll.scrollTo(0, 0);
    String[] names = {"服务", "通知", "课表"};
    for (int i = 0; i < 3; i++) {
      final int n = i;
      TextView t = button(names[i], () -> render(n));
      t.setTextSize(13);
      pad(t, 0, 6);
      t.setCompoundDrawables(
          null,
          icon(new int[] {icons[6], icons[2], R.drawable.icon14}[i],
               i == tab ? blue : muted),
          null, null);
      t.setCompoundDrawablePadding(dp(4));
      if (i == tab)
        t.setBackground(round(0xffe9efff, 13));
      else
        t.setTextColor(muted);
      grow(nav, t);
    }
    if (tab == 0)
      home();
    else if (tab == 1)
      notices();
    else
      schedule();
  }
  void title(String s, String label, Runnable fn) {
    LinearLayout line = box(true);
    grow(line, text(s, 25, ink, true));
    line.addView(button(label, fn));
    page.addView(line);
    gap(page, 12);
  }
  void updateNetwork() {
    if (status == null)
      return;
    ConnectivityManager cm = getSystemService(ConnectivityManager.class);
    NetworkCapabilities cap = cm.getNetworkCapabilities(cm.getActiveNetwork());
    status.setText(cap == null ? "离线 · 可查看课表和缓存"
                   : cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                       ? "系统 VPN 已开启 · 校内访问待确认"
                       : "已联网 · 校内服务需校园网");
  }
  void home() {
    title("TYUT Link", "网络设置", () -> {
      try {
        startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
      } catch (ActivityNotFoundException e) {
        startActivity(new Intent(Settings.ACTION_SETTINGS));
      }
    });
    LinearLayout banner = new LinearLayout(this) {
      final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
      @Override
      protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.save();
        c.translate(getWidth() - dp(106), getHeight() - dp(105));
        float scale = getResources().getDisplayMetrics().density;
        c.scale(scale, scale);
        paint.setColor(0x22ffffff);
        c.drawCircle(64, 65, 64, paint);
        paint.setColor(0xffffd392);
        c.drawCircle(73, 22, 11, paint);
        paint.setColor(0x60c0d8ff);
        c.drawRect(16, 66, 112, 110, paint);
        paint.setColor(0xff4264c6);
        c.drawRect(37, 50, 93, 109, paint);
        paint.setColor(0xffb9d6ff);
        Path roof = new Path();
        roof.moveTo(31, 50);
        roof.lineTo(65, 33);
        roof.lineTo(99, 50);
        roof.close();
        c.drawPath(roof, paint);
        for (int x = 41; x < 92; x += 9)
          c.drawRect(x, 54, x + 3, 95, paint);
        c.drawRect(34, 96, 96, 99, paint);
        c.drawRect(31, 101, 99, 104, paint);
        c.restore();
      }
    };
    banner.setOrientation(LinearLayout.VERTICAL);
    banner.setWillNotDraw(false);
    banner.setClipToOutline(true);
    banner.setPadding(dp(18), dp(20), dp(83), dp(20));
    GradientDrawable gradient = new GradientDrawable(
        GradientDrawable.Orientation.TL_BR, new int[] {0xff233ca4, 0xff4978e9});
    gradient.setCornerRadius(dp(21));
    banner.setBackground(gradient);
    banner.setClipToOutline(true);
    LocalDate now = LocalDate.now();
    banner.addView(text(now.format(DateTimeFormatter.ofPattern("M 月 d 日")) +
                            "    /    星期" +
                            days[now.getDayOfWeek().getValue() - 1],
                        13, 0xffd8e6ff, true));
    gap(banner, 10);
    List<JSONArray> today = courses(now.getDayOfWeek().getValue() - 1);
    String next = "今日课表  ›";
    for (JSONArray c : today)
      if (c.optString(1).compareTo(LocalTime.now().format(
              DateTimeFormatter.ofPattern("HH:mm"))) >= 0) {
        next = c.optString(1) + "   " + c.optString(2) + "  ›";
        break;
      }
    TextView shortcut = text(next, 22, white, true);
    shortcut.setSingleLine(true);
    shortcut.setEllipsize(TextUtils.TruncateAt.END);
    banner.addView(shortcut);
    gap(banner, 14);
    status = text("", 13, 0xffedf4ff, false);
    banner.addView(status);
    updateNetwork();
    tap(banner, () -> {
      day = LocalDate.now().getDayOfWeek().getValue() - 1;
      weekOffset = 0;
      render(2);
    });
    page.addView(banner);
    gap(page, 18);
    EditText search = new EditText(this);
    search.setTextSize(15);
    search.setCompoundDrawables(icon(R.drawable.icon11, muted), null, null,
                                null);
    search.setCompoundDrawablePadding(dp(10));
    search.setTextColor(ink);
    search.setHint("搜索校园服务");
    search.setHintTextColor(muted);
    search.setSingleLine(true);
    search.setBackground(round(white, 15));
    pad(search, 16, 14);
    page.addView(search);
    gap(page, 8);
    LinearLayout top = box(true);
    grow(top, text("校园服务", 18, ink, true));
    TextView select = button(starred ? "显示全部" : "只看收藏", () -> {});
    top.addView(select);
    page.addView(top);
    items = box(false);
    page.addView(items);
    tap(select, () -> {
      starred = !starred;
      select.setText(starred ? "显示全部" : "只看收藏");
      services(search.getText().toString());
    });
    search.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      public void onTextChanged(CharSequence s, int a, int b, int c) {
        services(s.toString());
      }
      public void afterTextChanged(Editable s) {}
    });
    services("");
  }
  void services(String query) {
    items.removeAllViews();
    for (boolean pinned : new boolean[] {true, false})
      for (int i = 0; i < services.size(); i++) {
        String[] entry = services.get(i);
        String key = "star:" + entry[2];
        if (prefs.getBoolean(key, false) != pinned || starred && !pinned ||
            !String.join(" ", entry)
                 .toLowerCase(Locale.ROOT)
                 .contains(query.trim().toLowerCase(Locale.ROOT)))
          continue;
        LinearLayout line = box(true);
        line.setBackground(round(white, 16));
        pad(line, 12, 10);
        ImageView mark = new ImageView(this);
        int index = i % icons.length;
        mark.setImageDrawable(icon(icons[index], accents[index]));
        pad(mark, 10, 10);
        mark.setBackground(round(accents[index] & 0xffffff | 0x16000000, 13));
        line.addView(mark, dp(44), dp(44));
        LinearLayout names = box(false);
        pad(names, 12, 2);
        names.addView(text(entry[0], 16, ink, true));
        gap(names, 4);
        names.addView(text(entry[1], 13, muted, false));
        grow(line, names);
        TextView star = button(pinned ? "★" : "☆", () -> {
          prefs.edit().putBoolean(key, !pinned).apply();
          services(query);
        });
        star.setTextSize(22);
        star.setTextColor(pinned ? 0xffce7504 : muted);
        star.setContentDescription((pinned ? "取消收藏" : "收藏") + entry[0]);
        line.addView(star, dp(48), dp(48));
        tap(line, () -> open(entry[2]));
        items.addView(line);
        gap(items, 9);
      }
    if (items.getChildCount() == 0)
      items.addView(text(starred ? "没有匹配的收藏，点服务旁的星标即可收藏。"
                                 : "未找到服务，请更换关键词。",
                         15, muted, false));
  }
  void open(String url) {
    Runnable go = ()
        -> startActivity(
            new Intent(this, Portal.class).setData(Uri.parse(url)));
    if (url.startsWith("http:"))
      new AlertDialog.Builder(this)
          .setTitle("教学服务管理平台")
          .setMessage("请确认已接入可信校园网或校园 VPN。192.168.200.100 "
                      + "使用未加密的 HTTP，其他网络可能指向不同设备。")
          .setNegativeButton("取消", null)
          .setPositiveButton("继续访问", (d, w) -> go.run())
          .show();
    else
      go.run();
  }
  void notices() {
    title("校园通知", "刷新", () -> render(1));
    LinearLayout tabs = box(true);
    page.addView(tabs);
    for (int index : new int[] {2, 1, 3}) {
      TextView pick = button(services.get(index)[0], () -> {
        channel = index;
        render(1);
      });
      if (index == channel)
        pick.setBackground(round(0xffdce7ff, 12));
      else
        pick.setTextColor(muted);
      grow(tabs, pick);
    }
    gap(page, 16);
    TextView hint = text("", 13, muted, false);
    page.addView(hint);
    gap(page, 12);
    EditText filter = new EditText(this);
    filter.setHint("筛选通知标题");
    filter.setTextSize(15);
    filter.setSingleLine(true);
    filter.setTextColor(ink);
    filter.setHintTextColor(muted);
    filter.setCompoundDrawables(icon(R.drawable.icon11, muted), null, null,
                                null);
    filter.setCompoundDrawablePadding(dp(10));
    filter.setBackground(round(white, 14));
    pad(filter, 15, 12);
    page.addView(filter);
    gap(page, 12);
    LinearLayout feed = box(false);
    page.addView(feed);
    filter.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      public void afterTextChanged(Editable e) {}
      public void onTextChanged(CharSequence s, int a, int b, int c) {
        filterFeed(feed, s.toString());
      }
    });
    String url = services.get(channel)[2];
    String raw = prefs.getString(url, "");
    if (!raw.isEmpty())
      drawNotices(feed, raw);
    hint.setText(raw.isEmpty() ? "正在读取公开通知…"
                               : "正在更新，先显示本地内容");
    int generation = serial;
    worker.execute(() -> {
      try {
        JSONArray entries = new JSONArray();
        for (Notices.Item item : Notices.parse(Notices.fetch(url), url))
          entries.put(new JSONArray().put(item.title).put(item.url));
        if (entries.length() == 0)
          throw new IOException();
        String stamp = LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("MM-dd HH:mm"));
        prefs.edit()
            .putString(url, entries.toString())
            .putString("time:" + url, stamp)
            .apply();
        runOnUiThread(() -> {
          if (serial == generation) {
            drawNotices(feed, entries.toString());
            filterFeed(feed, filter.getText().toString());
            hint.setText("更新于 " + stamp + "  ·  " + entries.length() +
                         " 条");
          }
        });
      } catch (Exception e) {
        runOnUiThread(() -> {
          if (serial == generation) {
            hint.setText(raw.isEmpty()
                             ? "暂时无法读取，稍后可刷新。"
                             : "离线内容 · " +
                                   prefs.getString("time:" + url, ""));
            feed.addView(button("打开学校原页", () -> open(url)));
          }
        });
      }
    });
  }
  void filterFeed(LinearLayout feed, String query) {
    boolean any = false;
    for (int i = 0; i < feed.getChildCount(); i++) {
      View row = feed.getChildAt(i);
      if (!(row.getTag() instanceof String))
        continue;
      boolean visible = row.getTag()
                            .toString()
                            .toLowerCase(Locale.ROOT)
                            .contains(query.trim().toLowerCase(Locale.ROOT));
      any |= visible;
      row.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
    View empty = feed.findViewWithTag(Boolean.FALSE);
    if (empty != null)
      empty.setVisibility(any ? View.GONE : View.VISIBLE);
  }
  void drawNotices(LinearLayout feed, String raw) {
    feed.removeAllViews();
    try {
      JSONArray data = new JSONArray(raw);
      for (int i = 0; i < data.length(); i++) {
        JSONArray entry = data.getJSONArray(i);
        String url = entry.getString(1), name = entry.getString(0);
        TextView t = text(name, 16, ink, false);
        t.setLineSpacing(dp(3), 1);
        pad(t, 16, 16);
        t.setBackground(round(white, 14));
        tap(t, () -> story(name, url));
        t.setTag(name);
        LinearLayout.LayoutParams layout =
            new LinearLayout.LayoutParams(-1, -2);
        layout.bottomMargin = dp(9);
        feed.addView(t, layout);
      }
      TextView empty = text("没有匹配的标题。", 14, muted, false);
      empty.setTag(Boolean.FALSE);
      empty.setVisibility(View.GONE);
      feed.addView(empty);
    } catch (JSONException ignored) {
      msg("缓存异常，请刷新");
    }
  }
  File cacheFile(String url) {
    return new File(getCacheDir(), "post-" + Uri.encode(url));
  }
  void story(String name, String url) {
    int generation = ++serial;
    articleUrl = url;
    page.removeAllViews();
    scroll.scrollTo(0, 0);
    LinearLayout bar = box(true);
    bar.addView(button("‹ 通知", () -> render(1)));
    grow(bar, new Space(this));
    bar.addView(button("查看原页", () -> open(url)));
    page.addView(bar);
    gap(page, 16);
    page.addView(text(name, 21, ink, true));
    gap(page, 16);
    TextView body = text("正在读取正文…", 16, ink, false);
    body.setLineSpacing(dp(8), 1);
    body.setTextIsSelectable(true);
    page.addView(body);
    worker.execute(() -> {
      android.util.AtomicFile cache =
          new android.util.AtomicFile(cacheFile(url));
      boolean cached = false;
      try {
        String saved = new String(cache.readFully(),
                                  java.nio.charset.StandardCharsets.UTF_8)
                           .trim();
        if (!saved.isEmpty()) {
          cached = true;
          runOnUiThread(() -> {
            if (serial == generation)
              body.setText("离线缓存\n\n" + saved);
          });
        }
      } catch (IOException ignored) {
      }
      try {
        String article = Notices.body(Notices.fetch(url));
        if (article.isEmpty())
          throw new IOException();
        synchronized (Main.this) {
          if (serial != generation)
            return;
          FileOutputStream file = null;
          try {
            file = cache.startWrite();
            file.write(
                article.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            cache.finishWrite(file);
          } catch (IOException e) {
            if (file != null)
              cache.failWrite(file);
          }
        }
        runOnUiThread(() -> {
          if (serial == generation)
            body.setText(article);
        });
      } catch (Exception e) {
        if (!cached)
          runOnUiThread(() -> {
            if (serial == generation)
              body.setText("暂时无法读取正文，请查看原页。");
          });
      }
    });
  }
  Set<String> allCourses() {
    return new HashSet<>(prefs.getStringSet("courses", Collections.emptySet()));
  }
  LocalDate termStart() {
    String key = prefs.getString("term", null);
    return key == null ? null : LocalDate.parse(key);
  }
  int teachingWeek(LocalDate date) {
    LocalDate first = termStart();
    return first == null ? 0 : Term.week(first, date);
  }
  void chooseTerm() {
    LocalDate initial = termStart() == null ? LocalDate.now() : termStart();
    DatePickerDialog picker = new DatePickerDialog(this, (v, y, m, d) -> {
      LocalDate monday = Term.monday(LocalDate.of(y, m + 1, d));
      prefs.edit().putString("term", monday.toString()).apply();
      weekOffset = Math.max(0, 1 - teachingWeek(LocalDate.now()));
      render(2);
    }, initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
    picker.setTitle("选择第一教学周内任一天");
    picker.show();
  }
  List<JSONArray> courses(int d) {
    List<JSONArray> result = new ArrayList<>();
    for (String raw : allCourses()) {
      try {
        JSONArray c = new JSONArray(raw);
        if (c.getInt(0) == d &&
            Term.matches(teachingWeek(LocalDate.now().plusWeeks(
                             tab == 2 ? weekOffset : 0)),
                         c.optInt(4, 0)))
          result.add(c);
      } catch (JSONException ignored) {
      }
    }
    result.sort(Comparator.comparing(c -> c.optString(1)));
    return result;
  }
  void schedule() {
    title("每周课表", "＋ 添加", () -> edit(null));
    LocalDate selected = Term.monday(LocalDate.now()).plusWeeks(weekOffset);
    int current = teachingWeek(selected);
    LinearLayout shift = box(true);
    shift.setBackground(round(white, 14));
    shift.addView(button("‹ 上周", () -> {
      weekOffset--;
      render(2);
    }));
    String label = termStart() == null ? "设置开学周"
                   : current < 1       ? "开学前"
                                       : "第 " + current + " 教学周";
    grow(shift, button(label, this::chooseTerm));
    shift.addView(button("下周 ›", () -> {
      weekOffset++;
      render(2);
    }));
    page.addView(shift);
    gap(page, 10);
    LinearLayout week = box(true);
    page.addView(week);
    for (int i = 0; i < 7; i++) {
      final int weekday = i;
      TextView pick =
          button(days[i] + "\n" + selected.plusDays(i).getDayOfMonth(), () -> {
            day = weekday;
            render(2);
          });
      pad(pick, 0, 10);
      if (i == day) {
        pick.setBackground(round(blue, 12));
        pick.setTextColor(white);
      }
      grow(week, pick);
    }
    gap(page, 20);
    List<JSONArray> list = courses(day);
    LinearLayout period = box(true);
    grow(period,
         text(selected.plusDays(day).format(
                  DateTimeFormatter.ofPattern("M 月 d 日")) +
                  " · 星期" + days[day] + " · " + list.size() + " 门课",
              14, muted, true));
    period.addView(button("回到今天", () -> {
      weekOffset = 0;
      day = LocalDate.now().getDayOfWeek().getValue() - 1;
      render(2);
    }));
    page.addView(period);
    gap(page, 12);
    for (JSONArray c : list) {
      LinearLayout line = box(true);
      pad(line, 16, 18);
      line.setBackground(round(white, 16));
      line.addView(text(c.optString(1), 20, blue, true));
      LinearLayout labels = box(false);
      pad(labels, 17, 0);
      labels.addView(text(c.optString(2), 17, ink, true));
      gap(labels, 5);
      labels.addView(
          text(repeats[c.optInt(4, 0)] +
                   (c.optString(3).isEmpty() ? "" : " · " + c.optString(3)),
               14, muted, false));
      grow(line, labels);
      line.addView(text("›", 21, muted, false));
      tap(line, () -> edit(c));
      page.addView(line);
      gap(page, 9);
    }
    if (list.isEmpty()) {
      TextView blank = text("这天还没有课程\n点右上角添加课程和上课地点。", 16,
                            muted, false);
      blank.setGravity(Gravity.CENTER);
      blank.setLineSpacing(dp(8), 1);
      pad(blank, 8, 42);
      blank.setBackground(round(white, 18));
      page.addView(blank);
    }
    gap(page, 16);
    page.addView(text(termStart() == null ? "设置开学周后可添加单双周课程。"
                                          : "第一教学周从 " + termStart() +
                                                " 开始，点击教学周可调整。",
                      13, muted, false));
  }
  void edit(JSONArray old) {
    LinearLayout form = box(false);
    pad(form, 22, 12);
    EditText name = new EditText(this), room = new EditText(this);
    name.setSingleLine();
    room.setSingleLine();
    name.setHint("课程名称");
    room.setHint("上课地点（可选）");
    if (old != null) {
      name.setText(old.optString(2));
      room.setText(old.optString(3));
    }
    form.addView(name);
    form.addView(room);
    TextView time = button(old == null ? "08:00" : old.optString(1), () -> {});
    tap(time, () -> {
      LocalTime t = LocalTime.parse(time.getText());
      new TimePickerDialog(
          this,
          (v, h, m)
              -> time.setText(String.format(Locale.ROOT, "%02d:%02d", h, m)),
          t.getHour(), t.getMinute(), true)
          .show();
    });
    form.addView(time);
    Spinner repeat = new Spinner(this);
    ArrayAdapter<String> choices = new ArrayAdapter<>(
        this, android.R.layout.simple_spinner_dropdown_item,
        termStart() == null ? new String[] {"每周"} : repeats);
    repeat.setAdapter(choices);
    repeat.setSelection(old == null ? 0 : old.optInt(4, 0));
    form.addView(repeat, -1, dp(50));
    AlertDialog.Builder builder = new AlertDialog.Builder(this)
                                      .setTitle("星期" + days[day] + " · 课程")
                                      .setView(form)
                                      .setPositiveButton("保存", null)
                                      .setNegativeButton("取消", null);
    if (old != null)
      builder.setNeutralButton(
          "删除",
          (d, w)
              -> new AlertDialog.Builder(this)
                     .setMessage("删除这门课？")
                     .setNegativeButton("取消", null)
                     .setPositiveButton("删除",
                                        (a, b) -> storeCourse(old, null))
                     .show());
    AlertDialog dialog = builder.show();
    dialog.getButton(-1).setOnClickListener(v -> {
      String title = name.getText().toString().trim();
      if (title.isEmpty()) {
        name.setError("请填写课程名称");
        return;
      }
      int pattern = repeat.getSelectedItemPosition();
      String clock = time.getText().toString();
      JSONArray updated = new JSONArray()
                              .put(day)
                              .put(clock)
                              .put(title)
                              .put(room.getText().toString().trim())
                              .put(pattern);
      Runnable save = () -> {
        storeCourse(old, updated);
        if (!Term.matches(teachingWeek(LocalDate.now().plusWeeks(weekOffset)),
                          pattern))
          msg("已保存，当前周不排这门课");
        dialog.dismiss();
      };
      for (String raw : allCourses()) {
        if (old != null && raw.equals(old.toString()))
          continue;
        try {
          JSONArray existing = new JSONArray(raw);
          if (existing.optInt(0) == day &&
              clock.equals(existing.optString(1)) &&
              Term.overlaps(pattern, existing.optInt(4, 0))) {
            if (raw.equals(updated.toString())) {
              msg("课表中已有这门课");
              return;
            }
            new AlertDialog.Builder(this)
                .setTitle("上课时间相同")
                .setMessage("星期" + days[day] + " " + clock + " 已有「" +
                            existing.optString(2) + "」，仍要保存吗？")
                .setNegativeButton("返回修改", null)
                .setPositiveButton("仍然保存", (a, b) -> save.run())
                .show();
            return;
          }
        } catch (JSONException ignored) {
        }
      }
      save.run();
    });
  }
  void storeCourse(JSONArray old, JSONArray updated) {
    Set<String> data = allCourses();
    if (old != null)
      data.remove(old.toString());
    if (updated != null)
      data.add(updated.toString());
    prefs.edit().putStringSet("courses", data).apply();
    render(2);
  }
}
