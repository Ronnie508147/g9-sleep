package app.local.g9sleep;

import android.app.Application;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import rikka.shizuku.Shizuku;

/**
 * Starts once on a new boot, after explicit opt-in and local pairing or Shizuku authorization. Does
 * not request permissions or open an activity in the background.
 */
public final class Boot extends Application {
  static final String TAG = "G9Boot";
  final Handler handler = new Handler(Looper.getMainLooper());
  static Boot instance;
  boolean pending;
  boolean attemptedLocal;
  private int tries;
  int boot;
  SharedPreferences prefs;
  static final Shizuku.UserServiceArgs ARGS =
      new Shizuku.UserServiceArgs(
              new ComponentName("app.local.g9sleep", "app.local.g9sleep.Starter"))
          .daemon(false)
          .version(BuildConfig.VERSION_CODE)
          .processNameSuffix("launch");

  @Override
  public void onCreate() {
    super.onCreate();
    instance = this;
    prefs = getSharedPreferences("startup", MODE_PRIVATE);
    if (!prefs.contains("auto")) prefs.edit().putBoolean("auto", prefs.contains("done")).apply();
    boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    Shizuku.addBinderReceivedListenerSticky(
        () -> {
          Log.i(TAG, "Shizuku ready at boot " + boot);
          schedule(600);
        });
  }

  // v1.3 used true implicitly. Preserve it only on upgrades with a previous launch.
  boolean wanted() {
    return prefs.getBoolean("auto", false);
  }

  boolean due() {
    return "TB323FU".equals(Build.MODEL)
        && wanted()
        && boot >= 0
        && prefs.getInt("done", -2) != boot;
  }

  void toggle(boolean enable) {
    prefs.edit().putBoolean("auto", enable).apply();
    if (enable) {
      attemptedLocal = false;
      schedule(0);
    }
  }

  void confirmed() {
    if (prefs.getInt("done", -2) != boot) {
      Log.i(TAG, "Local service confirmed at boot " + boot);
      prefs.edit().putInt("done", boot).apply();
    }
  }

  void schedule(long delay) {
    handler.removeCallbacks(check);
    handler.postDelayed(check, delay);
  }

  final Runnable check =
      () -> {
        if (!due() || pending || tries >= 4) return;
        if (Bridge.endpoint != null && Bridge.endpoint.isBinderAlive()) {
          confirmed();
          return;
        }
        try {
          if (LocalAdb.busy.get()) return;
          if (!attemptedLocal && LocalAdb.paired(this)) {
            attemptedLocal = true;
            LocalAdb.start(this, null, 0, 0, () -> schedule(300));
            return;
          }
          if (!Shizuku.pingBinder()) return;
          if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "Waiting for owner to approve Shizuku");
            return;
          }
          if (Shizuku.getUid() != 2000) return;
          launch();
        } catch (Throwable t) {
          Log.w(TAG, "Shizuku unavailable", t);
        }
      };
  private final ServiceConnection connection =
      new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder binder) {
          Log.i(TAG, "Shizuku user service attached");
          handler.postDelayed(() -> finishLaunch(), 4200);
        }

        public void onServiceDisconnected(ComponentName n) {}
      };

  private void finishLaunch() {
    if (!pending) return;
    pending = false;
    try {
      Shizuku.unbindUserService(ARGS, connection, true);
    } catch (Exception ignored) {
    }
    if (due() && tries < 4) schedule(4500);
  }

  void launch() {
    if (pending || LocalAdb.busy.get()) return;
    tries++;
    pending = true;
    Log.i(TAG, "Requesting local service for boot " + boot + " attempt " + tries);
    try {
      Shizuku.bindUserService(ARGS, connection);
      int generation = tries;
      handler.postDelayed(
          () -> {
            if (generation == tries) finishLaunch();
          },
          9500);
    } catch (Throwable t) {
      Log.w(TAG, "Failed to bind", t);
      finishLaunch();
    }
  }

  public static final class Receiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent i) {
      if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
      Boot app = (Boot) context.getApplicationContext();
      if (!app.due()) return;
      Log.i(TAG, "BOOT_COMPLETED " + app.boot);
      PendingResult result = goAsync();
      app.schedule(0);
      app.handler.postDelayed(result::finish, 7500);
    }
  }
}
