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
  public void restartWhileDarkRestoresFullColorOnSameConnection() throws Exception {
    f.value = 0x726415;
    f.serial = "6793/null";
    n.darken(f, 2500);
    NightLight restarted = new NightLight();
    assertTrue(restarted.recover(n.snapshot(29), 29, 0, 200000));
    restarted.restore(f);
    assertEquals(Arrays.asList(0, 0x726415), f.writes);
    assertNull(restarted.snapshot(29));
  }

  @Test
  public void restartDoesNotReapplyAfterManualOffOrReboot() throws Exception {
    n.darken(f, 200);
    String saved = n.snapshot(29);
    NightLight restarted = new NightLight();
    assertFalse(restarted.recover(saved, 29, 1, 201));
    assertFalse(restarted.recover(saved, 30, 0, 201));
    assertFalse(restarted.recover(saved, 29, 0, 100));
    assertFalse(restarted.recover(null, 29, 0, 201));
    restarted.restore(f);
    assertEquals(Collections.singletonList(0), f.writes);
  }

  @Test
  public void rejectMalformedRecovery() {
    for (String record :
        new String[] {
          "",
          "1|29|60000|21",
          "1|29|60000|1|0|0|pad",
          "1|29|60000|99999999999999999999|0|0|pad",
          "1|29|60000|21|x|0|pad",
          "1|29|60000|21|0|0|",
          "1|29|60000|65535|0|0|pad"
        }) {
      assertFalse(n.recover(record, 29, 0, 100));
      assertFalse(n.pending());
    }
  }

  @Test
  public void restartCannotWriteToRepluggedPadWithoutSerial() throws Exception {
    f.serial = "6793/null";
    n.darken(f, 5000);
    NightLight restarted = new NightLight();
    assertTrue(restarted.recover(n.snapshot(29), 29, 0, 6000));
    f.serial = "55009/null";
    restarted.restore(f);
    assertFalse(restarted.pending());
    assertEquals(Collections.singletonList(0), f.writes);
  }

  @Test
  public void restartAfterLostWakeReplyOnlyVerifies() throws Exception {
    n.darken(f, 0);
    f.dropReply = true;
    assertThrows(IOException.class, () -> n.restore(f));
    NightLight restarted = new NightLight();
    assertTrue(restarted.recover(n.snapshot(29), 29, 0, 5000));
    f.value = 1;
    assertThrows(IOException.class, () -> restarted.restore(f));
    f.value = 21;
    restarted.restore(f);
    assertFalse(restarted.pending());
    assertEquals(Arrays.asList(0, 21), f.writes);
  }

  @Test
  public void chargerNegotiationDefersInsteadOfDroppingPendingColor() throws Exception {
    n.darken(f, 0);
    f.writable = false;
    assertThrows(IOException.class, () -> n.restore(f));
    assertTrue(n.pending());
    f.writable = true;
    n.restore(f);
    assertEquals(Arrays.asList(0, 21), f.writes);
  }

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
