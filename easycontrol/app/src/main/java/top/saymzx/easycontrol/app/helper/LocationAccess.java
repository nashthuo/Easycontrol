package top.saymzx.easycontrol.app.helper;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import top.saymzx.easycontrol.app.R;
import top.saymzx.easycontrol.app.entity.AppData;

// Android shows the Wi-Fi access point (BSSID) only to an app with precise Location, and only
// while Location is on. "Find the phone by itself" needs the BSSID. Without it, the app uses only
// the typed addresses. The app asks once by itself; after that only a tap asks again.
public final class LocationAccess {
  private static final String FINE = Manifest.permission.ACCESS_FINE_LOCATION;
  // Android 12 and later ignore a FINE request without COARSE.
  private static final String COARSE = Manifest.permission.ACCESS_COARSE_LOCATION;
  private static final int REQUEST_CODE = 7301;

  private LocationAccess() {
  }

  public static boolean granted(Context context) {
    return context.checkSelfPermission(FINE) == PackageManager.PERMISSION_GRANTED;
  }

  // True when the permission is missing, or when Location is off (Android 9 and later can tell).
  public static boolean missing(Context context) {
    if (!granted(context)) return true;
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
    LocationManager manager = context.getSystemService(LocationManager.class);
    return manager != null && !manager.isLocationEnabled();
  }

  public interface OnClose {
    // allowed is true after "Allow": Android then shows its own prompt.
    void closed(boolean allowed);
  }

  // Shows the explanation one time only (also when the user taps "Not now").
  // Returns true when the dialog shows; onClose runs when it closes.
  public static boolean askOnce(Activity activity, OnClose onClose) {
    if (activity.isFinishing() || activity.isDestroyed()
      || granted(activity) || AppData.setting.getAskedLocation()) return false;
    AppData.setting.setAskedLocation(true);
    boolean[] allowed = {false};
    new AlertDialog.Builder(activity)
      .setTitle(R.string.location_title)
      .setMessage(R.string.location_message)
      .setPositiveButton(R.string.location_allow, (dialog, which) -> {
        allowed[0] = true;
        request(activity);
      })
      .setNegativeButton(R.string.location_not_now, null)
      .setOnDismissListener(dialog -> onClose.closed(allowed[0]))
      .show();
    return true;
  }

  public static boolean isRequest(int requestCode) {
    return requestCode == REQUEST_CODE;
  }

  // The tap on the line in the device dialog.
  public static void fix(Activity activity) {
    if (activity.isFinishing() || activity.isDestroyed()) return;
    try {
      if (granted(activity)) {
        activity.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
      } else if (AppData.setting.getRequestedLocation() && !activity.shouldShowRequestPermissionRationale(FINE)) {
        // Refused with "Don't ask again": Android shows no prompt, so open the app settings.
        Uri packageUri = Uri.fromParts("package", activity.getPackageName(), null);
        activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri));
      } else {
        request(activity);
      }
    } catch (ActivityNotFoundException ignored) {
      Toast.makeText(activity, R.string.location_settings_missing, Toast.LENGTH_SHORT).show();
    }
  }

  private static void request(Activity activity) {
    AppData.setting.setAskedLocation(true);
    AppData.setting.setRequestedLocation(true);
    activity.requestPermissions(new String[]{FINE, COARSE}, REQUEST_CODE);
  }
}
