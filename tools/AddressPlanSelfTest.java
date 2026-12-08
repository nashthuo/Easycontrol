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
    String homeAp = "aa:bb:cc:00:00:01";
    String hotspotAp = "aa:bb:cc:00:00:02";
    String unknown = AddressPlan.NO_BSSID;

    // Order and duplicates.
    same(AddressPlan.candidates("10.0.0.5:5555", "100.64.0.9:5555", "192.168.43.1", "10.0.0.77:5555", true, homeAp, homeAp),
      "10.0.0.5:5555", "100.64.0.9:5555", "192.168.43.1:5555", "10.0.0.77:5555");
    same(AddressPlan.candidates("10.0.0.5:5555", "10.0.0.5:5555", "10.0.0.5", "10.0.0.5:5555", true, homeAp, homeAp),
      "10.0.0.5:5555");
    same(AddressPlan.candidates(" a:5555 ", "", null, "", true, homeAp, homeAp), "a:5555");
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.43.1", "c:5555", false, homeAp, homeAp), "a:5555", "b:5555");
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.43.1", "192.168.43.1:5555", true, homeAp, homeAp),
      "a:5555", "b:5555", "192.168.43.1:5555");
    same(AddressPlan.candidates("a", "b", "192.168.43.1", "c:1", true, homeAp, homeAp), "a", "b", "c:1");
    same(AddressPlan.candidates("a:5037", "", "192.168.1.1", "", true, homeAp, homeAp), "a:5037", "192.168.1.1:5037");

    // Choice: first in list order that answered, not first to answer.
    List<String> list = AddressPlan.candidates("a:1", "b:1", "9.9.9.9", "c:1", true, homeAp, homeAp);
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

    // BSSID format and saved list.
    eq(homeAp, AddressPlan.normalBssid("AA:BB:CC:00:00:01"));
    eq(homeAp, AddressPlan.normalBssid("  aa:bb:cc:00:00:01  "));
    for (String invalid : Arrays.asList(null, "", unknown, " " + unknown + " ", "00:00:00:00:00:00",
      "FF:FF:FF:FF:FF:FF", "aa:bb:cc:00:01", "aa:bb:cc:00:00:00:01", "aa-bb-cc-00-00-01",
      "aa:bb:gg:00:00:01", "192.168.1.1", "<unknown ssid>")) {
      eq("", AddressPlan.normalBssid(invalid));
    }
    same(AddressPlan.bssids("192.168.1.1," + homeAp), homeAp);
    same(AddressPlan.bssids(" AA:BB:CC:00:00:01 ," + homeAp + "," + hotspotAp), homeAp, hotspotAp);
    same(AddressPlan.bssids(null));
    same(AddressPlan.bssids(""));
    eq(homeAp, AddressPlan.rememberBssid("192.168.1.1", homeAp, AddressPlan.BSSID_LIMIT));
    eq(homeAp, AddressPlan.rememberBssid("192.168.1.1," + homeAp, unknown, AddressPlan.BSSID_LIMIT));
    eq("", AddressPlan.rememberBssid(homeAp, hotspotAp, 0));

    // Home, then the phone hotspot, then home again.
    String saved = AddressPlan.rememberBssid("", homeAp, AddressPlan.BSSID_LIMIT);
    saved = AddressPlan.rememberBssid(saved, hotspotAp, AddressPlan.BSSID_LIMIT);
    eq(hotspotAp + "," + homeAp, saved);
    yes(AddressPlan.knownBssid(homeAp, saved));
    yes(AddressPlan.latestBssid(hotspotAp, saved));
    no(AddressPlan.latestBssid(homeAp, saved));
    no(AddressPlan.knownBssid(unknown, saved));
    no(AddressPlan.latestBssid("", saved));
    no(AddressPlan.knownBssid(homeAp, null));
    no(AddressPlan.latestBssid(homeAp, ""));
    no(AddressPlan.knownBssid("192.168.1.1", "192.168.1.1"));
    no(AddressPlan.latestBssid("192.168.1.1", "192.168.1.1"));

    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.1.1", "c:5555", true, homeAp, saved),
      "a:5555", "b:5555", "192.168.1.1:5555");
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.43.1", "192.168.43.1:5555", true,
      hotspotAp, saved), "a:5555", "b:5555", "192.168.43.1:5555");
    same(AddressPlan.candidates("a:5555", "", "", "c:5555", true, homeAp, saved), "a:5555");
    for (String unfamiliar : Arrays.asList(unknown, "", "aa:bb:cc:00:00:03")) {
      same(AddressPlan.candidates("a:5555", "b:5555", "192.168.1.1", "c:5555", true, unfamiliar, saved),
        "a:5555", "b:5555");
    }
    yes(AddressPlan.mayScan(false, false, true, homeAp, saved));
    no(AddressPlan.mayScan(true, false, true, homeAp, saved));
    no(AddressPlan.mayScan(false, true, true, homeAp, saved));
    no(AddressPlan.mayScan(false, false, false, homeAp, saved));
    no(AddressPlan.mayScan(false, false, true, unknown, saved));
    no(AddressPlan.mayScan(false, false, true, "aa:bb:cc:00:00:03", saved));

    // A connection at home makes home the most recent access point again.
    saved = AddressPlan.rememberBssid(saved, homeAp, AddressPlan.BSSID_LIMIT);
    eq(homeAp + "," + hotspotAp, saved);
    same(AddressPlan.candidates("a:5555", "b:5555", "192.168.1.1", "c:5555", true, homeAp, saved),
      "a:5555", "b:5555", "192.168.1.1:5555", "c:5555");
    eq(saved, AddressPlan.rememberBssid(saved, "", AddressPlan.BSSID_LIMIT));
    for (int index = 3; index <= 6; index++) {
      saved = AddressPlan.rememberBssid(saved, "aa:bb:cc:00:00:0" + index, AddressPlan.BSSID_LIMIT);
    }
    same(AddressPlan.bssids(saved), "aa:bb:cc:00:00:06", "aa:bb:cc:00:00:05",
      "aa:bb:cc:00:00:04", "aa:bb:cc:00:00:03", homeAp);
    no(AddressPlan.knownBssid(hotspotAp, saved));
    // The limit holds also when the current access point is unknown, and old IP values go.
    eq("aa:bb:cc:00:00:06,aa:bb:cc:00:00:05", AddressPlan.rememberBssid(
      "192.168.1.1,aa:bb:cc:00:00:06,10.0.0.1,aa:bb:cc:00:00:05,aa:bb:cc:00:00:04", unknown, 2));
    eq(hotspotAp + "," + homeAp, AddressPlan.rememberBssid(homeAp + ",192.168.43.1", hotspotAp, 5));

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
