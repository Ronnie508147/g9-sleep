package app.local.g9sleep;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;

public final class Main extends LightActivity {
  private static java.lang.ref.WeakReference<Main> resumed =
      new java.lang.ref.WeakReference<>(null);
  NavigationPanel navigation;
  private boolean resumePair;

  @Override
  void onPairPermission() {
    resumePair = !active;
    if (active && navigation != null) navigation.pair.start();
  }

  private MousePanel mousePanel;
  private TextView navigationWarning;

  // Called on the main thread by the accessibility service, including hardware shortcuts.
  static void mouseModeChanged() {
    Main m = resumed.get();
    if (m != null) {
      m.padMenu.reset();
      NavigationGuard.resumeIfRequested(m);
      m.navigationStatus();
    }
  }

  static void navigationChanged() {
    Main m = resumed.get();
    if (m != null) m.navigationStatus();
  }

  @Override
  boolean pointerActive() {
    return PadNavigation.mouseRunning();
  }

  static Main menuOwner() {
    Main m = resumed.get();
    return m != null && m.hasWindowFocus() && m.padMenu != null && !m.deck.testing() ? m : null;
  }

  static MousePanel activeMousePanel() {
    Main m = resumed.get();
    return m != null && m.deck.page == Deck.MOUSE && m.hasWindowFocus() ? m.mousePanel : null;
  }

  PaddleProbe activeProbe;
  String probeResult;

  @Override
  void macroButton(
      LinearLayout parent, SettingsPanel panel, Controller.Item item, Integer assignment) {
    new MacroPanel(this, panel, item, assignment).attach(parent);
  }

  @Override
  void paddleDetection(LinearLayout parent) {
    btn(box(parent, true), "检测独立背键信号 · 实验", v -> new PaddleProbe(this).ask());
  }

  static boolean testingPad() {
    Main m = resumed.get();
    return m != null && m.deck.testing() && m.hasWindowFocus();
  }

  @Override
  void shortcuts(LinearLayout parent) {
    navigation = new NavigationPanel(this, parent);
  }

  @Override
  void mouse(LinearLayout parent) {
    mousePanel = new MousePanel(this, parent);
  }

  @Override
  void beforePadTest() {
    PadNavigation.resetGestures();
    PadNavigation.stopMouse();
  }

  private void navigationStatus() {
    if (deck.page == Deck.MOUSE && mousePanel != null) mousePanel.refresh();
    else mousePanel = null;
    if (deck.page == Deck.SHORTCUTS && navigation != null) navigation.refresh();
    else navigation = null;
    boolean warn =
        PadNavigation.wanted(this)
            && (!PadNavigation.connected() || PadNavigation.oldEnabled(this));
    navigationWarning.setVisibility(warn ? View.VISIBLE : View.GONE);
  }

  private void openNavigation(Intent intent) {
    if (NavigationGuard.OPEN.equals(intent.getAction())) {
      deck.go(Deck.SHORTCUTS);
    }
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    openNavigation(intent);
  }

  TextView title, history, tip;
  String details = "";

  @Override
  boolean advanced() {
    return true;
  }

  boolean online, enabled, waiting;
  int lastSignal = -1;

  void signal(boolean need) {
    int code =
        need
            ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
    if (lastSignal == code) return;
    getPackageManager()
        .setComponentEnabledSetting(
            new ComponentName(this, Signal.class), code, PackageManager.DONT_KILL_APP);
    lastSignal = code;
  }

  Switch nightSwitch;
  TextView nightInfo, hint;
  boolean keepUsb, canKeep;
  boolean syncing;
  Button control, stop, local;
  LocalPanel panel;
  TextView localStatus;
  Button[] delays = new Button[3];

  @Override
  void addAdvanced(LinearLayout root) {
    LinearLayout p = panel();
    LinearLayout head = heading(p, R.drawable.ic_crescent, "自动休眠");
    title = txt(head, "连接中", 13, green, true, 0);
    size(title, -2, -2);
    title.setPadding(dp(12), dp(6), dp(12), dp(6));
    LinearLayout group = box(p, true);
    group.setGravity(Gravity.CENTER_VERTICAL);
    top(group, 16);
    TextView label = txt(group, "熄屏延迟", 14, muted, false, 0);
    size(label, -2, -2);
    label.setPadding(0, 0, dp(12), 0);
    for (int i = 0; i < 3; i++) {
      final int j = i;
      delays[i] =
          btn(
              group,
              new String[] {"5 秒", "20 秒", "60 秒"}[i],
              v -> send(new String[] {"5", "2", "6"}[j]));
    }
    for (Button b : delays) {
      top(b, 0);
      b.setTextSize(14);
    }
    LinearLayout actions = box(p, true);
    local =
        btn(
            actions,
            "本机启动",
            v -> {
              tip.setText("");
              panel = new LocalPanel(this);
            });
    fill(local, mint, bg);
    localStatus = txt(p, "", 14, amber, false, 10);
    control =
        btn(
            actions,
            "连接中",
            v -> {
              if (online) send(enabled ? "0" : "1");
              else startLocal();
            });
    control.addOnLayoutChangeListener(
        (v, a, b, c, d, e, f, g, j) -> {
          if (c - a != g - e) styleControl();
        });
    stop =
        btn(
            actions,
            "结束服务",
            v ->
                new android.app.AlertDialog.Builder(this)
                    .setTitle("结束休眠服务？")
                    .setMessage("下次需要通过本机无线调试、Shizuku 或电脑重新启动。暂时连接其他 USB 设备时，可以选择「暂停休眠」。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("结束服务", (d, w) -> send("x"))
                    .show());
    rule(p);
    history = txt(p, "", 13, muted, false, 10);
    history.setVisibility(View.GONE);
    nightSwitch = new Switch(this);
    nightSwitch.setText(R.string.night_label);
    nightSwitch.setTextSize(16);
    nightSwitch.setTextColor(white);
    nightSwitch.setEnabled(false);
    nightSwitch.setMinimumHeight(dp(48));
    p.addView(nightSwitch, new LinearLayout.LayoutParams(-1, -2));
    top(nightSwitch, 3);
    nightInfo = txt(p, "先开启自动休眠", 13, muted, false, 0);
    txt(p, getString(R.string.night_warning), 13, amber, false, 5);
    nightSwitch.setOnCheckedChangeListener(
        (v, on) -> {
          if (syncing) return;
          if (!on) {
            send("l");
            return;
          }
          syncing = true;
          nightSwitch.setChecked(false);
          syncing = false;
          new android.app.AlertDialog.Builder(this)
              .setTitle(R.string.night_title)
              .setMessage(R.string.night_consent)
              .setNegativeButton("取消", null)
              .setPositiveButton(
                  "开启并记住",
                  (dialog, which) -> {
                    if (online && enabled) send("L");
                  })
              .show();
        });
    navigationWarning = txt(root, "手柄快捷键未生效，点此检查按键服务  ›", 14, amber, true, 8);
    navigationWarning.setOnClickListener(v -> deck.go(Deck.SHORTCUTS));
    navigationWarning.setVisibility(View.GONE);
    tip = txt(root, "", 14, amber, false, 4);
    hint = txt(root, "", 13, muted, false, 15);
    adorn(hint, R.drawable.ic_info, muted, 16);
    hint.setGravity(Gravity.CENTER_VERTICAL);
    if (!"TB323FU".equals(Build.MODEL)) {
      control.setEnabled(false);
      local.setEnabled(false);
      tip.setText(R.string.unsupported);
    }
  }

  @Override
  void options() {
    LinearLayout root = box(null, false);
    root.setPadding(dp(24), dp(22), dp(24), dp(24));
    heading(root, R.drawable.ic_gear, "休眠与连接");
    Switch keep = new Switch(this);
    keep.setText(R.string.keep_usb);
    keep.setTextColor(white);
    keep.setTextSize(16);
    keep.setChecked(keepUsb);
    keep.setEnabled(canKeep);
    root.addView(keep, new LinearLayout.LayoutParams(-1, dp(52)));
    txt(root, "长时间待机后手柄无法重连时可开启。需开启待机自动关灯，保留连接可能更耗电。关闭后恢复双口 USB 休眠。", 13, muted, false, 0);
    keep.setOnClickListener(v -> send(keep.isChecked() ? "K" : "k"));
    rule(root);
    Switch quiet = new Switch(this);
    quiet.setText(R.string.quiet_label);
    quiet.setTextColor(white);
    quiet.setTextSize(16);
    quiet.setChecked(QuietAttach.enabled(this));
    root.addView(quiet, new LinearLayout.LayoutParams(-1, dp(52)));
    TextView quietInfo = txt(root, QuietAttach.summary(this), 13, muted, false, 0);
    quiet.setOnClickListener(
        v -> {
          boolean want = quiet.isChecked();
          quiet.setChecked(QuietAttach.enabled(this));
          Runnable change =
              () -> {
                try {
                  QuietAttach.enable(this, want);
                } catch (RuntimeException e) {
                  Toast.makeText(this, "系统未允许修改连接入口", Toast.LENGTH_LONG).show();
                }
                quiet.setChecked(QuietAttach.enabled(this));
                quietInfo.setText(QuietAttach.summary(this));
              };
          if (!want) {
            change.run();
            return;
          }
          new android.app.AlertDialog.Builder(this)
              .setTitle("启用静默连接？")
              .setMessage(R.string.quiet_explain)
              .setNegativeButton("取消", null)
              .setPositiveButton("启用", (d, w) -> change.run())
              .show();
        });
    rule(root);
    txt(root, "休眠记录", 15, white, true, 14);
    txt(root, online ? details : "本机服务未启动", 14, muted, false, 5);
    rule(root);
    Switch auto = new Switch(this);
    auto.setText(R.string.auto_label);
    auto.setTextSize(16);
    auto.setTextColor(white);
    auto.setChecked(Boot.instance.wanted());
    auto.setPadding(0, dp(10), dp(3), dp(5));
    root.addView(auto, new LinearLayout.LayoutParams(-1, dp(52)));
    auto.setEnabled("TB323FU".equals(Build.MODEL));
    auto.setOnCheckedChangeListener(
        (v, on) -> {
          Boot.instance.toggle(on);
          if (on && !LocalAdb.paired(this)) authorize(false);
        });
    txt(root, "需已配对且无线调试可用，或 Shizuku 已运行并授权。重启后若无线调试关闭，需手动开启再启动。", 13, muted, false, 0);

    rule(root);
    txt(root, "G9 手柄助手   ·   进阶版   " + version(), 14, muted, false, 16);
    txt(root, "支持拯救者 Y700 五代联想系统与 G9 2026 手柄", 13, muted, false, 6);
    Button done = btn(box(root, true), "完成", v -> closeSheet());
    fill(done, mint, bg);
    sheet(root);
  }

  void styleControl() {
    action(control, online ? (enabled ? R.drawable.ic_pause : R.drawable.ic_play) : 0, bg);
  }

  void render(String s) {
    if (!active) return;
    String[] parts = s.split("[|]");
    online = parts.length >= 6;
    enabled = online && parts[0].equals("1");
    boolean supports = online && parts.length >= 8;
    boolean on = supports ? "1".equals(parts[6]) : Bridge.lampEnabled(this);
    canKeep = parts.length >= 9;
    keepUsb =
        canKeep
            ? "1".equals(parts[8])
            : getSharedPreferences("startup", 0).getBoolean(Bridge.KEEP_USB, false);
    hint.setText(
        keepUsb
            ? (on
                ? "仅关灯 · USB 保持连接，亮屏后恢复 Home 灯。待机耗电可能增加。"
                : "USB 保持连接。请开启待机自动关灯，或在「休眠与连接」中关闭仅关灯模式。")
            : "休眠时两个 USB 口会同时暂停数据，按平板电源键恢复。接其他外设前请先暂停休眠。");
    syncing = true;
    nightSwitch.setChecked(on);
    nightSwitch.setEnabled(supports && (enabled || on));
    syncing = false;
    nightInfo.setText(
        !online
            ? (on ? "已记住开启设置，等待休眠服务启动" : "先开启自动休眠")
            : !supports
                ? "请结束旧服务并重新启动"
                : on ? (enabled ? parts[7] : "自动休眠已暂停，开关设置已保留") : "仅安卓模式，自动记住开关设置");
    signal(!online);
    tip.setVisibility(tip.getText().length() == 0 ? View.GONE : View.VISIBLE);
    title.setText(!online ? "未启动" : enabled ? "●  运行中" : "已暂停");
    title.setContentDescription(!online ? "本机服务未启动" : enabled ? "自动休眠已开启" : "自动休眠已暂停");
    title.setTextColor(enabled ? green : muted);
    title.setBackground(shape(enabled ? 0xff1c3839 : chip, 24));
    control.setText(!online ? "通过 Shizuku 启动" : enabled ? "暂停休眠" : "开启休眠");
    local.setVisibility(online ? View.GONE : View.VISIBLE);
    boolean ready = "TB323FU".equals(Build.MODEL) && !LocalAdb.busy.get() && !Boot.instance.pending;
    local.setEnabled(ready);
    control.setEnabled(online || ready);
    localStatus.setText(LocalAdb.status);
    localStatus.setVisibility(online || LocalAdb.status.isEmpty() ? View.GONE : View.VISIBLE);
    fill(control, online ? mint : chip, online ? bg : white);
    styleControl();
    stop.setVisibility(online ? View.VISIBLE : View.GONE);
    for (int i = 0; i < 3; i++) {
      boolean sel = online && parts[1].equals(new String[] {"5", "20", "60"}[i]);
      delays[i].setEnabled(online);
      delays[i].setAlpha(online ? 1f : .5f);
      delays[i].setSelected(sel);
      fill(delays[i], sel ? 0xff423961 : chip, sel ? 0xffd4c6ff : white);
    }
    details =
        online
            ? "已恢复 "
                + parts[3]
                + " 次  ·  "
                + parts[4]
                + (parts[3].equals("0") ? "" : "  ·  上次待机 " + parts[5] + " 秒")
            : "";
    history.setVisibility(online && !parts[3].equals("0") ? View.VISIBLE : View.GONE);
    history.setText(details);
    if (online && !LocalAdb.busy.get()) LocalAdb.status = "";
    if (online && waiting) {
      tip.setText("");
      waiting = false;
    }
  }

  void send(String op) {
    if (worker.isShutdown()) return;
    worker.execute(
        () -> {
          String result = Link.ask(op);
          h.post(() -> render(result));
        });
  }

  final Runnable poll =
      new Runnable() {
        public void run() {
          if (active) {
            navigationStatus();
            send("?");
            h.postDelayed(this, 2200);
          }
        }
      };
  final Shizuku.OnRequestPermissionResultListener grant =
      (id, result) -> {
        if ((id == 27 || id == 28) && result == PackageManager.PERMISSION_GRANTED) {
          if (id == 27 || !online) startLocal();
          else tip.setText(R.string.granted);
        } else tip.setText(R.string.denied);
      };

  @Override
  public void onRequestPermissionsResult(int id, String[] names, int[] grants) {
    super.onRequestPermissionsResult(id, names, grants);
    if (id == NavigationPanel.NOTIFY) {
      if (grants.length > 0
          && grants[0] == PackageManager.PERMISSION_GRANTED
          && navigation != null
          && deck.page == Deck.SHORTCUTS) navigation.startGuard();
      else Toast.makeText(this, "未开启后台保护，快捷键仍可单独使用", Toast.LENGTH_SHORT).show();
      return;
    }
    if (id != LocalPanel.NOTIFY || panel == null) return;
    if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) panel.permitted();
    else Toast.makeText(this, "可用分屏配对，无需通知权限", Toast.LENGTH_LONG).show();
  }

  void startLocal() {
    authorize(true);
  }

  void authorize(boolean manual) {
    try {
      tip.setVisibility(View.VISIBLE);
      if (!Shizuku.pingBinder()) {
        tip.setText(R.string.start_shizuku);
        Intent i = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (i != null) startActivity(i);
        return;
      }
      if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
        Shizuku.requestPermission(manual ? 27 : 28);
        return;
      }
      if (Shizuku.getUid() != 2000) {
        tip.setText(R.string.use_wifi);
        return;
      }
      if (!manual && online) {
        tip.setText(R.string.authorized);
        return;
      }
      waiting = true;
      tip.setText(R.string.starting);
      Boot.instance.launch();
      h.postDelayed(
          () -> {
            if (!online && waiting) tip.setText(R.string.adb_hint);
          },
          8000);
    } catch (Throwable t) {
      tip.setText(R.string.no_shizuku);
    }
  }

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    openNavigation(getIntent());
    Shizuku.addRequestPermissionResultListener(grant);
  }

  @Override
  public void onResume() {
    super.onResume();
    if (resumePair) onPairPermission();
    if (probeResult != null) {
      PaddleProbe.showResult(this, probeResult);
      probeResult = null;
    }
    resumed = new java.lang.ref.WeakReference<>(this);
    NavigationGuard.refresh();
    NavigationGuard.resumeIfRequested(this);
    if (deck.testing()) beforePadTest();
    signal(Bridge.endpoint == null || !Bridge.endpoint.isBinderAlive());
    poll.run();
  }

  @Override
  public void onPause() {
    if (activeProbe != null) activeProbe.stop();
    if (resumed.get() == this) {
      PadNavigation.cancelSpeedEdit();
      resumed.clear();
    }
    h.removeCallbacks(poll);
    signal(false);
    super.onPause();
  }

  @Override
  public void onDestroy() {
    Shizuku.removeRequestPermissionResultListener(grant);
    super.onDestroy();
  }
}
