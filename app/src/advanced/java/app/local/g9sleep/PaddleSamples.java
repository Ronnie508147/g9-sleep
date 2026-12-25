package app.local.g9sleep;

import java.util.Arrays;

/** Compare repeated holds to ALL neutral samples. Ignore changing bits (counters, jitter). */
final class PaddleSamples {
  static final String[] STEPS = {
    "全部松开", "按住 R4", "全部松开", "按住 L4", "全部松开", "按住 L4", "全部松开", "按住 R4", "全部松开"
  };
  private final int[][] ones = new int[3][64], zeros = new int[3][64];
  private final int[] counts = new int[STEPS.length];

  PaddleSamples() {
    for (int[] bits : ones) Arrays.fill(bits, 255);
    for (int[] bits : zeros) Arrays.fill(bits, 255);
  }

  void sample(int step, byte[] data, int length) {
    if (length != 64 || data[0] != 0x43) return;
    int group = step % 2 == 0 ? 0 : (step == 1 || step == 7 ? 1 : 2);
    counts[step]++;
    for (int i = 1; i < 64; i++) {
      ones[group][i] &= data[i];
      zeros[group][i] &= ~data[i];
    }
  }

  private String candidate(int group) {
    StringBuilder result = new StringBuilder();
    for (int i = 1; i < 64; i++) {
      int opposite = 3 - group;
      int bits =
          (ones[group][i] & zeros[0][i] & zeros[opposite][i])
              | (zeros[group][i] & ones[0][i] & ones[opposite][i]);
      if (bits != 0) result.append(" ").append(i).append("/").append(Integer.toHexString(bits));
    }
    return result.toString();
  }

  String report() {
    for (int n : counts) if (n < 3) return "采样不足，无法判断。各段帧数 " + Arrays.toString(counts);
    String r = candidate(1), l = candidate(2);
    if (r.isEmpty() || l.isEmpty()) return "未同时检出两组可区分的信号。请核对按键顺序后再试。";
    return "发现候选信号，尚未绑定。字节位置 / 十六进制掩码\nR4" + r + "\nL4" + l;
  }
}
