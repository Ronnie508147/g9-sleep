package app.local.g9sleep;

import static android.view.KeyEvent.*;
import static app.local.g9sleep.NavigationKeys.BACK_CHORD;
import static app.local.g9sleep.NavigationKeys.HOME_CHORD;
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
  private static final int LB = KEYCODE_BUTTON_L1, BOTH = BACK_CHORD | HOME_CHORD;
  private int chords = BOTH;
  private boolean active = true;
  private Mode mode = XBOX;

  private Result key(int code, int action) {
    return keys.accept(mode, code, action, 0, false, chords, active);
  }

  private void tap(int code, Result result) {
    assertEquals(result, key(code, ACTION_DOWN));
    assertEquals(result == PASS ? PASS : CONSUME, key(code, ACTION_UP));
  }

  @Test
  public void identities() {
    assertEquals(ANDROID, Mode.identify(0x3537, 0x1136));
    assertEquals(XBOX, Mode.identify(0x045e, 0x028e));
    assertEquals(DS5, Mode.identify(0x054c, 0x0ce6));
    assertEquals(OTHER, Mode.identify(0x054c, 0x028e));
  }

  @Test
  public void upgradeDoesNotTreatKeyCodesAsFlags() {
    assertEquals(0, NavigationKeys.legacyDefault(0));
    assertEquals(0, NavigationKeys.legacyDefault(KEYCODE_BUTTON_A));
    for (int previous : new int[] {R, L}) {
      chords = NavigationKeys.legacyDefault(previous);
      assertEquals(BOTH, chords);
      tap(R, PASS);
      tap(L, PASS);
    }
  }

  @Test
  public void sticksAndLbAreNormalGameButtonsWithoutChord() {
    for (Mode m : Mode.values()) {
      mode = m;
      for (int k : new int[] {R, L, LB, KEYCODE_BUTTON_A, KEYCODE_BACK, KEYCODE_DPAD_CENTER}) {
        assertEquals(PASS, key(k, ACTION_DOWN));
        assertEquals(PASS, keys.accept(mode, k, ACTION_DOWN, 1, false, chords, active));
        assertEquals(PASS, key(k, ACTION_UP));
      }
    }
  }

  @Test
  public void navigationWithoutMouse() {
    for (Mode m : Mode.values()) {
      mode = m;
      assertEquals(PASS, key(LB, ACTION_DOWN));
      tap(R, m == OTHER ? PASS : BACK);
      tap(L, m == OTHER ? PASS : HOME);
      tap(R, m == OTHER ? PASS : BACK);
      assertEquals(PASS, key(LB, ACTION_UP));
      tap(R, PASS);
      tap(L, PASS);
    }
  }

  @Test
  public void independentToggles() {
    for (int mask = 0; mask <= BOTH; mask++) {
      chords = mask;
      assertEquals(PASS, key(LB, ACTION_DOWN));
      tap(R, (mask & BACK_CHORD) != 0 ? BACK : PASS);
      tap(L, (mask & HOME_CHORD) != 0 ? HOME : PASS);
      assertEquals(PASS, key(LB, ACTION_UP));
    }
  }

  @Test
  public void sticksAlreadyDownRemainInGame() {
    for (int k : new int[] {R, L}) {
      assertEquals(PASS, key(k, ACTION_DOWN));
      assertEquals(PASS, key(LB, ACTION_DOWN));
      assertEquals(PASS, keys.accept(mode, k, ACTION_DOWN, 1, false, chords, active));
      assertEquals(PASS, key(k, ACTION_UP));
      assertEquals(PASS, key(LB, ACTION_UP));
    }
  }

  @Test
  public void onlyOneActionEvenWhenLbReleasedFirst() {
    for (int k : new int[] {R, L}) {
      assertEquals(PASS, key(LB, ACTION_DOWN));
      assertEquals(k == R ? BACK : HOME, key(k, ACTION_DOWN));
      assertEquals(CONSUME, key(k, ACTION_DOWN));
      assertEquals(PASS, key(LB, ACTION_UP));
      assertEquals(CONSUME, keys.accept(mode, k, ACTION_DOWN, 1, false, chords, active));
      assertEquals(CONSUME, key(k, ACTION_UP));
      tap(k, PASS);
    }
  }

  @Test
  public void lbCannotCrossControllersOrSurviveReset() {
    key(LB, ACTION_DOWN);
    assertEquals(PASS, new NavigationKeys().accept(mode, R, ACTION_DOWN, 0, false, chords, active));
    assertEquals(HOME, key(L, ACTION_DOWN));
    keys.resetGestures();
    assertEquals(CONSUME, key(L, ACTION_UP));
    assertEquals(PASS, keys.accept(mode, LB, ACTION_DOWN, 2, false, chords, active));
    tap(R, PASS);
    tap(L, PASS);
  }

  @Test
  public void lockTestPageAndCanceledLbDisarmChord() {
    key(LB, ACTION_DOWN);
    active = false;
    tap(R, PASS);
    active = true;
    tap(L, PASS);
    assertEquals(PASS, keys.accept(mode, LB, ACTION_DOWN, 0, true, chords, active));
    tap(R, PASS);
    key(LB, ACTION_DOWN);
    assertEquals(PASS, keys.accept(mode, LB, ACTION_UP, 0, true, chords, active));
    tap(L, PASS);
  }

  @Test
  public void lbCanAlsoToggleMouseWithRb() {
    MouseInput mouse = new MouseInput();
    int rb = KEYCODE_BUTTON_R1;
    assertEquals(PASS, key(LB, ACTION_DOWN));
    assertEquals(MouseInput.Action.PASS, mouse.key(LB, ACTION_DOWN, 0, false, true, false, rb));
    tap(R, BACK);
    assertEquals(MouseInput.Action.TOGGLE, mouse.key(rb, ACTION_DOWN, 0, false, true, false, rb));
    assertEquals(MouseInput.Action.CONSUME, mouse.key(rb, ACTION_UP, 0, false, true, true, rb));
    tap(L, HOME);
    assertEquals(PASS, key(LB, ACTION_UP));
    assertEquals(MouseInput.Action.PASS, mouse.key(LB, ACTION_UP, 0, false, true, true, rb));
    assertEquals(MouseInput.Action.PASS, mouse.key(rb, ACTION_DOWN, 0, false, true, true, rb));
    tap(R, PASS);
  }

  @Test
  public void logoAlwaysPassesEvenWithLbOrDoublePress() {
    for (Mode m : Mode.values()) {
      mode = m;
      for (int k : new int[] {M, KEYCODE_HOME}) {
        tap(k, PASS);
        tap(k, PASS);
        key(LB, ACTION_DOWN);
        tap(k, PASS);
        tap(k, PASS);
        key(LB, ACTION_UP);
      }
    }
  }

  @Test
  public void disabledWhileHeldStillConsumesRelease() {
    key(LB, ACTION_DOWN);
    assertEquals(BACK, key(R, ACTION_DOWN));
    chords = 0;
    active = false;
    assertEquals(CONSUME, key(R, ACTION_UP));
    assertEquals(PASS, key(R, ACTION_UP));
  }

  @Test
  public void canceledStickCannotTriggerNavigation() {
    key(LB, ACTION_DOWN);
    assertEquals(PASS, keys.accept(mode, R, ACTION_DOWN, 0, true, chords, active));
    assertEquals(PASS, key(R, ACTION_UP));
    tap(L, HOME);
  }

  private Result at(int code, int action, long time) {
    return keys.accept(mode, code, action, 0, false, chords, active, time, true);
  }

  private void leader(long duration) {
    assertEquals(PASS, at(LB, ACTION_DOWN, 1000));
    assertEquals(PASS, at(LB, ACTION_UP, 1000 + duration));
  }

  @Test
  public void replayY700Events() {
    mode = ANDROID;
    leader(94);
    assertEquals(HOME, at(L, ACTION_DOWN, 1104));
    assertEquals(CONSUME, at(L, ACTION_UP, 1196));
    leader(95);
    assertEquals(BACK, at(R, ACTION_DOWN, 1106));
    assertEquals(CONSUME, at(R, ACTION_UP, 1195));
  }

  @Test
  public void noDelayedGameKeys() {
    mode = ANDROID;
    for (int duration : new int[] {1, 74, 126, 600}) {
      leader(duration);
      assertEquals(PASS, at(R, ACTION_DOWN, 1010 + duration));
    }
    leader(100);
    assertEquals(PASS, at(L, ACTION_DOWN, 1131));
    leader(100);
    assertEquals(PASS, at(R, ACTION_DOWN, 1099));
    leader(100);
    assertEquals(PASS, at(KEYCODE_BUTTON_R1, ACTION_DOWN, 1101));
    assertEquals(PASS, at(L, ACTION_DOWN, 1110));
  }

  @Test
  public void sequenceMayBeDisabledIndependently() {
    mode = ANDROID;
    leader(100);
    assertEquals(PASS, keys.accept(mode, R, ACTION_DOWN, 0, false, BOTH, true, 1110, false));
    assertEquals(PASS, at(LB, ACTION_DOWN, 2000));
    assertEquals(HOME, at(L, ACTION_DOWN, 2200));
    assertEquals(CONSUME, at(L, ACTION_UP, 2210));
    assertEquals(PASS, at(LB, ACTION_UP, 2215));
    assertEquals(PASS, at(R, ACTION_DOWN, 2220));
  }

  @Test
  public void eachMacroHonorsSwitchAndMode() {
    for (Mode m : Mode.values())
      for (int mask = 0; mask <= 3; mask++) {
        mode = m;
        chords = mask;
        leader(100);
        assertEquals(m == ANDROID && (mask & 1) != 0 ? BACK : PASS, at(R, ACTION_DOWN, 1110));
        at(R, ACTION_UP, 1210);
        leader(100);
        assertEquals(m == ANDROID && (mask & 2) != 0 ? HOME : PASS, at(L, ACTION_DOWN, 1110));
        at(L, ACTION_UP, 1210);
      }
  }

  @Test
  public void oneShotResetAndCancel() {
    mode = ANDROID;
    leader(100);
    keys.resetGestures();
    assertEquals(PASS, at(L, ACTION_DOWN, 1105));
    leader(100);
    assertEquals(BACK, at(R, ACTION_DOWN, 1101));
    assertEquals(PASS, at(L, ACTION_DOWN, 1102));
    assertEquals(CONSUME, at(R, ACTION_UP, 1103));
    at(LB, ACTION_DOWN, 2000);
    keys.accept(mode, LB, ACTION_UP, 0, true, BOTH, true, 2100, true);
    assertEquals(PASS, at(L, ACTION_DOWN, 2110));
  }

  @Test
  public void presetsUseLbAndCorrectThumb() {
    for (int slot : new int[] {1, 2}) {
      PadMacro macro = PadMacro.preset(slot);
      assertEquals(2, macro.steps.size());
      assertEquals(0xba, macro.steps.get(0).key);
      assertEquals(100, macro.steps.get(0).hold);
      assertEquals(slot == 1 ? 0xc0 : 0xc1, macro.steps.get(1).key);
      assertEquals(0, macro.steps.get(1).waitMs);
    }
  }
}
