package top.saymzx.easycontrol.app;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.util.ArrayList;

import top.saymzx.easycontrol.app.client.Client;

// Pure black screen for a tablet with no working power button. It keeps the screen on and sets
// the brightness of this window only. It never writes a system setting. It closes the open mirrors
// when it starts. When the user ends it by touch or key, it opens the saved-device mirrors again.
// Night clock inherits all of this.
public class BlackScreenActivity extends EnglishActivity {
  private static final int IMMERSIVE_FLAGS = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;

  // The saved-device ids this dark session closed, kept in memory only. The newest Black screen or
  // Night clock owns the list. Main thread only.
  private static final ArrayList<Integer> reopenIds = new ArrayList<>();
  private static BlackScreenActivity reopenOwner;

  private boolean endedByUser;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    prepareWindow(this, brightness());
    setContentView(buildContent());
  }

  // Close every open mirror first. A full mirror that loses focus turns into a floating overlay
  // window that keeps the screen on, takes touches and decodes video: it would draw over this
  // screen all night. Remember the saved devices (not USB) to open them again. onStart runs again
  // after screen off and on, so add to the list and never replace it with an empty one.
  @Override
  protected void onStart() {
    super.onStart();
    for (int id : Client.openDeviceIds()) {
      if (!reopenIds.contains(id)) reopenIds.add(id);
    }
    reopenOwner = this;
    Client.releaseAll();
  }

  // Any other end (another app on top finishes this noHistory activity, Tasker or the system ends
  // it) opens nothing and drops the list, so it cannot reopen on a later night. A newer Black screen
  // or Night clock owns the list, so this one leaves it. A configuration change keeps it.
  @Override
  protected void onDestroy() {
    if (isFinishing() && !endedByUser && reopenOwner == this) {
      reopenIds.clear();
      reopenOwner = null;
    }
    super.onDestroy();
  }

  // Window brightness only. 0.0f is the lowest the window can ask for.
  protected float brightness() {
    return 0.0f;
  }

  protected View buildContent() {
    View root = new View(this);
    root.setBackgroundColor(0xFF000000);
    return root;
  }

  private static void prepareWindow(Activity activity, float brightness) {
    Window window = activity.getWindow();
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
    WindowManager.LayoutParams params = window.getAttributes();
    params.screenBrightness = brightness;
    if (Build.VERSION.SDK_INT >= 28)
      params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    window.setAttributes(params);
    window.getDecorView().setBackgroundColor(0xFF000000);
    window.getDecorView().setSystemUiVisibility(IMMERSIVE_FLAGS);
  }

  @Override
  public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);
    if (hasFocus) getWindow().getDecorView().setSystemUiVisibility(IMMERSIVE_FLAGS);
  }

  // Any touch or key (down) ends it and opens the closed mirrors again. The event is consumed
  // here, so it never reaches the app below.
  @Override
  public boolean dispatchTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) endByUser();
    return true;
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (event.getAction() == KeyEvent.ACTION_DOWN) endByUser();
    return true;
  }

  // Runs once, so repeat taps and key repeats open each mirror only once.
  private void endByUser() {
    if (endedByUser) return;
    endedByUser = true;
    ArrayList<Integer> ids = new ArrayList<>(reopenIds);
    reopenIds.clear();
    reopenOwner = null;
    finish();
    if (!ids.isEmpty()) MainActivity.reopenDevices(this, ids);
  }
}
