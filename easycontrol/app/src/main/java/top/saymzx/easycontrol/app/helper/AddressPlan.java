package top.saymzx.easycontrol.app.helper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// The pure rules for finding a phone. This class has no Android imports, so a plain
// main() self-test (tools/AddressPlanSelfTest.java) can run it without a device.
public final class AddressPlan {
  public static final int DEFAULT_PORT = 5555;
  public static final int BSSID_LIMIT = 5;
  public static final String NO_BSSID = "02:00:00:00:00:00";

  private AddressPlan() {
  }

  public static String clean(String address) {
    return address == null ? "" : address.trim();
  }

  // Always use the typed addresses first. Automatic addresses need a saved phone serial.
  // Use the gateway on a known access point. Use the last good address on the most recent one.
  public static List<String> candidates(String first, String fallback, String gatewayHost,
                                        String lastGood, boolean serialKnown, String bssid,
                                        String savedBssids) {
    List<String> list = new ArrayList<>(4);
    add(list, first);
    add(list, fallback);
    if (serialKnown && knownBssid(bssid, savedBssids)) {
      String host = clean(gatewayHost);
      int port = portOf(first);
      if (!host.isEmpty() && port > 0) add(list, host + ":" + port);
      if (latestBssid(bssid, savedBssids)) add(list, lastGood);
    }
    return list;
  }

  // Lower-case "aa:bb:cc:dd:ee:ff", or "" when the BSSID is unknown (null, not a MAC, or the
  // placeholder Android gives without Location).
  public static String normalBssid(String raw) {
    String value = clean(raw).toLowerCase(Locale.ROOT);
    if (value.equals(NO_BSSID) || value.equals("00:00:00:00:00:00")
      || value.equals("ff:ff:ff:ff:ff:ff")) return "";
    return value.matches("[0-9a-f]{2}(:[0-9a-f]{2}){5}") ? value : "";
  }

  // Read saved access points in order. Drop invalid entries and duplicates.
  public static List<String> bssids(String saved) {
    List<String> list = new ArrayList<>();
    for (String entry : clean(saved).split(",")) add(list, normalBssid(entry));
    return list;
  }

  // Move a valid current BSSID to the front and keep at most limit entries. Old gateway IP values
  // in the saved text are dropped.
  public static String rememberBssid(String saved, String current, int limit) {
    if (limit < 1) return "";
    List<String> list = bssids(saved);
    String bssid = normalBssid(current);
    if (!bssid.isEmpty()) {
      list.remove(bssid);
      list.add(0, bssid);
    }
    list = list.subList(0, Math.min(list.size(), limit));
    StringBuilder result = new StringBuilder();
    for (String entry : list) {
      if (result.length() > 0) result.append(',');
      result.append(entry);
    }
    return result.toString();
  }

  // True when the current access point is one of the saved ones.
  public static boolean knownBssid(String current, String saved) {
    String bssid = normalBssid(current);
    return !bssid.isEmpty() && bssids(saved).contains(bssid);
  }

  // True when the current access point is the most recent saved one.
  public static boolean latestBssid(String current, String saved) {
    String bssid = normalBssid(current);
    List<String> list = bssids(saved);
    return !bssid.isEmpty() && !list.isEmpty() && bssid.equals(list.get(0));
  }

  // Scan a known access point only if no candidate connected and no typed address answered.
  public static boolean mayScan(boolean found, boolean trustedAnswered, boolean serialKnown,
                                String bssid, String savedBssids) {
    return !found && !trustedAnswered && serialKnown && knownBssid(bssid, savedBssids);
  }

  // The hosts to scan around "address" (an int in network order) for a subnet prefix length:
  // {first, last}, or null when there is nothing safe to scan. Never wider than a /24, and
  // never a prefix below /16 or above /30. The network and broadcast addresses are left out.
  public static int[] scanRange(int address, int prefixLength) {
    if (prefixLength < 16 || prefixLength > 30) return null;
    int prefix = Math.max(prefixLength, 24);
    int mask = -1 << (32 - prefix);
    return new int[]{(address & mask) + 1, (address | ~mask) - 1};
  }

  // Addresses 1 and 2 are the ones the user typed. They need no serial check.
  public static boolean isTrusted(String address, String first, String fallback) {
    String value = clean(address);
    if (value.isEmpty()) return false;
    return value.equals(clean(first)) || value.equals(clean(fallback));
  }

  // The candidates that answered the probe, in candidate order, not in answer order.
  public static List<String> answeredInOrder(List<String> candidates, boolean[] answered) {
    List<String> result = new ArrayList<>(candidates.size());
    for (int index = 0; index < candidates.size(); index++) {
      if (index < answered.length && answered[index]) result.add(candidates.get(index));
    }
    return result;
  }

  // An address that is not 1 or 2 is used only when the phone behind it has the saved serial.
  public static boolean serialAccepts(String address, String first, String fallback,
                                      String savedSerial, String actualSerial) {
    if (isTrusted(address, first, fallback)) return true;
    String saved = clean(savedSerial);
    String actual = clean(actualSerial);
    return !saved.isEmpty() && !actual.isEmpty() && saved.equals(actual);
  }

  // Scan results that were not probed already, in scan order, at most "limit" of them.
  public static List<String> newHosts(List<String> known, List<String> scanned, int limit) {
    List<String> result = new ArrayList<>();
    if (scanned == null) return result;
    for (String host : scanned) {
      String value = clean(host);
      if (value.isEmpty() || known.contains(value) || result.contains(value)) continue;
      if (result.size() >= limit) break;
      result.add(value);
    }
    return result;
  }

  // "host:port" -> port, or -1 when there is no valid port.
  public static int portOf(String address) {
    String value = clean(address);
    int colon = value.lastIndexOf(':');
    if (colon < 0 || colon == value.length() - 1) return -1;
    try {
      int port = Integer.parseInt(value.substring(colon + 1));
      return port > 0 && port <= 65535 ? port : -1;
    } catch (NumberFormatException ignored) {
      return -1;
    }
  }

  public static int portOrDefault(String address) {
    int port = portOf(address);
    return port > 0 ? port : DEFAULT_PORT;
  }

  // "host:port" -> host, without the brackets of an IPv6 address.
  public static String hostOf(String address) {
    String value = clean(address);
    int colon = value.lastIndexOf(':');
    String host = colon < 0 ? value : value.substring(0, colon);
    if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
    return host;
  }

  // Four IPv4 bytes in network order (a.b.c.d) to one int, and back to dotted text.
  public static int intFromBytes(byte[] bytes) {
    return ((bytes[0] & 0xff) << 24) | ((bytes[1] & 0xff) << 16) | ((bytes[2] & 0xff) << 8) | (bytes[3] & 0xff);
  }

  public static String dotted(int address) {
    return ((address >>> 24) & 0xff) + "." + ((address >>> 16) & 0xff) + "."
      + ((address >>> 8) & 0xff) + "." + (address & 0xff);
  }

  // WifiManager.DhcpInfo keeps the address with the first byte in the lowest bits.
  public static String dottedFromLittleEndian(int address) {
    return dotted(Integer.reverseBytes(address));
  }

  private static void add(List<String> list, String address) {
    String value = clean(address);
    if (!value.isEmpty() && !list.contains(value)) list.add(value);
  }
}
