plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "digital.tonima.kairos.core.billing.bridge"
    compileSdk {
        version = release(rootProject.extra["COMPILE_SDK_VERSION"].toString().toInt()) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = rootProject.extra["MIN_SDK_VERSION"].toString().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin { jvmToolchain(21) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
}
