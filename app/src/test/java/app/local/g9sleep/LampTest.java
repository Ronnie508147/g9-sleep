package app.local.g9sleep;

import static org.junit.Assert.*;

import java.io.*;

public class LampTest {
  @org.junit.Test
  public void packetsAndBrightness() throws Exception {
    assertTrue((Lamp.home(0, 0, 0, 0)[5] & 255) == 213);
    assertTrue((Lamp.home(1, 0, 0, 0)[9] & 255) == 219);
    assertTrue(Lamp.target(1, 1) == Lamp.target(100, 1));
    assertTrue(Lamp.target(100, 21) == 0);
    assertTrue(Lamp.target(101, 1) == 1);
    assertTrue(Lamp.mustWrite(0, 1) && Lamp.mustWrite(1, 1));
    assertTrue(Lamp.display(100, 0, 1, 1) == 0);
    assertTrue(Lamp.display(101, 1, 1, 0) == 1);
    assertTrue(Lamp.display(0, 1, 1, 0) == 0);
    assertTrue(Lamp.display(0, 1, 1, 1) == 1);
    assertTrue(Lamp.display(0, 25, 25, 0) == 25);
    assertTrue(Lamp.display(120, 20, 20, 0) == 20);
    for (int i = 0; i <= 100; i++) {
      assertTrue(Lamp.target(100 + i, 21) == i);
      byte[] packet = Lamp.home(1, 0, 0, i);
      assertTrue(Lamp.value(packet) == i);
      assertTrue(Lamp.valid(packet, packet.length));
      packet[7]++;
      assertTrue(!Lamp.valid(packet, packet.length));
    }
  }

  @org.junit.Test
  public void identity() {
    assertTrue(Lamp.isPad(0x3537, 0x1136, "Legion Gaming Controller G9 2026"));
    assertFalse(Lamp.isPad(0x3537, 0x1136, null));
    assertFalse(Lamp.isPad(0x3537, 0x1134, "Legion Gaming Controller G9 2026"));
  }

  @org.junit.Test
  public void rejectInvalidPacketsAndSettings() {
    assertFalse(Lamp.valid(null, 10));
    assertFalse(Lamp.valid(new byte[6], 10));
    byte[] q = Lamp.home(1, 0, 0, 101);
    assertFalse(Lamp.valid(q, q.length));
    assertFalse(Lamp.valid(Lamp.home(1, 0, 0, 1), 9));
    assertThrows(IllegalArgumentException.class, () -> Lamp.target(201, 0));
    assertThrows(IOException.class, () -> Lamp.display(120, 20, 19, 20));
  }

  @org.junit.Test
  public void preserveColorAfterOff() {
    int original = 0x0a140f;
    assertEquals(0x0a1415, Lamp.target(121, Lamp.resumeColor(1, 0, original)));
    assertEquals(1, Lamp.resumeColor(1, 1, original));
    assertEquals(0x0c1f28, Lamp.resumeColor(0x0c1f28, 0, original));
    assertEquals(0, Lamp.resumeColor(0, 0, -1));
    assertEquals(0x0a1401, Lamp.target(101, original));
    assertFalse(Lamp.mustWrite(original, original));
  }

  @org.junit.Test
  public void presetOnlyChangesBrightness() {
    int op = 100 + Lamp.PRESET_BRIGHTNESS;
    for (int h : new int[] {0, 85, 126, 194, 255}) {
      for (int saturation : new int[] {0, 37, 100}) {
        int color = h << 16 | saturation << 8;
        for (int b = 0; b <= 100; b++) assertEquals(color | 20, Lamp.target(op, color | b));
        assertFalse(Lamp.mustWrite(Lamp.target(op, color | 20), color | 20));
      }
    }
    assertThrows(IllegalArgumentException.class, () -> Lamp.target(2, 21));
  }

  @org.junit.Test
  public void presetUsesPreOffColorUnlessControllerHasChanged() {
    int op = 100 + Lamp.PRESET_BRIGHTNESS;
    assertEquals(0x556414, Lamp.target(op, Lamp.resumeColor(1, 0, 0x556415)));
    assertEquals(0x7e2614, Lamp.target(op, Lamp.resumeColor(0x7e2632, 0, 0x556415)));
  }
}
