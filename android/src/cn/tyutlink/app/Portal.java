package cn.tyutlink.app;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class Portal extends Base {
  WebView web;
  static boolean permitted(Uri u) {
    return u != null && u.getUserInfo() == null && u.getHost() != null &&
        ("https".equals(u.getScheme()) ||
         ("http".equals(u.getScheme()) &&
          "192.168.200.100".equals(u.getHost()) &&
          (u.getPort() == -1 || u.getPort() == 80)));
  }
  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    Uri url = getIntent().getData();
    if (!permitted(url)) {
      finish();
      return;
    }
    LinearLayout row = box(true);
    row.addView(button("‹ 返回", this::onBackPressed));
    TextView host = text(url.getHost(), 13, ink, true);
    host.setSingleLine(true);
    grow(row, host);
    row.addView(button("刷新", () -> web.reload()));
    row.addView(button("关闭", this::finish));
    root.addView(row);
    TextView error = text("", 14, 0xff983e19, false);
    pad(error, 14, 8);
    error.setVisibility(View.GONE);
    root.addView(error);
    ProgressBar progress =
        new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    root.addView(progress, -1, dp(3));
    web = new WebView(this);
    grow(root, web);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    s.setUseWideViewPort(true);
    s.setLoadWithOverviewMode(true);
    s.setBuiltInZoomControls(true);
    s.setDisplayZoomControls(false);
    web.setWebChromeClient(new WebChromeClient() {
      public void onProgressChanged(WebView view, int value) {
        progress.setProgress(value);
        progress.setVisibility(value == 100 ? View.INVISIBLE : View.VISIBLE);
      }
    });
    web.setWebViewClient(new WebViewClient() {
      public boolean shouldOverrideUrlLoading(WebView v,
                                              WebResourceRequest req) {
        Uri target = req.getUrl();
        boolean block =
            !permitted(target) || ("http".equals(target.getScheme()) &&
                                   !"http".equals(url.getScheme()));
        if (block && req.isForMainFrame())
          msg("已拦截不支持的链接");
        return block;
      }
      public void onPageStarted(WebView v, String address, Bitmap icon) {
        Uri current = Uri.parse(address);
        host.setText(("http".equals(current.getScheme()) ? "HTTP · " : "") +
                     current.getHost());
        error.setVisibility(View.GONE);
      }
      public void onReceivedError(WebView v, WebResourceRequest request,
                                  WebResourceError failure) {
        if (request.isForMainFrame()) {
          error.setText("未能连接，请检查网络或校园 VPN 后刷新。");
          error.setVisibility(View.VISIBLE);
        }
      }
    });
    web.loadUrl(url.toString());
  }
  @Override
  public void onBackPressed() {
    if (web != null && web.canGoBack())
      web.goBack();
    else
      finish();
  }
  @Override
  public void onDestroy() {
    if (web != null) {
      root.removeView(web);
      web.destroy();
    }
    super.onDestroy();
  }
}
