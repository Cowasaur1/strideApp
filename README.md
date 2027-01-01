# STRIDE + iFit Session Switcher

Keep iFit on your NordicTrack Commercial 2950 and choose STRIDE on the console. This fork pairs **STRIDE 0.8.2-manual.4-coach-intervals** with **Session Switcher 1.21-recovery-test**. The switcher uses local ADB after setup. STRIDE runs the workout and the built-in Watch browser.

[Build and install](docs/SWITCHER.md) · [Safety](SAFETY.md) · [What's new](docs/RELEASE_NOTES.md) · [Screen gallery](docs/GALLERY.md)

> **Read [Safety](SAFETY.md) before using STRIDE.** Selecting a profile and workout opens the START screen. The physical speed keys can move the belt from that screen. Attach the safety clip, keep the deck clear when switching apps and use the physical stop or safety key in an emergency.

## What's new

- **Sessions.** Adjust durations in five-second steps below five minutes. To set a 30-second work interval, tap **+** once from 25 seconds or **−** twice from 40 seconds.
- **Coach in Watch.** Coach messages appear at the bottom of the screen, just above the workout controls, while you watch Peloton or YouTube. Tap the message to dismiss it.
- **Start and Stop.** Tap START or use a numbered speed key on a ready manual workout. When the controller reports a valid running speed, STRIDE starts at that pace. Physical Stop pauses the workout. Physical Start can resume it at the controller's reported pace. **End Workout** from Pause goes straight to the summary.
- **Warm-up.** Tap **Skip Warm-up** or go above the configured warm-up speed. Time, distance, calories and other totals carry into the workout by default. You can change this in Settings.
- **History.** Tap **History** on the profile screen. Select a person to see their saved workouts, totals and average speeds. The console keeps up to 750 qualifying workouts across all profiles. Guest workouts are excluded.
- **Watch.** In Original on the 1920 × 1080 console, open Peloton or YouTube from the workout screen. A blue ring and **Tap received** acknowledge a touch. The toolbar shows page-loading progress. Use **Exit Video** to return to the workout. [Watch guide](docs/SWITCHER.md#watch)
- **Sleep.** A paused workout goes dark after an hour without a touch. The first tap wakes the display and leaves the workout paused. Welcome and Summary use the **Sleep after** setting. STRIDE saves the backlight level before sleep so it can restore it after a restart.
- **Switching.** The chooser checks which app owns the USB controller before switching. Use **Switch interface** on STRIDE's Welcome screen or the movable button in iFit. [Recovery instructions](docs/SWITCHER.md#recover-from-a-workout-warning)

## Tested setup

One NordicTrack Commercial 2950 with Android 7.1.2 (API 25), a 1920 × 1080 display, board 406233 and firmware 83.194. The controller reports ICON Generic HID (USB 213c:0002).

We tested physical Stop and Resume, repeated numbered starts from Pause, a new workout after End, the warm-up transition, profile history and Peloton touch feedback on the console. A numbered start from Idle failed in an earlier test. Use the on-screen START if a speed key has no effect. The one-hour timeout and wake behavior passed simulated clock tests across all five layouts.

Switching requires authorized local ADB on the console. Disconnect the PC after setup so the switcher can connect. [Troubleshooting](docs/SWITCHER.md#troubleshooting)

## Attribution

Keran McKenzie created STRIDE. Scott Ainslie adapted it for Android 7, WebView 83 and 1920 × 1080 consoles. The upstream forks contributed custom interval sessions, imperial units, cooldown controls and route improvements. The original project links below identify the contributors and their work.

Session Switcher uses AdbLib for its local Android connection. STRIDE uses GeckoView for Watch, Eclipse Paho for MQTT and Leaflet for route maps. See [third-party credits and licenses](NOTICE).

This fork builds on [Scott-Ain/strideApp v0.8.2](https://github.com/Scott-Ain/strideApp/tree/v0.8.2), with upstream contributions from [keranm](https://github.com/keranm/strideApp), [1h8fulkat](https://github.com/1h8fulkat/strideApp) and [gregaiello](https://github.com/gregaiello/strideApp). See [upstream changes](changes.md), [licensing and notices](NOTICE) and [the upstream README](https://github.com/Scott-Ain/strideApp/blob/v0.8.2/README.md).

![STRIDE Original at 1920 × 1080 with the workout controls below the track](docs/screenshots/oval-original.png)

[See all five layouts on the Commercial 2950](docs/GALLERY.md). The previews use demo data at the console’s native resolution.

## What's in here

| | |
|---|---|
| **`console/`** | STRIDE and Session Switcher run on the treadmill’s own screen. Talks to the motor board over USB, drives the incline, runs guided walks, and gives you five completely different interfaces to pick from. |
| **`homeassistant/`** | Optional scripts for the coach, the reminders and a health dashboard. The treadmill shows up in Home Assistant without any of them. |
| **`protocol/`** | The [FitPro serial protocol](protocol/FITPRO_PROTOCOL.md), decoded and written down. If you're working on a different machine, start here. |

There used to be an `ios/` folder. That's now its own thing,
**[AH for HA](https://github.com/keranm/ah-for-ha)**, which pushes Apple Health
into Home Assistant and has no treadmill in it at all. It grew to 39 metrics,
rings, sleep stages and workouts, and most people who want that will never own
a treadmill.

STRIDE kept the half it cares about. An outdoor walk can still become a
gradient profile the deck replays, because that arrives over MQTT and the
console has never cared who published it.

---

## Home Assistant needs nothing installed

Put your broker details into Settings → Home Assistant on the treadmill and a
**Treadmill** device shows up, with speed, incline, distance, elapsed, pulse,
calories, mode and workout, plus a device per person as they walk. The console
publishes its own MQTT discovery, so there's no integration, no YAML and no
custom component.

Build whatever dashboard you like from it. There's no STRIDE dashboard you have
to accept.

The `homeassistant/` scripts are for the extras: the coach, the reminders, and
an opinionated health dashboard if you want a starting point.

---

## Installing

Use the [two-app installation guide](docs/SWITCHER.md). Keep iFit and the existing Home settings. The upstream replacement scripts, including `tools/unchain.sh`, disable iFit and change Home.

---

## Configuration

**The console configures itself.** Broker details, who walks, units, warm-up,
coach, heart rate, display: all of it lives in Settings on the treadmill's own
screen. No config files, no rebuild.

**The Home Assistant side reads one file:**

```sh
cp homeassistant/stride.conf.example homeassistant/stride.conf
```

Every key is documented in the example. Leave anything blank and that subject
is simply absent, so no scale, no blood-pressure cuff, no phone. The coach says
nothing about what it wasn't given rather than guessing at it.

`coach_ai_task` has no default, because which AI entity you have depends on
which integration you set up.

**For weekly and monthly totals**, copy
[`homeassistant/packages/stride.yaml`](homeassistant/packages/stride.yaml) into
your Home Assistant config. The console's distance counter resets every walk,
so the accumulating has to happen in HA. That file also creates the helpers the
coach and reminders need.

---

## How it's put together

A few decisions that will save you reading the code to find them.

- **Kotlin owns the treadmill, HTML owns the screen.** The five interfaces are
  HTML in a WebView, so you can design them in a browser. Tap SPEED+ and the
  belt speeds up, but the request goes through Kotlin first, which clamps it to
  whatever the board says it can do. A bad layout can't outrun the machine.
- **The coach decides when to speak, Home Assistant decides what it says.**
  With HA unreachable it still marks your kilometres, using a set of lines
  built into the console.
- **Never hand over a number without its age.** Health metrics that reset at
  midnight are withheld entirely if they haven't changed since midnight, rather
  than being passed on as today's. This one came from a real incident: the
  sensors hold yesterday's closing total and look exactly like today's running
  total, so the coach quoted yesterday's numbers back at me as though they were
  fresh.
- **Coaching and recording follow the selected profile.** Guests get
  neither. They're summarised at the end of a walk and then forgotten.

---

## Fork it

Please do. STRIDE is [Apache-2.0](LICENSE), so you can change it, ship it, sell
it and build something else out of it without asking me. There's no CLA and you
keep the copyright on whatever you write.

For a compatibility report, include the model, Android version, board and firmware. Leave personal data and credentials out of public reports.

[CONTRIBUTING.md](CONTRIBUTING.md) covers getting set up, where things live,
how to redesign an interface in a browser without touching a treadmill, and the
rules I'd ask you to keep if you're changing anything that moves the belt.

---

## Thanks

**[nordictrack-ftms-bridge](https://github.com/ciarancoffey/nordictrack-ftms-bridge)**
by @[ciarancoffey](https://github.com/ciarancoffey). A couple of folks on reddit asked whether STRIDE could speak FTMS, which is the
standard Bluetooth service Zwift and friends use to talk to a treadmill, and
I took a look at Ciaran's project. This showed that YES an iFit Android console can be a Bluetooth LE *peripheral*, not just a
central. Using that as inspiration I coded up a working FTMS implementation

That project is AGPL-3.0 and STRIDE is Apache-2.0, so no code moves between
them. FTMS is a published Bluetooth SIG specification, and anything built here
gets built from the spec.

The [upstream installation credits](docs/INSTALL.md#credit) cover the community Gen 6 guide.

---

## Licence

[Apache-2.0](LICENSE). No warranty, and see [SAFETY.md](SAFETY.md).

STRIDE is an independent project, built for compatibility with hardware its
authors own. Not affiliated with or endorsed by iFIT, ICON Health & Fitness,
NordicTrack, ProForm, Apple or Home Assistant. Trademarks belong to their
owners and are used here only to say what this works with.

This repository contains no code from any of those companies.
