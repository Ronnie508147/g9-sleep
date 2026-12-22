package app.local.g9sleep;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

public final class Bridge extends ContentProvider {
  static final String URI = "content://app.local.g9sleep.control";
  static volatile IBinder endpoint;

  public boolean onCreate() {
    return true;
  }

  public Bundle call(String method, String arg, Bundle data) {
    if (Binder.getCallingUid() != 2000 || data == null) throw new SecurityException();
    if ("home".equals(method)) {
      final long token = Binder.clearCallingIdentity();
      try {
        return NightLight.dispatch(getContext(), data);
      } finally {
        Binder.restoreCallingIdentity(token);
      }
    }
    if (!"register".equals(method)) throw new SecurityException();
    IBinder b = data.getBinder("endpoint");
    if (b == null) throw new IllegalArgumentException();
    endpoint = b;
    Boot app = Boot.instance;
    if (app != null) app.handler.post(() -> app.confirmed());
    Bundle out = new Bundle();
    out.putBoolean("ok", true);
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
