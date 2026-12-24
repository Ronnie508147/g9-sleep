package app.local.g9sleep;

import static android.view.MotionEvent.*;
import static android.view.WindowManager.LayoutParams.*;
import static app.local.g9sleep.MouseInput.*;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.Toast;

/** Main-thread, non-interactive accessibility overlay. Only alive during a mouse session. */
@android.annotation.SuppressLint("ViewConstructor") // Created by a bound service, never inflated.
final class PadMouse extends View implements Choreographer.FrameCallback {
  private final PadNavigation service;
  private final SharedPreferences prefs;
  private final WindowManager windows;
  private final MouseInput motion = new MouseInput();
  private boolean tapped;
  private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float dp;
  private float x, y;
  private long frameTime, nextScroll;
  private MousePanel slider;
  private boolean waitForCenter;
  private SpeedAdjuster adjuster;
  private final Runnable repeat = this::adjust;

  private boolean pressed() {
    return slider != null || tapped;
  }

  private boolean scheduled, visible, stopped, swiping;
  private final Runnable hide =
      () -> {
        if (!pressed()) {
          visible = false;
          invalidate();
        }
      };
  final int device;

  PadMouse(PadNavigation service, int id) {
    super(service);
    this.service = service;
    device = id;
    prefs = PadNavigation.preferences(service);
    windows = service.getSystemService(WindowManager.class);
    dp = getResources().getDisplayMetrics().density;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    setLayoutDirection(LAYOUT_DIRECTION_LTR);
  }

  void show() {
    WindowManager.LayoutParams p =
        new WindowManager.LayoutParams(
            MATCH_PARENT,
            MATCH_PARENT,
            TYPE_ACCESSIBILITY_OVERLAY,
            FLAG_NOT_FOCUSABLE
                | FLAG_NOT_TOUCHABLE
                | FLAG_LAYOUT_IN_SCREEN
                | FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT);
    p.setFitInsetsTypes(0);
    p.layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    p.gravity = Gravity.TOP | Gravity.START;
    p.setTitle("G9 手柄鼠标");
    windows.addView(this, p);
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldW, int oldH) {
    if (stopped) return;
    reset();
    x = w / 2f;
    y = h / 2f;
    reveal();
  }

  private void reveal() {
    visible = true;
    removeCallbacks(hide);
    if (!pressed() && !scheduled) postDelayed(hide, 3000);
    invalidate();
  }

  boolean editingSpeed() {
    if (slider != null && slider != Main.activeMousePanel()) finishSlider(false);
    return slider != null;
  }

  private void finishSlider(boolean save) {
    removeCallbacks(repeat);
    MousePanel panel = slider;
    slider = null;
    adjuster = null;
    tapped = false;
    waitForCenter = motion.vx != 0 || motion.vy != 0 || motion.scroll != 0;
    motion.axes(0, 0, 0, 0, false, 100);
    panel.finish(save && panel == Main.activeMousePanel());
    if (!stopped) reveal();
  }

  private void adjust() {
    removeCallbacks(repeat);
    if (!editingSpeed()) return;
    if (!service.usable()) {
      reset();
      return;
    }
    long now = SystemClock.uptimeMillis();
    int step = adjuster.step(now);
    if (step != 0) slider.adjust(step);
    long delay = adjuster.delay(now);
    if (delay > 0) postDelayed(repeat, delay);
  }

  void direction(int sign, boolean down) {
    if (!editingSpeed()) return;
    adjuster.key(sign, down);
    adjust();
  }

  boolean back() {
    boolean editing = editingSpeed();
    release(true);
    return editing;
  }

  void reset() {
    if (slider != null) finishSlider(false);
    if (scheduled) Choreographer.getInstance().removeFrameCallback(this);
    scheduled = false;
    motion.axes(0, 0, 0, 0, false, 100);
    tapped = false;
    if (!stopped && isAttachedToWindow()) reveal();
  }

  void close() {
    stopped = true;
    reset();
    removeCallbacks(hide);
    windows.removeViewImmediate(this);
  }

  void motion(MotionEvent event) {
    if (stopped
        || event.getDeviceId() != device
        || !event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return;
    if (event.getActionMasked() == ACTION_CANCEL) {
      reset();
      return;
    }
    InputDevice pad = event.getDevice();
    if (pad == null || event.getActionMasked() != ACTION_MOVE) return;
    int rx = pad.getMotionRange(AXIS_Z) != null ? AXIS_Z : AXIS_RX;
    int ry = pad.getMotionRange(AXIS_RZ) != null ? AXIS_RZ : AXIS_RY;
    motion.axes(
        event.getAxisValue(AXIS_X),
        event.getAxisValue(AXIS_Y),
        event.getAxisValue(rx),
        event.getAxisValue(ry),
        prefs.getBoolean(LEFT, false),
        prefs.getInt(SPEED, 100));
    if (editingSpeed()) {
      adjuster.axes(event.getAxisValue(AXIS_X), event.getAxisValue(AXIS_HAT_X));
      adjust();
      return;
    }
    if (waitForCenter) {
      waitForCenter = motion.vx != 0 || motion.vy != 0 || motion.scroll != 0;
      if (waitForCenter) {
        motion.axes(0, 0, 0, 0, false, 100);
        return;
      }
    }
    if (!scheduled && moving()) {
      frameTime = System.nanoTime();
      schedule();
      reveal();
    }
  }

  private boolean moving() {
    return !pressed() && (motion.vx != 0 || motion.vy != 0 || motion.scroll != 0);
  }

  private void schedule() {
    scheduled = true;
    Choreographer.getInstance().postFrameCallback(this);
  }

  @Override
  public void doFrame(long nanos) {
    scheduled = false;
    if (stopped) return;
    if (!service.usable()) {
      PadNavigation.stopMouse();
      return;
    }
    int w = getWidth(), h = getHeight();
    float dt = Math.max(0, (nanos - frameTime) * 1e-9f);
    frameTime = nanos;
    if (pressed()) return;
    if (w > 0 && h > 0) {
      int shortEdge = Math.min(w, h);
      x = advance(x, motion.vx, dt, shortEdge, w);
      y = advance(y, motion.vy, dt, shortEdge, h);
      long now = SystemClock.uptimeMillis();
      if (motion.scroll != 0 && !swiping && now >= nextScroll) {
        float length = Math.min(h * .48f, shortEdge * (.09f + .27f * Math.abs(motion.scroll)));
        float center = Math.max(length / 2 + 1, Math.min(h - 2 - length / 2, y));
        float half = Math.copySign(length / 2, motion.scroll);
        Path path = new Path();
        path.moveTo(x, center + half);
        path.lineTo(x, center - half);
        nextScroll = now + 270;
        send(path, 210, true);
      }
    }
    if (moving()) schedule();
    reveal();
  }

  void press() {
    if (stopped || getWidth() == 0 || getHeight() == 0) return;
    editingSpeed();
    tapped = true;
    reveal();
  }

  void release(boolean cancel) {
    if (cancel || stopped || !service.usable()) {
      reset();
      return;
    }
    if (!tapped) return;
    tapped = false;
    if (slider != null) {
      finishSlider(true);
      return;
    }
    MousePanel panel = Main.activeMousePanel();
    if (panel != null && panel.selectSpeed(x, y)) {
      slider = panel;
      adjuster = new SpeedAdjuster();
    } else {
      Path tap = new Path();
      tap.moveTo(x, y);
      send(tap, 60, false);
    }
    motion.axes(0, 0, 0, 0, false, 100);
    reveal();
  }

  private void send(Path path, long duration, boolean scroll) {
    GestureDescription gesture =
        new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path, 0, duration))
            .build();
    AccessibilityService.GestureResultCallback callback =
        new AccessibilityService.GestureResultCallback() {
          @Override
          public void onCompleted(GestureDescription ignored) {
            if (scroll) swiping = false;
          }

          @Override
          public void onCancelled(GestureDescription ignored) {
            if (scroll) swiping = false;
            else if (!stopped) Toast.makeText(service, "触摸中断，请松开摇杆后重试", Toast.LENGTH_SHORT).show();
          }
        };
    if (scroll) swiping = true;
    try {
      if (service.dispatchGesture(gesture, callback, null)) return;
    } catch (IllegalStateException | SecurityException unavailable) {
      // A service can be disconnected or lose gesture access during dispatch.
    }
    if (!stopped) {
      swiping = false;
      PadNavigation.stopMouse();
      Toast.makeText(service, "无法模拟触摸，请重新开启无障碍服务", Toast.LENGTH_SHORT).show();
    }
  }

  @Override
  protected void onDraw(Canvas canvas) {
    if (!visible) return;
    ink.setStyle(Paint.Style.STROKE);
    ink.setColor(0xe0121322);
    ink.setStrokeWidth(5 * dp);
    canvas.drawCircle(x, y, 10 * dp, ink);
    ink.setStrokeWidth(2.5f * dp);
    ink.setColor(pressed() ? 0xffffce98 : 0xff8cffde);
    canvas.drawCircle(x, y, 10 * dp, ink);
    ink.setStyle(Paint.Style.FILL);
    ink.setColor(0xff141526);
    canvas.drawCircle(x, y, 3.5f * dp, ink);
    ink.setColor(Color.WHITE);
    canvas.drawCircle(x, y, 2 * dp, ink);
  }
}
