plugins {
    alias(libs.plugins.android.library)
}

java { toolchain { languageVersion = Versions.JAVA } }

android {
    namespace = "dev.jdtech.jellyfin.settings"
    compileSdk = Versions.COMPILE_SDK
    compileSdkMinor = Versions.COMPILE_SDK_MINOR
    buildToolsVersion = Versions.BUILD_TOOLS

    defaultConfig { minSdk = Versions.MIN_SDK }

    buildTypes {
        named("release") { isMinifyEnabled = false }
        register("beta") { initWith(getByName("release")) }
    }

    flavorDimensions += "variant"
    productFlavors {
        register("libre") { dimension = "variant" }
        register("proprietary") {
            dimension = "variant"
            isDefault = true
            matchingFallbacks += listOf("libre")
        }
    }
    buildFeatures { buildConfig = true }
}

dependencies {
    implementation(libs.timber)

    implementation(libs.androidx.core)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.viewmodel)
    api(libs.androidx.datastore.preferences.core)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.okio)
    implementation(libs.koin.android)
    implementation(libs.koin.core)
    implementation(libs.jellyfin.core)
    implementation(libs.kotlinx.coroutines.android)
}
