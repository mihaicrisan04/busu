import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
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
if (mapboxToken.isBlank()) {
    logger.warn("MAPBOX_ACCESS_TOKEN missing (local.properties or env): debug builds will show a blank map")
}

android {
    namespace = "com.mihaicrisan.busucluj"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mihaicrisan.busucluj"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "MAPBOX_ACCESS_TOKEN", "\"$mapboxToken\"")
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildTypes {
        debug {
            // own applicationId + launcher label (src/debug/res), so the dev app
            // installs alongside a Play or internal-test build
            applicationIdSuffix = ".dev"
            buildConfigField("String", "ENVIRONMENT", "\"development\"")
            buildConfigField("String", "CONVEX_URL", "\"https://api.dev.busu-cluj.app\"")
        }
        release {
            buildConfigField("String", "ENVIRONMENT", "\"production\"")
            buildConfigField("String", "CONVEX_URL", "\"https://api.busu-cluj.app\"")
            isMinifyEnabled = true
            // without keystore.properties the release artifacts come out unsigned
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

val checkReleaseMapboxToken by tasks.registering {
    val tokenPresent = mapboxToken.isNotBlank()
    doLast {
        check(tokenPresent) { "MAPBOX_ACCESS_TOKEN is missing: a release build would ship a blank map" }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseMapboxToken) }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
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
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.mapbox.maps)
    implementation(libs.mapbox.compose)
    implementation("dev.convex:android-convexmobile:${libs.versions.convex.get()}@aar") {
        isTransitive = true
    }
    // convex pulls JNA 5.14, whose x86_64 libjnidispatch.so isn't 16 KB page aligned
    implementation("${libs.jna.get()}@aar")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
