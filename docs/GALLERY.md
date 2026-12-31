# STRIDE on the NordicTrack Commercial 2950

These 1920 × 1080 previews use sample profiles and workout data. The five track views and History show STRIDE 0.8.2-manual.3-paused-sleep. Earlier previews below illustrate the guided and settings screens.

## The five interfaces

Choose a layout in **Settings → Interface**. Original uses the full 1920 × 1080 panel. Ember, Cluster, Daylight and Pacer scale their 1280 × 800 layouts to fit the display.

### Original
The oval shows the lap count in the middle. Workout totals are at the top. The bottom row includes **Watch**, **Pause**, **Cool Down / End**, incline and speed controls. A lap is a quarter mile in imperial units or 400 meters in metric units.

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

## Workout history

Select **History** on the profile screen to see the chosen person's totals and individual workouts. The names and figures in this preview are examples.

![Sample history with two profiles and six workouts](screenshots/workout-history.png)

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

## Sleep

The display goes dark after the configured idle period on Welcome and Summary, or after one hour on Pause. Tap once to wake the display.
