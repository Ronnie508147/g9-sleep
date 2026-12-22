package app.local.g9sleep;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.usb.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

public abstract class LightActivity extends Activity {
  final int mint = 0xff81e9c1,
      white = 0xfff2f6ff,
      muted = 0xffa8b6c9,
      bg = 0xff0c121b,
      card = 0xff162130,
      chip = 0xff26364a,
      amber = 0xffffca88;
  final Handler h = new Handler(Looper.getMainLooper());
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  TextView light, info, back, level;
  SeekBar slider;
  Button minus, plus;

  static String levelLabel(int n) {
    return "Home 亮度     " + n + "%" + (n == 0 ? "   熄灯" : n == 1 ? "   微光" : "");
  }

  void step(int delta) {
    if (busy || pending >= 0 || !activeAndroid) return;
    h.removeCallbacks(saveLevel);
    int value = Math.max(0, Math.min(100, slider.getProgress() + delta));
    slider.setProgress(value);
    level.setText(levelLabel(value));
    requestLamp(100 + value);
  }

  boolean sliding, activeAndroid;

  void syncLevel() {
    int l = getSharedPreferences("home", 0).getInt("last", -1);
    if (!sliding && l >= 0) {
      slider.setProgress(l & 255);
      level.setText(levelLabel(l & 255));
    } else if (l < 0) level.setText(R.string.read_first);
  }

  void mode() {
    String name = "等待连接 G9";
    int color = muted;
    activeAndroid = false;
    for (UsbDevice d : usb.getDeviceList().values()) {
      int v = d.getVendorId(), p = d.getProductId();
      if (Lamp.isPad(v, p, d.getProductName())) {
        name = "安卓模式    /    Android";
        color = 0xff83bbff;
        activeAndroid = true;
        break;
      }
      if (v == 0x045e && p == 0x028e) {
        name = "Xbox 模式    /    XInput";
        color = mint;
      }
      if (v == 0x054c && p == 0x0ce6) {
        name = "DS5 模式    /    PlayStation";
        color = white;
      }
    }
    String value = "●   " + name;
    if (!value.contentEquals(info.getText())) {
      info.setText(value);
      info.setTextColor(color);
    }
    slider.setEnabled(
        activeAndroid
            && !busy
            && pending < 0
            && getSharedPreferences("home", 0).contains("backup"));
    minus.setEnabled(slider.isEnabled());
    plus.setEnabled(slider.isEnabled());
    if (!activeAndroid && !busy) level.setText(R.string.mode_hint);
    else if (!busy && !sliding && !h.hasCallbacks(saveLevel)) syncLevel();
  }

  final Runnable modes =
      new Runnable() {
        public void run() {
          if (active) {
            mode();
            h.postDelayed(this, 450);
          }
        }
      };
  LinearLayout row;
  UsbManager usb;
  boolean active, busy;
  int pending = -1;
  String permissionAction;

  int dp(int x) {
    return Math.round(x * getResources().getDisplayMetrics().density);
  }

  GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  LinearLayout box(LinearLayout p, boolean horizontal) {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    if (p != null) p.addView(v, new LinearLayout.LayoutParams(-1, -2));
    return v;
  }

  TextView txt(LinearLayout p, String s, int size, int color, boolean bold, int top) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setPadding(0, dp(top), 0, 0);
    t.setLineSpacing(dp(2), 1);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    p.addView(t, new LinearLayout.LayoutParams(-1, -2));
    return t;
  }

  Button btn(LinearLayout p, String s, View.OnClickListener click) {
    Button b = new Button(this);
    b.setText(s);
    b.setAllCaps(false);
    b.setTextSize(15);
    b.setTypeface(Typeface.DEFAULT_BOLD);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    b.setPadding(dp(4), 0, dp(4), 0);
    b.setOnClickListener(click);
    b.setTextColor(white);
    b.setBackground(shape(chip, 13));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
    lp.setMargins(0, dp(14), p.getChildCount() > 0 ? 0 : dp(8), 0);
    if (p.getChildCount() > 0)
      ((LinearLayout.LayoutParams) p.getChildAt(p.getChildCount() - 1).getLayoutParams())
              .rightMargin =
          dp(8);
    p.addView(b, lp);
    return b;
  }

  LinearLayout panel() {
    LinearLayout p = box(null, false);
    p.setPadding(dp(20), dp(18), dp(20), dp(22));
    p.setBackground(shape(card, 22));
    row.addView(p);
    return p;
  }

  void reflow(int w) {
    boolean wide = row.getChildCount() > 1 && w >= dp(750);
    row.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    for (int i = 0; i < row.getChildCount(); i++) {
      LinearLayout.LayoutParams params =
          new LinearLayout.LayoutParams(wide ? 0 : -1, wide ? -1 : -2, wide ? 1 : 0);
      if (i == 1) {
        if (wide) params.leftMargin = dp(16);
        else params.topMargin = dp(14);
      }
      row.getChildAt(i).setLayoutParams(params);
    }
  }

  void ui() {
    ScrollView sc = new ScrollView(this);
    sc.setBackgroundColor(bg);
    sc.setFillViewport(true);
    LinearLayout root = box(null, false);
    sc.addView(root, new FrameLayout.LayoutParams(-1, -2));
    root.setPadding(dp(24), dp(32), dp(24), dp(28));
    sc.setOnApplyWindowInsetsListener(
        (v, ins) -> {
          android.graphics.Insets x =
              ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          int pad = Math.max(dp(22), (sc.getWidth() - dp(1024)) / 2);
          root.setPadding(x.left + pad, x.top + dp(18), x.right + pad, x.bottom + dp(22));
          return ins;
        });
    txt(root, "Y700   /   G9  2026", 13, mint, true, 0).setLetterSpacing(.09f);
    txt(root, getString(R.string.app_name), 29, white, true, 5);
    info = txt(root, "正在检查手柄…", 19, muted, true, 4);
    info.setPadding(0, dp(4), 0, dp(18));
    row = box(root, true);
    LinearLayout q = panel();
    txt(q, "基础功能   /   无需 Shizuku", 14, mint, true, 0);
    txt(q, "Home 标志灯", 21, white, true, 6);
    int l = getSharedPreferences("home", 0).getInt("last", -1);
    light =
        txt(
            q,
            l < 0
                ? "首次读取会自动备份原值"
                : l == 0
                    ? "上次设置 0%  ·  手柄回报 "
                        + (getSharedPreferences("home", 0).getInt("raw", 1) & 255)
                        + "%"
                    : "上次设置  ·  " + Lamp.label(l),
            15,
            mint,
            false,
            6);
    level = txt(q, "Home 亮度", 14, white, true, 10);
    slider = new SeekBar(this);
    slider.setMax(100);
    slider.setMin(0);
    slider.setKeyProgressIncrement(1);
    LinearLayout adjust = box(q, true);
    minus = btn(adjust, "−", v -> step(-1));
    minus.setContentDescription("亮度降低百分之一");
    minus.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
    adjust.addView(slider, new LinearLayout.LayoutParams(0, dp(44), 1));
    plus = btn(adjust, "+", v -> step(1));
    plus.setContentDescription("亮度提高百分之一");
    plus.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
    slider.setContentDescription("Home 灯亮度，0 为熄灯");
    syncLevel();
    slider.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) {
            sliding = true;
          }

          public void onProgressChanged(SeekBar b, int n, boolean user) {
            if (user) {
              level.setText(levelLabel(n));
              if (!sliding) {
                h.removeCallbacks(saveLevel);
                h.postDelayed(saveLevel, 450);
              }
            }
          }

          public void onStopTrackingTouch(SeekBar b) {
            sliding = false;
            h.removeCallbacks(saveLevel);
            requestLamp(100 + b.getProgress());
          }
        });
    LinearLayout lamps = box(q, true);
    btn(lamps, "读取", v -> requestLamp(0));
    Button dim = btn(lamps, "熄灯", v -> requestLamp(1));
    dim.setBackground(shape(0xff344e62, 13));
    btn(lamps, "恢复原值", v -> requestLamp(2));
    back = txt(q, "", 13, muted, false, 12);
    backup();
    txt(q, "设置保存在手柄。0% 会隐藏切换模式的闪灯提示，可在上方查看当前模式。", 13, muted, false, 8);
    txt(root, "按住视图键和菜单键 2 秒切换模式。安卓 → Xbox → DS5 → 安卓", 14, muted, false, 14);
    addAdvanced(root);
    root.addOnLayoutChangeListener(
        (v, a, b, c, d, e, f, g, j) -> {
          if (c - a != g - e) reflow(c - a);
        });
    reflow(getResources().getDisplayMetrics().widthPixels);
    setContentView(sc);
  }

  void backup() {
    int b = getSharedPreferences("home", 0).getInt("backup", -1);
    back.setText(b < 0 ? "原值尚未备份" : "原始备份  ·  " + Lamp.label(b));
  }

  final BroadcastReceiver notifyUsb =
      new BroadcastReceiver() {
        public void onReceive(Context ctx, Intent i) {
          if (pending < 0) return;
          int op = pending;
          pending = -1;
          UsbDevice d = Lamp.pad(usb);
          if (d != null && usb.hasPermission(d)) requestLamp(op);
          else light.setText(R.string.usb_denied);
        }
      };
  final Runnable saveLevel = () -> requestLamp(100 + slider.getProgress());

  void requestLamp(int op) {
    if (isDestroyed() || busy || pending >= 0) return;
    h.removeCallbacks(saveLevel);
    UsbDevice d = Lamp.pad(usb);
    if (d == null) {
      light.setText(R.string.android_mode);
      return;
    }
    if (!usb.hasPermission(d)) {
      pending = op;
      PendingIntent p =
          PendingIntent.getBroadcast(
              this,
              4,
              new Intent(permissionAction).setPackage(getPackageName()),
              PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
      usb.requestPermission(d, p);
      light.setText(R.string.allow_usb);
      return;
    }
    busy = true;
    light.setText(R.string.reading);
    worker.execute(
        () -> {
          try {
            String msg = new Lamp().apply(this, usb, d, op);
            h.post(
                () -> {
                  busy = false;
                  light.setText(msg);
                  backup();
                  syncLevel();
                });
          } catch (Exception e) {
            h.post(
                () -> {
                  busy = false;
                  light.setText(getString(R.string.failed, e.getMessage()));
                  backup();
                });
          }
        });
  }

  void addAdvanced(LinearLayout root) {}

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    usb = getSystemService(UsbManager.class);
    permissionAction = getPackageName() + ".USB";
    registerReceiver(notifyUsb, new IntentFilter(permissionAction), RECEIVER_NOT_EXPORTED);
    ui();
  }

  @Override
  public void onResume() {
    super.onResume();
    active = true;
    modes.run();
  }

  @Override
  public void onPause() {
    active = false;
    h.removeCallbacks(modes);
    h.removeCallbacks(saveLevel);
    super.onPause();
  }

  @Override
  public void onDestroy() {
    unregisterReceiver(notifyUsb);
    worker.shutdown();
    h.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
