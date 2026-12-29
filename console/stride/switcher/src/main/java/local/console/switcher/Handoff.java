package local.console.switcher;

import android.os.SystemClock;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

final class Handoff {
    interface Status { void show(String message); }

    static final class RecoveryRequired extends IOException {
        RecoveryRequired(String message) { super(message); }
    }

    static final String RECOVERY_STEPS =
        "1. Make sure the belt is stopped and step off. Remove the safety key and leave it out.\n"
        + "2. Within two minutes, tap Close both apps, then Key out • Close both.\n"
        + "3. When USB is free, choose iFit or STRIDE.";

    private static final String STRIDE = "dev.stride.hud";
    private static final String GLASS = "com.ifit.glassos_service";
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
        return shell.read("ps | grep -E ' (dev.stride.hud|com.ifit.glassos_service)$'");
    }

    private String binding() throws Exception {
        return shell.read("if [ -L " + DRIVER + " ]; then readlink " + DRIVER
            + "; elif [ -d /sys/bus/usb/devices/1-1:1.0 ]; then echo free; else echo absent; fi");
    }

    private void requireIdle(boolean stride) throws Exception {
        String state = stride
            ? shell.read("logcat -d -v time -s Stride:V | grep 'board WorkoutMode ->' | tail -n 1")
            : shell.read("grep 'Changed CONSOLE_STATE' " + LOG + " | tail -n 1");
        boolean idle = stride
            ? state.endsWith("(idle)") || state.endsWith("(safetyKeyOut)")
            : state.endsWith(" to IDLE") || state.endsWith(" to SAFETY_KEY_REMOVED");
        if (!idle) {
            String currentApp = stride ? "STRIDE" : "iFit";
            throw new RecoveryRequired(
                "Follow these steps to switch, or tap Back to return to " + currentApp
                + " and finish your workout.\n" + RECOVERY_STEPS);
        }
    }

    // A previous workout's key removal must never authorize a new recovery.
    private boolean recentKeyRemoval(String processes) throws Exception {
        long now = System.currentTimeMillis();
        if (processes.contains(STRIDE)) {
            String report = shell.read("logcat -d -v epoch -s Stride:V | grep 'board WorkoutMode ->' | tail -n 1");
            if (report.endsWith("-> 8 (safetyKeyOut)")) {
                String[] fields = report.split("\\s+");
                long age = now - (long) (Double.parseDouble(fields[0]) * 1000);
                for (String process : processes.split("\n")) {
                    if (process.endsWith(STRIDE) && process.split("\\s+")[1].equals(fields[1])) {
                        return age >= 0 && age <= 120000;
                    }
                }
            }
        }
        if (!processes.contains(GLASS)) return false;
        String report = shell.read("grep 'Changed CONSOLE_STATE' " + LOG + " | tail -n 1");
        if (!report.endsWith(" to SAFETY_KEY_REMOVED")) return false;
        SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
        time.setTimeZone(TimeZone.getTimeZone("UTC"));
        time.setLenient(false);
        long reported = time.parse(report.substring(0, 12)).getTime();
        long localNow = (now + TimeZone.getDefault().getOffset(now)) % 86400000;
        return (localNow - reported + 86400000) % 86400000 <= 120000;
    }

    boolean recoveryAvailable() throws Exception {
        return recentKeyRemoval(running());
    }

    void closeBoth() throws Exception {
        verifyBoard();
        String processes = running();
        if (!binding().endsWith("/usbfs") || !recentKeyRemoval(processes) || !running().equals(processes)) {
            throw new RecoveryRequired(
                "The switcher could not confirm a recent safety-key removal.\n"
                + "Keep the belt stopped and stay off it. If the key is still in, remove it now.\n"
                + "Tap Check local access. If it confirms the key is out, tap Close both apps.\n"
                + "If the warning persists, leave the key out and check the console.");
        }
        status.show("Closing STRIDE and iFit’s controller…");
        if (processes.contains(STRIDE)) shell.read("am force-stop --user 0 dev.stride.hud");
        if (processes.contains(GLASS)) shell.read("am force-stop --user 0 com.ifit.glassos_service");
        waitForRelease();
        if (!running().isEmpty()) throw new IOException("A controller app restarted. Check the console.");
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

    private void verifyIfitControls() throws Exception {
        // The controller can be ready before the dashboard has recreated its overlay windows.
        long end = SystemClock.elapsedRealtime() + 35000;
        while (SystemClock.elapsedRealtime() < end) {
            if (hasIfitControls()) return;
            Thread.sleep(800);
        }
        throw new IOException("iFit connected, but controls could not be verified. Keep the belt stopped and check the screen.");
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
                if (line.contains("board WorkoutMode ->") && binding().endsWith("/usbfs")) {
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
        String dashboard = "com.ifit.mithlond/com.ifit.val_dashboard_feature.view.DashboardComposeActivity";
        String tasks = shell.read("dumpsys activity activities | grep -F 'Hist #' | grep -F 'com.ifit.mithlond/'");
        if (tasks.contains(dashboard)) {
            open(dashboard);
        } else if (tasks.contains("com.ifit.mithlond/.view.MainActivity")) {
            open("com.ifit.mithlond/.view.MainActivity");
        } else {
            open("com.ifit.launcher/.MainActivity");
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
            throw new RecoveryRequired("Both apps are running. Close both to choose a session.\n" + RECOVERY_STEPS);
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
        if (stride) closeIfitControls();
        String stamp = shell.read("date +%H:%M:%S");
        if (stride) {
            status.show("Opening STRIDE. Approve USB access if asked.");
            open("dev.stride.hud/.MainActivity");
            waitForStride(stamp);
            if (hasIfitControls()) {
                requireIdle(true);
                closeIfitControls();
            }
        } else {
            status.show("Reconnecting iFit…");
            startGlass();
            waitForGlass(stamp);
        }
    }
}
