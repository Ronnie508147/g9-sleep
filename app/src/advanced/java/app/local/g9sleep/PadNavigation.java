package app.local.g9sleep;

import static android.view.KeyEvent.*;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.*;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.SparseArray;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

/**
 * No screen access. Request joystick events only while a user-started pointer is visible or idle.
 */
public final class PadNavigation extends AccessibilityService
    implements InputManager.InputDeviceListener,
        SharedPreferences.OnSharedPreferenceChangeListener {
  static final String CHORDS = "navigationChords";
  private static PadNavigation bound;
  private final SparseArray<NavigationKeys> states = new SparseArray<>();
  private final SparseArray<MacroSignal> pulses = new SparseArray<>();
  private SharedPreferences prefs;
  private PowerManager power;
  private KeyguardManager lock;
  private InputManager inputs;
  private boolean conflict;
  private final SparseArray<MouseInput> buttons = new SparseArray<>();
  private PadMouse mouse;
  private boolean capturing;
  private Toast modeNotice;
  private final BroadcastReceiver screen =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
          resetGestures();
          states.clear();
          pulses.clear();
          buttons.clear();
          leaveMouse();
        }
      };
  private final android.database.ContentObserver services =
      new android.database.ContentObserver(
          new android.os.Handler(android.os.Looper.getMainLooper())) {
        @Override
        public void onChange(boolean self) {
          if (prefs == null) return;
          conflict = oldEnabled(PadNavigation.this);
          if (conflict) leaveMouse();
          resetGestures();
          NavigationGuard.refresh();
        }
      };

  static SharedPreferences preferences(Context c) {
    return c.getSharedPreferences("navigation", MODE_PRIVATE);
  }

  static boolean enabled(Context c, ComponentName service) {
    String list =
        Settings.Secure.getString(
            c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
    if (list != null)
      for (String entry : list.split(":"))
        if (service.equals(ComponentName.unflattenFromString(entry))) return true;
    return false;
  }

  static boolean oldEnabled(Context c) {
    return enabled(c, new ComponentName("com.g9back", "com.g9back.BackService"));
  }

  static boolean authorized(Context c) {
    return enabled(c, new ComponentName(c, PadNavigation.class));
  }

  static NavigationKeys.Prefix prefix(SharedPreferences p) {
    return NavigationKeys.Prefix.from(p.getInt(NavigationKeys.Prefix.PREF, KEYCODE_BUTTON_L1));
  }

  static int chords(SharedPreferences p) {
    return p.getInt(CHORDS, NavigationKeys.legacyDefault(p.getInt("back", 0)));
  }

  static boolean wanted(Context c) {
    SharedPreferences p = preferences(c);
    return p.getInt(MacroSignal.PREF, 0) != 0
        || chords(p) != 0
        || p.getInt(MouseInput.CHORD, 0) != 0
        || mouseRunning();
  }

  static boolean connected() {
    return bound != null;
  }

  static void resetGestures() {
    if (bound != null) {
      bound.pulses.clear();
      for (int i = 0; i < bound.states.size(); i++) bound.states.valueAt(i).resetGestures();
    }
  }

  static boolean mouseRunning() {
    return bound != null && bound.mouse != null;
  }

  static void cancelSpeedEdit() {
    if (bound != null && bound.mouse != null && bound.mouse.editingSpeed()) bound.mouse.reset();
  }

  static void stopMouse() {
    if (bound != null) bound.leaveMouse();
  }

  boolean usable() {
    return bound == this
        && !conflict
        && !Main.testingPad()
        && power.isInteractive()
        && !lock.isKeyguardLocked();
  }

  private static boolean matches(InputDevice pad) {
    return pad != null
        && pad.isExternal()
        && !pad.isVirtual()
        && pad.supportsSource(InputDevice.SOURCE_JOYSTICK)
        && NavigationKeys.Mode.identify(pad.getVendorId(), pad.getProductId())
            != NavigationKeys.Mode.OTHER;
  }

  static int controller() {
    int result = -1;
    for (int id : InputDevice.getDeviceIds()) {
      InputDevice pad = InputDevice.getDevice(id);
      if (pad == null || pad.isVirtual() || !pad.supportsSource(InputDevice.SOURCE_JOYSTICK))
        continue;
      // Android routes the entire joystick source, never steal a second pad.
      if (result != -1 || !matches(pad)) return -2;
      result = id;
    }
    return result;
  }

  private void capture(boolean on) {
    if (Build.VERSION.SDK_INT < 34) return;
    AccessibilityServiceInfo info = getServiceInfo();
    if (info == null
        || (on
            && (info.getCapabilities() & AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES)
                == 0)) throw new IllegalStateException("Gesture service unavailable");
    info.setMotionEventSources(on ? InputDevice.SOURCE_JOYSTICK : 0);
    setServiceInfo(info);
    capturing = on;
  }

  private void leaveMouse() {
    leaveMouse(-1);
  }

  private void leaveMouse(int toggledBy) {
    for (int i = 0; i < buttons.size(); i++)
      buttons.valueAt(i).onMouseExit(toggledBy >= 0 && buttons.keyAt(i) == toggledBy);
    cancelNotice();
    PadMouse previous = mouse;
    mouse = null;
    if (previous != null) {
      try {
        previous.close();
      } catch (IllegalArgumentException alreadyRemoved) {
        /* unbound */
      }
    }
    if (capturing) {
      try {
        capture(false);
      } catch (RuntimeException disconnected) {
        if (bound == this) Toast.makeText(this, "请关闭再开启无障碍服务，恢复摇杆输入", Toast.LENGTH_LONG).show();
      }
    }
    if (previous != null) modeChanged();
  }

  private void cancelNotice() {
    if (modeNotice != null) {
      modeNotice.cancel();
      modeNotice = null;
    }
  }

  private void modeChanged() {
    Main.mouseModeChanged();
    NavigationGuard.refresh();
  }

  static void toggleMouse() {
    if (bound != null) bound.toggle(-1);
  }

  private void toggle(int from) {
    cancelNotice();
    String message;
    if (mouse != null) {
      leaveMouse(from);
      if (Main.activeMousePanel() != null) return;
      message = "手柄鼠标已关闭";
    } else if (Build.VERSION.SDK_INT < 34 || !usable()) {
      message = "手柄鼠标需要 Android 14 及以上和可用的按键服务";
    } else {
      int id = controller();
      if (id < 0 || (from != -1 && from != id)) message = "请只连接一只支持的 G9 手柄";
      else {
        try {
          PadMouse next = new PadMouse(this, id);
          next.show();
          mouse = next;
          capture(true);
          modeChanged();
          if (Main.activeMousePanel() != null) return;
          message = "手柄鼠标已开启 · A 点击，B 返回";
        } catch (RuntimeException unavailable) {
          leaveMouse();
          message = "鼠标启动失败，请重新开启无障碍服务";
        }
      }
    }
    modeNotice = Toast.makeText(this, message, Toast.LENGTH_SHORT);
    modeNotice.show();
  }

  @Override
  public void onMotionEvent(MotionEvent event) {
    if (mouse == null) return;
    if (!usable()) leaveMouse();
    else mouse.motion(event);
  }

  @Override
  protected void onServiceConnected() {
    super.onServiceConnected();
    if (prefs == null) {
      prefs = preferences(this);
      prefs.registerOnSharedPreferenceChangeListener(this);
      power = getSystemService(PowerManager.class);
      lock = getSystemService(KeyguardManager.class);
      inputs = getSystemService(InputManager.class);
      inputs.registerInputDeviceListener(this, null);
      registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_OFF), RECEIVER_NOT_EXPORTED);
      getContentResolver()
          .registerContentObserver(
              Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
              false,
              services);
    }
    leaveMouse();
    buttons.clear();
    if (Build.VERSION.SDK_INT >= 34
        && getServiceInfo() != null
        && getServiceInfo().getMotionEventSources() != 0) capture(false);
    states.clear();
    pulses.clear();
    conflict = oldEnabled(this);
    bound = this;
    NavigationGuard.refresh();
    NavigationGuard.resumeIfRequested(this);
    Main.navigationChanged();
  }

  @Override
  protected boolean onKeyEvent(KeyEvent e) {
    int key = e.getKeyCode();
    if (bound != this || prefs == null) return false;
    int leader = prefix(prefs).key;
    if (key != leader && key != KEYCODE_BUTTON_THUMBL && key != KEYCODE_BUTTON_THUMBR) {
      NavigationKeys keys = states.get(e.getDeviceId());
      if (keys != null) keys.interruptSequence();
    }
    if (key == KEYCODE_BUTTON_MODE) return handlePulse(e);
    boolean horizontal = key == KEYCODE_DPAD_LEFT || key == KEYCODE_DPAD_RIGHT;
    boolean pointerKey =
        horizontal
            || key == KEYCODE_BUTTON_A
            || key == KEYCODE_BUTTON_B
            || key == KEYCODE_BUTTON_L1
            || key == KEYCODE_BUTTON_R1
            || key == KEYCODE_BUTTON_X
            || key == KEYCODE_BUTTON_Y;
    if (key != leader
        && !pointerKey
        && key != KEYCODE_BUTTON_THUMBR
        && key != KEYCODE_BUTTON_THUMBL) return false;
    InputDevice device = e.getDevice();
    if (device == null || device.isVirtual() || !device.isExternal()) return false;
    NavigationKeys.Mode mode =
        NavigationKeys.Mode.identify(device.getVendorId(), device.getProductId());
    if (mode == NavigationKeys.Mode.OTHER) return false;
    int id = device.getId();
    boolean active = usable();
    if (!active && mouse != null) leaveMouse();
    // The pointer keeps its own LB shortcut, independent of navigation.
    if (!pointerKey || key == leader) {
      boolean consumed = handleNavigation(e, mode, id, active);
      if (consumed || !pointerKey) return consumed;
    }
    if (Build.VERSION.SDK_INT < 34 || !matches(device)) return false;
    MouseInput input = buttons.get(id);
    if (input == null) {
      input = new MouseInput();
      buttons.put(id, input);
    }
    boolean running = mouse != null && mouse.device == id;
    if (horizontal) {
      boolean editing = running && mouse.editingSpeed();
      if (!input.directionKey(key, e.getAction(), e.getRepeatCount(), e.isCanceled(), editing))
        return false;
      if (editing)
        mouse.direction(
            key == KEYCODE_DPAD_LEFT ? -1 : 1, e.getAction() == ACTION_DOWN && !e.isCanceled());
      return true;
    }
    MouseInput.Action action =
        input.key(
            key,
            e.getAction(),
            e.getRepeatCount(),
            e.isCanceled(),
            active,
            running,
            prefs.getInt(MouseInput.CHORD, 0));
    switch (action) {
      case PASS:
        return false;
      case TOGGLE:
        if (leader == KEYCODE_BUTTON_R1 && states.get(id) != null) states.get(id).resetGestures();
        toggle(id);
        break;
      case PRESS:
        mouse.press();
        break;
      case RELEASE:
        if (running) mouse.release(e.isCanceled() || !active);
        break;
      case BACK:
        if (!mouse.back()) performGlobalAction(GLOBAL_ACTION_BACK);
        break;
      default:
        break;
    }
    return true;
  }

  private boolean handlePulse(KeyEvent e) {
    int id = e.getDeviceId();
    InputDevice pad = e.getDevice();
    if (bound != this
        || e.getScanCode() != 316
        || !matches(pad)
        || NavigationKeys.Mode.identify(pad.getVendorId(), pad.getProductId())
            != NavigationKeys.Mode.ANDROID) return false;
    int mask = prefs.getInt(MacroSignal.PREF, 0);
    if (mask == 0 || !usable()) {
      pulses.remove(id);
      return false;
    }
    MacroSignal signal = pulses.get(id);
    if (signal == null) {
      signal = new MacroSignal();
      pulses.put(id, signal);
    }
    int result =
        signal.event(
            e.getAction() == ACTION_DOWN,
            e.isCanceled(),
            e.getRepeatCount(),
            e.getDownTime(),
            e.getEventTime(),
            mask);
    if (result != 0) {
      if (mouse != null) mouse.release(true);
      if (!performGlobalAction(
          result == MacroSignal.BACK ? GLOBAL_ACTION_BACK : GLOBAL_ACTION_HOME))
        Toast.makeText(this, "系统未执行背键操作，请检查无障碍服务", Toast.LENGTH_SHORT).show();
    }
    return true;
  }

  private boolean handleNavigation(KeyEvent e, NavigationKeys.Mode mode, int id, boolean active) {
    NavigationKeys keys = states.get(id);
    if (keys == null) {
      keys = new NavigationKeys();
      states.put(id, keys);
    }

    NavigationKeys.Prefix selected = prefix(prefs);
    keys.setPrefix(selected);
    NavigationKeys.Result result =
        keys.accept(
            mode,
            e.getKeyCode(),
            e.getAction(),
            e.getRepeatCount(),
            e.isCanceled(),
            chords(prefs),
            active,
            e.getEventTime(),
            prefs.getBoolean(NavigationKeys.SEQUENTIAL, true));
    if (result == NavigationKeys.Result.BACK || result == NavigationKeys.Result.HOME) {
      keys.localBack.cancel();
      if (mouse != null) mouse.release(true);
      if (!performGlobalAction(
          result == NavigationKeys.Result.BACK ? GLOBAL_ACTION_BACK : GLOBAL_ACTION_HOME))
        Toast.makeText(this, "系统未执行快捷键，请检查无障碍服务", Toast.LENGTH_SHORT).show();
    }
    if (selected == NavigationKeys.Prefix.B
        && e.getKeyCode() == KEYCODE_BUTTON_B
        && active
        && chords(prefs) != 0) {
      Main owner = Main.menuOwner();
      PadMouse pointer = mouse != null && mouse.device == id ? mouse : null;
      if (e.getAction() == ACTION_DOWN && e.getRepeatCount() == 0 && !e.isCanceled()) {
        Runnable action = null;
        if (pointer != null)
          action =
              () -> {
                if (usable() && mouse == pointer && !pointer.back())
                  performGlobalAction(GLOBAL_ACTION_BACK);
              };
        else if (owner != null && mouse == null)
          action =
              () -> {
                if (usable() && mouse == null && Main.menuOwner() == owner) owner.padMenu.back();
              };
        keys.localBack.start(action);
      }
      if (keys.localBack.down()) {
        if (e.isCanceled()) keys.localBack.start(null);
        else if (e.getAction() == ACTION_UP) {
          Runnable complete = keys.localBack.release();
          // Delay only the assistant's own B action, never a game event.
          new android.os.Handler(getMainLooper())
              .postDelayed(
                  complete,
                  mode == NavigationKeys.Mode.ANDROID
                          && prefs.getBoolean(NavigationKeys.SEQUENTIAL, true)
                      ? 45
                      : 0);
        }
        return true;
      }
    }
    return result != NavigationKeys.Result.PASS;
  }

  @Override
  public void onSharedPreferenceChanged(SharedPreferences p, String key) {
    if (key == null
        || CHORDS.equals(key)
        || NavigationKeys.Prefix.PREF.equals(key)
        || NavigationKeys.SEQUENTIAL.equals(key)
        || MacroSignal.PREF.equals(key)) resetGestures();
    if (MouseInput.CHORD.equals(key)) {
      for (int i = 0; i < buttons.size(); i++) buttons.valueAt(i).reset();
    }
    if (mouse != null && (MouseInput.LEFT.equals(key) || MouseInput.SPEED.equals(key)))
      mouse.reset();
    NavigationGuard.refresh();
  }

  public void onInputDeviceAdded(int id) {
    if (states.get(id) != null) states.get(id).resetGestures();
    states.remove(id);
    pulses.remove(id);
    buttons.remove(id);
    if (mouse != null && controller() != mouse.device) leaveMouse();
  }

  public void onInputDeviceRemoved(int id) {
    if (states.get(id) != null) states.get(id).resetGestures();
    states.remove(id);
    pulses.remove(id);
    buttons.remove(id);
    if (mouse != null && mouse.device == id) leaveMouse();
  }

  public void onInputDeviceChanged(int id) {
    if (states.get(id) != null) states.get(id).resetGestures();
    states.remove(id);
    pulses.remove(id);
    if (mouse != null && controller() != mouse.device) leaveMouse();
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent ignored) {}

  @Override
  public void onInterrupt() {
    leaveMouse();
    resetGestures();
  }

  private void detach() {
    leaveMouse();
    buttons.clear();
    if (bound == this) bound = null;
    if (prefs != null) {
      prefs.unregisterOnSharedPreferenceChangeListener(this);
      prefs = null;
      getContentResolver().unregisterContentObserver(services);
      inputs.unregisterInputDeviceListener(this);
      unregisterReceiver(screen);
      states.clear();
      pulses.clear();
      NavigationGuard.refresh();
      Main.navigationChanged();
    }
  }

  @Override
  public boolean onUnbind(Intent intent) {
    detach();
    return super.onUnbind(intent);
  }

  @Override
  public void onDestroy() {
    detach();
    super.onDestroy();
  }
}
