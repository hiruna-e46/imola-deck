plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The version is kept in gradle.properties (appVersion), written 0.2.0 or 0.2.0-beta.1. Android's
// version code is worked out from it alone, so it is the same wherever and whenever the app is built:
// major * 1,000,000 + minor * 10,000 + patch * 100 + (beta number, or 99 for a full release).
// 0.2.0-beta.1 is 20001 and 0.2.0 is 20099. tools/version.py does the same sum for CI.
val appVersion = providers.gradleProperty("appVersion").get().trim()
val appVersionCode = run {
    val m = Regex("""^(\d+)\.(\d+)\.(\d+)(?:-beta\.(\d+))?$""").matchEntire(appVersion)
        ?: throw GradleException("appVersion must look like 0.2.0 or 0.2.0-beta.1, got '$appVersion'")
    fun part(i: Int): Int? = m.groupValues[i].takeIf { it.isNotEmpty() }?.let {
        it.takeIf { d -> d.length <= 6 && d.all { c -> c in '0'..'9' } }?.toInt()
            ?: throw GradleException("appVersion '$appVersion' has a number that is too long or isn't plain digits")
    }
    val major = part(1)!!
    val minor = part(2)!!
    val patch = part(3)!!
    val beta = part(4)
    // Android allows version codes up to 2,100,000,000.
    if (major > 2099 || minor > 99 || patch > 99 || (beta != null && beta !in 1..98)) {
        throw GradleException("appVersion '$appVersion' is out of range: major goes up to 2099, minor and patch to 99, beta from 1 to 98")
    }
    major * 1_000_000 + minor * 10_000 + patch * 100 + (beta ?: 99)
}
// Test builds from CI carry their build number in the name shown in About; published ones don't.
val buildLabel = System.getenv("IMOLA_BUILD_LABEL").orEmpty().trim()
val requireReleaseSigning = System.getenv("SIGNING_REQUIRED") == "true"

android {
    namespace = "io.github.hiruna_e46.imoladeck"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.hiruna_e46.imoladeck"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = if (buildLabel.isEmpty()) appVersion else "$appVersion ($buildLabel)"
    }

    signingConfigs {
        create("release") {
            val ks = System.getenv("SIGNING_KEYSTORE_PATH")
            if (ks != null && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = System.getenv("SIGNING_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            val release = signingConfigs.getByName("release")
            signingConfig = when {
                release.storeFile != null -> release

                requireReleaseSigning -> throw GradleException(
                    "Release signing key missing: refusing to build a debug-signed release.",
                )

                else -> signingConfigs.getByName("debug")
            }
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        lintConfig = file("lint.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    testImplementation("junit:junit:4.13.2")
}
