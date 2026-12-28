plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.androidx.room3)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

kotlin {
    jvmToolchain(17)

    androidLibrary {
        namespace = "dev.jdtech.jellyfin.data"
        compileSdk = Versions.COMPILE_SDK
        minSdk = Versions.MIN_SDK
        withHostTest {}
    }

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(projects.settings)
            api(libs.androidx.paging.common)
            api(libs.androidx.room3.runtime)
            api(libs.kotlinx.datetime)
            api(libs.okio)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            api(libs.ktor.client.core)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }

        val jvmCommonMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                api(libs.jellyfin.core)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.okhttp)
            }
        }

        androidMain {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(libs.androidx.paging)
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.timber)
            }
        }

        val desktopMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                api(libs.androidx.sqlite.bundled)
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

        named("androidHostTest") { dependsOn(jvmCommonTest) }
        named("desktopTest") { dependsOn(jvmCommonTest) }
    }
}

room3 { schemaDirectory("$projectDir/schemas") }

dependencies {
    add("kspAndroid", libs.androidx.room3.compiler)
    add("kspDesktop", libs.androidx.room3.compiler)
}
