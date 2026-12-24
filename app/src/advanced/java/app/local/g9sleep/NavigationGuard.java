package app.local.g9sleep;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;

/** Optional, user-started foreground session. Never grants or toggles accessibility access. */
public final class NavigationGuard extends Service {
  static final String OPEN = "app.local.g9sleep.NAVIGATION";
  private static final String CHANNEL = "navigation";
  private static final int ID = 392;
  private static NavigationGuard running;
  private String last;
  private final Handler handler = new Handler(Looper.getMainLooper());

  static boolean active() {
    return running != null;
  }

  static void start(Context c) {
    try {
      c.startForegroundService(new Intent(c, NavigationGuard.class));
    } catch (RuntimeException denied) {
      failure(c);
    }
  }

  static void stop(Context c) {
    c.stopService(new Intent(c, NavigationGuard.class));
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
    if (!PadNavigation.wanted(this) || !PadNavigation.authorized(this)) {
      stopSelf();
      return;
    }
    String message =
        PadNavigation.oldEnabled(this)
            ? "快捷键已暂停，请关闭旧返回助手"
            : !PadNavigation.connected()
                ? "按键服务未连接，点此查看恢复方法"
                : PadNavigation.mouseRunning() ? "手柄鼠标已开启 · A 点击，B 返回" : "按键服务已连接，点此调整快捷键";
    if (!message.equals(last)) {
      try {
        startForeground(ID, notification(message));
        last = message;
      } catch (RuntimeException denied) {
        failure(this);
        stopSelf();
      }
    }
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    if (intent != null && "closeMouse".equals(intent.getAction())) PadNavigation.stopMouse();
    if ((intent != null && "stop".equals(intent.getAction()))
        || !PadNavigation.wanted(this)
        || !PadNavigation.authorized(this)) {
      stopSelf();
      return START_NOT_STICKY;
    }
    getSystemService(NotificationManager.class)
        .createNotificationChannel(
            new NotificationChannel(CHANNEL, "手柄快捷键", NotificationManager.IMPORTANCE_LOW));
    running = this;
    update();
    handler.postDelayed(this::update, 3000);
    return START_STICKY;
  }

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }

  @Override
  public void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    if (running == this) running = null;
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }
}
