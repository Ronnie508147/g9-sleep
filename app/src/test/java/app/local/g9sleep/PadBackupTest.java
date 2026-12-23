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
    map.put(GRIPS, new int[] {75, 75});
    return map;
  }

  @Test
  public void legacyBackupDoesNotChangeVibration() throws Exception {
    Map<Item, int[]> a = original(), b = PadBackup.decode(PadBackup.encode(a));
    assertFalse(b.containsKey(GRIPS));
    a.get(GRIPS)[0] = 0;
    assertTrue(PadBackup.changes(a, b).isEmpty());
    assertThrows(IOException.class, () -> Profiles.load(PadBackup.encode(a)));
  }

  @Test
  public void profileRoundTripAndSafeNames() throws Exception {
    Map<Item, int[]> a = original();
    String data = PadBackup.encode(a, true);
    Map<Item, int[]> b = Profiles.load(data);
    assertEquals(13, b.size());
    assertTrue(Profiles.same(a, b));
    assertThrows(
        IOException.class, () -> Profiles.load(data.replace("GRIPS,75,75", "GRIPS,75,140")));
    assertThrows(IOException.class, () -> Profiles.load(data.replace("GRIPS,75,75", "LAYOUT,16")));
    Set<String> names = new HashSet<>(Arrays.asList("Racing", "日常"));
    assertEquals("赛车", Profiles.name(" 赛车 ", names, null));
    assertEquals("racing", Profiles.name("racing", names, "Racing"));
    for (String input : new String[] {" ", "RACING", "日常", "x\ny"})
      assertThrows(IOException.class, () -> Profiles.name(input, names, null));
  }

  @Test
  public void profilePlanPreservesAmbiguousHomeAndUnchangedFields() throws Exception {
    Map<Item, int[]> a = original(), b = original();
    b.get(HOME)[2] = 1;
    b.get(GRIPS)[0] = 0;
    Map<Item, int[]> plan = Profiles.plan(a, b);
    assertEquals(Collections.singletonList(GRIPS), PadBackup.changes(a, plan));
    assertEquals(21, plan.get(HOME)[2]);
    assertEquals(1, b.get(HOME)[2]);
    assertFalse(Profiles.same(a, b));
    a.remove(L5);
    assertThrows(IOException.class, () -> Profiles.plan(a, b));
  }

  /** A real request/reply cycle through all 13 fields, with a write log. */
  private static final class Pad implements Controller.Wire {
    int l = 75, r = 75;
    int writes;
    byte[] pending;

    public void send(byte[] q) {
      if (!Controller.readRequest(q)) {
        assertEquals(37, q[0]);
        assertEquals(1, q[3]);
        writes++;
        l = q[4];
        r = q[8];
        pending = q;
        return;
      }
      pending =
          switch (q[0]) {
            case 5 ->
                q[1] == 8
                    ? Controller.frame(5, 8, 10, 0, 194, 0, 0, 21, 1)
                    : Controller.frame(5, 12, 12, 0, q[4], 126, 100, 0, 255, 128, 128);
            case 7 -> Controller.frame(7, q[1], 6, 0, ((q[1] - 1) % 4) < 2 ? 10 : 100);
            case 31 -> Controller.frame(31, 0, q[2], 0, 0);
            case 30 -> Controller.frame(30, 16);
            case 37 -> Controller.frame(37, 1, 13, 0, l, 0, 0, 0, r, 0, 0, 0);
            default -> throw new AssertionError();
          };
    }

    public byte[] receive() {
      byte[] p = pending;
      pending = null;
      return p;
    }
  }

  @Test
  public void switchTwoProfilesAndRestoreOnlyChangedGrips() throws Exception {
    Pad wire = new Pad();
    Controller pad = new Controller(wire);
    Map<Item, int[]> daily = original(), race = original();
    race.get(GRIPS)[0] = 100;
    PadBackup.restore(pad, daily, Profiles.plan(daily, race), () -> fail());
    assertArrayEquals(new int[] {100, 75}, pad.read(GRIPS));
    PadBackup.restore(pad, race, Profiles.plan(race, daily), () -> fail());
    assertArrayEquals(new int[] {75, 75}, pad.read(GRIPS));
    assertEquals(2, wire.writes);
    wire.r = 25;
    assertThrows(IOException.class, () -> PadBackup.restore(pad, daily, race, () -> fail()));
    assertEquals(2, wire.writes);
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
