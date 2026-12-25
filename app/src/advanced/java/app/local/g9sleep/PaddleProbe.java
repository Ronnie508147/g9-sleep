package app.local.g9sleep;

import android.app.AlertDialog;
import android.hardware.usb.UsbDevice;
import android.os.SystemClock;
import android.widget.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Opt-in foreground diagnostic. Only the temporary Android input submode may change. */
final class PaddleProbe {
  private final Main a;
  private final Lamp lamp = new Lamp();
  private final AtomicBoolean cancel = new AtomicBoolean();
  private final byte[] packet = new byte[64];
  private AlertDialog progress;

  PaddleProbe(Main a) {
    this.a = a;
  }

  void ask() {
    UsbDevice pad = Lamp.pad(a.usb);
    if (a.busy || a.pending >= 0) return;
    if (pad == null || !a.usb.hasPermission(pad)) {
      Toast.makeText(a, "请在安卓模式下先到「设备概览」点读取，允许 USB 访问。", Toast.LENGTH_LONG).show();
      return;
    }
    new AlertDialog.Builder(a)
        .setTitle("检测独立背键信号？")
        .setMessage(
            "仅在 R4、L4 均未分配时检测。请退出其他配置工具，保持亮屏。\n\n"
                + "将临时使用 GAME_HUB 子模式约 20 秒，结束后尝试恢复原子模式。不会改背键映射、写固件或启用独立返回。请按提示按住或松开，其他按键和摇杆保持不动。")
        .setNegativeButton("取消", null)
        .setPositiveButton("开始检测", (dialog, which) -> start(pad))
        .show();
  }

  private void start(UsbDevice pad) {
    if (a.busy || !a.active || !a.deck.testing()) return;
    a.busy = true;
    a.activeProbe = this;
    progress =
        new AlertDialog.Builder(a)
            .setTitle("背键信号检测")
            .setMessage("正在检查背键映射…")
            .setCancelable(false)
            .setNegativeButton("停止", null)
            .show();
    progress.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    progress
        .getButton(-2)
        .setOnClickListener(
            v -> {
              cancel.set(true);
              progress.setMessage("正在结束检测…");
            });
    a.worker.execute(
        () -> {
          String result;
          try {
            result = lamp.connected(a.usb, pad, this::run);
          } catch (Exception e) {
            result = "检测结束：" + e.getMessage();
          }
          String summary = result;
          a.h.post(
              () -> {
                a.busy = false;
                a.activeProbe = null;
                if (a.isDestroyed() || a.isFinishing()) return;
                progress.dismiss();
                if (!a.active) {
                  a.probeResult = summary;
                  return;
                }
                showResult(a, summary);
              });
        });
  }

  static void showResult(Main a, String summary) {
    new AlertDialog.Builder(a)
        .setTitle("背键检测结果")
        .setMessage(summary)
        .setPositiveButton("知道了", null)
        .show();
  }

  private void send(byte[] request) throws IOException {
    if (lamp.c.bulkTransfer(lamp.out, request, request.length, 350) != request.length)
      throw new IOException("USB 请求未确认");
  }

  private int readMode() throws IOException {
    send(Controller.frame(8, 2, 5, 0));
    long until = SystemClock.elapsedRealtime() + 700;
    while (SystemClock.elapsedRealtime() < until) {
      int n = lamp.c.bulkTransfer(lamp.in, packet, 64, 100);
      if (n >= 7 && Controller.has(packet, 7, 8, 2, 7, 0, 1)) return packet[5] & 255;
    }
    throw new IOException("未能确认安卓子模式");
  }

  private void switchTo(int sub) throws IOException {
    send(Controller.frame(8, 2, 7, 1, 1, sub));
    if (readMode() != sub) throw new IOException("子模式回读不一致");
  }

  private void check() throws IOException {
    if (cancel.get() || !a.active) throw new IOException("已停止");
  }

  private String run() throws IOException {
    check();
    Controller c = lamp.controller(() -> !cancel.get() && a.active);
    if (c.read(Controller.Item.R4)[0] != 0 || c.read(Controller.Item.L4)[0] != 0)
      return "R4 或 L4 已分配。请先备份，再手动设为「未分配」。本次未更改映射。";
    int initial = readMode();
    check();
    return PaddleSession.run(initial, this::switchTo, this::capture);
  }

  void stop() {
    cancel.set(true);
  }

  private String capture() throws IOException {
    PaddleSamples samples = new PaddleSamples();
    for (int step = 0; step < PaddleSamples.STEPS.length; step++) {
      check();
      String msg =
          "第 "
              + (step + 1)
              + " / "
              + PaddleSamples.STEPS.length
              + " 步\n\n"
              + PaddleSamples.STEPS[step]
              + "，保持到下一条提示。";
      a.h.post(
          () -> {
            if (!cancel.get()) progress.setMessage(msg);
          });
      long start = SystemClock.elapsedRealtime();
      while (SystemClock.elapsedRealtime() - start < 2200) {
        check();
        int n = lamp.c.bulkTransfer(lamp.in, packet, 64, 100);
        if (SystemClock.elapsedRealtime() - start >= 1250) samples.sample(step, packet, n);
      }
    }
    return samples.report();
  }
}
