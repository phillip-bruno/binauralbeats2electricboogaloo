# Binaural Meditation

Binaural Meditation is a real-time binaural beat generator for Android 15 and later.
It uses Kotlin, Jetpack Compose and Material 3 Expressive, with a pure-black AMOLED theme.

The app makes all audio live. [`SynthCore.kt`](app/src/main/java/com/wolfcola/binaural/audio/SynthCore.kt)
writes the samples to an `AudioTrack` on a deep buffer, which uses less power.
The app does not pre-render, download or save audio. Presets contain only frequencies and gains.

> [!WARNING]
> This app is not a medical device. Do not use the app while you drive.
> If you have epilepsy or a heart condition, speak to a doctor before you use the app.

## Contents

- [Features](#features)
- [Requirements](#requirements)
- [Set up the build environment](#set-up-the-build-environment)
- [Build the app](#build-the-app)
- [Install the app on a device](#install-the-app-on-a-device)
- [Test the app](#test-the-app)
- [Make the Play listing images](#make-the-play-listing-images)
- [Continuous integration](#continuous-integration)
- [Release to Google Play](#release-to-google-play)
- [Troubleshooting](#troubleshooting)
- [Device checks](#device-checks)

## Features

- Two frequency modes (Settings → Frequency mode): Carrier + Beat, or separate Left and Right frequencies.
- 15 built-in presets. The default preset is **Healing** (528 Hz carrier, 7.83 Hz beat).
- User presets. You can save, rename and delete them.
- A launch preset that you can change: tap ★ in Presets, or use Settings → Launch with.
- A sleep timer with a perceptual fade-out. The timer counts only the time that the app plays.
  The timer uses no alarms or wakelocks.
- Background playback through Media3: a notification, lock screen controls and Bluetooth buttons.
  Playback pauses when you disconnect the headphones.
- The **When other audio plays** setting:
  - **Keep** (default): the beats continue under the other audio, for example an audiobook or music.
  - **Lower**: the beats become quieter while the other audio plays.
  - **Pause**: the app acts like a normal music player. The beats pause when another app plays audio.

  In all three modes, the beats stop during phone calls and VoIP calls. The beats start again after the call.
- Other settings: the − / + step, decimal places, slider ranges, keep the beat when one ear changes,
  link the left and right gain, haptic feedback, pure black, wallpaper colors, accent color,
  the wave visualizer and large readouts.

## Requirements

| Item | Version | Where the project sets it |
| --- | --- | --- |
| JDK | 21 | `jvmToolchain(21)` in [`app/build.gradle.kts`](app/build.gradle.kts) |
| Android SDK platform | API level 37.1 (`compileSdk`) | [`app/build.gradle.kts`](app/build.gradle.kts) |
| Gradle | 9.9.2 (the wrapper downloads it) | [`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties) |
| Device or emulator | Android 15 (API level 35) or later | `minSdk = 35` in [`app/build.gradle.kts`](app/build.gradle.kts) |

## Set up the build environment

### Any machine

1. Install JDK 21. Set `JAVA_HOME` to the JDK folder.
2. Install the Android SDK with the platform for API level 37.1.
3. Tell Gradle where the SDK is. Do one of these steps:
   - Set the `ANDROID_HOME` environment variable to the SDK folder.
   - Create a `local.properties` file in the repository root. Put this line in the file:
     ```properties
     sdk.dir=/path/to/android-sdk
     ```
     Git ignores this file.

You do not need to install Gradle. The `./gradlew` script downloads the correct version.

### This machine (aarch64, WSL2)

The JDK and the Android SDK are in `/home/ubuntu/android-build-env/`.
In each new shell, run this command before you run Gradle:

```bash
source /home/ubuntu/android-build-env/envsetup.sh
```

The script sets `JAVA_HOME`, `ANDROID_HOME` and `ANDROID_SDK_ROOT`. It also adds `adb` to `PATH`.

> [!NOTE]
> Google does not supply an `aapt2` binary for linux/aarch64.
> The file `~/.gradle/gradle.properties` sets `android.aapt2FromMavenOverride` to a wrapper script.
> This script runs the x86_64 `aapt2` through qemu. Do not remove this line, or the build fails.

## Build the app

Run all commands from the repository root.

```bash
./gradlew :app:assembleDebug     # debug APK → app/build/outputs/apk/debug/
./gradlew :app:assembleRelease   # R8-minified release APK → app/build/outputs/apk/release/
./gradlew :app:bundleRelease     # signed AAB for Play → app/build/outputs/bundle/release/
```

- `assembleRelease` signs the APK with the upload key. If there is no upload key, it signs the APK
  with the debug key. You can install this APK for local tests.
- `bundleRelease` needs the upload key. If there is no upload key, the build stops with an error.
  Thus the build can never make a debug-signed AAB.
  To add the upload key, see [Set up the upload key on your machine](#set-up-the-upload-key-on-your-machine).
- To build a different version, add `-PappVersionName=1.2.3` to the command.

## Install the app on a device

1. Connect a device with Android 15 or later, or start an emulator.
   On a real device, turn on USB debugging.
2. Make sure that the device shows in the list:
   ```bash
   adb devices
   ```
3. Build and install the debug APK:
   ```bash
   ./gradlew :app:installDebug
   ```

## Test the app

All tests run on the JVM. They do not need a device or an emulator.
Robolectric supplies the Android framework (SDK 36, set in
[`robolectric.properties`](app/src/test/resources/robolectric.properties)).

### Run the same checks as CI

Before you push, run the checks that CI runs. If one of these checks fails, CI also fails.

```bash
./gradlew assembleDebug test verifyRoborazziDebug lintDebug
```

### Test types

All test code is in `app/src/test/java/com/wolfcola/binaural/`.

| Type | Folder | What the tests check |
| --- | --- | --- |
| Unit tests | `audio/`, `data/`, `playback/` | The synthesizer, the gain curve, the presets, the settings serializer and the "When other audio plays" rules. |
| Behavior tests | `ui/` | Each screen, sheet and dialog, with fake callbacks. Full flows through `AppContent` with a fake `AppActions`: presets, save, rename, delete, sleep timer, settings and back. |
| Screenshot tests | `ui/snapshots/` | Roborazzi compares the real UI with the golden PNGs in [`app/src/test/screenshots/`](app/src/test/screenshots/). |

### Run the tests

```bash
./gradlew test                    # all unit, behavior and screenshot tests
./gradlew :app:testDebugUnitTest --tests 'com.wolfcola.binaural.ui.MainScreenTest'   # one test class
```

The test report is in `app/build/reports/tests/testDebugUnitTest/index.html`.

### Screenshot tests

A plain `test` run does not compare the screenshots with the goldens. Use these commands:

```bash
./gradlew :app:verifyRoborazziDebug    # compare with the goldens (CI runs this)
./gradlew :app:compareRoborazziDebug   # write diff images to app/build/outputs/roborazzi/
./gradlew :app:recordRoborazziDebug    # record the goldens again
```

When you change the UI on purpose, do these steps:

1. Record the goldens again:
   ```bash
   ./gradlew :app:recordRoborazziDebug
   ```
2. Look at the new PNGs in `app/src/test/screenshots/`. Make sure that each change is correct.
3. Commit the new PNGs in the same commit as the UI change.

If CI fails on a screenshot, download the `test-results` artifact of the CI run.
The artifact contains the diff images:

```bash
gh run download <run-id> --name test-results
```

### Lint

```bash
./gradlew :app:lintDebug
```

The HTML report is in `app/build/reports/lint-results-debug.html`.

## Make the Play listing images

This command makes the store images from the real UI:

```bash
./gradlew :app:testDebugUnitTest -Pscreenshots
```

The command writes these images to `app/build/play-listing/`:

- the 512 × 512 icon
- the 1024 × 500 feature graphic
- the 1080 × 1920 phone screenshots with captions
- the same screenshots without captions

Robolectric draws the images on the JVM. These tests are slow, and they download an Android runtime.
Thus a normal `test` run skips them.

## Continuous integration

The workflow is [`.github/workflows/android.yml`](.github/workflows/android.yml).

| Event | What CI does |
| --- | --- |
| Push to `main`, or pull request to `main` | Builds the debug APK. Runs `test`, `verifyRoborazziDebug` and `lintDebug`. Uploads the `test-results` and `debug-apk` artifacts. |
| Push of a `v*` tag | Does all of the steps above. Then makes the release. See [Make a release](#make-a-release). |

For a tag, CI does these release steps:

1. It builds a signed release APK and a signed AAB.
2. It makes sure that the AAB is not signed with the debug key.
3. It attaches the AAB, the APK and `mapping.txt` to a GitHub Release.

The AAB also contains the R8 mapping. Thus Play deobfuscates crash reports automatically.

## Release to Google Play

### How signing works

The app uses **Play App Signing**. Google keeps the app signing key.
You sign each upload with the **upload key**:

- File: `~/keystores/binaural-upload.jks`
- Alias: `upload`

Keep a backup of the `.jks` file and its password in a password manager.
If you lose the upload key, reset it in Play Console → Setup → App signing.
Do the same if another person gets a copy of the key.

The build reads the signing values from these sources, in this order:

1. The environment variables `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.
   CI uses these variables.
2. The `keystore.properties` file in the repository root. This file is for local builds only.
   Git ignores it.

### Set up the upload key on your machine

Create a `keystore.properties` file in the repository root:

```properties
storeFile=/home/ubuntu/keystores/binaural-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```

### Set up the GitHub secrets (one time)

CI needs four repository secrets to sign the release.

> [!CAUTION]
> The first command reads `keystore.properties` as shell code. It works only if the values have
> no spaces and no shell special characters, for example `$`, `` ` `` or `"`.
> If a value has these characters, set each secret by hand: run `gh secret set <NAME>` and type the value.

Run these commands from the repository root:

```bash
source <(grep -v '^#' keystore.properties | sed 's/^/KP_/')
base64 -w0 "$KP_storeFile" | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD --body "$KP_storePassword"
gh secret set KEY_ALIAS --body "$KP_keyAlias"
gh secret set KEY_PASSWORD --body "$KP_keyPassword"
```

### Version numbers

- `appVersionName` in [`gradle.properties`](gradle.properties) sets the version for local builds.
  The format is `MAJOR.MINOR.PATCH`. `MINOR` and `PATCH` must be less than 1000.
- For a release, CI uses the version from the tag: `v1.2.3` becomes `1.2.3`.
  The tag must have the format `vMAJOR.MINOR.PATCH`. If it does not, the release build fails.
- The build calculates `versionCode` as `MAJOR × 1,000,000 + MINOR × 1,000 + PATCH`.
  For example, `1.2.3` becomes `1002003`.
- Each upload to Play must have a new, higher version.

### Make a release

1. Make sure that you committed and pushed all your changes:
   ```bash
   git status
   git push origin main
   ```
   `git status` must show "nothing to commit, working tree clean".
2. Choose the new version number. It must be higher than the last release.
   For example, use `1.0.0` for the first release, `1.0.1` for a fix and `1.1.0` for new features.
   To see the existing tags, run this command:
   ```bash
   git tag --list 'v*'
   ```
3. Optional: set `appVersionName` in `gradle.properties` to the same number. Then commit and push the change.
   CI takes the version from the tag, so this step changes only local builds.
4. Create an annotated tag on the latest commit. Put a `v` before the number:
   ```bash
   git tag -a v1.0.0 -m "Release 1.0.0"
   ```
5. Push the tag to GitHub. This starts the release build:
   ```bash
   git push origin v1.0.0
   ```
6. Watch the build:
   ```bash
   gh run watch
   ```
   You can also open the **Actions** tab of the repository on GitHub.
7. When the build passes, download the AAB:
   ```bash
   gh release download v1.0.0 --pattern '*.aab'
   ```
   You can also open **Releases** on GitHub and download `app-release.aab`.
8. In Play Console, go to **Test and release → Testing → Internal testing → Create new release**.
   Upload `app-release.aab` and add the release notes. Then select **Review release → Start rollout**.

### If the release build fails

> [!CAUTION]
> Move a tag only if Play does not have that version yet.
> After Play accepts a version, use a new version number for the next upload.

1. Fix the problem. Push the fix to `main`.
2. Move the tag to the new commit, and push the tag again:
   ```bash
   git tag -d v1.0.0
   git push origin :refs/tags/v1.0.0
   git tag -a v1.0.0 -m "Release 1.0.0"
   git push origin v1.0.0
   ```

### Play Console checklist (first release)

- Create the app. Then upload the first AAB manually to Internal testing.
- The package name is `com.wolfcola.binaural`. You cannot change a package name after the first upload.
- Complete the **App content** pages:
  - Privacy policy URL. The app collects no data, but Play still requires a URL.
  - Data safety: no data collected or shared.
  - Health apps declaration: wellness or relaxation, with no medical claims.
  - Foreground service declaration: `mediaPlayback`, for audio that the user starts and that continues
    in the background. Include a short video of the notification.
  - Content rating, target audience and ads (none).
- A new personal developer account must run a closed test with a minimum of 12 testers for 14 days.
  After this test, you can apply for production access.

## Troubleshooting

| Error | Cause | Fix |
| --- | --- | --- |
| `No upload key configured.` | `bundleRelease` cannot find the upload key. | Create `keystore.properties`, or set the `KEYSTORE_*` and `KEY_*` environment variables. See [How signing works](#how-signing-works). |
| `appVersionName must be MAJOR.MINOR.PATCH` | The version in `gradle.properties` or in `-PappVersionName` has the wrong format. | Use three numbers, for example `1.2.3`. |
| `The tag must have the format v1.2.3.` (CI) | The tag name has the wrong format. | Delete the tag. Then push a tag such as `v1.2.3`. |
| `The KEYSTORE_BASE64 secret is not set.` (CI) | The repository secrets are missing. | See [Set up the GitHub secrets](#set-up-the-github-secrets-one-time). |
| `The AAB is debug-signed.` (CI) | CI did not use the upload key. | Make sure that all four secrets are set and correct. |
| A screenshot test fails | The UI is different from the golden PNG. | See [Screenshot tests](#screenshot-tests). |

## Device checks

Install the app on a device and start playback. Then run these commands.

Make sure that the app's track is on the deep-buffer output, and that the underrun count is 0:

```bash
adb shell dumpsys media.audio_flinger | grep -iE "deep|underrun"
```

Show the battery use of the app since the last full charge:

```bash
adb shell dumpsys batterystats --charged com.wolfcola.binaural
```
