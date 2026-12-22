package app.local.g9sleep;

import android.content.*;
import android.os.*;
import android.security.keystore.*;
import io.github.muntashirakon.adb.*;
import java.security.*;
import java.security.cert.Certificate;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.security.auth.x500.X500Principal;

/** Local client only. No user text, ports or service names are interpolated in the shell task. */
final class LocalAdb {
  static final String ALIAS = "g9-local-adb-v2";
  static final String COMMAND =
      "shell:if [ \"$(getprop ro.product.model)\" = TB323FU ] && [ \"$(am get-current-user)\" = 0"
          + " ]; then p=$(pm path --user 0 app.local.g9sleep | sed -n '1s/^package://p'); case"
          + " \"$p\" in /data/app/*/app.local.g9sleep-*/base.apk) CLASSPATH=\"$p\" app_process"
          + " /system/bin app.local.g9sleep.Starter ;; esac; fi";
  static final AtomicBoolean busy = new AtomicBoolean();
  static volatile String status = "";

  static boolean paired(Context c) {
    return c.getSharedPreferences("startup", 0).getBoolean("localPaired", false);
  }

  static boolean alive() {
    IBinder endpoint = Bridge.endpoint;
    return endpoint != null && endpoint.isBinderAlive();
  }

  static boolean codeValid(String code) {
    return code != null && code.matches("[0-9]{6}");
  }

  private static final class Client extends AbsAdbConnectionManager {
    final PrivateKey key;
    final Certificate certificate;

    Client(boolean create) throws Exception {
      KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
      keys.load(null);
      if (!keys.containsAlias(ALIAS)) {
        if (!create) throw new KeyStoreException("pair first");
        KeyPairGenerator generator =
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore");
        generator.initialize(
            new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                .setKeySize(2048)
                .setCertificateSubject(new X500Principal("CN=G9Sleep"))
                .setDigests(
                    KeyProperties.DIGEST_NONE,
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384,
                    KeyProperties.DIGEST_SHA512)
                // Conscrypt supplies the encoded TLS signature input to the Keystore provider.
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setSignaturePaddings(
                    KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,
                    KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .build());
        generator.generateKeyPair();
      }
      key = (PrivateKey) keys.getKey(ALIAS, null);
      certificate = keys.getCertificate(ALIAS);
      setApi(Build.VERSION.SDK_INT);
      setTimeout(5, TimeUnit.SECONDS);
      setThrowOnUnauthorised(true);
    }

    protected PrivateKey getPrivateKey() {
      return key;
    }

    protected Certificate getCertificate() {
      return certificate;
    }

    protected String getDeviceName() {
      return "G9Sleep";
    }
  }

  static void start(Context context, String code, int pairPort, int connectPort, Runnable done) {
    Context app = context.getApplicationContext();
    if (!"TB323FU".equals(Build.MODEL)
        || !android.os.Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))
        || !busy.compareAndSet(false, true)) {
      done.run();
      return;
    }
    status = code == null ? "正在查找本机无线调试端口…" : "正在与本机配对…";
    new Thread(
            () -> {
              try {
                status = run(app, code, pairPort, connectPort);
              } catch (Exception | LinkageError e) {
                android.util.Log.w(
                    "G9Local", "Local startup failed: " + e.getClass().getSimpleName());
                status = "本机连接未完成，请检查无线调试和端口后重试。";
              } finally {
                busy.set(false);
                done.run();
              }
            },
            "G9-local-start")
        .start();
  }

  private static String run(Context c, String code, int pairPort, int connectPort)
      throws Exception {
    if (alive()) return "休眠服务已在运行";
    if (code != null && !codeValid(code)) return "配对码应为 6 位数字。";
    Client client = new Client(code != null);
    try {
      if (code != null) {
        int port = pairPort == 0 ? LocalPorts.discover(c, true) : pairPort;
        if (!LocalPorts.valid(port)) return "没找到本机配对窗口，请保持窗口打开，手动输入配对端口。";
        try {
          if (!client.pair(LocalPorts.LOOPBACK, port, code)) return "配对失败，请重新获取配对码。";
        } catch (Exception | LinkageError e) {
          android.util.Log.w("G9Local", "Pair failed: " + e.getClass().getSimpleName());
          return "配对失败。请在新配对窗口核对配对码和端口，再试一次。";
        }
        c.getSharedPreferences("startup", 0).edit().putBoolean("localPaired", true).apply();
        android.util.Log.i("G9Local", "Local pairing completed");
        status = "已配对，正在连接本机…";
      }
      int port = connectPort == 0 ? LocalPorts.discover(c, false) : connectPort;
      if (!LocalPorts.valid(port)) return "未发现本机连接端口。可在「本机启动」里填入无线调试主页的端口。";
      if (alive()) return "休眠服务已在运行";
      if (!client.connect(LocalPorts.LOOPBACK, port)) return "连接超时，请核对无线调试主页端口。";
      android.util.Log.i("G9Local", "Connected on loopback, requesting G9 starter");
      try (AdbStream stream = client.openStream(COMMAND)) {
        long until = SystemClock.elapsedRealtime() + 4000;
        while (!stream.isClosed() && !alive() && SystemClock.elapsedRealtime() < until)
          Thread.sleep(100);
      }
    } catch (AdbPairingRequiredException e) {
      return "本机授权已失效，请重新配对。";
    } finally {
      try {
        client.disconnect();
      } catch (Exception ignored) {
      }
    }
    for (int i = 0; i < 30 && !alive(); i++) Thread.sleep(100);
    if (!alive()) return "已断开调试连接，未确认休眠服务启动，请重试。";
    android.util.Log.i("G9Local", "Local ADB disconnected, G9 service confirmed");
    return "本机启动成功，已断开应用的调试连接。";
  }
}
