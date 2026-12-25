package app.local.g9sleep;

import static android.view.KeyEvent.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class MenuInputTest {
  private final MenuInput m = new MenuInput();

  @Test
  public void neutralRearms() {
    assertEquals(0, m.step(0, .6f, 0, 0));
    assertEquals(KEYCODE_DPAD_DOWN, m.step(0, .8f, 0, 0));
    assertEquals(0, m.step(0, .4f, 0, 0));
    assertEquals(0, m.step(0, 1, 0, 0));
    assertEquals(0, m.step(0, 0, 0, 0));
    assertEquals(KEYCODE_DPAD_DOWN, m.step(0, 1, 0, 0));
  }

  @Test
  public void hatOverridesStick() {
    assertEquals(KEYCODE_DPAD_LEFT, m.step(0, 1, -1, 0));
    assertEquals(KEYCODE_DPAD_UP, m.step(1, 0, 0, -1));
    m.reset();
    assertEquals(KEYCODE_DPAD_RIGHT, m.step(1, 0, 0, 0));
  }
}
