# STRIDE 0.8.2-manual.4-coach-intervals and Session Switcher 1.21-recovery-test

## Sessions and Coach

- The Sessions editor adjusts work, recovery, warm-up, cool-down and progression times in five-second steps below five minutes. At 5:00, tap **−** for 4:55 or **+** for 6:00.
- In the Original layout, Watch shows one Coach message in its usual spot above the workout controls, including during full-screen video. Tap the message to dismiss it or let it fade automatically.

## Console features

This source update matches the STRIDE version tested on a NordicTrack Commercial 2950 with Android 7.1.2, a 1920 × 1080 display and controller firmware 83.194. It keeps iFit available and adds a built-in Watch browser in the Original layout.

## Workouts

- The profile picker leads to a ready screen. START begins the selected workout. A numbered speed key can also start a manual workout when the controller reports that it is running.
- STRIDE sends the run command first and waits for confirmation before sending a speed. It checks the controller again after a rejected stop or idle request. This addresses repeated commands and the WAITING screen after ending a workout.
- Physical Stop pauses the workout. Physical Start can resume at the controller's reported pace. End Workout from Pause goes straight to the summary.
- Skip Warm-up and going above the configured warm-up pace both begin the workout. Warm-up totals carry forward by default.
- History shows each named profile's completed workouts. The existing three-minute and 300-meter minimums apply.
- A paused workout sleeps after one hour of inactivity. A tap wakes the display and preserves the pause. The app saves the backlight level before sleep to recover it on restart.

## Watch and switching

Watch uses GeckoView 144 with the official Peloton and YouTube sites. Tap feedback and page progress appear in the toolbar. Sign in directly on the console. Reset Peloton clears its site data after confirmation.

Session Switcher checks controller ownership and supports recovery for paused sessions. A running or unknown controller state requires the safety-key recovery procedure in the installation guide.

## Verification

On the tested console, numbered starts from Pause and physical Stop → Start worked. A numbered start from Idle failed in an earlier test. Use on-screen START if the controller ignores a speed key. The one-hour timer passed simulated tests across all five layouts. A restart during sleep still needs an on-device check.

Both Android modules built locally using cached dependencies. Eighteen of nineteen unit tests passed. The GPX grade mismatch also occurs on the parent project.

[Installation and troubleshooting](https://github.com/Cowasaur1/strideApp/blob/main/docs/SWITCHER.md) · [Safety](https://github.com/Cowasaur1/strideApp/blob/main/SAFETY.md) · [Screens](https://github.com/Cowasaur1/strideApp/blob/main/docs/GALLERY.md)
