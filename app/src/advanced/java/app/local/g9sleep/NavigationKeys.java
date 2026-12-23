package app.local.g9sleep;

import static android.view.KeyEvent.*;

import java.util.HashSet;
import java.util.Set;

/** One state per physical input device. Consume both edges, even during a settings change. */
final class NavigationKeys {
  enum Mode {
    ANDROID,
    XBOX,
    DS5,
    OTHER;

    static Mode identify(int vendor, int product) {
      if (vendor == 0x3537 && product == 0x1136) return ANDROID;
      if (vendor == 0x045e && product == 0x028e) return XBOX;
      if (vendor == 0x054c && product == 0x0ce6) return DS5;
      return OTHER;
    }
  }

  enum Result {
    PASS,
    CONSUME,
    BACK,
    HOME
  }

  static final int GAP = 400;
  private final Set<Integer> held = new HashSet<>();
  private int previousKey = -1;
  private long firstDown = -1;

  void cancelDouble() {
    firstDown = -1;
    previousKey = -1;
  }

  Result accept(
      Mode mode,
      int key,
      int action,
      int repeat,
      boolean canceled,
      long time,
      int backKey,
      boolean desktop,
      boolean active) {
    if (!active) cancelDouble();
    if (action == ACTION_UP) {
      if (canceled) cancelDouble();
      return held.remove(key) ? Result.CONSUME : Result.PASS;
    }
    if (action != ACTION_DOWN) return Result.PASS;
    if (held.contains(key)) return Result.CONSUME;
    if (!active || canceled || repeat != 0 || mode == Mode.OTHER) return Result.PASS;
    boolean back = (key == KEYCODE_BUTTON_THUMBR || key == KEYCODE_BUTTON_THUMBL) && key == backKey;
    boolean logo =
        (key == KEYCODE_BUTTON_MODE || key == KEYCODE_HOME) && mode != Mode.ANDROID && desktop;
    if (!back && !logo) return Result.PASS;
    held.add(key);
    if (back) {
      cancelDouble();
      return Result.BACK;
    }
    if (previousKey == key && time > firstDown && time - firstDown <= GAP) {
      cancelDouble();
      return Result.HOME;
    }
    previousKey = key;
    firstDown = time;
    return Result.CONSUME;
  }
}
