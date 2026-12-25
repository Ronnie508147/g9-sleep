package app.local.g9sleep;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.Predicate;

/** Whitelisted G9 2026 settings. Reads can retry. A write is sent at most once. */
final class Controller {
  enum Item {
    HOME("Home"),
    LEFT("左灯带"),
    RIGHT("右灯带"),
    LS("左摇杆"),
    RS("右摇杆"),
    LT("LT"),
    RT("RT"),
    L4("L4"),
    R4("R4"),
    L5("L5"),
    R5("R5"),
    LAYOUT("布局"),
    GRIPS("握把震动");
    final String title;

    Item(String title) {
      this.title = title;
    }

    boolean strip() {
      return this == LEFT || this == RIGHT;
    }

    boolean zone() {
      return this == LS || this == RS || this == LT || this == RT;
    }

    boolean back() {
      return this == L4 || this == R4 || this == L5 || this == R5;
    }

    int index() {
      return switch (this) {
        case LEFT, LS, L4 -> 1;
        case RIGHT, RS, R4 -> 2;
        case L5 -> 3;
        case R5 -> 4;
        case LT -> 5;
        case RT -> 6;
        default -> throw new IllegalArgumentException();
      };
    }
  }

  static final int[] EFFECTS = {1, 2, 4, 255};
  static final int[] KEYS = {
    0, 0xb4, 0xb5, 0xb7, 0xb8, 0xba, 0xbb, 0xbe, 0xbf, 0xc0, 0xc1, 0xb0, 0xb1, 0xb2, 0xb3, 0xbc,
    0xbd, 0xc2, 0xef, 0xf0, 0xf1, 0xf2, 0xf3, 0xf4, 0xf5, 0xf6, 0xf7, 0xf8, 0xf9, 0xfa, 0xfb, 0xfc,
    0xfd, 0xfe
  };
  static final String[] NAMES = {
    "未分配", "A", "B", "X", "Y", "LB", "RB", "LT", "RT", "L3", "R3", "↑", "↓", "←", "→", "视图", "菜单",
    "Home", "左杆 ←", "左杆 ↖", "左杆 ↑", "左杆 ↗", "左杆 →", "左杆 ↘", "左杆 ↓", "左杆 ↙", "右杆 ←", "右杆 ↖", "右杆 ↑",
    "右杆 ↗", "右杆 →", "右杆 ↘", "右杆 ↓", "右杆 ↙"
  };

  static int indexOf(int[] values, int v) {
    for (int i = 0; i < values.length; i++) if (values[i] == v) return i;
    return -1;
  }

  static boolean valid(Item item, int[] v) {
    if (v == null) return false;
    for (int i : v) if (i < 0 || i > 255) return false;
    if (item.strip())
      return v.length == 6 && v[1] <= 100 && v[2] <= 100 && indexOf(EFFECTS, v[3]) >= 0;
    if (item == Item.HOME) return v.length == 3 && v[1] <= 100 && v[2] <= 100;
    if (item.zone()) return v.length == 2 && v[0] < v[1] && v[1] <= 100;
    if (item == Item.GRIPS) return v.length == 2 && v[0] <= 100 && v[1] <= 100;
    if (item.back()) return v.length == 1 && indexOf(KEYS, v[0]) >= 0;
    return v.length == 1 && (v[0] == 16 || v[0] == 4);
  }

  interface Wire {
    void send(byte[] data) throws IOException;

    byte[] receive() throws IOException;
  }

  private final Wire wire;

  Controller(Wire wire) {
    this.wire = wire;
  }

  static byte[] frame(int... fields) {
    byte[] p = new byte[fields.length + 1];
    for (int i = 0; i < fields.length; i++) p[i] = (byte) fields[i];
    p[fields.length] = Lamp.sum(p, fields.length);
    return p;
  }

  static int u(byte b) {
    return b & 255;
  }

  static boolean readRequest(byte[] q) {
    if (q == null || q.length < 3) return false;
    if (Arrays.equals(q, frame(30, 0)) || Arrays.equals(q, Lamp.home(0, 0, 0, 0))) return true;
    if (Arrays.equals(q, gripQuery())) return true;
    if (q.length != 6) return false;
    return (q[4] >= 1 && q[4] <= 2 && Arrays.equals(q, frame(5, 12, 6, 0, q[4])))
        || (q[1] >= 1 && q[1] <= 8 && Arrays.equals(q, frame(7, q[1], 6, 0, 0)))
        || (q[2] >= 1 && q[2] <= 4 && Arrays.equals(q, frame(31, 0, q[2], 0, 0)));
  }

  static boolean has(byte[] p, int length, int... prefix) {
    if (p == null || p.length < length || p[length - 1] != Lamp.sum(p, length - 1)) return false;
    for (int i = 0; i < prefix.length; i++) if (u(p[i]) != prefix[i]) return false;
    return true;
  }

  byte[] exchange(byte[] request, boolean write, Predicate<byte[]> accepts) throws IOException {
    // Reading the first page of an unknown long macro must never be retried.
    boolean macroEvents = request.length == 6 && request[0] == 0x53 && u(request[1]) == 0xfe;
    for (int attempt = 0; attempt < (write || macroEvents ? 1 : 2); attempt++) {
      wire.send(request);
      long start = System.nanoTime();
      for (int i = 0; i < 24 && System.nanoTime() - start < 600_000_000L; i++) {
        byte[] p = wire.receive();
        if (p == null) break;
        if (accepts.test(p)) return p;
      }
    }
    throw new IOException(write ? "未收到写入确认，请重新读取" : "未收到有效配置，请退出极致操控后重试");
  }

  private int zone(int n) throws IOException {
    return u(exchange(frame(7, n, 6, 0, 0), false, p -> has(p, 6, 7, n, 6, 0))[4]);
  }

  static final class MacroPresent extends IOException {
    MacroPresent() {
      super("已设置背键宏。普通映射不会覆盖宏，管理时请使用背键宏菜单。");
    }
  }

  static boolean mapping(byte[] p, int n) {
    if (p == null || p.length < 6 || p[0] != 31 || p[1] != 0 || p[2] != n) return false;
    if (p[3] == -1 && p[4] == -1 && p[5] == (byte) (Lamp.sum(p, 5) + 1)) return true;
    return has(p, 6, 31, 0, n);
  }

  private static byte[] gripQuery() {
    return frame(0x25, 1, 13, 0, 0, 0, 0, 0, 0, 0, 0, 0);
  }

  private byte[] gripPacket() throws IOException {
    return exchange(
        gripQuery(), false, p -> has(p, 13, 0x25, 1, 13, 0) && u(p[4]) <= 100 && u(p[8]) <= 100);
  }

  private static int[] grips(byte[] p) {
    return new int[] {u(p[4]), u(p[8])};
  }

  // Preserve all six device-specific trigger bytes. Profiles store only the two grip levels.
  private int[] setGrips(int[] expected, int[] next) throws IOException {
    byte[] live = gripPacket();
    if (!Arrays.equals(grips(live), expected)) throw new IOException("震动设置已变化，请重新读取");
    if (Arrays.equals(expected, next)) return grips(live);
    byte[] cmd = Arrays.copyOf(live, 13);
    cmd[3] = 1;
    cmd[4] = (byte) next[0];
    cmd[8] = (byte) next[1];
    cmd[12] = Lamp.sum(cmd, 12);
    echo(cmd);
    byte[] actual = gripPacket();
    if (!Arrays.equals(cmd, 4, 12, actual, 4, 12)) throw new IOException("震动回读不一致，请刷新核对");
    return grips(actual);
  }

  int[] read(Item item) throws IOException {
    if (item == Item.GRIPS) return grips(gripPacket());
    int[] v;
    if (item == Item.HOME) {
      byte[] p = exchange(Lamp.home(0, 0, 0, 0), false, a -> Lamp.valid(a, a.length) && a[3] == 0);
      v = new int[] {u(p[5]), u(p[6]), u(p[7])};
    } else if (item.strip()) {
      int side = item.index();
      byte[] p = exchange(frame(5, 12, 6, 0, side), false, a -> has(a, 12, 5, 12, 12, 0, side));
      v = new int[] {u(p[5]), u(p[6]), u(p[7]), u(p[8]), u(p[9]), u(p[10])};
    } else if (item.zone()) {
      v = new int[] {zone(item.index()), zone(item.index() + 2)};
    } else if (item.back()) {
      int n = item.index();
      byte[] p = exchange(frame(31, 0, n, 0, 0), false, a -> mapping(a, n));
      if (p[3] == -1 && p[4] == -1) throw new MacroPresent();
      if (p[3] == -1 || p[4] != 0) throw new IOException("该背键可能绑定了宏，已保护原设置");
      v = new int[] {u(p[3])};
    } else {
      v = new int[] {u(exchange(frame(30, 0), false, a -> has(a, 3, 30))[1])};
    }
    if (!valid(item, v)) throw new IOException("不支持的设置值，已禁用写入");
    return v;
  }

  private void echo(byte[] q) throws IOException {
    exchange(q, true, p -> p.length >= q.length && Arrays.equals(p, 0, q.length, q, 0, q.length));
  }

  static boolean matches(Item item, int[] target, int[] actual) {
    if (!valid(item, target) || !valid(item, actual)) return false;
    if (!item.strip()) return Arrays.equals(target, actual);
    if (target[3] != actual[3]) return false;
    if (target[3] == 4 && target[5] != actual[5]) return false;
    if ((target[3] == 4 || target[3] == 2) && target[4] != actual[4]) return false;
    for (int i = 0; i < 3; i++) if (Math.abs(target[i] - actual[i]) > 2) return false;
    return true;
  }

  int[] apply(Item item, int[] expected, int[] v) throws IOException {
    if (!valid(item, expected) || !valid(item, v)) throw new IOException("设置范围无效");
    if (item == Item.GRIPS) return setGrips(expected, v);
    if (!Arrays.equals(read(item), expected)) throw new IOException("配置已变化，请重读后再操作");
    if (Arrays.equals(v, expected)) return expected;
    if (item.strip()) {
      int side = item.index();
      exchange(
          frame(5, 12, 12, 1, side, v[0], v[1], v[2], v[3], v[4], v[5]),
          true,
          p -> has(p, 7, 5, 12, 7, 1, side, 1));
    } else if (item == Item.HOME) {
      if (v[2] < 1) throw new IOException("熄灯请使用首页的熄灯按钮");
      echo(Lamp.home(1, v[0], v[1], v[2]));
    } else if (item.zone()) {
      // Even the intermediate pair must be ordered. Stop at the first failed verification.
      int first = v[0] >= expected[1] ? 1 : 0;
      int[] current = expected.clone();
      for (int i : new int[] {first, 1 - first}) {
        if (current[i] == v[i]) continue;
        echo(frame(7, item.index() + i * 2, 6, 1, v[i]));
        current[i] = v[i];
        if (!Arrays.equals(current, read(item))) throw new IOException("行程核对失败，请重读两端数值");
      }
      return current;
    } else if (item.back()) {
      echo(frame(31, v[0] == 0 ? 2 : 1, item.index(), v[0], 0));
    } else {
      echo(frame(30, v[0]));
    }
    int[] result = read(item);
    if (!matches(item, v, result)) throw new IOException("回读与目标不符，请重读实际设置");
    return result;
  }
}
