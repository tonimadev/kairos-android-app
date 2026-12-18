plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.kotlin.ksp)
}

android {
    namespace = "digital.tonima.kairos.core.billing.impl"
    compileSdk {
        version = release(rootProject.extra["COMPILE_SDK_VERSION"].toString().toInt()) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = rootProject.extra["MIN_SDK_VERSION"].toString().toInt()
    }

    // Emits unit-test coverage data consumed by :createJacocoMergedCoverageReport (this module
    // configures Android by hand instead of applying android-library-convention).
    buildTypes {
        getByName("debug") { enableUnitTestCoverage = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin { jvmToolchain(21) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.hilt.android)
    implementation(libs.hilt.binder)
    implementation(libs.paywall.core)
    implementation(libs.paywall.play)
    implementation(project(":core:billing:bridge"))

    ksp(libs.hilt.binder.compiler)
    ksp(libs.hilt.compiler)

    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
}
