package top.saymzx.easycontrol.app.helper;

import android.content.Context;
import android.util.Log;
import android.util.Pair;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import top.saymzx.easycontrol.adb.Adb;
import top.saymzx.easycontrol.adb.AdbKeyPair;
import top.saymzx.easycontrol.app.entity.AppData;
import top.saymzx.easycontrol.app.entity.Device;

// Finds the phone by itself. The candidate order and the safety rules live in AddressPlan.
// Probe the candidates in parallel and use the first one (in list order) that connects. An address
// that is not address 1 or 2 is used only when the adb device on it has the saved serial. The tablet
// signs its adb key for a host before it can read the serial, so candidates 3 and 4 and the subnet
// scan run only on a Wi-Fi access point (BSSID) where this phone connected before. Candidate 4 runs
// only on the most recent one. With an unknown BSSID (no Location permission, Location off, no
// Wi-Fi) only the typed addresses are used. The BSSID and the serial are never logged.
public final class AddressFinder {
  private static final String TAG = "EasycontrolFinder";
  private static final int PROBE_TIMEOUT_MS = 1500;
  private static final int SCAN_TIMEOUT_MS = 4000;
  private static final int MAX_SCAN_TRIES = 4;

  public interface Cancel {
    boolean cancelled();
  }

  public interface Reuse {
    // A live adb transport for this exact address, or null.
    Adb live(String address);
  }

  public interface Adopt {
    // Called with each new transport before it connects, so the owner can close it on cancel.
    void adopt(Adb adb, String address) throws InterruptedException;
  }

  public static final class BadAddress extends IOException {
    BadAddress() {
      super("Bad address");
    }
  }

  // No candidate gave a connection. "last" is the cause to show. "first" is the cause of the
  // first address, or null when only one address was tried.
  public static final class Failure extends IOException {
    public final Exception first;
    public final Exception last;

    Failure(Exception first, Exception last) {
      super(last.getMessage(), last);
      this.first = first;
      this.last = last;
    }
  }

  private static final class WrongPhone extends IOException {
    WrongPhone() {
      super("Not the saved phone");
    }
  }

  private AddressFinder() {
  }

  // Blocking. Call it from a worker thread. Returns a connected adb transport.
  public static Adb connect(Context context, Device device, AdbKeyPair keyPair, Runnable awaitingApproval,
                            Cancel cancel, Reuse reuse, Adopt adopt) throws Exception {
    String first = AddressPlan.clean(device.address);
    String fallback = AddressPlan.clean(device.fallbackAddress);
    boolean serialKnown = !AddressPlan.clean(device.serial).isEmpty();
    String gateway = AddressPlan.clean(LanScanner.wifiGateway(context));
    String bssid = LanScanner.wifiBssid(context);
    String savedBssids = device.knownBssids;
    String state = "unreadable";
    if (!bssid.isEmpty()) {
      if (AddressPlan.latestBssid(bssid, savedBssids)) state = "latest";
      else if (AddressPlan.knownBssid(bssid, savedBssids)) state = "known";
      else state = "new";
    }
    Log.i(TAG, "Wi-Fi network: " + state);
    List<String> candidates = AddressPlan.candidates(first, fallback, gateway, device.lastAddress,
      serialKnown, bssid, savedBssids);
    if (candidates.isEmpty()) throw new BadAddress();

    // Errors of the addresses the user typed. They decide the message when nothing connects.
    Map<String, Exception> errors = new HashMap<>();
    Adb found = null;
    boolean trustedAnswered = false;
    ExecutorService workers = Executors.newFixedThreadPool(candidates.size());
    try {
      List<Future<Exception>> probes = new ArrayList<>(candidates.size());
      for (String address : candidates) probes.add(workers.submit(() -> tcpProbe(address)));
      // In list order, and at once: a good first address never waits for a slow one after it.
      for (int index = 0; index < candidates.size() && found == null; index++) {
        String address = candidates.get(index);
        boolean trusted = AddressPlan.isTrusted(address, first, fallback);
        Exception failure = result(probes.get(index));
        throwIfCancelled(cancel);
        if (failure != null) {
          if (trusted) errors.put(address, failure);
          continue;
        }
        trustedAnswered |= trusted;
        found = tryOpen(device, address, trusted, bssid, errors, keyPair, awaitingApproval, reuse, adopt);
      }
    } finally {
      workers.shutdownNow();
    }
    if (AddressPlan.mayScan(found != null, trustedAnswered, serialKnown, bssid, savedBssids)) {
      throwIfCancelled(cancel);
      List<String> scanned = LanScanner.findHosts(context, AddressPlan.portOrDefault(first), SCAN_TIMEOUT_MS);
      for (String address : AddressPlan.newHosts(candidates, scanned, MAX_SCAN_TRIES)) {
        throwIfCancelled(cancel);
        found = tryOpen(device, address, false, bssid, errors, keyPair, awaitingApproval, reuse, adopt);
        if (found != null) break;
      }
    }
    if (found != null) return found;

    List<Exception> causes = new ArrayList<>();
    for (String address : candidates) {
      Exception error = errors.get(address);
      if (error != null) causes.add(error);
    }
    if (causes.isEmpty()) causes.add(new IOException("No address answered"));
    throw new Failure(causes.size() > 1 ? causes.get(0) : null, causes.get(causes.size() - 1));
  }

  // A connected transport, or null with the reason saved for an address the user typed.
  private static Adb tryOpen(Device device, String address, boolean trusted, String bssid,
                             Map<String, Exception> errors, AdbKeyPair keyPair, Runnable awaitingApproval,
                             Reuse reuse, Adopt adopt) throws InterruptedException {
    try {
      Adb live = reuse == null ? null : reuse.live(address);
      return live != null ? live : open(device, address, trusted, bssid, keyPair, awaitingApproval, adopt);
    } catch (InterruptedException error) {
      throw error;
    } catch (Exception error) {
      if (trusted) errors.put(address, error);
      else Log.i(TAG, "Skipped an address that is not the saved phone");
      return null;
    }
  }

  private static Adb open(Device device, String address, boolean trusted, String bssid, AdbKeyPair keyPair,
                          Runnable awaitingApproval, Adopt adopt) throws Exception {
    Pair<String, Integer> endpoint = AppData.publicTools.getIpAndPort(address);
    if (endpoint == null) throw new BadAddress();
    Adb adb = new Adb(endpoint.first, endpoint.second);
    try {
      if (adopt != null) adopt.adopt(adb, address);
      // A phone that is not address 1 or 2 never gets an approval prompt from this tablet.
      adb.connect(keyPair, awaitingApproval, trusted);
      boolean needSerial = !trusted || AddressPlan.clean(device.serial).isEmpty();
      String serial = needSerial ? readSerial(adb) : "";
      if (!AddressPlan.serialAccepts(address, device.address, device.fallbackAddress, device.serial, serial))
        throw new WrongPhone();
      remember(device, address, trusted, serial, bssid);
      return adb;
    } catch (Exception error) {
      adb.close();
      throw error;
    }
  }

  // ro.serialno over adb. An empty text means the serial could not be read. Never logged.
  private static String readSerial(Adb adb) throws InterruptedException {
    try {
      String serial = adb.runAdbCmd("getprop ro.serialno").trim();
      return serial.matches("[A-Za-z0-9._:-]{1,64}") && !serial.equalsIgnoreCase("unknown") ? serial : "";
    } catch (IOException ignored) {
      return "";
    }
  }

  private static void remember(Device device, String address, boolean trusted, String serial, String bssid) {
    if (device.id == null || AppData.dbHelper == null) return;
    try {
      String savedSerial = AddressPlan.clean(device.serial);
      String newSerial = trusted && savedSerial.isEmpty() && !serial.isEmpty() ? serial : savedSerial;
      String networks = AddressPlan.rememberBssid(device.knownBssids, bssid, AddressPlan.BSSID_LIMIT);
      if (newSerial.equals(savedSerial) && address.equals(device.lastAddress)
        && networks.equals(AddressPlan.clean(device.knownBssids))) return;
      // One write, and only while the saved row still has the addresses of this connection.
      if (AppData.dbHelper.saveDiscovery(device.id, device.address, device.fallbackAddress,
        newSerial, address, networks)) {
        device.serial = newSerial;
        device.lastAddress = address;
        device.knownBssids = networks;
      }
    } catch (RuntimeException ignored) {
      Log.w(TAG, "Could not save the phone address");
    }
  }

  // The answer of one probe: null = the port is open.
  private static Exception result(Future<Exception> probe) throws InterruptedException {
    try {
      return probe.get(PROBE_TIMEOUT_MS + 500, TimeUnit.MILLISECONDS);
    } catch (TimeoutException error) {
      return new SocketTimeoutException("Probe timed out");
    } catch (ExecutionException error) {
      return new IOException("Probe failed");
    }
  }

  // Normal routing, like the LAN scan: a VPN such as Tailscale must carry its own addresses.
  private static Exception tcpProbe(String address) {
    Pair<String, Integer> endpoint = AppData.publicTools.getIpAndPort(address);
    if (endpoint == null) return new BadAddress();
    try (Socket socket = new Socket()) {
      socket.connect(new InetSocketAddress(endpoint.first, endpoint.second), PROBE_TIMEOUT_MS);
      return null;
    } catch (IOException error) {
      return error;
    }
  }

  private static void throwIfCancelled(Cancel cancel) throws InterruptedException {
    if (cancel != null && cancel.cancelled()) throw new InterruptedException();
  }
}
