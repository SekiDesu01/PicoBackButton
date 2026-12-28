# PICO Back Button

Adds an Android **Back** button to the bar under 2D app windows on PICO headsets, next to Close, Minimize and Maximize.

## Requirements

- Root with an LSPosed-compatible framework (tested with [Vector](https://github.com/JingMatrix/Vector) v2.2)
- Tested only on PICO 4, PICO OS 5.13.7

## Install

1. Build the APK (below) and install it: `adb install -r build/PicoBackButton.apk`
2. In your framework's manager, enable **PICO Back Button** with the scope `com.picovr.systemext`.
3. Reboot, then open a 2D app.

To remove it, disable the module (or uninstall the app) and reboot.

## Build

Needs the Android SDK (build-tools 35.0.0 and any platform) and a JDK. On Windows, from Git Bash:

```sh
sh build.sh
```

Set `ANDROID_HOME` and `JAVA_HOME` if they are not in the default places. The APK is signed with a local debug key, so a build from another PC needs the old one uninstalled first.

## How it works

The window bar is an ordinary Android layout (`CaptionBar` in PICO's SystemExt app). The module hooks its constructor and adds a fourth button. Pressing it:

1. Focuses the window's app, because Android drops keys for a display with no focused window.
2. Sends `KEYCODE_BACK` to that window's display, marked the way PICO's shell marks its own keys. Unmarked Back keys are redirected to the VR compositor and never reach the app.
3. Returns focus to where it was.

It relies on PICO's internal class and field names, so a system update can break it. No PICO files are modified or included.

## Licence

Copyright (c) 2026 SekiDesu01. [AGPL-3.0](LICENSE).
