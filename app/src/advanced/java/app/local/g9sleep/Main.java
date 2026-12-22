package app.local.g9sleep;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;

public final class Main extends LightActivity {
  TextView title, state, history, tip;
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
  TextView nightInfo;
  boolean syncing;
  Button control, stop, local;
  LocalPanel panel;
  TextView localStatus;
  Button[] delays = new Button[3];

  @Override
  void addAdvanced(LinearLayout root) {
    LinearLayout p = panel();
    txt(p, "进阶功能   /   USB 自动休眠", 14, mint, true, 0);
    title = txt(p, "正在连接本机服务", 21, white, true, 6);
    state = txt(p, "", 15, muted, false, 6);
    txt(p, "熄屏后等待", 14, muted, true, 15);
    LinearLayout group = box(p, true);
    for (int i = 0; i < 3; i++) {
      final int j = i;
      delays[i] =
          btn(
              group,
              new String[] {"5 秒", "20 秒", "60 秒"}[i],
              v -> send(new String[] {"5", "2", "6"}[j]));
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
    local.setBackground(shape(mint, 13));
    local.setTextColor(bg);
    localStatus = txt(p, "", 14, amber, false, 10);
    control =
        btn(
            actions,
            "连接中",
            v -> {
              if (online) send(enabled ? "0" : "1");
              else startLocal();
            });
    stop = btn(actions, "结束服务", v -> send("x"));
    history = txt(p, "", 13, muted, false, 14);
    nightSwitch = new Switch(this);
    nightSwitch.setText(R.string.night_label);
    nightSwitch.setTextSize(16);
    nightSwitch.setTextColor(white);
    nightSwitch.setEnabled(false);
    p.addView(nightSwitch, new LinearLayout.LayoutParams(-1, dp(50)));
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
    tip = txt(root, "", 14, amber, false, 4);
    txt(root, "两口 USB 数据会一起暂停，另一口已接设备时跳过。按平板电源键恢复。", 14, muted, false, 6);
    Switch auto = new Switch(this);
    auto.setText(R.string.auto_label);
    auto.setTextSize(16);
    auto.setTextColor(white);
    auto.setChecked(Boot.instance.wanted());
    auto.setPadding(0, dp(10), dp(3), dp(5));
    root.addView(auto, new LinearLayout.LayoutParams(-1, dp(52)));
    auto.setOnCheckedChangeListener(
        (v, on) -> {
          Boot.instance.toggle(on);
          if (on && !LocalAdb.paired(this)) authorize(false);
        });
    txt(root, "需已配对且无线调试可用，或 Shizuku 已运行并授权。重启后若无线调试关闭，需手动开启再启动。", 13, muted, false, 0);

    if (!"TB323FU".equals(Build.MODEL)) {
      auto.setEnabled(false);
      auto.setChecked(false);
      control.setEnabled(false);
      local.setEnabled(false);
      tip.setText(R.string.unsupported);
    }
  }

  void render(String s) {
    if (!active) return;
    String[] parts = s.split("[|]");
    online = parts.length >= 6;
    enabled = online && parts[0].equals("1");
    boolean supports = online && parts.length >= 8;
    boolean on = supports ? "1".equals(parts[6]) : Bridge.lampEnabled(this);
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
    title.setText(!online ? "本机服务未启动" : enabled ? "自动休眠已开启" : "自动休眠已暂停");
    title.setTextColor(enabled ? mint : white);
    state.setText(
        !online ? "可用本机无线调试、Shizuku 或电脑 ADB 启动。" : enabled ? "熄屏暂停数据，亮屏自动恢复。" : "手柄保持连接，USB 数据可用。");
    control.setText(!online ? "通过 Shizuku 启动" : enabled ? "暂停休眠" : "开启休眠");
    local.setVisibility(online ? View.GONE : View.VISIBLE);
    boolean ready = "TB323FU".equals(Build.MODEL) && !LocalAdb.busy.get() && !Boot.instance.pending;
    local.setEnabled(ready);
    control.setEnabled(online || ready);
    localStatus.setText(LocalAdb.status);
    localStatus.setVisibility(online || LocalAdb.status.isEmpty() ? View.GONE : View.VISIBLE);
    control.setBackground(shape(online ? mint : chip, 13));
    control.setTextColor(online ? bg : white);
    stop.setVisibility(online ? View.VISIBLE : View.GONE);
    for (int i = 0; i < 3; i++) {
      boolean sel = online && parts[1].equals(new String[] {"5", "20", "60"}[i]);
      delays[i].setEnabled(online);
      delays[i].setAlpha(online ? 1f : .5f);
      delays[i].setTextColor(sel ? mint : white);
      delays[i].setBackground(shape(sel ? 0xff204841 : chip, 13));
    }
    history.setText(
        online
            ? "已恢复 "
                + parts[3]
                + " 次  ·  "
                + parts[4]
                + (parts[3].equals("0") ? "" : "  ·  上次暂停 " + parts[5] + " 秒")
            : "仅在本机运行，无需 Root");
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
    Shizuku.addRequestPermissionResultListener(grant);
  }

  @Override
  public void onResume() {
    super.onResume();
    signal(Bridge.endpoint == null || !Bridge.endpoint.isBinderAlive());
    poll.run();
  }

  @Override
  public void onPause() {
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
