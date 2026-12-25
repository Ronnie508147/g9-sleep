package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;
import static app.local.g9sleep.NavigationKeys.Prefix.*;
import static org.junit.Assert.*;

import java.io.IOException;
import java.util.*;
import org.junit.Test;

public class BackPairTest {
  static class Wire implements Controller.Wire {
    int[] codes = {0, 0, 0, 192, 193};
    PadMacro[] macros = new PadMacro[5];
    Set<Integer> touched = new HashSet<>(), queried = new HashSet<>();
    byte[] answer;
    int fail = -1, count;

    void set(PadMacro macro) {
      codes[macro.slot] = 255;
      macros[macro.slot] = macro;
    }

    public void send(byte[] q) {
      int n = q[0] == 31 ? q[2] : q[3];
      queried.add(n);
      if (q[0] == 31) {
        if (q[1] == 0) {
          answer = frame(31, 0, n, codes[n], codes[n] == 255 ? 255 : 0);
          if (codes[n] == 255) answer[5]++;
          return;
        }
        touched.add(n);
        codes[n] = u(q[3]);
        answer = q;
        return;
      }
      assertEquals(83, q[0]);
      if (u(q[1]) == 253 && q[4] == 0) {
        PadMacro m = macros[n];
        answer = frame(83, 253, 11, n, 0, m.hold ? 1 : 0, m.loop ? 1 : 0, 0, 0, 0);
        return;
      }
      if (u(q[1]) == 254) {
        answer = macros[n].events();
        return;
      }
      touched.add(n);
      count++;
      if (u(q[1]) == 252) {
        codes[n] = 0;
        macros[n] = null;
        answer = frame(83, 252, 6, n, 0);
      } else if (u(q[1]) == 253) {
        answer = frame(83, 253, 7, n, 1, 0);
      } else {
        if (n == fail) {
          fail = -1;
          answer = null;
          return;
        }
        set(
            new PadMacro(
                n,
                false,
                false,
                0,
                Arrays.asList(
                    new PadMacro.Step(u(q[6]), 0, u(q[8])),
                    new PadMacro.Step(u(q[11]), u(q[10]), u(q[13])))));
        answer = frame(83, 0, 6, n, 0);
      }
    }

    public byte[] receive() {
      byte[] p = answer;
      answer = null;
      return p;
    }
  }

  final Wire w = new Wire();
  final Controller c = new Controller(w);
  final BackPair pair = new BackPair(2, 1, VIEW);

  @Test
  public void allDistinctPairs() throws Exception {
    for (int b = 1; b <= 4; b++)
      for (int h = 1; h <= 4; h++) {
        if (b == h) continue;
        Wire test = new Wire();
        Controller pad = new Controller(test);
        BackPair p = new BackPair(b, h, RB);
        p.inspect(pad);
        assertTrue(test.touched.isEmpty());
        p.apply(pad);
        assertEquals(new HashSet<>(Arrays.asList(b, h)), test.queried);
        assertEquals(193, test.macros[b].steps.get(1).key);
        assertEquals(192, test.macros[h].steps.get(1).key);
        assertEquals(187, test.macros[b].steps.get(0).key);
      }
  }

  @Test
  public void noDuplicateOrOutOfBounds() {
    assertThrows(IllegalArgumentException.class, () -> new BackPair(2, 2, LB));
    assertThrows(IllegalArgumentException.class, () -> new BackPair(0, 1, LB));
    assertThrows(IllegalArgumentException.class, () -> new BackPair(2, 5, LB));
  }

  @Test
  public void replacePairWithoutUnassignedStep() throws Exception {
    w.set(PadMacro.preset(2));
    w.set(PadMacro.preset(1));
    pair.inspect(c);
    assertTrue(pair.summary().contains("View"));
    pair.apply(c);
    assertEquals(188, w.macros[1].steps.get(0).key);
    assertEquals(188, w.macros[2].steps.get(0).key);
    assertEquals(192, w.codes[3]);
    assertEquals(193, w.codes[4]);
  }

  @Test
  public void repeatWithoutWrite() throws Exception {
    pair.inspect(c);
    pair.apply(c);
    w.touched.clear();
    pair.inspect(c);
    assertTrue(pair.unchanged());
    pair.apply(c);
    assertTrue(w.touched.isEmpty());
  }

  @Test
  public void customSecondSlotNeverTouchesFirst() {
    w.set(
        new PadMacro(
            1,
            false,
            false,
            0,
            Arrays.asList(new PadMacro.Step(180, 0, 100), new PadMacro.Step(192, 0, 100))));
    assertThrows(IOException.class, () -> pair.inspect(c));
    assertTrue(w.touched.isEmpty());
  }

  @Test
  public void protectUnrelatedAndTimedMacros() {
    for (PadMacro macro :
        Arrays.asList(
            new PadMacro(2, false, true, 0, PadMacro.preset(2).steps),
            new PadMacro(
                2,
                false,
                false,
                0,
                Arrays.asList(new PadMacro.Step(186, 0, 100), new PadMacro.Step(193, 40, 100))))) {
      w.set(macro);
      assertThrows(IOException.class, () -> pair.inspect(c));
      assertTrue(w.touched.isEmpty());
    }
  }

  @Test
  public void rejectChangesBeforeConfirmation() throws Exception {
    pair.inspect(c);
    w.codes[1] = 180;
    assertThrows(IOException.class, () -> pair.apply(c));
    assertTrue(w.touched.isEmpty());
  }

  @Test
  public void failedSecondRestoresBothMacros() throws Exception {
    w.set(PadMacro.preset(1));
    w.set(PadMacro.preset(2));
    w.fail = 1;
    pair.inspect(c);
    assertThrows(IOException.class, () -> pair.apply(c));
    assertArrayEquals(PadMacro.preset(1).events(), w.macros[1].events());
    assertArrayEquals(PadMacro.preset(2).events(), w.macros[2].events());
  }

  @Test
  public void restoreOrdinaryMappingsWhenSecondFails() throws Exception {
    BackPair p = new BackPair(4, 3, RB);
    w.fail = 3;
    p.inspect(c);
    assertThrows(IOException.class, () -> p.apply(c));
    assertEquals(192, w.codes[3]);
    assertEquals(193, w.codes[4]);
  }
}
