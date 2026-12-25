package app.local.g9sleep;

import static org.junit.Assert.*;

import java.io.IOException;
import org.junit.Test;

public class LightControlTest {
  private int value = 20;

  private LightControl control(int min, int max) {
    return new LightControl(
        min, max, () -> value, () -> value, n -> value = n, n -> value = n, () -> {});
  }

  @Test
  public void cancelAndKeep() {
    LightControl c = control(1, 100);
    c.toggle();
    c.move(-1);
    c.move(-1);
    assertEquals(18, value);
    c.cancel();
    assertEquals(20, value);
    assertFalse(c.editing());
    c.toggle();
    c.move(1);
    c.toggle();
    c.cancel();
    assertEquals(21, value);
  }

  @Test
  public void bounds() {
    for (int[] limits : new int[][] {{0, 255}, {0, 100}, {1, 100}}) {
      LightControl c = control(limits[0], limits[1]);
      for (int i = 0; i < 300; i++) c.move(1);
      assertEquals(limits[1], value);
      for (int i = 0; i < 300; i++) c.move(-1);
      assertEquals(limits[0], value);
    }
  }

  @Test
  public void losslessRollback() {
    value = 127;
    LightControl c =
        new LightControl(
            0,
            100,
            () -> (value * 100 + 127) / 255,
            () -> value,
            n -> value = (n * 255 + 50) / 100,
            n -> value = n,
            () -> {});
    c.toggle();
    c.move(1);
    assertEquals(130, value);
    c.cancel();
    assertEquals(127, value);
  }

  @Test
  public void delayedReport() throws Exception {
    int[] frames = {0x556420, 0x556414};
    int[] i = {0};
    assertEquals(0x556414, Lamp.settle(0x556414, () -> frames[i[0]++]));
    assertEquals(2, i[0]);
  }

  @Test
  public void retryTimeout() throws Exception {
    int[] i = {0};
    assertEquals(
        20,
        Lamp.settle(
            20,
            () -> {
              if (i[0]++ == 0) throw new IOException();
              return 20;
            }));
    assertEquals(2, i[0]);
  }

  @Test
  public void disagreementUsesFinalReading() throws Exception {
    int[] i = {0};
    assertEquals(23, Lamp.settle(20, () -> 21 + i[0]++));
    assertEquals(3, i[0]);
  }

  @Test
  public void offReportDoesNotRetry() throws Exception {
    int[] i = {0};
    assertEquals(1, Lamp.settle(0, () -> ++i[0]));
    assertEquals(1, i[0]);
  }
}
