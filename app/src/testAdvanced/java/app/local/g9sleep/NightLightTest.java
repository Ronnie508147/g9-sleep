package app.local.g9sleep;

import static org.junit.Assert.*;

import java.io.IOException;
import java.util.*;
import org.junit.Test;

public class NightLightTest {
  private static final class Fake implements NightLight.Port {
    int value = 21;
    String serial = "first";
    boolean writable = true;
    boolean dropReply = false;
    List<Integer> writes = new ArrayList<>();

    public int read() {
      return value;
    }

    public int write(int next) throws IOException {
      writes.add(next);
      value = next == 0 ? 1 : next;
      if (dropReply) throw new IOException();
      return value;
    }

    public boolean allowWrite() {
      return writable;
    }

    public String identity() {
      return serial;
    }
  }

  private final NightLight n = new NightLight();
  private final Fake f = new Fake();

  @Test
  public void preserveFullColorAndRateLimit() throws Exception {
    f.value = 0x641215;
    n.darken(f, 0);
    assertTrue(n.pending());
    n.restore(f);
    n.restore(f);
    n.darken(f, 59000);
    assertEquals(Arrays.asList(0, 0x641215), f.writes);
    assertFalse(n.pending());
    n.darken(f, 60000);
    assertTrue(n.pending());
  }

  @Test
  public void neverBrightenAnOffPad() throws Exception {
    for (int v : new int[] {0, 1, 0x661201}) {
      f.value = v;
      n.darken(f, 0);
      n.restore(f);
    }
    assertTrue(f.writes.isEmpty());
  }

  @Test
  public void respectManualChange() throws Exception {
    n.darken(f, 0);
    f.value = 33;
    n.restore(f);
    assertEquals(33, f.value);
    assertFalse(n.pending());
    assertEquals(1, f.writes.size());
  }

  @Test
  public void doNotWriteToReplacement() throws Exception {
    n.darken(f, 0);
    f.serial = "replacement";
    n.restore(f);
    assertFalse(n.pending());
    assertEquals(1, f.writes.size());
  }

  @Test
  public void abortedBeforeWrite() throws Exception {
    f.writable = false;
    n.darken(f, 0);
    assertFalse(n.pending());
    assertTrue(f.writes.isEmpty());
  }

  @Test
  public void lostAckStillRetainsRecoveryValue() throws Exception {
    f.dropReply = true;
    assertThrows(IOException.class, () -> n.darken(f, 0));
    assertTrue(n.pending());
    f.dropReply = false;
    n.restore(f);
    assertEquals(Arrays.asList(0, 21), f.writes);
  }

  @Test
  public void longWakeCanRecoverAfterOldThreeSecondWindow() throws Exception {
    n.darken(f, 0);
    WakeWindow window = new WakeWindow(1000, true);
    assertTrue(window.open(5000));
    assertTrue(window.open(45999));
    assertFalse(window.open(46000));
    assertFalse(new WakeWindow(1000, false).open(9000));
    assertTrue(window.interval(15000) > window.interval(1100));
    n.restore(f);
    assertEquals(Arrays.asList(0, 21), f.writes);
  }

  @Test
  public void homeAfterLongSleepRestoresOriginalColorOnce() throws Exception {
    f.value = 0x641215;
    n.darken(f, 0);
    WakeWindow w = new WakeWindow(0, true);
    assertTrue(w.awaitingHome(45000, true, true));
    assertTrue(w.awaitingHome(230000, true, true));
    n.restore(f);
    n.restore(f);
    assertEquals(Arrays.asList(0, 0x641215), f.writes);
  }

  @Test
  public void lateDiscoveryHasLimits() {
    WakeWindow w = new WakeWindow(0, true);
    assertFalse(w.awaitingHome(44999, true, true));
    assertFalse(w.awaitingHome(600000, true, true));
    assertFalse(w.awaitingHome(60000, false, true));
    assertFalse(w.awaitingHome(60000, true, false));
    assertFalse(new WakeWindow(0, false).awaitingHome(60000, true, true));
  }

  @Test
  public void missingWakeAckIsVerifiedWithoutSendingTwice() throws Exception {
    n.darken(f, 0);
    f.dropReply = true;
    assertThrows(IOException.class, () -> n.restore(f));
    assertTrue(n.pending());
    f.dropReply = false;
    n.restore(f);
    assertFalse(n.pending());
    assertEquals(Arrays.asList(0, 21), f.writes);
  }

  @Test
  public void doNotRepeatUnconfirmedRestore() throws Exception {
    n.darken(f, 0);
    f.dropReply = true;
    assertThrows(IOException.class, () -> n.restore(f));
    f.value = 1;
    assertThrows(IOException.class, () -> n.restore(f));
    n.abandon();
    assertFalse(n.pending());
    assertEquals(Arrays.asList(0, 21), f.writes);
  }
}
