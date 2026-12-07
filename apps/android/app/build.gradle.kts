import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // Room (SQLite) generates its data-access code through kapt.
    id("org.jetbrains.kotlin.kapt")
}

val releaseVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use(::load)
}
val releaseKeystore = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull

android {
    namespace = "ru.potolki.draw"
    compileSdk = 34

    defaultConfig {
        applicationId = "ru.potolki.draw"
        minSdk = 26
        targetSdk = 34
        versionCode = releaseVersion.getProperty("versionCode").toInt()
        versionName = releaseVersion.getProperty("versionName")
    }

    testBuildType = "verification"

    signingConfigs {
        if (releaseKeystore != null) {
            create("distribution") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        create("verification") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".verification"
            matchingFallbacks += "debug"
        }
        release {
            signingConfig = signingConfigs.findByName("distribution")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")

    // Local relational storage: SQLite via Room. Replaces the whole-project JSON blob in
    // SharedPreferences, which became slow with thousands of orders and ceilings.
    implementation("androidx.room:room-runtime:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    androidTestCompileOnly(files(listOf("base", "runner").map {
        android.sdkDirectory.resolve("platforms/android-34/optional/android.test.$it.jar")
    }))
    testImplementation("junit:junit:4.13.2")
    // The Android unit test stub returns defaults for org.json values, so storage cannot be
    // verified with it. This is the reference implementation, tests only, not shipped in the APK.
    testImplementation(files("libs-test/org.json.jar"))
}
