pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        // The Plugin Portal before Maven Central: the foojay plugin is only on the portal, and a
        // rate-limited Central (HTTP 429) must not be the repository that answers for it.
        gradlePluginPortal()
        mavenCentral()
    }
}

// Lets Gradle download the JDK named in gradle/gradle-daemon-jvm.properties.
plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

rootProject.name = "bikemod"
