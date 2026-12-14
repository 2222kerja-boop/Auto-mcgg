# MCGG Assistant (Android)

Android app starter for a user-controlled floating panel, MediaProjection screen capture,
template-based hero detection, and AccessibilityService gestures. Screen capture and overlay
services start only after explicit user action. The optional Shizuku status check does not grant
or use privileged access; gestures use Android Accessibility APIs.

## Project layout

```text
.
├── .github/workflows/android-build.yml
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/heroes/README.txt
│       ├── java/com/example/mcggassistant/MainActivity.kt
│       ├── java/com/example/mcggassistant/MainViewModel.kt
│       ├── java/com/example/mcggassistant/accessibility/AutoGestureAccessibilityService.kt
│       ├── java/com/example/mcggassistant/capture/ScreenCaptureManager.kt
│       ├── java/com/example/mcggassistant/capture/ScreenCaptureService.kt
│       ├── java/com/example/mcggassistant/config/AssistantConfig.kt
│       ├── java/com/example/mcggassistant/config/ConfigRepository.kt
│       ├── java/com/example/mcggassistant/overlay/OverlayService.kt
│       ├── java/com/example/mcggassistant/vision/HeroVisionEngine.kt
│       └── res/values/strings.xml, res/xml/accessibility_service_config.xml
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```

Hero templates can be added under `app/src/main/assets/heroes/` as PNG files named
`<hero-name>_<cost>.png`, where cost is 1–5. The matcher scans five equal-width cells from the
lower screen area. Since game layouts vary by device, calibrate the touch coordinates and tune the
shop crop/matcher threshold for the device and game version before enabling automated actions.

## Build from GitHub on a phone

1. Create or open this repository in the GitHub mobile app or a mobile browser and upload/edit
   the project files, preserving their paths.
2. Push the changes to `main`/`master`, or open **Actions → Android build → Run workflow**.
3. Open the completed workflow run, select **Artifacts**, and download `mcgg-assistant-apks`.
   The ZIP contains debug and unsigned release APKs. Install the debug APK for testing; sign a
   release APK with your own signing key before distribution.

The app requires the user to grant overlay, Accessibility, notification (Android 13+), and
MediaProjection permissions as applicable. Accessibility gestures can interact with the current
screen; use the controls only where permitted and keep the overlay visible so automation can be
stopped immediately.
