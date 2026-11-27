# solar2d-alarm-window

Makes Solar2D's local notifications (`plugin.notifications.v2`) come on time on Android 13+, **Android only**,
without asking the player for any permission.

Solar2D schedules a notification with an exact alarm only when the app may use exact alarms ("Alarms &
reminders", `SCHEDULE_EXACT_ALARM`, not granted by default on Android 14+). Otherwise it calls the inexact
`AlarmManager.set()`, and Android delivers the notification up to 75% of the delay late: a notification due in
40 minutes comes anywhere between 40 and 70 minutes.

`narrow()` re-arms the same alarms with `AlarmManager.setWindow(endTime, window)`, which needs no permission: the
notification comes at most `window` late (Android 12+ extends a window shorter than 10 minutes to 10 minutes).
The PendingIntent is the one Solar2D builds, so the alarm is replaced, not doubled, and Solar2D's own receiver
still posts the notification; `notifications.cancelNotification()` keeps working. Deep Doze and the app standby
bucket can still hold an alarm back, as they do for `set()`.

## build.settings

```lua
plugins = {
    ["plugin.alarmWindow"] = {
        publisherId = "com.idleveloping",
        supportedPlatforms = {
            android = { url = "https://github.com/Idlevelopment/solar2d-alarm-window/releases/download/v1.0.0/android.tgz" },
        },
    },
},
```

## Lua API

```lua
local ok, alarmWindow = pcall(require, "plugin.alarmWindow") -- absent on iOS / simulator
notifications.scheduleNotification(delay, options)
if ok then
    alarmWindow.narrow(600) -- window in seconds (default 600, min 60); returns how many alarms were re-armed
end
```

It covers every pending notification, so calling it after each batch of `scheduleNotification` calls is enough.
It does nothing on Android 12 and older or when exact alarms are allowed (Solar2D is exact there already).
Errors are logged (`plugin.alarmWindow`) and never raise a Lua error.

Check on a device: `adb shell dumpsys alarm | grep -A3 AlarmManagerBroadcastReceiver` shows `window=+10m0s0ms`
instead of 75% of the delay.

## Build

`bash build.sh` → `dist/android.tgz`. Needs a JDK (javac 17), `android.jar` and Solar2D's `Corona.aar`; paths are
overridable with `JDK_BIN`, `ANDROID_JAR`, `CORONA_AAR`.

CI (`.github/workflows/build.yml`) runs the same script on every push and pull request (Solar2D's classes from
`CoronaCards.aar` of a Solar2D GitHub release) and keeps `android.tgz` as a workflow artifact. To release: push a
tag, e.g. `git tag v1.0.1 && git push origin v1.0.1`; the workflow attaches `android.tgz` to that tag's GitHub
Release (creates it when missing). Then point `build.settings` to `releases/download/v1.0.1/android.tgz`.
