plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose.compiler)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "dev.jdtech.jellyfin.core.ui.resources"
}

kotlin {
    jvmToolchain(17)

    androidLibrary {
        namespace = "dev.jdtech.jellyfin.core.ui"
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
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.compose.ui)
            api(libs.compose.components.resources)
            api(libs.compose.components.ui.tooling.preview)
            api(libs.coil.compose)
            implementation(libs.kotlinx.coroutines.core)
        }

        val jvmCommonMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                api(libs.jellyfin.core)
            }
        }

        androidMain {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(libs.androidx.appcompat)
                implementation(libs.androidx.core)
                implementation(libs.androidx.lifecycle.runtime.compose)
                implementation(libs.androidx.lifecycle.viewmodel)
                implementation(libs.androidx.compose.ui.tooling.preview)
                implementation(libs.blurhash)
                implementation(libs.timber)
            }
        }

        val desktopMain by getting {
            dependsOn(jvmCommonMain)
        }

        val jvmCommonTest by creating {
            dependsOn(commonTest.get())
            dependencies {
                implementation(libs.junit)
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
