import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import top.saymzx.easycontrol.app.helper.AddressPlan;

// Plain self-test, no device and no library. Run from the repo root:
//   javac -d build/selftest easycontrol/app/src/main/java/top/saymzx/easycontrol/app/helper/AddressPlan.java tools/AddressPlanSelfTest.java
//   java -cp build/selftest AddressPlanSelfTest
public class AddressPlanSelfTest {
  private static int checks;

  public static void main(String[] args) {
    // Order and duplicates.
    same(AddressPlan.candidates("10.0.0.5:5555", "100.64.0.9:5555", "192.168.43.1", "10.0.0.77:5555", true, true),
      "10.0.0.5:5555", "100.64.0.9:5555", "192.168.43.1:5555", "10.0.0.77:5555");
    same(AddressPlan.candidates("10.0.0.5:5555", "10.0.0.5:5555", "10.0.0.5", "10.0.0.5:5555", true, true),
      "10.0.0.5:5555");
    same(AddressPlan.candidates(" a:5555 ", "", null, "", true, true), "a:5555");
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.43.1", "c:5555", false, true), "a:5555", "b:5555");
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.43.1", "192.168.43.1:5555", true, true),
      "a:5555", "b:5555", "192.168.43.1:5555");
    same(AddressPlan.candidates("a", "b", "192.168.43.1", "c:1", true, true), "a", "b", "c:1");
    same(AddressPlan.candidates("a:5037", "", "192.168.1.1", "", true, true), "a:5037", "192.168.1.1:5037");

    // Choice: first in list order that answered, not first to answer.
    List<String> list = AddressPlan.candidates("a:1", "b:1", "9.9.9.9", "c:1", true, true);
    same(AddressPlan.answeredInOrder(list, new boolean[]{false, true, true, true}), "b:1", "9.9.9.9:1", "c:1");
    same(AddressPlan.answeredInOrder(list, new boolean[]{false, false, false, false}));
    same(AddressPlan.answeredInOrder(list, new boolean[]{true}), "a:1");

    // Gateway int to dotted text.
    eq("192.168.43.1", AddressPlan.dotted(AddressPlan.intFromBytes(new byte[]{(byte) 192, (byte) 168, 43, 1})));
    eq("10.0.0.1", AddressPlan.dotted(0x0A000001));
    eq("255.255.255.255", AddressPlan.dotted(-1));
    eq("192.168.43.1", AddressPlan.dottedFromLittleEndian(0x012BA8C0));
    eq("0.0.0.0", AddressPlan.dotted(0));

    // Serial safety.
    yes(AddressPlan.serialAccepts("a:1", "a:1", "b:1", "", ""));
    yes(AddressPlan.serialAccepts("b:1", "a:1", "b:1", "", "x"));
    yes(AddressPlan.serialAccepts("c:1", "a:1", "b:1", "ABC", "ABC"));
    no(AddressPlan.serialAccepts("c:1", "a:1", "b:1", "ABC", "ABD"));
    no(AddressPlan.serialAccepts("c:1", "a:1", "b:1", "ABC", ""));
    no(AddressPlan.serialAccepts("c:1", "a:1", "b:1", "", "ABC"));
    no(AddressPlan.serialAccepts("c:1", "a:1", "b:1", "", ""));
    no(AddressPlan.serialAccepts("c:1", "a:1", "b:1", null, null));
    yes(AddressPlan.isTrusted(" a:1 ", "a:1", ""));
    no(AddressPlan.isTrusted("", "", ""));

    // Ports, hosts and scan results.
    eq(5555, AddressPlan.portOf("1.2.3.4:5555"));
    eq(-1, AddressPlan.portOf("1.2.3.4"));
    eq(-1, AddressPlan.portOf("1.2.3.4:99999"));
    eq(5555, AddressPlan.portOrDefault("host"));
    eq(5037, AddressPlan.portOrDefault("[fe80::1]:5037"));
    eq("1.2.3.4", AddressPlan.hostOf("1.2.3.4:5555"));
    eq("fe80::1", AddressPlan.hostOf("[fe80::1]:5037"));
    same(AddressPlan.newHosts(Arrays.asList("a:1", "b:1"), Arrays.asList("b:1", "d:1", "d:1", "e:1", "f:1"), 2),
      "d:1", "e:1");
    same(AddressPlan.newHosts(Collections.<String>emptyList(), null, 4));

    // The last good address only joins on the same Wi-Fi network. The gateway host always joins.
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.43.1", "c:5555", true, false),
      "a:5555", "b:5555", "192.168.43.1:5555");
    same(AddressPlan.candidates("a:5555", "", "", "c:5555", true, false), "a:5555");
    yes(AddressPlan.sameNetwork("192.168.1.1", " 192.168.1.1 "));
    no(AddressPlan.sameNetwork("192.168.1.1", "192.168.2.1"));
    no(AddressPlan.sameNetwork("", ""));
    no(AddressPlan.sameNetwork(null, null));
    no(AddressPlan.sameNetwork("192.168.1.1", ""));
    no(AddressPlan.sameNetwork("", "192.168.1.1"));

    // Up to 3 saved networks, most recent first.
    same(AddressPlan.gateways("a, b ,,a"), "a", "b");
    same(AddressPlan.gateways(null));
    same(AddressPlan.gateways(""));
    same(AddressPlan.gateways("192.168.1.1"), "192.168.1.1");
    eq("192.168.1.1", AddressPlan.rememberGateway("", "192.168.1.1", 3));
    eq("192.168.43.1,192.168.1.1", AddressPlan.rememberGateway("192.168.1.1", "192.168.43.1", 3));
    eq("b,a,c", AddressPlan.rememberGateway("a,b,c", "b", 3));
    eq("d,a,b", AddressPlan.rememberGateway("a,b,c", "d", 3));
    eq("a,b", AddressPlan.rememberGateway(" a , ,a,b", "", 3));
    eq("", AddressPlan.rememberGateway(null, null, 3));
    eq("e,a", AddressPlan.rememberGateway("a,b,c,d", "e", 2));
    eq("a,b,c", AddressPlan.rememberGateway("a,b,c", "a", 3));
    eq("a", AddressPlan.rememberGateway("a", "x,y", 3));
    eq("", AddressPlan.rememberGateway("a,b", "c", 0));
    yes(AddressPlan.sameNetwork("a", "a,b"));
    no(AddressPlan.sameNetwork("b", "a,b"));
    no(AddressPlan.sameNetwork("", "a,b"));
    yes(AddressPlan.sameNetwork(" a ", " a ,b"));
    yes(AddressPlan.knownNetwork("b", "a,b,c"));
    yes(AddressPlan.knownNetwork("c", "a,b,c"));
    no(AddressPlan.knownNetwork("d", "a,b,c"));
    no(AddressPlan.knownNetwork("", "a,b"));
    no(AddressPlan.knownNetwork(null, "a"));
    no(AddressPlan.knownNetwork("a", ""));
    no(AddressPlan.knownNetwork("a", null));
    yes(AddressPlan.knownNetwork("192.168.1.1", "192.168.1.1"));

    // Home, then the phone's hotspot, then home again: no address 4 at home, but the scan is on.
    String saved = AddressPlan.rememberGateway("", "192.168.1.1", 3);
    saved = AddressPlan.rememberGateway(saved, "192.168.43.1", 3);
    no(AddressPlan.sameNetwork("192.168.1.1", saved));
    yes(AddressPlan.knownNetwork("192.168.1.1", saved));
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.1.1", "192.168.43.1:5555", true,
      AddressPlan.sameNetwork("192.168.1.1", saved)), "a:5555", "b:5555", "192.168.1.1:5555");
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.43.1", "192.168.43.1:5555", true,
      AddressPlan.sameNetwork("192.168.43.1", saved)), "a:5555", "b:5555", "192.168.43.1:5555");
    // The scan finds the phone at home: home is the most recent network again, address 4 joins.
    saved = AddressPlan.rememberGateway(saved, "192.168.1.1", 3);
    eq("192.168.1.1,192.168.43.1", saved);
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.1.1", "192.168.1.77:5555", true,
      AddressPlan.sameNetwork("192.168.1.1", saved)),
      "a:5555", "b:5555", "192.168.1.1:5555", "192.168.1.77:5555");
    // No Wi-Fi (empty gateway): the list stays as it is, and nothing matches.
    eq(saved, AddressPlan.rememberGateway(saved, "", 3));
    no(AddressPlan.sameNetwork("", saved));
    no(AddressPlan.knownNetwork("", saved));
    String fourth = AddressPlan.rememberGateway("c,b,a", "d", 3);
    eq("d,c,b", fourth);
    no(AddressPlan.knownNetwork("a", fourth));

    // Scan range: the own subnet, never wider than a /24, nothing below /16 or above /30.
    int home = AddressPlan.intFromBytes(new byte[]{(byte) 192, (byte) 168, 1, 77});
    range(AddressPlan.scanRange(home, 24), "192.168.1.1", "192.168.1.254");
    range(AddressPlan.scanRange(home, 16), "192.168.1.1", "192.168.1.254");
    range(AddressPlan.scanRange(home, 20), "192.168.1.1", "192.168.1.254");
    range(AddressPlan.scanRange(home, 28), "192.168.1.65", "192.168.1.78");
    range(AddressPlan.scanRange(home, 30), "192.168.1.77", "192.168.1.78");
    range(AddressPlan.scanRange(AddressPlan.intFromBytes(new byte[]{10, 0, 0, 5}), 8));
    range(AddressPlan.scanRange(home, 15));
    range(AddressPlan.scanRange(home, 31));
    range(AddressPlan.scanRange(home, 32));
    range(AddressPlan.scanRange(AddressPlan.intFromBytes(new byte[]{127, (byte) 255, (byte) 255, 9}), 24),
      "127.255.255.1", "127.255.255.254");

    System.out.println("AddressPlanSelfTest OK (" + checks + " checks)");
  }

  private static void range(int[] actual, String... expected) {
    checks++;
    if (expected.length == 0) {
      if (actual != null) throw new AssertionError("expected no range");
      return;
    }
    if (actual == null || !AddressPlan.dotted(actual[0]).equals(expected[0])
      || !AddressPlan.dotted(actual[1]).equals(expected[1]))
      throw new AssertionError("expected " + Arrays.asList(expected) + " but got "
        + (actual == null ? "null" : AddressPlan.dotted(actual[0]) + ".." + AddressPlan.dotted(actual[1])));
  }

  private static void same(List<String> actual, String... expected) {
    checks++;
    if (!actual.equals(Arrays.asList(expected)))
      throw new AssertionError("expected " + Arrays.asList(expected) + " but got " + actual);
  }

  private static void eq(Object expected, Object actual) {
    checks++;
    if (!expected.equals(actual)) throw new AssertionError("expected " + expected + " but got " + actual);
  }

  private static void yes(boolean value) {
    checks++;
    if (!value) throw new AssertionError("expected true");
  }

  private static void no(boolean value) {
    checks++;
    if (value) throw new AssertionError("expected false");
  }
}
