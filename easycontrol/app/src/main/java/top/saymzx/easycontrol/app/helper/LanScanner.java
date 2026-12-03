package top.saymzx.easycontrol.app.helper;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;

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

final class LanScanner {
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
        if (address instanceof Inet4Address) return scanSubnet(network, address.getAddress(), port, timeoutMs);
      }
    }
    return null;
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

  private static List<String> scanSubnet(Network network, byte[] address, int port, int timeoutMs) {
    List<Callable<String>> probes = new ArrayList<>(254);
    for (int host = 1; host <= 254; host++) {
      // Skip this tablet: its own adb port would show up.
      if ((address[3] & 0xff) == host) continue;
      byte[] target = {address[0], address[1], address[2], (byte) host};
      probes.add(() -> probeHost(network, target, port));
    }

    List<String> hosts = new ArrayList<>();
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
