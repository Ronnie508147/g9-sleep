package app.local.g9sleep;

import static app.local.g9sleep.Controller.Item.*;

import app.local.g9sleep.Controller.Item;
import java.io.*;
import java.util.*;

/** All twelve settings understood by the editor. No macros or system secrets. */
final class PadBackup {
  static String encode(Map<Item, int[]> values) throws IOException {
    StringBuilder b = new StringBuilder("g9-v1");
    for (Item k : Item.values()) {
      int[] v = values.get(k);
      if (!Controller.valid(k, v)) throw new IOException("请先完整读取 12 项配置");
      b.append("|").append(k.name());
      for (int n : v) b.append(",").append(n);
    }
    return b.toString();
  }

  static Map<Item, int[]> decode(String data) throws IOException {
    Map<Item, int[]> result = new EnumMap<>(Item.class);
    try {
      if (data == null || data.length() > 1024) throw new IllegalArgumentException();
      String[] rows = data.split("[|]", -1);
      if (!"g9-v1".equals(rows[0]) || rows.length != Item.values().length + 1)
        throw new IllegalArgumentException();
      for (int i = 1; i < rows.length; i++) {
        String[] parts = rows[i].split(",", -1);
        Item key = Item.valueOf(parts[0]);
        int[] v = new int[parts.length - 1];
        for (int j = 0; j < v.length; j++) v[j] = Integer.parseInt(parts[j + 1]);
        if (!Controller.valid(key, v) || result.put(key, v) != null)
          throw new IllegalArgumentException();
      }
    } catch (RuntimeException e) {
      throw new IOException("备份损坏，已取消恢复");
    }
    return result;
  }

  static List<Item> changes(Map<Item, int[]> now, Map<Item, int[]> to) throws IOException {
    encode(now);
    encode(to);
    List<Item> result = new ArrayList<>();
    for (Item k : Item.values()) {
      if (Arrays.equals(now.get(k), to.get(k))) continue;
      if (k == HOME && to.get(k)[2] <= 1) throw new IOException("备份中 Home 的 0% 和 1% 无法区分，请单独调整");
      if (k.strip() && to.get(LEFT)[3] != to.get(RIGHT)[3])
        throw new IOException("左右灯效可能联动，不能安全地批量还原不同灯效");
      result.add(k);
    }
    return result;
  }

  static void restore(
      Controller pad, Map<Item, int[]> before, Map<Item, int[]> to, Runnable markManual)
      throws Exception {
    List<Item> keys = changes(before, to);
    for (Item k : Item.values())
      if (!Arrays.equals(before.get(k), pad.read(k)))
        throw new IOException(k.title + " 已变化，请刷新后重试");
    for (Item k : keys) {
      int[] expected = before.get(k);
      // Some firmware applies the left effect to both sides, retaining their separate colors.
      if (k == RIGHT && keys.contains(LEFT)) {
        int[] live = pad.read(RIGHT);
        int[] linked = expected.clone();
        linked[3] = to.get(LEFT)[3];
        if (Arrays.equals(live, linked)) expected = linked;
      }
      if (k == HOME) markManual.run();
      pad.apply(k, expected, to.get(k));
    }
    for (Item k : Item.values())
      if (!Controller.matches(k, to.get(k), pad.read(k)))
        throw new IOException(k.title + " 回读有差异，请核对实际配置");
  }
}
