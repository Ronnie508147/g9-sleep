package app.local.g9sleep;

import static app.local.g9sleep.MouseInput.*;
import static app.local.g9sleep.PadNavigation.*;

import android.content.*;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;
import android.widget.*;

final class MousePanel {
  private final Main a;
  private final SharedPreferences prefs;
  private final TextView state, mapping, help, speed;
  private final Button start;
  private final SeekBar bar;
  private final int[] origin = new int[2];
  private final Rect visible = new Rect();
  private final TextView speedHelp;
  private final Button[] sticks = new Button[2], combos = new Button[CHORD_KEYS.length];

  MousePanel(Main activity, LinearLayout parent) {
    a = activity;
    prefs = preferences(a);
    LinearLayout[] columns = a.deck.columns(parent);
    LinearLayout left = columns[0], right = columns[1];
    a.heading(left, R.drawable.ic_mouse, "手柄鼠标");
    state = a.txt(left, "", 17, a.green, true, 10);
    help = a.txt(left, "", 14, a.muted, false, 8);
    start =
        a.btn(
            a.box(left, true),
            "开启鼠标",
            v -> {
              if (mouseRunning() || (connected() && !oldEnabled(a))) toggleMouse();
              else {
                try {
                  a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (ActivityNotFoundException e) {
                  Toast.makeText(a, "请从系统设置进入无障碍", Toast.LENGTH_SHORT).show();
                }
              }
              refresh();
            });
    a.rule(left);
    a.heading(left, R.drawable.ic_gamepad, "操作方式");
    mapping = a.txt(left, "", 15, a.white, false, 10);
    a.txt(left, "A  点击　 ·　 B  返回上一级", 15, a.white, false, 10);
    a.txt(left, "绿圈中心是点击位置。静止 3 秒隐藏，轻推摇杆可再次显示。", 14, a.muted, false, 8);
    a.txt(left, "使用模拟触摸，部分应用可能不响应。熄屏、断开手柄或进入「手柄测试」会退出鼠标。", 13, a.amber, false, 12);

    a.heading(right, R.drawable.ic_sticks, "移动指针");
    LinearLayout row = a.box(right, true);
    for (int i = 0; i < sticks.length; i++) {
      boolean leftStick = i == 1;
      sticks[i] =
          a.btn(
              row,
              leftStick ? "左摇杆" : "右摇杆",
              v -> {
                prefs.edit().putBoolean(LEFT, leftStick).apply();
                refresh();
              });
    }
    int value = prefs.getInt(SPEED, 100);
    speed = a.txt(right, a.getString(R.string.mouse_speed, value), 15, a.white, true, 18);
    bar = new SeekBar(a);
    bar.setContentDescription("移动速度");
    bar.setMin(30);
    bar.setMax(200);
    bar.setProgress(value);
    right.addView(bar, new LinearLayout.LayoutParams(-1, a.dp(48)));
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) {
            // Direct touch takes over from a pending controller edit.
            PadNavigation.cancelSpeedEdit();
          }

          public void onStopTrackingTouch(SeekBar b) {}

          public void onProgressChanged(SeekBar b, int progress, boolean user) {
            speed.setText(a.getString(R.string.mouse_speed, progress));
            if (user) prefs.edit().putInt(SPEED, progress).apply();
          }
        });
    speedHelp = a.txt(right, "", 14, a.muted, false, 6);
    highlight(false);
    a.rule(right);
    a.heading(right, R.drawable.ic_navigation, "组合键开关");
    LinearLayout group = a.box(right, true);
    for (int i = 0; i < combos.length; i++) {
      int key = CHORD_KEYS[i];
      combos[i] =
          a.btn(
              group,
              LABELS[i],
              v -> {
                prefs.edit().putInt(CHORD, key).apply();
                NavigationGuard.refresh();
                refresh();
              });
      combos[i].setTextSize(14);
    }
    a.txt(right, "按住 LB 不松，每按一次所选键切换一次。长按不连切。LB 仍会传给应用，游戏需要该组合时可选择「关闭」。", 14, a.muted, false, 12);
    a.txt(right, "鼠标运行期间会占用摇杆和 A、B 键。不修改手柄配置，不读取屏幕内容。", 13, a.amber, false, 10);
    a.btn(a.box(right, true), "返回与桌面 · 后台保护", v -> a.deck.go(Deck.SHORTCUTS));
    refresh();
  }

  private void highlight(boolean editing) {
    speed.setTextColor(editing ? a.green : a.white);
    speedHelp.setTextColor(editing ? a.green : a.muted);
    speedHelp.setText(editing ? "调整中　 左摇杆或十字键左右 ±1%　 A 保存　 B 取消" : "指向移动速度，按 A 选中。用左摇杆或十字键左右微调。");
    bar.setPressed(editing);
  }

  private boolean contains(android.view.View view, float x, float y) {
    if (!view.isShown() || !view.getLocalVisibleRect(visible)) return false;
    view.getLocationOnScreen(origin);
    return visible.contains((int) (x - origin[0]), (int) (y - origin[1]));
  }

  boolean selectSpeed(float x, float y) {
    if (!contains(bar, x, y) && !contains(speed, x, y)) return false;
    highlight(true);
    return true;
  }

  void adjust(int step) {
    bar.setProgress(SpeedAdjuster.change(bar.getProgress(), step));
  }

  void finish(boolean save) {
    highlight(false);
    if (save) prefs.edit().putInt(SPEED, bar.getProgress()).apply();
    else bar.setProgress(prefs.getInt(SPEED, 100));
  }

  private void select(Button b, boolean selected) {
    b.setSelected(selected);
    a.fill(b, selected ? a.mint : a.chip, selected ? a.bg : a.white);
  }

  void refresh() {
    boolean left = prefs.getBoolean(LEFT, false), running = mouseRunning();
    boolean supported = Build.VERSION.SDK_INT >= 34;
    int chord = prefs.getInt(CHORD, 0);
    select(sticks[0], !left);
    select(sticks[1], left);
    mapping.setText(left ? "左摇杆  移动　 ·　 右摇杆  上下滚动" : "右摇杆  移动　 ·　 左摇杆  上下滚动");
    for (int i = 0; i < combos.length; i++) {
      select(combos[i], chord == CHORD_KEYS[i]);
      combos[i].setEnabled(supported);
    }
    boolean old = oldEnabled(a), ready = connected() && !old;
    int id = controller();
    state.setText(
        !supported
            ? "需要 Android 14 或更高版本"
            : running
                ? "鼠标已开启"
                : old
                    ? "旧返回助手仍在运行"
                    : !ready
                        ? "等待无障碍服务"
                        : id == -1 ? "等待手柄连接" : id == -2 ? "请只连接一只支持的 G9" : "鼠标已关闭");
    state.setTextColor(running ? a.green : !supported || !ready || id < 0 ? a.amber : a.white);
    help.setText(
        !supported
            ? "当前系统仍可使用返回快捷键。"
            : old
                ? "请先关闭「G9返回助手」的无障碍服务。"
                : !ready
                    ? "请启用「G9 手柄助手 · 返回与桌面」。经常断开时，请到「返回与桌面」检查后台保护和自启设置。"
                    : chord == 0
                        ? "可用下方按钮切换，也可选一个组合键在其他应用里开关鼠标。"
                        : "按住 LB，每点按一次 " + keyLabel(chord) + " 切换一次鼠标。");
    start.setText(running ? "关闭鼠标" : !ready && supported ? "打开无障碍设置" : "开启鼠标");
    start.setEnabled(running || (supported && (!ready || id >= 0)));
    a.fill(
        start,
        running ? a.amber : start.isEnabled() ? a.mint : a.chip,
        start.isEnabled() ? a.bg : a.muted);
  }

  private String keyLabel(int chord) {
    for (int i = 1; i < combos.length; i++)
      if (chord == CHORD_KEYS[i]) return LABELS[i].substring(5);
    return "组合键";
  }
}
