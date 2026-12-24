package app.local.g9sleep;

import static app.local.g9sleep.Controller.Item.*;

import android.content.*;
import android.graphics.*;
import android.hardware.usb.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** One navigation surface for the dashboard, editors and live diagnostics. */
final class Deck {
  static final int PROFILES = 5, SHORTCUTS = 6, MOUSE = 7;
  static final String[] NAMES = {"设备概览", "灯光管理", "摇杆与扳机", "按键映射", "手柄测试", "震动与配置", "返回与桌面", "手柄鼠标"};
  static final int[] ICONS = {
    R.drawable.ic_home,
    R.drawable.ic_sun,
    R.drawable.ic_sticks,
    R.drawable.ic_map,
    R.drawable.ic_gamepad,
    R.drawable.ic_vibration,
    R.drawable.ic_navigation,
    R.drawable.ic_mouse
  };
  final LightActivity a;
  final LinearLayout shell, side, main, home, body;
  final ScrollView content;
  final Button[] nav = new Button[NAMES.length];
  final TextView heading, mode;
  final Button reload, backup;
  final ScrollView rail;
  final OnBackInvokedCallback back = () -> go(0);
  PadTest test;
  VibrationTest vibration;

  void clearVibration() {
    if (vibration != null) vibration.stop();
    vibration = null;
  }

  SettingsPanel panel;
  private boolean selectTrigger, compactRail;
  boolean wide, registered, readOnResume;
  int page;
  private String modeLabel = "";
  private int tint;

  Deck(LightActivity a) {
    this.a = a;
    shell = a.box(null, true);
    shell.setBackgroundColor(a.bg);
    rail = new ScrollView(a);
    rail.setFillViewport(true);
    rail.setVerticalScrollBarEnabled(false);
    rail.setBackgroundColor(0xff151725);
    side = a.box(null, false);
    rail.addView(side);
    shell.addView(rail);
    main = a.box(shell, false);
    LinearLayout bar = a.box(main, true);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    heading = a.txt(bar, NAMES[0], 24, a.white, true, 0);
    a.weight(heading);
    mode = a.txt(bar, "", 13, a.green, true, 0);
    a.size(mode, -2, -2);
    backup =
        a.btn(
            bar,
            "备份",
            v -> {
              if (!a.busy && panel != null) panel.backups();
            });
    a.size(backup, -2, dp(42));
    backup.setPadding(dp(12), 0, dp(12), 0);
    backup.setTextSize(14);
    a.adorn(backup, R.drawable.ic_backup, a.white, 16);
    reload = a.btn(bar, "刷新", v -> refresh());
    a.size(reload, -2, dp(42));
    reload.setPadding(dp(12), 0, dp(12), 0);
    reload.setTextSize(14);
    bar.setMinimumHeight(dp(48));
    a.top(bar, 6);
    content = new ScrollView(a);
    content.setVerticalScrollBarEnabled(false);
    main.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    a.top(content, 10);
    LinearLayout pages = a.box(null, false);
    content.addView(pages);
    home = a.box(pages, false);
    body = a.box(pages, false);
    body.setVisibility(View.GONE);
  }

  int dp(int n) {
    return a.dp(n);
  }

  void attach() {
    shell.setOnApplyWindowInsetsListener(
        (v, ins) -> {
          Insets x =
              ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          shell.setPadding(x.left, x.top, x.right, x.bottom);
          return ins;
        });
    shell.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> resize(r - l, b - t));
    Rect bounds = a.getWindowManager().getCurrentWindowMetrics().getBounds();
    resize(bounds.width(), bounds.height());
    a.setContentView(shell);
  }

  private void resize(int w, int h) {
    boolean landscape = w >= dp(940);
    // Keep the footer visible on landscape tablets without reducing tap targets below 48 dp.
    boolean compact = landscape && a.advanced() && h < dp(760);
    if (nav[0] != null && wide == landscape && compactRail == compact) return;
    compactRail = compact;
    wide = landscape;
    shell.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    a.size(rail, wide ? dp(186) : -1, wide ? -1 : -2);
    main.setLayoutParams(new LinearLayout.LayoutParams(wide ? 0 : -1, wide ? -1 : 0, 1));
    int margin = dp(wide ? 22 : 14);
    main.setPadding(margin, dp(5), margin, dp(10));
    side.removeAllViews();
    side.setPadding(
        dp(wide ? 14 : 6),
        dp(compactRail ? 8 : wide ? 18 : 5),
        dp(wide ? 14 : 6),
        dp(compactRail ? 6 : wide ? 12 : 5));
    if (wide) {
      LinearLayout logo = a.box(side, true);
      logo.setGravity(Gravity.CENTER_VERTICAL);
      ImageView image = new ImageView(a);
      image.setImageResource(R.drawable.icon);
      logo.addView(image, new LinearLayout.LayoutParams(dp(42), dp(42)));
      LinearLayout copy = a.box(logo, false);
      a.weight(copy);
      copy.setPadding(dp(8), 0, 0, 0);
      a.txt(copy, "G9 手柄助手", 16, a.white, true, 0);
      a.txt(
          copy,
          BuildConfig.READ_ONLY
              ? "只读测试"
              : BuildConfig.DESIGN_PREVIEW
                  ? BuildConfig.VERSION_NAME + "  预览版"
                  : compactRail
                      ? BuildConfig.VERSION_NAME
                      : BuildConfig.VERSION_NAME + (a.advanced() ? "  进阶版" : "  基础版"),
          12,
          a.muted,
          false,
          2);
      a.rule(side);
      if (compactRail) a.top(side.getChildAt(side.getChildCount() - 1), 9);
    }
    LinearLayout n = a.box(side, !wide);
    a.top(n, compactRail ? 8 : wide ? 14 : 0);
    for (int i : new int[] {0, 1, 2, 3, PROFILES, 4}) {
      final int k = i;
      nav[i] = entry(n, NAMES[i], ICONS[i], v -> go(k));
    }
    if (a.advanced()) {
      nav[SHORTCUTS] = entry(n, NAMES[SHORTCUTS], ICONS[SHORTCUTS], v -> go(SHORTCUTS));
      if (wide) nav[MOUSE] = entry(n, NAMES[MOUSE], ICONS[MOUSE], v -> go(MOUSE));
    }
    if (wide) side.addView(new Space(a), new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout links = a.box(side, !wide);
    if (!wide && a.advanced())
      nav[MOUSE] = entry(links, NAMES[MOUSE], ICONS[MOUSE], v -> go(MOUSE));
    if (BuildConfig.DESIGN_PREVIEW) entry(links, "智能休眠", R.drawable.ic_moon, v -> sleepApp());
    if (a.advanced()) entry(links, "休眠与连接", R.drawable.ic_gear, v -> a.options());
    entry(links, "使用指南", R.drawable.ic_guide, v -> a.guide(0));
    Button support = entry(links, "支持作者", R.drawable.ic_support, v -> supportAuthor());
    support.setContentDescription("支持作者，打开 B 站个人主页，充电自愿，所有功能免费");
    support.setTooltipText("前往 B 站主页 · 自愿充电，所有功能免费");
    if (wide) {
      support.setCompoundDrawables(
          a.icon(R.drawable.ic_support, 0xffffa4bd, 20),
          null,
          a.icon(R.drawable.ic_external, a.muted, 16),
          null);
      support.setPadding(dp(14), 0, dp(12), 0);
    }
    style();
  }

  private Button entry(LinearLayout parent, String title, int icon, View.OnClickListener listener) {
    Button b = a.btn(parent, title, listener);
    if (wide) {
      a.size(b, -1, dp(compactRail ? 48 : 50));
      a.top(b, compactRail ? 1 : 5);
      b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      b.setPadding(dp(14), 0, dp(4), 0);
      a.adorn(b, icon, a.muted, 20);
      b.setCompoundDrawablePadding(dp(12));
    } else {
      a.top(b, 0);
      b.setTextSize(13);
      String tag =
          switch (title) {
            case "设备概览" -> "概览";
            case "摇杆与扳机" -> "摇杆";
            case "按键映射" -> "映射";
            case "手柄测试" -> "测试";
            case "返回与桌面" -> "返回";
            case "手柄鼠标" -> "鼠标";
            case "震动与配置" -> "震动";
            case "使用指南" -> "指南";
            case "支持作者" -> "支持作者";
            case "休眠与连接" -> "设置";
            case "智能休眠" -> "休眠";
            default -> "灯光";
          };
      b.setText(tag);
      b.setContentDescription(title);
    }
    if (wide && title.equals("智能休眠")) {
      b.setCompoundDrawables(
          a.icon(icon, a.muted, 20), null, a.icon(R.drawable.ic_next, a.muted, 15), null);
    }
    a.fill(b, Color.TRANSPARENT, a.muted);
    return b;
  }

  private static final String AUTHOR_UID = "185577546";

  private void supportAuthor() {
    // Only open a public profile after a click. No payment URL or account data.
    if (openProfile("bilibili://space/" + AUTHOR_UID, "tv.danmaku.bili")) return;
    if (openProfile("bilibili://space/" + AUTHOR_UID, "tv.danmaku.bilibilihd")) return;
    if (!openProfile("https://space.bilibili.com/" + AUTHOR_UID, null)) {
      Toast.makeText(a, "无法打开主页，请在 B 站搜索 UID " + AUTHOR_UID, Toast.LENGTH_LONG).show();
    }
  }

  private boolean openProfile(String url, String app) {
    try {
      Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
      if (app != null) intent.setPackage(app);
      a.startActivity(intent);
      return true;
    } catch (ActivityNotFoundException | SecurityException unavailable) {
      return false;
    }
  }

  void sleepApp() {
    try {
      a.startActivity(
          new Intent(Intent.ACTION_MAIN)
              .setClassName("app.local.g9sleep", "app.local.g9sleep.Main")
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (ActivityNotFoundException e) {
      Toast.makeText(a, "请先安装进阶版", Toast.LENGTH_SHORT).show();
    }
  }

  private final TextView[] summary = new TextView[4];
  private TextView readStatus;

  void quickLinks(LinearLayout card) {
    LinearLayout header = a.heading(card, R.drawable.ic_gamepad, "配置概览");
    readStatus = a.txt(header, "未读取", 13, a.muted, false, 0);
    a.size(readStatus, -2, -2);
    String[] names = {"两侧灯带", "摇杆范围", "扳机行程", "背键映射"};
    for (int i = 0; i < 4; i++) {
      final int k = new int[] {1, 2, 2, 3}[i];
      LinearLayout line = a.box(card, true);
      line.setMinimumHeight(dp(48));
      line.setGravity(Gravity.CENTER_VERTICAL);
      TextView label = a.txt(line, names[i], 14, a.muted, false, 0);
      a.weight(label);
      TextView status = a.txt(line, "—", 14, a.white, true, 0);
      a.size(status, -2, -2);
      status.setCompoundDrawables(null, null, a.icon(R.drawable.ic_next, a.muted, 16), null);
      status.setCompoundDrawablePadding(dp(7));
      summary[i] = status;
      line.setFocusable(true);
      final boolean trigger = i == 2;
      line.setOnClickListener(
          v -> {
            if (a.busy || a.pending >= 0) return;
            selectTrigger = trigger;
            go(k);
          });
    }
    Button update = a.btn(a.box(card, true), "读取全部配置", v -> a.requestLamp(3));
    a.top(update, 6);
    a.fill(update, a.chip, a.green);
    a.adorn(update, R.drawable.ic_refresh, a.green, 17);
  }

  void snapshot(java.util.Map<Controller.Item, int[]> values) {
    if (readStatus == null) return;
    boolean loaded = values != null && !values.isEmpty();
    readStatus.setText(loaded ? "上次读取" : "未读取");
    readStatus.setTextColor(loaded ? a.green : a.muted);
    if (!loaded) {
      for (TextView t : summary) t.setText("—");
      return;
    }
    Controller.Item[][] rows = {{LEFT, RIGHT}, {LS, RS}, {LT, RT}};
    for (int i = 0; i < 3; i++) {
      Controller.Item x = rows[i][0], y = rows[i][1];
      int[] l = values.get(x), r = values.get(y);
      String left = l == null ? "未知" : SettingsPanel.summary(x, l);
      String right = r == null ? "未知" : SettingsPanel.summary(y, r);
      String line = left.equals(right) ? left : i == 0 ? "左右设置不同" : "左 " + left + "  右 " + right;
      summary[i].setText(line);
    }
    int count = 0, seen = 0;
    for (Controller.Item key : new Controller.Item[] {L4, R4, L5, R5}) {
      int[] v = values.get(key);
      if (v != null) {
        seen++;
        if (v[0] != 0) count++;
      }
    }
    String label = seen == 4 ? count + " / 4 已分配" : "部分不可用";
    summary[3].setText(label);
  }

  private void style() {
    for (int i = 0; i < nav.length; i++) {
      if (nav[i] == null) continue;
      boolean on = page == i;
      a.fill(nav[i], on ? 0xff393253 : 0, on ? 0xffd4caff : a.muted);
      nav[i].setSelected(on);
      if (wide) {
        a.adorn(nav[i], ICONS[i], on ? a.mint : a.muted, 20);
        nav[i].setCompoundDrawablePadding(dp(12));
      }
    }
    heading.setText(NAMES[page]);
    backup.setVisibility(editing() && !BuildConfig.READ_ONLY ? View.VISIBLE : View.GONE);
    reload.setVisibility(page == 0 || page >= SHORTCUTS ? View.GONE : View.VISIBLE);
    reload.setText(page == 4 ? "重置" : "刷新");
    a.adorn(reload, R.drawable.ic_refresh, a.white, 16);
    mode.setVisibility(
        page == 0
                || (!wide
                    && a.getWindowManager().getCurrentWindowMetrics().getBounds().width() < dp(560))
            ? View.GONE
            : View.VISIBLE);
  }

  void mode(String name, int color) {
    if (!modeLabel.equals(name) || tint != color) {
      if (!a.activeAndroid) snapshot(null);
      modeLabel = name;
      tint = color;
      String label = "●   " + name;
      mode.setText(label);
      mode.setTextColor(color);
    }
    if (panel != null && !panel.connected() && !a.busy) {
      panel = null;
      if (editing()) unavailable("手柄连接已变化，请切换至安卓模式后重新读取");
    }
  }

  boolean editing() {
    return (page >= 1 && page <= 3) || page == PROFILES;
  }

  boolean testing() {
    return page == 4 && test != null && a.active;
  }

  void go(int next) {
    if (a.busy || a.pending >= 0 || page == next || (next >= SHORTCUTS && !a.advanced())) return;
    clearVibration();
    if (test != null) {
      test.stop();
      test = null;
    }
    if (next == 0 && registered) {
      a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);
      registered = false;
    }
    if (next != 0 && !registered) {
      a.getOnBackInvokedDispatcher()
          .registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, back);
      registered = true;
    }
    page = next;
    if (page != 2) selectTrigger = false;
    a.h.removeCallbacks(a.saveLevel);
    style();
    body.removeAllViews();
    content.scrollTo(0, 0);
    home.setVisibility(page == 0 ? View.VISIBLE : View.GONE);
    body.setVisibility(page == 0 ? View.GONE : View.VISIBLE);
    if (page == 0) {
      panel = null;
      a.mode();
      return;
    }
    if (page == MOUSE) {
      a.mouse(body);
      return;
    }
    if (page == SHORTCUTS) {
      a.shortcuts(body);
      return;
    }
    if (page == 4) {
      a.beforePadTest();
      test = new PadTest(a, body);
      test.start();
      return;
    }
    if (panel != null && panel.connected()) panel.draw();
    else refresh();
  }

  void refresh() {
    if (testing()) {
      test.reset();
      return;
    }
    if (editing() && !a.busy && a.pending < 0) {
      if (panel != null && panel.dirty()) {
        new android.app.AlertDialog.Builder(a)
            .setTitle("重新读取手柄？")
            .setMessage("未应用的预览将被清除。")
            .setNegativeButton("取消", null)
            .setPositiveButton("刷新", (d, w) -> a.requestLamp(3))
            .show();
      } else a.requestLamp(3);
    }
  }

  void read(UsbDevice device) {
    if (!editing() && (page != 0 || a.advanced())) return;
    if (!a.active) {
      readOnResume = true;
      return;
    }
    if (panel == null || !panel.connected()) panel = new SettingsPanel(a, device);
    if (selectTrigger) {
      panel.selectTrigger();
      selectTrigger = false;
    }
    panel.transfer(null, null);
  }

  void unavailable(String msg) {
    clearVibration();
    if (page == 0) {
      a.light.setText(msg);
      return;
    }
    if (!editing()) return;
    body.removeAllViews();
    LinearLayout p = card(body);
    NightScene scene = new NightScene(a, false);
    p.addView(scene, new LinearLayout.LayoutParams(-1, dp(152)));
    a.txt(p, msg, 18, a.white, true, 18);
    a.txt(p, "长按视图键和菜单键约 2 秒切换模式。手柄测试无需 USB 配置权限。", 14, a.muted, false, 8);
    a.fill(a.btn(a.box(p, true), "读取配置", v -> refresh()), a.mint, a.bg);
  }

  LinearLayout card(LinearLayout parent) {
    LinearLayout p = a.box(parent, false);
    p.setPadding(dp(20), dp(18), dp(20), dp(19));
    p.setBackground(a.surface(a.card, 21));
    return p;
  }

  LinearLayout[] columns(LinearLayout parent) {
    LinearLayout row = a.box(parent, true);
    LinearLayout[] pair = {card(row), card(row)};
    row.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          if (r - l != or - ol) arrange(row, r - l);
        });
    arrange(row, content.getWidth());
    return pair;
  }

  private void arrange(LinearLayout row, int w) {
    boolean split = w >= dp(735);
    row.setOrientation(split ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    for (int i = 0; i < 2; i++) {
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(
              split ? 0 : -1, split ? -1 : -2, split ? (i == 0 ? 1f : 1.13f) : 0);
      if (i == 1) {
        if (split) lp.leftMargin = dp(16);
        else lp.topMargin = dp(14);
      }
      row.getChildAt(i).setLayoutParams(lp);
    }
  }

  void resume() {
    if (test != null) test.start();
    if (readOnResume) {
      readOnResume = false;
      a.requestLamp(3);
    }
  }

  void pause() {
    if (vibration != null) vibration.stop();
    if (test != null) test.stop();
  }
}
