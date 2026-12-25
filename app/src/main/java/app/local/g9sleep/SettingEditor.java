package app.local.g9sleep;

import static app.local.g9sleep.Controller.*;
import static app.local.g9sleep.Controller.Item.*;

import android.app.AlertDialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Arrays;
import java.util.function.Consumer;

final class SettingEditor {
  private final LightActivity a;
  private final LinearLayout parent;
  private final Item item;
  private final int[] draft, initial, backup;
  private final Runnable preview;
  private final Consumer<int[]> save;
  private LinearLayout fields;
  private Button apply, undo;
  static final Object ACTION = new Object();
  private final java.util.List<LightControl> lights = new java.util.ArrayList<>();
  private TextView hint, subtitle;
  private int group;
  private boolean linked;
  private final java.util.List<Runnable> swatches = new java.util.ArrayList<>();
  private static final int[] HUES = {0, 22, 40, 85, 128, 157, 195, 231, -1};
  private static final String[] COLORS = {"红", "橙", "黄", "绿", "青", "蓝", "紫", "粉", "白"};

  SettingEditor(
      LightActivity a,
      LinearLayout parent,
      Item item,
      int[] draft,
      int[] initial,
      int[] backup,
      Runnable preview,
      Consumer<int[]> save) {
    this.a = a;
    this.parent = parent;
    this.item = item;
    this.draft = draft;
    this.initial = initial;
    this.backup = backup;
    this.preview = preview;
    this.save = save;
    linked = false;
    if (item.back() && draft[0] >= 239) group = draft[0] >= 247 ? 2 : 1;
  }

  private int dp(int n) {
    return a.dp(n);
  }

  void show() {
    LinearLayout title = a.box(parent, true);
    title.setMinimumHeight(dp(40));
    title.setGravity(Gravity.CENTER_VERTICAL);
    String label =
        switch (item) {
          case HOME -> "Home 标志灯";
          case LT, RT -> item.title + " 扳机行程";
          case LS, RS -> item.title + "死区";
          case LAYOUT -> "按键布局";
          default -> item.title + (item.back() ? " 映射" : "");
        };
    a.weight(a.txt(title, label, 20, a.white, true, 0));
    subtitle = a.txt(title, "", 13, a.green, true, 0);
    a.size(subtitle, -2, -2);
    fields = a.box(parent, false);
    if (item == GRIPS && !BuildConfig.READ_ONLY && !BuildConfig.DESIGN_PREVIEW)
      a.deck.vibration = new VibrationTest(a, a.deck.panel.device, parent);
    hint = a.txt(parent, "", 13, a.muted, false, 13);
    parent.addView(new Space(a), new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout actions = a.box(parent, true);
    undo =
        a.btn(
            actions,
            "还原初值",
            v -> {
              System.arraycopy(backup, 0, draft, 0, draft.length);
              render();
            });
    apply = a.btn(actions, "应用设置", v -> confirm(draft.clone()));
    a.fill(apply, a.mint, a.bg);
    if (item == HOME || item.strip()) {
      undo.setTag(ACTION);
      apply.setTag(ACTION);
    }
    render();
  }

  private String describe(int[] v) {
    String text = SettingsPanel.summary(item, v);
    if (item == HOME || (item.strip() && v[3] != 255 && v[3] != 4))
      text += "   H " + v[0] + "   S " + v[1] + "%";
    if (item.strip() && (v[3] == 2 || v[3] == 4)) text += "   速度 " + (v[4] * 100 + 127) / 255 + "%";
    return text;
  }

  private void confirm(int[] v) {
    if (BuildConfig.READ_ONLY || Arrays.equals(v, initial) || !valid(item, v)) return;
    String extra =
        item.zone()
            ? "行程按端点分步写入，请保持连接。"
            : item.strip()
                ? "另一侧灯效可能一起变化，写完会重新读取两侧。"
                : item.back() ? "只修改当前背键，保存后可在手柄测试中核对。" : "请保持亮屏和 USB 连接。";
    new AlertDialog.Builder(a)
        .setTitle("保存到手柄 · " + item.title)
        .setMessage("当前　" + describe(initial) + "\n改为　" + describe(v) + "\n\n" + extra)
        .setNegativeButton("取消", null)
        .setPositiveButton("确认保存", (d, w) -> save.accept(v))
        .show();
  }

  private void refresh() {
    boolean valid = valid(item, draft), changed = !Arrays.equals(initial, draft);
    boolean dark = item.strip() && draft[3] == 255;
    String text =
        item == GRIPS
            ? "LT 测左侧，RT 测右侧，松开即停。单次最长 15 秒。测试使用已应用的档位。"
            : item.zone()
                ? (item == LS || item == RS ? "内圈以内不响应，达到外圈时输出最大。" : "从起点开始响应，到终点时达到满量程。")
                : item.back()
                    ? "指向摇杆方向时，按下背键会输出该方向的满行程。"
                    : item == LAYOUT
                        ? "切换布局会同时交换 A 与 B、X 与 Y。"
                        : item == HOME
                            ? "0% 和 1% 都可能回报 1%。完全熄灯请用概览页的熄灯键。"
                            : dark ? "选择灯效或下方颜色即可预览亮灯效果。" : "调整只影响屏幕预览，确认保存后才会改变灯光。";
    hint.setText(valid ? text : "起点必须小于终点，请调整行程范围。");
    hint.setTextColor(valid ? a.muted : a.amber);
    subtitle.setText(BuildConfig.READ_ONLY ? "只读" : changed ? "预览中" : "当前设置");
    subtitle.setTextColor(changed ? a.amber : a.green);
    boolean ready = valid && changed && !BuildConfig.READ_ONLY;
    apply.setEnabled(ready);
    apply.setAlpha(ready ? 1f : .46f);
    undo.setText(changed ? "撤销预览" : "还原初值");
    undo.setOnClickListener(
        v -> {
          System.arraycopy(changed ? initial : backup, 0, draft, 0, draft.length);
          render();
        });
    undo.setEnabled(changed || !Arrays.equals(backup, draft));
    undo.setAlpha(undo.isEnabled() ? 1f : .5f);
    for (LightControl c : lights)
      if (c.editing()) {
        subtitle.setText("调整中");
        subtitle.setTextColor(a.green);
        hint.setText("左右微调，按住连续调整。A 保留预览，B 取消本次调整。");
        hint.setTextColor(a.green);
      }
    for (Runnable update : swatches) update.run();
    preview.run();
  }

  private Button choice(
      LinearLayout row, String label, boolean active, View.OnClickListener listener) {
    Button b = a.btn(row, label, listener);
    a.top(b, 8);
    b.setTextSize(14);
    b.setSelected(active);
    ((LinearLayout.LayoutParams) b.getLayoutParams()).height = dp(43);
    a.fill(b, active ? 0xff49406b : a.chip, active ? 0xffe4dfff : a.muted);
    return b;
  }

  private void render() {
    fields.removeAllViews();
    swatches.clear();
    lights.clear();
    if (item == GRIPS) vibration();
    else if (item.zone()) zones();
    else if (item.back()) mapping();
    else if (item == LAYOUT) {
      for (int code : new int[] {16, 4}) {
        Button b =
            choice(
                a.box(fields, true),
                code == 16 ? "标准布局    A / B    X / Y" : "交换布局    B / A    Y / X",
                draft[0] == code,
                v -> {
                  draft[0] = code;
                  render();
                });
        ((LinearLayout.LayoutParams) b.getLayoutParams()).height = dp(66);
      }
    } else lights();
    refresh();
  }

  private void vibration() {
    LinearLayout top = a.box(fields, true);
    top.setGravity(Gravity.CENTER_VERTICAL);
    a.weight(a.txt(top, "左右同步", 15, a.muted, false, 0));
    Switch link = new Switch(a);
    link.setContentDescription("左右同步");
    link.setChecked(linked);
    link.setOnCheckedChangeListener((v, on) -> linked = on);
    top.addView(link, new LinearLayout.LayoutParams(-2, dp(42)));
    for (int i = 0; i < 2; i++) {
      int side = i;
      String name = i == 0 ? "左握把" : "右握把";
      LinearLayout title = a.box(fields, true);
      a.top(title, 12);
      a.weight(a.txt(title, name, 16, a.white, true, 0));
      TextView value = a.txt(title, draft[i] + "%", 16, a.green, true, 0);
      a.size(value, -2, -2);
      LinearLayout row = a.box(fields, true);
      for (int level = 0; level <= 100; level += 25) {
        int n = level;
        Button b =
            choice(
                row,
                n == 0 ? "关闭" : n + "%",
                draft[i] == n,
                v -> {
                  draft[side] = n;
                  if (linked) draft[1 - side] = n;
                  render();
                });
        b.setContentDescription(name + " " + n + "%");
        b.setTextSize(13);
        if (n == draft[i]) a.fill(b, a.mint, a.bg);
      }
    }
  }

  private void zones() {
    boolean stick = item == LS || item == RS;
    for (int i = 0; i < 2; i++) {
      final int n = i;
      LinearLayout row = a.box(fields, true);
      row.setGravity(Gravity.CENTER_VERTICAL);
      a.top(row, 15);
      String name = stick ? (i == 0 ? "内圈死区" : "外圈边界") : (i == 0 ? "响应起点" : "满量程终点");
      a.weight(a.txt(row, name, 15, a.white, true, 0));
      TextView value = a.txt(row, "", 22, i == 0 ? a.mint : a.green, true, 0);
      a.size(value, -2, -2);
      LinearLayout line = a.box(fields, true);
      line.setGravity(Gravity.CENTER_VERTICAL);
      Button minus = choice(line, "−", false, null);
      a.size(minus, dp(43), dp(43));
      SeekBar s = track(line, name, i, i, 99 + i, false, value, null);
      Button plus = choice(line, "+", false, null);
      a.size(plus, dp(43), dp(43));
      minus.setOnClickListener(
          v -> {
            draft[n] = Math.max(s.getMin(), draft[n] - 1);
            s.setProgress(draft[n]);
            refresh();
          });
      plus.setOnClickListener(
          v -> {
            draft[n] = Math.min(s.getMax(), draft[n] + 1);
            s.setProgress(draft[n]);
            refresh();
          });
    }
    LinearLayout presets = a.box(fields, true);
    a.top(presets, 12);
    choice(
        presets,
        "默认范围",
        false,
        v -> {
          draft[0] = stick ? 10 : 5;
          draft[1] = stick ? 100 : 95;
          render();
        });
    choice(
        presets,
        "完整行程",
        false,
        v -> {
          draft[0] = 0;
          draft[1] = 100;
          render();
        });
  }

  private void mapping() {
    LinearLayout tabs = a.box(fields, true);
    String[] groups = {"常用按键", "左杆方向", "右杆方向"};
    for (int i = 0; i < 3; i++) {
      final int g = i;
      choice(
          tabs,
          groups[i],
          group == i,
          v -> {
            group = g;
            render();
          });
    }
    a.top(tabs, 2);
    if (group == 0) {
      int[][] rows = {{1, 2, 3, 4}, {5, 6, 7, 8}, {9, 10, 15, 16}, {11, 12, 13, 14}, {0, 17}};
      for (int[] row : rows) {
        LinearLayout line = a.box(fields, true);
        for (int index : row) key(line, index, NAMES[index]);
      }
    } else {
      for (int[] row : new int[][] {{1, 2, 3}, {0, -1, 4}, {7, 6, 5}}) {
        LinearLayout line = a.box(fields, true);
        for (int dir : row) {
          int n = dir < 0 ? 0 : (group == 1 ? 18 : 26) + dir;
          key(line, n, dir < 0 ? "未分配" : NAMES[n].substring(3));
        }
      }
    }
  }

  private void key(LinearLayout line, int index, String name) {
    boolean active = draft[0] == KEYS[index];
    Button b =
        choice(
            line,
            name,
            active,
            v -> {
              draft[0] = KEYS[index];
              render();
            });
    if (active) a.fill(b, a.mint, a.bg);
    b.setContentDescription(NAMES[index]);
  }

  private void lights() {
    if (item.strip()) {
      LinearLayout modes = a.box(fields, true);
      for (int i = 0; i < 4; i++) {
        final int effect = EFFECTS[i];
        choice(
            modes,
            new String[] {"常亮", "呼吸", "彩虹", "关闭"}[i],
            draft[3] == effect,
            v -> {
              draft[3] = effect;
              if (effect != 255 && draft[2] == 0) draft[2] = 50;
              if (effect == 4 && draft[5] == 0) draft[5] = 128;
              render();
            });
      }
    }
    if (item == HOME || draft[3] != 4) {
      a.txt(fields, "快捷颜色", 13, a.muted, true, 14);
      LinearLayout picks = a.box(fields, true);
      a.top(picks, 5);
      for (int i = 0; i < HUES.length; i++) {
        final int hue = HUES[i];
        final int swatchColor =
            hue < 0 ? Color.WHITE : Color.HSVToColor(new float[] {hue * 360f / 255f, .78f, 1f});
        View dot =
            new View(a) {
              final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);

              protected void onDraw(Canvas c) {
                float x = getWidth() / 2f,
                    y = getHeight() / 2f,
                    r = Math.min(Math.min(x, y) - dp(5), dp(13));
                ink.setColor(swatchColor);
                ink.setStyle(Paint.Style.FILL);
                c.drawCircle(x, y, r, ink);
                if (isSelected()) {
                  ink.setStyle(Paint.Style.STROKE);
                  ink.setStrokeWidth(dp(2));
                  c.drawCircle(x, y, r + dp(3), ink);
                }
              }
            };
        dot.setContentDescription(COLORS[i] + "色");
        dot.setFocusable(true);
        dot.setOnClickListener(
            v -> {
              if (hue >= 0) draft[0] = hue;
              draft[1] = hue < 0 ? 0 : 100;
              if (draft[2] <= 1) draft[2] = item == HOME ? 21 : 50;
              if (item.strip() && draft[3] == 255) draft[3] = 1;
              render();
            });
        picks.addView(dot, new LinearLayout.LayoutParams(0, dp(42), 1));
        swatches.add(
            () -> {
              dot.setSelected(
                  (item == HOME || draft[3] != 255)
                      && (hue < 0 ? draft[1] == 0 : draft[1] > 0 && draft[0] == hue));
              dot.invalidate();
            });
      }
      if (item == HOME || draft[3] != 255) {
        bar(
            "色相",
            0,
            255,
            false,
            new int[] {
              0xffff5050, 0xffffff00, 0xff31ed71, 0xff08ffff, 0xff3965ff, 0xffff37ff, 0xffff5050
            });
        bar("饱和度", 1, 100, false, new int[] {0xffeeeeff, a.mint});
        bar("亮度", 2, 100, false, new int[] {0xff363650, 0xffeeeaff});
      }
    } else bar("亮度", 5, 100, true, null);
    if (item.strip() && (draft[3] == 2 || draft[3] == 4)) bar("速度", 4, 100, true, null);
  }

  private void bar(String label, int index, int high, boolean scale, int[] gradient) {
    LinearLayout line = a.box(fields, true);
    line.setGravity(Gravity.CENTER_VERTICAL);
    TextView name = a.txt(line, label, 14, a.muted, false, 0);
    a.size(name, dp(52), -2);
    TextView value = new TextView(a);
    value.setTextSize(14);
    value.setTextColor(a.white);
    value.setTypeface(Typeface.DEFAULT_BOLD);
    track(line, label, index, item == HOME && index == 2 ? 1 : 0, high, scale, value, gradient);
    line.addView(value);
    a.size(value, dp(48), -2);
    value.setGravity(Gravity.END);
  }

  private SeekBar track(
      LinearLayout line,
      String label,
      int index,
      int low,
      int high,
      boolean scale,
      TextView value,
      int[] gradient) {
    SeekBar slider = new SeekBar(a);
    slider.setContentDescription(label);
    slider.setMax(high);
    slider.setMin(low);
    slider.setProgress(scale ? (draft[index] * 100 + 127) / 255 : draft[index]);
    slider.setKeyProgressIncrement(1);
    if (gradient != null) {
      GradientDrawable rail =
          new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, gradient);
      rail.setCornerRadius(dp(6));
      rail.setSize(dp(148), dp(7));
      LayerDrawable layers = new LayerDrawable(new Drawable[] {rail});
      layers.setLayerHeight(0, dp(7));
      layers.setLayerGravity(0, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
      slider.setProgressDrawable(layers);
      slider.setSplitTrack(false);
      GradientDrawable dot = a.shape(a.white, 12);
      dot.setSize(dp(18), dp(18));
      dot.setStroke(dp(3), 0xff8879c7);
      slider.setThumb(dot);
      slider.setThumbTintList(null);
    }
    line.addView(slider, new LinearLayout.LayoutParams(0, dp(46), 1));
    int format = high == 255 ? R.string.axis_number : R.string.axis_percent;
    value.setText(a.getString(format, slider.getProgress()));
    java.util.function.IntConsumer change =
        n -> {
          draft[index] = scale ? (n * 255 + 50) / 100 : n;
          refresh();
        };
    if (item == HOME || item.strip()) {
      LightControl c =
          new LightControl(
              low,
              high,
              slider::getProgress,
              () -> draft[index],
              n -> {
                slider.setProgress(n, false);
                change.accept(n);
              },
              raw -> {
                draft[index] = raw;
                slider.setProgress(scale ? (raw * 100 + 127) / 255 : raw, false);
              },
              this::refresh);
      lights.add(c);
      slider.setTag(c);
    }
    slider.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onProgressChanged(SeekBar b, int n, boolean user) {
            value.setText(a.getString(format, n));
            if (user) change.accept(n);
          }

          public void onStartTrackingTouch(SeekBar b) {}

          public void onStopTrackingTouch(SeekBar b) {}
        });
    return slider;
  }
}
