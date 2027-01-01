# Using STRIDE and iFit on one console

This guide is for the **manual STRIDE** and **Session Switcher** pair. For the tested system see [the hardware report](../README.md#tested-setup). The switcher expects Android 7.1.2, iFit GlassOS, the Rivendell controls and an ICON USB controller at the same device path as on that console.

Read [Safety](../SAFETY.md) before installing. A numbered speed key can move the belt on the START screen. Keep the belt stopped and clear, step off and remove the safety key for installation. Keep iFit, its Home settings and its startup components intact. Skip the upstream replacement scripts and factory reset.

## Install the pair

1. [Build and sign both apps](#build-from-source) for **STRIDE 0.8.2-manual.4-coach-intervals** and **Session Switcher 1.21-recovery-test**. For signed downloads, compare the files with the release checksums. On Windows use `Get-FileHash -Algorithm SHA256 *.apk` in the download directory.
2. Install [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools) on your computer. Use a trusted, isolated network. The console needs Android debugging enabled and authorized ADB over TCP, including loopback at port 5555. The switcher cannot enable it for you. Use the console’s own Developer options if available. Never expose the debugging port to the internet.
3. With iFit open and the treadmill idle, substitute the console’s address for `CONSOLE_IP`. Approve the computer on the console for installation only. Verify that `adb devices` lists the intended console as `device`. The commands below target only that address.

   ```sh
   adb connect CONSOLE_IP:5555
   adb devices
   adb -s CONSOLE_IP:5555 install -r PATH_TO_SIGNED_STRIDE_APK
   adb -s CONSOLE_IP:5555 install -r PATH_TO_SIGNED_SWITCHER_APK
   adb -s CONSOLE_IP:5555 shell am start -n local.console.switcher/.Switcher
   ```

   If an install reports a signature mismatch, stop. The manual version uses the same package ID as upstream STRIDE. Android requires the same signing key for an in-place update. Uninstalling an existing app erases its local data. Save your settings and history before deciding how to migrate.

4. Tap **Enable floating button** and allow **Draw over other apps** for Session Switcher. If the settings screen has no Back button, run the last `am start` command again to return to the chooser.
5. Disconnect the PC with `adb disconnect CONSOLE_IP:5555`. The computer connection can compete with the switcher’s local session.
6. Tap **Check local access**. On the console, approve the switcher’s own debugging key. **Always allow** grants this app ongoing Android shell access on this treadmill. Use it only if you trust the build and want switching without repeated prompts. The switcher creates its own key on the device and stores it encrypted. A successful check shows **Android shell UID 2000** or offers **Close both apps**.

## Switch sessions

To return to the current screen, tap **Switch interface** and choose the app you were using. This works like **Back** and keeps the session open.

1. Stop the belt, step off and check that the deck is clear. Tap **Switch interface**. The chooser also opens shortly after boot. iFit may come to the foreground afterward.
2. Select **STRIDE** or **iFit**, then **Belt stopped • Switch**. Stay at the console until the selected app is ready. When STRIDE requests access to **ICON Generic HID**, approve it once and leave **Use by default** unchecked. If a safety screen covers the prompt, follow the normal safety-key procedure with the clip attached and feet on the side rails.
3. For the first test, leave STRIDE on Welcome. Avoid Guest, profiles, Start and workout controls. Switch back to iFit and verify its dashboard, bar and arrows return. Allow up to a minute for reconnection. If the controller or controls fail to return, keep the belt stopped and resolve the problem before use.

Hold the floating button still for two seconds until it turns teal, then drag it. A short tap opens the chooser. In STRIDE Original, **Switch interface** is on Welcome. The floating button hides when the backlight is off.

After STRIDE connects, the switcher closes the stopped iFit dashboard to release memory. Returning to iFit starts its dashboard again. Wait for the dashboard and controls before using the treadmill.

## Start, pause and finish

1. Select your profile and a workout. Wait for **START**. **WAITING** means the controller has not confirmed that it is ready. Keep the physical speed keys untouched until you're ready for the belt to move.
2. Tap **START**. On the tested 2950, a numbered speed key can also start a ready manual workout. STRIDE reads the controller's running state and target speed. It does not rely on individual button codes. If a key has no effect from Idle, use on-screen **START**. Saved interval and progression sessions require the on-screen start.
3. For manual workouts and routes, use **Skip Warm-up** or go above the configured warm-up speed. STRIDE compares speeds at the precision shown on the dial. With **Carry warm-up into the workout** enabled, the timer, distance, calories and other totals continue from the first step. The warm-up distance counts toward the end of a route.
4. Physical Stop pauses the workout. On the tested console, physical Start can resume a workout paused by physical Stop. STRIDE uses the speed reported by the controller, which may be slower than the previous pace. On-screen **Resume** uses the remembered pace. If the board reports Results, wait for a valid stopped state before resuming.
5. From Pause, **End Workout** opens the summary directly. During a workout, **Cool Down / End** begins the configured cool-down. You can finish early from the cool-down screen.

## History and sleep

Tap **History** on the profile screen and select a person. The newest workout appears first. History shows the date, workout, duration, distance, calories, average speed and average pulse when available. It uses the console's units and clock settings.

STRIDE saves completed workouts for named profiles locally. A workout must last at least three minutes and cover at least 300 meters. Guest walks are excluded. The console retains the newest 750 workouts across all profiles.

**Sleep after** applies to Welcome and Summary. A paused workout has its own one-hour inactivity timer. Tap once to wake the display. The workout stays paused until you choose what to do. If the controller also went to sleep, STRIDE asks before waking it.

## Watch

On the 1920 × 1080 **Original** layout, select a workout and tap **Watch** on the ready or active screen. STRIDE opens the official Peloton site inside its own GeckoView 144 browser. Use the **YouTube** button to switch sites. The workout controls stay around the player. **Exit Video** closes the viewer and returns to the workout.

Coach messages appear at the bottom of the screen, just above the workout controls, even when the video is full screen. Tap **Dismiss** on the message to clear it while the video continues.

A blue ring and **Tap received** acknowledge a touch inside the browser. **Loading…** and a percentage indicate a page load. A site can handle a tap without starting a new page load.

Sign in directly on the site. A routine Peloton refresh clears its cache while preserving sign-in data. **Reset Peloton** asks for confirmation before clearing site data and requiring a new login. The viewer has no workout-control bridge. If STRIDE detects an unsafe state or loses controller data, it hides the viewer.

## Recover from a workout warning

The controller can still report a pause after the welcome screen appears. If a workout is active, tap **Back** to return to the named app. To release both controller apps and choose again:

1. Verify the belt is fully stopped and clear. Step off and leave the safety key in.
2. Tap **Close both apps**, then **Belt stopped • Close both** to confirm. This can discard an unfinished workout. When both apps are open, the switcher checks each app for a paused or idle state. A running workout or missing state blocks recovery.
3. Wait for **Both controller apps are closed. USB is free.** Choose iFit or STRIDE. The switcher stays open until you choose.

For a running or unknown state, the switcher offers **Arm recovery**. Stop the belt completely, step off and confirm it is clear. After arming, remove the safety key within 30 seconds and leave it out. The switcher waits for the controller to confirm removal before closing the apps. If confirmation never arrives, the request times out.

## Troubleshooting

- **Connection refused** — disconnect other ADB clients. Check whether debugging is still enabled on the console. Some iFit builds turn it off at reboot. Re-enable it through Developer options and check local access again.
- **No floating button** — open Session Switcher from the launcher or repeat the explicit launch command above. Check overlay permission. If the display is dark, tap once to wake it. In Original, use the Welcome screen button.
- **Controller check failed** — tap **Back** to return to the current app. Check that the belt is stopped and the console is on the dashboard or welcome screen. If the warning persists, leave the current controller connected.
- **iFit window or controls** — the switcher normally starts GlassOS in the background. If Android rejects that start, the white GlassOS startup screen may appear. Wait for iFit to reconnect. If the controls are missing, keep the belt stopped.
- **Return to iFit only** — switch to iFit and verify it has the controller before removing either app. Uninstalling STRIDE deletes its local data. Remove Session Switcher through Android’s app settings if you want to remove the chooser. Disable debugging if you no longer use it.

## Build from source

Install JDK 17 or 21, Android SDK Platform 36 and Build Tools 35.0.0. The build downloads the ARM64 GeckoView and playback libraries from Mozilla Maven. Set `ANDROID_HOME` to the SDK directory. From `console/stride` run:

```sh
sh ./gradlew :app:assembleRelease :switcher:assembleRelease
```

On Windows use an installed Gradle 8.11.1 with the same tasks. The modules are `app` (STRIDE) and `switcher`. Their outputs are under each module’s `build/outputs/apk/release`. With no signing configuration, both release APKs are unsigned. To sign a personal build, create your own private keystore outside the checkout and set these properties in the ignored `console/stride/local.properties` file:

```properties
stride.keystore=/absolute/path/to/private.keystore
stride.keystore.password=YOUR_STORE_PASSWORD
stride.key.alias=YOUR_KEY_ALIAS
stride.key.password=YOUR_KEY_PASSWORD
```

The switcher uses the same key unless you provide the four equivalent `switcher.*` properties. Retain the keys for updates. Keep `local.properties`, keys, ADB identities and backups private. Leave any `mqtt.*` and `ha.*` values out of distributable builds because STRIDE embeds them. Verify signatures with `apksigner verify --verbose APK_PATH`.

The switcher uses [AdbLib 1.3](https://github.com/tananaev/adblib) under the [BSD 3-Clause license](ADBLIB-LICENSE.txt). See [NOTICE](../NOTICE) for the full list of third-party components.

## Known test result

Both release modules build. Running `sh ./gradlew :app:testReleaseUnitTest` passed 18 of 19 tests. The GPX golden digest test expects a 1.5% grade for its first segment and receives 2.5%. The same failure occurs on the unmodified [parent commit](https://github.com/Scott-Ain/strideApp/commit/92d44a724aabb2d6ada8211878c73e5ef3cf31f3). This fork keeps the upstream grade calculation.
