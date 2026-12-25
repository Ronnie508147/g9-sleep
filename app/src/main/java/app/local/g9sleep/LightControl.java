package app.local.g9sleep;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Edits the preview only. Keep the native value for lossless rollback of scaled tracks. */
final class LightControl {
  private final IntSupplier position, raw;
  private final IntConsumer moveTo, restore;
  private final Runnable refresh;
  private final int min, max;
  private int original = -1;

  LightControl(
      int min,
      int max,
      IntSupplier position,
      IntSupplier raw,
      IntConsumer moveTo,
      IntConsumer restore,
      Runnable refresh) {
    this.min = min;
    this.max = max;
    this.position = position;
    this.raw = raw;
    this.moveTo = moveTo;
    this.restore = restore;
    this.refresh = refresh;
  }

  boolean editing() {
    return original >= 0;
  }

  void toggle() {
    original = editing() ? -1 : raw.getAsInt();
    refresh.run();
  }

  void cancel() {
    if (!editing()) return;
    int n = original;
    original = -1;
    restore.accept(n);
    refresh.run();
  }

  void move(int delta) {
    int current = position.getAsInt();
    int n = Math.max(min, Math.min(max, current + delta));
    if (current != n) moveTo.accept(n);
  }
}
