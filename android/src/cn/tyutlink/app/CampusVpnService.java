package cn.tyutlink.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import org.infradead.libopenconnect.LibOpenConnect;

public class CampusVpnService extends VpnService {
  public static final String ACTION_CONNECT = "cn.tyutlink.app.VPN_CONNECT";
  public static final String ACTION_DISCONNECT = "cn.tyutlink.app.VPN_DISCONNECT";
  public static final String EXTRA_GATEWAY = "gateway";
  public static final String EXTRA_METHOD = "method";
  public static final String EXTRA_USER = "user";
  public static final String EXTRA_PASSWORD = "password";

  public static final String[] GATEWAYS = {"vpn1.tyut.edu.cn", "vpn3.tyut.edu.cn"};
  public static final String DEFAULT_METHOD = "ldap_teacher";

  private static final String CHANNEL_ID = "campus_vpn";
  private static final int NOTIFICATION_ID = 1001;
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final Set<Runnable> LISTENERS = new CopyOnWriteArraySet<>();

  public enum State {
    DISCONNECTED("未连接"),
    CONNECTING("正在连接"),
    CONNECTED("已连接"),
    DISCONNECTING("正在断开"),
    ERROR("连接失败");
    final String label;
    State(String label) { this.label = label; }
  }

  private static volatile State currentState = State.DISCONNECTED;
  private static volatile String currentGateway = GATEWAYS[0];
  private static volatile String currentMessage = "";
  private static volatile long connectedAt = 0L;

  public static State state() { return currentState; }
  public static String gateway() { return currentGateway; }
  public static String message() { return currentMessage; }
  public static long connectedAt() { return connectedAt; }
  public static boolean isConnected() { return currentState == State.CONNECTED; }
  public static boolean isActive() {
    return currentState == State.CONNECTING || currentState == State.CONNECTED;
  }

  public static void addListener(Runnable r) { LISTENERS.add(r); }
  public static void removeListener(Runnable r) { LISTENERS.remove(r); }

  private static void publish(State state, String gateway, String msg) {
    currentState = state;
    if (gateway != null && !gateway.isEmpty()) currentGateway = gateway;
    currentMessage = msg == null ? "" : msg;
    if (state == State.CONNECTED) {
      if (connectedAt == 0L) connectedAt = System.currentTimeMillis();
    } else if (state == State.DISCONNECTED || state == State.ERROR) {
      connectedAt = 0L;
    }
    MAIN.post(() -> {
      for (Runnable r : LISTENERS) r.run();
    });
  }

  static boolean validGateway(String gateway) {
    for (String g : GATEWAYS) if (g.equals(gateway)) return true;
    return false;
  }

  private final Object lock = new Object();
  private volatile LibOpenConnect client;
  private volatile ParcelFileDescriptor tun;
  private volatile Thread worker;
  private volatile boolean stopRequested;
  private volatile String lastError;

  @Override
  public void onCreate() {
    super.onCreate();
    ensureChannel();
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    if (intent == null || ACTION_DISCONNECT.equals(intent.getAction())) {
      stopVpn(State.DISCONNECTED, "");
      return START_NOT_STICKY;
    }
    if (!ACTION_CONNECT.equals(intent.getAction())) {
      return START_NOT_STICKY;
    }
    String gateway = intent.getStringExtra(EXTRA_GATEWAY);
    if (!validGateway(gateway)) gateway = GATEWAYS[0];
    String method = intent.getStringExtra(EXTRA_METHOD);
    if (method == null || method.trim().isEmpty()) method = DEFAULT_METHOD;
    else method = method.trim();
    String user = intent.getStringExtra(EXTRA_USER);
    String password = intent.getStringExtra(EXTRA_PASSWORD);
    if (user == null || user.trim().isEmpty() || password == null || password.isEmpty()) {
      publish(State.ERROR, gateway, "请先填写 VPN 账号和密码");
      stopSelf();
      return START_NOT_STICKY;
    }
    startForeground(NOTIFICATION_ID, notification("正在连接 " + gateway + "…"));
    startVpn(gateway, method, user.trim(), password);
    return START_NOT_STICKY;
  }

  @Override
  public void onRevoke() {
    stopVpn(State.DISCONNECTED, "系统已断开 VPN 连接");
    super.onRevoke();
  }

  @Override
  public void onDestroy() {
    stopVpn(State.DISCONNECTED, "");
    super.onDestroy();
  }

  private void startVpn(String gateway, String method, String user, String password) {
    stopWorkerOnly();
    stopRequested = false;
    lastError = null;
    publish(State.CONNECTING, gateway, "正在建立加密通道…");
    Thread t = new Thread(() -> runSession(gateway, method, user, password), "tyut-vpn");
    worker = t;
    t.start();
  }

  private void runSession(String gateway, String method, String user, String password) {
    LibOpenConnect oc = null;
    ParcelFileDescriptor pfd = null;
    final int[] authAttempts = {0};
    try {
      File caFile = ensureCaFile();
      oc = new LibOpenConnect("OpenConnect VPN Agent (TYUT Link)") {
        @Override
        public int onProcessAuthForm(AuthForm authForm) {
          if (authForm == null) return OC_FORM_RESULT_ERR;
          authAttempts[0]++;
          if (authAttempts[0] > 1) {
            lastError = "认证失败，请检查账号、密码或认证方式（" + method + "）";
            return OC_FORM_RESULT_CANCELLED;
          }
          for (FormOpt opt : authForm.opts) {
            if (opt.name == null) continue;
            if ("method".equals(opt.name) || opt == authForm.authgroupOpt) {
              opt.value = method;
            } else if ("uname".equals(opt.name) || "username".equals(opt.name)) {
              opt.value = user;
            } else if ("pwd".equals(opt.name) || "password".equals(opt.name)) {
              opt.value = password;
            }
          }
          return OC_FORM_RESULT_OK;
        }

        @Override
        public int onValidatePeerCert(String msg) {
          lastError = "网关证书校验未通过，已中止连接";
          return -1;
        }

        @Override
        public void onProtectSocket(int fd) {
          if (!protect(fd)) {
            lastError = "无法保护 VPN 底层套接字";
          }
        }

        @Override
        public void onProgress(int level, String msg) {
          if (level == PRG_ERR && msg != null && !msg.trim().isEmpty()) {
            String safe = sanitize(msg, password);
            if (lastError == null) lastError = safe;
          }
        }

        @Override
        public void onReconnected() {
          publish(State.CONNECTED, gateway, "已自动重连");
          updateNotification("已连接 · " + gateway);
        }
      };

      synchronized (lock) {
        if (stopRequested) return;
        client = oc;
      }

      oc.setLogLevel(LibOpenConnect.PRG_INFO);
      if (oc.setProtocol("array") != 0) {
        throw new IOException("当前原生库不支持 Array 协议");
      }
      oc.setSystemTrust(false);
      oc.setCAFile(caFile.getAbsolutePath());
      if (oc.parseURL("https://" + gateway) != 0) {
        throw new IOException("VPN 网关地址无效");
      }

      int rc = oc.obtainCookie();
      if (stopRequested) return;
      if (rc != 0) {
        throw new IOException(lastError != null ? lastError : "登录失败，请检查账号密码或网络");
      }

      publish(State.CONNECTING, gateway, "认证成功，正在创建隧道…");
      rc = oc.makeCSTPConnection();
      if (stopRequested) return;
      if (rc != 0) {
        throw new IOException(lastError != null ? lastError : "无法建立 SSL 隧道");
      }

      LibOpenConnect.IPInfo info = oc.getIPInfo();
      if (info == null || info.addr == null || info.addr.isEmpty()) {
        throw new IOException("未收到校园网分配的 IP 地址");
      }

      Builder builder = new Builder()
          .setSession("TYUT Link · " + gateway)
          .setBlocking(true);
      int prefix = 32;
      if (info.netmask != null && !info.netmask.isEmpty()) {
        try {
          prefix = Routes.bits(info.netmask);
        } catch (IllegalArgumentException ignored) {
          prefix = 32;
        }
      }
      builder.addAddress(info.addr, prefix);
      int mtu = info.MTU >= 576 && info.MTU <= 1500 ? info.MTU : 1300;
      builder.setMtu(mtu);

      List<String> dnsList = info.DNS != null ? info.DNS : Collections.emptyList();
      for (String dns : dnsList) {
        try {
          Routes.ip(dns);
          builder.addDnsServer(dns);
        } catch (IllegalArgumentException ignored) {
        }
      }
      if (info.domain != null && !info.domain.isEmpty()) {
        builder.addSearchDomain(info.domain);
      }

      List<String> includes = info.splitIncludes != null ? info.splitIncludes : Collections.emptyList();
      List<String> excludes = info.splitExcludes != null ? info.splitExcludes : Collections.emptyList();
      for (Routes route : Routes.build(includes, excludes, dnsList)) {
        builder.addRoute(route.network(), route.prefix);
      }

      if (Build.VERSION.SDK_INT >= 29) {
        builder.setMetered(false);
      }

      pfd = builder.establish();
      if (pfd == null) {
        throw new IOException("未获得系统 VPN 权限，请重试");
      }
      synchronized (lock) {
        if (stopRequested) return;
        tun = pfd;
      }

      rc = oc.setupTunFD(pfd.getFd());
      if (rc != 0) {
        throw new IOException("无法初始化虚拟网卡");
      }

      publish(State.CONNECTED, gateway, "校内通道已就绪");
      updateNotification("已连接 · " + gateway);

      oc.mainloop(120, LibOpenConnect.RECONNECT_INTERVAL_MIN);
      if (!stopRequested) {
        String err = lastError != null ? lastError : "连接已中断";
        publish(State.ERROR, gateway, err);
      } else {
        publish(State.DISCONNECTED, gateway, "");
      }
    } catch (Exception e) {
      if (!stopRequested) {
        String msg = e.getMessage();
        if (msg == null || msg.isEmpty()) msg = lastError != null ? lastError : "连接失败";
        publish(State.ERROR, gateway, msg);
      } else {
        publish(State.DISCONNECTED, gateway, "");
      }
    } finally {
      synchronized (lock) {
        if (client == oc) client = null;
        if (tun == pfd) tun = null;
      }
      if (oc != null) {
        try { oc.destroy(); } catch (Exception ignored) {}
      }
      if (pfd != null) {
        try { pfd.close(); } catch (IOException ignored) {}
      }
      if (Thread.currentThread() == worker) {
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
      }
    }
  }

  private void stopWorkerOnly() {
    stopRequested = true;
    LibOpenConnect oc;
    ParcelFileDescriptor pfd;
    synchronized (lock) {
      oc = client;
      pfd = tun;
    }
    if (oc != null) {
      try { oc.cancel(); } catch (Exception ignored) {}
    }
    if (pfd != null) {
      try { pfd.close(); } catch (IOException ignored) {}
    }
    Thread t = worker;
    if (t != null && t != Thread.currentThread()) {
      try { t.join(1500); } catch (InterruptedException ignored) {}
    }
  }

  private void stopVpn(State finalState, String msg) {
    if (currentState == State.CONNECTING || currentState == State.CONNECTED) {
      publish(State.DISCONNECTING, currentGateway, "正在断开…");
    }
    stopWorkerOnly();
    publish(finalState, currentGateway, msg);
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf();
  }

  private File ensureCaFile() throws IOException {
    File out = new File(getFilesDir(), "gsrsaovsslca2018.pem");
    try (InputStream in = getAssets().open("gsrsaovsslca2018.pem");
         FileOutputStream fos = new FileOutputStream(out)) {
      byte[] buf = new byte[4096];
      int n;
      while ((n = in.read(buf)) != -1) fos.write(buf, 0, n);
    }
    return out;
  }

  private static String sanitize(String msg, String password) {
    String clean = msg.trim();
    if (password != null && !password.isEmpty()) {
      clean = clean.replace(password, "***");
    }
    return clean.length() > 140 ? clean.substring(0, 140) : clean;
  }

  private void ensureChannel() {
    if (Build.VERSION.SDK_INT >= 26) {
      NotificationManager nm = getSystemService(NotificationManager.class);
      if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
        NotificationChannel ch = new NotificationChannel(
            CHANNEL_ID, "校园 VPN", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("显示太理校园 VPN 连接状态");
        nm.createNotificationChannel(ch);
      }
    }
  }

  private Notification notification(String text) {
    Intent open = new Intent(this, Main.class);
    open.putExtra("tab", 3);
    PendingIntent contentIntent = PendingIntent.getActivity(
        this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Intent stop = new Intent(this, CampusVpnService.class).setAction(ACTION_DISCONNECT);
    PendingIntent stopIntent = PendingIntent.getService(
        this, 1, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Builder(this, CHANNEL_ID)
        .setContentTitle("TYUT Link · 校园 VPN")
        .setContentText(text)
        .setSmallIcon(R.drawable.logo)
        .setContentIntent(contentIntent)
        .setOngoing(true)
        .addAction(new Notification.Action.Builder(null, "断开", stopIntent).build())
        .build();
  }

  private void updateNotification(String text) {
    NotificationManager nm = getSystemService(NotificationManager.class);
    if (nm != null) nm.notify(NOTIFICATION_ID, notification(text));
  }

  public static void startConnect(Context ctx, String gateway, String method, String user, String password) {
    Intent intent = new Intent(ctx, CampusVpnService.class)
        .setAction(ACTION_CONNECT)
        .putExtra(EXTRA_GATEWAY, gateway)
        .putExtra(EXTRA_METHOD, method)
        .putExtra(EXTRA_USER, user)
        .putExtra(EXTRA_PASSWORD, password);
    if (Build.VERSION.SDK_INT >= 26) {
      ctx.startForegroundService(intent);
    } else {
      ctx.startService(intent);
    }
  }

  public static void disconnect(Context ctx) {
    Intent intent = new Intent(ctx, CampusVpnService.class).setAction(ACTION_DISCONNECT);
    ctx.startService(intent);
  }
}
