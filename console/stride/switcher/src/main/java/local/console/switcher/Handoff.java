package local.console.switcher;

import android.os.SystemClock;
import java.io.IOException;

final class Handoff {
    interface Status { void show(String message); }

    static final class RecoveryRequired extends IOException {
        RecoveryRequired(String message) { super(message); }
    }

    static final String RECOVERY_STEPS =
        "1. Stop the belt completely and step off. Leave the safety key in.\n"
        + "2. Tap Close both apps. Confirm that the belt is stopped.\n"
        + "3. When USB is free, choose iFit or STRIDE.";

    private static final String STRIDE = "dev.stride.hud";
    private static final String GLASS = "com.ifit.glassos_service";
    private static final String DASHBOARD =
        "com.ifit.mithlond/com.ifit.val_dashboard_feature.view.DashboardComposeActivity";
    private static final String IFIT_START = "com.ifit.mithlond/.view.SplashScreenActivity";
    private static final String DRIVER = "/sys/bus/usb/devices/1-1:1.0/driver";
    private static final String LOG =
        "/storage/emulated/0/Android/data/com.ifit.glassos_service/files/.valinorlogs/log.latest.txt";
    private final LocalShell shell;
    private final Status status;

    Handoff(LocalShell shell, Status status) {
        this.shell = shell;
        this.status = status;
    }

    private String running() throws Exception {
        String listing = shell.read("ps | grep -E ' (dev.stride.hud|com.ifit.glassos_service)$'");
        if (listing.isEmpty()) return "";
        // RSS and process state can change between two reads of the same app.
        StringBuilder identity = new StringBuilder();
        for (String line : listing.split("\n")) {
            String[] fields = line.trim().split("\\s+");
            if (fields.length < 3 || !fields[1].matches("[0-9]+")) {
                throw new IOException("Cannot verify the controller process.");
            }
            if (identity.length() > 0) identity.append('\n');
            identity.append(fields[0]).append(' ').append(fields[1]).append(' ')
                .append(fields[fields.length - 1]);
        }
        return identity.toString();
    }

    private String binding() throws Exception {
        return shell.read("if [ -L " + DRIVER + " ]; then readlink " + DRIVER
            + "; elif [ -d /sys/bus/usb/devices/1-1:1.0 ]; then echo free; else echo absent; fi");
    }

    // The dashboard may still be on screen after Close both apps.
    // Only a connected session can be treated as a return.
    boolean isCurrent(boolean stride) throws Exception {
        if (!binding().endsWith("/usbfs")) return false;
        String current = running();
        return !current.contains("\n") && current.endsWith(stride ? STRIDE : GLASS);
    }

    private String controllerState(boolean stride) throws Exception {
        return stride
            ? shell.read("logcat -d -v time -s Stride:V | grep 'board WorkoutMode ->' | tail -n 1")
            : shell.read("grep 'Changed CONSOLE_STATE' " + LOG + " | tail -n 1");
    }

    private void requireIdle(boolean stride) throws Exception {
        String state = controllerState(stride);
        boolean idle = stride
            ? state.endsWith("(idle)") || state.endsWith("(safetyKeyOut)")
            : state.endsWith(" to IDLE") || state.endsWith(" to SAFETY_KEY_REMOVED");
        if (!idle) {
            String currentApp = stride ? "STRIDE" : "iFit";
            if (stride ? state.endsWith("(pause)") : state.endsWith(" to PAUSED")) {
                throw new RecoveryRequired(currentApp + " reports a pause. Tap Back to return to "
                    + currentApp + ", or follow these steps to switch.\n" + RECOVERY_STEPS);
            }
            throw new RecoveryRequired(currentApp + " reports an active workout or an unknown state. "
                + "Stop the belt, step off and use Close both apps for recovery.");
        }
    }

    // The user confirms the physical stop. A running or unknown controller
    // state still blocks release, even if the confirmation dialog was open.
    static boolean canClosePaused(String process, String state) {
        if (process.endsWith(STRIDE)) {
            String[] fields = process.split("\\s+");
            // Android 7 pads a short PID with spaces in logcat's time format.
            if (fields.length < 2 || !fields[1].matches("[0-9]+")) return false;
            if (!state.matches(".*\\(\\s*" + fields[1] + "\\): board WorkoutMode -> .*")) return false;
            return state.endsWith("(pause)") || state.endsWith("(idle)")
                || state.endsWith("(safetyKeyOut)");
        }
        return process.endsWith(GLASS) && (state.endsWith(" to PAUSED") || state.endsWith(" to IDLE")
            || state.endsWith(" to SAFETY_KEY_REMOVED"));
    }

    private boolean canClose(String processes) throws Exception {
        if (processes.isEmpty()) return false;
        String driver = binding();
        if (!driver.endsWith("/usbfs") && !driver.equals("free")) return false;
        if (processes.contains(GLASS)) {
            String activities = shell.read("dumpsys activity activities | grep -F 'Hist #' | grep -F 'com.ifit.rivendell/'");
            if (!activities.isEmpty()) return false;
        }
        for (String process : processes.split("\n")) {
            boolean stride = process.endsWith(STRIDE);
            String state = controllerState(stride);
            if (!canClosePaused(process, state)) return false;
        }
        return true;
    }

    boolean recoveryAvailable() throws Exception {
        return !running().isEmpty();
    }

    boolean needsSafetyKey() throws Exception {
        verifyBoard();
        return !canClose(running());
    }

    void closeBoth(boolean emergency) throws Exception {
        verifyBoard();
        String processes = running();
        if (processes.isEmpty()) throw new IOException("No controller apps are running.");
        if (emergency) {
            waitForSafetyKey(processes);
        } else if (!canClose(processes)) {
            throw new RecoveryRequired("The controller state changed. Tap Close both apps again for recovery.");
        }
        if (!running().equals(processes)) {
            throw new RecoveryRequired("The controller process changed. Check the belt and try again.");
        }
        status.show("Closing STRIDE and iFit’s controller…");
        if (processes.contains(STRIDE)) shell.read("am force-stop --user 0 dev.stride.hud");
        if (processes.contains(GLASS)) shell.read("am force-stop --user 0 com.ifit.glassos_service");
        waitForRelease();
        // iFit's background screens can restart GlassOS and reclaim USB.
        shell.read("am force-stop --user 0 com.ifit.rivendell");
        shell.read("am force-stop --user 0 com.ifit.mithlond");
        shell.read("am force-stop --user 0 com.ifit.arda");
        if (!running().isEmpty()) throw new IOException("A controller app restarted. Check the console.");
    }

    private void waitForSafetyKey(String processes) throws Exception {
        String beforeStride = processes.contains(STRIDE) ? controllerState(true) : "";
        String beforeGlass = processes.contains(GLASS) ? controllerState(false) : "";
        status.show("Remove the safety key now and leave it out. Waiting for the controller.");
        long deadline = SystemClock.elapsedRealtime() + 30000;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (!running().equals(processes)) throw new RecoveryRequired("Controller changed. Check the console.");
            for (String process : processes.split("\n")) {
                boolean stride = process.endsWith(STRIDE);
                String state = controllerState(stride);
                if (state.equals(stride ? beforeStride : beforeGlass)) continue;
                if (stride && state.endsWith("(safetyKeyOut)") && canClosePaused(process, state)) return;
                if (!stride && state.endsWith(" to SAFETY_KEY_REMOVED")) return;
            }
            Thread.sleep(150);
        }
        throw new RecoveryRequired("Could not confirm safety key removal. Keep the belt stopped and use the power switch.");
    }

    private void waitForRelease() throws Exception {
        long end = SystemClock.elapsedRealtime() + 6000;
        while (SystemClock.elapsedRealtime() < end) {
            if ("free".equals(binding())) return;
            Thread.sleep(300);
        }
        throw new IOException("USB is still occupied. No new controller was started.");
    }

    private boolean hasIfitControls() throws Exception {
        String windows = shell.read("dumpsys input | grep -F 'com.ifit.rivendell}' | grep -F 'visible=true'");
        return !windows.isEmpty();
    }

    private void closeIfitControls() throws Exception {
        if (!hasIfitControls()) return;
        String activities = shell.read("dumpsys activity activities | grep -F 'Hist #' | grep -F 'com.ifit.rivendell/'");
        if (!activities.isEmpty() || running().contains(GLASS)) {
            throw new IOException("iFit is still active. Finish the session before switching.");
        }
        status.show("Closing iFit’s on-screen controls…");
        shell.read("am force-stop --user 0 com.ifit.rivendell");
        long end = SystemClock.elapsedRealtime() + 4000;
        while (SystemClock.elapsedRealtime() < end) {
            if (!hasIfitControls()) return;
            Thread.sleep(250);
        }
        throw new IOException("iFit controls are still present. Check the console before continuing.");
    }

    private void releaseDashboardMemory() {
        // The dashboard can keep a foreground service alive even when its activity is stopped.
        // Only release the known background dashboard after a successful STRIDE handoff.
        try {
            String tasks = shell.read("dumpsys activity activities | grep -F 'Hist #' | grep -F 'com.ifit.mithlond/'");
            if (!tasks.contains(DASHBOARD) || tasks.contains("\n")) return;
            String stopped = shell.read("dumpsys activity activities | grep -A 26 'Hist #0: ActivityRecord.*"
                + DASHBOARD + "' | grep -F 'state=STOPPED stopped=true'");
            if (stopped.isEmpty() || hasIfitControls() || !isCurrent(true)) return;
            requireIdle(true);
            status.show("Releasing iFit dashboard memory…");
            shell.read("am force-stop --user 0 com.ifit.mithlond");
            if (!shell.read("ps | grep -F ' com.ifit.mithlond'").isEmpty()) {
                android.util.Log.w("SessionSwitcher", "Dashboard process still present");
            }
        } catch (Exception unavailable) {
            // Memory cleanup is optional. Never repeat a handoff on a cleanup failure.
            android.util.Log.w("SessionSwitcher", "Dashboard cleanup skipped: " + unavailable.getClass().getSimpleName());
        }
    }

    private void verifyIfitControls() throws Exception {
        // A cold launch can take longer to recreate the overlay windows.
        long end = SystemClock.elapsedRealtime() + 55000;
        while (SystemClock.elapsedRealtime() < end) {
            if (hasIfitControls()) {
                String focus = shell.read("dumpsys window windows | grep mCurrentFocus=");
                if (focus.contains(DASHBOARD) && isCurrent(false)) return;
            }
            Thread.sleep(800);
        }
        throw new IOException("iFit connected, but the dashboard or controls could not be verified. Keep the belt stopped and check the screen.");
    }

    private void open(String activity) throws Exception {
        String result = shell.read("am start --user 0 -n " + activity);
        if (result.contains("Error") || result.contains("Exception")) {
            throw new IOException("Android could not open the selected app.");
        }
    }

    private void startGlass() throws Exception {
        // Start the same service as GlassOS's launcher without opening its status window.
        String result = shell.read("am startservice --user 0 -n com.ifit.glassos_service/.GlassOSPlatformService");
        if (result.contains("Error") || result.contains("Exception") || result.contains("Permission Denial")) {
            status.show("Opening the GlassOS startup screen…");
            open("com.ifit.glassos_service/.MainActivity");
        }
    }

    private void waitForStride(String stamp) throws Exception {
        long end = SystemClock.elapsedRealtime() + 45000;
        while (SystemClock.elapsedRealtime() < end) {
            String report = shell.read("logcat -d -v time -s Stride:V | grep -E 'board WorkoutMode ->|usb permission denied|open failed:|board did not answer' | tail -n 5");
            for (String line : report.split("\n")) {
                if (line.length() < 14 || line.substring(6, 14).compareTo(stamp) < 0) continue;
                if (line.contains("usb permission denied") || line.contains("open failed:")
                    || line.contains("board did not answer")) {
                    throw new IOException("STRIDE could not open the controller. Choose iFit to recover.");
                }
                if (line.contains("board WorkoutMode ->") && isCurrent(true)
                        && canClosePaused(running(), controllerState(true))) {
                    return;
                }
            }
            Thread.sleep(600);
        }
        throw new IOException("USB approval or board response missing. Check the prompt or select iFit.");
    }

    private void waitForGlass(String stamp) throws Exception {
        long end = SystemClock.elapsedRealtime() + 32000;
        while (SystemClock.elapsedRealtime() < end) {
            String report = shell.read("grep -E 'USB connection claimed|FitPro1 Console Initialized' " + LOG + " | tail -n 6");
            boolean claimed = false;
            for (String line : report.split("\n")) {
                if (line.length() < 8 || line.substring(0, 8).compareTo(stamp) < 0) continue;
                if (line.contains("USB connection claimed")) claimed = true;
                if (claimed && line.contains("FitPro1 Console Initialized") && binding().endsWith("/usbfs")) {
                    String focus = shell.read("dumpsys window windows | grep mCurrentFocus=");
                    if (focus.contains("com.ifit.glassos_service/com.ifit.glassos_service.MainActivity")) {
                        shell.read("input keyevent KEYCODE_BACK");
                    }
                    showDashboard();
                    verifyIfitControls();
                    return;
                }
            }
            Thread.sleep(700);
        }
        throw new IOException("iFit did not confirm controller recovery. Keep the belt stopped.");
    }

    private void showDashboard() throws Exception {
        String tasks = shell.read("dumpsys activity activities | grep -F 'Hist #' | grep -F 'com.ifit.mithlond/'");
        if (tasks.contains(DASHBOARD)) {
            open(DASHBOARD);
        } else if (tasks.contains("com.ifit.mithlond/.view.MainActivity")) {
            open("com.ifit.mithlond/.view.MainActivity");
        } else {
            status.show("Starting the iFit dashboard…");
            open(IFIT_START + " -a android.intent.action.MAIN -c android.intent.category.LAUNCHER");
        }
    }

    private String uid(String app) throws Exception {
        String id = shell.read("dumpsys package " + app + " | grep 'userId=' | head -n 1");
        if (!id.matches("userId=[0-9]+")) throw new IOException("Cannot verify app identity.");
        return id.substring(7);
    }

    private void closePendingStride() throws Exception {
        // At boot both apps can launch, but a pending USB dialog alone does not prove ownership.
        String device = shell.read("cat /sys/bus/usb/devices/1-1/devnum");
        if (!device.matches("[0-9]{1,3}")) throw new IOException("Cannot identify the USB device.");
        String path = String.format(java.util.Locale.US, "/dev/bus/usb/001/%03d", Integer.parseInt(device));
        String permissions = shell.read("dumpsys usb | grep -F '" + path + ":'");
        String grants = " " + permissions.replaceAll("\\s+", " ") + " ";
        String prompts = shell.read("dumpsys activity activities | grep -F 'Hist #' | grep -F 'com.android.systemui/.usb.UsbPermissionActivity'");
        String claim = shell.read("grep -E 'USB connection claimed|FitPro1 Console Initialized|SDUSB .*disconnected' " + LOG + " | tail -n 2");
        if (!binding().endsWith("/usbfs") || !grants.contains(" " + uid(GLASS) + " ")
                || grants.contains(" " + uid(STRIDE) + " ") || prompts.isEmpty()
                || !claim.contains("USB connection claimed") || !claim.contains("FitPro1 Console Initialized")
                || claim.toLowerCase(java.util.Locale.US).contains("disconnected")) {
            throw new RecoveryRequired("Both apps are open. Stop the belt, step off and tap Close both apps.");
        }
        requireIdle(false);
        status.show("Closing STRIDE’s pending USB request…");
        shell.read("am force-stop --user 0 dev.stride.hud");
        String current = running();
        if (current.contains(STRIDE) || !current.contains(GLASS) || !binding().endsWith("/usbfs")) {
            throw new IOException("Could not verify iFit’s controller connection.");
        }
    }

    private void verifyBoard() throws Exception {
        String board = shell.read("cat /sys/bus/usb/devices/1-1/idVendor /sys/bus/usb/devices/1-1/idProduct");
        if (!board.equals("213c\n0002")) throw new IOException("Expected ICON controller unavailable.");
    }

    void switchTo(boolean stride) throws Exception {
        verifyBoard();
        String current = running();
        boolean hasStride = current.contains(STRIDE);
        boolean hasGlass = current.contains(GLASS);
        if (hasStride && hasGlass) {
            closePendingStride();
            hasStride = false;
        }
        if ((stride && hasStride || !stride && hasGlass) && binding().endsWith("/usbfs")) {
            requireIdle(stride);
            if (stride) {
                closeIfitControls();
                open("dev.stride.hud/.MainActivity");
            } else {
                showDashboard();
                verifyIfitControls();
            }
            return;
        }
        if (hasStride || hasGlass) {
            if (binding().endsWith("/usbfs")) requireIdle(hasStride);
            status.show("Releasing the controller…");
            shell.read(hasStride ? "am force-stop --user 0 dev.stride.hud"
                : "am force-stop --user 0 com.ifit.glassos_service");
        }
        waitForRelease();
        if (!running().isEmpty()) throw new IOException("An app restarted before the handoff.");
        if (stride) {
            closeIfitControls();
            String settings = shell.read("dumpsys activity activities | grep -F 'Hist #' | grep -F 'com.ifit.arda/'");
            if (!settings.isEmpty()) throw new IOException("Close iFit Settings and return to the dashboard first.");
            shell.read("am force-stop --user 0 com.ifit.arda");
            if (!running().isEmpty() || !"free".equals(binding())) {
                throw new RecoveryRequired("The controller restarted. Stop the belt and tap Close both apps.");
            }
        }
        String stamp = shell.read("date +%H:%M:%S");
        if (stride) {
            status.show("Opening STRIDE. Approve USB access if asked.");
            open("dev.stride.hud/.MainActivity");
            waitForStride(stamp);
            if (hasIfitControls()) {
                requireIdle(true);
                closeIfitControls();
            }
            releaseDashboardMemory();
        } else {
            status.show("Reconnecting iFit…");
            startGlass();
            waitForGlass(stamp);
        }
    }
}
