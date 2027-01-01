# Raizo™cursor 3.0

A floating touchpad that moves a pointer on your Android screen (Android 8+).

## Pad
- Dot-matrix clock, live Muscat temperature (open-meteo.com), terracotta dot, Raizo™cursor label.
- Drag: move. Tap: click. Hold: long press. Right strip: scroll. Top bar: move pad.
- ••• above the pad opens upward: ✕ on top, then up to 5 actions. Choose them and the side in the app.
- Arrow turns into a pointing hand over buttons.

## Files (app/src/main/java/com/raizo/cursor)
- MainActivity.kt, LoadingScreen.kt: setup screens
- overlay/: pad design, widgets, windows
- accessibility/: click, scroll, hover detection
- shizuku/: optional, not needed by the cursor

## Build
Open the repository root in Android Studio, or use Gradle 8.7 and JDK 17:

```sh
gradle :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
Every push also builds the app in GitHub Actions and uploads `RaizoCursor-debug`
as a downloadable workflow artifact.

## Phone setup
Uninstall the old "Edge" app. Install, enable accessibility (allow restricted settings if asked), Start cursor.

## Privacy
Internet is used only to read the Muscat temperature.
