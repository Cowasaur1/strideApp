# STRIDE 0.8.2-manual.1 + Session Switcher 1.11

Use the two APKs together to keep iFit and launch STRIDE on demand. The switcher runs on the console after local ADB setup. The physical safety key remains essential.

- [Installation and troubleshooting](https://github.com/Cowasaur1/strideApp/blob/main/docs/SWITCHER.md)
- [Safety](https://github.com/Cowasaur1/strideApp/blob/main/SAFETY.md)

Tested on one NordicTrack Commercial 2950 with Android 7.1.2, board 406233 and firmware 83.194. Stationary tests covered both handoff directions, the recovery chooser, overlay sleep and background startup of iFit. Other models may differ.

A profile or Guest can start the belt immediately. Stop the belt and step off before switching. If the controller still reports a paused session, the chooser explains how to return to the named app or close both apps after removing the key.

The upstream GPX grade fixture still fails on this build and the parent commit. See the [test details](https://github.com/Cowasaur1/strideApp/blob/main/docs/SWITCHER.md#known-test-result).
