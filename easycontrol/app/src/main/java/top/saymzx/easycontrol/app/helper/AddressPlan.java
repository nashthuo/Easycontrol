package top.saymzx.easycontrol.app.helper;

import java.util.ArrayList;
import java.util.List;

// The pure rules for finding a phone. This class has no Android imports, so a plain
// main() self-test (tools/AddressPlanSelfTest.java) can run it without a device.
public final class AddressPlan {
  public static final int DEFAULT_PORT = 5555;

  private AddressPlan() {
  }

  public static String clean(String address) {
    return address == null ? "" : address.trim();
  }

  // Order: 1 first address, 2 fallback address, 3 Wi-Fi gateway (the phone is the hotspot),
  // 4 last address that worked. Addresses 3 and 4 only join when a phone serial is saved,
  // because without it they could not be checked. No empty entries, no duplicates.
  public static List<String> candidates(String first, String fallback, String gatewayHost,
                                        String lastGood, boolean serialKnown) {
    List<String> list = new ArrayList<>(4);
    add(list, first);
    add(list, fallback);
    if (serialKnown) {
      String host = clean(gatewayHost);
      if (!host.isEmpty() && portOf(first) > 0) add(list, host + ":" + portOf(first));
      add(list, lastGood);
    }
    return list;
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
