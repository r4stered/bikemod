import net.fabricmc.loom.task.RunGameTask

plugins { id("net.fabricmc.fabric-loom") version "1.19.7" }

val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val loaderVersion = providers.gradleProperty("loader_version").get()
val fabricApiVersion = providers.gradleProperty("fabric_api_version").get()

group = providers.gradleProperty("group").get()

// The version is never written in a file. Local and CI builds are 0.0.0-dev; a release passes
// -Pversion=<x.y.z>. The game version is appended here so it is typed only once.
version =
    "${providers.gradleProperty("version").getOrElse("0.0.0-dev")}+$minecraftVersion"

loom { splitEnvironmentSourceSets() }

// The dedicated-server boot check's stop hook (src/serverBoot). It sees `main` only, never
// `client`, so a client-only class reached from the server path fails the boot. Never ships.
val serverBoot =
    sourceSets.create("serverBoot") {
        val main = sourceSets.main.get()
        compileClasspath += main.compileClasspath + main.output
        runtimeClasspath += main.runtimeClasspath + main.output
    }
val serverBootRunDir = layout.projectDirectory.dir("build/run/serverBoot")

loom {
    mods {
        register("bikemod") {
            sourceSet(sourceSets.main.get())
            sourceSet(sourceSets["client"])
        }
        register("bikemod-server-boot") { sourceSet(serverBoot) }
    }

    runs {
        // ./gradlew runServerBoot: a dedicated server with bikemod that stops itself after 50
        // ticks. The task fails unless the log shows the server reached "Done" and ticked.
        register("serverBoot") {
            inherit(getByName("server"))
            displayName = "Server boot check"
            sourceSet = serverBoot.name
            runDirectory = serverBootRunDir
            generateRunConfig = false
            task { checkServerBoot(serverBootRunDir.asFile) }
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

// ./gradlew checkDatagen (part of check, so of build): reruns datagen into build/ and fails if
// its output differs from the committed src/main/generated. Fix with ./gradlew runDatagen.
val datagenCheckDir = layout.buildDirectory.dir("datagenCheck/generated").get().asFile

loom.runs.register("datagenCheck") {
    inherit(loom.runs.getByName("datagen"))
    displayName = "Datagen check"
    runDirectory = layout.buildDirectory.dir("run/datagenCheck")
    generateRunConfig = false
    systemProperties.put("fabric-api.datagen.output-dir", datagenCheckDir.path)
    task { clearBeforeRun(datagenCheckDir) }
}

val checkDatagen =
    tasks.register("checkDatagen") {
        group = "verification"
        description = "Fails if the committed src/main/generated differs from fresh datagen output."
        dependsOn("runDatagenCheck")
        failOnDatagenDifference(
            committedDir = layout.projectDirectory.dir("src/main/generated").asFile,
            freshDir = datagenCheckDir,
        )
    }

tasks.check { dependsOn(checkDatagen) }

fun RunGameTask.clearBeforeRun(dir: File) {
    doFirst { dir.deleteRecursively() }
}

fun Task.failOnDatagenDifference(committedDir: File, freshDir: File) {
    doLast {
        // Every file by its path relative to dir, leaving out datagen's .cache bookkeeping.
        fun relativeFiles(dir: File): Map<String, File> =
            if (!dir.isDirectory) emptyMap()
            else
                dir.walkTopDown()
                    .filter { it.isFile }
                    .map { it.relativeTo(dir).invariantSeparatorsPath to it }
                    .filterNot { it.first.startsWith(".cache/") }
                    .toMap()

        val committed = relativeFiles(committedDir)
        val fresh = relativeFiles(freshDir)
        val differences =
            (committed.keys + fresh.keys).sorted().mapNotNull { path ->
                val old = committed[path]
                val new = fresh[path]
                when {
                    old == null -> "missing from src/main/generated: $path"
                    new == null -> "no longer generated: $path"
                    !old.readBytes().contentEquals(new.readBytes()) -> "stale: $path"
                    else -> null
                }
            }
        if (differences.isNotEmpty()) {
            throw GradleException(
                "Committed datagen output is not current. Run ./gradlew runDatagen and commit " +
                    "src/main/generated.\n" +
                    differences.joinToString("\n") { "  $it" }
            )
        }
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

// Compile the boot hook in every build, so its linters run even when runServerBoot does not.
tasks.check { dependsOn(serverBoot.classesTaskName) }

fun RunGameTask.checkServerBoot(runDir: File) {
    doFirst {
        runDir.deleteRecursively()
        runDir.mkdirs()
        // The driving dev agreed to the Minecraft EULA (https://aka.ms/MinecraftEULA) for this
        // repository's builds.
        runDir.resolve("eula.txt").writeText("eula=true\n")
    }
    // A server that never started can still exit 0 (no EULA, a caught start-up error), so the
    // exit code proves nothing: the log must show "Done" and the hook's halt line.
    doLast {
        val log = runDir.resolve("logs/latest.log")
        val text = if (log.isFile) log.readText() else ""
        val problems = buildList {
            if (!Regex("""Done \([0-9.]+s\)!""").containsMatchIn(text)) {
                add("the server never logged \"Done\"")
            }
            if (!text.contains("Server boot check: ticked 50 times, halting")) {
                add("the server never ticked 50 times")
            }
            if (runDir.resolve("crash-reports").exists()) add("a crash report was written")
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Server boot check failed: ${problems.joinToString("; ")}. See $log"
            )
        }
    }
}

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
