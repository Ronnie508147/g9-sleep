package app.local.g9sleep;

import static app.local.g9sleep.NavigationKeys.BACK_CHORD;
import static app.local.g9sleep.NavigationKeys.HOME_CHORD;
import static app.local.g9sleep.PadNavigation.*;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import app.local.g9sleep.NavigationKeys.Prefix;

final class NavigationPanel {
  static final int NOTIFY = 513;
  private static final String AUTORUN_HINT = "lenovoAutostartHintShown";
  private static final String AUTORUN_PATH = "权限管理器 → 按权限管理 → 底部「应用自启」→ G9 手柄助手 → 允许";
  private static final boolean LENOVO =
      "Lenovo".equalsIgnoreCase(Build.MANUFACTURER) || "Lenovo".equalsIgnoreCase(Build.BRAND);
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
    guard = toggle(right, "后台保护");
    guard.setOnClickListener(
        v -> {
          if (!guard.isChecked()) NavigationGuard.setRequested(a, false);
          else if (a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
              != PackageManager.PERMISSION_GRANTED) {
            guard.setChecked(false);
            a.requestPermissions(
                new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
          } else startGuard();
        });
    protection = a.txt(right, "", 14, a.muted, false, 3);
    a.txt(right, LENOVO ? "建议允许应用自启，避免清理后系统拦截服务重启。" : "请在系统中允许助手后台运行。", 14, a.amber, true, 12);
    if (LENOVO) a.txt(right, AUTORUN_PATH, 13, a.muted, false, 6);
    a.txt(right, "在「应用信息」中允许后台使用，并在最近任务中给助手加锁。", 13, a.muted, false, 6);
    LinearLayout links = a.box(right, true);
    if (LENOVO) a.btn(links, "联想自启设置", v -> openAutoRun());
    a.btn(
        links,
        "应用信息",
        v ->
            open(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", a.getPackageName(), null))));
    refresh();
  }

  private void openAutoRun() {
    // ZUI can prompt for app-list access when launching Safe Center directly.
    // Go through Android Settings instead. Only the user can choose and allow an app.
    try {
      a.startActivity(
          new Intent()
              .setClassName(
                  "com.android.settings", "com.android.settings.Settings$AppDashboardActivity"));
      Toast.makeText(a, "点「权限管理器」，在「按权限管理」底部找到「应用自启」", Toast.LENGTH_LONG).show();
    } catch (ActivityNotFoundException | SecurityException unavailable) {
      new AlertDialog.Builder(a)
          .setTitle("手动设置应用自启")
          .setMessage("设置 → 应用管理 → " + AUTORUN_PATH + "。不同系统的入口可能不同。")
          .setPositiveButton("打开设置", (d, w) -> open(new Intent(Settings.ACTION_SETTINGS)))
          .setNegativeButton("取消", null)
          .show();
    }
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
    } catch (ActivityNotFoundException | SecurityException e) {
      Toast.makeText(a, "请从系统设置进入", Toast.LENGTH_SHORT).show();
    }
  }

  private void changed() {
    NavigationGuard.refresh();
    NavigationGuard.resumeIfRequested(a);
    refresh();
  }

  void startGuard() {
    if (!NavigationGuard.notificationsAllowed(a)) {
      Toast.makeText(a, "请先在应用信息中允许「手柄快捷键」通知", Toast.LENGTH_LONG).show();
    } else if (wanted(a) && connected() && authorized(a) && !oldEnabled(a)) {
      NavigationGuard.setRequested(a, true);
      if (LENOVO && !prefs.getBoolean(AUTORUN_HINT, false)) {
        new AlertDialog.Builder(a)
            .setTitle("允许联想系统重新启动助手")
            .setMessage(
                "清理最近任务后，系统可能拦截按键服务重启。请单独允许应用自启。\n\n" + AUTORUN_PATH + "。\n\n已允许可跳过。以后可在本页重新检查。")
            .setPositiveButton("联想自启设置", (d, w) -> openAutoRun())
            .setNegativeButton("跳过", null)
            .show();
        prefs.edit().putBoolean(AUTORUN_HINT, true).apply();
      }
    }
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
        !on
            ? "快捷键已关闭"
            : old ? "已暂停 · 旧返回助手仍开启" : ready ? "已连接" : granted ? "已授权 · 服务未连接" : "系统无障碍开关未开启");
    state.setTextColor(!on ? a.muted : old || !ready ? a.amber : a.green);
    help.setText(
        !on
            ? "先打开需要的组合键，再到系统设置启用服务。"
            : old
                ? "请先关闭「G9返回助手」，再开启「G9 手柄助手 · 返回与桌面」，避免重复返回。"
                : ready
                    ? "系统已连接按键服务。鼠标快捷键请在「手柄鼠标」页调整。"
                    : granted
                        ? "请稍等几秒。仍未连接时，关闭再开启「G9 手柄助手 · 返回与桌面」。无需重写背键宏。"
                        : "请在无障碍设置中开启「G9 手柄助手 · 返回与桌面」。");
    settings.setText(on && granted && !ready && !old ? "前往重新开启" : "打开无障碍设置");
    guard.setChecked(NavigationGuard.requested(a));
    guard.setEnabled(guard.isChecked() || (on && ready && !old));
    GuardState status =
        GuardState.evaluate(
            guard.isChecked(),
            on,
            granted,
            old,
            guard.isChecked() && NavigationGuard.notificationsAllowed(a),
            ready);
    protection.setText(status.description(NavigationGuard.active()));
  }
}
