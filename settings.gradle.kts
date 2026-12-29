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

rootProject.name = "skitterfall"

// The game logic on its own (plain Java, unit-tested).
include("skitterfall-core")
// The Fabric mod for Minecraft Java Edition 26.4.
include("skitterfall-fabric")
