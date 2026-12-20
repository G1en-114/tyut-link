package cn.tyutlink.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

abstract class Base extends Activity {
  static final int ink = 0xff152448, blue = 0xff3156d6, muted = 0xff586984,
                   paper = 0xfff3f6fc, white = Color.WHITE;
  LinearLayout root;
  int dp(float v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }
  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    root = box(false);
    root.setBackgroundColor(paper);
    getWindow().setStatusBarColor(paper);
    getWindow().setNavigationBarColor(white);
    getWindow().getDecorView().setSystemUiVisibility(
        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
        View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR |
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    root.setOnApplyWindowInsetsListener((v, i) -> {
      v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(),
                   i.getSystemWindowInsetRight(),
                   i.getSystemWindowInsetBottom());
      return i;
    });
    setContentView(root);
  }
  LinearLayout box(boolean row) {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    if (row)
      v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }
  GradientDrawable round(int color, int radius) {
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(radius));
    bg.setColor(color);
    return bg;
  }
  void pad(View v, int x, int y) { v.setPadding(dp(x), dp(y), dp(x), dp(y)); }
  TextView text(String s, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    if (bold)
      t.setTypeface(Typeface.DEFAULT_BOLD);
    t.setIncludeFontPadding(false);
    t.setGravity(Gravity.CENTER_VERTICAL);
    return t;
  }
  TextView button(String s, Runnable action) {
    TextView t = text(s, 14, blue, true);
    t.setGravity(Gravity.CENTER);
    pad(t, 10, 10);
    t.setMinHeight(dp(46));
    tap(t, action);
    return t;
  }
  void tap(View v, Runnable fn) {
    v.setFocusable(true);
    v.setOnClickListener(x -> fn.run());
    v.setForeground(new RippleDrawable(
        android.content.res.ColorStateList.valueOf(0x263859da), null,
        round(white, 14)));
  }
  void gap(LinearLayout parent, int height) {
    parent.addView(new Space(this), -1, dp(height));
  }
  void grow(LinearLayout parent, View v) {
    boolean row = parent.getOrientation() == LinearLayout.HORIZONTAL;
    parent.addView(
        v, new LinearLayout.LayoutParams(row ? 0 : -1, row ? -2 : 0, 1));
  }
  void msg(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
