plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.nischaljs.hisab"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.nischaljs.hisab"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // CI signs with the Hisab key, so every build installs as an update over the last one.
    val keystore = providers.environmentVariable("HISAB_KEYSTORE_FILE").orNull
    val hisabKey = keystore?.let {
        signingConfigs.create("hisab") {
            storeFile = file(it)
            storePassword = providers.environmentVariable("HISAB_KEYSTORE_PASSWORD").get()
            keyAlias = "hisab"
            keyPassword = providers.environmentVariable("HISAB_KEYSTORE_PASSWORD").get()
        }
    }

    buildTypes {
        debug {
            hisabKey?.let { signingConfig = it }
        }
        release {
            hisabKey?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":parser"))
    implementation(project(":ledger"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.work.runtime)
    implementation(libs.biometric)
    implementation(libs.documentfile)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.uiautomator)
}
