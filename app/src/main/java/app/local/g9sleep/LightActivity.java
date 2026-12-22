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
  final int mint = 0xffb8a6ff,
      green = 0xff80eacb,
      white = 0xfff6f5ff,
      muted = 0xffb2b6cf,
      bg = 0xff0d0f19,
      card = 0xff191c2b,
      chip = 0xff2a2e43,
      amber = 0xffffce98;
  TextView connection;
  private Dialog popup;

  boolean advanced() {
    return false;
  }

  void weight(View v) {
    v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
  }

  void size(View v, int w, int ht) {
    v.setLayoutParams(new LinearLayout.LayoutParams(w, ht));
  }

  void top(View v, int n) {
    ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin = dp(n);
  }

  void rule(LinearLayout p) {
    View bar = new View(this);
    bar.setBackgroundColor(0xff32364a);
    p.addView(bar, new LinearLayout.LayoutParams(-1, dp(1)));
    top(bar, 18);
  }

  GradientDrawable surface(int color, int radius) {
    GradientDrawable d = shape(color, radius);
    d.setStroke(Math.max(1, dp(1)), 0xff2d3044);
    return d;
  }

  void fill(Button b, int color, int text) {
    b.setTextColor(text);
    b.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x338c84ff), shape(color, 13), null));
  }

  Drawable icon(int resource, int tint, int side) {
    Drawable d = getDrawable(resource).mutate();
    d.setTint(tint);
    d.setBounds(0, 0, dp(side), dp(side));
    return d;
  }

  void adorn(TextView t, int resource, int tint, int side) {
    t.setCompoundDrawables(icon(resource, tint, side), null, null, null);
    t.setCompoundDrawablePadding(dp(8));
  }

  LinearLayout heading(LinearLayout parent, int mark, String name) {
    LinearLayout head = box(parent, true);
    head.setGravity(Gravity.CENTER_VERTICAL);
    TextView text = txt(head, name, 19, white, true, 0);
    weight(text);
    adorn(text, mark, mint, 24);
    head.setMinimumHeight(dp(44));
    return head;
  }

  private void toolbar(LinearLayout root) {
    LinearLayout bar = box(root, true);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.icon);
    bar.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));
    TextView app = txt(bar, getString(R.string.app_name), 23, white, true, 0);
    app.setPadding(dp(11), 0, 0, 0);
    weight(app);
    Button guide = btn(bar, "使用指南", v -> guide(0));
    size(guide, -2, dp(48));
    guide.setPadding(dp(12), 0, dp(12), 0);
    guide.setTextSize(14);
    fill(guide, Color.TRANSPARENT, muted);
    adorn(guide, R.drawable.ic_guide, muted, 18);
    if (advanced()) {
      ImageButton options = new ImageButton(this);
      options.setImageDrawable(icon(R.drawable.ic_gear, white, 22));
      options.setContentDescription("设置");
      options.setBackground(
          new RippleDrawable(
              android.content.res.ColorStateList.valueOf(0x33b8a6ff), surface(card, 16), null));
      bar.addView(options, new LinearLayout.LayoutParams(dp(48), dp(48)));
      options.setOnClickListener(v -> options());
    }
    bar.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          boolean narrow = r - l < dp(480);
          String title = narrow ? "" : "使用指南";
          if (!guide.getText().toString().equals(title)) {
            guide.setText(title);
            guide.setContentDescription("使用指南");
            guide.setCompoundDrawablePadding(narrow ? 0 : dp(8));
          }
        });
  }

  String version() {
    try {
      return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (Exception ignored) {
      return "";
    }
  }

  void options() {}

  void sheet(LinearLayout layout) {
    ScrollView scroll = new ScrollView(this);
    scroll.addView(layout);
    scroll.setVerticalScrollBarEnabled(false);
    popup = new Dialog(this, R.style.G9Popup);
    popup.requestWindowFeature(Window.FEATURE_NO_TITLE);
    popup.setContentView(scroll);
    popup.setCanceledOnTouchOutside(false);
    popup.getWindow().setDimAmount(.69f);
    popup.show();
    popup
        .getWindow()
        .setLayout(
            Math.min(
                dp(490),
                getWindow().getDecorView().getWidth() > 0
                    ? getWindow().getDecorView().getWidth() - dp(32)
                    : getResources().getDisplayMetrics().widthPixels - dp(32)),
            -2);
  }

  void closeSheet() {
    if (popup != null) popup.dismiss();
  }

  void guide(int page) {
    LinearLayout content = box(null, false);
    content.setPadding(dp(24), dp(18), dp(24), dp(24));
    LinearLayout bar = box(content, true);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    TextView count = txt(bar, "", 14, mint, true, 0);
    weight(count);
    Runnable done =
        () -> {
          getSharedPreferences("guide", 0).edit().putBoolean("seen", true).apply();
          closeSheet();
        };
    Button skip = btn(bar, "跳过", v -> done.run());
    size(skip, dp(64), dp(48));
    fill(skip, Color.TRANSPARENT, muted);
    NightScene art = new NightScene(this, false);
    content.addView(art, new LinearLayout.LayoutParams(-1, dp(134)));
    top(art, 4);
    TextView title = txt(content, "", 23, white, true, 18);
    TextView desc = txt(content, "", 15, muted, false, 8);
    desc.setLineSpacing(dp(4), 1);
    desc.setMinLines(3);
    LinearLayout nav = box(content, true);
    Button prev = btn(nav, "上一步", null), next = btn(nav, "下一步", null);
    fill(next, mint, bg);
    int pages = advanced() ? 3 : 2;
    String[] labels = {"连接你的 G9", "把 Home 灯调到合适的亮度", "让手柄跟着屏幕休眠"};
    String[] instructions = {
      "接好手柄，确认首页显示「安卓模式」。同时按住视图键和菜单键约 2 秒，可在安卓、Xbox 和 DS5 三种模式间切换。",
      "点「读取」并允许访问 USB，首次读取会备份原值。拖动滑杆，松手后生效。0% 会熄灯，1% 是微光。调灯无需启动后台服务。",
      "在 Y700 五代上打开无线调试，点「本机启动」完成配对。启动后可关闭调试。休眠时两个 USB 口会一起暂停数据，亮屏后恢复。只调灯可跳过此设置。"
    };
    class Flow {
      int index;

      void show(int i) {
        index = i;
        art.page(i);
        count.setText(getString(R.string.guide_progress, i + 1, pages));
        title.setText(labels[i]);
        desc.setText(instructions[i]);
        prev.setVisibility(i == 0 ? View.GONE : View.VISIBLE);
        skip.setVisibility(i == pages - 1 ? View.INVISIBLE : View.VISIBLE);
        next.setText(i == pages - 1 ? "开始使用" : "下一步");
        if (art.isAttachedToWindow()) {
          ((ScrollView) content.getParent()).scrollTo(0, 0);
          title.setAccessibilityPaneTitle(labels[i]);
        }
      }
    }
    Flow flow = new Flow();
    flow.show(page);
    prev.setOnClickListener(v -> flow.show(Math.max(0, flow.index - 1)));
    next.setOnClickListener(
        v -> {
          if (flow.index == pages - 1) done.run();
          else flow.show(flow.index + 1);
        });
    sheet(content);
    popup.setOnCancelListener(
        d -> getSharedPreferences("guide", 0).edit().putBoolean("seen", true).apply());
  }

  void banner(LinearLayout root) {
    FrameLayout hero = new FrameLayout(this);
    hero.addView(new NightScene(this, true), new FrameLayout.LayoutParams(-1, -1));
    LinearLayout copy = box(null, false);
    copy.setGravity(Gravity.CENTER_VERTICAL);
    copy.setPadding(dp(24), dp(15), dp(16), dp(15));
    connection = txt(copy, "正在检测手柄", 13, green, true, 0);
    info = txt(copy, "正在连接…", 26, white, true, 6);
    txt(copy, "同时按住视图键和菜单键 2 秒切换模式", 13, 0xffd0cfe8, false, 5);
    hero.addView(copy, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
    int sceneHeight =
        dp(144)
            + dp(Math.round(Math.max(0, getResources().getConfiguration().fontScale - 1) * 120));
    root.addView(hero, new LinearLayout.LayoutParams(-1, sceneHeight));
    top(hero, 16);
  }

  final Handler h = new Handler(Looper.getMainLooper());
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  TextView light, info, back, level;
  SeekBar slider;
  Button minus, plus, read, dim, undo;

  static String levelLabel(int n) {
    return n + "%";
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
    } else if (l < 0) level.setText("—");
  }

  void mode() {
    String name = "等待连接 G9";
    int color = muted;
    activeAndroid = false;
    for (UsbDevice d : usb.getDeviceList().values()) {
      int v = d.getVendorId(), p = d.getProductId();
      if (Lamp.isPad(v, p, d.getProductName())) {
        name = "安卓模式";
        color = green;
        activeAndroid = true;
        break;
      }
      if (v == 0x045e && p == 0x028e) {
        name = "Xbox 模式";
        color = mint;
      }
      if (v == 0x054c && p == 0x0ce6) {
        name = "DS5 模式";
        color = white;
      }
    }
    String value = name;
    if (!value.contentEquals(info.getText())) {
      info.setText(value);
      connection.setText(
          activeAndroid ? "●   G9  2026    ·    已连接" : color == muted ? "●   未连接" : "●   已识别手柄");
      connection.setTextColor(color == muted ? 0xffc3c3db : color);
    }
    slider.setEnabled(
        activeAndroid
            && !busy
            && pending < 0
            && getSharedPreferences("home", 0).contains("backup"));
    minus.setEnabled(slider.isEnabled());
    plus.setEnabled(slider.isEnabled());
    if (!activeAndroid && !busy) level.setText("—");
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
    fill(b, chip, white);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
    lp.setMargins(0, dp(14), 0, 0);
    if (p.getChildCount() > 0)
      ((LinearLayout.LayoutParams) p.getChildAt(p.getChildCount() - 1).getLayoutParams())
              .rightMargin =
          dp(8);
    p.addView(b, lp);
    return b;
  }

  LinearLayout panel() {
    LinearLayout p = box(null, false);
    p.setPadding(dp(22), dp(18), dp(22), dp(20));
    p.setBackground(surface(card, 22));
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
    sc.setVerticalScrollBarEnabled(false);
    LinearLayout root = box(null, false);
    sc.addView(root, new FrameLayout.LayoutParams(-1, -2));
    root.setPadding(dp(24), dp(32), dp(24), dp(28));
    sc.setOnApplyWindowInsetsListener(
        (v, ins) -> {
          Insets x =
              ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          int pad =
              Math.max(
                  dp(18),
                  (getWindowManager().getCurrentWindowMetrics().getBounds().width()
                          - dp(advanced() ? 1024 : 720))
                      / 2);
          root.setPadding(x.left + pad, x.top + dp(12), x.right + pad, x.bottom + dp(14));
          return ins;
        });
    toolbar(root);
    banner(root);
    row = box(root, true);
    top(row, 18);
    LinearLayout q = panel();
    LinearLayout head = heading(q, R.drawable.ic_sun, "Home 标志灯");
    level = txt(head, "—", 32, mint, true, 0);
    size(level, -2, -2);
    slider = new SeekBar(this);
    slider.setMax(100);
    GradientDrawable rail = shape(0xff383d56, 4);
    rail.setSize(dp(180), dp(6));
    GradientDrawable value = shape(mint, 4);
    value.setSize(dp(180), dp(6));
    LayerDrawable track =
        new LayerDrawable(
            new Drawable[] {rail, new ClipDrawable(value, Gravity.START, ClipDrawable.HORIZONTAL)});
    track.setId(0, android.R.id.background);
    track.setId(1, android.R.id.progress);
    for (int layer = 0; layer < 2; layer++) {
      track.setLayerHeight(layer, dp(6));
      track.setLayerGravity(layer, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
    }
    slider.setSplitTrack(false);
    slider.setProgressDrawable(track);
    GradientDrawable dot = shape(0xffded6ff, 12);
    dot.setSize(dp(18), dp(18));
    dot.setStroke(dp(2), mint);
    slider.setThumb(dot);
    slider.setMin(0);
    slider.setKeyProgressIncrement(1);
    slider.setProgressTintList(android.content.res.ColorStateList.valueOf(mint));
    slider.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff41445f));
    slider.setThumbTintList(android.content.res.ColorStateList.valueOf(0xffd4caff));
    LinearLayout adjust = box(q, true);
    top(adjust, 16);
    minus = btn(adjust, "−", v -> step(-1));
    minus.setTextSize(22);
    minus.setContentDescription("亮度降低百分之一");
    size(minus, dp(48), dp(48));
    adjust.addView(slider, new LinearLayout.LayoutParams(0, dp(48), 1));
    plus = btn(adjust, "+", v -> step(1));
    plus.setTextSize(22);
    plus.setContentDescription("亮度提高百分之一");
    size(plus, dp(48), dp(48));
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
    read = btn(lamps, "读取", v -> requestLamp(0));
    dim = btn(lamps, "熄灯", v -> requestLamp(1));
    undo = btn(lamps, "恢复原值", v -> requestLamp(2));
    lamps.addOnLayoutChangeListener(
        (v, a, b, c, d, e, f, g, j) -> {
          if (c - a != g - e) lampButtons();
        });
    rule(q);
    int l = getSharedPreferences("home", 0).getInt("last", -1);
    light =
        txt(
            q,
            l < 0
                ? "先点「读取」备份手柄灯光"
                : l == 0
                    ? "上次设置 0%  ·  手柄回报 "
                        + (getSharedPreferences("home", 0).getInt("raw", 1) & 255)
                        + "%"
                    : "上次设置  ·  " + Lamp.label(l),
            14,
            white,
            false,
            16);
    back = txt(q, "", 13, muted, false, 8);
    backup();
    adorn(back, R.drawable.ic_backup, muted, 16);
    txt(q, "0% 熄灯，1% 微光。熄灯后可在上方查看模式。", 13, muted, false, 9);
    addAdvanced(root);
    row.addOnLayoutChangeListener(
        (v, a, b, c, d, e, f, g, j) -> {
          if (c - a != g - e) reflow(c - a);
        });
    reflow(getResources().getDisplayMetrics().widthPixels);
    setContentView(sc);
    if (!getSharedPreferences("guide", 0).getBoolean("seen", false)) guide(0);
  }

  void action(Button button, int resource, int tint) {
    int width = button.getWidth();
    int groupWidth =
        (int) Math.ceil(button.getPaint().measureText(button.getText().toString())) + dp(26);
    if (resource == 0 || width < groupWidth + dp(14)) {
      button.setCompoundDrawables(null, null, null, null);
      button.setGravity(Gravity.CENTER);
      button.setPadding(dp(4), 0, dp(4), 0);
    } else {
      adorn(button, resource, tint, 18);
      button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      button.setPadding((width - groupWidth) / 2, 0, 0, 0);
    }
  }

  void lampButtons() {
    boolean fresh = !getSharedPreferences("home", 0).contains("backup");
    fill(read, fresh ? mint : chip, fresh ? bg : white);
    fill(dim, fresh ? chip : mint, fresh ? white : bg);
    action(read, R.drawable.ic_read, fresh ? bg : white);
    action(dim, R.drawable.ic_off, fresh ? white : bg);
    action(undo, R.drawable.ic_undo, white);
  }

  void backup() {
    lampButtons();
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
    closeSheet();
    unregisterReceiver(notifyUsb);
    worker.shutdown();
    h.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
