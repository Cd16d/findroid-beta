plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)

    androidLibrary {
        namespace = "dev.jdtech.jellyfin.core"
        compileSdk = Versions.COMPILE_SDK
        minSdk = Versions.MIN_SDK
        androidResources { enable = true }
    }

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(projects.data)
            api(projects.settings)
            api(libs.androidx.lifecycle.viewmodel.kmp)
            api(libs.androidx.navigation3.runtime)
            api(libs.koin.core)
            api(libs.koin.compose.viewmodel)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }

        val jvmCommonMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                api(libs.jellyfin.core)
                implementation(libs.okhttp)
                implementation(libs.kotlinx.serialization.json)
            }
        }

        androidMain {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(libs.androidx.appcompat)
                implementation(libs.androidx.core)
                implementation(libs.androidx.datastore.preferences)
                implementation(libs.androidx.lifecycle.viewmodel)
                implementation(libs.androidx.paging)
                implementation(libs.androidx.room3.runtime)
                implementation(libs.androidx.work)
                implementation(libs.koin.android)
                implementation(libs.koin.androidx.workmanager)
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.material)
                implementation(libs.timber)
                implementation(libs.slf4j.api)
                implementation(libs.slf4j.android)
            }
        }

        val desktopMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(libs.androidx.sqlite.bundled)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.slf4j.api)
            }
        }

        named("desktopTest") {
            dependencies {
                implementation(libs.junit)
                implementation(libs.mockk)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}
