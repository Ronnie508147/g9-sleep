package app.local.g9sleep;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** DNS-SD supplies a port only. Never pass an advertised host to the ADB client. */
final class LocalPorts {
  static final String LOOPBACK = "127.0.0.1";

  static boolean valid(int n) {
    return n >= 1024 && n <= 65535;
  }

  static int parse(String s) {
    if (s.isEmpty()) return 0;
    if (!s.matches("[0-9]{4,5}")) return -1;
    int n = Integer.parseInt(s);
    return valid(n) ? n : -1;
  }

  static boolean local(InetAddress a) {
    if (a == null || a.isAnyLocalAddress() || a.isMulticastAddress()) return false;
    if (a.isLoopbackAddress()) return true;
    try {
      return NetworkInterface.getByInetAddress(a) != null;
    } catch (Exception ignored) {
      return false;
    }
  }

  @SuppressWarnings("deprecation")
  static int discover(Context context, boolean pairing) throws InterruptedException {
    String type = pairing ? "_adb-tls-pairing._tcp." : "_adb-tls-connect._tcp.";
    NsdManager nsd = context.getSystemService(NsdManager.class);
    CountDownLatch found = new CountDownLatch(1);
    AtomicInteger port = new AtomicInteger();
    NsdManager.DiscoveryListener listener =
        new NsdManager.DiscoveryListener() {
          public void onStartDiscoveryFailed(String t, int e) {
            found.countDown();
          }

          public void onStopDiscoveryFailed(String t, int e) {}

          public void onDiscoveryStarted(String t) {}

          public void onDiscoveryStopped(String t) {}

          public void onServiceLost(NsdServiceInfo i) {}

          public void onServiceFound(NsdServiceInfo i) {
            if (found.getCount() == 0) return;
            try {
              nsd.resolveService(
                  i,
                  new NsdManager.ResolveListener() {
                    public void onResolveFailed(NsdServiceInfo i, int e) {}

                    public void onServiceResolved(NsdServiceInfo r) {
                      if (valid(r.getPort())
                          && local(r.getHost())
                          && port.compareAndSet(0, r.getPort())) found.countDown();
                    }
                  });
            } catch (RuntimeException ignored) {
            }
          }
        };
    try {
      nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener);
      found.await(2500, TimeUnit.MILLISECONDS);
      return port.get();
    } catch (RuntimeException ignored) {
      return 0;
    } finally {
      try {
        nsd.stopServiceDiscovery(listener);
      } catch (RuntimeException ignored) {
      }
    }
  }
}
