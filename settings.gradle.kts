pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com\\.github\\.(?i)teamnewpipe.*") }
        }
    }
}

rootProject.name = "Youthoob"
include(":core", ":windows", ":prototype", ":desktop")

// The Android app needs Google's Android tools. Without them, everything else still builds.
val androidTools = file("local.properties").takeIf { it.exists() }?.readLines()?.any { it.startsWith("sdk.dir=") } == true ||
    providers.environmentVariable("ANDROID_HOME").isPresent
if (androidTools) include(":android")
