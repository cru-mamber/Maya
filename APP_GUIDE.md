# Shreya Android app

Shreya is a lightweight, command-based voice assistant with a baby-pink UI and
an animated illustrated avatar. It uses Android speech recognition and
text-to-speech, and does not bundle a generative AI model.

## Voice behavior

- While the app is open, it listens for “Hey Maya”; after the wake phrase it
  accepts one command. The microphone button pauses or resumes listening.
- English and Hindi select `en-IN` and `hi-IN` recognition respectively.
  Hinglish uses Hindi recognition with English/Hindi command matching.
- Android recognition services and downloaded language packs vary by device.
  Shreya prefers on-device recognition and requests offline recognition, but
  cannot guarantee every device has an offline recognizer or voice installed.
- It is not a background hotword service. Android does not allow this app to
  promise a reliable “Hey Maya” wake-up after the app has been closed.

## Commands

Built-in examples: “open settings”, “open camera”, “what time is it?”, “help”,
and “call Mom”. App launching uses apps available from the Android launcher.
Contact calls open the system dialer; the user reviews and confirms the call.

The file picker imports a local JSON alias file. Example:

```json
{
  "triggers": {
    "open settings": "settings",
    "call mom": "call:Mom",
    "launch photos": "app:Photos"
  }
}
```

Alias destinations are `settings`, `time`, `help`, `call:CONTACT NAME`,
`open:PACKAGE.NAME`, or `app:APP NAME`. Imports are limited to 256 KB and stored
in app preferences on-device.

## Build a debug APK

Use JDK 17, Android Gradle Plugin 8.7.3, Gradle 8.9 or newer, and Android SDK
Platform 35. From the repository root, run:

```sh
gradle assembleDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`.
