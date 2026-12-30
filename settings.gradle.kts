pluginManagement {
    repositories {
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "skycrawler"

// The game logic on its own (plain Java, unit-tested).
include("skycrawler-core")
// The Fabric mod for Minecraft Java Edition 26.4.
include("skycrawler-fabric")
