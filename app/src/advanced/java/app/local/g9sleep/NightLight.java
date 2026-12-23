package app.local.g9sleep;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import java.io.IOException;

/** A bounded pair of Home writes. Independent of the user's permanent backup. */
final class NightLight {
  static final long COOLDOWN_MS = 60_000L;
  private long nextAllowed;
  private int saved = -1;
  private String identity;
  // A lost reply may mean the controller already applied the command.
  // Further attempts in this cycle may only verify it.
  private boolean restoreSent;
  private long manualAt;
  volatile String status = "未启用";

  interface Port {
    int read() throws Exception;

    int write(int value) throws Exception;

    boolean allowWrite() throws Exception;

    String identity() throws Exception;
  }

  boolean pending() {
    return saved >= 0;
  }

  // One atomic preference, separate from the permanent backup and the UI's last
  // reading. The final field is opaque and may itself contain separators.
  String snapshot(int boot) {
    if (!pending() || boot < 0 || identity == null || identity.isEmpty()) return null;
    return "1|"
        + boot
        + "|"
        + nextAllowed
        + "|"
        + saved
        + "|"
        + (restoreSent ? 1 : 0)
        + "|"
        + manualAt
        + "|"
        + identity;
  }

  boolean recover(String record, int boot, long manual, long now) {
    if (record == null || boot < 0) return false;
    String[] fields = record.split("[|]", 7);
    if (fields.length != 7 || !fields[0].equals("1") || fields[6].isEmpty()) return false;
    try {
      long next = Long.parseLong(fields[2]);
      int color = Integer.parseInt(fields[3]);
      if (Integer.parseInt(fields[1]) != boot
          || Long.parseLong(fields[5]) != manual
          || next < COOLDOWN_MS
          || next - COOLDOWN_MS > now
          || !validColor(color)
          || !(fields[4].equals("0") || fields[4].equals("1"))) return false;
      nextAllowed = next;
      saved = color;
      restoreSent = fields[4].equals("1");
      manualAt = manual;
      identity = fields[6];
      return true;
    } catch (NumberFormatException invalid) {
      return false;
    }
  }

  private static boolean validColor(int color) {
    return color >= 0
        && color <= 0xffffff
        && (color & 255) >= 2
        && (color & 255) <= 100
        && ((color >> 8) & 255) <= 100;
  }

  private static void forget(SharedPreferences prefs) {
    // Complete the change on this worker before reporting success to the monitor.
    if (!prefs.edit().remove("pendingHome").commit())
      android.util.Log.w("G9Light", "Could not remove Home recovery record");
  }

  static void load(Context ctx, Bundle out) {
    synchronized (Lamp.class) {
      SharedPreferences prefs = ctx.getSharedPreferences("home", 0);
      String record = prefs.getString("pendingHome", null);
      if (record == null) return;
      NightLight task = new NightLight();
      if (Bridge.lampEnabled(ctx)
          && task.recover(
              record,
              Boot.instance.boot,
              prefs.getLong("manual", 0),
              SystemClock.elapsedRealtime())) {
        task.fill(out);
      } else {
        forget(prefs);
      }
    }
  }

  private void fill(Bundle out) {
    out.putBoolean("sent", restoreSent);
    out.putLong("manual", manualAt);
    out.putInt("saved", saved);
    out.putLong("next", nextAllowed);
    out.putString("identity", identity);
  }

  void receive(Bundle data) {
    restoreSent = data.getBoolean("sent");
    manualAt = data.getLong("manual");
    saved = data.getInt("saved", -1);
    identity = data.getString("identity");
    nextAllowed = data.getLong("next");
  }

  void darken(Port port, long now) throws Exception {
    if (pending() || now < nextAllowed) {
      status = "间隔不足 60 秒，已跳过";
      return;
    }
    int before = port.read();
    if ((before & 255) <= 1) {
      status = "已是 0% 或 1%，跳过写入";
      return;
    }
    String id = port.identity();
    if (!port.allowWrite()) {
      status = "状态已变化，跳过关灯";
      return;
    }
    restoreSent = false;
    saved = before;
    identity = id;
    nextAllowed = now + COOLDOWN_MS;
    int reply = port.write(0);
    // Firmware stores 0 but reports 1. Do not trust an unrelated readback.
    if (reply != 0 && reply != 1) throw new IOException("无法确认熄灯");
    status = "已发送熄灯，待恢复 " + (saved & 255) + "%";
  }

  void restore(Port port) throws Exception {
    if (!pending()) return;
    if (!java.util.Objects.equals(identity, port.identity())) {
      abandon();
      return;
    }
    int actual = port.read();
    if (actual == saved) {
      status = "已保持原亮度";
      clear();
      return;
    }
    if (actual != 0 && actual != 1) {
      status = "检测到新设置，不覆盖";
      clear();
      return;
    }
    if (!port.allowWrite()) throw new IOException("待设备就绪再恢复");
    if (restoreSent) throw new IOException("等待确认原亮度");
    restoreSent = true;
    if (port.write(saved) != saved) throw new IOException("未确认恢复");
    status = "已恢复 Home 灯 " + (saved & 255) + "%";
    clear();
  }

  private void clear() {
    saved = -1;
    identity = null;
    restoreSent = false;
  }

  void abandon() {
    if (pending()) status = "请手动恢复 Home 灯至 " + (saved & 255) + "%";
    else status = "未能调灯，检查模式或 USB 占用";
    clear();
  }

  // Only expire a finished attempt. A service shutdown or APK replacement
  // must leave the checkpoint for the next monitor.
  void expire() {
    if (pending()) {
      Bundle b = new Bundle();
      b.putLong("next", nextAllowed);
      try {
        Engine.callApp("expireHome", b);
      } catch (Exception unavailable) {
        android.util.Log.w("G9Light", "Could not expire pending Home recovery");
      }
    }
    abandon();
  }

  static void expire(Context ctx, long expected) {
    synchronized (Lamp.class) {
      SharedPreferences prefs = ctx.getSharedPreferences("home", 0);
      String record = prefs.getString("pendingHome", null);
      if (record != null && record.startsWith("1|" + Boot.instance.boot + "|" + expected + "|"))
        forget(prefs);
    }
  }

  // Called only by the opt-in shell monitor. Use the system's temporary,
  // per-connection USB permission for this exact G9. Never set a default app.
  void transfer(boolean waking) throws Exception {
    if (!G9Port.ready(waking || Engine.keepUsb)) throw new IOException("非独占连接");
    UsbManager m = G9Port.shell.getSystemService(UsbManager.class);
    UsbDevice d = Lamp.pad(m);
    if (d == null) {
      if (waking) throw new IOException("等待 G9 重新连接");
      else status = "调灯仅支持安卓模式";
      return;
    }
    if (!waking && (!Engine.autoLamp || G9Port.interactive() || !Engine.enabled || Engine.stopping))
      return;
    // USB configuration transfers need an application context. Only the
    // installed advanced app receives this connection-scoped device grant.
    if (Engine.owner() != Engine.uid) throw new IOException("应用已变化");
    UsbManager.class
        .getMethod("grantPermission", UsbDevice.class, int.class)
        .invoke(m, d, Engine.uid);
    Bundle args = new Bundle();
    args.putString("device", d.getDeviceName());
    args.putLong("connection", G9Port.connectionTime());
    fill(args);
    args.putBoolean("wake", waking);
    // Assume a write was possible until the app reports otherwise.
    if (waking) restoreSent = true;
    Bundle result = Engine.callApp("home", args);
    if (result == null || !result.containsKey("status")) throw new IOException("未收到调灯结果");
    receive(result);
    status = result.getString("status");
    if (result.getBoolean("error")) throw new IOException("调灯未完成");
  }

  // Runs in the app, not in the shell. It only accepts the two bounded
  // transitions above. No arbitrary USB packets or commands are accepted.
  static Bundle dispatch(Context ctx, Bundle data) {
    NightLight task = new NightLight();
    task.receive(data);
    boolean waking = data.getBoolean("wake");
    Bundle result = new Bundle();
    try {
      long connection = data.getLong("connection");
      if (connection <= 0 || waking != task.pending() || (waking && !validColor(task.saved)))
        throw new IOException("设置无效");
      UsbManager manager = ctx.getSystemService(UsbManager.class);
      UsbDevice pad = Lamp.pad(manager);
      if (pad == null
          || !pad.getDeviceName().equals(data.getString("device"))
          || !manager.hasPermission(pad)) throw new IOException("设备已变化");
      task.apply(ctx, manager, pad, waking, connection);
    } catch (Exception e) {
      android.util.Log.w("G9Light", "Home transfer interrupted: " + e.getClass().getSimpleName());
      result.putBoolean("error", true);
    }
    result.putString("status", task.status);
    task.fill(result);
    return result;
  }

  private void apply(Context ctx, UsbManager m, UsbDevice d, boolean waking, long connection)
      throws Exception {
    Lamp lamp = new Lamp();
    lamp.connected(
        m,
        d,
        () -> {
          SharedPreferences prefs = ctx.getSharedPreferences("home", 0);
          long revision = prefs.getLong("manual", 0);
          int boot = Boot.instance.boot;
          String existing = prefs.getString("pendingHome", null);
          if (waking && (revision != manualAt || existing == null)) {
            status = "检测到手动调灯，保留新设置";
            clear();
            return null;
          }
          if (waking) {
            // The application holds the durable write marker, even if the
            // previous IPC reply was lost. Never trust a stale monitor's copy.
            NightLight stored = new NightLight();
            if (!stored.recover(existing, boot, revision, SystemClock.elapsedRealtime())
                || stored.nextAllowed != nextAllowed
                || stored.saved != saved
                || !stored.identity.equals(identity)) {
              status = "恢复记录已变化，跳过写入";
              clear();
              return null;
            }
            restoreSent = stored.restoreSent;
          } else if (existing != null) {
            throw new IOException("尚有待恢复的灯光");
          }
          manualAt = revision;
          Port p =
              new Port() {
                public int read() throws Exception {
                  return Lamp.value(lamp.read());
                }

                public int write(int value) throws Exception {
                  // Persist before either USB write. After a crash the first
                  // command may need recovery, the second may only be verified.
                  String record = snapshot(boot);
                  if (record == null || !prefs.edit().putString("pendingHome", record).commit())
                    throw new IOException("未能保存灯光恢复记录");
                  return lamp.writeAndRead(value);
                }

                public boolean allowWrite() throws Exception {
                  if (!waking
                      && (!Bridge.lampEnabled(ctx)
                          || ctx.getSystemService(PowerManager.class).isInteractive()))
                    return false;
                  return m.getDeviceList().size() == 1 && d.equals(Lamp.pad(m));
                }

                public String identity() {
                  return connection + "/" + d.getSerialNumber();
                }
              };
          if (waking) {
            restore(p);
            if (!pending()) forget(prefs);
          } else darken(p, SystemClock.elapsedRealtime());
          android.util.Log.i("G9Light", status);
          return null;
        });
  }
}
