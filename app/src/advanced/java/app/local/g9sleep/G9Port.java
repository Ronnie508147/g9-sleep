package app.local.g9sleep;

import java.io.*;
import java.lang.reflect.Method;
import java.util.List;

/** USB controls for the authorized TB323FU shell process. */
public final class G9Port {
  static Object usb, port, other, power;
  static android.content.Context shell;

  static Object get(Object target, String name) throws Exception {
    return target.getClass().getMethod(name).invoke(target);
  }

  static int number(Object target, String name) throws Exception {
    return ((Number) get(target, name)).intValue();
  }

  static boolean onlyG9(BufferedReader reader) throws IOException {
    boolean host = false;
    int count = 0;
    String vendor = "", product = "", name = "", maker = "";
    String line;
    while ((line = reader.readLine()) != null) {
      line = line.trim();
      if ("host_manager={".equals(line)) host = true;
      if (!host) continue;
      if (line.startsWith("num_connects=")) {
        if (count != 1) return false;
        if (name.equals("Legion Gaming Controller G9 2026"))
          return (vendor.equals("13623") && product.equals("4406"))
              || (vendor.equals("1356") && product.equals("3302"));
        return vendor.equals("1118")
            && product.equals("654")
            && maker.equals("2.4G")
            && name.equals("Xbox 360 Controller");
      }
      if (line.startsWith("devices=")) count++;
      if (line.startsWith("vendor_id=")) vendor = line.substring(10);
      if (line.startsWith("product_id=")) product = line.substring(11);
      if (line.startsWith("product_name=")) name = line.substring(13);
      if (line.startsWith("manufacturer_name=")) maker = line.substring(18);
    }
    return false;
  }

  static boolean padConnected() throws Exception {
    Process p = new ProcessBuilder("/system/bin/dumpsys", "usb").redirectErrorStream(true).start();
    try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
      boolean ok = onlyG9(in);
      while (in.readLine() != null) {}
      return p.waitFor() == 0 && ok;
    } finally {
      p.destroy();
    }
  }

  static long now() throws Exception {
    return (Long) Class.forName("android.os.SystemClock").getMethod("elapsedRealtime").invoke(null);
  }

  static int status() throws Exception {
    Object s = get(port, "getStatus");
    int data = number(s, "getUsbDataStatus");
    System.out.println(
        "port1: power="
            + number(s, "getCurrentPowerRole")
            + " role="
            + number(s, "getCurrentDataRole")
            + " data="
            + data);
    return data;
  }

  static boolean ready() throws Exception {
    return portsReady() && padConnected() && portsReady();
  }

  static boolean portsReady() throws Exception {
    List<?> ports = (List<?>) get(usb, "getPorts");
    if (ports.size() != 2) return false;
    for (Object p : ports) {
      Object s = get(p, "getStatus");
      if (s == null) return false;
      if ("port1".equals(get(p, "getId"))) {
        if (number(s, "getCurrentPowerRole") != 1
            || number(s, "getCurrentDataRole") != 1
            || number(s, "getUsbDataStatus") != 1) return false;
      } else if (!"port0".equals(get(p, "getId"))
          || (Boolean) get(s, "isConnected")
          || number(s, "getUsbDataStatus") != 1) return false;
    }
    return true;
  }

  static void set(boolean enable) throws Exception {
    Method method = port.getClass().getMethod("enableUsbData", boolean.class);
    int result = (Integer) method.invoke(port, enable);
    System.out.println("port1 enableUsbData(" + enable + ") result=" + result);
    if (result != 0) throw new IllegalStateException("HAL did not confirm the request");
  }

  static void restore() throws Exception {
    for (int i = 0; i < 3; i++) {
      try {
        if (status() == 1) return;
        set(true);
      } catch (Exception e) {
        System.err.println("Restore attempt: " + e);
      }
      Thread.sleep(900);
    }
    if (status() != 1) throw new IllegalStateException("USB restore not confirmed");
  }

  static boolean interactive() throws Exception {
    return (Boolean)
        Class.forName("android.os.PowerManager").getMethod("isInteractive").invoke(power);
  }

  static void init() throws Exception {
    if (!"TB323FU".equals(Class.forName("android.os.Build").getField("MODEL").get(null)))
      throw new IllegalArgumentException("Expected TB323FU");
    Class.forName("android.os.Looper").getMethod("prepareMainLooper").invoke(null);
    Class<?> cls = Class.forName("android.app.ActivityThread");
    // Keep this process a normal USB client. systemMain marks it as the
    // Android system server, which cannot unmarshal remote UsbDevice instances.
    Object at = cls.getDeclaredConstructor().newInstance();
    Object ctx = cls.getMethod("getSystemContext").invoke(at);
    shell = ((android.content.Context) ctx).createPackageContext("com.android.shell", 0);
    usb =
        Class.forName("android.content.Context")
            .getMethod("getSystemService", String.class)
            .invoke(ctx, "usb");
    power =
        Class.forName("android.content.Context")
            .getMethod("getSystemService", String.class)
            .invoke(ctx, "power");
    for (Object p : (List<?>) get(usb, "getPorts")) {
      if ("port1".equals(get(p, "getId"))) port = p;
      if ("port0".equals(get(p, "getId"))) other = p;
    }
    if (port == null) throw new IllegalStateException("No port1");
    if (other == null) throw new IllegalStateException("Missing port0");
  }
}
