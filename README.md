# Binaural Meditation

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
./gradlew :app:bundleRelease                             # signed AAB for Play → app/build/outputs/bundle/release/
./gradlew :app:assembleRelease                           # R8-minified APK (debug-signed if no upload key)
```

## Releasing to Google Play
The app uses **Play App Signing**: Google holds the app signing key, and we sign uploads with an
**upload key** (`~/keystores/binaural-upload.jks`, alias `upload`). If the upload key is ever lost
or leaked it can be reset from Play Console → Setup → App signing, but keep a backup of the `.jks`
and its password in a password manager anyway.

**Signing config.** Signing values are read in this order:
1. Environment variables `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` (used by CI).
2. `keystore.properties` in the repo root (git-ignored, local only):
   ```properties
   storeFile=/home/ubuntu/keystores/binaural-upload.jks
   storePassword=…
   keyAlias=upload
   keyPassword=…
   ```

Without an upload key, `bundleRelease` fails on purpose so a debug-signed AAB can never be produced.

**Versioning.** `appVersionName` in `gradle.properties` is the source of truth. CI overrides it
from the tag (`v1.2.3` → `1.2.3`). `versionCode` is derived as
`MAJOR*1_000_000 + MINOR*1_000 + PATCH`, so `1.2.3` becomes `1002003`. Every Play upload needs a new version.

**CI release.** Push a tag such as `v1.0.0`. The workflow then builds a signed AAB and APK,
verifies the AAB is not debug-signed, and attaches them plus `mapping.txt` to a GitHub Release.
The R8 mapping is also embedded in the AAB, so Play deobfuscates crashes automatically.
One-time setup of the repository secrets:
```bash
source <(grep -v '^#' keystore.properties | sed 's/^/KP_/')
base64 -w0 "$KP_storeFile" | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD --body "$KP_storePassword"
gh secret set KEY_ALIAS --body "$KP_keyAlias"
gh secret set KEY_PASSWORD --body "$KP_keyPassword"
```

**Step by step: tag a release and build it on GitHub.**
1. Make sure all your changes are committed and pushed:
   ```bash
   git status
   git push origin main
   ```
   `git status` must show "nothing to commit, working tree clean".
2. Choose the new version number. It must be higher than the last release. For example, use
   `1.0.0` for the first release, `1.0.1` for a fix, and `1.1.0` for new features. To see the
   existing tags:
   ```bash
   git tag --list 'v*'
   ```
3. Optional: set `appVersionName` in `gradle.properties` to the same number, then commit and push.
   CI takes the version from the tag, so this step only changes local builds.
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
   You can also open the repository's **Actions** tab on GitHub.
7. When the build passes, open **Releases** on GitHub, or run `gh release view v1.0.0`.
   Download `app-release.aab`.
8. In Play Console, go to **Test and release → Testing → Internal testing → Create new release**.
   Upload `app-release.aab`, add release notes, then select **Review release → Start rollout**.

If the build fails, fix the problem and push the fix to `main`. Then move the tag to the new
commit and push it again:
```bash
git tag -d v1.0.0
git push origin :refs/tags/v1.0.0
git tag -a v1.0.0 -m "Release 1.0.0"
git push origin v1.0.0
```
Do this only if Play does not have the version yet. After Play accepts a version, use a new
version number for the next upload.

**Play Console checklist (first release).**
- Create the app, then upload the first AAB by hand to Internal testing. Package names are
  permanent: `com.wolfcola.binaural`.
- App content:
  - Privacy policy URL. The app collects nothing, but a URL is still required.
  - Data safety: no data collected or shared.
  - Health apps declaration: wellness or relaxation, with no medical claims.
  - Foreground service declaration: `mediaPlayback` for user-started audio that continues in the
    background. Include a short video of the notification.
  - Content rating, target audience and ads (none).
- New personal developer accounts must run a closed test with at least 12 testers for 14 days
  before production access.

## Device checks
```bash
adb shell dumpsys media.audio_flinger | grep -iE "deep|underrun"   # track on deep-buffer output, 0 underruns
adb shell dumpsys batterystats --charged com.wolfcola.binaural
```

Not a medical device. Don't use while driving; consult a doctor if you have epilepsy or a heart condition.
