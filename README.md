# Binaural Meditation

A real-time binaural beat generator for Android 15+ (Kotlin, Jetpack Compose, Material 3 Expressive, pure-black AMOLED).

The app synthesizes all audio live (`audio/SynthCore.kt` → `AudioTrack`, with a power-saving deep buffer). The app does not pre-render, download or save audio. Presets contain only frequencies and gains.

## Features
- Carrier + Beat controls, or independent Left / Right controls (Settings → Frequency mode)
- 15 built-in presets (default: **Healing**, 528 Hz + 7.83 Hz), user presets, and a launch preset that you can change (★ in Presets or Settings → Launch with)
- Sleep timer with a perceptual fade-out. The timer counts only played time and uses no alarms or wakelocks.
- Background playback through Media3: notification, lock screen, Bluetooth buttons, and pause when you disconnect the headphones
- "When other audio plays" setting: **Keep** (default; the beats play under an audiobook or music), **Lower** (the beats become quieter while other audio plays) or **Pause**. In every mode the beats stop during phone and VoIP calls, then continue
- Settings for step size, decimals, slider ranges, lock beat, linked gain, haptics, dynamic color / accent, pure black, visualizer and large readouts

## Build (this machine)
```bash
source /home/ubuntu/android-build-env/envsetup.sh
./gradlew :app:testDebugUnitTest :app:assembleDebug     # app/build/outputs/apk/debug/
./gradlew :app:bundleRelease                             # signed AAB for Play → app/build/outputs/bundle/release/
./gradlew :app:assembleRelease                           # R8-minified APK (debug-signed if no upload key)
```

## Release to Google Play
The app uses **Play App Signing**. Google keeps the app signing key. We sign uploads with an
**upload key** (`~/keystores/binaural-upload.jks`, alias `upload`). If you lose the upload key, or if
someone else gets a copy of it, you can reset it in Play Console → Setup → App signing. Keep a backup of the
`.jks` file and its password in a password manager.

**Signing config.** The build reads the signing values in this order:
1. The environment variables `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` (CI uses these).
2. The `keystore.properties` file in the repo root (git-ignored, local only):
   ```properties
   storeFile=/home/ubuntu/keystores/binaural-upload.jks
   storePassword=…
   keyAlias=upload
   keyPassword=…
   ```

If there is no upload key, `bundleRelease` fails on purpose. Thus the build can never make a debug-signed AAB.

**Versioning.** `appVersionName` in `gradle.properties` sets the version. CI replaces this value with
the version from the tag (`v1.2.3` → `1.2.3`). The build calculates `versionCode` as
`MAJOR*1_000_000 + MINOR*1_000 + PATCH`, so `1.2.3` becomes `1002003`. Each Play upload needs a new version.

**CI release.** Push a tag such as `v1.0.0`. The workflow then builds a signed AAB and a signed APK.
It makes sure that the AAB is not debug-signed. Then it attaches the AAB, the APK and `mapping.txt`
to a GitHub Release. The AAB also contains the R8 mapping, so Play deobfuscates crashes automatically.
Do this one-time setup of the repository secrets:
```bash
source <(grep -v '^#' keystore.properties | sed 's/^/KP_/')
base64 -w0 "$KP_storeFile" | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD --body "$KP_storePassword"
gh secret set KEY_ALIAS --body "$KP_keyAlias"
gh secret set KEY_PASSWORD --body "$KP_keyPassword"
```

**Step by step: tag a release and build it on GitHub.**
1. Make sure that you committed and pushed all your changes:
   ```bash
   git status
   git push origin main
   ```
   `git status` must show "nothing to commit, working tree clean".
2. Choose the new version number. It must be higher than the last release. For example, use
   `1.0.0` for the first release, `1.0.1` for a fix, and `1.1.0` for new features. To see the
   existing tags, run this command:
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
7. When the build passes, open **Releases** on GitHub, or run `gh release view v1.0.0`.
   Download `app-release.aab`.
8. In Play Console, go to **Test and release → Testing → Internal testing → Create new release**.
   Upload `app-release.aab` and add release notes. Then select **Review release → Start rollout**.

If the build fails, fix the problem. Push the fix to `main`. Then move the tag to the new
commit and push the tag again:
```bash
git tag -d v1.0.0
git push origin :refs/tags/v1.0.0
git tag -a v1.0.0 -m "Release 1.0.0"
git push origin v1.0.0
```
Do this only if Play does not have the version yet. After Play accepts a version, use a new
version number for the next upload.

**Play Console checklist (first release).**
- Create the app. Then upload the first AAB manually to Internal testing. Package names are
  permanent: `com.wolfcola.binaural`.
- App content:
  - Privacy policy URL. The app collects no data, but Play still requires a URL.
  - Data safety: no data collected or shared.
  - Health apps declaration: wellness or relaxation, with no medical claims.
  - Foreground service declaration: `mediaPlayback` for audio that the user starts and that continues
    in the background. Include a short video of the notification.
  - Content rating, target audience and ads (none).
- New personal developer accounts must run a closed test with a minimum of 12 testers for 14 days.
  After this test, you can apply for production access.

## UI tests
The UI tests run on the JVM with Robolectric, together with the other unit tests (`./gradlew test`).
- **Behavior tests** (`app/src/test/.../ui/`): each screen, sheet and dialog with fake callbacks, and
  whole flows (presets, save/rename/delete, sleep timer, settings, back) through `AppContent` with a fake `AppActions`.
- **Screenshot tests** (`app/src/test/.../ui/snapshots/`): Roborazzi compares the real UI with the golden
  PNGs in `app/src/test/screenshots/`. CI fails when they differ.

```bash
./gradlew :app:verifyRoborazziDebug    # compare with the goldens (what CI runs)
./gradlew :app:compareRoborazziDebug   # write diff images to app/build/outputs/roborazzi/
./gradlew :app:recordRoborazziDebug    # re-record the goldens
```
When you change the UI on purpose, re-record the goldens, look at the new PNGs, and commit them
in the same commit as the UI change. If CI fails on a screenshot, download the `test-results` artifact:
it contains the diff images.

## Play listing images
Run this command to make the store images from the real UI:
```bash
./gradlew :app:testDebugUnitTest -Pscreenshots
```
The command writes the images to `app/build/play-listing/`:
- the 512 x 512 icon
- the 1024 x 500 feature graphic
- the captioned 1080 x 1920 phone screenshots
- the plain screenshots

Robolectric draws the images on the JVM. A normal `test` run skips this step.

## Device checks
```bash
adb shell dumpsys media.audio_flinger | grep -iE "deep|underrun"   # track on deep-buffer output, 0 underruns
adb shell dumpsys batterystats --charged com.wolfcola.binaural
```

This app is not a medical device. Do not use the app while you drive. Consult a doctor if you have epilepsy or a heart condition.
