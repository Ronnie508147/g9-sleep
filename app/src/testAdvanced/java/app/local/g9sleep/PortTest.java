package app.local.g9sleep;

import static org.junit.Assert.*;

import java.io.*;

public class PortTest {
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
