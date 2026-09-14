import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.mihaicrisan.busucluj"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mihaicrisan.busucluj"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField(
            "String",
            "MAPBOX_ACCESS_TOKEN",
            "\"${localProps.getProperty("MAPBOX_ACCESS_TOKEN") ?: ""}\"",
        )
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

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

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
