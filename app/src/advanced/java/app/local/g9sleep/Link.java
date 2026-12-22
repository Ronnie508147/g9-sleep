package app.local.g9sleep;

import android.net.*;
import java.io.*;

final class Link {
  static final String NAME = "app.local.g9sleep.v1", PKG = "app.local.g9sleep";

  static String ask(String op) {
    if (android.os.Process.myUid() != 2000) {
      android.os.IBinder b = Bridge.endpoint;
      if (b == null || !b.isBinderAlive()) return "";
      android.os.Parcel in = android.os.Parcel.obtain(), out = android.os.Parcel.obtain();
      try {
        in.writeInt(op.charAt(0));
        if (!b.transact(1, in, out, 0)) return "";
        out.readException();
        return out.readString();
      } catch (Exception e) {
        return "";
      } finally {
        in.recycle();
        out.recycle();
      }
    }

    try (LocalSocket s = new LocalSocket()) {
      s.connect(new LocalSocketAddress(NAME));
      s.setSoTimeout(1500);
      if (s.getPeerCredentials().getUid() != 2000) return "";
      s.getOutputStream().write(op.charAt(0));
      return new DataInputStream(s.getInputStream()).readUTF();
    } catch (Exception e) {
      return "";
    }
  }
}
