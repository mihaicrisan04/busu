import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.sentry)
}

fun loadProperties(name: String): Properties? =
    rootProject.file(name).takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }
    }

val localProps = loadProperties("local.properties") ?: Properties()
val keystoreProps = loadProperties("keystore.properties")

val mapboxToken: String = localProps.getProperty("MAPBOX_ACCESS_TOKEN")?.takeIf { it.isNotBlank() }
    ?: providers.environmentVariable("MAPBOX_ACCESS_TOKEN").orNull
    ?: ""
// every upload needs a higher versionCode; the commit count only grows, and
// matches the iOS build number scheme (mise run ios:archive)
val commitCount: Int = providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
    .standardOutput.asText.get().trim().toInt()

// locales_config.xml is the one list of languages the app offers
val appLocales: List<String> = Regex("""android:name="([^"]+)"""")
    .findAll(providers.fileContents(layout.projectDirectory.file("src/main/res/xml/locales_config.xml")).asText.get())
    .map { it.groupValues[1] }
    .toList()
    .also { check(it.isNotEmpty()) { "no locales parsed from locales_config.xml" } }

if (mapboxToken.isBlank()) {
    logger.warn("MAPBOX_ACCESS_TOKEN missing (local.properties or env): debug builds will show a blank map")
}

// `mise run android:shots` names a folder here: only then do src/shots and Robolectric join the
// unit tests, so no other build or test run compiles, downloads or runs them
val shotsDir = providers.gradleProperty("shotsDir").orNull

android {
    namespace = "com.mihaicrisan.busucluj"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    // strips native libs and extracts their symbols for Play; AGP skips both silently without it
    ndkVersion = "27.1.12297006"

    defaultConfig {
        applicationId = "com.mihaicrisan.busucluj"
        minSdk = 26
        targetSdk = 36
        versionCode = if (shotsDir == null) commitCount else 1 // Settings shows it: a commit must not change a shot
        versionName = "1.5.0"

        buildConfigField("String", "MAPBOX_ACCESS_TOKEN", "\"$mapboxToken\"")
        // public, write-only client keys, shared by debug and release (tagged by ENVIRONMENT)
        buildConfigField("String", "POSTHOG_KEY", "\"phc_BES44iWvKUuQfYLGKvstitJjQ7ortUL2JQVxic3d9xj8\"")
        buildConfigField("String", "SENTRY_DSN", "\"https://ec23ecb5979684b0fe2e3d9aa65a7ea3@o4512277746024448.ingest.de.sentry.io/4512306020941904\"")
    }

    signingConfigs {
        if (keystoreProps != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // the Convex SDK logs through android.util.Log, which a JVM unit test has no body for
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = shotsDir != null
    }
    if (shotsDir != null) {
        sourceSets.getByName("test").kotlin.directories += "src/shots/kotlin"
    }

    buildTypes {
        debug {
            // own applicationId + launcher label (src/debug/res), so the dev app
            // installs alongside a Play or internal-test build
            applicationIdSuffix = ".dev"
            buildConfigField("String", "ENVIRONMENT", "\"development\"")
            buildConfigField("String", "CONVEX_URL", "\"https://api.dev.busu-cluj.app\"")
            // RevenueCat public SDK keys (BUSU-56): the Test Store here, the Play
            // Store app in release; empty turns purchases off
            buildConfigField("String", "REVENUECAT_KEY", "\"test_BxkKMzwDaCktikCtBhQOHnzbFBk\"")
            buildConfigField("double", "TRACES_SAMPLE_RATE", "1.0")
            // busu-dev://plus, so links reach the dev app while the Play build is installed
            buildConfigField("String", "DEEP_LINK_SCHEME", "\"busu-dev\"")
            manifestPlaceholders["deepLinkScheme"] = "busu-dev"
        }
        release {
            buildConfigField("String", "ENVIRONMENT", "\"production\"")
            buildConfigField("String", "CONVEX_URL", "\"https://api.busu-cluj.app\"")
            buildConfigField("String", "REVENUECAT_KEY", "\"goog_NFzYzbGdwxDfRPXBCNGYWAJjyRN\"")
            buildConfigField("double", "TRACES_SAMPLE_RATE", "0.2")
            buildConfigField("String", "DEEP_LINK_SCHEME", "\"busu\"")
            manifestPlaceholders["deepLinkScheme"] = "busu"
            isMinifyEnabled = true
            // without keystore.properties the release artifacts come out unsigned
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Play symbolicates native crashes and ANRs from BUNDLE-METADATA
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
        }
    }

    // library translations beyond the app's own languages are dead weight
    androidResources {
        localeFilters += appLocales
    }

    // the in-app language picker needs every locale installed, not just the device's
    bundle {
        language {
            enableSplit = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

// release builds upload their R8 mapping so Sentry shows readable stack traces;
// auth comes from sentry-cli's own config (~/.sentryclirc), like ios:archive.
// Only the mapping: the SDK is declared above and nothing gets auto-instrumented.
sentry {
    org.set("mihais-org-c0")
    projectName.set("busu-android")
    includeProguardMapping.set(true)
    autoUploadProguardMapping.set(true)
    ignoredBuildTypes.set(setOf("debug"))
    autoInstallation { enabled.set(false) }
    tracingInstrumentation { enabled.set(false) }
    includeDependenciesReport.set(false)
    telemetry.set(false)
}

val checkReleaseMapboxToken = tasks.register("checkReleaseMapboxToken") {
    val tokenPresent = mapboxToken.isNotBlank()
    doLast {
        check(tokenPresent) { "MAPBOX_ACCESS_TOKEN is missing: a release build would ship a blank map" }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseMapboxToken) }

// tests read resources, assets, the manifest and status.json by path, which Gradle doesn't track: a cached pass could hide a break
tasks.withType<Test>().configureEach {
    outputs.doNotCacheIf("tests read files Gradle doesn't track") { true }
}

if (shotsDir != null) {
    tasks.withType<Test>().configureEach {
        maxHeapSize = "2g"
        systemProperty("busu.shots.dir", shotsDir)
        systemProperty("busu.shots.screen", providers.gradleProperty("shotsScreen").getOrElse(""))
        // draws with the GPU's pipeline, as a phone does: shadows, blurs and layers included
        systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        // delays wait on the main looper's clock, which the renders advance, not on real time
        systemProperty("kotlinx.coroutines.main.delay", "true")
        outputs.upToDateWhen { false } // the pictures aren't a declared output
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.glance.appwidget)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.mapbox.maps)
    implementation(libs.mapbox.compose)
    // already shipped by mapbox-maps; declared to switch Mapbox's own telemetry off
    implementation(libs.mapbox.telemetry)
    implementation("dev.convex:android-convexmobile:${libs.versions.convex.get()}@aar") {
        isTransitive = true
    }

    implementation(libs.posthog.android)
    // core + native crashes; the umbrella artifact would also pull session replay
    implementation(libs.sentry.android.core)
    implementation(libs.sentry.android.ndk)
    implementation(libs.revenuecat.purchases)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.sqlite.bundled.jvm) // runs the Room migrations without a device
    if (shotsDir != null) testImplementation(libs.robolectric)
}
