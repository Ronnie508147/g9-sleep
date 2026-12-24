package app.local.g9sleep;

/** Combine the left stick, hat axis and D-pad keys into one stream of 1% steps. */
final class SpeedAdjuster {
  private int stick, hat, key, direction;
  private long repeatAt;

  void axes(float leftX, float hatX) {
    // A lower release threshold prevents jitter from generating multiple clicks.
    if (Math.abs(leftX) < .30f) stick = 0;
    else if (Math.abs(leftX) >= .58f) stick = leftX < 0 ? -1 : 1;
    hat = Math.abs(hatX) < .5f ? 0 : hatX < 0 ? -1 : 1;
  }

  void key(int sign, boolean down) {
    if (down) key = sign;
    else if (key == sign) key = 0;
  }

  int step(long now) {
    int next = key != 0 ? key : hat != 0 ? hat : stick;
    if (next != direction) {
      direction = next;
      repeatAt = now + 420;
      return next;
    }
    if (next == 0 || now < repeatAt) return 0;
    repeatAt = now + 85;
    return next;
  }

  long delay(long now) {
    return direction == 0 ? -1 : Math.max(1, repeatAt - now);
  }

  static int change(int value, int step) {
    return Math.max(30, Math.min(200, value + step));
  }
}
