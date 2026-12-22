package app.local.g9sleep;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.text.*;
import android.view.*;
import android.widget.*;

final class LocalPanel {
  static final int NOTIFY = 512;
  private final Main a;
  private final EditText connect, pair, code;
  private final AlertDialog dialog;
  private int cp, pp;

  LocalPanel(Main activity) {
    a = activity;
    ScrollView scroll = new ScrollView(a);
    LinearLayout p = a.box(null, false);
    scroll.addView(p);
    p.setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(18));
    p.setBackgroundColor(a.card);
    a.txt(p, "本机启动", 21, a.white, true, 0);
    a.txt(
        p,
        "连接可信 Wi-Fi，打开开发者选项里的无线调试。配对会授予本应用 ADB 调试权限，仅用来启动本机 G9 服务。成功后可关闭无线调试。",
        14,
        a.muted,
        false,
        8);
    boolean known = LocalAdb.paired(a);
    connect = field(p, "连接端口 · 无线调试主页，默认自动查找", false);
    if (known) primary(a.btn(a.box(p, true), "已配对，直接启动", v -> submit(false)));
    a.txt(p, known ? "需要重新配对？" : "首次配对", 16, a.white, true, 14);
    a.txt(p, "点下方按钮后进入「无线调试 → 使用配对码配对设备」。保持窗口打开，下拉通知栏，在 G9 通知里回复 6 位配对码。", 14, a.muted, false, 6);
    Button notify = a.btn(a.box(p, true), "通知栏配对", v -> notifyPair());
    if (!known) primary(notify);
    Button more = a.btn(a.box(p, true), "分屏配对 / 手动填写配对端口", null);
    LinearLayout advanced = a.box(p, false);
    advanced.setVisibility(View.GONE);
    more.setOnClickListener(
        v -> {
          advanced.setVisibility(View.VISIBLE);
          v.setVisibility(View.GONE);
          scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        });
    a.txt(advanced, "将设置与本应用分屏。配对端口在配对码弹窗内，与主页端口不同。", 13, a.muted, false, 8);
    pair = field(advanced, "配对端口 · 默认自动查找", false);
    code = field(advanced, "6 位配对码 · 仅分屏填写", true);
    primary(a.btn(a.box(advanced, true), "配对并启动", v -> submit(true)));
    dialog = new AlertDialog.Builder(a).setView(scroll).setNegativeButton("取消", null).create();
    dialog.setOnDismissListener(d -> code.setText(""));
    dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    dialog.setOnShowListener(d -> p.requestFocus());
    p.setFocusableInTouchMode(true);
    dialog.show();
  }

  void primary(Button b) {
    b.setBackground(a.shape(a.mint, 13));
    b.setTextColor(a.bg);
  }

  EditText field(LinearLayout p, String hint, boolean secret) {
    EditText e = new EditText(a);
    e.setHint(hint);
    e.setTextSize(14);
    e.setTextColor(a.white);
    e.setHintTextColor(a.muted);
    e.setInputType(
        InputType.TYPE_CLASS_NUMBER | (secret ? InputType.TYPE_NUMBER_VARIATION_PASSWORD : 0));
    e.setSaveEnabled(false);
    e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    e.setSingleLine(true);
    p.addView(e, new LinearLayout.LayoutParams(-1, a.dp(52)));
    return e;
  }

  boolean ports(boolean pairing) {
    cp = LocalPorts.parse(connect.getText().toString());
    pp = pairing ? LocalPorts.parse(pair.getText().toString()) : 0;
    if (cp < 0 || pp < 0) {
      (cp < 0 ? connect : pair).setError("请只填端口号，或留空");
      return false;
    }
    if (cp != 0 && cp == pp) {
      pair.setError("请核对配对窗口内的端口");
      return false;
    }
    return true;
  }

  void notifyPair() {
    if (!ports(true)) return;
    if (a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
        != PackageManager.PERMISSION_GRANTED) {
      a.requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
      return;
    }
    permitted();
  }

  void permitted() {
    if (!dialog.isShowing()) return;
    dialog.dismiss();
    PairReply.prompt(a, cp, pp);
  }

  void submit(boolean pairing) {
    if (!ports(pairing)) return;
    String value = pairing ? code.getText().toString() : null;
    if (pairing && !LocalAdb.codeValid(value)) {
      code.setError("请输入 6 位数字");
      return;
    }
    dialog.dismiss();
    LocalAdb.start(a, value, pp, cp, () -> a.h.post(() -> a.send("?")));
    a.send("?");
  }
}
