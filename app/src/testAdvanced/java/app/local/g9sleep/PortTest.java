package app.local.g9sleep;

import static org.junit.Assert.*;

import java.io.*;

public class PortTest {
  @org.junit.Test
  public void chargerIsAllowedOnlyForLighting() {
    assertTrue(G9Port.chargingAllowed(true, 2, 0, true));
    assertTrue(G9Port.chargingAllowed(true, 2, 2, true));
    assertFalse(G9Port.chargingAllowed(false, 2, 2, true));
    assertFalse(G9Port.chargingAllowed(true, 2, 1, true));
    assertFalse(G9Port.chargingAllowed(true, 1, 1, true));
    assertFalse(G9Port.chargingAllowed(true, 2, 2, false));
    assertFalse(G9Port.chargingAllowed(true, 0, 0, true));
  }

  @org.junit.Test
  public void chargingRequiresPositiveAcAndNegativeUsbReading() throws Exception {
    assertTrue(
        G9Port.acOnly(
            new BufferedReader(new StringReader("  AC powered: true\n  USB powered: false\n"))));
    for (String s :
        new String[] {
          "",
          "AC powered: true",
          "AC powered: false\nUSB powered: true",
          "AC powered: true\nUSB powered: true"
        }) assertFalse(G9Port.acOnly(new BufferedReader(new StringReader(s))));
  }

  @org.junit.Test
  public void portStampIgnoresOtherPortAndUsbAddress() throws Exception {
    String ports =
        "host_manager={\ndevice_address=/dev/bus/usb/001/016\nport_manager={\n"
            + "  id=port0\n  connected_at_millis=4419\n  id=port1\n";
    assertEquals(
        6793,
        G9Port.connectionTime(
            new BufferedReader(new StringReader(ports + "connected_at_millis=6793\n"))));
    assertEquals(0, G9Port.connectionTime(new BufferedReader(new StringReader(ports))));
    assertEquals(
        0,
        G9Port.connectionTime(
            new BufferedReader(new StringReader(ports + "connected_at_millis=???"))));
  }

  static boolean guard(String v, String p, String maker, String product, String extra)
      throws Exception {
    String body =
        "host_manager={\ndevices={\nvendor_id="
            + v
            + "\nproduct_id="
            + p
            + "\nmanufacturer_name="
            + maker
            + "\nproduct_name="
            + product
            + "\n"
            + extra
            + "num_connects=42\n";
    return G9Port.onlyG9(new BufferedReader(new StringReader(body)));
  }

  @org.junit.Test
  public void onlyRecognizedSingleController() throws Exception {
    String name = "Legion Gaming Controller G9 2026";
    assertTrue(guard("13623", "4406", "GameSir", name, ""));
    assertTrue(guard("1356", "3302", "Sony Interactive Entertainment", name, ""));
    assertTrue(guard("1118", "654", "2.4G", "Xbox 360 Controller", ""));
    assertTrue(!guard("1118", "654", "Microsoft", "Xbox 360 Controller", ""));
    assertTrue(!guard("13623", "4406", "GameSir", name, "devices={\n"));
    assertTrue(!guard("13623", "4404", "GameSir", name, ""));
    assertTrue(!guard("1356", "3302", "Sony", "DualSense", ""));
  }

  @org.junit.Test
  public void failClosedWhenDumpIsIncomplete() throws Exception {
    for (String dump :
        new String[] {
          "", "num_connects=3", "host_manager={\ndevices={\n", "devices={\nnum_connects=1"
        }) {
      assertFalse(G9Port.onlyG9(new BufferedReader(new StringReader(dump))));
    }
  }
}
