package app.local.g9sleep;

/** Transient grip test. Report 04 has no checksum or reply, unlike saved setting 25/01. */
final class MotorPulse {
  static final int TAP_MS = 1000, HOLD_MS = 15000, REFRESH_MS = 150;
  final boolean held;
  final long until;
  private volatile int output;

  MotorPulse(boolean held, int output, long now) {
    this.held = held;
    this.until = now + (held ? HOLD_MS : TAP_MS);
    this.output = output;
  }

  private static int strength(float axis) {
    return axis > 0.04f ? Math.min(255, Math.round(255 * axis)) : 0;
  }

  static int axes(float left, float right) {
    return strength(left) | (strength(right) << 8);
  }

  static int sides(int output) {
    return ((output & 255) != 0 ? 1 : 0) | ((output & 65280) != 0 ? 2 : 0);
  }

  static byte[] report(int output) {
    byte[] frame = new byte[9];
    frame[0] = 4;
    for (int i = 0; i < 4; ++i) {
      int power = (output >> ((i % 2) * 8)) & 255;
      frame[1 + 2 * i] = (byte) power;
      if (power != 0) frame[2 + 2 * i] = 1;
    }
    return frame;
  }

  int at(long now) {
    return now < until ? output : 0;
  }

  synchronized void change(int next) {
    if (output == 0) return;
    boolean sideChanged = sides(next) != sides(output);
    output = next;
    if (sideChanged) notifyAll();
  }

  synchronized void await(int sent, long now) throws InterruptedException {
    if (now < until && sides(output) == sides(sent)) wait(Math.min(REFRESH_MS, until - now));
  }
}
