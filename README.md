# VoiceMate: AI subtitle reader and English to Hindi translator (Android, Kotlin)

Reads English subtitles from the screen (on-device OCR), speaks them with the phone's best installed voice, and can translate them to everyday Hindi.

## How it works
Screen capture (MediaProjection) -> ML Kit OCR (on-device) -> text cleaning -> repeat/change detection -> optional Hindi translation -> Android TextToSpeech. A draggable floating window shows English and Hindi with pause, replay and stop.

## Build the APK on GitHub (no Android Studio)
1. Push this folder to a GitHub repo (`.github/workflows/build.yml` must be included).
2. Actions -> **Build VoiceMate APK** -> Run workflow. After about 5-10 minutes download the `voicemate-apk` artifact and install `app-debug.apk`.
Or open the folder in Android Studio and run `Build > Build APK`.

## First run
1. Tap **Start reading screen**, allow *Display over other apps*, notifications, then the screen-capture prompt.
2. Open your game. Subtitles in the lower part of the screen are read automatically.
3. **Better voices:** the button in the app opens system TTS settings. Install Google Speech Services voices (some are high quality) and pick one in the app. Hindi voice must also be installed there.
4. **Hindi translation:** needs an Anthropic API key (console.anthropic.com), pasted in the app. Only the cleaned subtitle text is sent, only in Hindi modes. Screenshots never leave the phone. The key is stored in the app's private storage.

## Settings
Reading mode (4 modes), voice, speed, pitch, scan interval, reading delay (waits for typing-style subtitles to finish), scan area.

## Limits (be aware)
- Games or video apps that block screen capture (secure windows) show black frames, so nothing can be read.
- Android 14+ asks for screen-capture permission each time reading starts. This is an OS rule.
- The overlay is part of the capture, so it sits at the top and the default scan area is the lower part. If you scan the full screen, text may be read twice.
- OCR is Latin-only and can misread stylised fonts. Heavy scanning uses battery, so increase the scan interval if the phone heats up.
- Not included yet: SRT/VTT import, favourite words, saved history, cloud neural TTS providers.
