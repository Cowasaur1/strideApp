# Using STRIDE and iFit on one console

This guide is for the **manual STRIDE** and **Session Switcher** pair. For the tested system see [the hardware report](../README.md#tested-setup). The switcher expects Android 7.1.2, iFit GlassOS, the Rivendell controls and an ICON USB controller at the same device path as on that console.

Read [Safety](../SAFETY.md) before installing. A profile or Guest can start the belt immediately. Keep the belt stopped and clear, step off and remove the safety key for installation. Keep iFit, its Home settings and its startup components intact. Skip the upstream replacement scripts and factory reset.

## Install the pair

1. [Build and sign both apps](#build-from-source) for **STRIDE 0.8.2-manual.3** and **Session Switcher 1.18**. The earlier signed release pairs STRIDE 0.8.2-manual.1 with Session Switcher 1.11. For those downloads, compare the files with the release checksums. On Windows use `Get-FileHash -Algorithm SHA256 *.apk` in the download directory.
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

Hold the floating button still for two seconds until it turns teal, then drag it. A short tap opens the chooser. STRIDE’s idle screen hides the button after roughly five minutes. Tap the clock to wake it. The display can remain powered and bright on this console.

After STRIDE connects, the switcher closes the stopped iFit dashboard to release memory. Returning to iFit starts its dashboard again. Wait for the dashboard and controls before using the treadmill.

## Media launcher

The media dock requires STRIDE 0.8.2-manual.2 and Session Switcher 1.12 or later. With STRIDE open, tap **Apps** next to **Switch interface**. The menu lists supported media apps already installed and enabled on the console. It also offers **Web viewer**, which opens YouTube and accepts an HTTPS address. In Session Switcher 1.13 or later, tap **Peloton** beside **YouTube** to open the Peloton member site.

The public build uses the console’s installed WebView. The Peloton site and player can show a blank page on WebView 83. The successful playback test used optional, version-specific local compatibility files. The repository contains the viewer and its local asset lookup. Third-party site scripts stay out of the public build. If you have authorized local compatibility assets, use `-PpelotonAssets=PATH_TO_ASSETS` with Gradle. Place the matching files in the `peloton/` subdirectory using the exact names in `WebViewer.java`. A site update can change those names.

Peloton’s terms require written permission from an authorized representative to redistribute or adapt its service code. This includes sharing modified player scripts in a separate download. The viewer can link to the official member site. For a blank player, members can use Peloton’s supported web or TV options. [Peloton terms](https://www.onepeloton.com/terms-of-service) · [Peloton viewing options](https://support.onepeloton.com/s/article/360041841611-Streaming-Peloton-Classes-On-Your-TV?language=en_US)

**Return to STRIDE** brings the running session back to the front. The dock displays the session state, speed, incline, distance and calories using STRIDE’s units. Tap **Hide stats** or **Show stats** to toggle the numbers. If controller data stops arriving or STRIDE reports a safety warning, the dock replaces the numbers with a warning. Return to the workout screen and check the controller before continuing. The dock is read-only and cannot start or stop a workout.

The viewer runs separately from STRIDE’s workout interface. It has no motor-control bridge. The launcher does not install media apps, change the default Home app or add a casting receiver. For the first check, leave STRIDE on Welcome, open the viewer and return to STRIDE without selecting a profile.

## Recover from a workout warning

The controller can still report a pause after the welcome screen appears. If a workout is active, tap **Back** to return to the named app. To release both controller apps and choose again:

1. Verify the belt is fully stopped and clear. Step off and leave the safety key in.
2. Tap **Close both apps**, then **Belt stopped • Close both** to confirm. This can discard an unfinished workout. When both apps are open, the switcher checks each app for a paused or idle state. A running workout or missing state blocks recovery.
3. Wait for **Both controller apps are closed. USB is free.** Choose iFit or STRIDE. The switcher stays open until you choose.

## Troubleshooting

- **Connection refused** — disconnect other ADB clients. Check whether debugging is still enabled on the console. Some iFit builds turn it off at reboot. Re-enable it through Developer options and check local access again.
- **No floating button** — open Session Switcher from the launcher or repeat the explicit launch command above. Check overlay permission. If STRIDE is showing its idle clock, tap the clock first.
- **Controller check failed** — tap **Back** to return to the current app. Check that the belt is stopped and the console is on the dashboard or welcome screen. If the warning persists, leave the current controller connected.
- **iFit window or controls** — the switcher normally starts GlassOS in the background. If Android rejects that start, the white GlassOS startup screen may appear. Wait for iFit to reconnect. If the controls are missing, keep the belt stopped.
- **Return to iFit only** — switch to iFit and verify it has the controller before removing either app. Uninstalling STRIDE deletes its local data. Remove Session Switcher through Android’s app settings if you want to remove the chooser. Disable debugging if you no longer use it.

## Build from source

Install JDK 17 or 21, Android SDK Platform 34 extension 12 and Build Tools 34.0.0. Set `ANDROID_HOME` to the SDK directory. From `console/stride` run:

```sh
sh ./gradlew :app:assembleRelease :switcher:assembleRelease
```

On Windows use an installed Gradle 8.9 with the same tasks. The modules are `app` (STRIDE) and `switcher`. Their outputs are under each module’s `build/outputs/apk/release`. With no signing configuration, both release APKs are unsigned. To sign a personal build, create your own private keystore outside the checkout and set these properties in the ignored `console/stride/local.properties` file:

```properties
stride.keystore=/absolute/path/to/private.keystore
stride.keystore.password=YOUR_STORE_PASSWORD
stride.key.alias=YOUR_KEY_ALIAS
stride.key.password=YOUR_KEY_PASSWORD
```

The switcher uses the same key unless you provide the four equivalent `switcher.*` properties. Retain the keys for updates. Keep `local.properties`, keys, ADB identities and backups private. Leave any `mqtt.*` and `ha.*` values out of distributable builds because STRIDE embeds them. Verify signatures with `apksigner verify --verbose APK_PATH`.

The switcher uses [AdbLib 1.3](https://github.com/tananaev/adblib) under the [BSD 3-Clause license](ADBLIB-LICENSE.txt). See [NOTICE](../NOTICE) for the full list of third-party components.

## Known test result

Both release modules build. Running `sh ./gradlew :app:testReleaseUnitTest` passed 12 of 13 tests. The GPX golden digest test expects a 1.5% grade for its first segment and receives 2.5%. The same failure occurs on the unmodified [parent commit](https://github.com/Scott-Ain/strideApp/commit/92d44a724aabb2d6ada8211878c73e5ef3cf31f3). This fork keeps the upstream grade calculation.
