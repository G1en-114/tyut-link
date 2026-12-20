package cn.tyutlink.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import java.nio.ByteBuffer;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import java.net.HttpCookie;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class EduActivity extends Base {
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  SharedPreferences eduPrefs, localPrefs;
  LinearLayout content;
  ScrollView scroll;
  int tab = 0; // 0=grades, 1=exams, 2=schedule
  String captchaId = "";
  ImageView captchaImg;
  TextView captchaStatus;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    eduPrefs = getSharedPreferences("edu_cache", MODE_PRIVATE);
    localPrefs = getSharedPreferences("local", MODE_PRIVATE);
    if (state != null) tab = state.getInt("tab", 0);
    else if (getIntent() != null) tab = getIntent().getIntExtra("tab", 0);

    LinearLayout bar = box(true);
    bar.setBackgroundColor(white);
    pad(bar, 4, 4);
    TextView back = button("‹", this::finish);
    back.setTextSize(22);
    bar.addView(back, dp(42), dp(46));
    LinearLayout titles = box(false);
    pad(titles, 4, 0);
    titles.addView(text("教学管理平台", 16, ink, true));
    titles.addView(text(CampusVpnService.isConnected() ? "校园 VPN 已连接" : "离线缓存 / 校园网直连",
                        11, CampusVpnService.isConnected() ? 0xff0d8a59 : muted, false));
    grow(bar, titles);
    bar.addView(button("网页版", this::openWeb));
    bar.addView(button("刷新缓存", () -> {
      if (EduClient.isLoggedIn()) syncAll();
      else renderLogin();
    }));
    root.addView(bar);

    scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    content = box(false);
    pad(content, 16, 16);
    scroll.addView(content);
    grow(root, scroll);

    boolean autoRefresh = getIntent() != null && getIntent().getBooleanExtra("auto_refresh", false);
    boolean hasCache = !eduPrefs.getString("grades", "").isEmpty() ||
        !eduPrefs.getString("exams", "").isEmpty() ||
        !eduPrefs.getString("schedule", "").isEmpty();
    if (autoRefresh) {
      if (EduClient.isLoggedIn()) syncAll();
      else renderLogin();
    } else if (EduClient.isLoggedIn() || hasCache) {
      renderData(tab);
    } else {
      renderLogin();
    }
  }

  @Override
  public void onSaveInstanceState(Bundle out) {
    out.putInt("tab", tab);
    super.onSaveInstanceState(out);
  }

  @Override
  public void onDestroy() {
    worker.shutdownNow();
    super.onDestroy();
  }

  @Override
  public void finish() {
    super.finish();
    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
  }

  static void syncCookiesToWebView() {
    CookieManager cm = CookieManager.getInstance();
    cm.setAcceptCookie(true);
    for (HttpCookie c : EduClient.cookies()) {
      cm.setCookie(EduClient.BASE, c.getName() + "=" + c.getValue() + "; path=/");
    }
    cm.flush();
  }

  static void openPortalPath(android.app.Activity act, String path) {
    syncCookiesToWebView();
    String target = EduClient.BASE + (path == null || path.isEmpty() ? "/" : path);
    act.startActivity(new Intent(act, Portal.class).setData(Uri.parse(target)));
    act.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
  }

  void openWeb() {
    syncCookiesToWebView();
    String target = EduClient.isLoggedIn() ? EduClient.BASE + "/Home/Default" : EduClient.BASE + "/";
    startActivity(new Intent(this, Portal.class).setData(Uri.parse(target)));
    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
  }

  void renderLogin() {
    content.removeAllViews();
    scroll.scrollTo(0, 0);

    LinearLayout card = box(false);
    card.setBackground(round(white, 18));
    pad(card, 20, 20);
    card.addView(text("原生教务登录", 20, ink, true));
    gap(card, 6);
    card.addView(text("使用 RSA 加密直连 192.168.200.100，登录成功后可一键导入课表并离线查看成绩与考试。",
                      13, muted, false));
    gap(card, 16);

    Vault.Credentials saved = null;
    try {
      saved = Vault.load(this, Vault.Account.ACADEMIC);
    } catch (Exception ignored) {
    }

    card.addView(text("学号", 13, muted, true));
    EditText userIn = new EditText(this);
    userIn.setSingleLine(true);
    userIn.setHint("输入学号");
    userIn.setTextSize(15);
    if (saved != null) userIn.setText(saved.user);
    card.addView(userIn);
    gap(card, 10);

    card.addView(text("教务密码", 13, muted, true));
    EditText pwIn = new EditText(this);
    pwIn.setSingleLine(true);
    pwIn.setHint("输入教务密码");
    pwIn.setTextSize(15);
    pwIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    if (saved != null) pwIn.setText(saved.password);
    card.addView(pwIn);
    gap(card, 12);

    card.addView(text("验证码（点击图片刷新）", 13, muted, true));
    gap(card, 6);
    LinearLayout capRow = box(true);
    EditText codeIn = new EditText(this);
    codeIn.setSingleLine(true);
    codeIn.setHint("输入验证码");
    codeIn.setTextSize(16);
    grow(capRow, codeIn);
    capRow.addView(new Space(this), dp(10), 1);
    captchaImg = new ImageView(this);
    captchaImg.setBackground(round(paper, 10));
    captchaImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
    tap(captchaImg, this::loadCaptcha);
    capRow.addView(captchaImg, dp(148), dp(56));
    card.addView(capRow);
    gap(card, 6);
    captchaStatus = text("正在加载验证码…", 12, muted, false);
    card.addView(captchaStatus);
    gap(card, 10);

    CheckBox remember = new CheckBox(this);
    remember.setText("记住教务账号密码（Android Keystore 加密）");
    remember.setTextColor(muted);
    remember.setTextSize(13);
    remember.setChecked(saved != null);
    card.addView(remember);
    gap(card, 14);

    TextView submit = button("登录并同步", () -> {});
    submit.setBackground(round(blue, 14));
    submit.setTextColor(white);
    submit.setTextSize(16);
    tap(submit, () -> {
      String u = userIn.getText().toString().trim();
      String p = pwIn.getText().toString();
      String c = codeIn.getText().toString().trim();
      if (u.isEmpty() || p.isEmpty() || c.isEmpty()) {
        msg("请填写学号、密码和验证码");
        return;
      }
      try {
        if (remember.isChecked()) Vault.save(this, Vault.Account.ACADEMIC, new Vault.Credentials(u, p));
        else Vault.clear(this, Vault.Account.ACADEMIC);
      } catch (Exception ignored) {
      }
      submit.setEnabled(false);
      submit.setText("正在登录…");
      final String cid = captchaId;
      worker.execute(() -> {
        try {
          EduClient.LoginResult res = EduClient.login(u, p, cid, c);
          if (!res.ok) {
            runOnUiThread(() -> {
              submit.setEnabled(true);
              submit.setText("登录并同步");
              msg(res.message);
              loadCaptcha();
            });
            return;
          }
          runOnUiThread(() -> {
            msg("登录成功，正在同步课表、成绩和考试…");
            syncAll();
          });
        } catch (Exception e) {
          runOnUiThread(() -> {
            submit.setEnabled(true);
            submit.setText("登录并同步");
            msg("登录失败：" + (e.getMessage() == null ? "请确认 VPN 已连接" : e.getMessage()));
          });
        }
      });
    });
    card.addView(submit, -1, dp(50));
    content.addView(card);

    boolean hasCache = !eduPrefs.getString("grades", "").isEmpty() ||
        !eduPrefs.getString("exams", "").isEmpty() ||
        !eduPrefs.getString("schedule", "").isEmpty();
    if (hasCache) {
      gap(content, 12);
      content.addView(button("查看本地离线缓存", () -> renderData(tab)));
    }
    loadCaptcha();
  }

  void loadCaptcha() {
    if (captchaStatus != null) {
      captchaStatus.setText(CampusVpnService.isConnected()
          ? "正在加载验证码…"
          : "提示：当前未连接内置校园 VPN，如加载失败请先连接 VPN");
    }
    String id = String.valueOf(Math.random());
    captchaId = id;
    worker.execute(() -> {
      try {
        byte[] bytes = EduClient.fetchCaptcha(id);
        final Drawable animated;
        final Bitmap fallback;
        if (Build.VERSION.SDK_INT >= 28) {
          ImageDecoder.Source src = ImageDecoder.createSource(ByteBuffer.wrap(bytes));
          animated = ImageDecoder.decodeDrawable(src);
          fallback = null;
        } else {
          animated = null;
          fallback = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
          if (fallback == null) throw new IllegalStateException("验证码图片解码失败");
        }
        runOnUiThread(() -> {
          if (captchaImg != null && id.equals(captchaId)) {
            Drawable old = captchaImg.getDrawable();
            if (Build.VERSION.SDK_INT >= 28 && old instanceof AnimatedImageDrawable) {
              ((AnimatedImageDrawable) old).stop();
            }
            if (animated != null) {
              captchaImg.setImageDrawable(animated);
              if (Build.VERSION.SDK_INT >= 28 && animated instanceof AnimatedImageDrawable) {
                AnimatedImageDrawable gif = (AnimatedImageDrawable) animated;
                gif.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                gif.start();
              }
            } else {
              captchaImg.setImageBitmap(fallback);
            }
            captchaStatus.setText("点图片可换一张");
          }
        });
      } catch (Exception e) {
        runOnUiThread(() -> {
          if (captchaStatus != null && id.equals(captchaId)) {
            captchaStatus.setText("加载失败，点图片重试（需校园 VPN）");
          }
        });
      }
    });
  }

  void syncAll() {
    content.removeAllViews();
    content.addView(text("正在从教务系统同步课表、成绩和考试…", 15, muted, false));
    worker.execute(() -> {
      StringBuilder note = new StringBuilder();
      try {
        JSONArray sch = EduClient.fetchSchedule();
        eduPrefs.edit().putString("schedule", sch.toString()).apply();
        int wk = EduClient.fetchCurrentWeek();
        if (wk >= 1) {
          java.time.LocalDate termMonday = Term.monday(java.time.LocalDate.now()).minusWeeks(wk - 1);
          localPrefs.edit().putString("term", termMonday.toString()).apply();
        }
      } catch (Exception e) {
        note.append("课表 ");
      }
      try {
        JSONArray gr = EduClient.fetchGrades();
        eduPrefs.edit().putString("grades", gr.toString()).apply();
      } catch (Exception e) {
        note.append("成绩 ");
      }
      try {
        JSONArray ex = EduClient.fetchExams();
        eduPrefs.edit().putString("exams", ex.toString()).apply();
      } catch (Exception e) {
        note.append("考试 ");
      }
      try {
        JSONArray plan = EduClient.fetchPlan();
        eduPrefs.edit().putString("plan", plan.toString()).apply();
      } catch (Exception e) {
        note.append("方案 ");
      }
      try {
        JSONArray fail = EduClient.fetchFailing(false);
        eduPrefs.edit().putString("failing", fail.toString()).apply();
      } catch (Exception e) {
        note.append("尚不及格 ");
      }
      try {
        JSONArray failEver = EduClient.fetchFailing(true);
        eduPrefs.edit().putString("failing_ever", failEver.toString()).apply();
      } catch (Exception e) {
        note.append("曾不及格 ");
      }
      String stamp = java.time.LocalDateTime.now().format(
          java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm"));
      eduPrefs.edit().putString("sync_time", stamp).apply();
      final String failed = note.toString().trim();
      runOnUiThread(() -> {
        msg(failed.isEmpty() ? "同步完成" : "部分同步失败：" + failed);
        renderData(tab);
      });
    });
  }

  void renderData(int selected) {
    tab = selected;
    content.removeAllViews();
    scroll.scrollTo(0, 0);

    android.widget.HorizontalScrollView tabScroll = new android.widget.HorizontalScrollView(this);
    tabScroll.setHorizontalScrollBarEnabled(false);
    LinearLayout tabs = box(true);
    tabs.setBackground(round(white, 14));
    pad(tabs, 4, 4);
    String[] labels = {"课程成绩", "考试安排", "本学期课表", "培养方案", "尚不及格", "曾不及格"};
    for (int i = 0; i < labels.length; i++) {
      final int n = i;
      TextView t = button(labels[i], () -> renderData(n));
      t.setTextSize(13);
      t.setSingleLine(true);
      pad(t, 12, 7);
      if (i == tab) {
        t.setBackground(round(0xffe9efff, 11));
        t.setTextColor(blue);
      } else {
        t.setTextColor(muted);
      }
      tabs.addView(t);
    }
    tabScroll.addView(tabs);
    content.addView(tabScroll);
    gap(content, 10);
    LinearLayout metaRow = box(true);
    String stamp = eduPrefs.getString("sync_time", "");
    grow(metaRow, text(stamp.isEmpty() ? "暂无离线缓存"
                       : "离线缓存 · " + stamp + (EduClient.isLoggedIn() ? " · 已登录" : ""),
                       12, muted, false));
    TextView refresh = button("一键刷新", () -> {
      if (EduClient.isLoggedIn()) syncAll();
      else renderLogin();
    });
    refresh.setTextSize(12);
    refresh.setBackground(round(0xffe9efff, 10));
    pad(refresh, 10, 4);
    metaRow.addView(refresh);
    content.addView(metaRow);
    gap(content, 12);

    if (tab == 0) renderGrades();
    else if (tab == 1) renderExams();
    else if (tab == 2) renderSchedule();
    else if (tab == 3) renderGeneric("plan", "暂无培养方案数据，点右上角「刷新缓存」。");
    else if (tab == 4) renderGeneric("failing", "暂无尚不及格课程记录。");
    else renderGeneric("failing_ever", "暂无曾不及格课程记录。");
  }

  void renderGrades() {
    String raw = eduPrefs.getString("grades", "[]");
    try {
      JSONArray list = new JSONArray(raw);
      if (list.length() == 0) {
        empty("暂无成绩数据，点右上角「登录 / 同步」。");
        return;
      }
      for (int i = 0; i < list.length(); i++) {
        JSONObject g = list.getJSONObject(i);
        LinearLayout row = box(true);
        row.setBackground(round(white, 14));
        pad(row, 14, 12);
        LinearLayout left = box(false);
        left.addView(text(g.optString("name", "未知课程"), 15, ink, true));
        gap(left, 4);
        String sub = g.optString("term", "");
        String credit = g.optString("credit", "");
        String attr = g.optString("attr", "");
        String meta = (sub.isEmpty() ? "" : sub + " · ") +
            (credit.isEmpty() ? "" : credit + "学分 · ") + attr;
        if (!meta.trim().isEmpty()) left.addView(text(meta.trim(), 12, muted, false));
        grow(row, left);
        String score = g.optString("score", "-");
        int sc = score.contains("不及格") ? 0xffb3361e : blue;
        try {
          if (Double.parseDouble(score) < 60) sc = 0xffb3361e;
        } catch (NumberFormatException ignored) {
        }
        row.addView(text(score, 18, sc, true));
        content.addView(row);
        gap(content, 8);
      }
    } catch (Exception e) {
      empty("成绩缓存解析失败，请重新同步。");
    }
  }

  void renderExams() {
    String raw = eduPrefs.getString("exams", "[]");
    try {
      JSONArray list = new JSONArray(raw);
      if (list.length() == 0) {
        empty("暂无考试安排。");
        return;
      }
      for (int i = 0; i < list.length(); i++) {
        JSONObject ex = list.getJSONObject(i);
        LinearLayout row = box(false);
        row.setBackground(round(white, 14));
        pad(row, 14, 12);
        row.addView(text(ex.optString("Bmkcm", ex.optString("Bmkch", "课程")), 15, ink, true));
        gap(row, 5);
        boolean masked = "1".equals(ex.optString("Sfpb"));
        String date = masked ? "暂未公布" : ex.optString("Ksrq", "待定");
        String place = masked ? "暂未公布" : ex.optString("Ksdd", "待定");
        row.addView(text("时间：" + date, 13, "1".equals(ex.optString("Sfyks")) ? 0xffb3361e : blue, false));
        gap(row, 3);
        row.addView(text("地点：" + place, 13, muted, false));
        content.addView(row);
        gap(content, 8);
      }
    } catch (Exception e) {
      empty("考试缓存解析失败，请重新同步。");
    }
  }

  void renderSchedule() {
    String raw = eduPrefs.getString("schedule", "[]");
    try {
      JSONArray list = new JSONArray(raw);
      if (list.length() == 0) {
        empty("暂无课表数据，点右上角「登录 / 同步」。");
        return;
      }
      TextView importBtn = button("一键导入 " + list.length() + " 条到 App 课表", () -> importSchedule(list));
      importBtn.setBackground(round(blue, 14));
      importBtn.setTextColor(white);
      importBtn.setTextSize(15);
      content.addView(importBtn, -1, dp(48));
      gap(content, 12);
      String[] days = {"一", "二", "三", "四", "五", "六", "日"};
      for (int i = 0; i < list.length(); i++) {
        JSONObject c = list.getJSONObject(i);
        int xq = c.optInt("Skxq", 1);
        String dayName = xq >= 1 && xq <= 7 ? "周" + days[xq - 1] : "未知";
        String jc = EduClient.periodStart(c.optInt("Skjc", 1));
        LinearLayout row = box(false);
        row.setBackground(round(white, 14));
        pad(row, 14, 12);
        row.addView(text(c.optString("Kcm", "课程"), 15, ink, true));
        gap(row, 4);
        row.addView(text(String.format(Locale.ROOT, "%s %s · %s · %s",
            dayName, jc, c.optString("Dd", ""), c.optString("Zcsm", "")), 13, muted, false));
        content.addView(row);
        gap(content, 8);
      }
    } catch (Exception e) {
      empty("课表缓存解析失败，请重新同步。");
    }
  }

  void importSchedule(JSONArray list) {
    Set<String> courses = new HashSet<>(localPrefs.getStringSet("courses", new HashSet<>()));
    int added = 0;
    for (int i = 0; i < list.length(); i++) {
      JSONObject c = list.optJSONObject(i);
      if (c == null) continue;
      int day = c.optInt("Skxq", 1) - 1;
      if (day < 0 || day > 6) continue;
      String time = EduClient.periodStart(c.optInt("Skjc", 1));
      String name = c.optString("Kcm", "").trim();
      String room = c.optString("Dd", "").trim();
      String zcsm = c.optString("Zcsm", "");
      int pattern = zcsm.contains("单") ? 1 : zcsm.contains("双") ? 2 : 0;
      if (name.isEmpty()) continue;
      JSONArray entry = new JSONArray().put(day).put(time).put(name).put(room).put(pattern);
      if (courses.add(entry.toString())) added++;
    }
    localPrefs.edit().putStringSet("courses", courses).apply();
    msg("已导入 " + added + " 门课程到 App 课表");
  }

  void renderGeneric(String key, String emptyText) {
    String raw = eduPrefs.getString(key, "[]");
    try {
      JSONArray list = new JSONArray(raw);
      if (list.length() == 0) {
        empty(emptyText);
        return;
      }
      for (int i = 0; i < list.length(); i++) {
        JSONObject item = list.getJSONObject(i);
        LinearLayout row = box(false);
        row.setBackground(round(white, 14));
        pad(row, 14, 12);
        String title = item.optString("title", item.optString("Kcm", item.optString("kcm", "课程")));
        String detail = item.optString("detail", "");
        if (detail.isEmpty()) {
          String kch = item.optString("Kch", item.optString("kch", ""));
          String cj = item.optString("Kccj", item.optString("cj", ""));
          detail = (kch.isEmpty() ? "" : kch + " · ") + cj;
        }
        row.addView(text(title, 15, ink, true));
        if (!detail.trim().isEmpty()) {
          gap(row, 4);
          row.addView(text(detail.trim(), 12, muted, false));
        }
        content.addView(row);
        gap(content, 8);
      }
    } catch (Exception e) {
      empty("缓存解析失败，请重新刷新。");
    }
  }

  void empty(String text) {
    TextView v = text(text, 14, muted, false);
    v.setGravity(Gravity.CENTER);
    v.setBackground(round(white, 16));
    pad(v, 16, 36);
    content.addView(v);
  }
}
