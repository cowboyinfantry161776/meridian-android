# Meridian for Android

Native Android client for the MERIDIAN open-source desk at [https://dailybriefing-fa.grok.me](https://dailybriefing-fa.grok.me).

The app loads the live briefing (Actions, Theaters, Cyber, All, Down, Civil), keeps watched reports on the phone, caches the last briefing for offline reading, and embeds the live desk map in a **Desk** tab. The **All** tab puts military actions, cyber incidents, and down reports on one feed and plate. **Civil** includes State and County search with bundled US boundary maps. Civil also lists official National Weather Service alerts from GET /api/desktop/nws and outlines those counties on the state and county plates. Sienna is extreme, solid ink is severe, and a dashed line is moderate. These are official alerts, separate from self-reports.

This is a native Kotlin + Jetpack Compose app. It is not a web app.

## Sideload the APK

1. Copy the signed `meridian-android.apk` or `meridian-android-debug.apk` onto the phone, or download it from the build artifacts.
2. On the phone, open the APK. If Android asks, allow installs from that source (Files, Chrome, or Drive).
3. Open **Meridian**. The first launch needs a network connection so it can pull the held file.

To install with `adb`:

```bash
adb install -r meridian-android.apk
```

`minSdk` is 26 (Android 8.0). `targetSdk` is 35.

## Build in Android Studio

1. Install Android Studio Ladybug or newer, with Android SDK 35.
2. **File → Open** and choose this repository.
3. Let Gradle sync. If asked, use JDK 17 or newer.
4. Run the `app` configuration on a device or emulator, or build a debug APK:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

This tree is the hardened `com.meridian.android` line at version **1.0.1** (`versionCode` 2). Release builds enable R8, resource shrinking, HTTPS-only networking, and `allowBackup=false`. Gradle produces unsigned release artifacts so they can be signed locally with the private release keystore. Keep that keystore and its passwords out of git.

```bash
./gradlew assembleRelease
./gradlew bundleRelease
```

The unsigned APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. Align it before signing:

```bash
zipalign -p 4 app/build/outputs/apk/release/app-release-unsigned.apk meridian-android-1.0.1-unsigned.apk
```

The unsigned AAB is written to `app/build/outputs/bundle/release/app-release.aab`. Settings shows the current version and a **Check for Updates** control. The app also checks `<baseUrl>/downloads/android-version.json` on launch.

## Site build

The default Gradle values stay `com.meridian.android`, `versionCode` 4, and `1.0.3`. A site APK that installs over the older website app (`me.grok.meridian`, `versionCode` 3, `1.2.0`) overrides applicationId, version, and the update base URL:

```bash
./gradlew assembleRelease \
  -PmeridianAppId=me.grok.meridian \
  -PmeridianVersionCode=4 \
  -PmeridianVersionName=1.3.0 \
  -PmeridianUpdateBaseUrl=https://dailybriefing-fa.grok.me
```

Gradle writes the unsigned APK to `app/build/outputs/apk/release/app-release-unsigned.apk`. Align it, then sign locally with the original website key. FileProvider and WorkManager authorities follow the overridden applicationId. The Kotlin namespace stays `me.grok.meridian`.

## Settings

The default base URL is `https://dailybriefing-fa.grok.me`. Change it in **Settings** only if you are pointing at another deployment of this same desk.

## What the live desk uses

- Homepage HTML names the current `/assets/desk-*.js` bundle.
- That bundle holds theater notes and the TanStack Start server-function IDs.
- `GET /_serverFn/<id>` returns the live briefing (`actions`, `cyber`, `comms`, held-file `anchor`).
- `POST /_serverFn/<id>` refreshes a stale briefing, records a view, and loads the civil-defense board.

Watched reports stay on the device, matching the desk note that watched reports stay in the browser only.
