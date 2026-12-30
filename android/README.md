# Moodist for Android

A native Android version of Moodist, written in Kotlin with Jetpack Compose. It has no web view and works offline, except for the radio and links.

It needs Android 8.0 or later. `sounds` holds Opus copies (64 kbps) of the web app's MP3s, which cut the APK to about half its size. The few files without a copy come from `../public/sounds` at build time. After adding or changing a sound, run `tools/encode-sounds.sh`.

## Build

Open this folder in Android Studio, or run:

```bash
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk
./gradlew assembleRelease -PsplitAbis   # one APK per processor type, plus a universal one
./gradlew testDebugUnitTest lintDebug
```

You need JDK 17 or later and the Android SDK.

Without a keystore, the release build is signed with your machine's debug key. Android only installs an update that has the same signature as the installed app, so for builds you want to update, set `MOODIST_KEYSTORE`, `MOODIST_KEYSTORE_PASSWORD`, `MOODIST_KEY_ALIAS` and `MOODIST_KEY_PASSWORD`.

Every push to `android-native` is built, tested on Android 8 and 16, and measured by `.github/workflows/android.yml`. The APK is attached to the run.

## Release

Raise `versionCode`, then change `RELEASE_NOTES.md`: its first line is the tag, its second the title, and the rest the notes. Pushing it to `android-native` publishes a pre-release through `.github/workflows/android-release.yml`, signed with the key in the repository secrets `MOODIST_KEYSTORE_BASE64` and `MOODIST_KEYSTORE_PASSWORD` (alias `moodist`). Updates install only if they're signed with that same key, so keep a private backup of it.

## Structure

| Folder | What it does |
| --- | --- |
| `audio` | Decodes, resamples and mixes all sounds into one audio track |
| `playback` | Audio focus, sleep timer, media session and foreground service |
| `radio` | Radio Browser directory and live streams |
| `timers` | Countdown, Pomodoro and Flowmodoro, as system alarms |
| `data` | Sound catalog, selection, saved mixes, notes and settings |
| `ui` | Screens |

## Differences from the web app

- Lofi streams open in YouTube, because playing them inside the app would need a web view.
- Isochronic tones really switch on and off. In the web app the tone never goes silent: only its phase flips.
- The sleep timer also stops tones and radio.
- Timers keep running when the app is closed, and ring through the phone's alarm volume.
- Undoing a cleared mix keeps favorites that were changed since.
- Titles use the phone's serif font instead of Fraunces, and the logo doesn't rotate.

## Things to know

- `USE_EXACT_ALARM` lets timers end on time while the phone sleeps. Google Play allows it only for apps whose main purpose includes alarms or timers, so check that before publishing there.
- Links to `moodist.mvze.net` open in the app only after you allow it in Android's settings (App info > Open by default), because the site doesn't list this app. Sharing a link to Moodist from another app always works.
- `tools/generate-icons.cjs` converts the web app's icons. Run it when you add a sound with a new icon.
- `tools/measure.sh` measures CPU use, wakeups and start-up time on a rooted emulator.
