<div align="center">
  <a href="https://github.com/java-lucas/routine"><img src="docs/icon.png" width="110" alt="Takt" /></a>
  <h1>
    <a href="https://github.com/java-lucas/routine">Takt</a>
  </h1>
  <p>Your week, your Stundenplan, your steps and an alarm that actually rings. One black app with a red dot.</p>
  <p>
    <a href="https://github.com/java-lucas/routine"><img alt="Stars" src="https://img.shields.io/github/stars/java-lucas/routine?style=social"></a>
    <a href="https://github.com/java-lucas/routine/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/java-lucas/routine?color=1f1f1f&label=release"></a>
    <a href="https://github.com/java-lucas/routine/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/java-lucas/routine/total?color=1f1f1f"></a>
    <img alt="Platform" src="https://img.shields.io/badge/platform-android%208%2B-1f1f1f?logo=android">
    <img alt="Core" src="https://img.shields.io/badge/core-kotlin-1f1f1f?logo=kotlin">
    <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/license-MIT-1f1f1f"></a>
  </p>
</div>

<br />

<p align="center"><img src="docs/screens.png" alt="Today, Week, Stundenplan, Steps and Screen time" width="900" /></p>

## The flex

- **Nothing look**: OLED black, dot-matrix numbers, mono labels, one red dot. No glow, no gradients
- **Today**: a dot clock, your Takt score for the day, what's on now, what's next, homework and exams
- **Week**: recurring blocks with icons, blocks with no set time, blocks you have to be somewhere for
- **Calendar**: month, week and day views, repeating events, `.ics` import and export
- **Stundenplan**: periods, subjects, rooms, teachers, A/B weeks, holidays, homework, exams and grades
- **English and Deutsch**: switch inside the app, both written by hand

## The alarm

<p align="center"><img src="docs/alarm.png" alt="Alarm with dot sunrise, morning briefing, place map, blocker" width="900" /></p>

- Uses Android's real alarm-clock API, so it rings through Do Not Disturb and bedtime mode
- A dot sunrise fills the screen while it rings, then a morning briefing shows your day
- Wake check: rings again a few minutes later unless you tap "I'm up"
- Repeat days, one-off dates, skip next, skip on holidays, own ringtone, fade in
- Math or shake challenge so you can't stop it half asleep

## New in 2.0

- **Places**: pick the gym (or anything) on a map, link it to a routine block. Takt ticks it off when you get there and nudges you if you don't
- **No set time**: blocks that just need doing sometime that day, with a tick box
- **Icons** for blocks, events, to-dos and habits
- **Steps** with your own goal, dot ring, km and kcal, 7 day chart
- **Screen time**: today, per app, unlocks, 7 days, your own limits that warn you once
- **Blocker**: a local DNS filter that blocks adult sites in every browser, with a delay before it turns off
- **Sleep from anywhere**: quick settings tile, lock screen card, or auto start at bedtime
- **Lock screen card**: what's on now and your next alarm
- **Widgets for every feature**: next alarm, steps ring, routine, calendar, timetable, homework, exams, grades, to-dos, habits, focus, timers, sleep (with a Going to sleep button), water (+1 button), screen time, blocker and Takt score, for the home screen and lock screen
- **A colour per feature**: every screen, tile and widget of a feature wears its own hue, with a dotted halftone corner; red stays reserved for "now"
- **Day log**: water, mood and one line about the day
- **Shortcuts**: long press the icon for sleep, steps, screen time, alarms
- **Faster**: release build with R8, about 3 MB

## Everything else

- **To-dos** with priorities and due dates, **habits** with streaks
- **Focus** timer, stopwatch with laps, timers
- **Sleep** log, goal and bedtime reminder
- **Stats** and **search** across everything
- **Backup**: one JSON file, restore anytime

## What it isn't

- Not a cloud thing. No account. The internet is only used for map tiles, address search and the DNS filter
- Not a way around parental controls. Family Link and Screen Time limits stay in charge
- Not on iOS

## Download

Grab `Takt.apk` from the [latest release](https://github.com/java-lucas/routine/releases/latest), open it on your phone and allow installing from that source. It installs over Routine 1.0 and keeps your data.

After the first start open **Settings** and tap **Fix** on every alarm check. Some phones close background apps hard, and that's how alarms get late.

## Building from source

Needs JDK 21 and the Android SDK (platform 37.2).

```powershell
.\gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`.

### iOS

There's a native SwiftUI port in [`ios/`](ios/) (iOS 26+). It reads and writes the same backup file as Android, so you can move your data between phones. See [ios/README.md](ios/README.md) for how to build it and what works differently on iOS.

## Project structure

```
app/src/main/java/com/cuda/routine/
├── App.kt            channels, first-start setup
├── data/             Room entities, DAOs, prefs, backup, ics, day score
├── alarm/            scheduler, receiver, ring service, ring screen
├── reminder/         event, lesson, homework, place and bedtime reminders
├── track/            steps, screen time, app limits, places and geofences
├── block/            the DNS blocker (VpnService)
├── extra/            lock screen card, quick tiles, wake check
├── widget/           home and lock screen widgets
└── ui/               theme, dot-matrix type, icons and every screen

ios/
├── Shared/           models, logic, store, AlarmKit, reminders, intents, strings (app + widgets)
├── Takt/             the app: screens, UI kit, steps, places, blocker, screen time
├── TaktWidgets/      widgets, Control Center controls, Live Activities
├── TaktMonitor/      Screen Time limit notifications
└── TaktReport/       Screen Time usage view
```
