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

val libmpvWindowsX64Url =
    "https://github.com/shinchiro/mpv-winbuild-cmake/releases/download/20261210/mpv-dev-x86_64-20261210-git-afd386480c.7z"
val libmpvWindowsX64Sha256 = "9f7cb0c52e4e1297aa5ab2e33fe59273b81646a8d93b9361042d8d4c875d3af5"
val libmpvWindowsArm64Url =
    "https://github.com/shinchiro/mpv-winbuild-cmake/releases/download/20261210/mpv-dev-aarch64-20261210-git-afd386480c.7z"
val libmpvWindowsArm64Sha256 = "2d6c2be4386b90a7f93340df0382272b16769849e1002a055a85dbc7a31786d9"
val libmpvCacheDir = rootProject.layout.buildDirectory.dir("libmpv-cache")
val libmpvResourcesDir = layout.buildDirectory.dir("libmpv-resources")

val prepareLibmpv by tasks.registering {
    group = "distribution"
    description =
        "Downloads/verifies and stages self-contained libmpv binaries for desktop packaging."

    val outDirProvider = libmpvResourcesDir
    val cacheDirProvider = libmpvCacheDir
    val linuxOverride = providers.gradleProperty("findroid.libmpv.linuxPath").orNull
    val rawArch =
        (providers.gradleProperty("findroid.targetArch").orNull ?: System.getProperty("os.arch"))
            .lowercase()
    val isArm64 = rawArch.contains("aarch64") || rawArch.contains("arm64")
    val archLabel = if (isArm64) "arm64" else "x64"
    val osName = System.getProperty("os.name").lowercase()

    outputs.dir(outDirProvider)

    doLast {
        val outRoot = outDirProvider.get().asFile
        outRoot.mkdirs()

        if (osName.contains("win")) {
            val winOutDir = File(outRoot, "windows").apply { mkdirs() }
            val targetDll = File(winOutDir, "libmpv-2.dll")
            val archMarker = File(winOutDir, ".arch")
            if (
                targetDll.isFile &&
                    targetDll.length() > 1_000_000L &&
                    archMarker.isFile &&
                    archMarker.readText().trim() == archLabel
            ) {
                logger.lifecycle(
                    "libmpv-2.dll ($archLabel) already staged at ${targetDll.absolutePath}",
                )
                return@doLast
            }

            val archiveUrl = if (isArm64) libmpvWindowsArm64Url else libmpvWindowsX64Url
            val archiveSha = if (isArm64) libmpvWindowsArm64Sha256 else libmpvWindowsX64Sha256
            val archiveName =
                if (isArm64) "mpv-dev-aarch64-20261210-git-afd386480c.7z"
                else "mpv-dev-x86_64-20261210-git-afd386480c.7z"
            val extractDirName = "extracted-win-$archLabel-20261210"

            val cacheDir = cacheDirProvider.get().asFile.apply { mkdirs() }
            val archiveFile = File(cacheDir, archiveName)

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
                !archiveFile.isFile || !sha256Of(archiveFile).equals(archiveSha, ignoreCase = true)
            ) {
                logger.lifecycle("Downloading pinned libmpv ($archLabel) archive from $archiveUrl")
                URI(archiveUrl).toURL().openStream().buffered().use { input ->
                    archiveFile.outputStream().buffered().use { output -> input.copyTo(output) }
                }
            }

            val actualSha = sha256Of(archiveFile)
            if (!actualSha.equals(archiveSha, ignoreCase = true)) {
                archiveFile.delete()
                throw GradleException(
                    "SHA-256 mismatch for ${archiveFile.name}: expected $archiveSha, got $actualSha",
                )
            }

            val extractDir = File(cacheDir, extractDirName)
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
            archMarker.writeText(archLabel)
            logger.lifecycle(
                "Staged libmpv-2.dll ($archLabel, ${targetDll.length()} bytes) to ${targetDll.absolutePath}",
            )
        } else if (osName.contains("linux")) {
            val linuxOutDir = File(outRoot, "linux").apply { mkdirs() }
            val targetSo = File(linuxOutDir, "libmpv.so.2")
            val archCandidates =
                if (isArm64) {
                    listOf(
                        "/usr/lib/aarch64-linux-gnu/libmpv.so.2",
                        "/usr/lib/x86_64-linux-gnu/libmpv.so.2",
                    )
                } else {
                    listOf(
                        "/usr/lib/x86_64-linux-gnu/libmpv.so.2",
                        "/usr/lib/aarch64-linux-gnu/libmpv.so.2",
                    )
                }
            val candidates =
                listOfNotNull(linuxOverride) +
                    archCandidates +
                    listOf("/usr/lib/libmpv.so.2", "/usr/lib64/libmpv.so.2")
            val found = candidates.map(::File).firstOrNull { it.isFile }
            if (found != null) {
                found.copyTo(targetSo, overwrite = true)
                logger.lifecycle(
                    "Staged ${found.absolutePath} ($archLabel) to ${targetSo.absolutePath}",
                )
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
        jvmArgs("-XX:+UseG1GC", "-XX:+UseStringDeduplication", "-Xms64m")

        nativeDistributions {
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.Rpm,
                TargetFormat.AppImage,
            )
            packageName = "Findroid Beta"
            packageVersion = Versions.APP_NAME
            description = "Findroid Beta KMP client for Jellyfin"
            vendor = "Findroid"
            appResourcesRootDir.set(libmpvResourcesDir)

            windows {
                menuGroup = "Findroid Beta"
                menu = true
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "a6a871b2-2f0f-4f63-91b7-8d2e1e0f4b91"
                iconFile.set(project.file("packaging/findroid.ico"))
            }

            linux {
                packageName = "findroid-beta"
                shortcut = true
                iconFile.set(project.file("packaging/findroid.png"))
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
