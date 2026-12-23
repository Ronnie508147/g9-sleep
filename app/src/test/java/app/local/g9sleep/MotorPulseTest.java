package app.local.g9sleep;

import static org.junit.Assert.*;

import org.junit.Test;

public class MotorPulseTest {
  @Test
  public void transientFramesHaveNoConfigWrite() {
    assertArrayEquals(new byte[] {4, 0, 0, 0, 0, 0, 0, 0, 0}, MotorPulse.report(0));
    assertArrayEquals(
        new byte[] {4, -1, 1, 0, 0, -1, 1, 0, 0}, MotorPulse.report(MotorPulse.axes(1, 0)));
    assertArrayEquals(
        new byte[] {4, 0, 0, -1, 1, 0, 0, -1, 1}, MotorPulse.report(MotorPulse.axes(0, 1)));
    assertArrayEquals(
        new byte[] {4, 64, 1, -128, 1, 64, 1, -128, 1},
        MotorPulse.report(MotorPulse.axes(.25f, .5f)));
  }

  @Test
  public void tapStopsAtOneSecond() {
    MotorPulse p = new MotorPulse(false, 65535, 67);
    assertEquals(65535, p.at(1066));
    assertEquals(0, p.at(1067));
  }

  @Test
  public void holdChangesGripThenStopsPermanently() {
    MotorPulse p = new MotorPulse(true, MotorPulse.axes(1, 0), 0);
    assertEquals(1, MotorPulse.sides(p.at(10)));
    p.change(MotorPulse.axes(.5f, 1));
    assertEquals(3, MotorPulse.sides(p.at(20)));
    p.change(MotorPulse.axes(0, 1));
    assertEquals(2, MotorPulse.sides(p.at(30)));
    p.change(0);
    p.change(255);
    assertEquals(0, p.at(31));
  }

  @Test
  public void jitterAndBounds() {
    assertEquals(0, MotorPulse.axes(-1, .03f));
    assertEquals(65535, MotorPulse.axes(1.5f, 1));
    assertEquals(0, MotorPulse.axes(Float.NaN, 0));
  }

  @Test
  public void changingPressureDoesNotExtendDeadline() {
    MotorPulse p = new MotorPulse(true, 255, 100);
    p.change(65535);
    assertEquals(65535, p.at(15099));
    assertEquals(0, p.at(15100));
  }
}
