package app.local.g9sleep;

import java.io.IOException;

final class PaddleSession {
  interface Mode {
    void set(int value) throws IOException;
  }

  interface Capture {
    String collect() throws IOException;
  }

  static String run(int initial, Mode mode, Capture capture) throws IOException {
    if (initial == 3) return capture.collect();
    if (initial != 1) return "当前子模式不支持检测，未做更改。";
    try {
      mode.set(3);
      return capture.collect();
    } finally {
      try {
        mode.set(1);
      } catch (IOException failure) {
        throw new IOException("无法确认子模式已恢复，请重新插拔手柄。", failure);
      }
    }
  }
}
