package app.local.g9sleep;

import static android.view.KeyEvent.*;

import java.util.HashSet;

/** Per-controller button edges. L1 stays available to games, only the second key is filtered. */
final class MouseInput {
  static final String CHORD = "mouseChord", LEFT = "mouseLeft", SPEED = "mouseSpeed";
  static final int[] CHORD_KEYS = {0, KEYCODE_BUTTON_R1, KEYCODE_BUTTON_Y, KEYCODE_BUTTON_X};
  static final String[] LABELS = {"关闭", "LB + RB", "LB + Y", "LB + X"};

  enum Action {
    PASS,
    CONSUME,
    TOGGLE,
    PRESS,
    RELEASE,
    BACK
  }

  private boolean modifier;

  boolean directionKey(int code, int action, int repeat, boolean canceled, boolean selecting) {
    if (code != KEYCODE_DPAD_LEFT && code != KEYCODE_DPAD_RIGHT) return false;
    if (action == ACTION_UP) return held.remove(code);
    if (action != ACTION_DOWN) return false;
    if (held.contains(code)) return true;
    if (!selecting || canceled || repeat != 0) return false;
    held.add(code);
    return true;
  }

  private final HashSet<Integer> held = new HashSet<>();

  void reset() {
    modifier = false;
  }

  // A mode change is not an LB release. Keep both physical edges until their real UPs.
  // A forced exit (screen off, test page, notification, etc.) still disarms the chord.
  void onMouseExit(boolean toggledByThisPad) {
    if (!toggledByThisPad) reset();
  }

  Action key(
      int code,
      int action,
      int repeat,
      boolean canceled,
      boolean active,
      boolean running,
      int chord) {
    if (!active) reset();
    if (action == ACTION_UP) {
      if (code == KEYCODE_BUTTON_L1) reset();
      if (!held.remove(code)) return Action.PASS;
      return code == KEYCODE_BUTTON_A ? Action.RELEASE : Action.CONSUME;
    }
    if (action != ACTION_DOWN) return Action.PASS;
    if (held.contains(code)) return Action.CONSUME;
    if (!active || canceled || repeat != 0) return Action.PASS;
    if (code == KEYCODE_BUTTON_L1) {
      modifier = chord != 0;
      return Action.PASS;
    }
    Action result;
    if (modifier && chord == code && chord != 0) result = Action.TOGGLE;
    else if (running && code == KEYCODE_BUTTON_A) result = Action.PRESS;
    else if (running && code == KEYCODE_BUTTON_B) result = Action.BACK;
    else return Action.PASS;
    held.add(code);
    return result;
  }

  // Distances are fractions of the short screen edge per second.
  float vx, vy, scroll;

  void axes(float lx, float ly, float rx, float ry, boolean left, int speed) {
    float x = left ? lx : rx, y = left ? ly : ry;
    float length = (float) Math.hypot(x, y);
    float tilt = amount(length, .16f);
    float scale = (.18f + .82f * tilt) * tilt * speed / 100f / Math.max(.16f, length);
    vx = x * scale;
    vy = y * scale;
    float wheel = left ? ry : ly;
    scroll = Math.copySign(amount(Math.abs(wheel), .32f), wheel);
  }

  private static float amount(float value, float dead) {
    return Math.max(0f, Math.min(1f, (value - dead) / (1f - dead)));
  }

  static float advance(float value, float velocity, float elapsed, int shortEdge, int limit) {
    return Math.max(
        0f, Math.min(limit - 1f, value + velocity * shortEdge * Math.min(.05f, elapsed)));
  }
}
