<div align="center">
  <a href="https://github.com/java-lucas/routine"><img src="docs/icon.png" width="110" alt="Routine" /></a>
  <h1>
    <a href="https://github.com/java-lucas/routine">Routine</a>
  </h1>
  <p>Your week, your Stundenplan and an alarm that actually rings. One black app.</p>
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

<p align="center"><img src="docs/screens.png" alt="Today, Week, Calendar, Timetable and Alarms" width="900" /></p>

## The flex

- **Pure black**: #000 everywhere, white buttons, thin lines. No glow, no gradients
- **Today**: next alarm, what's on now, what's next, homework due, exam countdowns
- **Week**: plan recurring blocks, copy a day to another, see the whole week at once
- **Calendar**: month, week and day views, repeating events, `.ics` import and export
- **Stundenplan**: periods, subjects, rooms, teachers, A/B weeks, holidays, homework, exams and grades
- **English and Deutsch**: switch inside the app, both written by hand

## The alarm

<p align="center"><img src="docs/alarm.png" alt="German Today screen, alarm over the lock screen, math challenge" width="720" /></p>

- Uses Android's real alarm-clock API, so it rings through Do Not Disturb and bedtime mode
- Plays on the alarm stream with a foreground service and shows over the lock screen
- Repeat days, one-off dates, skip next, skip on holidays
- Own ringtone, fade in, vibration, snooze length and limit
- Math or shake challenge so you can't stop it half asleep
- Comes back after a reboot or a time change

## Everything else

- **To-dos** with priorities and due dates
- **Habits** with streaks
- **Focus** timer (pomodoro), stopwatch with laps, timers
- **Sleep** log, goal and bedtime reminder
- **Stats** and **search** across everything
- **Widgets**: next alarm and today
- **Backup**: one JSON file, restore anytime

## What it isn't

- Not a cloud thing. No account, no internet permission, nothing leaves your phone
- Not a way around parental controls. Family Link and Screen Time limits stay in charge
- Not on iOS

## Download

Grab `Routine.apk` from the [latest release](https://github.com/java-lucas/routine/releases/latest), open it on your phone and allow installing from that source.

After the first start open **Settings** and tap **Fix** on every alarm check. Some phones close background apps hard, and that's how alarms get late.

## Building from source

Needs JDK 21 and the Android SDK (platform 37.2).

```powershell
.\gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`.

## Project structure

```
app/src/main/java/com/cuda/routine/
├── App.kt            channels, first-start setup
├── data/             Room entities, DAOs, prefs, backup, ics
├── alarm/            scheduler, receiver, ring service, ring screen
├── reminder/         event, lesson, homework and bedtime reminders
├── widget/           home screen widgets
└── ui/               Compose theme, components and every screen
```
