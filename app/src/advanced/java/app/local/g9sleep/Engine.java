package app.local.g9sleep;

import static app.local.g9sleep.G9Port.*;

import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.net.*;
import android.os.Binder;
import android.os.Bundle;
import android.os.Parcel;
import android.os.Process;
import android.os.SystemClock;
import java.io.*;

/** Runs under the user's ADB shell or Shizuku shell. No network or wake locks. */
public final class Engine {
  static volatile boolean running = true, enabled = true, paused = false, stopping = false;
  static volatile int delay = 5, cycles = 0;
  static volatile String last = "等待熄屏";
  static volatile long lastRest = 0;
  static volatile boolean autoLamp = false;
  static volatile boolean keepUsb = false;
  static final NightLight night = new NightLight();
  static int uid;
  static File marker;

  static String query() {
    return (enabled ? "1" : "0")
        + "|"
        + delay
        + "|"
        + (paused ? "1" : "0")
        + "|"
        + cycles
        + "|"
        + last
        + "|"
        + lastRest
        + "|"
        + (autoLamp ? "1" : "0")
        + "|"
        + night.status
        + "|"
        + (keepUsb ? "1" : "0");
  }

  static synchronized String command(int op) {
    boolean connection = op == 'K' || op == 'k';
    if ((op == 'L' && enabled && !stopping) || op == 'l' || (connection && !stopping)) {
      boolean wanted = op == 'L' || op == 'K';
      try {
        Bundle b = new Bundle();
        b.putBoolean(connection ? Bridge.KEEP_USB : Bridge.AUTO_LAMP, wanted);
        Bundle result = callApp("saveLamp", b);
        if (result == null || !result.getBoolean("ok"))
          throw new IOException("Preference unavailable");
        if (connection) keepUsb = wanted;
        else applyLamp(wanted);
      } catch (Exception e) {
        if (!connection && !wanted) autoLamp = false;
        last = "休眠偏好保存失败，请重试";
      }
    }
    if (op == '1') enabled = true;
    if (op == '0') enabled = false;
    if (op == '5' || op == '2' || op == '6') delay = op == '5' ? 5 : op == '2' ? 20 : 60;
    if (op == 'x') {
      stopping = true;
      enabled = false;
    }
    return query();
  }

  static final Binder endpoint =
      new Binder() {
        protected boolean onTransact(int what, Parcel in, Parcel out, int flags) {
          if (what != 1 || Binder.getCallingUid() != uid || out == null) return false;
          String text = command(in.readInt());
          out.writeNoException();
          out.writeString(text);
          return true;
        }
      };
  static final ComponentName signal = new ComponentName(Link.PKG, Link.PKG + ".Signal");
  static boolean handed = false;

  // shell content-provider client, as in the Android content command. Only our
  // own DUMP-protected provider accepts the control Binder from UID 2000.
  private static void applyLamp(boolean wanted) {
    if (autoLamp == wanted) return;
    autoLamp = wanted;
    night.status = wanted ? "等待下一次熄屏" : "未启用";
  }

  // Both Shizuku and ADB launch the same engine. Restore before the first
  // sleep cycle, including a cold start with no activity on screen.
  static synchronized Bundle register(Bundle b) throws Exception {
    Bundle result = callApp("register", b);
    if (result != null && result.getBoolean("ok")) {
      applyLamp(result.getBoolean(Bridge.AUTO_LAMP, false));
      keepUsb = result.getBoolean(Bridge.KEEP_USB, false);
      recoverHome(result);
    }
    return result;
  }

  private static void recoverHome(Bundle state) {
    if (state == null || !autoLamp || night.pending() || !state.containsKey("saved")) return;
    night.receive(state);
    night.status = "已保留原灯光，等待亮屏和 G9 连接";
    android.util.Log.i("G9Light", night.status);
  }

  static Bundle callApp(String method, Bundle b) throws Exception {
    String authority = Link.PKG + ".control";
    Object am = android.app.ActivityManager.class.getMethod("getService").invoke(null);
    Class<?> iam = Class.forName("android.app.IActivityManager");
    android.os.IBinder token = new Binder();
    Object holder =
        iam.getMethod(
                "getContentProviderExternal",
                String.class,
                int.class,
                android.os.IBinder.class,
                String.class)
            .invoke(am, authority, 0, token, "G9Sleep");
    if (holder == null) return null;
    try {
      Object provider = holder.getClass().getField("provider").get(holder);
      android.content.AttributionSource source =
          new android.content.AttributionSource.Builder(Process.myUid())
              .setPackageName("com.android.shell")
              .build();
      return (Bundle)
          Class.forName("android.content.IContentProvider")
              .getMethod(
                  "call",
                  android.content.AttributionSource.class,
                  String.class,
                  String.class,
                  String.class,
                  Bundle.class)
              .invoke(provider, source, authority, method, null, b);
    } finally {
      iam.getMethod(
              "removeContentProviderExternalAsUser",
              String.class,
              android.os.IBinder.class,
              int.class)
          .invoke(am, authority, token, 0);
    }
  }

  static long attempt;

  static boolean announce() {
    try {
      Bundle b = new Bundle();
      b.putBinder("endpoint", endpoint);
      Bundle result = register(b);
      return result != null && result.getBoolean("ok");
    } catch (Exception e) {
      android.util.Log.w("G9Boot", "Could not announce startup", e);
      return false;
    }
  }

  static void offer() {
    try {
      if (shell.getPackageManager().getComponentEnabledSetting(signal)
          != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
        handed = false;
        return;
      }
      if (handed || SystemClock.elapsedRealtime() < attempt) return;
      attempt = SystemClock.elapsedRealtime() + 3000;
      Bundle b = new Bundle();
      b.putBinder("endpoint", endpoint);
      Bundle r = register(b);
      handed = r != null && r.getBoolean("ok");
    } catch (Throwable e) {
      android.util.Log.e("G9Bridge", "Registration failed", e);
    }
  }

  static void serve(LocalServerSocket server) {
    while (running)
      try (LocalSocket client = server.accept()) {
        int caller = client.getPeerCredentials().getUid();
        if (caller != uid && caller != 2000) continue;
        client.setSoTimeout(1200);
        int op = client.getInputStream().read();
        String reply = command(op);
        DataOutputStream out = new DataOutputStream(client.getOutputStream());
        out.writeUTF(reply);
        out.flush();
      } catch (IOException ignored) {
      }
  }

  static boolean cableChanged() throws Exception {
    Object s = get(other, "getStatus");
    return s == null || (Boolean) get(s, "isConnected") || padCableChanged();
  }

  static boolean padCableChanged() throws Exception {
    Object main = get(port, "getStatus");
    return main == null
        || !(Boolean) get(main, "isConnected")
        || number(main, "getCurrentDataRole") != 1;
  }

  static void resume() throws Exception {
    try {
      set(true);
      Thread.sleep(600);
    } finally {
      restore();
    }
    if (number(get(other, "getStatus"), "getUsbDataStatus") != 1)
      throw new IOException("Other port not restored");
    marker.delete();
    paused = false;
  }

  private static boolean darken() {
    try {
      night.transfer(false);
      return true;
    } catch (Exception e) {
      // The app may have sent the command even if Binder lost its reply.
      if (!night.pending()) {
        try {
          recoverHome(callApp("readHome", new Bundle()));
        } catch (Exception unavailable) {
          handed = false;
        }
      }
      if (!night.pending()) night.abandon();
      return false;
    }
  }

  static void cycle(File base) throws Exception {
    final boolean lightsOnly = keepUsb;
    if (!ready(lightsOnly)) {
      last = "有其他外设或未识别 G9，本轮已跳过";
      return;
    }
    if (!enabled || stopping || interactive() || !base.isFile()) return;
    boolean changed = false;
    try {
      if (lightsOnly) {
        if (!autoLamp) {
          last = "保持 USB 连接，未启用关灯";
          return;
        }
        long start = SystemClock.elapsedRealtime();
        darken();
        if (!night.pending()) return;
        last = "仅关灯 · USB 保持连接";
        while (!interactive() && enabled && !stopping && base.isFile() && autoLamp) {
          // Port 0 can change while charging. No USB data is toggled here.
          if (padCableChanged()) {
            changed = true;
            break;
          }
          Thread.sleep(400);
        }
        lastRest = (SystemClock.elapsedRealtime() - start) / 1000;
        cycles++;
        last = changed ? "接口变化，已停止恢复" : "USB 保持连接";
        return;
      }
      if (autoLamp && !darken() && night.pending()) return;
      if (!enabled || stopping || interactive() || !base.isFile() || !ready()) return;
      if (!marker.createNewFile()) throw new IOException("Recovery required");
      long t = SystemClock.elapsedRealtime();
      String reason = "亮屏";
      try {
        set(false);
        paused = true;
        last = "正在休眠";
        Thread.sleep(350);
        if (status() != 16) throw new IOException("No pause confirmation");
        while (!interactive()) {
          if (!enabled || stopping || !base.isFile()) {
            reason = "暂停服务";
            break;
          }
          if (cableChanged()) {
            reason = "接口变化";
            changed = true;
            break;
          }
          Thread.sleep(360);
        }
      } finally {
        resume();
      }
      lastRest = (SystemClock.elapsedRealtime() - t) / 1000;
      cycles++;
      last = reason + "后已恢复 USB";
      if (!night.pending() && !changed) waitForConnection(base, false);
    } finally {
      if (night.pending()) {
        if (!stopping && base.isFile() && !marker.exists()) {
          if (changed && padCableChanged()) night.expire();
          else if (interactive() || !enabled || !autoLamp) waitForConnection(base, true);
        }
      }
    }
  }

  // Only retry discovery and verification. Never toggle USB again here.
  static void waitForConnection(File base, boolean restoreLamp) throws Exception {
    long started = SystemClock.elapsedRealtime();
    WakeWindow window = new WakeWindow(started, restoreLamp);
    android.hardware.usb.UsbManager mgr =
        shell.getSystemService(android.hardware.usb.UsbManager.class);
    last = "USB 已恢复，等待手柄就绪";
    if (restoreLamp) night.status = "等待 G9 重连，保留原亮度";
    boolean neverSeen = true;
    while (base.isFile()) {
      if (restoreLamp && (stopping || (enabled && autoLamp && !interactive()))) return;
      long now = SystemClock.elapsedRealtime();
      if (!window.open(now)) {
        if (!restoreLamp || !enabled || !autoLamp || stopping) break;
        try {
          if (!window.awaitingHome(now, neverSeen, !padCableChanged())) break;
          last = "等待手柄唤醒，请短按手柄 Home";
          night.status = "已保留原灯光，唤醒后恢复";
          if (!interactive() || mgr.getDeviceList().isEmpty()) {
            Thread.sleep(950);
            continue;
          }
          // Give the configuration interface a short time to become ready.
          neverSeen = false;
          window = new WakeWindow(now, false);
        } catch (InterruptedException interrupted) {
          throw interrupted;
        } catch (Exception unavailable) {
          break;
        }
      }
      try {
        java.util.Map<String, android.hardware.usb.UsbDevice> devices = mgr.getDeviceList();
        if (!devices.isEmpty()) neverSeen = false;
        if (devices.isEmpty() && now - started >= 3000) {
          if (restoreLamp ? padCableChanged() : cableChanged()) {
            last = "接口变化，已停止恢复";
            break;
          }
          last = "等待手柄唤醒，请短按手柄 Home";
        }
        if (devices.size() > 1
            || (!restoreLamp && Boolean.TRUE.equals(get(get(other, "getStatus"), "isConnected")))) {
          last = "检测到其他外设，已停止恢复";
          break;
        }
        if (devices.size() == 1 && portsReady(restoreLamp)) {
          if (!restoreLamp) {
            if (padConnected()) {
              last = "已重新识别 G9";
              return;
            }
          } else {
            if (Lamp.pad(mgr) == null) {
              last = "手柄模式或设备已变化";
              break;
            }
            night.transfer(true);
            if (!night.pending()) {
              last =
                  (keepUsb ? "USB 保持连接 · " : "已重新识别 G9 · ")
                      + ((SystemClock.elapsedRealtime() - started) / 1000.0)
                      + " 秒";
              return;
            }
          }
        }
      } catch (Exception transientError) {
        if (restoreLamp && !night.pending()) return;
        last = "USB 已恢复，等待配置接口就绪";
      }
      if (stopping && SystemClock.elapsedRealtime() - started >= 3000) break;
      Thread.sleep(window.interval(SystemClock.elapsedRealtime()));
    }
    if (restoreLamp && night.pending() && !stopping && base.isFile()) night.expire();
    if (last.startsWith("USB 已恢复，等待") || last.startsWith("等待手柄唤醒")) last = "未识别 G9，请按手柄 Home 或重新连接";
  }

  static void loop(File base) throws Exception {
    boolean done = false;
    long off = -1;
    while (!stopping && base.isFile()) {
      if (night.pending() && !autoLamp) night.expire();
      if (interactive() || !enabled) {
        off = -1;
        done = false;
        offer();
        if (night.pending() && enabled && autoLamp && interactive()) waitForConnection(base, true);
      } else if (!done && !night.pending()) {
        if (off < 0) off = SystemClock.elapsedRealtime();
        if (SystemClock.elapsedRealtime() - off >= delay * 1000L) {
          done = true;
          try {
            cycle(base);
          } catch (Exception e) {
            e.printStackTrace();
            enabled = false;
            last = "出现异常，自动休眠已暂停";
            if (marker.exists()) resume();
          }
        }
      }
      Thread.sleep(950);
    }
  }

  static int owner() throws Exception {
    java.lang.Process p =
        new ProcessBuilder(
                "/system/bin/cmd", "package", "list", "packages", "-U", "--user", "0", Link.PKG)
            .start();
    try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
      for (String l; (l = in.readLine()) != null; )
        if (l.startsWith("package:" + Link.PKG + " uid:"))
          return Integer.parseInt(l.split("uid:")[1].trim());
    }
    throw new IOException("Package unavailable");
  }

  public static void main(String[] args) {
    int rc = 0;
    try {
      if (Process.myUid() != 2000 || args.length != 2) throw new IllegalArgumentException();
      File base = new File(System.getenv("CLASSPATH"));
      if (!base.isFile() || !base.getPath().contains("/" + Link.PKG + "-"))
        throw new IOException("Unexpected APK");
      if (!args[1].matches("/data/local/tmp/g9sleep[.][A-Za-z0-9]{8}"))
        throw new IOException("Invalid directory");
      marker = new File(args[1], "paused");
      init();
      if (args[0].equals("recover")) {
        if (marker.isFile() && status() == 16) resume();
      } else {
        uid = owner();
        if (uid < 10000) throw new IOException("Invalid owner");
        LocalServerSocket server = new LocalServerSocket(Link.NAME);
        Thread control = new Thread(() -> serve(server), "G9-Control");
        control.setDaemon(true);
        control.start();
        android.util.Log.i("G9Boot", "USB monitor running");
        for (int i = 0; i < 3 && !stopping; i++) {
          if (announce()) break;
          if (i < 2) Thread.sleep(700);
        }
        try {
          loop(base);
        } finally {
          running = false;
          if (marker.isFile()) resume();
          server.close();
        }
      }
    } catch (Throwable e) {
      e.printStackTrace();
      rc = 1;
    }
    System.exit(rc);
  }
}
