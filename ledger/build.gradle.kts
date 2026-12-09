plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.nischaljs.hisab.ledger"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation(libs.junit)
}
