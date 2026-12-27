package app.local.g9sleep;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;

/** Optional, user-started foreground session. Never grants or toggles accessibility access. */
public final class NavigationGuard extends Service {
  static final String OPEN = "app.local.g9sleep.NAVIGATION";
  private static final String CHANNEL = "navigation";
  private static final String REQUESTED = "backgroundProtection";
  private static final int ID = 392;
  private static NavigationGuard running;
  // onResume and the accessibility callback can arrive before onStartCommand.
  private static long pendingUntil;
  private String last;
  private final Handler handler = new Handler(Looper.getMainLooper());

  static boolean active() {
    return running != null;
  }

  static boolean requested(Context c) {
    return PadNavigation.preferences(c).getBoolean(REQUESTED, false);
  }

  static void setRequested(Context c, boolean enabled) {
    PadNavigation.preferences(c).edit().putBoolean(REQUESTED, enabled).apply();
    if (enabled) resumeIfRequested(c);
    else {
      pendingUntil = 0;
      c.stopService(new Intent(c, NavigationGuard.class));
    }
  }

  static boolean notificationsAllowed(Context c) {
    NotificationManager manager = c.getSystemService(NotificationManager.class);
    if (!manager.areNotificationsEnabled()) return false;
    NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
    return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
  }

  private static GuardState state(Context c) {
    if (!requested(c)) return GuardState.OFF;
    return GuardState.evaluate(
        true,
        PadNavigation.wanted(c),
        PadNavigation.authorized(c),
        PadNavigation.oldEnabled(c),
        notificationsAllowed(c),
        PadNavigation.connected());
  }

  // One attempt per system connection or foreground entry. Never poll or toggle accessibility.
  static void resumeIfRequested(Context c) {
    if (active() || SystemClock.elapsedRealtime() < pendingUntil || state(c) != GuardState.READY)
      return;
    try {
      if (c.startForegroundService(new Intent(c, NavigationGuard.class)) != null)
        pendingUntil = SystemClock.elapsedRealtime() + 5000;
    } catch (RuntimeException denied) {
      // Background starts can be denied. The next foreground entry can try again.
      if (c instanceof Activity) failure(c);
    }
  }

  static void refresh() {
    if (running != null) running.update();
  }

  private static void failure(Context c) {
    Toast.makeText(c, "后台保护未启动，请在应用前台重试", Toast.LENGTH_LONG).show();
  }

  private Notification notification(String message) {
    PendingIntent open =
        PendingIntent.getActivity(
            this,
            ID,
            new Intent(this, Main.class)
                .setAction(OPEN)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stop =
        PendingIntent.getService(
            this,
            ID,
            new Intent(this, NavigationGuard.class).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder builder =
        new Notification.Builder(this, CHANNEL)
            .setContentTitle("G9 手柄助手 · 返回与桌面")
            .setContentText(message)
            .setSmallIcon(R.drawable.ic_navigation)
            .setLocalOnly(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open);
    if (PadNavigation.mouseRunning()) {
      PendingIntent close =
          PendingIntent.getService(
              this,
              ID,
              new Intent(this, NavigationGuard.class).setAction("closeMouse"),
              PendingIntent.FLAG_IMMUTABLE);
      builder.addAction(new Notification.Action.Builder(null, "关闭鼠标", close).build());
    }
    return builder.addAction(new Notification.Action.Builder(null, "结束后台保护", stop).build()).build();
  }

  private void update() {
    if (running != this) return;
    GuardState state = state(this);
    if (!state.canRun()) {
      stopSelf();
      return;
    }
    String message =
        state == GuardState.WAITING
            ? "按键服务未连接，点此查看恢复方法"
            : PadNavigation.mouseRunning() ? "手柄鼠标已开启 · A 点击，B 返回" : "按键服务已连接，点此调整快捷键";
    if (!message.equals(last)) {
      try {
        startForeground(ID, notification(message));
        last = message;
      } catch (RuntimeException denied) {
        if (Main.menuOwner() != null) failure(this);
        stopSelf();
      }
    }
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    pendingUntil = 0;
    if (intent != null && "stop".equals(intent.getAction())) {
      setRequested(this, false);
      return START_NOT_STICKY;
    }
    if (intent != null && "closeMouse".equals(intent.getAction())) PadNavigation.stopMouse();
    if (!state(this).canRun()) {
      stopSelf();
      return START_NOT_STICKY;
    }
    getSystemService(NotificationManager.class)
        .createNotificationChannel(
            new NotificationChannel(CHANNEL, "手柄快捷键", NotificationManager.IMPORTANCE_LOW));
    running = this;
    update();
    if (last == null) return START_NOT_STICKY;
    handler.removeCallbacksAndMessages(null);
    handler.postDelayed(this::update, 3000);
    return START_STICKY;
  }

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }

  @Override
  public void onDestroy() {
    pendingUntil = 0;
    handler.removeCallbacksAndMessages(null);
    if (running == this) running = null;
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }
}
