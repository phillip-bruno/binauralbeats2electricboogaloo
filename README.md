# Binaural

Real-time binaural beat generator for Android 15+ (Kotlin, Jetpack Compose, Material 3 Expressive, pure-black AMOLED).

All audio is synthesized live (`audio/SynthCore.kt` → `AudioTrack`, power-saving deep buffer). Nothing is pre-rendered, downloaded or saved — presets are just frequencies and gains.

## Features
- Carrier + Beat or independent Left / Right controls (Settings → Frequency mode)
- 15 built-in presets (default: **Healing**, 528 Hz + 7.83 Hz), user presets, configurable launch preset (★ in Presets or Settings → Launch with)
- Sleep timer with perceptual fade-out; counts played time only, no alarms/wakelocks
- Background playback via Media3 (notification, lock screen, Bluetooth buttons, audio focus, headphone-unplug pause)
- Adjustable: step size, decimals, slider ranges, lock beat, linked gain, haptics, dynamic color / accent, pure black, visualizer, large readouts

## Build (this machine)
```bash
source /home/ubuntu/android-build-env/envsetup.sh
./gradlew :app:testDebugUnitTest :app:assembleDebug     # app/build/outputs/apk/debug/
./gradlew :app:assembleRelease                           # R8-minified; debug-signed unless KEYSTORE_FILE etc. are set
```
Release signing uses `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (same as CI).

## Device checks
```bash
adb shell dumpsys media.audio_flinger | grep -iE "deep|underrun"   # track on deep-buffer output, 0 underruns
adb shell dumpsys batterystats --charged com.wolfcola.binaural
```

Not a medical device. Don't use while driving; consult a doctor if you have epilepsy or a heart condition.
