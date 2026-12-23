package app.local.g9sleep;

import static app.local.g9sleep.Controller.Item.*;

import app.local.g9sleep.Controller.Item;
import java.io.IOException;
import java.util.*;

/** Profiles are named local snapshots, not additional hardware slots. */
final class Profiles {
  static String name(String raw, Set<String> existing, String current) throws IOException {
    String name = raw.trim();
    if (name.isEmpty()
        || name.length() > 24
        || name.codePoints()
            .anyMatch(
                c ->
                    Character.isISOControl(c)
                        || Character.getType(c) == Character.FORMAT
                        || c == 0xfffe
                        || c == 0xffff)) throw new IOException("请输入 1 至 24 个字符的配置名");
    for (String old : existing)
      if (!old.equals(current) && old.equalsIgnoreCase(name))
        throw new IOException("同名配置已存在，请换个名字");
    return name;
  }

  static Map<Item, int[]> load(String data) throws IOException {
    Map<Item, int[]> config = PadBackup.decode(data);
    if (!config.containsKey(GRIPS)) throw new IOException("配置缺少握把震动设置");
    return config;
  }

  static boolean same(Map<Item, int[]> now, Map<Item, int[]> target) {
    for (Item k : Item.values())
      if (!Controller.matches(k, target.get(k), now.get(k))) return false;
    return true;
  }

  // The controller reports 1 for both an unlit and a dim Home LED.
  static boolean ambiguousHome(Map<Item, int[]> target) {
    return target.get(HOME)[2] <= 1;
  }

  static Map<Item, int[]> plan(Map<Item, int[]> now, Map<Item, int[]> saved) throws IOException {
    PadBackup.encode(now, true);
    PadBackup.encode(saved, true);
    Map<Item, int[]> dest = new EnumMap<>(Item.class);
    for (Item k : Item.values()) {
      int[] value = saved.get(k);
      if ((k == HOME && ambiguousHome(saved)) || Controller.matches(k, value, now.get(k)))
        value = now.get(k);
      dest.put(k, value.clone());
    }
    return dest;
  }
}
