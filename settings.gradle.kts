pluginManagement {
    repositories {
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
        mavenCentral()
        gradlePluginPortal()
        maven {
            name = "Forge"
            url = uri("https://maven.minecraftforge.net/")
            content { includeGroupByRegex("net\\.minecraftforge.*") }
        }
    }
}

plugins {
    // Lets Gradle download a JDK if a build tool asks for one this machine doesn't have (as Forge's MDK does).
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "skycrawler"

// The game logic on its own (plain Java, unit-tested).
include("skycrawler-core")
// The Fabric mod for Minecraft Java Edition 26.2.
include("skycrawler-fabric")
// The NeoForge mod: the same code as skycrawler-fabric, with NeoForge's entrypoints.
include("skycrawler-neoforge")
// The Forge mod: the same code again, with Forge's entrypoints.
include("skycrawler-forge")
