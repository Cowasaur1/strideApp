# STRIDE on the NordicTrack Commercial 2950

These 1920 × 1080 previews use the screens from STRIDE 0.8.2-manual.3 and sample workout data. The [idle clock](#idle-clock) is a direct capture from the 2950. The floating Session Switcher controls appear separately on the console.

## The five interfaces

Choose a layout in **Settings → Interface**. Original uses the full 1920 × 1080 panel. Ember, Cluster, Daylight and Pacer scale their 1280 × 800 layouts to fit the display.

### Original
The 400 m oval shows the lap count in the middle. Pause, workout totals and **COOL DOWN / END** sit in the header. Incline controls are on the left and speed controls are on the right.

![Original](screenshots/oval-original.png)

### Ember
Near-black and amber. Built for 6am.

![Ember](screenshots/oval-ember.png)

### Cluster
Dials and mono figures. An instrument panel.

![Cluster](screenshots/oval-cluster.png)

### Daylight
The light one, for a bright room.

![Daylight](screenshots/oval-daylight.png)

### Pacer
Chunky pills, hard to misread mid-stride.

![Pacer](screenshots/oval-pacer.png)

## A guided walk

The hill profile shows your position and the next segment. STRIDE adjusts incline automatically in this example. The suggested pace is a cue for the walker.

![Original, guided walk](screenshots/ui-original.png)

Pacer shows the same walk as a series of steps.

![Pacer, guided walk](screenshots/ui-pacer.png)

## Settings

### Who walks
Everyone gets their own totals. Coaching and recording are per person, and can
be linked to a Home Assistant `person`.

![Who walks](screenshots/settings-who-walks.png)

### Heart rate
Bluetooth chest straps, using the standard heart rate service — the scan
filters on service UUID, not brand, so most straps work.

![Heart rate](screenshots/settings-heart-rate.png)

### Display
Kilometres or miles, and everything that comes with living with a screen
that's on all day. Units change every screen and everything published; the
board stays metric underneath either way.

![Display](screenshots/settings-display.png)

### About
The console reads the board identification over USB at startup. The preview shows the FitPro board family.

![About](screenshots/settings-about.png)

## Welcome

Nobody is set up out of the box, so it offers a guest walk until you add
people.

![Welcome](screenshots/welcome.png)

## Idle clock

On this 2950, the idle screen hides the floating controls. Tap the clock to wake the display.

![STRIDE idle clock captured on the 2950](screenshots/idle-2950.png)
