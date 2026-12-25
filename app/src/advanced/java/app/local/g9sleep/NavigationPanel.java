package app.local.g9sleep;

import static app.local.g9sleep.NavigationKeys.BACK_CHORD;
import static app.local.g9sleep.NavigationKeys.HOME_CHORD;
import static app.local.g9sleep.PadNavigation.*;

import android.app.NotificationManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import app.local.g9sleep.NavigationKeys.Prefix;

final class NavigationPanel {
  static final int NOTIFY = 513;
  private final Main a;
  private final SharedPreferences prefs;
  private final Switch backChord, homeChord;
  private final TextView state, help, protection;
  private final Switch guard;
  private final Button settings;
  private final Button[] prefixes = new Button[Prefix.values().length];
  private Prefix displayed;
  final PairPanel pair;

  NavigationPanel(Main activity, LinearLayout parent) {
    a = activity;
    prefs = preferences(a);
    LinearLayout[] columns = a.deck.columns(parent);
    LinearLayout left = columns[0], right = columns[1];
    a.heading(left, R.drawable.ic_navigation, "手柄组合键");
    a.txt(left, "前置键", 14, a.muted, true, 8);
    LinearLayout row = a.box(left, true);
    for (Prefix k : Prefix.values()) {
      Button b =
          a.btn(
              row,
              k.label,
              v -> {
                if (a.busy || a.pending >= 0 || prefix(prefs) == k) return;
                prefs.edit().putInt(Prefix.PREF, k.key).apply();
                refresh();
              });
      prefixes[k.ordinal()] = b;
      a.top(b, 6);
    }
    backChord = chordToggle(left, "", BACK_CHORD);
    homeChord = chordToggle(left, "", HOME_CHORD);
    Switch sequence = toggle(left, "识别背键连续按键 · 安卓模式");
    sequence.setChecked(prefs.getBoolean(NavigationKeys.SEQUENTIAL, true));
    sequence.setOnClickListener(
        v -> prefs.edit().putBoolean(NavigationKeys.SEQUENTIAL, sequence.isChecked()).apply());
    a.txt(left, "背键分配", 16, a.white, true, 4);
    pair = new PairPanel(a, left, sequence);
    a.heading(right, R.drawable.ic_gamepad, "按键服务");
    state = a.txt(right, "", 17, a.green, true, 6);
    help = a.txt(right, "", 14, a.muted, false, 8);
    settings =
        a.btn(
            a.box(right, true),
            "打开无障碍设置",
            v -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    a.fill(settings, a.mint, a.bg);
    a.txt(right, "手动组合键随选择立即生效。要同步手柄，请点「应用到背键」。手柄测试页会暂停快捷键。", 13, a.muted, false, 12);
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

  private Switch chordToggle(LinearLayout parent, String label, int flag) {
    Switch toggle = toggle(parent, label);
    toggle.setOnClickListener(
        v -> {
          int current = chords(prefs);
          prefs
              .edit()
              .putInt(CHORDS, toggle.isChecked() ? current | flag : current & ~flag)
              .apply();
          changed();
        });
    return toggle;
  }

  private Switch toggle(LinearLayout p, String label) {
    Switch s = new Switch(a);
    s.setPaddingRelative(a.dp(12), 0, a.dp(10), 0);
    s.setText(label);
    s.setTextSize(16);
    s.setTextColor(a.white);
    p.addView(s, new LinearLayout.LayoutParams(-1, a.dp(49)));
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
    pair.refresh();
    Prefix selected = prefix(prefs);
    if (selected != displayed) {
      displayed = selected;
      for (Prefix k : Prefix.values()) {
        Button b = prefixes[k.ordinal()];
        b.setSelected(k == selected);
        a.fill(b, k == selected ? a.mint : a.chip, k == selected ? a.bg : a.white);
      }
      String back = selected.label + " + R3　返回上一级", home = selected.label + " + L3　回到桌面";
      backChord.setText(back);
      homeChord.setText(home);
    }
    int mask = chords(prefs);
    backChord.setChecked((mask & BACK_CHORD) != 0);
    homeChord.setChecked((mask & HOME_CHORD) != 0);
    boolean old = oldEnabled(a),
        granted = authorized(a),
        ready = connected() && granted,
        on = wanted(a);
    state.setText(
        !on ? "快捷键已关闭" : old ? "已暂停 · 旧返回助手仍开启" : ready ? "已连接" : granted ? "已授权 · 服务未连接" : "等待授权");
    state.setTextColor(!on ? a.muted : old || !ready ? a.amber : a.green);
    help.setText(
        !on
            ? "先打开需要的组合键，再到系统设置启用服务。"
            : old
                ? "请先关闭「G9返回助手」，再开启「G9 手柄助手 · 返回与桌面」，避免重复返回。"
                : ready
                    ? "系统已连接按键服务。鼠标快捷键请在「手柄鼠标」页调整。"
                    : granted ? "请将「G9 手柄助手 · 返回与桌面」关闭后再开启。" : "请在无障碍设置中开启「G9 手柄助手 · 返回与桌面」。");
    settings.setText(on && granted && !ready && !old ? "前往重新开启" : "打开无障碍设置");
    guard.setChecked(NavigationGuard.active());
    guard.setEnabled(guard.isChecked() || (on && ready && !old));
    protection.setText(guard.isChecked() ? "后台保护已开启。重启平板后请重新开启。" : "开启后会显示常驻通知。关闭保护不会关闭快捷键。");
  }
}
