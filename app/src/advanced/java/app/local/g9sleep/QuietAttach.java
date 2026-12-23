package app.local.g9sleep;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.usb.*;
import android.os.Bundle;

/** Optional USB handler. Android chooses the default. No UI, writes or service starts. */
public final class QuietAttach extends Activity {
  static boolean enabled(Context c) {
    return c.getPackageManager().getComponentEnabledSetting(new ComponentName(c, QuietAttach.class))
        == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
  }

  static void enable(Context c, boolean wanted) {
    c.getPackageManager()
        .setComponentEnabledSetting(
            new ComponentName(c, QuietAttach.class),
            wanted
                ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP);
    if (!wanted) c.getSharedPreferences("quiet", 0).edit().clear().apply();
  }

  static String summary(Context c) {
    if (!enabled(c)) return "关闭时由系统按原有规则处理。只支持 G9 2026 安卓模式。";
    long t = c.getSharedPreferences("quiet", 0).getLong("last", 0);
    return t == 0
        ? "重连时选「G9 静默连接」并设为始终。若未弹窗，可解锁后在概览点「读取」，勾选一律打开 G9 手柄助手。"
        : "上次静默处理　" + android.text.format.DateFormat.format("MM-dd HH:mm:ss", t) + "　·　不打开主界面";
  }

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    try {
      Intent i = getIntent();
      if (i != null
          && UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(i.getAction())
          && enabled(this)) {
        UsbManager m = getSystemService(UsbManager.class);
        UsbDevice d = Lamp.pad(m);
        // Only inspect the actual connected G9. Never use any external extras.
        if (d != null && m.hasPermission(d)) {
          getSharedPreferences("quiet", 0)
              .edit()
              .putLong("last", System.currentTimeMillis())
              .apply();
          android.util.Log.i("G9Quiet", "Handled Android attachment");
        }
      }
    } catch (RuntimeException ignored) {
      // Ignore malformed or stale attach notices and always finish before onResume.
    } finally {
      finish();
    }
  }
}
