plugins { id("net.fabricmc.fabric-loom") version "1.19.7" }

val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val loaderVersion = providers.gradleProperty("loader_version").get()
val fabricApiVersion = providers.gradleProperty("fabric_api_version").get()

group = providers.gradleProperty("group").get()

// The version is never written in a file. Local and CI builds are 0.0.0-dev; a release passes
// -Pversion=<x.y.z>. The game version is appended here so it is typed only once.
version =
    "${providers.gradleProperty("version").getOrElse("0.0.0-dev")}+$minecraftVersion"

loom {
    splitEnvironmentSourceSets()

    mods {
        register("bikemod") {
            sourceSet(sourceSets.main.get())
            sourceSet(sourceSets["client"])
        }
    }
}

fabricApi {
    // Game tests live in their own source set (src/gametest), which never ships in the jar.
    configureTests {
        createSourceSet = true
        modId = "bikemod-test"
        eula = true
    }
    // Datagen code lives in its own source set (src/datagen), which never ships in the jar.
    // Its output goes to src/main/generated and is committed.
    configureDataGeneration {
        createSourceSet = true
        client = true
        modId = "bikemod-datagen"
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")

    testImplementation("net.fabricmc:fabric-loader-junit:$loaderVersion")
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach { options.release = 25 }

tasks.test { useJUnitPlatform() }

tasks.processResources {
    val version = project.version
    inputs.property("version", version)
    filesMatching("fabric.mod.json") { expand("version" to version) }
}

tasks.jar {
    val projectName = project.name
    inputs.property("projectName", projectName)
    from("LICENSE") { rename { "${it}_$projectName" } }
}
