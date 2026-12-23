package app.local.g9sleep;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

public final class Bridge extends ContentProvider {
  static final String URI = "content://app.local.g9sleep.control";
  static volatile IBinder endpoint;

  static final String AUTO_LAMP = "autoLamp";
  static final String KEEP_USB = "keepUsb";

  static boolean lampEnabled(Context context) {
    return context
        .getSharedPreferences("startup", Context.MODE_PRIVATE)
        .getBoolean(AUTO_LAMP, false);
  }

  public boolean onCreate() {
    return true;
  }

  public Bundle call(String method, String arg, Bundle data) {
    if (Binder.getCallingUid() != 2000 || data == null) throw new SecurityException();
    if ("saveLamp".equals(method)) {
      String key = data.containsKey(KEEP_USB) ? KEEP_USB : AUTO_LAMP;
      if (!data.containsKey(key)) throw new IllegalArgumentException();
      // Commit on this Binder worker before acknowledging a switch change.
      boolean success =
          getContext()
              .getSharedPreferences("startup", Context.MODE_PRIVATE)
              .edit()
              .putBoolean(key, data.getBoolean(key))
              .commit();
      Bundle out = new Bundle();
      out.putBoolean("ok", success);
      return out;
    }
    if ("home".equals(method)) {
      final long token = Binder.clearCallingIdentity();
      try {
        return NightLight.dispatch(getContext(), data);
      } finally {
        Binder.restoreCallingIdentity(token);
      }
    }
    if ("expireHome".equals(method)) {
      NightLight.expire(getContext(), data.getLong("next"));
      return new Bundle();
    }
    if ("readHome".equals(method)) {
      Bundle out = new Bundle();
      NightLight.load(getContext(), out);
      return out;
    }
    if (!"register".equals(method)) throw new SecurityException();
    IBinder b = data.getBinder("endpoint");
    if (b == null) throw new IllegalArgumentException();
    endpoint = b;
    Boot app = Boot.instance;
    if (app != null) app.handler.post(() -> app.confirmed());
    Bundle out = new Bundle();
    out.putBoolean("ok", true);
    out.putBoolean(AUTO_LAMP, lampEnabled(getContext()));
    out.putBoolean(
        KEEP_USB, getContext().getSharedPreferences("startup", 0).getBoolean(KEEP_USB, false));
    NightLight.load(getContext(), out);
    return out;
  }

  public Cursor query(Uri u, String[] p, String s, String[] args, String o) {
    return null;
  }

  public int update(Uri u, ContentValues c, String s, String[] a) {
    return 0;
  }

  public int delete(Uri u, String s, String[] a) {
    return 0;
  }

  public Uri insert(Uri u, ContentValues c) {
    return null;
  }

  public String getType(Uri uri) {
    return null;
  }
}
