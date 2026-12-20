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
  static final int REQ_VPN = 701;
  final List<String[]> services = new ArrayList<>();
  final ExecutorService worker = Executors.newFixedThreadPool(2);
  final Handler ticker = new Handler(Looper.getMainLooper());
  final Runnable vpnListener = this::updateVpnUi;
  final Runnable tickTask = new Runnable() {
    @Override
    public void run() {
      updateVpnUi();
      if (CampusVpnService.isConnected() && tab == 3) {
        ticker.postDelayed(this, 1000);
      }
    }
  };
  String pendingGateway, pendingMethod, pendingUser, pendingPassword;
  Runnable afterVpnUrl;
  AlertDialog vpnSheet;
  TextView vpnSheetStatus, vpnSheetBtn;
  TextView vpnStateView, vpnSubView, vpnActionBtn;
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
    CampusVpnService.addListener(vpnListener);
    getSystemService(ConnectivityManager.class)
        .registerDefaultNetworkCallback(callback);
    updateVpnUi();
  }
  @Override
  public void onStop() {
    ticker.removeCallbacks(tickTask);
    CampusVpnService.removeListener(vpnListener);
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
  boolean weekGridMode = true;
  boolean discoverNotices = false;
  final Set<Integer> expandedEduGroups = new HashSet<>(Arrays.asList(1, 2));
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
    } else if (getIntent() != null) {
      tab = getIntent().getIntExtra("tab", 0);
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
      render(2);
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
    pad(page, 19, 20);
    scroll.scrollTo(0, 0);
    String[] names = {"课表", "教务", "发现", "我的"};
    for (int i = 0; i < 4; i++) {
      final int n = i;
      TextView t = button(names[i], () -> render(n));
      t.setTextSize(12);
      pad(t, 0, 6);
      t.setCompoundDrawables(
          null,
          icon(new int[] {R.drawable.icon14, icons[0], icons[6], icons[7]}[i],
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
      schedule();
    else if (tab == 1)
      eduHub();
    else if (tab == 2)
      discover();
    else
      account();
    updateVpnUi();
  }
  void discover() {
    LinearLayout topBar = box(true);
    grow(topBar, text("发现", 25, ink, true));
    LinearLayout toggle = box(true);
    toggle.setBackground(round(0xffedf1f8, 16));
    pad(toggle, 2, 2);
    TextView svcBtn = button("服务", () -> {
      discoverNotices = false;
      render(2);
    });
    TextView ntcBtn = button("通知", () -> {
      discoverNotices = true;
      render(2);
    });
    svcBtn.setTextSize(13);
    ntcBtn.setTextSize(13);
    pad(svcBtn, 14, 4);
    pad(ntcBtn, 14, 4);
    svcBtn.setMinHeight(dp(34));
    ntcBtn.setMinHeight(dp(34));
    if (!discoverNotices) {
      svcBtn.setBackground(round(blue, 14));
      svcBtn.setTextColor(white);
      ntcBtn.setTextColor(muted);
    } else {
      ntcBtn.setBackground(round(blue, 14));
      ntcBtn.setTextColor(white);
      svcBtn.setTextColor(muted);
    }
    toggle.addView(svcBtn);
    toggle.addView(ntcBtn);
    topBar.addView(toggle);
    page.addView(topBar);
    gap(page, 12);
    if (discoverNotices)
      notices();
    else
      home();
  }
  void refreshEduCache() {
    Runnable open = () -> {
      Intent it = new Intent(this, EduActivity.class).putExtra("auto_refresh", true);
      startActivity(it);
      overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    };
    if (!CampusVpnService.isConnected()) {
      showVpnSheet(open);
    } else {
      open.run();
    }
  }
  int cachedCount(SharedPreferences p, String key) {
    String raw = p.getString(key, "");
    if (raw.isEmpty()) return 0;
    try { return new JSONArray(raw).length(); } catch (Exception e) { return 0; }
  }
  void eduHub() {
    title("教务", "网页版", () -> {
      Runnable go = () -> EduActivity.openPortalPath(this, "/Home/Default");
      if (!CampusVpnService.isConnected()) showVpnSheet(go);
      else go.run();
    });
    SharedPreferences eduCache = getSharedPreferences("edu_cache", MODE_PRIVATE);
    String stamp = eduCache.getString("sync_time", "");
    int schCount = cachedCount(eduCache, "schedule");
    int grCount = cachedCount(eduCache, "grades");
    int exCount = cachedCount(eduCache, "exams");

    // Hero status card with gradient + live stats + one-tap refresh
    LinearLayout banner = box(false);
    GradientDrawable grad = new GradientDrawable(
        GradientDrawable.Orientation.TL_BR, new int[] {0xff213ba0, 0xff4374e6});
    grad.setCornerRadius(dp(20));
    banner.setBackground(grad);
    pad(banner, 18, 18);

    LinearLayout topRow = box(true);
    LinearLayout bText = box(false);
    bText.addView(text(stamp.isEmpty() ? "连接 VPN 提取教务数据" : "离线缓存已就绪",
                       17, white, true));
    gap(bText, 4);
    bText.addView(text(stamp.isEmpty() ? "提取后断网也能看课表/成绩/考试" : "上次同步：" + stamp,
                       12, 0xffdce8ff, false));
    grow(topRow, bText);
    TextView syncBtn = button("刷新缓存", this::refreshEduCache);
    syncBtn.setBackground(round(white, 12));
    syncBtn.setTextColor(blue);
    syncBtn.setTextSize(13);
    pad(syncBtn, 12, 7);
    syncBtn.setMinHeight(dp(36));
    topRow.addView(syncBtn);
    banner.addView(topRow);

    gap(banner, 16);
    LinearLayout stats = box(true);
    stats.addView(heroStat(schCount + "", "本学期课"), new LinearLayout.LayoutParams(0, -2, 1));
    stats.addView(heroStat(grCount + "", "已出成绩"), new LinearLayout.LayoutParams(0, -2, 1));
    stats.addView(heroStat(exCount + "", "考试安排"), new LinearLayout.LayoutParams(0, -2, 1));
    banner.addView(stats);
    page.addView(banner);
    gap(page, 18);

    // Featured native offline 2x3 grid
    EduMenu.Group primary = EduMenu.GROUPS[0];
    int[] tileColors = {0xff3156d6, 0xff0d8a59, 0xffc66914, 0xff7c3aed, 0xffc63d28, 0xff526584};
    int[] tileIcons = {R.drawable.icon14, icons[1], icons[2], icons[4], icons[5], icons[3]};
    String[] tileSub = {
        schCount > 0 ? schCount + " 条课程" : "周课表",
        grCount > 0 ? grCount + " 门成绩" : "离线查看",
        exCount > 0 ? exCount + " 场考试" : "时间地点",
        "培养进度",
        "当前待补",
        "历史记录"
    };
    for (int i = 0; i < primary.items.length; i += 2) {
      LinearLayout row = box(true);
      row.addView(featuredEduCard(primary.items[i], tileColors[i], tileIcons[i], tileSub[i]),
          new LinearLayout.LayoutParams(0, -2, 1));
      row.addView(new Space(this), dp(10), 1);
      if (i + 1 < primary.items.length) {
        row.addView(featuredEduCard(primary.items[i + 1], tileColors[i + 1], tileIcons[i + 1], tileSub[i + 1]),
            new LinearLayout.LayoutParams(0, -2, 1));
      } else {
        row.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1));
      }
      page.addView(row);
      gap(page, 10);
    }
    gap(page, 8);

    // Remaining groups as clean collapsible inset-grouped cards
    int[] gColors = {0, 0xff2563eb, 0xff0f766e, 0xff64748b};
    for (int g = 1; g < EduMenu.GROUPS.length; g++) {
      final int idx = g;
      EduMenu.Group group = EduMenu.GROUPS[g];
      boolean expanded = expandedEduGroups.contains(idx);

      LinearLayout card = box(false);
      card.setBackground(round(white, 16));
      LinearLayout gh = box(true);
      pad(gh, 16, 13);
      grow(gh, text(group.title, 15, ink, true));
      TextView count = text(group.items.length + " 项  " + (expanded ? "▴" : "▾"),
                            12, muted, false);
      gh.addView(count);
      tap(gh, () -> {
        if (expandedEduGroups.contains(idx)) expandedEduGroups.remove(idx);
        else expandedEduGroups.add(idx);
        render(1);
      });
      card.addView(gh);

      if (expanded) {
        for (int i = 0; i < group.items.length; i++) {
          View div = new View(this);
          div.setBackgroundColor(0xfff0f3f8);
          card.addView(div, -1, dp(1));
          card.addView(eduListRow(group.items[i], gColors[g]));
        }
      }
      page.addView(card);
      gap(page, 12);
    }
  }
  View heroStat(String value, String label) {
    LinearLayout col = box(false);
    col.setGravity(Gravity.CENTER);
    TextView v = text(value, 20, white, true);
    v.setGravity(Gravity.CENTER);
    TextView l = text(label, 11, 0xffd8e6ff, false);
    l.setGravity(Gravity.CENTER);
    col.addView(v);
    gap(col, 2);
    col.addView(l);
    return col;
  }
  View featuredEduCard(EduMenu.Item item, int color, int iconId, String sub) {
    LinearLayout card = box(true);
    card.setBackground(round(white, 16));
    pad(card, 12, 13);
    ImageView badge = new ImageView(this);
    badge.setImageDrawable(icon(iconId, color));
    pad(badge, 8, 8);
    badge.setBackground(round((color & 0xffffff) | 0x18000000, 12));
    card.addView(badge, dp(38), dp(38));
    LinearLayout labels = box(false);
    pad(labels, 10, 0);
    TextView t = text(item.title.replace("查询", "").replace("课程", ""), 14, ink, true);
    t.setSingleLine(true);
    TextView s = text(sub, 11, muted, false);
    s.setSingleLine(true);
    labels.addView(t);
    gap(labels, 3);
    labels.addView(s);
    grow(card, labels);
    tap(card, () -> openEduItem(item));
    return card;
  }
  View eduListRow(EduMenu.Item item, int dotColor) {
    LinearLayout row = box(true);
    pad(row, 16, 13);
    View dot = new View(this);
    dot.setBackground(round((dotColor & 0xffffff) | 0xaa000000, 4));
    row.addView(dot, dp(6), dp(6));
    row.addView(new Space(this), dp(12), 1);
    LinearLayout labels = box(false);
    TextView t = text(item.title, 15, ink, false);
    t.setSingleLine(true);
    labels.addView(t);
    grow(row, labels);
    TextView desc = text(item.desc, 12, muted, false);
    row.addView(desc);
    row.addView(new Space(this), dp(6), 1);
    row.addView(text("›", 16, 0xff94a3b8, false));
    tap(row, () -> openEduItem(item));
    return row;
  }
  void openEduItem(EduMenu.Item item) {
    if (item.nativeTab == -2) {
      render(0);
    } else if (item.nativeTab == -3) {
      Runnable go = () -> {
        startActivity(new Intent(this, RoomActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
      };
      if (!CampusVpnService.isConnected()) showVpnSheet(go);
      else go.run();
    } else if (item.nativeTab >= 0) {
      Intent it = new Intent(this, EduActivity.class).putExtra("tab", item.nativeTab);
      startActivity(it);
      overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    } else {
      Runnable go = () -> EduActivity.openPortalPath(this, item.path);
      if (!CampusVpnService.isConnected()) showVpnSheet(go);
      else go.run();
    }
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
    CampusVpnService.State st = CampusVpnService.state();
    if (st == CampusVpnService.State.CONNECTED) {
      status.setText("校园 VPN 已连接 · " + CampusVpnService.gateway());
      return;
    }
    if (st == CampusVpnService.State.CONNECTING) {
      status.setText("正在连接校园 VPN · " + CampusVpnService.gateway());
      return;
    }
    ConnectivityManager cm = getSystemService(ConnectivityManager.class);
    NetworkCapabilities cap = cm.getNetworkCapabilities(cm.getActiveNetwork());
    status.setText(cap == null ? "离线 · 可查看课表和缓存"
                   : cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                       ? "系统 VPN 已开启 · 校内访问待确认"
                       : "未连接校园 VPN · 点右上角登录");
  }
  void updateVpnUi() {
    updateNetwork();
    CampusVpnService.State st = CampusVpnService.state();
    if (vpnSheet != null && vpnSheet.isShowing()) {
      if (st == CampusVpnService.State.CONNECTED && afterVpnUrl != null) {
        Runnable go = afterVpnUrl;
        afterVpnUrl = null;
        vpnSheet.dismiss();
        vpnSheet = null;
        go.run();
      } else if (vpnSheetStatus != null) {
        String detail = CampusVpnService.message();
        vpnSheetStatus.setText(detail.isEmpty() ? st.label : st.label + " · " + detail);
        vpnSheetStatus.setTextColor(st == CampusVpnService.State.ERROR ? 0xffb3361e
                                    : st == CampusVpnService.State.CONNECTING ? 0xffb86508
                                    : muted);
        if (vpnSheetBtn != null) {
          vpnSheetBtn.setEnabled(st != CampusVpnService.State.CONNECTING);
          vpnSheetBtn.setText(st == CampusVpnService.State.CONNECTING ? "正在连接…" : "连接 VPN 并继续");
        }
      }
    }
    if (tab != 3 || vpnStateView == null)
      return;
    vpnStateView.setText(st.label);
    int dotColor = st == CampusVpnService.State.CONNECTED ? 0xff0d8a59
                   : st == CampusVpnService.State.CONNECTING ? 0xffb86508
                   : st == CampusVpnService.State.ERROR ? 0xffb3361e
                   : muted;
    vpnStateView.setTextColor(dotColor);
    String detail = CampusVpnService.message();
    if (st == CampusVpnService.State.CONNECTED) {
      long sec = Math.max(0, (System.currentTimeMillis() - CampusVpnService.connectedAt()) / 1000);
      long m = sec / 60, s = sec % 60;
      vpnSubView.setText(String.format(Locale.ROOT, "%s · 已连接 %02d:%02d",
                                       CampusVpnService.gateway(), m, s));
      ticker.removeCallbacks(tickTask);
      ticker.postDelayed(tickTask, 1000);
    } else if (!detail.isEmpty()) {
      vpnSubView.setText(detail);
    } else {
      vpnSubView.setText("内置 OpenConnect · Array 协议");
    }
    if (vpnActionBtn != null) {
      boolean active = CampusVpnService.isActive();
      vpnActionBtn.setText(active ? "断开连接" : "登录并连接");
      vpnActionBtn.setBackground(round(active ? 0xffc63d28 : blue, 14));
      vpnActionBtn.setTextColor(white);
    }
  }
  void home() {
    String vpnLabel = CampusVpnService.isConnected() ? "VPN 已连" : "校园 VPN";
    title("TYUT Link", vpnLabel, () -> render(3));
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
      render(0);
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
    final boolean isEdu = url.startsWith("http://192.168.200.100");
    Runnable go = () -> {
      Intent intent = isEdu
          ? new Intent(this, EduActivity.class)
          : new Intent(this, Portal.class).setData(Uri.parse(url));
      startActivity(intent);
      overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    };
    if (isEdu && !CampusVpnService.isConnected()) {
      showVpnSheet(go);
    } else {
      go.run();
    }
  }
  void showVpnSheet(Runnable onReady) {
    afterVpnUrl = onReady;
    Vault.Credentials saved = null;
    try {
      saved = Vault.load(this, Vault.Account.VPN);
    } catch (Exception ignored) {
    }
    LinearLayout panel = box(false);
    pad(panel, 22, 14);
    panel.addView(text("当前未连接校园 VPN，校内教学平台需先接入校园网。连接成功后将自动打开，无需来回切换页面。",
                       13, muted, false));
    gap(panel, 10);
    vpnSheetStatus = text(CampusVpnService.state().label, 13, muted, true);
    panel.addView(vpnSheetStatus);
    gap(panel, 10);

    Spinner gw = new Spinner(this);
    ArrayAdapter<String> gwAdapter = new ArrayAdapter<>(
        this, android.R.layout.simple_spinner_dropdown_item,
        CampusVpnService.GATEWAYS);
    gw.setAdapter(gwAdapter);
    String savedGw = prefs.getString("vpn_gateway", CampusVpnService.GATEWAYS[0]);
    for (int i = 0; i < CampusVpnService.GATEWAYS.length; i++) {
      if (CampusVpnService.GATEWAYS[i].equals(savedGw)) gw.setSelection(i);
    }
    panel.addView(gw, -1, dp(46));
    gap(panel, 8);

    EditText userIn = new EditText(this);
    userIn.setSingleLine(true);
    userIn.setHint("VPN 账号（学号 / 工号）");
    userIn.setTextSize(15);
    if (saved != null) userIn.setText(saved.user);
    EditText pwIn = new EditText(this);
    pwIn.setSingleLine(true);
    pwIn.setHint("VPN 密码");
    pwIn.setTextSize(15);
    pwIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    if (saved != null) {
      pwIn.setText(saved.password);
    }
    panel.addView(userIn);
    panel.addView(pwIn);
    gap(panel, 6);

    CheckBox saveBox = new CheckBox(this);
    saveBox.setText("记住 VPN 密码");
    saveBox.setTextSize(13);
    saveBox.setTextColor(muted);
    saveBox.setChecked(saved != null);
    panel.addView(saveBox);
    gap(panel, 12);

    vpnSheetBtn = button("连接 VPN 并继续", () -> {});
    vpnSheetBtn.setBackground(round(blue, 14));
    vpnSheetBtn.setTextColor(white);
    vpnSheetBtn.setTextSize(15);
    tap(vpnSheetBtn, () -> {
      String u = userIn.getText().toString().trim();
      String p = pwIn.getText().toString();
      if (u.isEmpty() || p.isEmpty()) {
        msg("请填写 VPN 账号和密码");
        return;
      }
      String g = CampusVpnService.GATEWAYS[gw.getSelectedItemPosition()];
      String m = prefs.getString("vpn_method", CampusVpnService.DEFAULT_METHOD);
      prefs.edit().putString("vpn_gateway", g).apply();
      try {
        if (saveBox.isChecked()) {
          Vault.save(this, Vault.Account.VPN, new Vault.Credentials(u, p));
        }
      } catch (Exception ignored) {
      }
      vpnSheetStatus.setText("正在连接 " + g + "…");
      vpnSheetStatus.setTextColor(0xffb86508);
      vpnSheetBtn.setEnabled(false);
      vpnSheetBtn.setText("正在连接…");
      beginConnect(g, m, u, p);
    });
    panel.addView(vpnSheetBtn, -1, dp(48));

    vpnSheet = new AlertDialog.Builder(this)
        .setTitle("接入校园 VPN")
        .setView(panel)
        .setNegativeButton("取消", (d, w) -> afterVpnUrl = null)
        .setNeutralButton("直接访问", (d, w) -> {
          Runnable next = afterVpnUrl;
          afterVpnUrl = null;
          if (next != null) next.run();
        })
        .setOnCancelListener(d -> afterVpnUrl = null)
        .show();
    if (vpnSheet.getWindow() != null) {
      vpnSheet.getWindow().setGravity(Gravity.BOTTOM);
    }
  }
  void notices() {
    LinearLayout tabs = box(true);
    page.addView(tabs);
    for (int index : new int[] {2, 1, 3}) {
      TextView pick = button(services.get(index)[0], () -> {
        channel = index;
        discoverNotices = true;
        render(2);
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
    pad(page, 19, 20);
    scroll.scrollTo(0, 0);
    LinearLayout bar = box(true);
    bar.addView(button("‹ 通知", () -> render(2)));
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
      render(0);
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
                             tab == 0 ? weekOffset : 0)),
                         c.optInt(4, 0)))
          result.add(c);
      } catch (JSONException ignored) {
      }
    }
    result.sort(Comparator.comparing(c -> c.optString(1)));
    return result;
  }
  void schedule() {
    LinearLayout head = box(true);
    grow(head, text("我的课表", 24, ink, true));
    head.addView(button("刷新缓存", this::refreshEduCache));
    head.addView(button("＋", () -> edit(null)));
    page.addView(head);
    gap(page, 10);

    LocalDate selected = Term.monday(LocalDate.now()).plusWeeks(weekOffset);
    int current = teachingWeek(selected);
    LinearLayout bar = box(true);
    bar.setBackground(round(white, 14));
    pad(bar, 4, 2);
    bar.addView(button("‹", () -> {
      weekOffset--;
      render(0);
    }));
    String label = termStart() == null ? "设置开学周"
                   : current < 1       ? "开学前"
                                       : "第" + current + "周 ▾";
    grow(bar, button(label, this::chooseTerm));
    bar.addView(button("›", () -> {
      weekOffset++;
      render(0);
    }));

    // 日 / 周 toggle pill matching the screenshot
    LinearLayout toggle = box(true);
    toggle.setBackground(round(0xffedf1f8, 16));
    pad(toggle, 2, 2);
    TextView dayBtn = button("日", () -> {
      weekGridMode = false;
      render(0);
    });
    TextView weekBtn = button("周", () -> {
      weekGridMode = true;
      render(0);
    });
    dayBtn.setTextSize(13);
    weekBtn.setTextSize(13);
    pad(dayBtn, 12, 4);
    pad(weekBtn, 12, 4);
    dayBtn.setMinHeight(dp(34));
    weekBtn.setMinHeight(dp(34));
    if (weekGridMode) {
      weekBtn.setBackground(round(0xff0b3567, 14));
      weekBtn.setTextColor(white);
      dayBtn.setTextColor(muted);
    } else {
      dayBtn.setBackground(round(0xff0b3567, 14));
      dayBtn.setTextColor(white);
      weekBtn.setTextColor(muted);
    }
    toggle.addView(dayBtn);
    toggle.addView(weekBtn);
    bar.addView(toggle);
    page.addView(bar);
    gap(page, 10);

    if (weekGridMode) {
      SharedPreferences eduCache = getSharedPreferences("edu_cache", MODE_PRIVATE);
      String rawSch = eduCache.getString("schedule", "");
      List<WeekGrid.Slot> slots = WeekGrid.fromCache(rawSch, current > 0 ? current : 1);
      if (slots.isEmpty()) {
        // Fallback to manually added courses so the grid is never blank
        for (String raw : allCourses()) {
          try {
            JSONArray c = new JSONArray(raw);
            int d = c.optInt(0, 0);
            String clock = c.optString(1, "08:00");
            int p = 1;
            for (int k = 1; k <= 11; k++) {
              if (clock.equals(EduClient.periodStart(k, selected))) { p = k; break; }
            }
            boolean active = Term.matches(current, c.optInt(4, 0));
            slots.add(new WeekGrid.Slot(d, p, 2, c.optString(2, "课程"),
                c.optString(3, ""), "", repeats[c.optInt(4, 0)], active));
          } catch (JSONException ignored) {
          }
        }
      }
      if (slots.isEmpty()) {
        TextView hint = text("还没有课表数据\n点右上角「刷新缓存」从教务系统一键导入。", 15, muted, false);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(dp(6), 1);
        pad(hint, 12, 36);
        hint.setBackground(round(white, 16));
        page.addView(hint);
        return;
      }
      // Remove outer horizontal padding temporarily so the 7-column grid fits cleanly
      pad(page, 2, 12);
      page.addView(WeekGrid.build(this, selected, current > 0 ? current : 1, slots, () -> {
        startActivity(new Intent(this, EduActivity.class));
      }));
      return;
    }

    pad(page, 19, 20);
    LinearLayout week = box(true);
    page.addView(week);
    for (int i = 0; i < 7; i++) {
      final int weekday = i;
      TextView pick =
          button(days[i] + "\n" + selected.plusDays(i).getDayOfMonth(), () -> {
            day = weekday;
            render(0);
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
      render(0);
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
    render(0);
  }
  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    if (intent != null && intent.hasExtra("tab")) {
      render(intent.getIntExtra("tab", tab));
    }
  }
  @Override
  protected void onActivityResult(int req, int res, Intent data) {
    super.onActivityResult(req, res, data);
    if (req == REQ_VPN) {
      if (res == RESULT_OK && pendingUser != null && pendingPassword != null) {
        CampusVpnService.startConnect(this, pendingGateway, pendingMethod,
                                      pendingUser, pendingPassword);
      } else if (res != RESULT_OK) {
        msg("未授予系统 VPN 权限");
      }
      pendingPassword = null;
    }
  }
  void beginConnect(String gateway, String method, String user, String password) {
    pendingGateway = gateway;
    pendingMethod = method;
    pendingUser = user;
    pendingPassword = password;
    Intent prep = VpnService.prepare(this);
    if (prep != null) {
      startActivityForResult(prep, REQ_VPN);
    } else {
      CampusVpnService.startConnect(this, gateway, method, user, password);
      pendingPassword = null;
    }
  }
  void account() {
    vpnStateView = null;
    vpnSubView = null;
    vpnActionBtn = null;
    title("校园 VPN", "系统设置", () -> {
      try {
        startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
      } catch (ActivityNotFoundException e) {
        startActivity(new Intent(Settings.ACTION_SETTINGS));
      }
    });
    LinearLayout card = box(false);
    card.setBackground(round(white, 18));
    pad(card, 18, 18);
    LinearLayout head = box(true);
    vpnStateView = text("未连接", 20, muted, true);
    grow(head, vpnStateView);
    card.addView(head);
    gap(card, 6);
    vpnSubView = text("内置 OpenConnect · Array 协议", 13, muted, false);
    card.addView(vpnSubView);
    gap(card, 16);

    card.addView(text("VPN 节点", 13, muted, true));
    gap(card, 6);
    Spinner gwSpinner = new Spinner(this);
    ArrayAdapter<String> gwAdapter = new ArrayAdapter<>(
        this, android.R.layout.simple_spinner_dropdown_item,
        CampusVpnService.GATEWAYS);
    gwSpinner.setAdapter(gwAdapter);
    String savedGw = prefs.getString("vpn_gateway", CampusVpnService.GATEWAYS[0]);
    for (int i = 0; i < CampusVpnService.GATEWAYS.length; i++) {
      if (CampusVpnService.GATEWAYS[i].equals(savedGw)) gwSpinner.setSelection(i);
    }
    card.addView(gwSpinner, -1, dp(48));
    gap(card, 10);

    card.addView(text("认证方式（太理网关默认使用 ldap_teacher）", 12, muted, true));
    gap(card, 6);
    EditText methodInput = new EditText(this);
    methodInput.setSingleLine(true);
    methodInput.setHint(CampusVpnService.DEFAULT_METHOD);
    methodInput.setText(prefs.getString("vpn_method", CampusVpnService.DEFAULT_METHOD));
    methodInput.setTextColor(ink);
    methodInput.setTextSize(15);
    card.addView(methodInput);
    gap(card, 10);

    Vault.Credentials savedVpn = null;
    try {
      savedVpn = Vault.load(this, Vault.Account.VPN);
    } catch (Exception ignored) {
    }

    card.addView(text("VPN 账号", 13, muted, true));
    gap(card, 4);
    EditText userInput = new EditText(this);
    userInput.setSingleLine(true);
    userInput.setHint("学号 / 工号");
    userInput.setTextColor(ink);
    userInput.setTextSize(15);
    if (savedVpn != null) userInput.setText(savedVpn.user);
    card.addView(userInput);
    gap(card, 10);

    card.addView(text("VPN 密码", 13, muted, true));
    gap(card, 4);
    LinearLayout pwRow = box(true);
    EditText pwInput = new EditText(this);
    pwInput.setSingleLine(true);
    pwInput.setHint("输入 VPN 密码");
    pwInput.setTextColor(ink);
    pwInput.setTextSize(15);
    pwInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    if (savedVpn != null) pwInput.setText(savedVpn.password);
    grow(pwRow, pwInput);
    final boolean[] shown = {false};
    TextView toggle = button("显示", () -> {});
    tap(toggle, () -> {
      shown[0] = !shown[0];
      pwInput.setInputType(InputType.TYPE_CLASS_TEXT |
          (shown[0] ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
      pwInput.setSelection(pwInput.getText().length());
      toggle.setText(shown[0] ? "隐藏" : "显示");
    });
    pwRow.addView(toggle);
    card.addView(pwRow);
    gap(card, 8);

    CheckBox remember = new CheckBox(this);
    remember.setText("记住密码（Android Keystore 加密）");
    remember.setTextColor(muted);
    remember.setTextSize(13);
    remember.setChecked(savedVpn != null);
    card.addView(remember);
    gap(card, 14);

    vpnActionBtn = button("登录并连接", () -> {
      if (CampusVpnService.isActive()) {
        CampusVpnService.disconnect(this);
        return;
      }
      String gw = CampusVpnService.GATEWAYS[gwSpinner.getSelectedItemPosition()];
      String method = methodInput.getText().toString().trim();
      if (method.isEmpty()) method = CampusVpnService.DEFAULT_METHOD;
      String u = userInput.getText().toString().trim();
      String p = pwInput.getText().toString();
      if (u.isEmpty() || p.isEmpty()) {
        msg("请填写 VPN 账号和密码");
        return;
      }
      prefs.edit().putString("vpn_gateway", gw).putString("vpn_method", method).apply();
      try {
        if (remember.isChecked()) {
          Vault.save(this, Vault.Account.VPN, new Vault.Credentials(u, p));
        } else {
          Vault.clear(this, Vault.Account.VPN);
        }
      } catch (Exception e) {
        msg("保存凭据失败，本次仅用于临时连接");
      }
      beginConnect(gw, method, u, p);
    });
    vpnActionBtn.setTextSize(16);
    vpnActionBtn.setMinHeight(dp(50));
    card.addView(vpnActionBtn, -1, dp(50));
    page.addView(card);
    gap(page, 20);

    page.addView(text("独立账号管理", 18, ink, true));
    gap(page, 6);
    page.addView(text("各账号独立保存在本机 Android Keystore 中，教务与智慧校园密码不会发送给 VPN。", 13, muted, false));
    gap(page, 12);
    for (Vault.Account acc : Vault.Account.values()) {
      Vault.Credentials cred = null;
      try { cred = Vault.load(this, acc); } catch (Exception ignored) {}
      final Vault.Credentials existing = cred;
      LinearLayout row = box(true);
      row.setBackground(round(white, 15));
      pad(row, 16, 14);
      LinearLayout labels = box(false);
      labels.addView(text(acc.title, 16, ink, true));
      gap(labels, 4);
      labels.addView(text(existing == null ? "未保存" : "已保存 · " + existing.user, 13, muted, false));
      grow(row, labels);
      row.addView(text("管理 ›", 14, blue, true));
      tap(row, () -> editAccount(acc, existing));
      page.addView(row);
      gap(page, 9);
    }
    gap(page, 12);
    LinearLayout updateRow = box(true);
    updateRow.setBackground(round(white, 15));
    pad(updateRow, 16, 14);
    LinearLayout uLabels = box(false);
    uLabels.addView(text("检查更新", 16, ink, true));
    gap(uLabels, 4);
    String curVer = currentVersion();
    uLabels.addView(text("当前版本 v" + curVer + " · 可选升级，不强制更新", 12, muted, false));
    grow(updateRow, uLabels);
    updateRow.addView(text("检查 ›", 14, blue, true));
    tap(updateRow, this::checkUpdate);
    page.addView(updateRow);
    gap(page, 12);
    LinearLayout repoCard = box(false);
    repoCard.setBackground(round(white, 15));
    pad(repoCard, 16, 14);
    repoCard.addView(text("开发者反馈 · 开源仓库", 16, ink, true));
    gap(repoCard, 5);
    repoCard.addView(text("欢迎提 Issue 和 PR，如果觉得好用也欢迎给仓库点个 Star，这真的对我很重要！",
                          13, muted, false));
    gap(repoCard, 8);
    TextView repoLink = text("github.com/G1en-114/tyut-link", 13, blue, true);
    repoCard.addView(repoLink);
    gap(repoCard, 10);
    LinearLayout repoActions = box(true);
    TextView starBtn = button("去点 Star / 提 Issue", () ->
        startActivity(new Intent(Intent.ACTION_VIEW,
            Uri.parse("https://github.com/G1en-114/tyut-link"))));
    starBtn.setBackground(round(0xffeaf0ff, 11));
    starBtn.setTextSize(13);
    starBtn.setMinHeight(dp(38));
    TextView copyBtn = button("复制链接", () -> {
      android.content.ClipboardManager cb = getSystemService(android.content.ClipboardManager.class);
      if (cb != null) {
        cb.setPrimaryClip(android.content.ClipData.newPlainText(
            "repo", "https://github.com/G1en-114/tyut-link"));
        msg("已复制仓库链接");
      }
    });
    copyBtn.setTextSize(13);
    copyBtn.setMinHeight(dp(38));
    repoActions.addView(starBtn, new LinearLayout.LayoutParams(0, dp(38), 1));
    repoActions.addView(new Space(this), dp(8), 1);
    repoActions.addView(copyBtn, new LinearLayout.LayoutParams(dp(96), dp(38)));
    repoCard.addView(repoActions);
    page.addView(repoCard);
    gap(page, 12);
    page.addView(text("TYUT Link " + curVer + " · 内置 OpenConnect 9.21 (LGPL-2.1)、OpenSSL 3.5、libxml2、jsoup 与 Kotlin。", 12, muted, false));
  }
  String currentVersion() {
    try {
      return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (Exception e) {
      return "0.9.7";
    }
  }
  static boolean isNewerVersion(String remote, String local) {
    String r = remote == null ? "" : remote.replaceFirst("^[vV]", "").trim();
    String l = local == null ? "" : local.replaceFirst("^[vV]", "").trim();
    String[] rp = r.split("\\.");
    String[] lp = l.split("\\.");
    int n = Math.max(rp.length, lp.length);
    for (int i = 0; i < n; i++) {
      int rv = 0, lv = 0;
      try { if (i < rp.length) rv = Integer.parseInt(rp[i].replaceAll("[^0-9]", "")); } catch (Exception ignored) {}
      try { if (i < lp.length) lv = Integer.parseInt(lp[i].replaceAll("[^0-9]", "")); } catch (Exception ignored) {}
      if (rv != lv) return rv > lv;
    }
    return false;
  }
  void checkUpdate() {
    msg("正在检查 GitHub 最新版本…");
    worker.execute(() -> {
      try {
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
            new java.net.URL("https://api.github.com/repos/G1en-114/tyut-link/releases/latest").openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "TYUT-Link");
        int code = conn.getResponseCode();
        if (code == 404) {
          conn.disconnect();
          runOnUiThread(() -> msg("暂未发布 GitHub Release，当前已是最新的本地版本"));
          return;
        }
        if (code < 200 || code >= 300) {
          conn.disconnect();
          runOnUiThread(() -> msg("检查更新失败（HTTP " + code + "）"));
          return;
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
          String line;
          while ((line = br.readLine()) != null) sb.append(line);
        } finally {
          conn.disconnect();
        }
        JSONObject rel = new JSONObject(sb.toString());
        String tag = rel.optString("tag_name", "");
        String htmlUrl = rel.optString("html_url", "https://github.com/G1en-114/tyut-link/releases");
        String notes = rel.optString("body", "无更新说明").trim();
        if (notes.length() > 300) notes = notes.substring(0, 300) + "…";
        String apkUrl = htmlUrl;
        JSONArray assets = rel.optJSONArray("assets");
        if (assets != null) {
          for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a != null && a.optString("name", "").endsWith(".apk")) {
              apkUrl = a.optString("browser_download_url", htmlUrl);
              break;
            }
          }
        }
        final String dlUrl = apkUrl;
        final String summary = notes;
        final String localVer = currentVersion();
        runOnUiThread(() -> {
          if (!isNewerVersion(tag, localVer)) {
            msg("当前已是最新版本 v" + localVer);
            return;
          }
          new AlertDialog.Builder(this)
              .setTitle("发现新版本 " + tag)
              .setMessage("当前版本：v" + localVer + "\n\n" + summary + "\n\n你可以自由选择是否更新，保留旧版本不影响正常使用。")
              .setNegativeButton("暂不更新", null)
              .setNeutralButton("跳过此版本", (d, w) -> {
                prefs.edit().putString("skipped_version", tag).apply();
                msg("已跳过 " + tag);
              })
              .setPositiveButton("前往下载", (d, w) -> {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(dlUrl)));
              })
              .show();
        });
      } catch (Exception e) {
        runOnUiThread(() -> msg("检查更新失败，请检查网络连接"));
      }
    });
  }
  void editAccount(Vault.Account acc, Vault.Credentials existing) {
    LinearLayout form = box(false);
    pad(form, 22, 12);
    EditText u = new EditText(this), p = new EditText(this);
    u.setSingleLine(true);
    p.setSingleLine(true);
    u.setHint("账号");
    p.setHint("密码");
    p.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    if (existing != null) {
      u.setText(existing.user);
      p.setText(existing.password);
    }
    form.addView(u);
    form.addView(p);
    AlertDialog.Builder b = new AlertDialog.Builder(this)
        .setTitle(acc.title)
        .setView(form)
        .setNegativeButton("取消", null)
        .setPositiveButton("保存", (d, w) -> {
          String user = u.getText().toString().trim();
          String pass = p.getText().toString();
          if (user.isEmpty() || pass.isEmpty()) {
            msg("请填写账号和密码");
            return;
          }
          try {
            Vault.save(this, acc, new Vault.Credentials(user, pass));
            msg("已保存到本机 Keystore");
            render(3);
          } catch (Exception e) {
            msg("保存失败");
          }
        });
    if (existing != null) {
      b.setNeutralButton("清除", (d, w) -> {
        try {
          Vault.clear(this, acc);
          msg("已清除");
          render(3);
        } catch (Exception e) {
          msg("清除失败");
        }
      });
    }
    b.show();
  }
}
