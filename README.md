# STRIDE + iFit Session Switcher

Keep iFit on your NordicTrack and choose STRIDE when you want it. The current source pairs **STRIDE 0.8.2-manual.3** with **Session Switcher 1.18**. After setup, you can switch on the console without a PC.

**[Build and install both apps](docs/SWITCHER.md)** · [Safety](SAFETY.md) · [Build from source](docs/SWITCHER.md#build-from-source)

> **Read [Safety](SAFETY.md) first.** STRIDE controls a motorized treadmill. Selecting Guest or a profile can start the belt immediately. Stop the belt, step off and keep the safety key within reach before switching. Use the physical stop and safety key for an emergency.

## What changed

- **Manual STRIDE** opens on demand. Its manifest no longer registers for boot, Home or USB attachment. iFit stays installed and keeps its normal Home and startup settings.
- **Session Switcher** opens a chooser at startup and adds a movable **Switch interface** button. Tap it to choose an app. Hold still for two seconds until it turns teal, then drag. The button hides on STRIDE’s idle screen and returns on wake.
- **Controller handoff** releases the USB controller before starting the other app. The switcher hides iFit’s bar and arrows in STRIDE and starts GlassOS in the background on return to iFit. It checks that iFit reclaimed USB and restored its controls.
- **Return to the current app** by selecting it again. The switcher checks the USB claim and the running controller process, then returns to the same screen just like **Back**.
- **Memory** is released after STRIDE connects and the switcher verifies that iFit's dashboard is stopped. Switching back starts the dashboard again and checks that the controls have returned.
- **Media** opens from **Apps** in STRIDE. The web viewer and supported installed media apps can display a live stats strip. The viewer includes YouTube and Peloton bookmarks. [Viewer compatibility](docs/SWITCHER.md#media-launcher)
- **Recovery** lets you return to a paused session or choose **Close both apps** after confirming the belt is fully stopped. The safety key can stay in. A running or unknown workout state blocks recovery.
- **Cooldown** uses the label **COOL DOWN / END** across all five layouts. It starts the configured cooldown. Use **End** on the cooldown screen to finish early.

## Tested setup

One NordicTrack Commercial 2950 with an Android 7.1.2 console (API 25), 1920 × 1080 display, board 406233 and firmware 83.194. The controller identifies as ICON Generic HID (USB 213c:0002). We tested stationary handoffs in both directions, the overlay, the five-minute idle screen and the recovery chooser. This is a single-console report. Other hardware and iFit versions may behave differently.

The switcher needs authorized local ADB on the console. If iFit turns off debugging on reboot, switching requires re-enabling it. [Troubleshooting](docs/SWITCHER.md#troubleshooting)

## Attribution

Keran McKenzie created STRIDE. Scott Ainslie adapted it for Android 7, WebView 83 and 1920 × 1080 consoles. The upstream forks contributed custom interval sessions, imperial units, cooldown controls and route improvements. The original project links below identify the contributors and their work.

Session Switcher uses AdbLib for its local Android connection. STRIDE uses Eclipse Paho for MQTT and Leaflet for route maps. The local WebView compatibility work used esbuild, core-js and Acorn. See [third-party credits and licenses](NOTICE).

This fork builds on [Scott-Ain/strideApp v0.8.2](https://github.com/Scott-Ain/strideApp/tree/v0.8.2), with upstream contributions from [keranm](https://github.com/keranm/strideApp), [1h8fulkat](https://github.com/1h8fulkat/strideApp) and [gregaiello](https://github.com/gregaiello/strideApp). See [upstream changes](changes.md), [licensing and notices](NOTICE) and [the upstream README](https://github.com/Scott-Ain/strideApp/blob/v0.8.2/README.md).

![STRIDE Original at 1920 × 1080 with Pause and Cool Down / End in the header](docs/screenshots/oval-original.png)

[See all five layouts on the Commercial 2950](docs/GALLERY.md). The previews use STRIDE’s demo data at the console’s native resolution.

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

Use the [two-app installation guide](docs/SWITCHER.md). The upstream replacement procedure disables iFit and changes Home. Avoid the replacement scripts, including `tools/unchain.sh`, for this setup.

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
- **Coaching and recording are per person, not per console.** Guests get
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
