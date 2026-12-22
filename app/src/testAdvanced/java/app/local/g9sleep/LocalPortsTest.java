package app.local.g9sleep;

import static org.junit.Assert.*;

import java.net.InetAddress;
import org.junit.Test;

public class LocalPortsTest {
  @Test
  public void onlyOptionalDecimalPort() {
    assertEquals(0, LocalPorts.parse(""));
    assertEquals(1024, LocalPorts.parse("1024"));
    assertEquals(65535, LocalPorts.parse("65535"));
    for (String invalid :
        new String[] {"0", "1023", "65536", "-1000", "123456", "host:5555", "3333\n", "1234;id"})
      assertEquals(-1, LocalPorts.parse(invalid));
  }

  @Test
  public void restrictAddress() throws Exception {
    assertTrue(InetAddress.getByName(LocalPorts.LOOPBACK).isLoopbackAddress());
    assertTrue(LocalPorts.local(InetAddress.getByName("::1")));
    for (String invalid : new String[] {"0.0.0.0", "224.0.0.251", "192.0.2.87", "2001:db8::11"})
      assertFalse(LocalPorts.local(InetAddress.getByName(invalid)));
    assertFalse(LocalPorts.local(null));
  }

  @Test
  public void requireSixDigitsIncludingLeadingZeros() {
    assertTrue(LocalAdb.codeValid("012345"));
    for (String invalid : new String[] {null, "01234", "1234567", "１２３４５６", "12345x", "123456\n"})
      assertFalse(LocalAdb.codeValid(invalid));
  }
}
