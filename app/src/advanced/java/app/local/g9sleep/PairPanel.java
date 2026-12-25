package app.local.g9sleep;

import static app.local.g9sleep.PadNavigation.*;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.hardware.usb.UsbDevice;
import android.view.WindowManager;
import android.widget.*;

final class PairPanel {
  private static final String BACK = "pairBack", HOME = "pairHome";
  private final Main a;
  private final SharedPreferences prefs;
  private final Button[][] buttons = new Button[2][4];
  private final int[] selected;
  private final TextView preview;
  private final Switch sequence;
  private static volatile int blocked = -1;
  private boolean working;

  PairPanel(Main activity, LinearLayout parent, Switch sequence) {
    a = activity;
    this.sequence = sequence;
    prefs = preferences(a);
    int back = prefs.getInt(BACK, 2), home = prefs.getInt(HOME, 1);
    selected = BackPair.valid(back, home) ? new int[] {back, home} : new int[] {2, 1};
    for (int i = 0; i < 2; i++) {
      final int row = i;
      LinearLayout line = a.box(parent, true);
      line.setGravity(android.view.Gravity.CENTER_VERTICAL);
      a.size(a.txt(line, i == 0 ? "返回" : "桌面", 14, a.white, true, 0), a.dp(52), -2);
      for (int j = 0; j < 4; j++) {
        final int slot = j + 1;
        Button b = a.btn(line, BackPair.name(slot), v -> choose(row, slot));
        b.setContentDescription((i == 0 ? "返回上一级 " : "回到桌面 ") + BackPair.name(slot));
        b.setTextSize(14);
        b.getLayoutParams().height = a.dp(42);
        a.top(b, 5);
        buttons[i][j] = b;
      }
    }
    preview = a.txt(parent, "", 14, a.green, true, 9);
    Button apply = a.btn(a.box(parent, true), "应用到背键", v -> start());
    a.fill(apply, a.mint, a.bg);
    a.top(apply, 8);
    a.txt(parent, "只改选中的两个背键，其他自定义宏受保护。原背键不会自动清空。前置键仍会传给游戏。", 13, a.amber, false, 8);
    refresh();
  }

  private void choose(int row, int slot) {
    if (a.busy || a.pending >= 0) return;
    if (selected[1 - row] == slot) selected[1 - row] = selected[row];
    selected[row] = slot;
    refresh();
  }

  void refresh() {
    if (working) return;
    for (int i = 0; i < 2; i++)
      for (int j = 0; j < 4; j++) {
        Button b = buttons[i][j];
        boolean on = selected[i] == j + 1;
        if (b.isSelected() != on || b.getTag() == null) {
          b.setTag(Boolean.TRUE);
          b.setSelected(on);
          a.fill(b, on ? a.mint : a.chip, on ? a.bg : a.white);
        }
      }
    String k = prefix(prefs).label;
    String s =
        BackPair.name(selected[0])
            + "  "
            + k
            + " → R3        "
            + BackPair.name(selected[1])
            + "  "
            + k
            + " → L3";
    if (!s.contentEquals(preview.getText())) preview.setText(s);
  }

  private boolean ready() {
    return a.active
        && a.deck.page == Deck.SHORTCUTS
        && !a.isFinishing()
        && !a.isDestroyed()
        && !BuildConfig.READ_ONLY;
  }

  private void message(String s) {
    Toast.makeText(a, s, Toast.LENGTH_LONG).show();
  }

  void start() {
    if (!ready() || a.busy || a.pending >= 0) return;
    UsbDevice pad = Lamp.pad(a.usb);
    if (pad == null) {
      message("请连接安卓模式的 G9");
      return;
    }
    if (!a.usb.hasPermission(pad)) {
      a.requestLamp(LightActivity.PAIR_PERMISSION);
      return;
    }
    run(pad, new BackPair(selected[0], selected[1], prefix(prefs)), false);
  }

  private void run(UsbDevice pad, BackPair plan, boolean write) {
    if (!ready() || a.busy || a.pending >= 0) return;
    if (!authorized(a) || !connected() || oldEnabled(a)) {
      message("请先连接按键服务");
      return;
    }
    if (a.deck.panel != null && a.deck.panel.dirty()) {
      message("请先应用或撤销按键映射页的预览");
      return;
    }
    if (pad.getDeviceId() == blocked) {
      message("为保护长宏，请重新插拔手柄");
      return;
    }
    if (!pad.equals(Lamp.pad(a.usb)) || !a.usb.hasPermission(pad) || plan.prefix != prefix(prefs)) {
      message("连接或前置键已变化，请重新核对");
      return;
    }
    working = true;
    a.busy = true;
    a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    preview.setText(write ? "正在写入并核对…" : "正在核对两个背键…");
    a.worker.execute(
        () -> {
          String error = null;
          try {
            Lamp lamp = new Lamp();
            lamp.connected(
                a.usb,
                pad,
                () -> {
                  Controller c = lamp.controller(() -> a.active && pad.equals(Lamp.pad(a.usb)));
                  if (write) plan.apply(c);
                  else plan.inspect(c);
                  return null;
                });
          } catch (BackPair.LongMacro ex) {
            blocked = pad.getDeviceId();
            error = ex.getMessage();
          } catch (Exception ex) {
            error = ex.getMessage() == null ? "无法核对手柄，请重新读取" : ex.getMessage();
          }
          String problem = error;
          a.h.post(
              () -> {
                working = false;
                a.busy = false;
                if (write) a.deck.panel = null;
                if (a.isDestroyed()) return;
                a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                refresh();
                if (problem != null) {
                  if (ready())
                    new AlertDialog.Builder(a)
                        .setTitle("未完成背键应用")
                        .setMessage(problem)
                        .setPositiveButton("知道了", null)
                        .show();
                  else message(problem);
                  return;
                }
                if (!write && !plan.unchanged()) {
                  if (ready())
                    new AlertDialog.Builder(a)
                        .setTitle("应用到背键？")
                        .setMessage(plan.summary() + "\n\n仅替换上面列出的映射，并开启两项返回快捷键和连续按键识别。其他背键保持不变。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("确认应用", (d, w) -> run(pad, plan, true))
                        .show();
                  return;
                }
                int legacy = prefs.getInt(MacroSignal.PREF, 0);
                if (plan.back <= 2) legacy &= ~plan.back;
                if (plan.home <= 2) legacy &= ~plan.home;
                prefs
                    .edit()
                    .putInt(BACK, plan.back)
                    .putInt(HOME, plan.home)
                    .putInt(NavigationKeys.Prefix.PREF, plan.prefix.key)
                    .putInt(CHORDS, NavigationKeys.BACK_CHORD | NavigationKeys.HOME_CHORD)
                    .putBoolean(NavigationKeys.SEQUENTIAL, true)
                    .putInt(MacroSignal.PREF, legacy)
                    .apply();
                sequence.setChecked(true);
                if (a.navigation != null) a.navigation.refresh();
                message(
                    (write ? "已写入并核对" : "已核对，手柄无需改写")
                        + " · "
                        + BackPair.name(plan.back)
                        + " 返回，"
                        + BackPair.name(plan.home)
                        + " 回桌面");
              });
        });
  }
}
