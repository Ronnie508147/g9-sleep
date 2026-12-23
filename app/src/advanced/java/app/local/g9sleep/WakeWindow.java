package app.local.g9sleep;

/** Monotonic retry budget for one USB reconnect, independent of wall clock. */
final class WakeWindow {
  private final long start, timeout;

  WakeWindow(long start, boolean pending) {
    this.start = start;
    timeout = pending ? 45000 : 8000;
  }

  boolean open(long now) {
    return now >= start && now - start < timeout;
  }

  // A sleeping pad may enumerate only after the owner presses Home.
  // Only extend discovery, never the write retry budget.
  boolean awaitingHome(long now, boolean stillMissing, boolean sameCable) {
    return timeout == 45000
        && now >= start + timeout
        && now - start < 600000
        && stillMissing
        && sameCable;
  }

  long interval(long now) {
    long elapsed = now - start;
    return elapsed < 3000 ? 250 : elapsed < 12000 ? 750 : 1500;
  }
}
