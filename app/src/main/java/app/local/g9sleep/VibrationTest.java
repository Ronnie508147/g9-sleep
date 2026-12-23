package app.local.g9sleep;

import static android.os.SystemClock.elapsedRealtime;
import static android.view.MotionEvent.*;

import android.hardware.usb.UsbDevice;
import android.util.Log;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.*;
import java.io.IOException;

/** Only active in the vibration editor. Motor I/O shares the settings worker and USB lock. */
final class VibrationTest {
  private final LightActivity a;
  private final UsbDevice device;
  private final TextView status;
  private final Button[] buttons = new Button[3];
  private final String[] names = {"左侧", "右侧", "双侧"};
  private MotorPulse pulse;
  private boolean releaseRequired;
  private int keys, highlighted;

  VibrationTest(LightActivity a, UsbDevice d, LinearLayout parent) {
    this.a = a;
    device = d;
    LinearLayout header = a.box(parent, true);
    a.top(header, 16);
    header.setGravity(Gravity.CENTER_VERTICAL);
    a.weight(a.txt(header, "震动测试", 16, a.white, true, 0));
    status = a.txt(header, "", 13, a.green, true, 0);
    a.size(status, -2, -2);
    LinearLayout row = a.box(parent, true);
    for (int i = 0; i < 3; i++) {
      int side = i + 1;
      buttons[i] = a.btn(row, names[i] + "测试", v -> tap(side));
      a.top(buttons[i], 8);
    }
    show(0, "轻点 1 秒 · 按住扳机持续震动");
  }

  private void show(int side, String message) {
    highlighted = side;
    status.setText(message);
    for (int i = 0; i < 3; i++) {
      boolean on = side == i + 1;
      a.fill(buttons[i], on ? a.mint : 0xff393451, on ? a.bg : 0xffe4dfff);
      buttons[i].setText(on ? "停止" : names[i] + "测试");
    }
  }

  private boolean ready() {
    return a.deck.vibration == this
        && a.deck.page == Deck.PROFILES
        && a.active
        && a.hasWindowFocus()
        && !a.busy
        && !BuildConfig.READ_ONLY
        && !BuildConfig.DESIGN_PREVIEW;
  }

  private void tap(int side) {
    if (!ready()) return;
    boolean cancel = highlighted == side;
    stop();
    if (!cancel) start(false, MotorPulse.axes(side == 2 ? 0 : 1, side == 1 ? 0 : 1));
  }

  private boolean matches(InputDevice d) {
    return d != null
        && !d.isVirtual()
        && d.getVendorId() == device.getVendorId()
        && d.getProductId() == device.getProductId()
        && d.supportsSource(InputDevice.SOURCE_JOYSTICK);
  }

  void motion(MotionEvent e) {
    if (!ready() || !e.isFromSource(InputDevice.SOURCE_JOYSTICK) || !matches(e.getDevice())) return;
    if (e.getActionMasked() == ACTION_CANCEL) {
      stop();
      return;
    }
    if (e.getActionMasked() != ACTION_MOVE) return;
    triggers(
        MotorPulse.axes(
            Math.max(e.getAxisValue(AXIS_BRAKE), e.getAxisValue(AXIS_LTRIGGER)),
            Math.max(e.getAxisValue(AXIS_GAS), e.getAxisValue(AXIS_RTRIGGER))));
  }

  boolean key(KeyEvent e) {
    int bit =
        switch (e.getKeyCode()) {
          case KeyEvent.KEYCODE_BUTTON_L2 -> 255;
          case KeyEvent.KEYCODE_BUTTON_R2 -> 65280;
          default -> 0;
        };
    if (bit == 0 || !ready() || !matches(e.getDevice())) return false;
    InputDevice d = e.getDevice();
    if (d.getMotionRange(AXIS_BRAKE) == null
        && d.getMotionRange(AXIS_LTRIGGER) == null
        && d.getMotionRange(AXIS_GAS) == null
        && d.getMotionRange(AXIS_RTRIGGER) == null) {
      keys = e.getAction() == KeyEvent.ACTION_DOWN && !e.isCanceled() ? keys | bit : keys & ~bit;
      triggers(keys);
    }
    return true;
  }

  private void triggers(int output) {
    if (output == 0) {
      if (pulse != null && pulse.held) stop();
      if (releaseRequired && pulse == null) show(0, "轻点 1 秒 · 按住扳机持续震动");
      releaseRequired = false;
      return;
    }
    if (releaseRequired) return;
    if (pulse == null || !pulse.held) {
      stop();
      start(true, output);
    } else {
      pulse.change(output);
      if (highlighted != MotorPulse.sides(output)) running(output);
    }
  }

  private void running(int output) {
    int side = MotorPulse.sides(output);
    show(side, names[side - 1] + "测试中 · " + (pulse.held ? "松开即停" : "1 秒"));
  }

  void stop() {
    if (pulse == null) return;
    if (pulse.held) {
      releaseRequired = true;
      keys = 0;
    }
    pulse.change(0);
    pulse = null;
    show(0, "轻点 1 秒 · 按住扳机持续震动");
  }

  private void start(boolean held, int output) {
    MotorPulse task = new MotorPulse(held, output, elapsedRealtime());
    pulse = task;
    running(output);
    a.worker.execute(
        () -> {
          String error = null;
          try {
            if (task.at(elapsedRealtime()) == 0) return;
            Lamp usb = new Lamp();
            usb.connected(
                a.usb,
                device,
                () -> {
                  try {
                    int last = 0;
                    for (int sent; (sent = task.at(elapsedRealtime())) != 0; ) {
                      send(usb, sent);
                      if (last != MotorPulse.sides(sent)) {
                        last = MotorPulse.sides(sent);
                        Log.i("G9Motor", (held ? "trigger " : "tap ") + last);
                      }
                      task.await(sent, elapsedRealtime());
                    }
                  } finally {
                    send(usb, 0);
                    Log.i("G9Motor", "stop");
                  }
                  return null;
                });
          } catch (Exception e) {
            error = e.getMessage() == null ? "请检查 USB 连接" : e.getMessage();
          } finally {
            String failure = error;
            a.h.post(
                () -> {
                  if (pulse != task) return;
                  stop();
                  if (failure != null) status.setText(a.getString(R.string.failed, failure));
                  else if (held) status.setText("已停  ·  松开扳机再试");
                });
          }
        });
  }

  private static void send(Lamp usb, int output) throws IOException {
    byte[] data = MotorPulse.report(output);
    if (usb.c.bulkTransfer(usb.out, data, data.length, 120) != data.length)
      throw new IOException("USB 传输中断");
  }
}
