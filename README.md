# Open Volume Booster

A simple, free and open-source volume booster for Android. Make quiet videos, podcasts,
calls on speaker and music louder than the system maximum, add bass, and shape the sound
with an equalizer. No ads, no tracking, no internet permission.

<p>
  <img src="docs/screenshots/main.png" width="260" alt="Main screen with the boost dial at +100%">
  &nbsp;
  <img src="docs/screenshots/equalizer.png" width="260" alt="Equalizer with the Rock preset selected">
</p>

## Features

- **Volume boost up to +200%** (up to +30 dB of extra loudness) with one-tap 0 / 50 / 100 / 150 / 200% presets
- **Media volume slider** that stays in sync with your hardware volume keys
- **Bass boost**
- **Equalizer** with Flat, Bass, Rock, Pop, Vocal, Classical and Treble presets, or custom band levels
- **Works in the background**: a small notification shows the boost level and has a *Turn off* button
- Remembers your settings
- Material 3 dark UI built with Jetpack Compose

## Download

Grab the latest APK from the [Releases](../../releases) page and install it on your phone
(you may need to allow installing apps from your browser or file manager).

Requires **Android 8.0 (API 26)** or newer.

## How it works

The app uses the standard Android audio-effect APIs, so it needs no root:

| Effect | Android API |
| --- | --- |
| Volume boost | [`LoudnessEnhancer`](https://developer.android.com/reference/android/media/audiofx/LoudnessEnhancer) |
| Bass boost | [`BassBoost`](https://developer.android.com/reference/android/media/audiofx/BassBoost) |
| Equalizer | [`Equalizer`](https://developer.android.com/reference/android/media/audiofx/Equalizer) |

Effects are attached in two ways:

1. **Globally** to the output mix (audio session 0), which boosts all audio on most devices.
2. **Per app**, to any playback session that a music or video app announces through
   `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION`. This covers devices where the global
   session is restricted. If the app tells you it is *waiting for a music or video app*,
   start playback after turning the booster on.

A foreground service keeps the effects alive while the booster is on.

### Permissions

| Permission | Why |
| --- | --- |
| `MODIFY_AUDIO_SETTINGS` | Create audio effects and change the media volume |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Keep the booster running in the background |
| `POST_NOTIFICATIONS` | Show the status notification (optional; the booster works without it) |

## ⚠️ Safety

Boosting beyond the system maximum can distort sound and **may damage speakers or your
hearing**. Start low and raise the level gradually. You use this app at your own risk.

## Building from source

Requirements: JDK 17+ and the Android SDK (Android Studio installs both).

```bash
git clone https://github.com/Yashvanth1114/open-volume-booster.git
cd open-volume-booster
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
```

Or just open the folder in Android Studio and press **Run**.

### Building a signed release

Release signing reads a `keystore.properties` file in the project root. The file is
gitignored, so no secrets are stored in the repo:

```properties
storeFile=path/to/release.jks   # relative to the project root, or absolute
storePassword=...
keyAlias=...
keyPassword=...
```

Environment variables take priority over the file (this is how CI signs):

| Variable | Value |
| --- | --- |
| `VB_KEYSTORE_FILE` | Path to your `.jks` keystore |
| `VB_KEYSTORE_PASSWORD` | Keystore password |
| `VB_KEY_ALIAS` | Key alias |
| `VB_KEY_PASSWORD` | Key password |

```bash
./gradlew assembleRelease      # APK: app/build/outputs/apk/release/app-release.apk
```

With neither the file nor the variables, the release build is signed with the debug key.
That's fine for testing, but not for publishing.

**Automated releases:** pushing a tag like `v1.0.0` runs the
[release workflow](.github/workflows/release.yml), which builds the APK and attaches it to a
GitHub Release. For a properly signed build, add these repository secrets:
`KEYSTORE_BASE64` (the keystore file, base64-encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and
`KEY_PASSWORD`.

## Project structure

```
app/src/main/java/io/github/yashvanth1114/volumebooster/
├── MainActivity.kt         Entry point; turns the booster on/off
├── BoosterService.kt       Foreground service that owns the audio effects
├── AudioEffectsEngine.kt   Creates and updates LoudnessEnhancer / BassBoost / Equalizer
├── BoostSettings.kt        Settings model and persistence
├── EqualizerPresets.kt     Device equalizer info and preset curves
├── MediaVolume.kt          System media-volume control
└── ui/                     Jetpack Compose screens and theme
```

## Contributing

Issues and pull requests are welcome! Useful contributions include:

- Reports from devices where boosting doesn't work (please include the phone model and Android version)
- Translations (add `app/src/main/res/values-<language>/strings.xml`)
- Bug fixes and small, focused features

Please keep the app simple, ad-free and tracker-free.

## License

[MIT](LICENSE)
