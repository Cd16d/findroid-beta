plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.parcelize)
}

kotlin {
    jvmToolchain(17)

    androidLibrary {
        namespace = "dev.jdtech.jellyfin.player.core"
        compileSdk {
            version = release(Versions.COMPILE_SDK) { minorApiLevel = Versions.COMPILE_SDK_MINOR }
        }
        minSdk = Versions.MIN_SDK
        androidResources { enable = true }
        withHostTest {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
        }
    }

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(projects.core)
            api(projects.data)
            api(projects.settings)
            api(libs.androidx.lifecycle.viewmodel.kmp)
            api(libs.koin.core)
            api(libs.koin.compose.viewmodel)
            implementation(libs.kotlinx.coroutines.core)
        }

        val jvmCommonMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                api(libs.jellyfin.core)
                implementation(libs.okhttp)
            }
        }

        androidMain {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(projects.core.ui)
                implementation(libs.androidx.media3.exoplayer)
                implementation(libs.androidx.compose.ui)
                implementation(libs.androidx.compose.foundation)
                implementation(libs.androidx.compose.material3)
                implementation(libs.androidx.lifecycle.viewmodel)
                implementation(libs.koin.android)
                implementation(libs.timber)
            }
        }

        val desktopMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.slf4j.api)
            }
        }

        val jvmCommonTest by creating {
            dependsOn(commonTest.get())
            dependencies {
                implementation(libs.junit)
                implementation(libs.mockk)
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        named("androidHostTest") {
            dependsOn(jvmCommonTest)
        }
        named("desktopTest") {
            dependsOn(jvmCommonTest)
        }
    }
}
