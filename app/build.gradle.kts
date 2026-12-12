import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

kotlin {
    jvmToolchain(21)
}

// ---- Versioning -------------------------------------------------------------------------------
// Single source of truth is the version name (gradle.properties `appVersionName`, overridden in CI
// from the git tag: v1.2.3 -> -PappVersionName=1.2.3). versionCode is derived so it always
// increases with the version: 1.2.3 -> 1_002_003. Play caps versionCode at 2_100_000_000.
val appVersionName: String = providers.gradleProperty("appVersionName").getOrElse("1.0.0")
val appVersionCode: Int = run {
    val m = Regex("""^(\d+)\.(\d+)\.(\d+)$""").matchEntire(appVersionName)
        ?: error("appVersionName must be MAJOR.MINOR.PATCH, got '$appVersionName'")
    val (major, minor, patch) = m.destructured
    require(minor.toInt() < 1000 && patch.toInt() < 1000) { "minor/patch must be < 1000" }
    major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt()
}

// ---- Upload-key signing -----------------------------------------------------------------------
// Precedence: environment variables (CI) > keystore.properties (local, git-ignored).
// Play App Signing re-signs for distribution; this is only the *upload* key.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)?.takeIf { it.isNotBlank() }

val uploadStoreFile: File? = signingValue("KEYSTORE_FILE", "storeFile")?.let { rootProject.file(it) }
val hasUploadKey: Boolean = uploadStoreFile?.isFile == true

android {
    namespace = "com.wolfcola.binaural"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.wolfcola.binaural"
        minSdk = 35
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (hasUploadKey) {
            create("upload") {
                storeFile = uploadStoreFile
                storePassword = signingValue("KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("KEY_ALIAS", "keyAlias") ?: "upload"
                keyPassword = signingValue("KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Without an upload key, release APKs are debug-signed so they still install for local
            // testing; the Play bundle tasks refuse to run in that case (see guard below).
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true // Robolectric (Play listing screenshots)
    }
}

// UI screenshot goldens (com.wolfcola.binaural.ui.snapshots) live in src/test/screenshots and are
// committed. CI runs verifyRoborazziDebug; after an intended UI change, run recordRoborazziDebug
// and commit the new PNGs with the change. compareRoborazziDebug writes diffs to build/outputs/roborazzi.
roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

// Play listing images render on the JVM (Robolectric native graphics + Roborazzi). They are
// slow and download an Android runtime, so they only run on request:
//   ./gradlew :app:testDebugUnitTest -Pscreenshots   -> app/build/play-listing/
val screenshots = providers.gradleProperty("screenshots").isPresent
val screenshotDir = layout.buildDirectory.dir("play-listing").get().asFile.absolutePath
tasks.withType<Test>().configureEach {
    if (screenshots) {
        filter { includeTestsMatching("com.wolfcola.binaural.screenshots.*") }
        systemProperty("roborazzi.test.record", "true")
        systemProperty("binaural.screenshots.dir", screenshotDir)
        outputs.upToDateWhen { false }
    } else {
        exclude("com/wolfcola/binaural/screenshots/**")
    }
}

// Never produce a debug-signed AAB: Play would reject it, or worse, it could be mistaken for a
// real release. Captures a plain Boolean so it stays configuration-cache safe.
tasks.matching { it.name == "signReleaseBundle" }.configureEach {
    val ok = hasUploadKey
    doFirst {
        if (!ok) throw GradleException(
            "No upload key configured. Create keystore.properties (see README → Releasing) " +
                "or set KEYSTORE_FILE / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD."
        )
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.datastore)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.profileinstaller)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
