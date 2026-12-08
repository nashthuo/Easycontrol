package top.saymzx.easycontrol.app;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import top.saymzx.easycontrol.app.client.Client;

// Pure black screen for a tablet with no working power button. It keeps the screen on and sets
// the brightness of this window only. It never writes a system setting.
public class BlackScreenActivity extends EnglishActivity {
  private static final int IMMERSIVE_FLAGS = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    prepareWindow(this, brightness());
    setContentView(buildContent());
  }

  // Close every open mirror first. A full mirror that loses focus turns into a floating overlay
  // window that keeps the screen on, takes touches and decodes video: it would draw over this
  // screen all night. Night clock inherits this.
  @Override
  protected void onStart() {
    super.onStart();
    Client.releaseAll();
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

  // Any touch or key (down) ends it. The event is consumed here, so it never reaches the app below.
  @Override
  public boolean dispatchTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) finish();
    return true;
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (event.getAction() == KeyEvent.ACTION_DOWN) finish();
    return true;
  }
}
