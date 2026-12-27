package app.local.g9sleep;

import static app.local.g9sleep.GuardState.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class GuardStateTest {
  @Test
  public void onlyResumeAfterAnAuthorizedOptedInConnection() {
    for (int bits = 0; bits < 64; bits++) {
      boolean requested = (bits & 1) != 0;
      boolean wanted = (bits & 2) != 0;
      boolean granted = (bits & 4) != 0;
      boolean conflict = (bits & 8) != 0;
      boolean notification = (bits & 16) != 0;
      boolean bound = (bits & 32) != 0;
      GuardState state = evaluate(requested, wanted, granted, conflict, notification, bound);
      boolean eligible = requested && wanted && granted && !conflict && notification;
      assertEquals(eligible, state.canRun());
      assertEquals(eligible && bound, state == READY);
      assertEquals(eligible && !bound, state == WAITING);
    }
  }

  @Test
  public void stickyRestartMayPrecedeBinding() {
    assertEquals(WAITING, evaluate(true, true, true, false, true, false));
    assertEquals(READY, evaluate(true, true, true, false, true, true));
    assertEquals(OFF, evaluate(false, true, true, false, true, true));
  }

  @Test
  public void neverReportProtectionRunningFromPreferencesAlone() {
    for (GuardState state : values()) {
      assertFalse(state.description(false).contains("运行中"));
      assertEquals(state == READY, state.description(true).contains("运行中"));
    }
  }

  @Test
  public void distinguishUserActionFromWaitingForAndroid() {
    assertEquals(NO_ACCESS, evaluate(true, true, false, false, true, false));
    assertEquals(NO_SHORTCUT, evaluate(true, false, true, false, true, true));
    assertEquals(CONFLICT, evaluate(true, true, true, true, true, true));
    assertEquals(NO_NOTIFICATION, evaluate(true, true, true, false, false, true));
  }
}
