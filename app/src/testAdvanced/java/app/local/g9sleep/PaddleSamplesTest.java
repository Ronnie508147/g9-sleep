package app.local.g9sleep;

import static org.junit.Assert.*;

import java.io.IOException;
import java.util.*;
import org.junit.Test;

public class PaddleSamplesTest {
  String simulate(int header, int length, boolean common, boolean unstable) {
    PaddleSamples s = new PaddleSamples();
    for (int i = 0; i < 9; i++)
      for (int j = 0; j < 4; j++) {
        byte[] b = new byte[64];
        b[0] = (byte) header;
        b[1] = (byte) j;
        b[2] = (byte) (i % 2 == 0 ? 2 : (i == 1 || i == 7 || common ? 3 : 0));
        if (unstable && i == 7) b[2] = 2;
        s.sample(i, b, length);
      }
    return s.report();
  }

  @Test
  public void distinctSignals() {
    assertTrue(simulate(67, 64, false, false).endsWith("R4 2/1\nL4 2/2"));
  }

  @Test
  public void badFrames() {
    assertTrue(simulate(66, 64, false, false).contains("采样不足"));
    assertTrue(simulate(67, 63, false, false).contains("采样不足"));
  }

  @Test
  public void ambiguous() {
    assertTrue(simulate(67, 64, true, false).startsWith("未同时"));
    assertTrue(simulate(67, 64, false, true).startsWith("未同时"));
  }

  @Test
  public void restoreOnCancelOrFailedSwitch() throws Exception {
    for (boolean failEarly : new boolean[] {true, false}) {
      List<Integer> calls = new ArrayList<>();
      try {
        PaddleSession.run(
            1,
            n -> {
              calls.add(n);
              if (n == 3 && failEarly) throw new IOException();
            },
            () -> {
              throw new IOException();
            });
        fail();
      } catch (IOException expected) {
      }
      assertEquals(Arrays.asList(3, 1), calls);
    }
  }

  @Test
  public void unchangedModes() throws Exception {
    assertEquals("ok", PaddleSession.run(3, n -> fail(), () -> "ok"));
    assertTrue(PaddleSession.run(2, n -> fail(), () -> "bad").contains("不支持"));
  }

  @Test
  public void restoreFailureVisible() throws Exception {
    try {
      PaddleSession.run(
          1,
          n -> {
            if (n == 1) throw new IOException();
          },
          () -> "ok");
      fail();
    } catch (IOException e) {
      assertTrue(e.getMessage().contains("重新插拔"));
    }
  }
}
