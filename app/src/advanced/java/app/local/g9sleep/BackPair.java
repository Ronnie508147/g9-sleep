package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;

import app.local.g9sleep.NavigationKeys.Prefix;
import java.io.IOException;
import java.util.Arrays;

/** Only the two selected slots are read. Refuse unrelated macros before any change. */
final class BackPair {
  static final Item[] SLOTS = {Item.L4, Item.R4, Item.L5, Item.R5};

  static String name(int slot) {
    return SLOTS[slot - 1].title;
  }

  static boolean valid(int b, int h) {
    return b >= 1 && b <= 4 && h >= 1 && h <= 4 && b != h;
  }

  final int back, home;
  final Prefix prefix;
  final Binding[] wanted, prior = new Binding[2];

  BackPair(int back, int home, Prefix prefix) {
    if (!valid(back, home)) throw new IllegalArgumentException("两个动作不能使用同一背键");
    this.back = back;
    this.home = home;
    this.prefix = prefix;
    wanted =
        new Binding[] {
          new Binding(back, 255, PadMacro.navigation(back, prefix, true)),
          new Binding(home, 255, PadMacro.navigation(home, prefix, false))
        };
  }

  static final class Binding {
    final int slot, code;
    final PadMacro macro;

    Binding(int n, int code, PadMacro m) {
      slot = n;
      this.code = code;
      macro = m;
    }

    boolean same(Binding b) {
      return b != null
          && slot == b.slot
          && code == b.code
          && (code != 255 || Arrays.equals(macro.events(), b.macro.events()));
    }

    String label() {
      if (code != 255) return NAMES[indexOf(KEYS, code)];
      int first = macro.steps.get(0).key;
      return (first == 0xbc ? "View" : NAMES[indexOf(KEYS, first)])
          + " → "
          + (macro.steps.get(1).key == 0xc1 ? "R3" : "L3");
    }
  }

  static class LongMacro extends IOException {
    LongMacro() {
      super("检测到长宏或不完整的数据包，已停止。请重新插拔手柄后再试。");
    }
  }

  static Binding read(Controller c, int slot) throws IOException {
    int code = PadMacro.mappingOf(c, slot);
    if (code != 255) return new Binding(slot, code, null);
    IOException protect = new IOException(name(slot) + " 已有其他自定义宏，已保护。请另选背键。");
    byte[] config =
        c.exchange(frame(83, 253, 6, slot, 0), false, p -> has(p, 11, 83, 253, 11, slot, 0));
    if (!has(config, 11, 83, 253, 11, slot, 0, 0, 0, 0, 0, 0)) throw protect;
    byte[] events;
    try {
      events =
          c.exchange(
              frame(83, 254, 6, slot, 0),
              false,
              p -> p.length >= 5 && p[0] == 83 && p[3] == slot && u(p[1]) < 128);
    } catch (IOException error) {
      throw new LongMacro();
    }
    int length = u(events[2]);
    if (events[1] != 0 || length >= 60 || length < 5 || !has(events, length, 83, 0, length, slot))
      throw new LongMacro();
    if (length != 15) throw protect;
    for (Prefix prefix : Prefix.values())
      for (boolean back : new boolean[] {true, false}) {
        PadMacro candidate = PadMacro.navigation(slot, prefix, back);
        if (Arrays.equals(candidate.events(), Arrays.copyOf(events, length)))
          return new Binding(slot, 255, candidate);
      }
    throw protect;
  }

  void inspect(Controller c) throws IOException {
    prior[0] = read(c, back);
    prior[1] = read(c, home);
  }

  boolean unchanged() {
    return wanted[0].same(prior[0]) && wanted[1].same(prior[1]);
  }

  String summary() {
    StringBuilder s = new StringBuilder();
    for (int i = 0; i < 2; i++) {
      s.append(name(wanted[i].slot))
          .append(i == 0 ? " 返回上一级" : " 回到桌面")
          .append("　")
          .append(prior[i].label());
      if (wanted[i].same(prior[i])) s.append("（不变）");
      else s.append("  改为  ").append(wanted[i].label());
      if (i == 0) s.append("\n");
    }
    return s.toString();
  }

  static void replace(Controller c, Binding before, Binding after) throws IOException {
    if (before.same(after)) return;
    int slot = before.slot;
    if (before.code == 255) PadMacro.clear(c, slot);
    else if (before.code != 0) c.apply(SLOTS[slot - 1], new int[] {before.code}, new int[] {0});
    if (after.code == 255) after.macro.write(c);
    else if (after.code != 0) c.apply(SLOTS[slot - 1], new int[] {0}, new int[] {after.code});
  }

  void apply(Controller c) throws IOException {
    for (Binding old : prior)
      if (old == null || !old.same(read(c, old.slot))) throw new IOException("背键配置已变化，未写入，请重新核对");
    int i = 0;
    try {
      for (; i < 2; i++)
        if (!prior[i].same(wanted[i])) {
          if (!prior[i].same(read(c, prior[i].slot))) throw new IOException("背键配置已变化");
          replace(c, prior[i], wanted[i]);
        }
    } catch (LongMacro unsafe) {
      throw unsafe;
    } catch (IOException fail) {
      boolean restored = true;
      for (int j = i; j >= 0; j--) {
        if (prior[j].same(wanted[j])) continue;
        try {
          Binding now = read(c, prior[j].slot);
          if (now.same(prior[j])) continue;
          if (now.code != 0 && !now.same(wanted[j])) {
            restored = false;
            continue;
          }
          replace(c, now, prior[j]);
        } catch (LongMacro unsafe) {
          throw unsafe;
        } catch (IOException other) {
          restored = false;
        }
      }
      throw new IOException(
          (restored ? "写入未完成，已核对原映射。" : "部分设置可能已改变，请重新读取核对。") + fail.getMessage(), fail);
    }
  }
}
