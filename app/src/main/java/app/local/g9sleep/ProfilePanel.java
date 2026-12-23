package app.local.g9sleep;

import static app.local.g9sleep.Controller.Item.*;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.*;
import app.local.g9sleep.Controller.Item;
import java.io.IOException;
import java.util.*;

final class ProfilePanel {
  private final SettingsPanel panel;
  private final LightActivity a;
  private final SharedPreferences store;
  private final Map<Item, int[]> live;

  ProfilePanel(SettingsPanel panel, LightActivity a, Map<Item, int[]> live) {
    this.panel = panel;
    this.a = a;
    this.live = live;
    store = a.getSharedPreferences("padProfiles", 0);
  }

  void show(LinearLayout left) {
    a.heading(left, R.drawable.ic_backup, "我的配置");
    a.txt(left, "把手柄当前的 13 项设置存到本机，切换前先核对差异。", 14, a.muted, false, 5);
    Button create =
        a.btn(
            a.box(left, true),
            "＋  保存为新配置",
            v -> {
              if (ready()) nameDialog(null);
            });
    a.fill(create, 0xff383253, 0xffdfd8ff);
    Set<String> names = new TreeSet<>(store.getAll().keySet());
    if (names.isEmpty()) {
      LinearLayout info = a.box(left, false);
      a.top(info, 18);
      info.setBackground(a.shape(0xff232638, 15));
      info.setPadding(a.dp(17), a.dp(18), a.dp(17), a.dp(18));
      a.txt(info, "先保存一套日常配置", 16, a.white, true, 0);
      a.txt(info, "调整震动、摇杆或背键并应用后，再存为「赛车」或「射击」。以后点配置名即可切换。", 14, a.muted, false, 9);
    }
    for (String name : names) row(left, name);
    a.txt(left, "原有的 12 项备份仍在右上角「备份」中，独立保存。", 13, a.muted, false, 14);
  }

  private void row(LinearLayout left, String name) {
    LinearLayout row = a.box(left, true);
    a.top(row, 10);
    row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout text = a.box(row, false);
    a.weight(text);
    text.setPadding(a.dp(14), a.dp(11), a.dp(8), a.dp(11));
    Map<Item, int[]> saved = null;
    try {
      saved = Profiles.load(store.getString(name, null));
    } catch (IOException ignored) {
    }
    boolean match = saved != null && Profiles.same(live, saved);
    row.setBackground(a.shape(match ? 0xff203635 : 0xff232638, 13));
    TextView title = a.txt(text, name, 16, a.white, true, 0);
    title.setMaxLines(1);
    title.setEllipsize(TextUtils.TruncateAt.END);
    String line =
        saved == null
            ? "配置损坏"
            : SettingsPanel.summary(GRIPS, saved.get(GRIPS))
                + "   ·   "
                + (match ? "当前匹配" : "查看差异");
    a.txt(text, line, 13, match ? a.green : a.muted, false, 3);
    Button apply = a.btn(row, "切换", v -> switchTo(name));
    a.size(apply, a.dp(66), a.dp(42));
    a.top(apply, 0);
    apply.setEnabled(!match && saved != null);
    apply.setAlpha(apply.isEnabled() ? 1f : .45f);
    a.fill(apply, 0xff383253, 0xffdfd8ff);
    text.setOnClickListener(v -> switchTo(name));
    text.setFocusable(true);
    Button more = a.btn(row, "•••", v -> manage(name));
    more.setContentDescription("管理配置 " + name);
    a.size(more, a.dp(44), a.dp(42));
    a.top(more, 0);
    a.fill(more, 0, a.muted);
  }

  private void toast(String s) {
    Toast.makeText(a, s, Toast.LENGTH_LONG).show();
  }

  private boolean ready() {
    if (a.busy || a.deck.panel != panel || !panel.connected()) {
      toast("连接已变化，请刷新");
      return false;
    }
    if (panel.dirty()) {
      toast("请先应用或撤销未保存的预览");
      return false;
    }
    return true;
  }

  private void nameDialog(String old) {
    EditText edit = new EditText(a);
    edit.setSingleLine(true);
    edit.setFilters(new InputFilter[] {new InputFilter.LengthFilter(24)});
    edit.setHint("例如：日常、赛车、射击");
    if (old != null) {
      edit.setText(old);
      edit.selectAll();
    }
    LinearLayout box = a.box(null, false);
    box.setPadding(a.dp(22), a.dp(10), a.dp(22), 0);
    box.addView(edit, new LinearLayout.LayoutParams(-1, -2));
    AlertDialog d =
        new AlertDialog.Builder(a)
            .setTitle(old == null ? "保存当前手柄配置" : "重命名配置")
            .setView(box)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", null)
            .create();
    d.show();
    d.getButton(AlertDialog.BUTTON_POSITIVE)
        .setOnClickListener(
            v -> {
              try {
                String name =
                    Profiles.name(edit.getText().toString(), store.getAll().keySet(), old);
                if (!ready()) return;
                if (old == null) {
                  d.dismiss();
                  panel.batch(null, name);
                } else {
                  String data = store.getString(old, null);
                  if (data == null) throw new IOException("原配置已不存在");
                  store.edit().remove(old).putString(name, data).apply();
                  d.dismiss();
                  panel.draw();
                }
              } catch (IOException e) {
                edit.setError(e.getMessage());
              }
            });
  }

  private void manage(String name) {
    if (!ready()) return;
    new AlertDialog.Builder(a)
        .setTitle(name)
        .setItems(
            new String[] {"用当前手柄设置更新", "重命名", "删除配置"},
            (d, i) -> {
              if (i == 1) {
                nameDialog(name);
                return;
              }
              boolean update = i == 0;
              new AlertDialog.Builder(a)
                  .setTitle((update ? "更新" : "删除") + "「" + name + "」？")
                  .setMessage(update ? "重新读取手柄，替换这套本地配置。" : "仅删除这套本地配置，手柄设置不变。")
                  .setNegativeButton("取消", null)
                  .setPositiveButton(
                      update ? "更新" : "删除",
                      (x, y) -> {
                        if (!ready()) return;
                        if (update) panel.batch(null, name);
                        else {
                          store.edit().remove(name).apply();
                          panel.draw();
                        }
                      })
                  .show();
            })
        .setNegativeButton("取消", null)
        .show();
  }

  private void switchTo(String name) {
    if (!ready()) return;
    try {
      Map<Item, int[]> saved = Profiles.load(store.getString(name, null));
      Map<Item, int[]> dest = Profiles.plan(live, saved);
      List<Item> changed = PadBackup.changes(live, dest);
      String warning = Profiles.ambiguousHome(saved) ? "Home 的 0% 和 1% 无法区分，将保留当前灯光。\n" : "";
      if (changed.isEmpty()) {
        toast(warning.isEmpty() ? "当前配置已匹配，无需写入" : warning + "其他设置均已匹配，无需写入");
        return;
      }
      StringBuilder msg = new StringBuilder();
      for (Item k : changed)
        msg.append(k.title)
            .append("　")
            .append(panel.detail(k, live.get(k)))
            .append(" → ")
            .append(panel.detail(k, dest.get(k)))
            .append("\n");
      new AlertDialog.Builder(a)
          .setTitle("切换到「" + name + "」？")
          .setMessage(msg + "\n" + warning + "仅写入以上 " + changed.size() + " 项。请保持亮屏和连接，中断可能导致部分生效。")
          .setNegativeButton("取消", null)
          .setPositiveButton(
              "确认切换",
              (d, w) -> {
                if (ready()) panel.batch(dest, name);
              })
          .show();
    } catch (IOException e) {
      toast(e.getMessage());
    }
  }
}
