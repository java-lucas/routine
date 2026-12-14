# Takt for iOS

A native SwiftUI port of Takt. Same look, same features where iOS allows them, and the same backup file, so a backup made on Android restores on iOS and back.

> **Not built yet.** This port was written on Windows, where Xcode doesn't run, so it has never been compiled. Expect a round of small compile fixes the first time you build it on a Mac.

## Building

You need a Mac with Xcode 26 and an iPhone on iOS 26 (AlarmKit is new in iOS 26).

```sh
brew install xcodegen
cd ios
xcodegen
open Takt.xcodeproj
```

Then in Xcode:

1. Pick your team under **Signing & Capabilities** for all four targets (or set `DEVELOPMENT_TEAM` in `project.yml` and run `xcodegen` again).
2. If `com.cuda.takt` or `group.com.cuda.takt` is taken on your account, change the bundle ids and `APP_GROUP` in `project.yml`. The group id must be the same on every target.
3. Run the **Takt** scheme on your phone.

Some capabilities need extra steps from Apple:

| Capability | Used for | Note |
| --- | --- | --- |
| App Groups | data shared with widgets and intents | works on a free account |
| AlarmKit | alarms, naps, timers | asks on first start |
| Family Controls | screen time and app limits | needs Apple's approval for App Store / TestFlight builds; works for development builds |
| Network Extension (DNS Settings) | the blocker | needs a paid developer account |
| Time Sensitive Notifications | wake check, challenge, limits | |

If you don't have a paid account, remove the Network Extension entitlement from `project.yml`; everything else still works.

## Layout

```
ios/
├── project.yml        XcodeGen spec: targets, Info.plist keys, entitlements
├── Shared/            compiled into the app and the widgets
│   ├── Models.swift   records in the Android backup format
│   ├── Store.swift    one JSON file in the app group
│   ├── Logic.swift    dates, agenda, score, alarm times (port of Logic.kt)
│   ├── AlarmEngine    AlarmKit scheduling, stop intents, wake check
│   ├── Reminders      notifications, sleep log, sync
│   ├── Intents        sleep / nap / open intents, sleep Live Activity
│   └── Resources/     en + de strings, converted from the Android XML
├── Takt/              the app: screens, UI kit, services
├── TaktWidgets/       widgets, Control Center controls, Live Activities
├── TaktMonitor/       DeviceActivity monitor (limit notifications)
├── TaktReport/        DeviceActivity report (usage view)
└── tools/strings.py   re-run after changing Android strings
```

To refresh the strings after the Android ones change:

```sh
python ios/tools/strings.py
```

## What's different on iOS

| Android | iOS |
| --- | --- |
| AlarmManager + full-screen ring activity | AlarmKit: the system alarm UI on the lock screen and Dynamic Island |
| Math / shake challenge on the ring screen | Stop opens Takt with the challenge; the alarm rings again every minute until it's solved |
| Max snoozes, volume, fade in, vibrate | Not available in AlarmKit; snooze length works |
| Custom ringtone from any file | Import an audio file (`.caf`, `.wav`, `.aiff`, `.m4a`, max 30 s) |
| Quick Settings tiles | Control Center controls (Sleep, Nap 20) |
| Lock-screen card with a sleep button | "Now" and "Sleep" lock-screen widgets (tap Sleep to start or end the night), plus a sleep Live Activity |
| A widget for every feature | Same set as Android (routine, calendar, timetable, homework, exams, grades, to-dos, habits, focus, timers, water with a +1 button, blocker, Takt score) for the home and lock screen. Screen time has no widget: iOS doesn't let widgets read it |
| Step sensor | Core Motion pedometer (7 days of history) |
| Geofences + OpenStreetMap | Core Location `CLMonitor` + Apple Maps |
| Usage stats per app | Screen Time: usage view and limits on apps you pick; the total doesn't count in the Takt score |
| Local VPN DNS filter | Encrypted DNS (Cloudflare family). Pick it once in Settings > General > VPN & Device Management > DNS |
| Auto-sleep at bedtime | The night is logged from bedtime when the morning alarm is stopped |

Screen Time limits are kept on the phone only and are not part of the backup file.
