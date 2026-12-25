package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;

import java.io.IOException;
import java.util.*;

/**
 * One 0x53 packet only. Existing macros are inspected separately before replacing a navigation
 * pair.
 */
final class PadMacro {
  static final int MAX = 11, CMD = 0x53;

  static final class Step {
    final int key, waitMs, hold;

    Step(int key, int waitMs, int hold) {
      if (indexOf(KEYS, key) <= 0 || waitMs < 0 || waitMs > 4095 || hold < 1 || hold > 4095)
        throw new IllegalArgumentException("按键或时长超出范围");
      this.key = key;
      this.waitMs = waitMs;
      this.hold = hold;
    }
  }

  final int slot;
  final boolean hold, loop;
  final int pause;
  final List<Step> steps;

  PadMacro(int slot, boolean hold, boolean loop, int pause, List<Step> steps) {
    if (slot < 1
        || slot > 4
        || steps.isEmpty()
        || steps.size() > MAX
        || steps.get(0).waitMs != 0
        || pause < 0
        || pause > 4095) throw new IllegalArgumentException("请检查宏参数");
    this.slot = slot;
    this.hold = hold;
    this.loop = loop;
    this.pause = pause;
    this.steps = new ArrayList<>(steps);
  }

  static PadMacro preset(int slot) {
    return preset(slot, NavigationKeys.Prefix.LB);
  }

  static PadMacro preset(int slot, NavigationKeys.Prefix prefix) {
    if (slot != 1 && slot != 2) throw new IllegalArgumentException();
    return navigation(slot, prefix, slot == 2);
  }

  static PadMacro navigation(int slot, NavigationKeys.Prefix prefix, boolean back) {
    return new PadMacro(
        slot,
        false,
        false,
        0,
        Arrays.asList(new Step(prefix.hid, 0, 100), new Step(back ? 0xc1 : 0xc0, 0, 100)));
  }

  byte[] settings() {
    return frame(CMD, 253, 11, slot, 1, hold ? 1 : 0, loop ? 1 : 0, pause >> 8, pause & 255, 0);
  }

  byte[] events() {
    int[] f = new int[4 + 5 * steps.size()];
    f[0] = CMD;
    f[2] = f.length + 1;
    f[3] = slot;
    int i = 4;
    for (Step s : steps) {
      f[i++] = s.waitMs >> 8;
      f[i++] = s.waitMs & 255;
      f[i++] = s.key;
      f[i++] = s.hold >> 8;
      f[i++] = s.hold & 255;
    }
    return frame(f);
  }

  static int mappingOf(Controller c, int n) throws IOException {
    if (n < 1 || n > 4) throw new IOException("背键编号错误");
    byte[] p = c.exchange(frame(31, 0, n, 0, 0), false, b -> mapping(b, n));
    if (p[3] == -1 && p[4] == -1) return 255;
    if (p[4] != 0 || indexOf(KEYS, u(p[3])) < 0) throw new IOException("未知映射，未修改");
    return u(p[3]);
  }

  static void clear(Controller c, int n) throws IOException {
    if (mappingOf(c, n) != 255) throw new IOException("当前没有可清除的宏，未修改");
    c.exchange(frame(CMD, 252, 5, n), true, p -> has(p, 6, CMD, 252, 6, n, 0));
    if (mappingOf(c, n) != 0) throw new IOException("未能确认背键已清空");
  }

  void write(Controller c) throws IOException {
    if (mappingOf(c, slot) != 0) throw new IOException("只允许写入未分配的背键，请先核对当前设置");
    c.exchange(settings(), true, p -> has(p, 7, CMD, 253, 7, slot, 1, 0));
    byte[] data = events();
    c.exchange(data, true, p -> has(p, 6, CMD, 0, 6, slot, 0));
    if (mappingOf(c, slot) != 255) throw new IOException("手柄未回报宏标志，请刷新后核对");
    c.exchange(
        frame(CMD, 253, 6, slot, 0),
        false,
        p ->
            has(p, 11, CMD, 253, 11, slot, 0, hold ? 1 : 0, loop ? 1 : 0, pause >> 8, pause & 255));
    c.exchange(
        frame(CMD, 254, 6, slot, 0),
        false,
        p -> p.length >= data.length && Arrays.equals(data, Arrays.copyOf(p, data.length)));
  }
}
