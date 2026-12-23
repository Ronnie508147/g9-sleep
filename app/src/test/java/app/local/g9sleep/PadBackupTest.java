package app.local.g9sleep;

import static app.local.g9sleep.Controller.Item.*;
import static org.junit.Assert.*;

import app.local.g9sleep.Controller.Item;
import java.io.IOException;
import java.util.*;
import org.junit.Test;

public class PadBackupTest {
  private Map<Item, int[]> original() {
    Map<Item, int[]> map = new EnumMap<>(Item.class);
    for (Item k : Item.values())
      map.put(
          k,
          k.zone()
              ? new int[] {10, 100}
              : k.back()
                  ? new int[] {0}
                  : k.strip()
                      ? new int[] {126, 100, 0, 255, 128, 128}
                      : k == HOME ? new int[] {0, 0, 21} : new int[] {16});
    return map;
  }

  @Test
  public void roundTripAllSettings() throws Exception {
    Map<Item, int[]> m = original();
    String encoded = PadBackup.encode(m);
    Map<Item, int[]> copy = PadBackup.decode(encoded);
    assertEquals(12, copy.size());
    assertTrue(PadBackup.changes(m, copy).isEmpty());
    copy.get(LS)[0] = 11;
    copy.get(L4)[0] = 180;
    assertEquals(Arrays.asList(LS, L4), PadBackup.changes(m, copy));
    assertEquals(10, m.get(LS)[0]);
  }

  @Test
  public void refuseUnknownAndUnsafeValues() throws Exception {
    Map<Item, int[]> m = original();
    String encoded = PadBackup.encode(m);
    for (String bad :
        new String[] {
          "",
          encoded + "|",
          encoded.replace("LS,10", "LS,100"),
          encoded.replace("LS,", "RS,"),
          encoded.replace("L4,0", "L4,255")
        }) assertThrows(IOException.class, () -> PadBackup.decode(bad));
    m.remove(L5);
    assertThrows(IOException.class, () -> PadBackup.encode(m));
    Map<Item, int[]> v = original();
    v.get(HOME)[2] = 1;
    assertThrows(IOException.class, () -> PadBackup.changes(original(), v));
    v.get(HOME)[2] = 21;
    v.get(LEFT)[3] = 1;
    assertThrows(IOException.class, () -> PadBackup.changes(original(), v));
  }

  @Test
  public void verifyEveryReadBeforeFirstWrite() throws Exception {
    Map<Item, int[]> dest = original();
    dest.get(LS)[0] = 12;
    Controller pad =
        new Controller(
            new Controller.Wire() {
              public void send(byte[] msg) {
                assertTrue(Controller.readRequest(msg));
              }

              public byte[] receive() {
                return Controller.frame(5, 8, 10, 0, 194, 0, 0, 22, 1);
              }
            });
    assertThrows(IOException.class, () -> PadBackup.restore(pad, original(), dest, () -> fail()));
  }
}
