package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;
import static app.local.g9sleep.Controller.Item.*;
import static org.junit.Assert.*;

import java.io.*;
import java.util.*;
import org.junit.Test;

public class ControllerTest implements Controller.Wire {
  private final Queue<byte[]> packets = new ArrayDeque<>();
  private final List<byte[]> sent = new ArrayList<>();
  private final Controller pad = new Controller(this);

  public void send(byte[] q) {
    sent.add(q);
  }

  public byte[] receive() {
    return packets.poll();
  }

  private void reply(int... fields) {
    packets.add(frame(fields));
  }

  private byte[] motors(int write, int left, int right) {
    return frame(0x25, 1, 13, write, left, 1, 2, 3, right, 4, 5, 6);
  }

  @Test
  public void gripsPreserveOtherFieldsAndVerify() throws Exception {
    packets.add(motors(0, 75, 50));
    packets.add(motors(1, 25, 50));
    packets.add(motors(0, 25, 50));
    assertArrayEquals(new int[] {25, 50}, pad.apply(GRIPS, new int[] {75, 50}, new int[] {25, 50}));
    assertArrayEquals(new byte[] {37, 1, 13, 0, 0, 0, 0, 0, 0, 0, 0, 0, 51}, sent.get(0));
    assertArrayEquals(motors(1, 25, 50), sent.get(1));
    assertArrayEquals(sent.get(0), sent.get(2));
    assertTrue(readRequest(sent.get(0)));
    assertFalse(readRequest(sent.get(1)));
    assertFalse(readRequest(motors(0, 0, 0)));
  }

  @Test
  public void gripsRejectInvalidOrStaleLevelsBeforeWriting() throws Exception {
    assertTrue(valid(GRIPS, new int[] {0, 100}));
    assertFalse(valid(GRIPS, new int[] {100, 101}));
    assertFalse(valid(GRIPS, new int[] {0}));
    packets.add(motors(0, 50, 25));
    assertThrows(IOException.class, () -> pad.apply(GRIPS, new int[] {50, 50}, new int[] {25, 25}));
    assertEquals(1, sent.size());
    assertTrue(readRequest(sent.get(0)));
  }

  @Test
  public void gripReadRequiresCorrectChecksumAndLevels() {
    byte[] bad = motors(0, 0, 100);
    bad[12]++;
    packets.add(bad);
    packets.add(motors(1, 0, 100));
    packets.add(motors(0, 150, 0));
    assertThrows(IOException.class, () -> pad.read(GRIPS));
    assertTrue(sent.stream().allMatch(Controller::readRequest));
  }

  @Test
  public void gripWriteIsNotRepeatedOnMissingAck() {
    packets.add(motors(0, 75, 50));
    assertThrows(IOException.class, () -> pad.apply(GRIPS, new int[] {75, 50}, new int[] {0, 0}));
    assertEquals(2, sent.size());
    assertArrayEquals(motors(1, 0, 0), sent.get(1));
  }

  @Test
  public void gripEchoAloneIsNotSuccess() {
    packets.add(motors(0, 75, 50));
    packets.add(motors(1, 0, 0));
    packets.add(motors(0, 0, 50));
    assertThrows(IOException.class, () -> pad.apply(GRIPS, new int[] {75, 50}, new int[] {0, 0}));
    assertEquals(3, sent.size());
  }

  private void strip(int n, int h, int s, int b, int effect, int speed, int rainbow) {
    reply(5, 12, 12, 0, n, h, s, b, effect, speed, rainbow);
  }

  @Test
  public void readsIgnoreOtherSideWrongChecksumsAndUnsolicitedPackets() throws Exception {
    packets.add(new byte[0]);
    packets.add(new byte[] {67, 1, 2});
    strip(2, 100, 50, 50, 1, 0, 128);
    byte[] bad = frame(5, 12, 12, 0, 1, 100, 50, 50, 1, 0, 128);
    bad[11]++;
    packets.add(bad);
    strip(1, 79, 90, 70, 255, 64, 128);
    assertArrayEquals(new int[] {79, 90, 70, 255, 64, 128}, pad.read(LEFT));
    assertArrayEquals(new byte[] {5, 12, 6, 0, 1, 24}, sent.get(0));
    assertEquals(1, sent.size());
  }

  @Test
  public void previewAllowsOnlyKnownReads() {
    assertTrue(readRequest(frame(5, 12, 6, 0, 1)));
    assertTrue(readRequest(Lamp.home(0, 0, 0, 0)));
    assertTrue(readRequest(frame(30, 0)));
    assertFalse(readRequest(Lamp.home(1, 0, 0, 0)));
    assertFalse(readRequest(frame(30, 4)));
    assertFalse(readRequest(frame(5, 12, 6, 2, 0)));
    assertFalse(readRequest(frame(5, 12, 6, 0, 3)));
    for (int n = 1; n <= 8; n++) {
      assertTrue(readRequest(frame(7, n, 6, 0, 0)));
      assertFalse(readRequest(frame(7, n, 6, 1, 0)));
      assertEquals(n <= 4, readRequest(frame(31, 0, n, 0, 0)));
      assertFalse(readRequest(frame(31, 2, n, 0, 0)));
    }
  }

  @Test
  public void homeColorVerified() throws Exception {
    reply(5, 8, 10, 0, 194, 0, 0, 21, 1);
    reply(5, 8, 10, 1, 194, 64, 100, 21, 1);
    reply(5, 8, 10, 0, 194, 64, 100, 21, 1);
    int[] color = {64, 100, 21};
    assertArrayEquals(color, pad.apply(HOME, new int[] {0, 0, 21}, color));
    assertArrayEquals(Lamp.home(1, 64, 100, 21), sent.get(1));
  }

  @Test
  public void independentStripsWithColorQuantization() throws Exception {
    int[] v = {179, 100, 25, 2, 140, 128};
    strip(2, 50, 90, 41, 255, 140, 128);
    reply(5, 12, 7, 1, 2, 1);
    strip(2, 178, 100, 24, 2, 140, 128);
    assertArrayEquals(
        new int[] {178, 100, 24, 2, 140, 128},
        pad.apply(RIGHT, new int[] {50, 90, 41, 255, 140, 128}, v));
    assertArrayEquals(frame(5, 12, 12, 1, 2, 179, 100, 25, 2, 140, 128), sent.get(1));
    assertFalse(matches(RIGHT, v, new int[] {176, 100, 24, 2, 140, 128}));
  }

  @Test
  public void rainbowUsesDedicatedBrightness() {
    int[] v = {0, 0, 0, 4, 50, 20};
    assertFalse(matches(LEFT, v, new int[] {0, 0, 0, 4, 50, 128}));
    assertFalse(matches(LEFT, v, new int[] {0, 0, 0, 4, 51, 20}));
    assertTrue(matches(LEFT, v, v));
  }

  @Test
  public void missingAckNeverReplaysWrite() {
    strip(1, 0, 50, 21, 1, 128, 128);
    reply(5, 12, 7, 1, 2, 1);
    assertThrows(
        IOException.class,
        () ->
            pad.apply(
                LEFT, new int[] {0, 50, 21, 1, 128, 128}, new int[] {0, 50, 21, 255, 128, 128}));
    assertEquals(2, sent.size());
  }

  @Test
  public void mappingAndClear() throws Exception {
    reply(31, 0, 1, 0, 0);
    reply(31, 1, 1, 192, 0);
    reply(31, 0, 1, 192, 0);
    assertEquals(192, pad.apply(L4, new int[] {0}, new int[] {192})[0]);
    assertArrayEquals(new byte[] {31, 1, 1, (byte) 192, 0, (byte) 225}, sent.get(1));
    reply(31, 0, 4, 193, 0);
    reply(31, 2, 4, 0, 0);
    reply(31, 0, 4, 0, 0);
    assertEquals(0, pad.apply(R5, new int[] {193}, new int[] {0})[0]);
    assertArrayEquals(frame(31, 2, 4, 0, 0), sent.get(4));
    assertEquals(KEYS.length, NAMES.length);
  }

  @Test
  public void staleOrMacroKeysRemainUntouched() {
    reply(31, 0, 3, 181, 0);
    assertThrows(IOException.class, () -> pad.apply(L5, new int[] {0}, new int[] {192}));
    packets.add(new byte[] {31, 0, 3, -1, -1, 33});
    assertThrows(IOException.class, () -> pad.apply(L5, new int[] {0}, new int[] {192}));
    reply(31, 0, 3, 255, 255);
    assertThrows(IOException.class, () -> pad.read(L5));
    assertTrue(sent.stream().allMatch(Controller::readRequest));
  }

  @Test
  public void layoutAndNoOp() throws Exception {
    reply(30, 16);
    pad.apply(LAYOUT, new int[] {16}, new int[] {16});
    assertEquals(1, sent.size());
    reply(30, 16);
    reply(30, 4);
    reply(30, 4);
    assertEquals(4, pad.apply(LAYOUT, new int[] {16}, new int[] {4})[0]);
    assertArrayEquals(frame(30, 4), sent.get(2));
  }

  private void zone(int n, int low, int high) {
    reply(7, n, 6, 0, low);
    reply(7, n + 2, 6, 0, high);
  }

  @Test
  public void zonesChangeInSafeOrder() throws Exception {
    zone(6, 5, 35);
    reply(7, 8, 6, 1, 98);
    zone(6, 5, 98);
    reply(7, 6, 6, 1, 40);
    zone(6, 40, 98);
    pad.apply(RT, new int[] {5, 35}, new int[] {40, 98});
    assertArrayEquals(frame(7, 8, 6, 1, 98), sent.get(2));
    assertArrayEquals(frame(7, 6, 6, 1, 40), sent.get(5));
    zone(1, 10, 100);
    reply(7, 1, 6, 1, 0);
    zone(1, 0, 100);
    reply(7, 3, 6, 1, 8);
    zone(1, 0, 8);
    assertArrayEquals(new int[] {0, 8}, pad.apply(LS, new int[] {10, 100}, new int[] {0, 8}));
  }

  @Test
  public void failedVerificationStopsSecondZoneWrite() {
    zone(2, 10, 100);
    reply(7, 2, 6, 1, 2);
    zone(2, 10, 100);
    assertThrows(IOException.class, () -> pad.apply(RS, new int[] {10, 100}, new int[] {2, 95}));
    assertEquals(5, sent.size());
  }

  @Test
  public void rejectUnknownValuesBeforeSending() {
    assertThrows(IOException.class, () -> pad.apply(LT, new int[] {5, 95}, new int[] {75, 75}));
    assertThrows(IOException.class, () -> pad.apply(R4, new int[] {0}, new int[] {255}));
    assertThrows(IOException.class, () -> pad.apply(LAYOUT, new int[] {16}, new int[] {5}));
    assertFalse(valid(LEFT, new int[] {0, 0, 0, 3, 0, 0}));
    assertFalse(valid(HOME, new int[] {256, 0, 50}));
    assertTrue(sent.isEmpty());
  }
}
