package app.local.g9sleep;

import android.os.*;
import java.io.*;

/** Only used when the owner chooses to start through Shizuku. No remote commands. */
public final class Starter extends Binder {
  public Starter() {
    if (android.os.Process.myUid() != 2000) return;
    try {
      if (!Link.ask("?").isEmpty()) return;
      java.lang.Process p = new ProcessBuilder("/system/bin/pm", "path", Link.PKG).start();
      String path;
      try (BufferedReader b = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
        path = b.readLine().substring(8);
      }
      if (!path.startsWith("/data/app/")
          || !path.contains("/" + Link.PKG + "-")
          || !path.endsWith("/base.apk")) return;
      boot(path);
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  static void boot(String path) throws IOException {
    String script =
        "d=$(mktemp -d /data/local/tmp/g9sleep.XXXXXXXX) || exit 1\n"
            + "export CLASSPATH=\"$1\"\n"
            + "app_process /system/bin --nice-name=G9Sleep app.local.g9sleep.Engine run \"$d\"\n"
            + "if [ -f \"$d/paused\" ]; then app_process /system/bin app.local.g9sleep.Engine"
            + " recover \"$d\"; fi\n"
            + "rmdir \"$d\"";
    ProcessBuilder pb =
        new ProcessBuilder("/system/bin/setsid", "/system/bin/sh", "-c", script, "g9", path);
    File sink = new File("/dev/null");
    pb.redirectInput(sink).redirectOutput(sink).redirectError(sink);
    pb.start();
  }

  public static void main(String[] args) throws Exception {
    if (android.os.Process.myUid() == 2000 && Link.ask("?").isEmpty())
      boot(System.getenv("CLASSPATH"));
  }

  protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
      throws RemoteException {
    if (code == 16777115) {
      System.exit(0);
      return true;
    }
    return super.onTransact(code, data, reply, flags);
  }
}
