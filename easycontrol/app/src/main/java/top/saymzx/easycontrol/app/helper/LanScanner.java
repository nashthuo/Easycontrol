package top.saymzx.easycontrol.app.helper;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class LanScanner {
  private static final int ADB_PORT = 5555;
  private static final int CONNECT_TIMEOUT_MS = 400;
  private static final int SCAN_TIMEOUT_MS = 5000;
  private static final int WORKER_COUNT = 32;

  // A null result means there is no Wi-Fi IPv4 subnet to scan. The active network can be a VPN
  // (for example Tailscale), so pick the Wi-Fi network itself.
  static List<String> findHosts(Context context) {
    return findHosts(context, ADB_PORT, SCAN_TIMEOUT_MS);
  }

  // Same scan, with the saved port and a total time limit (used by AddressFinder).
  static List<String> findHosts(Context context, int port, int timeoutMs) {
    ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
    if (manager == null) return null;
    for (Network network : manager.getAllNetworks()) {
      NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
      if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
      LinkProperties properties = manager.getLinkProperties(network);
      if (properties == null) continue;
      for (LinkAddress linkAddress : properties.getLinkAddresses()) {
        InetAddress address = linkAddress.getAddress();
        if (address instanceof Inet4Address)
          return scanSubnet(network, address.getAddress(), linkAddress.getPrefixLength(), port, timeoutMs);
      }
    }
    return null;
  }

  @SuppressWarnings("deprecation")
  public static String wifiBssid(Context context) {
    try {
      WifiManager wifi = context.getApplicationContext().getSystemService(WifiManager.class);
      WifiInfo info = wifi == null ? null : wifi.getConnectionInfo();
      return AddressPlan.normalBssid(info == null ? null : info.getBSSID());
    } catch (RuntimeException ignored) {
      return "";
    }
  }

  // The default-route gateway of the Wi-Fi network, as dotted text. When the tablet is joined to
  // the phone's hotspot, this is the phone. Null when there is no Wi-Fi IPv4 gateway.
  static String wifiGateway(Context context) {
    ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
    if (manager == null) return null;
    for (Network network : manager.getAllNetworks()) {
      NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
      if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
      LinkProperties properties = manager.getLinkProperties(network);
      if (properties == null) continue;
      for (RouteInfo route : properties.getRoutes()) {
        InetAddress gateway = route.getGateway();
        if (route.isDefaultRoute() && gateway instanceof Inet4Address && !gateway.isAnyLocalAddress())
          return AddressPlan.dotted(AddressPlan.intFromBytes(gateway.getAddress()));
      }
    }
    return null;
  }

  // Only the tablet's own subnet, and never more than its /24 (AddressPlan.scanRange). A prefix
  // below /16 or above /30 scans nothing.
  private static List<String> scanSubnet(Network network, byte[] address, int prefixLength, int port, int timeoutMs) {
    List<String> hosts = new ArrayList<>();
    int own = AddressPlan.intFromBytes(address);
    int[] range = AddressPlan.scanRange(own, prefixLength);
    if (range == null) return hosts;
    List<Callable<String>> probes = new ArrayList<>(254);
    for (int host = range[0]; host <= range[1]; host++) {
      // Skip this tablet: its own adb port would show up.
      if (host == own) continue;
      byte[] target = {(byte) (host >>> 24), (byte) (host >>> 16), (byte) (host >>> 8), (byte) host};
      probes.add(() -> probeHost(network, target, port));
    }

    ExecutorService workers = Executors.newFixedThreadPool(WORKER_COUNT);
    try {
      for (Future<String> probe : workers.invokeAll(probes, timeoutMs, TimeUnit.MILLISECONDS)) {
        if (probe.isCancelled()) continue;
        try {
          String host = probe.get();
          if (host != null) hosts.add(host);
        } catch (ExecutionException ignored) {
          // A failed probe does not prevent the other hosts from being reported.
        }
      }
    } catch (InterruptedException ignored) {
      Thread.currentThread().interrupt();
    } finally {
      workers.shutdownNow();
    }
    return hosts;
  }

  private static String probeHost(Network network, byte[] target, int port) {
    // Use normal routing, not a socket bound to the Wi-Fi network: a VPN such as Tailscale
    // can block bound sockets, while the system still routes the LAN subnet over Wi-Fi.
    try (Socket socket = new Socket()) {
      InetAddress host = InetAddress.getByAddress(target);
      socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
      return host.getHostAddress() + ":" + port;
    } catch (IOException ignored) {
      return null;
    }
  }
}
