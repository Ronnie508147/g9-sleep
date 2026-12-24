package app.local.g9sleep;

import static android.view.KeyEvent.*;
import static app.local.g9sleep.MouseInput.Action.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class MouseInputTest {
  private static final int L = KEYCODE_BUTTON_L1,
      R = KEYCODE_BUTTON_R1,
      A = KEYCODE_BUTTON_A,
      B = KEYCODE_BUTTON_B,
      Y = KEYCODE_BUTTON_Y;
  private final MouseInput input = new MouseInput();
  private final SpeedAdjuster speed = new SpeedAdjuster();
  private int combo = R;
  private boolean running = false;

  private MouseInput.Action key(int code, int action) {
    return input.key(code, action, 0, false, true, running, combo);
  }

  @Test
  public void offByDefault() {
    combo = 0;
    for (int code : new int[] {L, R, A, B, KEYCODE_BUTTON_THUMBR, KEYCODE_BUTTON_THUMBL}) {
      assertEquals(PASS, key(code, ACTION_DOWN));
      assertEquals(PASS, key(code, ACTION_UP));
    }
  }

  @Test
  public void toggleOnceConsumeBothEdges() {
    assertEquals(PASS, key(R, ACTION_DOWN));
    assertEquals(PASS, key(R, ACTION_UP));
    assertEquals(PASS, key(L, ACTION_DOWN));
    assertEquals(TOGGLE, key(R, ACTION_DOWN));
    running = true;
    assertEquals(CONSUME, input.key(R, ACTION_DOWN, 1, false, true, true, R));
    assertEquals(PASS, key(L, ACTION_UP));
    assertEquals(CONSUME, key(R, ACTION_UP));
    assertEquals(PASS, key(R, ACTION_DOWN));
  }

  @Test
  public void holdLbAcrossRapidTogglesFromEitherMode() {
    for (int secondary : new int[] {R, Y, KEYCODE_BUTTON_X}) {
      combo = secondary;
      for (boolean initial : new boolean[] {false, true}) {
        running = initial;
        assertEquals(PASS, key(L, ACTION_DOWN));
        for (int i = 0; i < 10; i++) {
          assertEquals(TOGGLE, key(combo, ACTION_DOWN));
          running = !running;
          if (!running) input.onMouseExit(true);
          assertEquals(CONSUME, key(combo, ACTION_DOWN));
          assertEquals(CONSUME, input.key(combo, ACTION_DOWN, 1, false, true, running, combo));
          assertEquals(CONSUME, key(combo, ACTION_UP));
        }
        assertEquals(initial, running);
        assertEquals(PASS, key(L, ACTION_UP));
        assertEquals(PASS, key(combo, ACTION_DOWN));
        assertEquals(PASS, key(combo, ACTION_UP));
      }
    }
  }

  @Test
  public void externalExitDisarmsLbWithoutLeakingRelease() {
    running = true;
    key(L, ACTION_DOWN);
    assertEquals(TOGGLE, key(R, ACTION_DOWN));
    input.onMouseExit(false);
    running = false;
    assertEquals(CONSUME, key(R, ACTION_UP));
    assertEquals(PASS, key(R, ACTION_DOWN));
    assertEquals(PASS, key(R, ACTION_UP));
  }

  @Test
  public void releaseLbBeforeRbOnCloseStopsNextToggle() {
    running = true;
    key(L, ACTION_DOWN);
    assertEquals(TOGGLE, key(R, ACTION_DOWN));
    input.onMouseExit(true);
    running = false;
    assertEquals(PASS, key(L, ACTION_UP));
    assertEquals(CONSUME, key(R, ACTION_UP));
    assertEquals(PASS, key(R, ACTION_DOWN));
  }

  @Test
  public void customShortcutAndReset() {
    combo = Y;
    assertEquals(PASS, key(L, ACTION_DOWN));
    assertEquals(PASS, key(R, ACTION_DOWN));
    assertEquals(TOGGLE, key(Y, ACTION_DOWN));
    input.reset();
    assertEquals(CONSUME, key(Y, ACTION_UP));
    assertEquals(PASS, key(Y, ACTION_DOWN));
  }

  @Test
  public void noCrossDeviceChord() {
    key(L, ACTION_DOWN);
    assertEquals(PASS, new MouseInput().key(R, ACTION_DOWN, 0, false, true, false, R));
    assertEquals(TOGGLE, key(R, ACTION_DOWN));
  }

  @Test
  public void disabledOnLockOrTest() {
    key(L, ACTION_DOWN);
    assertEquals(PASS, input.key(R, ACTION_DOWN, 0, false, false, true, R));
    assertEquals(PASS, input.key(A, ACTION_DOWN, 0, false, false, true, R));
    assertEquals(PASS, key(R, ACTION_DOWN));
  }

  @Test
  public void clickReleaseAndCancel() {
    running = true;
    assertEquals(PASS, input.key(A, ACTION_DOWN, 0, true, true, true, R));
    assertEquals(PRESS, key(A, ACTION_DOWN));
    assertEquals(CONSUME, key(A, ACTION_DOWN));
    assertEquals(RELEASE, input.key(A, ACTION_UP, 0, true, false, false, 0));
    assertEquals(PASS, key(A, ACTION_UP));
  }

  @Test
  public void backAndRestoreGameKeys() {
    running = true;
    assertEquals(BACK, key(B, ACTION_DOWN));
    assertEquals(CONSUME, key(B, ACTION_DOWN));
    assertEquals(PASS, key(KEYCODE_BUTTON_THUMBR, ACTION_DOWN));
    running = false;
    assertEquals(CONSUME, key(B, ACTION_UP));
    assertEquals(PASS, key(B, ACTION_DOWN));
    assertEquals(PASS, key(A, ACTION_DOWN));
  }

  @Test
  public void deadZoneAndReturnToCenter() {
    input.axes(0, .30f, .10f, -.10f, false, 200);
    assertEquals(0f, input.vx, 0);
    assertEquals(0f, input.vy, 0);
    assertEquals(0f, input.scroll, 0);
    input.axes(0, -1, 0, 1, false, 100);
    assertEquals(-1f, input.scroll, .001f);
    assertEquals(1f, input.vy, .001f);
    input.axes(0, 0, 0, 0, false, 100);
    assertEquals(0f, input.vy, 0);
    assertEquals(0f, input.scroll, 0);
  }

  @Test
  public void stickSwapAndDirection() {
    input.axes(-1, 0, 0, 1, true, 100);
    assertEquals(-1f, input.vx, .001f);
    assertEquals(0f, input.vy, 0);
    assertEquals(1f, input.scroll, .001f);
  }

  @Test
  public void accelerationAndDiagonalLimit() {
    input.axes(0, 0, .5f, 0, false, 100);
    assertTrue(input.vx > 0 && input.vx < .4f);
    input.axes(0, 0, 1, -1, false, 200);
    assertEquals(2, Math.hypot(input.vx, input.vy), .001);
    assertEquals(-input.vx, input.vy, .001f);
  }

  @Test
  public void screenClampAndFrameStall() {
    assertEquals(0, MouseInput.advance(2, -1, .02f, 1000, 1400), 0);
    assertEquals(1399, MouseInput.advance(1395, 1, .02f, 1000, 1400), 0);
    assertEquals(50, MouseInput.advance(0, 1, 1, 1000, 1400), .001f);
  }

  @Test
  public void sameSpeedAcrossRefreshRates() {
    float pos60 = 0, pos120 = 0;
    for (int i = 0; i < 60; i++) pos60 = MouseInput.advance(pos60, 1, 1f / 60, 900, 1600);
    for (int i = 0; i < 120; i++) pos120 = MouseInput.advance(pos120, 1, 1f / 120, 900, 1600);
    assertEquals(pos60, pos120, .01);
    assertEquals(900, pos60, .01);
  }

  @Test
  public void dpadOnlyClaimedWhileEditing() {
    assertFalse(input.directionKey(KEYCODE_DPAD_LEFT, ACTION_DOWN, 0, false, false));
    assertFalse(input.directionKey(KEYCODE_DPAD_LEFT, ACTION_UP, 0, false, true));
    assertFalse(input.directionKey(KEYCODE_DPAD_UP, ACTION_DOWN, 0, false, true));
    assertTrue(input.directionKey(KEYCODE_DPAD_RIGHT, ACTION_DOWN, 0, false, true));
    assertTrue(input.directionKey(KEYCODE_DPAD_RIGHT, ACTION_UP, 0, false, false));
    assertFalse(input.directionKey(KEYCODE_DPAD_RIGHT, ACTION_UP, 0, false, false));
  }

  @Test
  public void singleFlickAndRecenter() {
    speed.axes(.77f, 0);
    assertEquals(1, speed.step(0));
    speed.axes(.47f, 0);
    assertEquals(0, speed.step(12));
    speed.axes(.73f, 0);
    assertEquals(0, speed.step(24));
    speed.axes(0, 0);
    assertEquals(0, speed.step(40));
    assertEquals(-1, speed.delay(40));
    speed.axes(-.80f, 0);
    assertEquals(-1, speed.step(50));
  }

  @Test
  public void hatAndKeyDoNotDoubleStep() {
    speed.axes(0, 1);
    assertEquals(1, speed.step(0));
    speed.key(1, true);
    assertEquals(0, speed.step(1));
    speed.key(1, false);
    assertEquals(0, speed.step(30));
    speed.axes(0, 0);
    assertEquals(0, speed.step(31));
    assertEquals(-1, speed.delay(31));
  }

  @Test
  public void holdStartsSlowlyAndReleaseStops() {
    speed.key(-1, true);
    assertEquals(-1, speed.step(100));
    assertEquals(420, speed.delay(100));
    assertEquals(0, speed.step(519));
    assertEquals(-1, speed.step(520));
    assertEquals(-1, speed.step(605));
    speed.key(-1, false);
    assertEquals(0, speed.step(606));
    assertEquals(0, speed.step(1000));
  }

  @Test
  public void speedLimitsAndSingleStep() {
    assertEquals(30, SpeedAdjuster.change(30, -1));
    assertEquals(200, SpeedAdjuster.change(200, 1));
    assertEquals(101, SpeedAdjuster.change(100, 1));
    assertEquals(99, SpeedAdjuster.change(100, -1));
  }

  @Test
  public void stickNoiseAndReversingHat() {
    speed.axes(.4f, 0);
    assertEquals(0, speed.step(40));
    speed.axes(.4f, -1);
    assertEquals(-1, speed.step(60));
    speed.axes(0, 1);
    assertEquals(1, speed.step(85));
    speed.axes(0, 0);
    assertEquals(0, speed.step(110));
  }
}
