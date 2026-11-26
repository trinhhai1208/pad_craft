plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val storeFilePath = providers.gradleProperty("PADCRAFT_STORE_FILE").orNull
val storePasswordProp = providers.gradleProperty("PADCRAFT_STORE_PASSWORD").orNull
val keyAliasProp = providers.gradleProperty("PADCRAFT_KEY_ALIAS").orNull
val keyPasswordProp = providers.gradleProperty("PADCRAFT_KEY_PASSWORD").orNull
val isReleaseRequested = gradle.startParameter.taskNames.any {
    it.contains("release", ignoreCase = true) ||
        it.equals("assemble", ignoreCase = true) ||
        it.equals("build", ignoreCase = true)
}

android {
    namespace = "com.personal.padcraft"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.personal.padcraft"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            if (isReleaseRequested) {
                val sf = storeFilePath?.takeIf { it.isNotBlank() }
                    ?: error("Thiếu PADCRAFT_STORE_FILE trong %USERPROFILE%\\.gradle\\gradle.properties. Không thể ký APK Release.")
                val sp = storePasswordProp?.takeIf { it.isNotBlank() }
                    ?: error("Thiếu PADCRAFT_STORE_PASSWORD trong %USERPROFILE%\\.gradle\\gradle.properties.")
                val ka = keyAliasProp?.takeIf { it.isNotBlank() }
                    ?: error("Thiếu PADCRAFT_KEY_ALIAS trong %USERPROFILE%\\.gradle\\gradle.properties.")
                val kp = keyPasswordProp?.takeIf { it.isNotBlank() }
                    ?: error("Thiếu PADCRAFT_KEY_PASSWORD trong %USERPROFILE%\\.gradle\\gradle.properties.")
                val keystoreFile = file(sf)
                if (!keystoreFile.exists()) {
                    error("Không tìm thấy file keystore tại: ${keystoreFile.absolutePath}")
                }
                storeFile = keystoreFile
                storePassword = sp
                keyAlias = ka
                keyPassword = kp
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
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

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json"
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    // Only used by WidgetRenderSnapshotTest (opt-in, RENDER_WIDGETS=1) to draw widgets on the JVM.
    testImplementation(libs.robolectric)
}
