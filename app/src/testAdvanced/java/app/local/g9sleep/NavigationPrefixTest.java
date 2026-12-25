package app.local.g9sleep;

import static android.view.KeyEvent.*;
import static app.local.g9sleep.NavigationKeys.*;
import static app.local.g9sleep.NavigationKeys.Result.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class NavigationPrefixTest {
  final NavigationKeys k = new NavigationKeys();

  Result event(int key, int edge, long when) {
    return k.accept(Mode.ANDROID, key, edge, 0, false, 3, true, when, true);
  }

  @Test
  public void defaultAndCodes() {
    assertEquals(Prefix.LB, Prefix.from(0));
    assertEquals(Prefix.LB, Prefix.from(-1));
    int[] codes = {KEYCODE_BUTTON_L1, KEYCODE_BUTTON_B, KEYCODE_BUTTON_R1, KEYCODE_BUTTON_SELECT};
    int[] hid = {186, 181, 187, 188};
    for (int i = 0; i < 4; i++) {
      Prefix p = Prefix.from(codes[i]);
      assertEquals(codes[i], p.key);
      for (int slot = 1; slot <= 2; slot++) {
        PadMacro macro = PadMacro.preset(slot, p);
        assertEquals(hid[i], macro.events()[6] & 255);
        assertEquals(slot == 1 ? 192 : 193, macro.events()[11] & 255);
      }
    }
  }

  @Test
  public void bothActionsWithEveryPrefix() {
    for (Prefix p : Prefix.values()) {
      k.setPrefix(p);
      for (int key : new int[] {KEYCODE_BUTTON_THUMBL, KEYCODE_BUTTON_THUMBR}) {
        Result expected = key == KEYCODE_BUTTON_THUMBL ? HOME : BACK;
        assertEquals(PASS, event(p.key, ACTION_DOWN, 100));
        assertEquals(expected, event(key, ACTION_DOWN, 300));
        assertEquals(CONSUME, event(key, ACTION_UP, 350));
        assertEquals(PASS, event(p.key, ACTION_UP, 400));
        assertEquals(PASS, event(p.key, ACTION_DOWN, 500));
        assertEquals(PASS, event(p.key, ACTION_UP, 600));
        assertEquals(expected, event(key, ACTION_DOWN, 611));
        assertEquals(CONSUME, event(key, ACTION_UP, 710));
      }
    }
  }

  @Test
  public void wrongPrefixNeverTriggers() {
    for (Prefix chosen : Prefix.values())
      for (Prefix other : Prefix.values())
        if (chosen != other) {
          k.setPrefix(chosen);
          assertEquals(PASS, event(other.key, ACTION_DOWN, 100));
          assertEquals(PASS, event(other.key, ACTION_UP, 200));
          assertEquals(PASS, event(KEYCODE_BUTTON_THUMBR, ACTION_DOWN, 210));
          assertEquals(PASS, event(KEYCODE_BUTTON_THUMBR, ACTION_UP, 310));
        }
  }

  @Test
  public void switchingDisarmsButPairsRelease() {
    event(KEYCODE_BUTTON_L1, ACTION_DOWN, 100);
    k.setPrefix(Prefix.B);
    assertEquals(PASS, event(KEYCODE_BUTTON_THUMBL, ACTION_DOWN, 150));
    event(KEYCODE_BUTTON_B, ACTION_DOWN, 300);
    assertEquals(BACK, event(KEYCODE_BUTTON_THUMBR, ACTION_DOWN, 320));
    k.setPrefix(Prefix.VIEW);
    assertEquals(CONSUME, event(KEYCODE_BUTTON_THUMBR, ACTION_UP, 400));
    event(KEYCODE_BUTTON_SELECT, ACTION_DOWN, 500);
    event(KEYCODE_BUTTON_SELECT, ACTION_UP, 600);
    k.setPrefix(Prefix.RB);
    assertEquals(PASS, event(KEYCODE_BUTTON_THUMBL, ACTION_DOWN, 610));
  }

  @Test
  public void localBNoDoubleReturn() {
    int[] calls = {0};
    Runnable back = () -> calls[0]++;
    k.localBack.start(back);
    k.localBack.cancel();
    k.localBack.release().run();
    k.localBack.start(back);
    Runnable after = k.localBack.release();
    k.localBack.cancel();
    after.run();
    assertEquals(0, calls[0]);
    k.localBack.start(back);
    Runnable single = k.localBack.release();
    single.run();
    single.run();
    assertEquals(1, calls[0]);
  }

  @Test
  public void gameBPassesAndMouseSwitchRemainsLbRb() {
    k.setPrefix(Prefix.B);
    k.localBack.start(null);
    assertFalse(k.localBack.down());
    assertEquals(PASS, event(KEYCODE_BUTTON_B, ACTION_DOWN, 100));
    assertEquals(PASS, event(KEYCODE_BUTTON_B, ACTION_UP, 200));
    MouseInput m = new MouseInput();
    assertEquals(
        MouseInput.Action.PASS,
        m.key(KEYCODE_BUTTON_L1, ACTION_DOWN, 0, false, true, false, KEYCODE_BUTTON_R1));
    assertEquals(
        MouseInput.Action.TOGGLE,
        m.key(KEYCODE_BUTTON_R1, ACTION_DOWN, 0, false, true, false, KEYCODE_BUTTON_R1));
  }
}
