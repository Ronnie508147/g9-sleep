package app.local.g9sleep;

/** Android G9 only. No action on a single pulse, partial sequence or held key. */
final class MacroSignal {
  static final String PREF = "modePulseMask";
  static final int BACK = 2, HOME = 1;
  static final int SHORT = 60, LONG = 150, GAP = 65;
  private int candidate;
  private long released;
  private boolean held;

  void reset() {
    candidate = 0;
    held = false;
  }

  private static boolean near(long actual, int wanted) {
    return Math.abs(actual - wanted) <= 26;
  }

  int event(boolean down, boolean canceled, int repeats, long start, long time, int mask) {
    if (canceled) {
      reset();
      return 0;
    }
    if (down) {
      if (repeats != 0) {
        candidate = 0;
        return 0;
      }
      if (held || !near(start - released, GAP)) candidate = 0;
      held = true;
      return 0;
    }
    if (!held) return 0;
    held = false;
    int prior = candidate;
    candidate = 0;
    long length = time - start;
    if (prior != 0) {
      if (near(start - released, GAP) && near(length, SHORT)) return prior & mask;
      return 0;
    }
    released = time;
    candidate = near(length, SHORT) ? BACK : near(length, LONG) ? HOME : 0;
    return 0;
  }
}
