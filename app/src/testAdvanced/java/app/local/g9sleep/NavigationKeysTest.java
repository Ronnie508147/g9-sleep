package app.local.g9sleep;

import static android.view.KeyEvent.*;
import static app.local.g9sleep.NavigationKeys.Mode.*;
import static app.local.g9sleep.NavigationKeys.Result.*;
import static org.junit.Assert.*;

import app.local.g9sleep.NavigationKeys.Mode;
import app.local.g9sleep.NavigationKeys.Result;
import org.junit.Test;

public class NavigationKeysTest {
  private final NavigationKeys keys = new NavigationKeys();
  private static final int R = KEYCODE_BUTTON_THUMBR,
      L = KEYCODE_BUTTON_THUMBL,
      M = KEYCODE_BUTTON_MODE;
  private int back = R;
  private boolean home = true, active = true;
  private Mode mode = XBOX;

  private Result key(int code, int action, long time) {
    return keys.accept(mode, code, action, 0, false, time, back, home, active);
  }

  private void tap(int code, long time, Result result) {
    assertEquals(result, key(code, ACTION_DOWN, time));
    assertEquals(result == PASS ? PASS : CONSUME, key(code, ACTION_UP, time + 35));
  }

  @Test
  public void identities() {
    assertEquals(ANDROID, Mode.identify(0x3537, 0x1136));
    assertEquals(XBOX, Mode.identify(0x045e, 0x028e));
    assertEquals(DS5, Mode.identify(0x054c, 0x0ce6));
    assertEquals(OTHER, Mode.identify(0x054c, 0x028e));
  }

  @Test
  public void backOnSupportedDevicesOnly() {
    for (Mode m : Mode.values()) {
      mode = m;
      tap(R, 1, m == OTHER ? PASS : BACK);
      tap(L, 80, PASS);
      tap(KEYCODE_BUTTON_A, 160, PASS);
      tap(KEYCODE_BACK, 200, PASS);
      tap(KEYCODE_DPAD_CENTER, 250, PASS);
    }
  }

  @Test
  public void swapAndDisable() {
    back = L;
    tap(L, 1, BACK);
    tap(R, 45, PASS);
    back = 0;
    home = false;
    tap(R, 100, PASS);
    tap(L, 150, PASS);
    tap(M, 200, PASS);
    tap(M, 300, PASS);
  }

  @Test
  public void neverInterceptAndroidHome() {
    mode = ANDROID;
    for (int k : new int[] {M, KEYCODE_HOME}) {
      tap(k, 0, PASS);
      tap(k, 120, PASS);
    }
  }

  @Test
  public void doubleRequiresReleaseAndDoesNotRetrigger() {
    for (Mode m : new Mode[] {XBOX, DS5}) {
      mode = m;
      for (int k : new int[] {M, KEYCODE_HOME}) {
        assertEquals(CONSUME, key(k, ACTION_DOWN, 10));
        assertEquals(CONSUME, key(k, ACTION_DOWN, 100));
        assertEquals(CONSUME, keys.accept(m, k, ACTION_DOWN, 2, false, 200, R, true, true));
        assertEquals(CONSUME, key(k, ACTION_UP, 240));
        tap(k, 410, HOME);
        tap(k, 500, CONSUME);
        tap(k, 901, CONSUME);
        keys.cancelDouble();
      }
    }
  }

  @Test
  public void noCrossKeyOrCrossDeviceDouble() {
    tap(M, 5, CONSUME);
    tap(KEYCODE_HOME, 95, CONSUME);
    assertEquals(
        CONSUME,
        new NavigationKeys().accept(mode, KEYCODE_HOME, ACTION_DOWN, 0, false, 155, R, true, true));
    keys.cancelDouble();
    tap(KEYCODE_HOME, 205, CONSUME);
  }

  @Test
  public void noRepeatBackOrLeakingRelease() {
    assertEquals(BACK, key(R, ACTION_DOWN, 10));
    assertEquals(CONSUME, keys.accept(mode, R, ACTION_DOWN, 1, false, 70, R, true, true));
    back = 0;
    active = false;
    assertEquals(CONSUME, key(R, ACTION_UP, 200));
    assertEquals(PASS, key(R, ACTION_UP, 300));
  }

  @Test
  public void pausedAndCanceledEvents() {
    tap(M, 5, CONSUME);
    active = false;
    tap(M, 80, PASS);
    tap(R, 120, PASS);
    active = true;
    assertEquals(CONSUME, key(M, ACTION_DOWN, 180));
    assertEquals(CONSUME, keys.accept(mode, M, ACTION_UP, 0, true, 200, R, true, true));
    tap(M, 250, CONSUME);
    tap(R, 320, BACK);
    tap(M, 380, CONSUME);
    assertEquals(PASS, keys.accept(mode, R, ACTION_DOWN, 2, false, 420, R, true, true));
  }
}
