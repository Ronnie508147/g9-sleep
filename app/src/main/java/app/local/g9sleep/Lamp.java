package app.local.g9sleep;

import android.content.*;
import android.hardware.usb.*;
import java.io.*;
import java.util.*;

/** USB channel and Home lamp. GCM reference: JRobertoMA/g9-control-center docs 01–04. */
final class Lamp {
  static final int PRESET_BRIGHTNESS = 20;

  static boolean isPad(int vendor, int product, String name) {
    return vendor == 0x3537 && product == 0x1136 && "Legion Gaming Controller G9 2026".equals(name);
  }

  static UsbDevice pad(UsbManager mgr) {
    UsbDevice result = null;
    for (UsbDevice d : mgr.getDeviceList().values()) {
      if (isPad(d.getVendorId(), d.getProductId(), d.getProductName())) {
        if (result != null) return null;
        result = d;
      }
    }
    return result;
  }

  UsbDeviceConnection c;
  UsbEndpoint out, in;

  static byte sum(byte[] a, int n) {
    int s = 0;
    for (int i = 0; i < n; i++) s += a[i] & 255;
    return (byte) s;
  }

  static byte[] home(int action, int h, int s, int b) {
    byte[] a =
        action == 0
            ? new byte[] {5, 8, 6, 0, (byte) 194, 0}
            : new byte[] {5, 8, 10, 1, (byte) 194, (byte) h, (byte) s, (byte) b, 1, 0};
    a[a.length - 1] = sum(a, a.length - 1);
    return a;
  }

  static boolean valid(byte[] a, int n) {
    return a != null
        && n <= a.length
        && n >= 10
        && a[0] == 5
        && a[1] == 8
        && a[2] == 10
        && a[4] == (byte) 194
        && a[8] == 1
        && (a[6] & 255) <= 100
        && (a[7] & 255) <= 100
        && sum(a, 9) == a[9];
  }

  byte[] read() throws IOException {
    byte[] q = home(0, 0, 0, 0), a = new byte[64];
    for (int i = 0; i < 3; i++) {
      if (c.bulkTransfer(out, q, q.length, 450) != q.length) continue;
      for (int j = 0; j < 4; j++) {
        int n = c.bulkTransfer(in, a, 64, 420);
        if (n <= 0) break;
        if (valid(a, n) && a[3] == 0) return Arrays.copyOf(a, 10);
      }
    }
    throw new IOException("未读到 Home 灯配置，未继续写入");
  }

  static int value(byte[] a) {
    return (a[5] & 255) * 65536 + (a[6] & 255) * 256 + (a[7] & 255);
  }

  static String label(int v) {
    return "亮度 " + (v & 255) + "% · 饱和度 " + ((v >> 8) & 255) + "%";
  }

  // The firmware reports 1 for both B=0 and B=1. Never deduplicate either
  // explicit request on readback alone, even across mode changes.
  static int target(int op, int before) {
    if (op == 1 || op == 100) return 0;
    if (op < 101 || op > 200) throw new IllegalArgumentException("亮度超出范围");
    return (before & 0xffff00) | (op - 100);
  }

  static boolean mustWrite(int target, int before) {
    return (target & 255) <= 1 || target != before;
  }

  // B=0 is sent as black. Only recover the last hue if this app explicitly
  // turned Home off and the readback is still consistent with that command.
  static int resumeColor(int before, int last, int saved) {
    return (before == 0 || before == 1) && last == 0 && saved >= 0 ? saved : before;
  }

  static int display(int op, int target, int raw, int previous) throws IOException {
    if (op == 0) return raw == 1 && previous == 0 ? 0 : raw;
    if (target == 0 && raw == 1) return 0;
    if (raw != target) throw new IOException("手柄回读为 " + label(raw) + "，请核对");
    return raw;
  }

  interface Readback {
    int read() throws IOException;
  }

  static int settle(int target, Readback readback) throws IOException {
    int raw = -1;
    for (int i = 0; i < 3; i++) {
      if (i > 0)
        try {
          Thread.sleep(75L * i);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw new IOException("读取已中断", e);
        }
      try {
        raw = readback.read();
      } catch (IOException e) {
        if (i == 2) throw e;
        continue;
      }
      if (raw == target || (target == 0 && raw == 1)) break;
    }
    return raw;
  }

  int writeAndRead(int target) throws IOException {
    return writeAndRead(target, false);
  }

  private int writeAndRead(int target, boolean verify) throws IOException {
    if (BuildConfig.READ_ONLY) throw new IOException("只读测试版不可写入");
    byte[] q = home(1, target >> 16, (target >> 8) & 255, target & 255);
    if (c.bulkTransfer(out, q, q.length, 500) != q.length) throw new IOException("写入未确认，请重新读取");
    byte[] ack = new byte[64];
    c.bulkTransfer(in, ack, 64, 500);
    return verify ? settle(target, () -> value(read())) : value(read());
  }

  Controller controller(java.util.function.BooleanSupplier allowed) {
    return new Controller(
        new Controller.Wire() {
          public void send(byte[] q) throws IOException {
            if (!allowed.getAsBoolean()) throw new IOException("连接已变化或已退出，请重新读取");
            if (BuildConfig.READ_ONLY && !Controller.readRequest(q))
              throw new IOException("只读测试版不可写入");
            if (c.bulkTransfer(out, q, q.length, 450) != q.length)
              throw new IOException("USB 传输中断");
          }

          public byte[] receive() {
            byte[] a = new byte[64];
            int n = c.bulkTransfer(in, a, a.length, 420);
            return n > 0 ? Arrays.copyOf(a, n) : null;
          }
        });
  }

  interface Transaction<T> {
    T run() throws Exception;
  }

  <T> T connected(UsbManager m, UsbDevice d, Transaction<T> transaction) throws Exception {
    synchronized (Lamp.class) {
      if (!d.equals(pad(m))) throw new IOException("请确认 G9 已接好");
      UsbInterface face = null;
      for (int i = 0; i < d.getInterfaceCount(); i++) {
        UsbInterface f = d.getInterface(i);
        if (f.getInterfaceClass() != 3 || f.getEndpointCount() != 2) continue;
        UsbEndpoint a = f.getEndpoint(0), b = f.getEndpoint(1);
        if (a.getAddress() == 3 && b.getAddress() == 131) {
          in = b;
          out = a;
          face = f;
        }
        if (b.getAddress() == 3 && a.getAddress() == 131) {
          in = a;
          out = b;
          face = f;
        }
      }
      if (face == null || in.getMaxPacketSize() != 64 || out.getMaxPacketSize() != 64)
        throw new IOException("手柄配置接口不匹配");
      c = m.openDevice(d);
      if (c == null) throw new IOException("请重新授权 USB");
      try {
        if (!c.claimInterface(face, true))
          throw new IOException("G9 配置接口暂不可用，请退出盖世游戏或极致操控的手柄设置页后重试");
        try {
          return transaction.run();
        } finally {
          c.releaseInterface(face);
        }
      } finally {
        c.close();
      }
    }
  }

  static void manualChange(Context ctx) {
    android.content.SharedPreferences p = ctx.getSharedPreferences("home", 0);
    // A manual Home command (including explicit off) supersedes a pending wake.
    // This runs on the USB worker under Lamp.class, before sending the command.
    if (!p.edit().remove("pendingHome").putLong("manual", p.getLong("manual", 0) + 1).commit())
      throw new IllegalStateException("无法保存手动调灯记录，未写入");
  }

  String apply(Context ctx, UsbManager m, UsbDevice d, int op) throws Exception {
    return connected(
        m,
        d,
        () -> {
          SharedPreferences prefs = ctx.getSharedPreferences("home", 0);
          int before = value(read());
          if (prefs.getInt("backup", -1) < 0) {
            if (!prefs.edit().putInt("backup", before).commit()) throw new IOException("备份失败，未修改");
          }
          int last = prefs.getInt("last", -1);
          int color = resumeColor(before, last, prefs.getInt("beforeOff", -1));
          int after = before, desired = before;
          if (op != 0) {
            desired = target(op, color);
            manualChange(ctx);
            if (mustWrite(desired, before)) {
              after = writeAndRead(desired, true);
            }
          }
          int shown;
          try {
            shown = display(op, desired, after, last);
          } catch (IOException mismatch) {
            // Show the last verified device state, without claiming the requested setting took
            // effect.
            prefs
                .edit()
                .putInt("raw", after)
                .putInt("last", display(0, after, after, last))
                .apply();
            throw mismatch;
          }
          SharedPreferences.Editor edit = prefs.edit().putInt("last", shown).putInt("raw", after);
          if (op == 1 || op == 100) edit.putInt("beforeOff", color);
          else if (shown != 0) edit.remove("beforeOff");
          edit.apply();
          if (shown == 0)
            return (op == 0 ? "上次设置 0%" : "已发送熄灯指令 0%") + "  ·  手柄回报 " + (after & 255) + "%";
          return (op == 0 ? "已读取" : "已设置") + "  ·  " + label(shown);
        });
  }
}
