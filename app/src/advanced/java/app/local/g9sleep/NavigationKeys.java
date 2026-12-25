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

  static final int BACK_CHORD = 1, HOME_CHORD = 2;

  enum Prefix {
    LB(KEYCODE_BUTTON_L1, 0xba, "LB"),
    B(KEYCODE_BUTTON_B, 0xb5, "B"),
    RB(KEYCODE_BUTTON_R1, 0xbb, "RB"),
    VIEW(KEYCODE_BUTTON_SELECT, 0xbc, "View");
    static final String PREF = "navigationPrefix";
    final int key, hid;
    final String label;

    Prefix(int key, int hid, String label) {
      this.key = key;
      this.hid = hid;
      this.label = label;
    }

    static Prefix from(int code) {
      return switch (code) {
        case KEYCODE_BUTTON_B -> B;
        case KEYCODE_BUTTON_R1 -> RB;
        case KEYCODE_BUTTON_SELECT -> VIEW;
        default -> LB;
      };
    }
  }

  private Prefix prefix = Prefix.LB;

  void setPrefix(Prefix next) {
    if (prefix != next) {
      resetGestures();
      prefix = next;
    }
  }

  private boolean prefixDown;
  static final String SEQUENTIAL = "sequentialLb";
  private long pressed = -1, released = -1;

  void interruptSequence() {
    pressed = released = -1;
  }

  // Version 1.9.0 stored a single stick key. Never interpret the old key code as flags.
  static int legacyDefault(int oldBack) {
    return oldBack == KEYCODE_BUTTON_THUMBR || oldBack == KEYCODE_BUTTON_THUMBL
        ? BACK_CHORD | HOME_CHORD
        : 0;
  }

  // Only the assistant and mouse have a local B action. A chord cancels it on either side of UP.
  static final class LocalBack {
    private Runnable action;
    private boolean down;
    private int generation;

    void start(Runnable next) {
      generation++;
      action = next;
      down = next != null;
    }

    void cancel() {
      generation++;
      action = null;
    }

    boolean down() {
      return down;
    }

    Runnable release() {
      down = false;
      int token = generation;
      return () -> {
        if (generation == token && action != null) {
          Runnable run = action;
          cancel();
          run.run();
        }
      };
    }
  }

  final LocalBack localBack = new LocalBack();

  void resetGestures() {
    localBack.start(null);
    prefixDown = false;
    interruptSequence();
    // Keep consumed downs until the matching ups, even if the shortcut is disabled.
  }

  private final Set<Integer> held = new HashSet<>();

  Result accept(
      Mode mode, int key, int action, int repeat, boolean canceled, int chords, boolean active) {
    return accept(mode, key, action, repeat, canceled, chords, active, 0, false);
  }

  Result accept(
      Mode mode,
      int key,
      int action,
      int repeat,
      boolean canceled,
      int chords,
      boolean active,
      long time,
      boolean sequential) {
    boolean enabled = active && mode != Mode.OTHER;
    if (!enabled) resetGestures();
    boolean allow = enabled && sequential && mode == Mode.ANDROID && chords != 0;
    if (key == prefix.key) {
      if (canceled) resetGestures();
      else if (action == ACTION_DOWN && repeat == 0) {
        prefixDown = enabled && chords != 0;
        released = -1;
        pressed = allow ? time : -1;
      } else if (action == ACTION_UP) {
        // Measured G9 macro: LB held ~95 ms, followed by a ~10 ms gap.
        long duration = time - pressed;
        released =
            allow && prefixDown && pressed >= 0 && duration >= 75 && duration <= 125 ? time : -1;
        prefixDown = false;
        pressed = -1;
      } else interruptSequence();
      return Result.PASS;
    }
    boolean recent = allow && released >= 0 && time >= released && time - released <= 30;
    interruptSequence();
    if (action == ACTION_UP) {
      return held.remove(key) ? Result.CONSUME : Result.PASS;
    }
    if (action != ACTION_DOWN) return Result.PASS;
    if (held.contains(key)) return Result.CONSUME;
    if (!enabled || canceled || repeat != 0) return Result.PASS;
    boolean back =
        (prefixDown || recent) && key == KEYCODE_BUTTON_THUMBR && (chords & BACK_CHORD) != 0;
    boolean home =
        (prefixDown || recent) && key == KEYCODE_BUTTON_THUMBL && (chords & HOME_CHORD) != 0;
    if (!back && !home) return Result.PASS;
    held.add(key);
    return back ? Result.BACK : Result.HOME;
  }
}
