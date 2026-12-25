package app.local.g9sleep;

import static android.view.KeyEvent.*;

final class MenuInput {
  private int direction;

  // Latch a step until neutral. Prefer the hat when the controller supplies both.
  int step(float x, float y, float hatX, float hatY) {
    if (hatX != 0 || hatY != 0) {
      x = hatX;
      y = hatY;
    }
    float extent = Math.max(Math.abs(x), Math.abs(y));
    if (extent < .32f) direction = 0;
    if (extent < .65f) return 0;
    int next =
        Math.abs(y) >= Math.abs(x)
            ? (y < 0 ? KEYCODE_DPAD_UP : KEYCODE_DPAD_DOWN)
            : (x < 0 ? KEYCODE_DPAD_LEFT : KEYCODE_DPAD_RIGHT);
    if (direction == next) return 0;
    direction = next;
    return next;
  }

  int held() {
    return direction;
  }

  void reset() {
    direction = 0;
  }
}
