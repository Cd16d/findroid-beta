enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "findroid"

include(":app:phone")
include(":app:tv")
include(":app:desktop")
include(":core")
include(":core:ui")
include(":data")
include(":player:cast")
include(":player:core")
include(":player:desktop")
include(":player:local")
include(":setup")
include(":modes:film")
include(":settings")

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}