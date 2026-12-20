package cn.tyutlink.app;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import org.json.JSONObject;

public class Portal extends Base {
  WebView web;
  TextView titleView, badgeView, errorBar, retryHint, fillBtn;
  ProgressBar progress;
  String blockedNote;
  boolean isAcademic, isCas;

  static boolean isCasHost(Uri u) {
    return u != null && "cas.tyut.edu.cn".equalsIgnoreCase(u.getHost());
  }

  static boolean isCampusHost(Uri u) {
    if (u == null || u.getHost() == null) return false;
    String h = u.getHost().toLowerCase(java.util.Locale.ROOT);
    return "192.168.200.100".equals(h) || "219.226.102.176".equals(h) ||
        h.equals("tyut.edu.cn") || h.endsWith(".tyut.edu.cn") ||
        h.equals("chaoxing.com") || h.endsWith(".chaoxing.com");
  }

  static boolean isAcademicHost(Uri u) {
    return u != null && "192.168.200.100".equals(u.getHost());
  }

  static boolean permitted(Uri u) {
    return u != null && u.getUserInfo() == null && u.getHost() != null &&
        ("https".equals(u.getScheme()) ||
         ("http".equals(u.getScheme()) && isCampusHost(u)));
  }

  static boolean looksLikeCaptcha(Uri u) {
    if (u == null) return false;
    String s = u.toString().toLowerCase(java.util.Locale.ROOT);
    return s.contains("captcha") || s.contains("validate") ||
        s.contains("checkcode") || s.contains("verify") ||
        s.contains("authcode") || s.contains("rand") ||
        s.contains("yzm") || s.contains("img");
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    Uri url = getIntent().getData();
    if (!permitted(url)) {
      finish();
      return;
    }
    isAcademic = isAcademicHost(url);
    isCas = isCasHost(url);

    // Compact rounded header bar
    LinearLayout row = box(true);
    row.setBackgroundColor(white);
    pad(row, 4, 4);
    TextView back = button("‹", this::onBackPressed);
    back.setTextSize(22);
    row.addView(back, dp(42), dp(46));

    LinearLayout meta = box(false);
    pad(meta, 4, 0);
    titleView = text(url.getHost(), 15, ink, true);
    titleView.setSingleLine(true);
    titleView.setEllipsize(TextUtils.TruncateAt.END);
    meta.addView(titleView);
    badgeView = text(statusLine(url), 11,
                     CampusVpnService.isConnected() ? 0xff0d8a59 : muted, false);
    badgeView.setSingleLine(true);
    meta.addView(badgeView);
    grow(row, meta);

    if (isAcademic || isCas) {
      fillBtn = button("填入账号", this::fillSavedAccount);
      fillBtn.setTextSize(13);
      pad(fillBtn, 8, 8);
      row.addView(fillBtn);
    }

    TextView reload = button("刷新", () -> reloadFresh(false));
    reload.setTextSize(13);
    pad(reload, 8, 8);
    reload.setOnLongClickListener(v -> {
      reloadFresh(true);
      return true;
    });
    row.addView(reload);

    TextView close = button("关闭", this::finish);
    close.setTextSize(13);
    pad(close, 8, 8);
    row.addView(close);
    root.addView(row);

    progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    progress.setProgressTintList(android.content.res.ColorStateList.valueOf(blue));
    root.addView(progress, -1, dp(3));

    // Inline error banner for main-frame errors
    errorBar = text("", 13, 0xff983e19, false);
    errorBar.setBackgroundColor(0xfffff2ec);
    pad(errorBar, 14, 10);
    errorBar.setVisibility(View.GONE);
    root.addView(errorBar);

    // Subtle retry bar for failed captcha/subresources
    retryHint = text("", 13, blue, true);
    retryHint.setBackgroundColor(0xffeaf0ff);
    retryHint.setGravity(Gravity.CENTER_VERTICAL);
    pad(retryHint, 14, 10);
    retryHint.setVisibility(View.GONE);
    tap(retryHint, () -> reloadFresh(true));
    root.addView(retryHint);

    web = new WebView(this);
    grow(root, web);

    CookieManager cm = CookieManager.getInstance();
    cm.setAcceptCookie(true);
    cm.setAcceptThirdPartyCookies(web, true);

    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setDatabaseEnabled(true);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setLoadsImagesAutomatically(true);
    s.setBlockNetworkImage(false);
    // Allow legacy HTTP captcha/images inside campus pages (especially over VPN).
    s.setMixedContentMode(isCampusHost(url)
        ? WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        : WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    // Avoid "; wv" token which confuses older university portals/captcha handlers.
    String ua = s.getUserAgentString();
    if (ua != null) {
      s.setUserAgentString(ua.replace("; wv", ""));
    }
    if (isAcademic) {
      s.setCacheMode(WebSettings.LOAD_NO_CACHE);
    }
    s.setUseWideViewPort(true);
    s.setLoadWithOverviewMode(true);
    s.setBuiltInZoomControls(true);
    s.setDisplayZoomControls(false);

    web.setWebChromeClient(new WebChromeClient() {
      @Override
      public void onProgressChanged(WebView view, int value) {
        progress.setProgress(value);
        progress.setVisibility(value == 100 ? View.INVISIBLE : View.VISIBLE);
      }

      @Override
      public void onReceivedTitle(WebView view, String title) {
        if (title != null && !title.trim().isEmpty()) {
          titleView.setText(title.trim());
        }
      }
    });

    web.setWebViewClient(new WebViewClient() {
      @Override
      public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
        Uri target = req.getUrl();
        boolean block = !permitted(target) ||
            ("http".equals(target.getScheme()) && !"http".equals(url.getScheme()) && !isCampusHost(target));
        if (block && req.isForMainFrame()) {
          msg("已拦截不支持的链接：" + (target.getHost() == null ? "" : target.getHost()));
        }
        return block;
      }

      @Override
      public void onPageStarted(WebView v, String address, Bitmap icon) {
        blockedNote = null;
        Uri current = Uri.parse(address);
        isCas = isCasHost(current);
        isAcademic = isAcademicHost(current);
        if (fillBtn != null) {
          fillBtn.setVisibility(isAcademic || isCas ? View.VISIBLE : View.GONE);
        }
        badgeView.setText(statusLine(current));
        badgeView.setTextColor(CampusVpnService.isConnected() ? 0xff0d8a59 : muted);
        errorBar.setVisibility(View.GONE);
        retryHint.setVisibility(View.GONE);
      }

      @Override
      public void onPageFinished(WebView v, String address) {
        CookieManager.getInstance().flush();
        if (isAcademic) {
          injectMobileAdaptation(v);
        }
      }

      @Override
      public void onReceivedError(WebView v, WebResourceRequest request,
                                  WebResourceError failure) {
        if (request.isForMainFrame()) {
          errorBar.setText("未能连接页面，请确认校园 VPN 已连接后点「刷新」。");
          errorBar.setVisibility(View.VISIBLE);
        } else if (looksLikeCaptcha(request.getUrl())) {
          showRetry("验证码图片加载失败，点此清缓存重试");
        }
      }

      @Override
      public void onReceivedHttpError(WebView v, WebResourceRequest request,
                                      WebResourceResponse errorResponse) {
        if (!request.isForMainFrame() && looksLikeCaptcha(request.getUrl()) &&
            errorResponse != null && errorResponse.getStatusCode() >= 400) {
          showRetry("验证码响应异常（HTTP " + errorResponse.getStatusCode() + "），点此重试");
        }
      }

      @Override
      public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
        Uri target = req.getUrl();
        if (isCampusHost(url) && target != null && "http".equals(target.getScheme()) &&
            !isCampusHost(target) && looksLikeCaptcha(target)) {
          blockedNote = target.getHost() + (target.getPort() > 0 ? ":" + target.getPort() : "");
          final String shown = blockedNote;
          runOnUiThread(() -> showRetry("检测到外部 HTTP 图片被拦截：" + shown + "（点此重试）"));
        }
        return super.shouldInterceptRequest(view, req);
      }
    });

    web.loadUrl(url.toString());
  }

  void injectMobileAdaptation(WebView v) {
    String js = "(function(){" +
        "try{" +
        "var mv=document.querySelector('meta[name=viewport]');" +
        "if(!mv){mv=document.createElement('meta');mv.name='viewport';document.head.appendChild(mv);}" +
        "mv.content='width=device-width,initial-scale=1.0,maximum-scale=3.0,user-scalable=yes';" +
        "if(!document.getElementById('tyutlink-mobile-css')){" +
        "var st=document.createElement('style');st.id='tyutlink-mobile-css';" +
        "st.textContent='body{font-family:sans-serif!important;font-size:13px!important;background:#f4f6fb!important;margin:0!important;padding:8px!important;}" +
        ".container,.container-fluid,.wrapper,.content,.panel{width:100%!important;max-width:100%!important;padding:6px!important;box-sizing:border-box!important;}" +
        "select,input[type=text],input[type=password],input[type=search],.form-control{min-height:36px!important;font-size:14px!important;border-radius:8px!important;max-width:100%!important;margin:3px 0!important;}" +
        "button,.btn,input[type=submit],input[type=button]{min-height:36px!important;font-size:13px!important;border-radius:8px!important;padding:4px 12px!important;}" +
        ".bootstrap-table .fixed-table-container{overflow-x:auto!important;-webkit-overflow-scrolling:touch!important;}" +
        "table{font-size:12px!important;border-collapse:collapse!important;background:#fff!important;}" +
        "th,td{padding:6px 8px!important;white-space:nowrap!important;}" +
        ".tyut-scroll{width:100%!important;overflow-x:auto!important;-webkit-overflow-scrolling:touch!important;border-radius:10px!important;background:#fff!important;margin:6px 0!important;}';" +
        "document.head.appendChild(st);}" +
        "document.querySelectorAll('table').forEach(function(tb){" +
        "if(tb.parentElement&&!tb.parentElement.classList.contains('tyut-scroll')&&!tb.parentElement.classList.contains('fixed-table-body')){" +
        "var w=document.createElement('div');w.className='tyut-scroll';tb.parentNode.insertBefore(w,tb);w.appendChild(tb);}});" +
        "}catch(e){}})();";
    v.evaluateJavascript(js, null);
  }

  String statusLine(Uri current) {
    String prefix = CampusVpnService.isConnected() ? "校园 VPN · " : "";
    String scheme = "http".equals(current.getScheme()) ? "HTTP · " : "";
    return prefix + scheme + (current.getHost() == null ? "" : current.getHost());
  }

  void showRetry(String message) {
    retryHint.setText(message);
    retryHint.setVisibility(View.VISIBLE);
  }

  void reloadFresh(boolean clearCache) {
    if (web == null) return;
    errorBar.setVisibility(View.GONE);
    retryHint.setVisibility(View.GONE);
    if (clearCache) {
      web.clearCache(true);
      msg("已清缓存并重新加载");
    }
    CookieManager.getInstance().flush();
    web.reload();
  }

  void fillSavedAccount() {
    Vault.Account account = isCas ? Vault.Account.CAS : Vault.Account.ACADEMIC;
    Vault.Credentials cred;
    try {
      cred = Vault.load(this, account);
    } catch (Exception e) {
      msg("读取已存账号失败");
      return;
    }
    if (cred == null) {
      new AlertDialog.Builder(this)
          .setTitle("尚未保存" + account.title + "账号")
          .setMessage("请先到「我的 → 独立账号管理 → " + account.title + "」保存账号密码，然后即可一键填入。")
          .setPositiveButton("知道了", null)
          .show();
      return;
    }
    String u = JSONObject.quote(cred.user);
    String p = JSONObject.quote(cred.password);
    String js = "(function(){" +
        "var u=" + u + ",p=" + p + ",n=0;" +
        "var un=document.getElementById('un'),pd=document.getElementById('pd');" +
        "if(un&&pd){un.value=u;pd.value=p;un.dispatchEvent(new Event('input',{bubbles:true}));pd.dispatchEvent(new Event('input',{bubbles:true}));return 2;}" +
        "var ins=document.querySelectorAll('input');" +
        "for(var i=0;i<ins.length;i++){" +
        "var el=ins[i],t=(el.type||'text').toLowerCase();" +
        "var k=((el.name||'')+' '+(el.id||'')+' '+(el.placeholder||'')).toLowerCase();" +
        "if(t==='password'){el.value=p;el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));n++;}" +
        "else if((t==='text'||t==='number')&&(k.indexOf('user')>=0||k.indexOf('name')>=0||k.indexOf('account')>=0||k.indexOf('zjh')>=0||k.indexOf('xh')>=0||k.indexOf('un')===0)){" +
        "el.value=u;el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));n++;}" +
        "}return n;})();";
    web.evaluateJavascript(js, value -> {
      if ("0".equals(value) || value == null) {
        msg("未识别到登录输入框");
      } else {
        msg("已填入" + account.title + "账号密码，请手动确认登录");
      }
    });
  }

  @Override
  public void finish() {
    super.finish();
    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
  }

  @Override
  public void onBackPressed() {
    if (web != null && web.canGoBack())
      web.goBack();
    else
      finish();
  }

  @Override
  public void onPause() {
    CookieManager.getInstance().flush();
    super.onPause();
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
