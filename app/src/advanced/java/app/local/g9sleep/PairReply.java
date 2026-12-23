package app.local.g9sleep;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Single-use, private inline reply while Android Settings holds the pairing dialog open. */
public final class PairReply extends BroadcastReceiver {
  static final int ID = 391;
  static final String CHANNEL = "g9_pairing";

  static Notification.Builder builder(Context c) {
    return new Notification.Builder(c, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setVisibility(Notification.VISIBILITY_SECRET)
        .setTimeoutAfter(120000)
        .setLocalOnly(true)
        .setContentIntent(
            PendingIntent.getActivity(
                c, 0, new Intent(c, Main.class), PendingIntent.FLAG_IMMUTABLE));
  }

  @android.annotation.SuppressLint("MissingPermission")
  static void prompt(Context c, int connectPort, int pairPort) {
    NotificationManager n = c.getSystemService(NotificationManager.class);
    n.createNotificationChannel(
        new NotificationChannel(CHANNEL, "本机无线调试配对", NotificationManager.IMPORTANCE_HIGH));
    if (!n.areNotificationsEnabled()
        || n.getNotificationChannel(CHANNEL).getImportance()
            == NotificationManager.IMPORTANCE_NONE) {
      android.widget.Toast.makeText(c, "通知已关闭，请用分屏配对", android.widget.Toast.LENGTH_LONG).show();
      return;
    }
    Intent action =
        new Intent(c, PairReply.class)
            .putExtra("connect", connectPort)
            .putExtra("pair", pairPort)
            .putExtra("until", SystemClock.elapsedRealtime() + 120000);
    PendingIntent pi =
        PendingIntent.getBroadcast(
            c,
            ID,
            action,
            PendingIntent.FLAG_MUTABLE
                | PendingIntent.FLAG_ONE_SHOT
                | PendingIntent.FLAG_CANCEL_CURRENT);
    Notification.Action reply =
        new Notification.Action.Builder(null, "输入配对码", pi)
            .addRemoteInput(new RemoteInput.Builder("code").setLabel("6 位配对码").build())
            .setAuthenticationRequired(true)
            .setAllowGeneratedReplies(false)
            .build();
    n.notify(
        ID,
        builder(c)
            .setContentTitle("G9 本机配对 · 2 分钟内有效")
            .setContentText("打开无线调试的配对码窗口，再展开本通知回复。")
            .addAction(reply)
            .build());
    try {
      c.startActivity(
          new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (ActivityNotFoundException ignored) {
    }
  }

  @android.annotation.SuppressLint("MissingPermission")
  public void onReceive(Context c, Intent intent) {
    NotificationManager n = c.getSystemService(NotificationManager.class);
    n.cancel(ID);
    Bundle data = RemoteInput.getResultsFromIntent(intent);
    if (data == null || SystemClock.elapsedRealtime() > intent.getLongExtra("until", 0)) return;
    String code = data.getCharSequence("code", "").toString().trim();
    PendingResult result = goAsync();
    AtomicBoolean finished = new AtomicBoolean();
    Runnable finish =
        () -> {
          if (finished.compareAndSet(false, true)) result.finish();
        };
    new Handler(Looper.getMainLooper()).postDelayed(finish, 8000);
    Context app = c.getApplicationContext();
    LocalAdb.start(
        app,
        code,
        intent.getIntExtra("pair", 0),
        intent.getIntExtra("connect", 0),
        () -> {
          try {
            n.notify(
                ID,
                builder(app)
                    .setContentTitle(app.getString(R.string.app_name))
                    .setContentText(LocalAdb.status)
                    .setStyle(new Notification.BigTextStyle().bigText(LocalAdb.status))
                    .setAutoCancel(true)
                    .build());
          } catch (SecurityException ignored) {
          } finally {
            finish.run();
          }
        });
  }
}
