package local.console.switcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class Switcher extends Activity {
    private final int ink = Color.rgb(226, 239, 245);
    private final int muted = Color.rgb(161, 189, 206);
    private final int tile = Color.rgb(30, 62, 79);
    private TextView message;
    private enum Action { CHECK, IFIT, STRIDE, CHECK_RECOVERY, CLOSE_BOTH, EMERGENCY_CLOSE }
    private Button shortcut, ifit, stride, check, close, recover;
    private boolean busy;

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(color);
        return view;
    }

    private Button action(String text, int fill, int color, int size) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setFilterTouchesWhenObscured(true);
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(24);
        view.setBackground(background);
        return view;
    }

    private void add(LinearLayout row, View item, int width, int height) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(width, height);
        layout.setMargins(12, 12, 12, 12);
        row.addView(item, layout);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.rgb(12, 28, 40));
        page.setGravity(Gravity.CENTER);
        page.setPadding(64, 28, 64, 104);
        TextView title = label("Switch sessions", 43, ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        page.addView(title);
        add(page, label("Stop the belt and step off before switching.", 22, muted), -1, 64);
        LinearLayout choices = new LinearLayout(this);
        choices.setGravity(Gravity.CENTER);
        ifit = action("iFit", tile, ink, 36);
        stride = action("STRIDE", Color.rgb(114, 224, 211), Color.rgb(12, 40, 48), 36);
        ifit.setOnClickListener(v -> select(false));
        stride.setOnClickListener(v -> select(true));
        add(choices, ifit, 430, 155);
        add(choices, stride, 430, 155);
        page.addView(choices);
        message = label("Choose a session when the treadmill is ready.", 21, ink);
        message.setMinHeight(108);
        message.setLineSpacing(6, 1);
        add(page, message, -1, LinearLayout.LayoutParams.WRAP_CONTENT);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        shortcut = action("Enable floating button", tile, ink, 18);
        check = action("Check local access", tile, ink, 18);
        close = action("Back", tile, ink, 18);
        shortcut.setOnClickListener(v -> {
            if (Settings.canDrawOverlays(this)) {
                startService(new Intent(this, Shortcut.class));
                show("Use Switch interface on STRIDE’s Welcome screen or the floating button in iFit.");
            } else {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            }
        });
        recover = action("Close both apps", Color.rgb(115, 69, 35), ink, 18);
        recover.setVisibility(View.GONE);
        recover.setOnClickListener(v -> runTest(Action.CHECK_RECOVERY));
        check.setOnClickListener(v -> runTest(Action.CHECK));
        close.setOnClickListener(v -> finish());
        add(controls, shortcut, 320, 74);
        add(controls, check, 270, 74);
        add(controls, recover, 270, 74);
        add(controls, close, 150, 74);
        page.addView(controls);
        setContentView(page);
    }

    @Override public void onResume() {
        super.onResume();
        if (Settings.canDrawOverlays(this)) {
            startService(new Intent(this, Shortcut.class));
            shortcut.setText("Floating button on");
        }
    }

    private void select(boolean toStride) {
        if (busy) return;
        // This check only reads the controller binding and running processes.
        setBusy(true);
        close.setEnabled(true);
        new Thread(() -> {
            boolean current;
            try (LocalShell shell = new LocalShell()) {
                shell.connect(this, 2);
                current = new Handoff(shell, this::show).isCurrent(toStride);
            } catch (Exception unavailable) {
                runOnUiThread(() -> {
                    setBusy(false);
                    if (!isFinishing() && !isDestroyed()) {
                        show("Could not check the USB controller. Tap Back to return or Check local access to retry.");
                    }
                });
                return;
            }
            runOnUiThread(() -> {
                setBusy(false);
                if (isFinishing() || isDestroyed() || !hasWindowFocus()) return;
                if (current) finish();
                else confirm(toStride);
            });
        }, "check-session").start();
    }

    private void confirm(boolean toStride) {
        String target = toStride ? "STRIDE" : "iFit";
        new AlertDialog.Builder(this)
            .setTitle("Switch to " + target + "?")
            .setMessage("Confirm the belt is fully stopped and clear. Stay at the console. "
                + (toStride ? "If asked, approve USB access once. On the START screen, a speed key can move the belt."
                : "The switcher will close STRIDE and reconnect iFit."))
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Belt stopped • Switch", (dialog, which) ->
                runTest(toStride ? Action.STRIDE : Action.IFIT))
            .show();
    }

    private void confirmRecovery(boolean emergency) {
        if (emergency) {
            new AlertDialog.Builder(this)
                .setTitle("Force close controller apps?")
                .setMessage("Stop the belt and step off. Tap Arm recovery, then remove the safety key "
                    + "within 30 seconds and leave it out. The apps will close once the controller "
                    + "reports key removal. An unfinished workout may be lost.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Belt stopped • Arm recovery", (dialog, which) -> runTest(Action.EMERGENCY_CLOSE))
                .show();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("Close both controller apps?")
            .setMessage("Step off and check that the belt is fully stopped and clear. "
                + "Closing STRIDE and iFit’s controller may discard an unfinished workout. "
                + "The chooser will stay open.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Belt stopped • Close both", (dialog, which) -> runTest(Action.CLOSE_BOTH))
            .show();
    }

    private void show(String text) {
        Log.i("SessionSwitcher", text);
        runOnUiThread(() -> message.setText(text));
    }

    private void setBusy(boolean value) {
        busy = value;
        for (Button button : new Button[]{ifit, stride, check, shortcut, close, recover}) {
            button.setEnabled(!value);
        }
    }

    private void runTest(Action action) {
        if (busy) return;
        setBusy(true);
        show("Connecting locally. Approve Android debugging if asked.");
        new Thread(() -> {
            boolean success = false;
            boolean offerRecovery = false;
            try (LocalShell shell = new LocalShell()) {
                shell.connect(this);
                Handoff handoff = new Handoff(shell, this::show);
                if (action == Action.CHECK_RECOVERY) {
                    boolean emergency = handoff.needsSafetyKey();
                    runOnUiThread(() -> {
                        setBusy(false);
                        if (!isFinishing() && !isDestroyed() && hasWindowFocus()) confirmRecovery(emergency);
                    });
                    return;
                } else if (action == Action.CHECK) {
                    offerRecovery = handoff.recoveryAvailable();
                    show(offerRecovery ? "Local ADB connected. Stop the belt and step off, then tap Close both apps."
                        : "Local ADB connected • Android shell UID 2000");
                } else if (action == Action.CLOSE_BOTH || action == Action.EMERGENCY_CLOSE) {
                    handoff.closeBoth(action == Action.EMERGENCY_CLOSE);
                    show("Both controller apps are closed. USB is free. Choose iFit or STRIDE.");
                } else {
                    boolean toStride = action == Action.STRIDE;
                    handoff.switchTo(toStride);
                    show(toStride ? "STRIDE connected to the controller." : "iFit reconnected to the controller.");
                }
                success = true;
            } catch (Exception failure) {
                offerRecovery = failure instanceof Handoff.RecoveryRequired || action == Action.CHECK_RECOVERY;
                String reason = failure.getMessage();
                show(reason == null ? failure.getClass().getSimpleName() : reason);
                Log.w("SessionSwitcher", "Failure type: " + failure.getClass().getSimpleName());
            }
            boolean switched = success && (action == Action.IFIT || action == Action.STRIDE);
            boolean showRecovery = offerRecovery;
            runOnUiThread(() -> {
                setBusy(false);
                recover.setVisibility(showRecovery ? View.VISIBLE : View.GONE);
                if (switched) {
                    Toast.makeText(this, message.getText(), Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
        }, "session-switch").start();
    }

    @Override public void onBackPressed() {
        if (!busy) super.onBackPressed();
    }
}
