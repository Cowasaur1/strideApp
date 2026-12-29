# Using STRIDE and iFit on one console

This guide is for the **manual STRIDE** and **Session Switcher** pair. For the tested system see [the hardware report](../README.md#tested-setup). The switcher expects Android 7.1.2, iFit GlassOS, the Rivendell controls and an ICON USB controller at the same device path as on that console.

Read [Safety](../SAFETY.md) before installing. A profile or Guest can start the belt immediately. Keep the belt stopped and clear, step off and remove the safety key for installation. Keep iFit, its Home settings and its startup components intact. Skip the upstream replacement scripts and factory reset.

## Install the pair

1. Download **STRIDE-0.8.2-manual.1.apk** and **SessionSwitcher-1.11.apk** from [this fork’s releases](https://github.com/Cowasaur1/strideApp/releases/latest). Compare the files with the release checksums. On Windows use `Get-FileHash -Algorithm SHA256 *.apk` in the download directory.
2. Install [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools) on your computer. Use a trusted, isolated network. The console needs Android debugging enabled and authorized ADB over TCP, including loopback at port 5555. The switcher cannot enable it for you. Use the console’s own Developer options if available. Never expose the debugging port to the internet.
3. With iFit open and the treadmill idle, substitute the console’s address for `CONSOLE_IP`. Approve the computer on the console for installation only. Verify that `adb devices` lists the intended console as `device`. The commands below target only that address.

   ```sh
   adb connect CONSOLE_IP:5555
   adb devices
   adb -s CONSOLE_IP:5555 install -r STRIDE-0.8.2-manual.1.apk
   adb -s CONSOLE_IP:5555 install -r SessionSwitcher-1.11.apk
   adb -s CONSOLE_IP:5555 shell am start -n local.console.switcher/.Switcher
   ```

   If an install reports a signature mismatch, stop. The manual version uses the same package ID as upstream STRIDE. Android requires the same signing key for an in-place update. Uninstalling an existing app erases its local data. Save your settings and history before deciding how to migrate.

4. Tap **Enable floating button** and allow **Draw over other apps** for Session Switcher. If the settings screen has no Back button, run the last `am start` command again to return to the chooser.
5. Disconnect the PC with `adb disconnect CONSOLE_IP:5555`. The computer connection can compete with the switcher’s local session.
6. Tap **Check local access**. On the console, approve the switcher’s own debugging key. **Always allow** grants this app ongoing Android shell access on this treadmill. Use it only if you trust the build and want switching without repeated prompts. The switcher creates its own key on the device and stores it encrypted. A successful check shows **Android shell UID 2000** or confirms that the safety key is out.

## Switch sessions

1. Stop the belt, step off and check that the deck is clear. Tap **Switch interface**. The chooser also opens shortly after boot. iFit may come to the foreground afterward.
2. Select **STRIDE** or **iFit**, then **Belt stopped • Switch**. Stay at the console until the selected app is ready. When STRIDE requests access to **ICON Generic HID**, approve it once and leave **Use by default** unchecked. If a safety screen covers the prompt, follow the normal safety-key procedure with the clip attached and feet on the side rails.
3. For the first test, leave STRIDE on Welcome. Avoid Guest, profiles, Start and workout controls. Switch back to iFit and verify its dashboard, bar and arrows return. Allow up to a minute for reconnection. If the controller or controls fail to return, keep the belt stopped and resolve the problem before use.

Hold the floating button still for two seconds until it turns teal, then drag it. A short tap opens the chooser. STRIDE’s idle screen hides the button after roughly five minutes. Tap the clock to wake it. The display can remain powered and bright on this console.

## Recover from a workout warning

The controller can still report a pause after the welcome screen appears. If a workout is active, tap **Back** to return to the named app. To release both controller apps and choose again:

1. Verify the belt is fully stopped and clear. Step off, remove the safety key and leave it out.
2. Within two minutes of removing the key, tap **Close both apps**, then **Key out • Close both**. This can discard an unfinished workout. The switcher checks for a recent safety-key report and refuses the request if it cannot confirm one.
3. Wait for **Both controller apps are closed. USB is free.** Choose iFit or STRIDE. The switcher stays open until you choose. Keep the key out until an app is selected and follow its normal safety procedure.

## Troubleshooting

- **Connection refused** — disconnect other ADB clients. Check whether debugging is still enabled on the console. Some iFit builds turn it off at reboot. Re-enable it through Developer options and check local access again.
- **No floating button** — open Session Switcher from the launcher or repeat the explicit launch command above. Check overlay permission. If STRIDE is showing its idle clock, tap the clock first.
- **Key removal not confirmed** — keep the belt stopped and the key out. Tap **Check local access**. If the controller still cannot confirm the key state, stop the handoff. Do not force-stop a controller to get around this check.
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
