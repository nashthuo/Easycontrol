package top.saymzx.easycontrol.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

// Black screen with the time, the date and the battery in dim red-grey. The text moves a few dp
// every minute so no pixel stays lit (burn-in). It reads the time on ACTION_TIME_TICK and never
// sets an alarm.
public class NightClockActivity extends BlackScreenActivity {
  private static final int TIME_COLOR = 0xFF5E4646;
  private static final int INFO_COLOR = 0xFF463838;
  private static final int SHIFT_STEPS = 5;
  private static final int SHIFT_DP = 6;

  private LinearLayout column;
  private TextView timeText;
  private TextView dateText;
  private TextView batteryText;
  private final BroadcastReceiver tick = new BroadcastReceiver() {
    @Override
    public void onReceive(Context context, Intent intent) {
      refresh();
    }
  };
  private boolean registered;

  @Override
  protected float brightness() {
    return 0.02f;
  }

  @Override
  protected View buildContent() {
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(0xFF000000);
    column = new LinearLayout(this);
    column.setOrientation(LinearLayout.VERTICAL);
    column.setGravity(Gravity.CENTER_HORIZONTAL);
    timeText = addLine(column, 96, TIME_COLOR);
    dateText = addLine(column, 22, INFO_COLOR);
    batteryText = addLine(column, 22, INFO_COLOR);
    root.addView(column, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
      FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    refresh();
    return root;
  }

  private TextView addLine(LinearLayout parent, int sp, int color) {
    TextView view = new TextView(this);
    view.setTextColor(color);
    view.setTextSize(sp);
    view.setGravity(Gravity.CENTER);
    view.setIncludeFontPadding(false);
    parent.addView(view, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT));
    return view;
  }

  @Override
  protected void onStart() {
    super.onStart();
    registerReceiver(tick, new IntentFilter(Intent.ACTION_TIME_TICK));
    registered = true;
    refresh();
  }

  @Override
  protected void onStop() {
    if (registered) {
      unregisterReceiver(tick);
      registered = false;
    }
    super.onStop();
  }

  private void refresh() {
    if (timeText == null) return;
    Date now = new Date();
    timeText.setText(new SimpleDateFormat("HH:mm", Locale.US).format(now));
    dateText.setText(new SimpleDateFormat("EEEE d MMMM yyyy", Locale.US).format(now));
    batteryText.setText(getString(R.string.night_clock_battery, readBatteryPercent()));
    // A different spot each minute, inside a small box around the centre.
    int step = (int) ((now.getTime() / 60_000L) % (SHIFT_STEPS * SHIFT_STEPS));
    float dp = getResources().getDisplayMetrics().density * SHIFT_DP;
    column.setTranslationX(((step % SHIFT_STEPS) - SHIFT_STEPS / 2) * dp);
    column.setTranslationY(((step / SHIFT_STEPS) - SHIFT_STEPS / 2) * dp);
  }

  // The battery broadcast is sticky, so a null receiver reads the last value without a listener.
  private int readBatteryPercent() {
    Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    if (battery == null) return 0;
    int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
    int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
    return level < 0 || scale <= 0 ? 0 : Math.round(level * 100f / scale);
  }
}
