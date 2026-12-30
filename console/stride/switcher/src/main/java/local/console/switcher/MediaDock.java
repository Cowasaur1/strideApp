package local.console.switcher;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A display-only companion. Opening media never performs a controller handoff. */
final class MediaDock {
    private static final String STRIDE = "dev.stride.hud";
    private static final String[] MEDIA_PACKAGES = {
        "com.google.android.youtube", "com.google.android.youtube.tv",
        "com.teamsmart.videomanager.tv", "com.teamsmart.videomanager.tv.beta",
        "com.netflix.mediaclient", "com.netflix.ninja", "com.spotify.music",
        "com.spotify.tv.android", "org.videolan.vlc", "com.plexapp.android",
        "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus", "com.hulu.plus",
        "com.google.android.apps.youtube.music", "org.schabi.newpipe", "com.google.android.videos",
        "com.amazon.music", "com.soundcloud.android", "com.pandora.android",
        "com.ionitech.airscreen", "com.android.browser", "com.android.chrome", "org.mozilla.firefox"
    };
    private final Context context;
    private final Runnable resize;
    private final TextView apps, stats, toggle;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable stale = () -> showStatus("Check STRIDE • Live data unavailable");
    private boolean inStride;
    private boolean mediaOpen;
    private boolean showStats = true;
    private AlertDialog menu;

    MediaDock(Context context, LinearLayout bar, Runnable resize) {
        this.context = context;
        this.resize = resize;
        apps = pill(bar, "Apps", 96);
        toggle = pill(bar, "Hide stats", 118);
        stats = pill(bar, "", 540);
        apps.setOnClickListener(v -> {
            if (mediaOpen) returnToStride();
            else if (inStride) showMenu();
        });
        toggle.setOnClickListener(v -> {
            showStats = !showStats;
            refresh();
        });
        refresh();
    }

    private TextView pill(LinearLayout bar, String text, int width) {
        TextView view = new TextView(context);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(Color.WHITE);
        view.setTextSize(17);
        view.setText(text);
        view.setSingleLine(true);
        view.setFilterTouchesWhenObscured(true);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(24);
        background.setColor(Color.rgb(23, 53, 79));
        background.setStroke(2, Color.rgb(101, 204, 222));
        view.setBackground(background);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(width, 50);
        layout.leftMargin = 8;
        bar.addView(view, layout);
        return view;
    }

    int width() {
        if (mediaOpen) return 188 + 126 + (showStats ? 548 : 0);
        return inStride ? 104 : 0;
    }

    private void refresh() {
        apps.setText(mediaOpen ? "Return to STRIDE" : "Apps");
        apps.getLayoutParams().width = mediaOpen ? 180 : 96;
        apps.setVisibility(inStride || mediaOpen ? View.VISIBLE : View.GONE);
        toggle.setText(showStats ? "Hide stats" : "Show stats");
        toggle.setVisibility(mediaOpen ? View.VISIBLE : View.GONE);
        stats.setVisibility(mediaOpen && showStats ? View.VISIBLE : View.GONE);
        resize.run();
    }

    void onStridePanel(boolean front) {
        inStride = front;
        if (front) {
            mediaOpen = false;
            handler.removeCallbacks(stale);
        } else {
            dismissMenu();
        }
        refresh();
    }

    void reset() {
        dismissMenu();
        handler.removeCallbacks(stale);
        inStride = false;
        mediaOpen = false;
        refresh();
    }

    void dismissMenu() {
        if (menu != null) menu.dismiss();
        menu = null;
    }

    private void showMenu() {
        if (menu != null && menu.isShowing()) return;
        PackageManager packages = context.getPackageManager();
        List<Intent> intents = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        labels.add("Web viewer");
        intents.add(new Intent(context, WebViewer.class));
        for (String name : MEDIA_PACKAGES) {
            Intent launch = packages.getLaunchIntentForPackage(name);
            if (launch == null) launch = packages.getLeanbackLaunchIntentForPackage(name);
            if (launch == null || launch.getComponent() == null) continue;
            try {
                labels.add(packages.getActivityInfo(launch.getComponent(), 0).loadLabel(packages).toString());
                intents.add(launch);
            } catch (PackageManager.NameNotFoundException removed) {
                // The app was removed while the menu was opening.
            }
        }
        menu = new AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Apps")
            .setItems(labels.toArray(new String[0]), (dialog, index) -> open(intents.get(index)))
            .setNegativeButton("Cancel", null)
            .create();
        menu.getWindow().setType(WindowManager.LayoutParams.TYPE_PHONE);
        menu.show();
    }

    private void open(Intent intent) {
        if (!inStride) return;
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            mediaOpen = true;
            showStats = true;
            showStatus("Waiting for STRIDE…");
            handler.postDelayed(stale, 3500);
            refresh();
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(context, "This app is unavailable.", Toast.LENGTH_SHORT).show();
        }
    }

    private void returnToStride() {
        Intent resume = new Intent().setClassName(STRIDE, STRIDE + ".MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        try {
            context.startActivity(resume);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            showStatus("Open Switch interface and select STRIDE");
        }
    }

    private void showStatus(String text) {
        stats.setText(text);
        stats.setTextColor(Color.rgb(255, 213, 140));
        if (!showStats) {
            showStats = true;
            refresh();
        }
    }

    void updateStats(Intent frame) {
        if (!mediaOpen) return;
        long age = SystemClock.elapsedRealtime() - frame.getLongExtra("time", 0);
        if (age < 0 || age > 3000) return;
        handler.removeCallbacks(stale);
        handler.postDelayed(stale, 3500);
        if (!frame.getBooleanExtra("ok", false)) {
            showStatus("Check STRIDE • Controller or safety warning");
            return;
        }
        boolean metric = frame.getBooleanExtra("metric", true);
        double scale = metric ? 1 : 1.609344;
        String state = frame.getStringExtra("state");
        if ("welcome".equals(state)) state = "Ready";
        else if ("paused".equals(state)) state = "Paused";
        else if ("summary".equals(state)) state = "Finished";
        else state = "Workout";
        stats.setTextColor(Color.WHITE);
        stats.setText(String.format(Locale.US, "%s   •   %.1f %s   •   %.1f%%   •   %.2f %s   •   %.0f kcal",
            state, frame.getDoubleExtra("speed", 0) / scale, metric ? "km/h" : "mph",
            frame.getDoubleExtra("incline", 0), frame.getDoubleExtra("distance", 0) / (1000 * scale),
            metric ? "km" : "mi", frame.getDoubleExtra("calories", 0)));
    }
}
