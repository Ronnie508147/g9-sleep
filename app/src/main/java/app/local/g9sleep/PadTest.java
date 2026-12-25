package app.local.g9sleep;

import static android.view.KeyEvent.*;
import static android.view.MotionEvent.*;

import android.content.Context;
import android.graphics.*;
import android.hardware.input.InputManager;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Foreground-only Android events. Never claims the controller interface. */
final class PadTest implements InputManager.InputDeviceListener {
  private final LightActivity a;
  private final InputManager manager;
  private final Plot plot;
  private final TextView source, last;
  private final Set<Integer> held = new HashSet<>();
  private int id = -1;
  private final float[] axes = new float[8];
  private final int[] codes = {
    KEYCODE_BUTTON_A,
    KEYCODE_BUTTON_B,
    KEYCODE_BUTTON_X,
    KEYCODE_BUTTON_Y,
    KEYCODE_BUTTON_L1,
    KEYCODE_BUTTON_R1,
    KEYCODE_BUTTON_THUMBL,
    KEYCODE_BUTTON_THUMBR,
    KEYCODE_DPAD_UP,
    KEYCODE_DPAD_DOWN,
    KEYCODE_DPAD_LEFT,
    KEYCODE_DPAD_RIGHT,
    KEYCODE_BUTTON_SELECT,
    KEYCODE_BUTTON_START,
    KEYCODE_BUTTON_MODE
  };
  private final String[] labels = {
    "A", "B", "X", "Y", "LB", "RB", "L3", "R3", "↑", "↓", "←", "→", "视图", "菜单", "Home"
  };
  private final TextView[] keys = new TextView[codes.length];

  private boolean listening;

  PadTest(LightActivity a, LinearLayout parent) {
    this.a = a;
    manager = a.getSystemService(InputManager.class);
    LinearLayout[] columns = a.deck.columns(parent);
    LinearLayout p = columns[0], keysPane = columns[1];
    a.heading(p, R.drawable.ic_sticks, "摇杆与扳机");
    source = a.txt(p, "", 13, a.green, false, 8);
    plot = new Plot(a);
    p.addView(plot, new LinearLayout.LayoutParams(-1, a.dp(245)));
    a.rule(p);
    a.txt(p, "松开摇杆，观察光点是否回到中心。按下扳机，查看行程百分比。", 14, a.muted, false, 14);
    a.heading(keysPane, R.drawable.ic_gamepad, "按键响应   ·   长按 B 约 1 秒后松开退出");
    last = a.txt(keysPane, "", 14, a.mint, true, 12);
    for (int r = 0; r < 3; r++) {
      LinearLayout line = a.box(keysPane, true);
      a.top(line, r == 0 ? 22 : 8);
      for (int j = 0; j < 5; j++) {
        TextView key = a.txt(line, labels[r * 5 + j], 15, a.white, true, 0);
        key.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(60), 1);
        if (j < 4) lp.rightMargin = a.dp(7);
        key.setLayoutParams(lp);
        keys[r * 5 + j] = key;
      }
    }
    a.rule(keysPane);
    a.txt(keysPane, "背键显示映射后的目标键。", 14, a.muted, false, 14);
    a.paddleDetection(keysPane);
    reset();
  }

  void start() {
    if (listening) return;
    listening = true;
    manager.registerInputDeviceListener(this, a.h);
    choose();
  }

  void stop() {
    if (!listening) return;
    listening = false;
    manager.unregisterInputDeviceListener(this);
  }

  public void onInputDeviceAdded(int n) {
    if (id < 0) choose();
  }

  public void onInputDeviceChanged(int n) {
    if (n == id || id < 0) choose();
  }

  public void onInputDeviceRemoved(int n) {
    if (n == id) choose();
  }

  private boolean supported(InputDevice d) {
    if (d == null || d.isVirtual() || !d.supportsSource(InputDevice.SOURCE_JOYSTICK)) return false;
    int v = d.getVendorId(), p = d.getProductId();
    return (v == 0x3537 && p == 0x1136)
        || (v == 0x045e && p == 0x028e)
        || (v == 0x054c && p == 0x0ce6);
  }

  private void choose() {
    id = -1;
    reset();
    for (int n : manager.getInputDeviceIds()) {
      InputDevice d = manager.getInputDevice(n);
      if (supported(d)) {
        id = n;
        source.setText(a.getString(R.string.input_source, d.getName()));
        if (d.getVendorId() == 0x3537) return;
      }
    }
    if (id < 0) source.setText("等待手柄输入设备   ·   请检查连接");
  }

  void reset() {
    Arrays.fill(axes, 0);
    held.clear();
    last.setText("拨动摇杆或按下任意按键");
    Arrays.fill(lit, true);
    update();
  }

  private final boolean[] lit = new boolean[15];

  private void update() {
    for (int i = 0; i < codes.length; i++) {
      boolean down =
          held.contains(codes[i])
              || switch (i) {
                case 8 -> axes[7] < -.5f;
                case 9 -> axes[7] > .5f;
                case 10 -> axes[6] < -.5f;
                case 11 -> axes[6] > .5f;
                default -> false;
              };
      if (lit[i] != down) {
        keys[i].setBackground(a.shape(down ? a.green : a.chip, 10));
        keys[i].setTextColor(down ? a.bg : a.white);
        lit[i] = down;
      }
    }
    plot.invalidate();
  }

  boolean key(KeyEvent e) {
    if (id < 0 || e.getDeviceId() != id) return false;
    int k = e.getKeyCode();
    if (!KeyEvent.isGamepadButton(k) && Controller.indexOf(codes, k) < 0) return false;
    if (e.getAction() == KeyEvent.ACTION_DOWN) {
      held.add(k);
      int pos = Controller.indexOf(codes, k);
      String name =
          pos >= 0
              ? labels[pos]
              : KeyEvent.keyCodeToString(k).replace("KEYCODE_BUTTON_", "").replace("KEYCODE_", "");
      if (e.getRepeatCount() == 0)
        last.setText(a.getString(R.string.input_key, name, k, e.getScanCode()));
    } else held.remove(k);
    update();
    return true;
  }

  boolean motion(MotionEvent e) {
    if (id < 0 || e.getDeviceId() != id || !e.isFromSource(InputDevice.SOURCE_JOYSTICK))
      return false;
    InputDevice d = e.getDevice();
    if (d == null) return true;
    if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
      reset();
      return true;
    }
    axes[0] = e.getAxisValue(AXIS_X);
    axes[1] = e.getAxisValue(AXIS_Y);
    axes[2] = e.getAxisValue(d.getMotionRange(AXIS_Z) != null ? AXIS_Z : AXIS_RX);
    axes[3] = e.getAxisValue(d.getMotionRange(AXIS_RZ) != null ? AXIS_RZ : AXIS_RY);
    axes[4] = Math.max(e.getAxisValue(AXIS_LTRIGGER), e.getAxisValue(AXIS_BRAKE));
    axes[5] = Math.max(e.getAxisValue(AXIS_RTRIGGER), e.getAxisValue(AXIS_GAS));
    axes[6] = e.getAxisValue(AXIS_HAT_X);
    axes[7] = e.getAxisValue(AXIS_HAT_Y);
    update();
    return true;
  }

  final class Plot extends View {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Plot(Context ctx) {
      super(ctx);
      p.setTextAlign(Paint.Align.CENTER);
      p.setTypeface(Typeface.MONOSPACE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
      float w = getWidth() / 2f, r = Math.min(w * .36f, a.dp(70)), y = a.dp(88);
      for (int i = 0; i < 2; i++) {
        float x = (i + .5f) * w;
        int tint = i == 0 ? a.mint : a.green;
        p.setColor(a.bg);
        canvas.drawCircle(x, y, r, p);
        p.setColor(0xff444863);
        p.setStrokeWidth(a.dp(1));
        canvas.drawLine(x - r, y, x + r, y, p);
        canvas.drawLine(x, y - r, x, y + r, p);
        p.setStyle(Paint.Style.STROKE);
        canvas.drawCircle(x, y, r, p);
        canvas.drawCircle(x, y, r * .5f, p);
        p.setStyle(Paint.Style.FILL);
        float dx = axes[i * 2], dy = axes[i * 2 + 1];
        p.setColor(tint);
        p.setStrokeWidth(a.dp(2));
        canvas.drawLine(x, y, x + dx * r, y + dy * r, p);
        p.setColor(0x44ffffff & (tint | 0xff000000));
        canvas.drawCircle(x + dx * r, y + dy * r, a.dp(12), p);
        p.setColor(tint);
        canvas.drawCircle(x + dx * r, y + dy * r, a.dp(6), p);
        p.setTextSize(Math.min(a.dp(14), w / 14f));
        canvas.drawText(
            String.format(Locale.ROOT, "%s  %+.2f  %+.2f", i == 0 ? "LS" : "RS", dx, dy),
            x,
            a.dp(183),
            p);
        float t =
            held.contains(i == 0 ? KEYCODE_BUTTON_L2 : KEYCODE_BUTTON_R2) && axes[4 + i] == 0
                ? 1
                : Math.max(0, Math.min(1, axes[4 + i]));
        canvas.drawText((i == 0 ? "LT   " : "RT   ") + Math.round(t * 100) + "%", x, a.dp(211), p);
        float l = x - w * .39f, width = w * .78f;
        p.setColor(a.chip);
        canvas.drawRoundRect(l, a.dp(224), l + width, a.dp(234), 6, 6, p);
        p.setColor(tint);
        canvas.drawRoundRect(l, a.dp(224), l + width * t, a.dp(234), 6, 6, p);
      }
    }
  }
}
