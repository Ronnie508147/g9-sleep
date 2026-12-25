package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;

final class MacroPanel {
  private final Main a;
  private final SettingsPanel panel;
  private final Item item;
  private final int slot;
  private final Integer assignment;
  private final SharedPreferences prefs;
  private final ArrayList<PadMacro.Step> steps = new ArrayList<>();
  private TextView sequence;
  private AlertDialog editor;

  MacroPanel(Main a, SettingsPanel panel, Item item, Integer assignment) {
    this.a = a;
    this.panel = panel;
    this.item = item;
    this.assignment = assignment;
    slot = item.index();
    prefs = PadNavigation.preferences(a);
  }

  private void note(String s) {
    Toast.makeText(a, s, Toast.LENGTH_LONG).show();
  }

  private boolean enabled() {
    return slot <= 2 && (prefs.getInt(MacroSignal.PREF, 0) & slot) != 0;
  }

  private String target() {
    return slot == 1 ? "回到桌面" : "返回上一级";
  }

  void attach(LinearLayout parent) {
    Button b =
        a.btn(
            a.box(parent, true),
            item.title + " 背键宏" + (enabled() ? " · " + target() : ""),
            v -> open());
    a.fill(b, a.chip, a.green);
    if (slot <= 2)
      a.txt(parent, "可设置单按 " + item.title + " " + target() + "，或编排自定义动作。", 13, a.muted, false, 6);
  }

  private void open() {
    if (a.busy || panel.dirty()) {
      note("请先应用或撤销当前预览");
      return;
    }
    if (assignment != null && assignment != 0 && !enabled()) {
      note("请先将 " + item.title + " 设为未分配并应用。不会覆盖当前映射。");
      return;
    }
    ArrayList<String> choices = new ArrayList<>();
    ArrayList<Runnable> actions = new ArrayList<>();
    if (assignment != null && assignment == 0) {
      if (slot <= 2) {
        choices.add("单按 " + item.title + " " + target() + " · 实验");
        actions.add(() -> confirm(PadMacro.preset(slot, PadNavigation.prefix(prefs)), true));
      }
      choices.add("新建自定义宏");
      actions.add(this::edit);
    }
    if (assignment == null) {
      choices.add("清除手柄中的宏");
      actions.add(() -> confirm(null, false));
    }
    if (enabled()) {
      choices.add("仅停止本机识别 · 保留手柄宏");
      actions.add(
          () ->
              new AlertDialog.Builder(a)
                  .setTitle("停止识别？")
                  .setMessage("手柄宏仍会输出标志键，可能误回桌面。建议优先清除手柄宏。")
                  .setNegativeButton("取消", null)
                  .setPositiveButton(
                      "停止识别",
                      (d, w) -> {
                        update(false);
                        panel.draw();
                      })
                  .show());
    }
    new AlertDialog.Builder(a)
        .setTitle(item.title + " 背键宏")
        .setItems(choices.toArray(new String[0]), (d, i) -> actions.get(i).run())
        .setNegativeButton("取消", null)
        .show();
  }

  private EditText number(LinearLayout p, String label, int value) {
    LinearLayout row = a.box(p, true);
    row.setGravity(Gravity.CENTER_VERTICAL);
    a.weight(a.txt(row, label, 14, a.muted, false, 0));
    EditText n = new EditText(a);
    n.setTextColor(a.white);
    n.setInputType(InputType.TYPE_CLASS_NUMBER);
    n.setSingleLine();
    n.setSelectAllOnFocus(true);
    n.setText(String.format(Locale.ROOT, "%d", value));
    n.setContentDescription(label);
    row.addView(n, new LinearLayout.LayoutParams(a.dp(105), a.dp(50)));
    return n;
  }

  private int read(EditText n, int min) {
    int value;
    try {
      value = Integer.parseInt(n.getText().toString());
    } catch (NumberFormatException e) {
      value = -1;
    }
    if (value < min || value > 4095)
      throw new IllegalArgumentException("请输入 " + min + " 至 4095 毫秒");
    return value;
  }

  private void showSteps() {
    StringBuilder s = new StringBuilder("动作 ").append(steps.size()).append(" / 11");
    for (PadMacro.Step step : steps)
      s.append("\n")
          .append(NAMES[indexOf(KEYS, step.key)])
          .append("　等待 ")
          .append(step.waitMs)
          .append(" ms　按住 ")
          .append(step.hold)
          .append(" ms");
    sequence.setText(s);
  }

  private void edit() {
    steps.clear();
    ScrollView scroll = new ScrollView(a);
    LinearLayout p = a.box(null, false);
    p.setPadding(a.dp(22), a.dp(12), a.dp(22), a.dp(16));
    p.setBackgroundColor(a.bg);
    scroll.addView(p);
    a.txt(p, "按顺序执行，不能同时按下。首个动作立即开始，后续间隔从上一键松开算起。", 14, a.muted, false, 0);
    Button key = a.btn(a.box(p, true), "选择按键 · A", null);
    ArrayList<String> names = new ArrayList<>();
    ArrayList<Integer> codes = new ArrayList<>();
    for (int i = 1; i < KEYS.length; i++)
      if (KEYS[i] != 194) {
        names.add(NAMES[i]);
        codes.add(KEYS[i]);
      }
    int[] selected = {0};
    key.setOnClickListener(
        v ->
            new AlertDialog.Builder(a)
                .setTitle("选择按键")
                .setItems(
                    names.toArray(new String[0]),
                    (d, i) -> {
                      selected[0] = i;
                      key.setText(a.getString(R.string.macro_key, names.get(i)));
                    })
                .show());
    EditText duration = number(p, "按住时长（毫秒）", 100), gap = number(p, "动作前间隔（毫秒）", 0);
    gap.setEnabled(false);
    LinearLayout row = a.box(p, true);
    a.btn(
        row,
        "添加动作",
        v -> {
          try {
            if (steps.size() >= PadMacro.MAX) {
              note("最多 11 个动作");
              return;
            }
            steps.add(
                new PadMacro.Step(
                    codes.get(selected[0]), steps.isEmpty() ? 0 : read(gap, 0), read(duration, 1)));
            gap.setEnabled(true);
            showSteps();
          } catch (IllegalArgumentException e) {
            note(e.getMessage());
          }
        });
    a.btn(
        row,
        "撤销末步",
        v -> {
          if (!steps.isEmpty()) steps.remove(steps.size() - 1);
          gap.setEnabled(!steps.isEmpty());
          showSteps();
        });
    sequence = a.txt(p, "", 14, a.green, true, 10);
    showSteps();
    CheckBox hold = new CheckBox(a), loop = new CheckBox(a);
    hold.setText("仅按住时执行");
    loop.setText("循环执行");
    for (CheckBox check : new CheckBox[] {hold, loop}) {
      check.setTextColor(a.white);
      p.addView(check);
    }
    EditText pause = number(p, "循环间隔参数（毫秒）", 500);
    pause.setEnabled(false);
    loop.setOnCheckedChangeListener((v, on) -> pause.setEnabled(on));
    a.txt(p, "默认按一次执行一次。单击循环时再按一次停止。实际循环间隔可能短于设置。", 13, a.muted, false, 6);
    editor =
        new AlertDialog.Builder(a)
            .setTitle(item.title + " · 自定义宏")
            .setView(scroll)
            .setNegativeButton("取消", null)
            .setPositiveButton("下一步", null)
            .show();
    editor
        .getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                if (steps.isEmpty()) {
                  note("请先添加动作");
                  return;
                }
                confirm(
                    new PadMacro(
                        slot,
                        hold.isChecked(),
                        loop.isChecked(),
                        loop.isChecked() ? read(pause, 50) : 0,
                        steps),
                    false);
              } catch (IllegalArgumentException e) {
                note(e.getMessage());
              }
            });
  }

  private boolean ready() {
    return PadNavigation.connected() && PadNavigation.authorized(a) && !PadNavigation.oldEnabled(a);
  }

  private void confirm(PadMacro macro, boolean preset) {
    if (preset
        && (!prefs.getBoolean(NavigationKeys.SEQUENTIAL, true)
            || (PadNavigation.chords(prefs)
                    & (slot == 1 ? NavigationKeys.HOME_CHORD : NavigationKeys.BACK_CHORD))
                == 0)) {
      note("请在「返回与桌面」开启对应组合键和连续按键识别");
      return;
    }
    if (preset && !ready()) {
      note("请先在「返回与桌面」确认按键服务已连接");
      return;
    }
    String msg =
        macro == null
            ? "永久清除 " + item.title + " 的宏和宏参数，恢复为未分配。普通备份不含宏，删除后无法撤销。"
            : preset
                ? "单按 "
                    + item.title
                    + " "
                    + target()
                    + "。依次发送 "
                    + PadNavigation.prefix(prefs).label
                    + " 和 "
                    + (slot == 1 ? "L3" : "R3")
                    + "，每次按住 100 毫秒。仅适用于安卓模式。前置键仍会传给游戏，按键服务中断时两个按键都可能传给游戏。"
                : sequence.getText()
                    + "\n"
                    + (macro.hold ? "按住执行" : "单击执行")
                    + (macro.loop ? " · 循环，间隔参数 " + macro.pause + " ms" : " · 不循环");
    new AlertDialog.Builder(a)
        .setTitle(macro == null ? "清除 " + item.title + " 宏？" : "写入 " + item.title + " 背键宏？")
        .setMessage(msg + "\n\n仅操作当前背键。请保持亮屏和连接，宏保存在手柄中。")
        .setNegativeButton("取消", null)
        .setPositiveButton(macro == null ? "确认清除" : "确认写入", (d, w) -> run(macro, preset))
        .show();
  }

  private void update(boolean on) {
    if (slot > 2) return;
    int prior = prefs.getInt(MacroSignal.PREF, 0);
    prefs.edit().putInt(MacroSignal.PREF, on ? prior | slot : prior & ~slot).apply();
  }

  private void run(PadMacro macro, boolean preset) {
    if (a.busy
        || !a.active
        || !panel.connected()
        || panel != a.deck.panel
        || panel.dirty()
        || BuildConfig.READ_ONLY) {
      note("请刷新按键映射后重试");
      return;
    }
    if (preset && !ready()) {
      note("按键服务尚未连接");
      return;
    }
    if (preset && macro.steps.get(0).key != PadNavigation.prefix(prefs).hid) {
      note("前置键已变化，请重新选择预设");
      return;
    }
    if (editor != null) editor.dismiss();
    a.busy = true;
    a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    a.worker.execute(
        () -> {
          String message;
          boolean success = false;
          try {
            Lamp lamp = new Lamp();
            lamp.connected(
                a.usb,
                panel.device,
                () -> {
                  Controller c = lamp.controller(() -> a.active && panel.connected());
                  if (macro == null) PadMacro.clear(c, slot);
                  else macro.write(c);
                  return null;
                });
            success = true;
            message =
                item.title + (macro == null ? " 已恢复未分配" : preset ? " 预设已核对，请在助手内试按" : " 宏已写入并核对");
          } catch (Exception e) {
            message = "未完成核对 · " + e.getMessage() + "。请刷新确认实际状态，避免重复写入。";
          }
          final boolean ok = success;
          final String result = message;
          a.h.post(
              () -> {
                a.busy = false;
                if (ok) update(false);
                if (a.isDestroyed()) return;
                a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (a.active && panel == a.deck.panel && a.deck.editing())
                  panel.transfer(null, null);
                if (ok) note(result);
                else if (a.active)
                  new AlertDialog.Builder(a)
                      .setTitle("背键宏")
                      .setMessage(result)
                      .setPositiveButton("知道了", null)
                      .show();
              });
        });
  }
}
