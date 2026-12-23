package app.local.g9sleep;

import android.content.Context;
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
    if (!port.allowWrite()) {
      abandon();
      return;
    }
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

  // Called only by the opt-in shell monitor. Use the system's temporary,
  // per-connection USB permission for this exact G9. Never set a default app.
  void transfer(boolean waking) throws Exception {
    if (!G9Port.ready()) throw new IOException("非独占连接");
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
    args.putInt("saved", saved);
    args.putString("identity", identity);
    args.putLong("next", nextAllowed);
    args.putBoolean("wake", waking);
    args.putBoolean("sent", restoreSent);
    args.putLong("manual", manualAt);
    // Assume a write was possible until the app reports otherwise.
    if (waking) restoreSent = true;
    Bundle result = Engine.callApp("home", args);
    if (result == null || !result.containsKey("status")) throw new IOException("未收到调灯结果");
    restoreSent = result.getBoolean("sent", waking);
    manualAt = result.getLong("manual", manualAt);
    saved = result.getInt("saved", -1);
    identity = result.getString("identity");
    nextAllowed = result.getLong("next");
    status = result.getString("status");
    if (result.getBoolean("error")) throw new IOException("调灯未完成");
  }

  // Runs in the app, not in the shell. It only accepts the two bounded
  // transitions above. No arbitrary USB packets or commands are accepted.
  static Bundle dispatch(Context ctx, Bundle data) {
    NightLight task = new NightLight();
    task.restoreSent = data.getBoolean("sent");
    task.manualAt = data.getLong("manual");
    task.saved = data.getInt("saved", -1);
    task.identity = data.getString("identity");
    task.nextAllowed = data.getLong("next");
    boolean waking = data.getBoolean("wake");
    Bundle result = new Bundle();
    try {
      if (waking != task.pending()
          || (waking
              && ((task.saved & 255) < 2
                  || (task.saved & 255) > 100
                  || ((task.saved >> 8) & 255) > 100
                  || task.saved > 0xffffff))) throw new IOException("设置无效");
      UsbManager manager = ctx.getSystemService(UsbManager.class);
      UsbDevice pad = Lamp.pad(manager);
      if (pad == null
          || !pad.getDeviceName().equals(data.getString("device"))
          || !manager.hasPermission(pad)) throw new IOException("设备已变化");
      task.apply(ctx, manager, pad, waking);
    } catch (Exception e) {
      android.util.Log.w("G9Light", "Home transfer interrupted: " + e.getClass().getSimpleName());
      result.putBoolean("error", true);
    }
    result.putString("status", task.status);
    result.putBoolean("sent", task.restoreSent);
    result.putLong("manual", task.manualAt);
    result.putInt("saved", task.saved);
    result.putLong("next", task.nextAllowed);
    result.putString("identity", task.identity);
    return result;
  }

  private void apply(Context ctx, UsbManager m, UsbDevice d, boolean waking) throws Exception {
    Lamp lamp = new Lamp();
    lamp.connected(
        m,
        d,
        () -> {
          long revision = ctx.getSharedPreferences("home", 0).getLong("manual", 0);
          if (waking && revision != manualAt) {
            status = "检测到手动调灯，保留新设置";
            clear();
            return null;
          }
          manualAt = revision;
          Port p =
              new Port() {
                public int read() throws Exception {
                  return Lamp.value(lamp.read());
                }

                public int write(int value) throws Exception {
                  return lamp.writeAndRead(value);
                }

                public boolean allowWrite() throws Exception {
                  if (!waking && ctx.getSystemService(PowerManager.class).isInteractive())
                    return false;
                  return m.getDeviceList().size() == 1 && d.equals(Lamp.pad(m));
                }

                public String identity() {
                  return d.getSerialNumber();
                }
              };
          if (waking) restore(p);
          else darken(p, SystemClock.elapsedRealtime());
          return null;
        });
  }
}
