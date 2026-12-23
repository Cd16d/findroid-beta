plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

kotlin {
    jvmToolchain(17)

    androidLibrary {
        namespace = "dev.jdtech.jellyfin.settings"
        compileSdk = Versions.COMPILE_SDK
        minSdk = Versions.MIN_SDK
        androidResources { enable = true }
    }

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(libs.androidx.datastore.preferences.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.okio)
        }

        androidMain.dependencies {
            implementation(libs.androidx.core)
            implementation(libs.androidx.datastore.preferences)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.koin.android)
            implementation(libs.koin.core)
            implementation(libs.timber)
        }

        val desktopMain by getting {
            dependencies {
                implementation(libs.koin.core)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}
