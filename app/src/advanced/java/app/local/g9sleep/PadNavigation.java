package app.local.g9sleep;

import static android.view.KeyEvent.*;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.hardware.input.InputManager;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.SparseArray;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

/** No screen access. Only selected controller key codes enter the gesture recognizer. */
public final class PadNavigation extends AccessibilityService
    implements InputManager.InputDeviceListener,
        SharedPreferences.OnSharedPreferenceChangeListener {
  static final String BACK = "back", DESKTOP = "desktop";
  private static PadNavigation bound;
  private final SparseArray<NavigationKeys> states = new SparseArray<>();
  private SharedPreferences prefs;
  private PowerManager power;
  private KeyguardManager lock;
  private InputManager inputs;
  private boolean conflict;
  private final BroadcastReceiver screen =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
          states.clear();
        }
      };
  private final android.database.ContentObserver services =
      new android.database.ContentObserver(
          new android.os.Handler(android.os.Looper.getMainLooper())) {
        @Override
        public void onChange(boolean self) {
          conflict = oldEnabled(PadNavigation.this);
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

  static boolean wanted(Context c) {
    SharedPreferences p = preferences(c);
    return p.getInt(BACK, 0) != 0 || p.getBoolean(DESKTOP, false);
  }

  static boolean connected() {
    return bound != null;
  }

  static void resetGestures() {
    if (bound != null)
      for (int i = 0; i < bound.states.size(); i++) bound.states.valueAt(i).cancelDouble();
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
    states.clear();
    conflict = oldEnabled(this);
    bound = this;
    NavigationGuard.refresh();
  }

  @Override
  protected boolean onKeyEvent(KeyEvent e) {
    int key = e.getKeyCode();
    if (key != KEYCODE_BUTTON_THUMBR
        && key != KEYCODE_BUTTON_THUMBL
        && key != KEYCODE_BUTTON_MODE
        && key != KEYCODE_HOME) return false;
    if (bound != this) return false;
    InputDevice device = e.getDevice();
    if (device == null || device.isVirtual() || !device.isExternal()) return false;
    NavigationKeys.Mode mode =
        NavigationKeys.Mode.identify(device.getVendorId(), device.getProductId());
    if (mode == NavigationKeys.Mode.OTHER) return false;
    int id = device.getId();
    NavigationKeys keys = states.get(id);
    if (keys == null) {
      keys = new NavigationKeys();
      states.put(id, keys);
    }
    boolean active =
        !conflict && !Main.testingPad() && power.isInteractive() && !lock.isKeyguardLocked();
    NavigationKeys.Result result =
        keys.accept(
            mode,
            key,
            e.getAction(),
            e.getRepeatCount(),
            e.isCanceled(),
            e.getEventTime(),
            prefs.getInt(BACK, 0),
            prefs.getBoolean(DESKTOP, false),
            active);
    if (result == NavigationKeys.Result.BACK || result == NavigationKeys.Result.HOME) {
      if (!performGlobalAction(
          result == NavigationKeys.Result.BACK ? GLOBAL_ACTION_BACK : GLOBAL_ACTION_HOME))
        Toast.makeText(this, "系统未执行快捷键，请检查无障碍服务", Toast.LENGTH_SHORT).show();
    }
    return result != NavigationKeys.Result.PASS;
  }

  @Override
  public void onSharedPreferenceChanged(SharedPreferences p, String key) {
    resetGestures();
    NavigationGuard.refresh();
  }

  public void onInputDeviceAdded(int id) {
    states.remove(id);
  }

  public void onInputDeviceRemoved(int id) {
    states.remove(id);
  }

  public void onInputDeviceChanged(int id) {
    states.remove(id);
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent ignored) {}

  @Override
  public void onInterrupt() {
    resetGestures();
  }

  private void detach() {
    if (bound == this) bound = null;
    if (prefs != null) {
      prefs.unregisterOnSharedPreferenceChangeListener(this);
      prefs = null;
      getContentResolver().unregisterContentObserver(services);
      inputs.unregisterInputDeviceListener(this);
      unregisterReceiver(screen);
      states.clear();
      NavigationGuard.refresh();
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
