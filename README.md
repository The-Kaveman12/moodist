<div align="center">
  <img src="/assets/banner.png" alt="Moodist Logo Banner" />
  <h2>Moodist for Android 🌲</h2>
  <p>Ambient sounds for focus and calm, as a native Android app.</p>
  <a href="https://github.com/The-Kaveman12/moodist/releases"><strong>Download the APK</strong></a> | <a href="https://github.com/The-Kaveman12/moodist/tree/android-native/android">Android source</a> | <a href="https://github.com/remvze/moodist">Original project</a>
</div>

---

This is an unofficial fork of [Moodist](https://github.com/remvze/moodist) by [remvze](https://github.com/remvze). It adds a native Android port, written in Kotlin with Jetpack Compose. There is no web view: the app has its own audio engine and packages every sound, so it works offline except for the radio and links.

The original web app is still in this repository, and you can use it at [moodist.mvze.net](https://moodist.mvze.net).

> [!NOTE]
> The Android app is an early preview. It has been tested on emulators, but not yet on a physical phone.

## Android App

### Features

- 84 ambient sounds that you can layer, each with its own volume.
- Background playback with media controls in the notification.
- Saved mixes, and sharing through the same links as the web app.
- Binaural beats, isochronic tones and internet radio.
- Sleep timer, countdown, Pomodoro and Flowmodoro. The timers ring even when the app is closed.
- Notepad, todo checklist and breathing exercise.
- Light and dark themes.

### Install

You need Android 8.0 or later and about 60 MB of space.

1. Download an APK from [Releases](https://github.com/The-Kaveman12/moodist/releases). `arm64-v8a` suits almost every current phone, and `universal` works on all of them.
2. Open it, and allow installs from your browser if Android asks.

Newer versions install over the old one and keep your mixes and notes. The exceptions are previews 1 to 3, which were signed with temporary keys: uninstall those first, which deletes your saved mixes and notes.

### Battery Use

All sounds are mixed into a single audio track, and with the screen off the app works in short bursts so that the processor can rest in between. With five sounds playing and the screen off, this cut CPU use from 10.3% to 1.65% on an Android 14 emulator. Battery drain on a real phone hasn't been measured.

### Build

```bash
git clone -b android-native https://github.com/The-Kaveman12/moodist.git
cd moodist/android
./gradlew assembleRelease
```

The [Android README](https://github.com/The-Kaveman12/moodist/blob/android-native/android/README.md) covers signing, code structure and the differences from the web app.

## Web App

The rest of this page is about the original web app.

### Self-Hosting

#### 1. Run with Docker

```bash
docker run -d \
  --name moodist \
  -p 8080:8080 \
  ghcr.io/remvze/moodist:latest
```

Then open:

```
http://localhost:8080
```

#### 2. Run with Docker Compose

A `docker-compose.yml` is included at the project root.

Run:

```bash
docker compose up -d
```

Then open:

```
http://localhost:8080
```

## Contributing

For the web app, see [CONTRIBUTING.md](CONTRIBUTING.md) and the [original project](https://github.com/remvze/moodist).

## Support Moodist

Moodist is made by remvze. To support it, star the [original project](https://github.com/remvze/moodist) or [buy remvze a coffee](https://buymeacoffee.com/remvze).

## License

This project is licensed under the **MIT License** - see the [LICENSE](LICENSE) file for details.

### Third-Party Assets

Some sounds used in this project are sourced from third-party providers and **are subject to different licenses**:

- Sounds licensed under the **Pixabay Content License**: [Pixabay Content License](https://pixabay.com/service/license-summary/)
- Sounds licensed under **CC0**: [Creative Commons Zero License](https://creativecommons.org/publicdomain/zero/1.0/)
