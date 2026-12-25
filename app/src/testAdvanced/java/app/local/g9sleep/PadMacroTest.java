package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;
import static org.junit.Assert.*;

import java.io.IOException;
import java.util.*;
import org.junit.Test;

public class PadMacroTest {
  private final MacroSignal signal = new MacroSignal();

  private int pulse(long start, int length, int mask) {
    assertEquals(0, signal.event(true, false, 0, start, start, mask));
    return signal.event(false, false, 0, start, start + length, mask);
  }

  @Test
  public void legacyHomePulseRecognition() {
    for (int n : new int[] {1, 2})
      for (int drift = -15; drift <= 15; drift += 5) {
        signal.reset();
        long time = 1000;
        int result = 0;
        for (PadMacro.Step step :
            Arrays.asList(
                new PadMacro.Step(194, 0, n == 1 ? 150 : 60), new PadMacro.Step(194, 65, 60))) {
          time += step.waitMs + drift;
          assertEquals(194, step.key);
          assertEquals(0, result);
          result = pulse(time, step.hold + drift, 3);
          time += step.hold + drift;
        }
        assertEquals(n, result);
      }
  }

  @Test
  public void rejectSingleAndStale() {
    assertEquals(0, pulse(500, 60, 3));
    assertEquals(0, pulse(1100, 60, 3));
    assertEquals(0, pulse(1225, 60, 1));
    assertEquals(0, pulse(2000, 150, 3));
    assertEquals(0, pulse(2215, 60, 2));
  }

  @Test
  public void rejectHoldAndRepeats() {
    assertEquals(0, pulse(1000, 1750, 3));
    assertEquals(0, pulse(2815, 60, 3));
    signal.event(true, false, 0, 2940, 2940, 3);
    signal.event(true, false, 1, 2940, 2950, 3);
    assertEquals(0, signal.event(false, false, 0, 2940, 3000, 3));
  }

  @Test
  public void canceledOrDisconnected() {
    pulse(500, 60, 3);
    signal.event(true, true, 0, 625, 625, 3);
    assertEquals(0, signal.event(false, false, 0, 625, 685, 3));
    pulse(1000, 60, 3);
    signal.reset();
    assertEquals(0, pulse(1125, 60, 3));
  }

  @Test
  public void protocolExamples() {
    PadMacro m =
        new PadMacro(
            3,
            false,
            true,
            2000,
            Arrays.asList(new PadMacro.Step(183, 0, 100), new PadMacro.Step(184, 300, 100)));
    assertArrayEquals(new byte[] {83, -3, 11, 3, 1, 0, 1, 7, -48, 0, 55}, m.settings());
    assertArrayEquals(
        new byte[] {83, 0, 15, 3, 0, 0, -73, 0, 100, 1, 44, -72, 0, 100, -55}, m.events());
  }

  @Test
  public void limits() {
    PadMacro.Step s = new PadMacro.Step(180, 0, 4095);
    assertEquals(60, new PadMacro(4, true, false, 0, Collections.nCopies(11, s)).events().length);
    assertThrows(
        IllegalArgumentException.class,
        () -> new PadMacro(4, true, false, 0, Collections.nCopies(12, s)));
    assertThrows(IllegalArgumentException.class, () -> new PadMacro.Step(0, 0, 200));
    assertThrows(IllegalArgumentException.class, () -> new PadMacro.Step(180, 4096, 200));
    assertThrows(IllegalArgumentException.class, () -> PadMacro.preset(3));
  }

  static final class Wire implements Controller.Wire {
    int mapping, writes, fail;
    byte[] reply, events;

    public void send(byte[] q) {
      int command = u(q[1]);
      int slot = u(q[3]);
      if (q[0] == 31) {
        int n = u(q[2]);
        reply = frame(31, 0, n, mapping, mapping == 255 ? 255 : 0);
        if (mapping == 255) reply[5]++;
        return;
      }
      if (command == 253 && q[4] == 0) {
        reply = frame(83, 253, 11, slot, 0, 0, 0, 0, 0, 0);
        return;
      }
      if (command == 254) {
        reply = events.clone();
        if (fail == 3) reply[5]++;
        return;
      }
      writes++;
      if (fail == writes) {
        reply = null;
        return;
      }
      if (command == 253) reply = frame(83, 253, 7, slot, 1, 0);
      else if (command == 0) {
        events = q.clone();
        mapping = 255;
        reply = frame(83, 0, 6, slot, 0);
      } else if (command == 252) {
        mapping = 0;
        reply = frame(83, 252, 6, slot, 0);
      } else fail("unexpected packet");
    }

    public byte[] receive() {
      byte[] r = reply;
      reply = null;
      return r;
    }
  }

  @Test
  public void verifiedAndClear() throws Exception {
    Wire w = new Wire();
    Controller c = new Controller(w);
    PadMacro.preset(2).write(c);
    assertEquals(2, w.writes);
    assertEquals(255, w.mapping);
    PadMacro.clear(c, 2);
    assertEquals(3, w.writes);
    assertEquals(0, w.mapping);
  }

  @Test
  public void rejectOccupied() {
    for (int existing : new int[] {180, 193, 255}) {
      Wire w = new Wire();
      w.mapping = existing;
      assertThrows(IOException.class, () -> PadMacro.preset(2).write(new Controller(w)));
      assertEquals(0, w.writes);
    }
  }

  @Test
  public void neverDeleteNormalMapping() {
    Wire w = new Wire();
    w.mapping = 193;
    assertThrows(IOException.class, () -> PadMacro.clear(new Controller(w), 1));
    assertEquals(0, w.writes);
  }

  @Test
  public void failedAckNeverRepeatsWrites() {
    for (int i = 1; i <= 3; i++) {
      Wire w = new Wire();
      w.fail = i;
      assertThrows(IOException.class, () -> PadMacro.preset(1).write(new Controller(w)));
      assertEquals(Math.min(i, 2), w.writes);
    }
  }
}
