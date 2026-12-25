package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;
import static app.local.g9sleep.Controller.Item.*;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.usb.UsbDevice;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;

final class SettingsPanel {
  private static final Item[][] GROUPS = {
    {}, {LEFT, HOME, RIGHT}, {LS, RS, LT, RT}, {L4, R4, L5, R5, LAYOUT}
  };
  private final Item[] selected = {null, HOME, LS, L4};
  private final LightActivity a;
  private final Deck deck;
  final UsbDevice device;
  private final Map<Item, int[]> values = new EnumMap<>(Item.class),
      original = new EnumMap<>(Item.class),
      drafts = new EnumMap<>(Item.class);
  private final Set<Item> macros = EnumSet.noneOf(Item.class);
  private final Map<Item, String> errors = new EnumMap<>(Item.class);
  private final Map<Item, TextView> labels = new EnumMap<>(Item.class);
  private final Map<Item, View> dots = new EnumMap<>(Item.class);
  private static final String[] EFFECT_NAMES = {"常亮", "呼吸", "彩虹", "关闭"};
  private NightScene scene;
  private ResponsePlot graph;
  private String notice = "";

  private int dp(int x) {
    return a.dp(x);
  }

  SettingsPanel(LightActivity a, UsbDevice d) {
    this.a = a;
    device = d;
    deck = a.deck;
  }

  void selectTrigger() {
    selected[2] = LT;
  }

  boolean connected() {
    UsbDevice d = Lamp.pad(a.usb);
    return device.equals(d) && device.getDeviceId() == d.getDeviceId() && a.usb.hasPermission(d);
  }

  boolean dirty() {
    for (Item key : drafts.keySet())
      if (!Arrays.equals(values.get(key), drafts.get(key))) return true;
    return false;
  }

  private void home(int[] value) throws IOException {
    int color = (value[0] << 16) | (value[1] << 8) | value[2];
    SharedPreferences prefs = a.getSharedPreferences("home", 0);
    if (!prefs.contains("backup") && !prefs.edit().putInt("backup", color).commit())
      throw new IOException("未能备份 Home 灯");
    int shown = Lamp.display(0, color, color, prefs.getInt("last", -1));
    prefs.edit().putInt("raw", color).putInt("last", shown).apply();
  }

  void backups() {
    if (a.busy || !connected() || BuildConfig.READ_ONLY) return;
    if (dirty()) {
      Toast.makeText(a, "请先应用或撤销未保存的预览", Toast.LENGTH_LONG).show();
      return;
    }
    SharedPreferences prefs = a.getSharedPreferences("controllerBackup", 0);
    String data = prefs.getString("data", null);
    String date =
        data == null
            ? "还没有本地备份"
            : "本地备份　"
                + android.text.format.DateFormat.format(
                    "yyyy-MM-dd HH:mm", prefs.getLong("time", 0));
    android.app.AlertDialog.Builder menu =
        new android.app.AlertDialog.Builder(a)
            .setTitle("手柄配置备份")
            .setMessage(
                date
                    + "\n\n"
                    + "保存灯光、摇杆、扳机、背键与布局共 12 项，仅存本机。不包含宏、休眠设置或无线配对。\n\n"
                    + "备份前会重新读取手柄，不会改动首页的 Home 原值备份。")
            .setNegativeButton("取消", null)
            .setPositiveButton(
                data == null ? "备份当前配置" : "更新备份",
                (d, w) -> {
                  if (data == null) batch(null);
                  else
                    new android.app.AlertDialog.Builder(a)
                        .setTitle("替换已保存的备份？")
                        .setMessage("读取完整配置后将替换旧备份。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("替换", (x, y) -> batch(null))
                        .show();
                });
    if (data != null)
      menu.setNeutralButton(
          "对比并恢复",
          (d, w) -> {
            try {
              Map<Item, int[]> dest = PadBackup.decode(data);
              java.util.List<Item> changes = PadBackup.changes(values, dest);
              if (changes.isEmpty()) {
                Toast.makeText(a, "上次读取的 12 项配置与备份一致", Toast.LENGTH_LONG).show();
                return;
              }
              StringBuilder msg = new StringBuilder();
              for (Item key : changes) {
                msg.append(key.title)
                    .append("　")
                    .append(detail(key, values.get(key)))
                    .append(" → ")
                    .append(detail(key, dest.get(key)))
                    .append("\n");
              }
              new android.app.AlertDialog.Builder(a)
                  .setTitle("恢复 " + changes.size() + " 项设置？")
                  .setMessage(msg + "\n请确认连接的是备份时的手柄。设置分步保存，保持亮屏，勿拔线。中断时可能部分生效。灯效可能联动，颜色会取整。")
                  .setNegativeButton("取消", null)
                  .setPositiveButton("确认恢复", (x, y) -> batch(dest))
                  .show();
            } catch (IOException ex) {
              Toast.makeText(a, ex.getMessage(), Toast.LENGTH_LONG).show();
            }
          });
    menu.show();
  }

  String detail(Item key, int[] v) {
    String label = summary(key, v);
    if (key.strip() && v[3] == 255) return label;
    if (key == HOME || (key.strip() && v[3] != 4))
      label += "  H " + Math.round(v[0] * 360f / 255) + "°  S " + v[1] + "%";
    if (key.strip() && (v[3] == 4 || v[3] == 2))
      label += "  速度 " + Math.round(v[4] * 100f / 255) + "%";
    return label;
  }

  private void batch(Map<Item, int[]> dest) {
    batch(dest, null);
  }

  void batch(Map<Item, int[]> dest, String name) {
    if (BuildConfig.READ_ONLY || a.busy || !connected() || deck.panel != this || !deck.editing())
      return;
    deck.clearVibration();
    boolean profile = name != null;
    String operation = dest == null ? (profile ? "保存配置" : "备份") : (profile ? "切换配置" : "恢复");
    a.busy = true;
    deck.body.removeAllViews();
    a.txt(deck.body, "正在" + operation + "，请保持连接…", 16, a.green, true, 14);
    a.worker.execute(
        () -> {
          String result;
          try {
            Lamp lamp = new Lamp();
            lamp.connected(
                a.usb,
                device,
                () -> {
                  Controller c = lamp.controller(() -> a.active && connected());
                  if (dest == null) {
                    Map<Item, int[]> all = new EnumMap<>(Item.class);
                    for (Item k : PadBackup.keys(profile)) all.put(k, c.read(k));
                    if (profile) {
                      if (!a.getSharedPreferences("padProfiles", 0)
                          .edit()
                          .putString(name, PadBackup.encode(all, true))
                          .commit()) throw new IOException("配置保存失败");
                    } else if (!a.getSharedPreferences("controllerBackup", 0)
                        .edit()
                        .putString("data", PadBackup.encode(all))
                        .putLong("time", System.currentTimeMillis())
                        .commit()) throw new IOException("备份保存失败");
                  } else PadBackup.restore(c, values, dest, () -> Lamp.manualChange(a));
                  return null;
                });
            result =
                profile
                    ? (dest == null ? "已保存「" : "已切换并核对「") + name + "」"
                    : dest == null ? "已保存 12 项配置" : "已恢复并核对 12 项配置";
          } catch (Exception e) {
            result = operation + (dest == null ? "失败 · " : "未完成，可能部分生效 · ") + e.getMessage();
          }
          final String message = result;
          a.h.post(
              () -> {
                a.busy = false;
                if (a.isDestroyed()) return;
                Toast.makeText(a, message, Toast.LENGTH_LONG).show();
                if (deck.panel == this && deck.editing()) transfer(null, null);
              });
        });
  }

  void transfer(Item item, int[] target) {
    boolean overview = deck.page == 0 && item == null && !a.advanced();
    if (a.busy || (!overview && !deck.editing()) || deck.panel != this) return;
    deck.clearVibration();
    a.busy = true;
    if (overview) a.light.setText("正在读取手柄配置…");
    deck.body.removeAllViews();
    a.txt(
        deck.body,
        item == null ? "正在读取手柄配置…" : "正在核对并保存 " + item.title + "…",
        16,
        a.green,
        true,
        16);
    a.worker.execute(
        () -> {
          String message;
          boolean ok;
          try {
            Lamp lamp = new Lamp();
            lamp.connected(
                a.usb,
                device,
                () -> {
                  Controller pad = lamp.controller(() -> a.active && connected());
                  if (item != null) {
                    if (BuildConfig.READ_ONLY) throw new IOException("只读测试版");
                    Item other = item == LEFT ? RIGHT : LEFT;
                    if (item.strip() && !Arrays.equals(pad.read(other), values.get(other)))
                      throw new IOException("另一侧灯带配置已变化，请刷新");
                    if (item == HOME) Lamp.manualChange(a);
                    int[] actual = pad.apply(item, values.get(item), target);
                    if (item == HOME) home(actual);
                    values.put(item, actual);
                    drafts.remove(item);
                    if (item.strip()) {
                      int[] partner = pad.read(other);
                      int[] old = values.put(other, partner);
                      if (!Arrays.equals(old, partner) && Arrays.equals(drafts.get(other), old))
                        drafts.remove(other);
                    }
                  } else {
                    values.clear();
                    errors.clear();
                    macros.clear();
                    drafts.clear();
                    for (Item key : Item.values()) {
                      if (!connected() || !a.active) throw new IOException("请确认手柄连接并保持前台");
                      try {
                        int[] v = pad.read(key);
                        if (key == HOME) home(v);
                        values.put(key, v);
                        original.putIfAbsent(key, v.clone());
                      } catch (IOException e) {
                        if (e instanceof MacroPresent) macros.add(key);
                        errors.put(key, e.getMessage());
                      }
                    }
                  }
                  return null;
                });
            message = item == null ? "" : item.title + " 已保存并核对" + (item.strip() ? "，已刷新两侧灯效" : "");
            ok = true;
          } catch (Exception e) {
            values.clear();
            drafts.clear();
            message = (item == null ? "读取中断" : "请核对当前配置，改动可能部分生效") + " · " + e.getMessage();
            ok = false;
          }
          final String msg = message;
          final boolean success = ok;
          a.h.post(
              () -> {
                a.busy = false;
                if (a.isDestroyed()) return;
                a.syncLevel();
                a.backup();
                if (item == HOME || item == null) {
                  int[] h = values.get(HOME);
                  if (h != null)
                    a.light.setText(
                        a.getString(
                            R.string.read_label, Lamp.label((h[0] << 16) | (h[1] << 8) | h[2])));
                }
                if (deck.panel != this) return;
                deck.snapshot(success ? values : null);
                if (overview) {
                  deck.panel = null;
                  if (!success) a.light.setText(msg);
                  else if (!values.containsKey(HOME)) a.light.setText(errors.get(HOME));
                  return;
                }
                if (!deck.editing()) return;
                if (success) {
                  notice = msg;
                  draw();
                } else {
                  deck.panel = null;
                  deck.unavailable(msg);
                }
              });
        });
  }

  static String summary(Item item, int[] v) {
    if (item == GRIPS) return "左 " + v[0] + "%  右 " + v[1] + "%";
    if (item.back()) return NAMES[indexOf(KEYS, v[0])];
    if (item == LAYOUT) return v[0] == 16 ? "标准布局" : "AB / XY 互换";
    if (item.zone()) return v[0] + "% – " + v[1] + "%";
    if (item.strip() && v[3] == 255) return "关闭";
    if (item == HOME && v[2] <= 1) return "回报 " + v[2] + "%";
    String effect = item == HOME ? "常亮" : EFFECT_NAMES[indexOf(EFFECTS, v[3])];
    int bright = item.strip() && v[3] == 4 ? (v[5] * 100 + 127) / 255 : v[2];
    return effect + "   ·   " + bright + "%";
  }

  private int[] state(Item item) {
    return drafts.getOrDefault(item, values.get(item));
  }

  static int rgb(int[] v) {
    if (v == null) return 0;
    if (v.length > 3) {
      if (v[3] == 255) return 0;
      if (v[3] == 4) return v[5] > 0 ? 0xffa482ff : 0;
    }
    if (v[2] == 0) return 0;
    return Color.HSVToColor(new float[] {v[0] * 360f / 255f, v[1] / 100f, 0.65f + v[2] * .0035f});
  }

  void draw() {
    if (!deck.editing()) return;
    deck.clearVibration();
    deck.body.removeAllViews();
    labels.clear();
    dots.clear();
    scene = null;
    graph = null;
    boolean profiles = deck.page == Deck.PROFILES;
    Item current = profiles ? GRIPS : selected[deck.page];
    LinearLayout[] cols = deck.columns(deck.body);
    LinearLayout left = cols[0], right = cols[1];
    if (profiles) {
      if (BuildConfig.READ_ONLY) a.txt(left, "只读测试版", 16, a.white, true, 0);
      else new ProfilePanel(this, a, values).show(left);
    } else {
      String title =
          switch (deck.page) {
            case 1 -> "灯区预览";
            case 2 -> "响应曲线";
            default -> "按键分配";
          };
      a.heading(left, Deck.ICONS[deck.page], title);
      if (deck.page == 1) {
        scene = new NightScene(a, false);
        left.addView(scene, new LinearLayout.LayoutParams(-1, dp(148)));
        a.top(scene, 11);
      } else if (deck.page == 2) {
        graph = new ResponsePlot(a);
        left.addView(graph, new LinearLayout.LayoutParams(-1, dp(145)));
        a.top(graph, 8);
      } else a.txt(left, "选择一个背键，或切换 ABXY 布局。", 14, a.muted, false, 5);
      for (Item item : GROUPS[deck.page]) selector(left, item, current == item);
      if (deck.page == 3) {
        Button check = a.btn(a.box(left, true), "打开手柄测试", v -> deck.go(4));
        a.fill(check, a.chip, a.green);
        a.adorn(check, R.drawable.ic_gamepad, a.green, 19);
      }
    }
    int[] v = values.get(current);
    if (current.back() && (v != null || macros.contains(current)))
      a.macroButton(left, this, current, v == null ? null : v[0]);
    if (v == null || current.strip() && (!values.containsKey(LEFT) || !values.containsKey(RIGHT))) {
      a.txt(right, current.title, 19, a.white, true, 0);
      a.txt(right, errors.getOrDefault(current, "未能核对两侧灯带，请重新读取"), 15, a.amber, false, 18);
    } else {
      int[] draft = drafts.computeIfAbsent(current, k -> v.clone());
      new SettingEditor(
              a,
              right,
              current,
              draft,
              v,
              original.get(current),
              this::preview,
              t -> transfer(current, t))
          .show();
    }
    preview();
    String foot =
        profiles
            ? "两侧握把可单独设置。配置保存在本机，不含宏、休眠设置和配对信息。"
            : deck.page == 1
                ? "左右颜色可分开设置，灯效可能联动。预览颜色以实物为准。"
                : deck.page == 2 ? "曲线为响应区间示意。可在手柄测试查看安卓收到的实际输入。" : "映射保存在手柄中。带有宏的背键会受到保护。";
    TextView hint =
        a.txt(
            deck.body,
            notice.isEmpty() ? foot : notice,
            13,
            notice.isEmpty() ? a.muted : a.green,
            false,
            13);
    a.adorn(hint, R.drawable.ic_guide, hint.getCurrentTextColor(), 16);
    deck.content.scrollTo(0, 0);
  }

  private void selector(LinearLayout parent, Item item, boolean on) {
    LinearLayout row = a.box(parent, true);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(12), 0, dp(12), 0);
    row.setMinimumHeight(dp(deck.page == 2 ? 45 : 53));
    a.top(row, parent.getChildCount() == 3 ? 14 : 6);
    GradientDrawable bg = a.shape(on ? 0xff383253 : 0xff232638, 13);
    if (on) bg.setStroke(dp(1), 0xff8572bf);
    row.setBackground(
        new RippleDrawable(android.content.res.ColorStateList.valueOf(0x25ffffff), bg, null));
    if (deck.page == 1) {
      View dot = new View(a);
      dots.put(item, dot);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(13), dp(13));
      lp.rightMargin = dp(10);
      row.addView(dot, lp);
    }
    String name =
        switch (item) {
          case HOME -> "Home 标志灯";
          case LT, RT -> item.title + " 扳机";
          case LAYOUT -> "ABXY 布局";
          default -> item.title;
        };
    TextView label = a.txt(row, name, 15, on ? a.white : a.muted, true, 0);
    a.weight(label);
    TextView value = a.txt(row, "", 14, on ? 0xffd6caff : a.white, true, 0);
    a.size(value, -2, -2);
    value.setCompoundDrawables(
        null, null, a.icon(R.drawable.ic_next, on ? a.mint : a.muted, 15), null);
    value.setCompoundDrawablePadding(dp(6));
    labels.put(item, value);
    row.setSelected(on);
    row.setFocusable(true);
    if (deck.page == 1) row.setTag(PadMenu.LIGHT_ZONE);
    row.setOnClickListener(
        v -> {
          if (!on) {
            selected[deck.page] = item;
            notice = "";
            draw();
          }
        });
  }

  void preview() {
    for (Item key : labels.keySet()) {
      int[] v = state(key);
      String text = v == null ? (macros.contains(key) ? "背键宏" : "不可用") : summary(key, v);
      if (!Arrays.equals(v, values.get(key))) text = "•  " + text;
      labels.get(key).setText(text);
      if (dots.containsKey(key)) {
        int color = rgb(v);
        GradientDrawable d = a.shape(color == 0 ? 0xff141724 : color, 12);
        if (color == 0) d.setStroke(dp(1), 0xff666a84);
        dots.get(key).setBackground(d);
      }
    }
    if (scene != null) scene.colors(rgb(state(LEFT)), rgb(state(RIGHT)), rgb(state(HOME)));
    if (graph != null) graph.set(state(selected[2]));
  }
}
