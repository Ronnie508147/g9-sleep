package app.local.g9sleep;

import static android.view.KeyEvent.*;

import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

/** Foreground-only focus ring. Never redirects a key to a newly rebuilt control. */
final class PadMenu {
  private final Deck deck;
  private final MenuInput input = new MenuInput();
  private View cursor;
  private GradientDrawable ring;
  private int device = -1;
  private long hatEvent = -1000;
  private int hatCode;
  static final Object LIGHT_ZONE = new Object();
  private int repeatCode;
  private boolean fromAxis;

  private LightControl light() {
    return cursor != null && cursor.getTag() instanceof LightControl c ? c : null;
  }

  private void stopRepeat() {
    repeatCode = 0;
    deck.a.h.removeCallbacks(repeat);
  }

  private final Runnable repeat =
      new Runnable() {
        public void run() {
          LightControl c = light();
          if (c == null
              || repeatCode == 0
              || InputDevice.getDevice(device) == null
              || !cursor.isShown()
              || !cursor.isAttachedToWindow()
              || !deck.a.hasWindowFocus()
              || deck.a.pointerActive()
              || deck.a.busy) {
            stopRepeat();
            return;
          }
          c.move(repeatCode == KEYCODE_DPAD_LEFT ? -1 : 1);
          deck.a.h.postDelayed(this, 60);
        }
      };

  private void firstLight() {
    for (View v : items(deck.body))
      if (v.getTag() instanceof LightControl) {
        mark(v);
        return;
      }
  }

  private final View.OnLayoutChangeListener resizeRing =
      (v, l, t, r, b, ol, ot, or, ob) -> {
        if (cursor == v && (r - l != or - ol || b - t != ob - ot)) {
          ring.setBounds(0, 0, r - l, b - t);
          v.post(() -> reveal(v));
        }
      };

  private void reveal(View v) {
    if (cursor != v) return;
    ring.setBounds(0, 0, v.getWidth(), v.getHeight());
    v.requestRectangleOnScreen(new Rect(0, 0, v.getWidth(), v.getHeight()), true);
  }

  PadMenu(Deck deck) {
    this.deck = deck;
  }

  void reset() {
    input.reset();
    mark(null);
    hatCode = 0;
  }

  private void selectDevice(int id) {
    if (id != device) {
      reset();
      device = id;
    }
  }

  private void mark(View v) {
    stopRepeat();
    if (light() != null && light().editing()) light().toggle();
    if (cursor != null) {
      cursor.removeOnLayoutChangeListener(resizeRing);
      cursor.getOverlay().remove(ring);
    }
    cursor = v;
    if (v == null) return;
    ring = deck.a.shape(0x1880eacb, 12);
    ring.setStroke(deck.dp(3), deck.a.green);
    ring.setBounds(0, 0, v.getWidth(), v.getHeight());
    v.getOverlay().add(ring);
    v.addOnLayoutChangeListener(resizeRing);
    if (v.isLaidOut()) reveal(v);
  }

  private void collect(View v, ArrayList<View> list) {
    if (v.getVisibility() != View.VISIBLE) return;
    if (v.getTag() == SettingEditor.ACTION) {
      list.add(v);
      return;
    }
    if (!v.isEnabled()) return;
    if (v instanceof SeekBar || v.isClickable() && v.isFocusable()) list.add(v);
    if (v instanceof ViewGroup g)
      for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), list);
  }

  private ArrayList<View> items(View parent) {
    ArrayList<View> list = new ArrayList<>();
    collect(parent, list);
    return list;
  }

  private void content() {
    ArrayList<View> controls = items(deck.main);
    if (!controls.isEmpty()) mark(controls.get(0));
  }

  private void step(int code, boolean axis) {
    if (deck.a.busy || deck.a.pending >= 0) return;
    ArrayList<View> rail = items(deck.side);
    if (rail.isEmpty()) return;
    View current = deck.nav[deck.page];
    boolean inRail = cursor == null || rail.contains(cursor);
    ArrayList<View> controls = inRail ? rail : items(deck.main);
    if (!inRail && !controls.contains(cursor)) {
      mark(current);
      return;
    }
    stopRepeat();
    if (light() != null) {
      LightControl c = light();
      if (code == KEYCODE_BUTTON_B && c.editing()) {
        c.cancel();
        return;
      }
      if (code == KEYCODE_BUTTON_A || code == KEYCODE_DPAD_CENTER) {
        c.toggle();
        return;
      }
      if (code == KEYCODE_DPAD_LEFT || code == KEYCODE_DPAD_RIGHT) {
        c.move(code == KEYCODE_DPAD_LEFT ? -1 : 1);
        repeatCode = code;
        fromAxis = axis;
        deck.a.h.postDelayed(repeat, 380);
        return;
      }
    }
    if (code == KEYCODE_BUTTON_B) {
      if (!inRail || (cursor != null && cursor != current)) mark(current);
      else if (deck.page != 0) {
        deck.go(0);
        mark(deck.nav[0]);
      } else mark(null);
      return;
    }
    if (code == KEYCODE_BUTTON_A || code == KEYCODE_DPAD_CENTER) {
      if (cursor == null) {
        mark(current);
        return;
      }
      if (cursor == current) {
        content();
        return;
      }
      View clicked = cursor;
      if (!clicked.isEnabled()) {
        Toast.makeText(deck.a, "当前没有可还原或可应用的有效改动", Toast.LENGTH_SHORT).show();
        return;
      }
      clicked.performClick();
      if (deck.page == 1
          && (clicked.getTag() == LIGHT_ZONE
              || !inRail && !clicked.isAttachedToWindow()
              || clicked.getTag() == SettingEditor.ACTION && !clicked.isEnabled())) {
        firstLight();
        return;
      }
      if (deck.testing()) {
        mark(null);
        return;
      }
      if (inRail && clicked == deck.nav[deck.page])
        deck.shell.post(
            () -> {
              if (cursor == clicked && !deck.a.busy && deck.a.hasWindowFocus()) content();
            });
      return;
    }
    if (code == KEYCODE_DPAD_LEFT || code == KEYCODE_DPAD_RIGHT) {
      if (inRail) {
        if (code == KEYCODE_DPAD_RIGHT && (cursor == null || cursor == current)) content();
        else mark(current);
        return;
      }
      if (cursor instanceof SeekBar bar) {
        bar.setKeyProgressIncrement(1);
        bar.onKeyDown(code, new KeyEvent(ACTION_DOWN, code));
        return;
      }
    }
    int delta = code == KEYCODE_DPAD_UP || code == KEYCODE_DPAD_LEFT ? -1 : 1;
    int i = controls.indexOf(cursor == null ? current : cursor) + delta;
    if (!inRail && i < 0) {
      mark(current);
      return;
    }
    mark(controls.get(Math.max(0, Math.min(controls.size() - 1, i))));
  }

  void back() {
    step(KEYCODE_BUTTON_B, false);
  }

  boolean key(KeyEvent e) {
    if (!e.isFromSource(InputDevice.SOURCE_GAMEPAD)
        && !e.isFromSource(InputDevice.SOURCE_DPAD)
        && !e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return false;
    int code = e.getKeyCode();
    boolean down = e.getAction() == ACTION_DOWN;
    selectDevice(e.getDeviceId());
    if (!down && code == repeatCode) stopRepeat();
    if (down && e.getRepeatCount() > 0 && code == repeatCode) return true;
    boolean arrow = code >= KEYCODE_DPAD_UP && code <= KEYCODE_DPAD_RIGHT;
    if (!arrow
        && code != KEYCODE_DPAD_CENTER
        && code != KEYCODE_BUTTON_A
        && code != KEYCODE_BUTTON_B) return false;
    if (down && !e.isCanceled() && (arrow || e.getRepeatCount() == 0)) {
      if (arrow
          && e.getRepeatCount() == 0
          && hatCode == code
          && Math.abs(e.getEventTime() - hatEvent) < 75) return true;
      if (arrow) {
        hatEvent = e.getEventTime();
        hatCode = code;
      }
      step(code, false);
    }
    return true;
  }

  boolean motion(MotionEvent e) {
    if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return false;
    selectDevice(e.getDeviceId());
    if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
      reset();
      return true;
    }
    float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X), hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
    int code =
        input.step(e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y), hx, hy);
    if (fromAxis && input.held() != repeatCode) stopRepeat();
    if (code != 0) {
      if (hx != 0 || hy != 0) {
        if (code == hatCode && Math.abs(e.getEventTime() - hatEvent) < 75) return true;
        hatCode = code;
        hatEvent = e.getEventTime();
      }
      step(code, true);
    }
    return true;
  }
}
