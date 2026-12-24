package app.local.g9sleep;

import static android.view.KeyEvent.*;
import static app.local.g9sleep.PadNavigation.*;

import android.app.NotificationManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

final class NavigationPanel {
  static final int NOTIFY = 513;
  private final Main a;
  private final SharedPreferences prefs;
  private final int[] values = {0, KEYCODE_BUTTON_THUMBR, KEYCODE_BUTTON_THUMBL};
  private final Button[] keys = new Button[3];
  private final TextView state, help, protection;
  private final Switch desktop, guard;
  private final Button settings;

  NavigationPanel(Main activity, LinearLayout parent) {
    a = activity;
    prefs = preferences(a);
    LinearLayout[] columns = a.deck.columns(parent);
    LinearLayout left = columns[0], right = columns[1];
    a.heading(left, R.drawable.ic_navigation, "返回上一级");
    a.txt(left, "单按以下按键，执行一次系统返回。", 14, a.muted, false, 6);
    LinearLayout row = a.box(left, true);
    for (int i = 0; i < keys.length; i++) {
      int key = values[i];
      keys[i] =
          a.btn(
              row,
              new String[] {"关闭", "R3 右杆", "L3 左杆"}[i],
              v -> {
                prefs.edit().putInt(BACK, key).apply();
                changed();
              });
    }
    a.txt(left, "右背键映射到 R3 时，请选 R3。背键和右摇杆下压会一起生效，游戏将收不到原按键。", 14, a.muted, false, 12);
    a.rule(left);
    a.heading(left, R.drawable.ic_home, "回到桌面");
    desktop = toggle(left, "双击标志键  ·  实验");
    desktop.setOnClickListener(
        v -> {
          prefs.edit().putBoolean(DESKTOP, desktop.isChecked()).apply();
          changed();
        });
    a.txt(left, "仅 Xbox 和 DS5 模式。400 毫秒内按两次，单按会被拦截。安卓模式沿用手柄原有操作。", 14, a.muted, false, 2);
    a.txt(left, "系统须能收到标志键。使用相同设备编号的其他手柄也可能生效。", 13, a.amber, false, 12);
    a.rule(left);
    a.txt(left, "进入「手柄测试」会暂停快捷键，方便检查按键。", 13, a.muted, false, 14);
    a.heading(right, R.drawable.ic_gamepad, "按键服务");
    state = a.txt(right, "", 17, a.green, true, 6);
    help = a.txt(right, "", 14, a.muted, false, 8);
    settings =
        a.btn(
            a.box(right, true),
            "打开无障碍设置",
            v -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    a.fill(settings, a.mint, a.bg);
    a.txt(right, "与「手柄鼠标」共用服务。鼠标运行时会接管摇杆并模拟触摸。不读取屏幕内容，无需启动休眠服务。", 13, a.muted, false, 12);
    a.rule(right);
    a.txt(right, "为减少快捷键失效，请开启「后台保护」，同时在最近任务中给「G9 手柄助手」加锁。", 14, a.amber, true, 12);
    guard = toggle(right, "后台保护");
    guard.setOnClickListener(
        v -> {
          if (!guard.isChecked()) NavigationGuard.stop(a);
          else if (a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
              != PackageManager.PERMISSION_GRANTED) {
            guard.setChecked(false);
            a.requestPermissions(
                new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
          } else startGuard();
        });
    protection = a.txt(right, "", 14, a.muted, false, 3);
    a.txt(right, "请允许助手在后台运行。若按键服务断开，请在无障碍设置中将服务关闭后重新开启。", 13, a.muted, false, 12);
    a.btn(
        a.box(right, true),
        "应用信息",
        v ->
            open(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", a.getPackageName(), null))));
    refresh();
  }

  private Switch toggle(LinearLayout p, String label) {
    Switch s = new Switch(a);
    s.setText(label);
    s.setTextSize(16);
    s.setTextColor(a.white);
    p.addView(s, new LinearLayout.LayoutParams(-1, a.dp(56)));
    return s;
  }

  private void open(Intent i) {
    try {
      a.startActivity(i);
    } catch (ActivityNotFoundException e) {
      Toast.makeText(a, "请从系统设置进入", Toast.LENGTH_SHORT).show();
    }
  }

  private void changed() {
    if (!wanted(a)) NavigationGuard.stop(a);
    NavigationGuard.refresh();
    refresh();
  }

  void startGuard() {
    if (!a.getSystemService(NotificationManager.class).areNotificationsEnabled()) {
      Toast.makeText(a, "请先在应用信息中允许通知", Toast.LENGTH_LONG).show();
    } else if (wanted(a) && connected() && !oldEnabled(a)) NavigationGuard.start(a);
    a.h.postDelayed(this::refresh, 350);
  }

  void refresh() {
    for (int i = 0; i < values.length; i++) {
      boolean selected = prefs.getInt(BACK, 0) == values[i];
      keys[i].setSelected(selected);
      a.fill(keys[i], selected ? a.mint : a.chip, selected ? a.bg : a.white);
    }
    desktop.setChecked(prefs.getBoolean(DESKTOP, false));
    boolean old = oldEnabled(a),
        granted = authorized(a),
        ready = connected() && granted,
        on = wanted(a);
    state.setText(
        !on ? "快捷键已关闭" : old ? "已暂停 · 旧返回助手仍开启" : ready ? "已连接" : granted ? "已授权 · 服务未连接" : "等待授权");
    state.setTextColor(!on ? a.muted : old || !ready ? a.amber : a.green);
    help.setText(
        !on
            ? "选择返回键、桌面或鼠标组合键，再到系统设置启用服务。"
            : old
                ? "请先关闭「G9返回助手」，再开启「G9 手柄助手 · 返回与桌面」，避免重复返回。"
                : ready
                    ? "系统已连接按键服务。鼠标和组合键请在「手柄鼠标」页调整。"
                    : granted ? "请将「G9 手柄助手 · 返回与桌面」关闭后再开启。" : "请在无障碍设置中开启「G9 手柄助手 · 返回与桌面」。");
    settings.setText(on && granted && !ready && !old ? "前往重新开启" : "打开无障碍设置");
    guard.setChecked(NavigationGuard.active());
    guard.setEnabled(guard.isChecked() || (on && ready && !old));
    protection.setText(
        guard.isChecked() ? "后台保护已开启。重启平板后请重新开启。" : "开启后会显示常驻通知。关闭保护不会关闭快捷键。");
  }
}
