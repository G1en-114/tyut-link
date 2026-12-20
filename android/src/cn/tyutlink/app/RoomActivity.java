package cn.tyutlink.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.Spinner;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class RoomActivity extends Base {
  private static final String[] CAMPUS_IDS = {"08", "01", "02", ""};
  private static final String[] CAMPUS_NAMES = {"明向校区", "迎西校区", "虎峪校区", "全部校区"};
  private static final String[] DAYS = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

  final ExecutorService worker = Executors.newSingleThreadExecutor();
  final List<String> buildingIds = new ArrayList<>();
  final List<String> buildingNames = new ArrayList<>();
  ArrayAdapter<String> buildingAdapter;
  LinearLayout results;
  TextView summary;
  Spinner campusSp, buildingSp, weekSp, daySp, startSp, endSp;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    LinearLayout bar = box(true);
    bar.setBackgroundColor(white);
    pad(bar, 4, 4);
    TextView back = button("‹", this::finish);
    back.setTextSize(22);
    bar.addView(back, dp(42), dp(46));
    LinearLayout titles = box(false);
    pad(titles, 4, 0);
    titles.addView(text("空闲教室查询", 16, ink, true));
    titles.addView(text(CampusVpnService.isConnected() ? "校园 VPN 已连接" : "需校园 VPN 或校内网",
                        11, CampusVpnService.isConnected() ? 0xff0d8a59 : muted, false));
    grow(bar, titles);
    bar.addView(button("网页版", () -> EduActivity.openPortalPath(this, "/Tschedule/Zhcx/KxJasIndex")));
    root.addView(bar);

    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    LinearLayout page = box(false);
    pad(page, 16, 16);
    scroll.addView(page);
    grow(root, scroll);

    LinearLayout filter = box(false);
    filter.setBackground(round(white, 18));
    pad(filter, 16, 14);

    // Row 1: Campus + Building
    LinearLayout r1 = box(true);
    campusSp = spinner(CAMPUS_NAMES);
    buildingIds.add("");
    buildingNames.add("全部教学楼");
    buildingSp = new Spinner(this);
    buildingAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, buildingNames);
    buildingSp.setAdapter(buildingAdapter);
    r1.addView(campusSp, new LinearLayout.LayoutParams(0, dp(44), 1));
    r1.addView(new Space(this), dp(8), 1);
    r1.addView(buildingSp, new LinearLayout.LayoutParams(0, dp(44), 1));
    filter.addView(r1);
    gap(filter, 8);

    // Row 2: Week + Day
    String[] weeks = new String[24];
    for (int i = 0; i < 24; i++) weeks[i] = "第" + (i + 1) + "周";
    weekSp = spinner(weeks);
    SharedPreferences local = getSharedPreferences("local", MODE_PRIVATE);
    String termKey = local.getString("term", null);
    if (termKey != null) {
      int wk = Term.week(LocalDate.parse(termKey), LocalDate.now());
      if (wk >= 1 && wk <= 24) weekSp.setSelection(wk - 1);
    }
    daySp = spinner(DAYS);
    daySp.setSelection(LocalDate.now().getDayOfWeek().getValue() - 1);
    LinearLayout r2 = box(true);
    r2.addView(weekSp, new LinearLayout.LayoutParams(0, dp(44), 1));
    r2.addView(new Space(this), dp(8), 1);
    r2.addView(daySp, new LinearLayout.LayoutParams(0, dp(44), 1));
    filter.addView(r2);
    gap(filter, 8);

    // Row 3: Start period + End period
    String[] periods = new String[11];
    for (int i = 0; i < 11; i++) periods[i] = "第" + (i + 1) + "节";
    startSp = spinner(periods);
    endSp = spinner(periods);
    startSp.setSelection(0);
    endSp.setSelection(1);
    LinearLayout r3 = box(true);
    r3.addView(text("节次", 13, muted, true));
    r3.addView(new Space(this), dp(8), 1);
    r3.addView(startSp, new LinearLayout.LayoutParams(0, dp(44), 1));
    r3.addView(text("至", 13, muted, false));
    r3.addView(endSp, new LinearLayout.LayoutParams(0, dp(44), 1));
    filter.addView(r3);
    gap(filter, 12);

    TextView queryBtn = button("查询空教室", this::query);
    queryBtn.setBackground(round(blue, 14));
    queryBtn.setTextColor(white);
    queryBtn.setTextSize(15);
    filter.addView(queryBtn, -1, dp(46));
    page.addView(filter);
    gap(page, 14);

    summary = text("选择校区、周次和节次后点击查询（需先登录教务）。", 13, muted, false);
    page.addView(summary);
    gap(page, 10);

    results = box(false);
    page.addView(results);

    campusSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
        loadBuildings(CAMPUS_IDS[pos]);
      }
      public void onNothingSelected(AdapterView<?> parent) {}
    });
  }

  Spinner spinner(String[] items) {
    Spinner s = new Spinner(this);
    s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
    return s;
  }

  void loadBuildings(String xqh) {
    if (!EduClient.isLoggedIn() || xqh.isEmpty()) return;
    worker.execute(() -> {
      try {
        JSONArray rows = EduClient.fetchBuildings(xqh);
        runOnUiThread(() -> {
          buildingIds.clear();
          buildingNames.clear();
          buildingIds.add("");
          buildingNames.add("全部教学楼");
          for (int i = 0; i < rows.length(); i++) {
            JSONObject b = rows.optJSONObject(i);
            if (b == null) continue;
            buildingIds.add(b.optString("Jxlh", ""));
            buildingNames.add(b.optString("Jxlm", ""));
          }
          buildingAdapter.notifyDataSetChanged();
          buildingSp.setSelection(0);
        });
      } catch (Exception ignored) {
      }
    });
  }

  void query() {
    if (!EduClient.isLoggedIn()) {
      msg("请先登录教务系统");
      startActivity(new Intent(this, EduActivity.class).putExtra("auto_refresh", true));
      return;
    }
    int zc = weekSp.getSelectedItemPosition() + 1;
    int xq = daySp.getSelectedItemPosition() + 1;
    int ks = startSp.getSelectedItemPosition() + 1;
    int js = Math.max(ks, endSp.getSelectedItemPosition() + 1);
    String xqh = CAMPUS_IDS[campusSp.getSelectedItemPosition()];
    int bi = buildingSp.getSelectedItemPosition();
    String jxlh = bi >= 0 && bi < buildingIds.size() ? buildingIds.get(bi) : "";

    summary.setText("正在查询空教室…");
    results.removeAllViews();
    worker.execute(() -> {
      try {
        JSONArray rows = EduClient.fetchFreeRooms(zc, xq, ks, js, xqh, jxlh);
        runOnUiThread(() -> showResults(rows));
      } catch (Exception e) {
        runOnUiThread(() -> summary.setText("查询失败：" + (e.getMessage() == null ? "请检查网络或重新登录教务" : e.getMessage())));
      }
    });
  }

  void showResults(JSONArray rows) {
    results.removeAllViews();
    if (rows.length() == 0) {
      summary.setText("当前时段没有查到空闲教室。");
      return;
    }
    summary.setText("共找到 " + rows.length() + " 间空闲教室");
    for (int i = 0; i < rows.length(); i++) {
      JSONObject r = rows.optJSONObject(i);
      if (r == null) continue;
      LinearLayout card = box(true);
      card.setBackground(round(white, 14));
      pad(card, 14, 12);
      LinearLayout left = box(false);
      left.addView(text(r.optString("Jasm", "教室"), 16, ink, true));
      gap(left, 4);
      left.addView(text(r.optString("Jxlm", "") + " · " + r.optString("Xqm", "") +
          (r.optString("Jslx", "").isEmpty() ? "" : " · " + r.optString("Jslx", "")),
          12, muted, false));
      grow(card, left);
      String seats = r.optString("Skzws", "");
      if (!seats.isEmpty()) {
        TextView badge = text(seats + " 座", 12, blue, true);
        badge.setBackground(round(0xffeaf0ff, 10));
        badge.setGravity(Gravity.CENTER);
        pad(badge, 9, 4);
        card.addView(badge);
      }
      results.addView(card);
      gap(results, 8);
    }
  }

  @Override
  public void finish() {
    super.finish();
    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
  }

  @Override
  public void onDestroy() {
    worker.shutdownNow();
    super.onDestroy();
  }
}
