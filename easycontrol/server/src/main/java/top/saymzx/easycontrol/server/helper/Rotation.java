package top.saymzx.easycontrol.server.helper;

import android.util.Log;

import top.saymzx.easycontrol.server.Server;
import top.saymzx.easycontrol.server.entity.Device;

// Turns the phone between portrait and landscape on request, and puts the
// rotation settings back as they were when the session ends. The display guard
// restores them when the server ends, even after a kill. The server restores them
// itself only when no guard holds them.
public final class Rotation {
  private static final String TAG = "EasycontrolRotation";
  public static final int UNKNOWN = 255;
  private static boolean hasSnapshot;
  private static int savedAuto;
  private static int savedUser;
  private static boolean closed;

  private Rotation() {
  }

  public static synchronized void close() {
    closed = true;
  }

  // Runs off the input thread: starting a guard can wait up to 2 s for a previous
  // session's guard, and the input thread must keep reading keepalive messages.
  public static void requestToggle() {
    Thread worker = new Thread(Rotation::toggle, "easycontrol-rotate");
    worker.setDaemon(true);
    worker.start();
  }

  private static synchronized void toggle() {
    if (closed) return;
    try {
      // Start the guard before the snapshot, so a previous session's restore is complete.
      Server.ensureDisplayGuard();
      if (!hasSnapshot) {
        savedAuto = toValue(read("accelerometer_rotation"));
        savedUser = toValue(read("user_rotation"));
        hasSnapshot = true;
      }
      // The guard must hold the snapshot before any setting changes. Without a guard,
      // this marks the change for the server's own restore.
      Server.guardRotation(savedAuto, savedUser);
      int target = Device.deviceRotation % 2 == 0 ? 1 : 0;
      Command.exec("settings", "put", "system", "accelerometer_rotation", "0");
      Command.exec("settings", "put", "system", "user_rotation", String.valueOf(target));
    } catch (Exception error) {
      Log.w(TAG, "Rotate failed", error);
    }
  }

  public static synchronized void restore() {
    if (!hasSnapshot) return;
    if (!Server.guardWillRestoreRotation()) restoreSettings(savedAuto, savedUser);
    hasSnapshot = false;
  }

  public static void restoreSettings(int auto, int user) {
    if (user != UNKNOWN) {
      try {
        Command.exec("settings", "put", "system", "user_rotation", String.valueOf(user));
      } catch (Exception error) {
        Log.w(TAG, "Rotation restore failed", error);
      }
    }
    try {
      Command.exec("settings", "put", "system", "accelerometer_rotation", String.valueOf(auto != UNKNOWN ? auto : 1));
    } catch (Exception error) {
      Log.w(TAG, "Rotation restore failed", error);
    }
  }

  private static String read(String key) throws Exception {
    String value = Command.execReadLine("settings", "get", "system", key);
    return value == null ? "" : value.trim();
  }

  private static int toValue(String value) {
    return value.matches("[0-9]{1,2}") ? Integer.parseInt(value) : UNKNOWN;
  }
}
