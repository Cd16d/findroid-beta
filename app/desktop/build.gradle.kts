import java.net.URI
import java.security.MessageDigest
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "dev.jdtech.jellyfin.desktop.resources"
    generateResClass = always
}

kotlin {
    jvmToolchain(17)

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.components.resources)
        }

        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(projects.core)
                implementation(projects.core.ui)
                implementation(projects.data)
                implementation(projects.settings)
                implementation(projects.setup)
                implementation(projects.modes.film)
                implementation(projects.player.core)
                implementation(projects.player.desktop)

                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.components.ui.tooling.preview)

                implementation(libs.androidx.lifecycle.runtime.compose)
                implementation(libs.androidx.lifecycle.viewmodel.kmp)
                implementation(libs.androidx.paging.compose)
                implementation(libs.coil.compose)
                implementation(libs.coil.network.okhttp)
                implementation(libs.coil.svg)
                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.compose.viewmodel)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
                implementation(libs.jna)
                implementation(libs.slf4j.api)
                implementation(libs.logback.classic)
            }
        }

        val desktopTest by getting {
            dependencies {
                implementation(libs.junit)
                implementation(libs.mockk)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

val libmpvWindowsUrl =
    "https://github.com/shinchiro/mpv-winbuild-cmake/releases/download/20261210/mpv-dev-x86_64-20261210-git-afd386480c.7z"
val libmpvWindowsSha256 = "9f7cb0c52e4e1297aa5ab2e33fe59273b81646a8d93b9361042d8d4c875d3af5"
val libmpvCacheDir = rootProject.layout.buildDirectory.dir("libmpv-cache")
val libmpvResourcesDir = layout.buildDirectory.dir("libmpv-resources")

val prepareLibmpv by tasks.registering {
    group = "distribution"
    description =
        "Downloads/verifies and stages self-contained libmpv binaries for desktop packaging."

    val outDirProvider = libmpvResourcesDir
    val cacheDirProvider = libmpvCacheDir
    val linuxOverride = providers.gradleProperty("findroid.libmpv.linuxPath").orNull
    val osName = System.getProperty("os.name").lowercase()

    outputs.dir(outDirProvider)

    doLast {
        val outRoot = outDirProvider.get().asFile
        outRoot.mkdirs()

        if (osName.contains("win")) {
            val winOutDir = File(outRoot, "windows").apply { mkdirs() }
            val targetDll = File(winOutDir, "libmpv-2.dll")
            if (targetDll.isFile && targetDll.length() > 1_000_000L) {
                logger.lifecycle("libmpv-2.dll already staged at ${targetDll.absolutePath}")
                return@doLast
            }

            val cacheDir = cacheDirProvider.get().asFile.apply { mkdirs() }
            val archiveFile = File(cacheDir, "mpv-dev-x86_64-20261210-git-afd386480c.7z")

            fun sha256Of(file: File): String {
                val digest = MessageDigest.getInstance("SHA-256")
                file.inputStream().buffered().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                    }
                }
                return digest.digest().joinToString("") { "%02x".format(it) }
            }

            if (
                !archiveFile.isFile ||
                    !sha256Of(archiveFile).equals(libmpvWindowsSha256, ignoreCase = true)
            ) {
                logger.lifecycle("Downloading pinned libmpv archive from $libmpvWindowsUrl")
                URI(libmpvWindowsUrl).toURL().openStream().buffered().use { input ->
                    archiveFile.outputStream().buffered().use { output -> input.copyTo(output) }
                }
            }

            val actualSha = sha256Of(archiveFile)
            if (!actualSha.equals(libmpvWindowsSha256, ignoreCase = true)) {
                archiveFile.delete()
                throw GradleException(
                    "SHA-256 mismatch for ${archiveFile.name}: expected $libmpvWindowsSha256, got $actualSha",
                )
            }

            val extractDir = File(cacheDir, "extracted-win-20261210")
            extractDir.deleteRecursively()
            extractDir.mkdirs()

            val tarExit =
                ProcessBuilder(
                        "tar",
                        "-xf",
                        archiveFile.absolutePath,
                        "-C",
                        extractDir.absolutePath,
                    )
                    .inheritIO()
                    .start()
                    .waitFor()
            if (tarExit != 0) {
                val sevenZipExit =
                    ProcessBuilder(
                            "7z",
                            "x",
                            "-y",
                            "-o${extractDir.absolutePath}",
                            archiveFile.absolutePath,
                        )
                        .inheritIO()
                        .start()
                        .waitFor()
                if (sevenZipExit != 0) {
                    throw GradleException(
                        "Failed to extract ${archiveFile.name} using both tar (exit=$tarExit) and 7z (exit=$sevenZipExit).",
                    )
                }
            }

            val extractedDll =
                extractDir.walkTopDown().firstOrNull {
                    it.isFile && it.name.equals("libmpv-2.dll", ignoreCase = true)
                }
                    ?: throw GradleException(
                        "libmpv-2.dll not found inside extracted archive ${archiveFile.name}",
                    )
            extractedDll.copyTo(targetDll, overwrite = true)
            logger.lifecycle(
                "Staged libmpv-2.dll (${targetDll.length()} bytes) to ${targetDll.absolutePath}",
            )
        } else if (osName.contains("linux")) {
            val linuxOutDir = File(outRoot, "linux").apply { mkdirs() }
            val targetSo = File(linuxOutDir, "libmpv.so.2")
            val candidates =
                listOfNotNull(
                    linuxOverride,
                    "/usr/lib/x86_64-linux-gnu/libmpv.so.2",
                    "/usr/lib/aarch64-linux-gnu/libmpv.so.2",
                    "/usr/lib/libmpv.so.2",
                    "/usr/lib64/libmpv.so.2",
                )
            val found = candidates.map(::File).firstOrNull { it.isFile }
            if (found != null) {
                found.copyTo(targetSo, overwrite = true)
                logger.lifecycle("Staged ${found.absolutePath} to ${targetSo.absolutePath}")
            } else {
                logger.warn(
                    "libmpv.so.2 not found on host; set -Pfindroid.libmpv.linuxPath or install libmpv2 for self-contained AppImage bundling.",
                )
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "dev.jdtech.jellyfin.desktop.MainKt"

        nativeDistributions {
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.AppImage,
            )
            packageName = "Findroid"
            packageVersion = Versions.APP_NAME
            description = "Findroid KMP client for Jellyfin"
            vendor = "Findroid"
            appResourcesRootDir.set(libmpvResourcesDir)

            windows {
                menuGroup = "Findroid"
                menu = true
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "a6a871b2-2f0f-4f63-91b7-8d2e1e0f4b91"
                iconFile.set(project.file("packaging/findroid.ico"))
            }

            linux {
                packageName = "findroid"
                shortcut = true
                iconFile.set(rootProject.file("core/src/androidMain/ic_launcher-playstore.png"))
                debMaintainer = "findroid@users.noreply.github.com"
                modules(
                    "java.instrument",
                    "java.logging",
                    "java.naming",
                    "java.sql",
                    "java.xml",
                    "jdk.unsupported",
                )
                appCategory = "AudioVideo"
                menuGroup = "AudioVideo"
            }
        }
    }
}

tasks
    .matching {
        it.name in
            setOf(
                "prepareAppResources",
                "createDistributable",
                "packageDistributionForCurrentOS",
                "run",
            )
    }
    .configureEach {
        dependsOn(prepareLibmpv)
    }

tasks
    .withType<JavaExec>()
    .matching { it.name == "run" }
    .configureEach {
        val sub =
            if (System.getProperty("os.name").lowercase().contains("win")) "windows" else "linux"
        systemProperty(
            "compose.application.resources.dir",
            libmpvResourcesDir.get().asFile.resolve(sub).absolutePath,
        )
        systemProperty("findroid.debug", System.getProperty("findroid.debug") ?: "true")
        systemProperty("findroid.log.level", System.getProperty("findroid.log.level") ?: "DEBUG")
    }
