package local.console.switcher;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.LinearLayout;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

public final class Shortcut extends Service {
    static final String BOOT = "local.console.switcher.START_AFTER_BOOT";
    private static final String STRIDE_PANEL = "dev.stride.hud.PANEL";
    private static final String BACKLIGHT = "/sys/class/backlight/pwm-backlight/actual_brightness";
    private static final long BACKLIGHT_CHECK_MS = 1000;
    private static final long HOLD_MS = 2000;
    private static final int MOVE_THRESHOLD = 14;
    private static final int BUTTON_COLOR = Color.rgb(23, 53, 79);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Handler touchHandler = new Handler(Looper.getMainLooper());
    private boolean bootScheduled;
    private WindowManager manager;
    private View button;
    private LinearLayout bar;
    private WindowManager.LayoutParams layout;
    private int x, y;
    private float touchX, touchY;
    private boolean holding;
    private boolean movedEarly;
    private boolean dragged;
    private boolean screenOn;
    private boolean strideAsleep;
    private boolean inlineSwitch;
    private boolean backlightOff;
    private final Runnable checkBacklight = this::updateVisibility;
    private final BroadcastReceiver stoppedPackage = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            // A force stop skips STRIDE's normal onPause notification.
            if (intent.getData() != null && "dev.stride.hud".equals(intent.getData().getSchemeSpecificPart())) {
                strideAsleep = false;
                inlineSwitch = false;
                updateVisibility();
            }
        }
    };
    private final BroadcastReceiver displayEvents = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (STRIDE_PANEL.equals(intent.getAction())) {
                strideAsleep = intent.getBooleanExtra("asleep", false);
                inlineSwitch = intent.getBooleanExtra("front", false)
                    && intent.getBooleanExtra("inlineSwitch", false);
            } else {
                screenOn = Intent.ACTION_SCREEN_ON.equals(intent.getAction());
            }
            updateVisibility();
        }
    };
    private final Runnable enableDrag = () -> {
        holding = true;
        ((GradientDrawable) button.getBackground()).setColor(Color.rgb(24, 112, 130));
    };

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        screenOn = getSystemService(PowerManager.class).isInteractive();
        IntentFilter events = new IntentFilter(STRIDE_PANEL);
        events.addAction(Intent.ACTION_SCREEN_OFF);
        events.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(displayEvents, events);
        IntentFilter stopped = new IntentFilter(Intent.ACTION_PACKAGE_RESTARTED);
        stopped.addDataScheme("package");
        registerReceiver(stoppedPackage, stopped);
    }

    // iFit can turn off the backlight while Android remains interactive.
    // Read the panel directly, without holding a wake lock or opening ADB.
    private void updateVisibility() {
        if (button == null) return;
        handler.removeCallbacks(checkBacklight);
        boolean visible = screenOn && !strideAsleep && !inlineSwitch;
        if (visible) {
            try (BufferedReader input = new BufferedReader(new FileReader(BACKLIGHT))) {
                backlightOff = Integer.parseInt(input.readLine().trim()) == 0;
                handler.postDelayed(checkBacklight, BACKLIGHT_CHECK_MS);
            } catch (IOException | NumberFormatException | SecurityException unavailable) {
                backlightOff = false;
            }
            visible = !backlightOff;
        }
        if (bar.getVisibility() == (visible ? View.VISIBLE : View.GONE)) return;
        if (!visible) resetTouch();
        bar.setVisibility(visible ? View.VISIBLE : View.GONE);
        Log.i("SessionSwitcher", "Floating button " + (visible ? "visible" : "hidden"));
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        Intent open = new Intent(this, Switcher.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent launch = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this)
            .setSmallIcon(R.drawable.switch_icon).setContentTitle("Session Switcher")
            .setContentText("Open iFit or STRIDE").setContentIntent(launch)
            .setOngoing(true).setPriority(Notification.PRIORITY_LOW).build());
        if (button == null && Settings.canDrawOverlays(this)) {
            manager = (WindowManager) getSystemService(WINDOW_SERVICE);
            bar = new LinearLayout(this);
            bar.setVisibility(View.GONE);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(this);
            label.setText("Switch interface");
            label.setTextSize(17);
            label.setTextColor(Color.WHITE);
            label.setGravity(Gravity.CENTER);
            GradientDrawable fill = new GradientDrawable();
            fill.setCornerRadius(24);
            fill.setColor(BUTTON_COLOR);
            fill.setStroke(2, Color.rgb(101, 204, 222));
            label.setBackground(fill);
            layout = new WindowManager.LayoutParams(180, 50, WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
            layout.gravity = Gravity.TOP | Gravity.LEFT;
            int savedX = getSharedPreferences("position", MODE_PRIVATE).getInt("x", 148);
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            layout.x = Math.max(0, Math.min(screenWidth - layout.width, savedX));
            layout.y = getSharedPreferences("position", MODE_PRIVATE).getInt("y", 16);
            label.setOnClickListener(v -> startActivity(open));
            label.setOnTouchListener(this::drag);
            bar.addView(label, new LinearLayout.LayoutParams(180, 50));
            try {
                manager.addView(bar, layout);
                button = label;
                updateVisibility();
            } catch (SecurityException denied) {
                // The notification can still open the switcher.
            }
        }
        if (intent != null && BOOT.equals(intent.getAction())) {
            if (!bootScheduled) {
                bootScheduled = true;
                // Let the console's normal startup screens settle before showing the chooser.
                handler.postDelayed(() -> {
                    Log.i("SessionSwitcher", "Opening the startup chooser");
                    startActivity(open);
                }, 10000);
            }
        } else {
            // Opening the switcher manually during startup satisfies the request.
            handler.removeCallbacksAndMessages(null);
            strideAsleep = false;
            inlineSwitch = false;
            updateVisibility();
        }
        return START_NOT_STICKY;
    }

    private boolean drag(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                resetTouch();
                x = layout.x;
                y = layout.y;
                touchX = event.getRawX();
                touchY = event.getRawY();
                dragged = false;
                movedEarly = false;
                touchHandler.postDelayed(enableDrag, HOLD_MS);
                return true;
            case MotionEvent.ACTION_MOVE:
                int dx = Math.round(event.getRawX() - touchX);
                int dy = Math.round(event.getRawY() - touchY);
                if (Math.abs(dx) + Math.abs(dy) > MOVE_THRESHOLD) {
                    if (!holding) {
                        movedEarly = true;
                        touchHandler.removeCallbacks(enableDrag);
                        return true;
                    }
                    dragged = true;
                }
                if (dragged) {
                    DisplayMetrics size = getResources().getDisplayMetrics();
                    layout.x = Math.max(0, Math.min(size.widthPixels - layout.width, x + dx));
                    layout.y = Math.max(0, Math.min(size.heightPixels - layout.height, y + dy));
                    manager.updateViewLayout(bar, layout);
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean tap = !holding && !movedEarly && event.getEventTime() - event.getDownTime() < HOLD_MS
                    && Math.abs(event.getRawX() - touchX) + Math.abs(event.getRawY() - touchY) <= MOVE_THRESHOLD;
                resetTouch();
                if (tap) view.performClick();
                if (dragged) getSharedPreferences("position", MODE_PRIVATE).edit()
                    .putInt("x", layout.x).putInt("y", layout.y).apply();
                return true;
            case MotionEvent.ACTION_CANCEL:
                resetTouch();
                return true;
            default:
                return true;
        }
    }

    private void resetTouch() {
        touchHandler.removeCallbacks(enableDrag);
        holding = false;
        ((GradientDrawable) button.getBackground()).setColor(BUTTON_COLOR);
    }

    @Override public void onDestroy() {
        unregisterReceiver(displayEvents);
        unregisterReceiver(stoppedPackage);
        handler.removeCallbacksAndMessages(null);
        touchHandler.removeCallbacks(enableDrag);
        if (button != null) manager.removeView(bar);
        stopForeground(true);
        super.onDestroy();
    }
}
