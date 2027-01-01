# Raizo™cursor 3.1

A floating touchpad that moves a pointer on your Android screen (Android 8+).

## Pad
- Dot-matrix clock, live Muscat temperature (open-meteo.com), terracotta dot, Raizo™cursor label.
- Drag anywhere on the pad to move the pointer. Tap to click; hold to long-press.
- Drag the right strip to scroll. Drag the top grip to move the pad.
- Tap ••• above the pad for up to 5 selected actions. The Pad action tucks the controls into an edge handle; tap it to show them again.
- Arrow turns into a pointing hand over buttons.

## Files (app/src/main/java/com/raizo/cursor)
- MainActivity.kt, LoadingScreen.kt: setup screens
- overlay/: pad design, widgets, windows
- accessibility/: click, scroll, hover detection
- shizuku/: optional, not needed by the cursor

## Build
The Android project is at the repository root. Push to GitHub or run the **Build APK** workflow manually, then download the `RaizoCursor-debug` artifact from the workflow run.
No Gradle wrapper included (command line: Gradle 8.7, JDK 17, `gradle :app:assembleDebug`).

## Phone setup
Install the APK, enable the accessibility service (allow restricted settings if asked), and tap **Start touch controls**.

## Privacy
Internet is used only to read the Muscat temperature.
