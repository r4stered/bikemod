import net.fabricmc.loom.task.RunGameTask
import net.ltgt.gradle.errorprone.errorprone
import net.ltgt.gradle.nullaway.nullaway

plugins {
    id("net.fabricmc.fabric-loom") version "1.19.7"
    id("com.diffplug.spotless") version "8.12.0"
    id("net.ltgt.errorprone") version "5.2.0"
    id("net.ltgt.nullaway") version "3.3.0"
}

val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val loaderVersion = providers.gradleProperty("loader_version").get()
val fabricApiVersion = providers.gradleProperty("fabric_api_version").get()

group = providers.gradleProperty("group").get()

// The version is never written in a file. Local and CI builds are 0.0.0-dev; a release passes
// -Pversion=<x.y.z>. The game version is appended here so it is typed only once.
version = "${providers.gradleProperty("version").getOrElse("0.0.0-dev")}+$minecraftVersion"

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
// How many ticks the server boot check runs before its hook halts the server. The one place this
// number lives: the run passes it to the hook as a system property, and the log check expects it.
val serverBootTicks = 50

loom {
    mods {
        register("bikemod") {
            sourceSet(sourceSets.main.get())
            sourceSet(sourceSets["client"])
        }
        register("bikemod-server-boot") { sourceSet(serverBoot) }
    }

    runs {
        // ./gradlew runServerBoot: a dedicated server with bikemod that stops itself after
        // serverBootTicks ticks. The task fails unless the log shows the server reached "Done" and
        // ticked.
        register("serverBoot") {
            inherit(getByName("server"))
            displayName = "Server boot check"
            sourceSet = serverBoot.name
            runDirectory = serverBootRunDir
            generateRunConfig = false
            systemProperties.put("bikemod.serverBoot.ticks", serverBootTicks.toString())
            task { checkServerBoot(serverBootRunDir.asFile, serverBootTicks) }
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
                    differences.joinToString("\n") { "  $it" },
            )
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")

    testImplementation("net.fabricmc:fabric-loader-junit:$loaderVersion")

    // Pinned: a new Error Prone release can add checks that fail the build.
    errorprone("com.google.errorprone:error_prone_core:2.53.0")
    errorprone("com.uber.nullaway:nullaway:0.14.4")
    // Guava, a Minecraft library, carries Error Prone's annotations but Minecraft does not ship
    // them. Without them javac's classfile lint warns once Error Prone reads Guava's classes.
    sourceSets.configureEach {
        add(compileOnlyConfigurationName, "com.google.errorprone:error_prone_annotations:2.53.0")
    }
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
    withSourcesJar()
}

// `./gradlew spotlessApply` fixes everything below; `spotlessCheck` runs as part of `build`.
spotless {
    // Every source set's Java, whatever its packages.
    java { googleJavaFormat("2.0.0") }
    kotlinGradle { ktfmt("0.65.1").kotlinlangStyle() }
    json {
        target("src/**/*.json")
        // Datagen output is written by the game, not by hand.
        targetExclude("src/**/generated/**")
        gson().indentWithSpaces(2)
    }
    // No real formatter for these: Spotless's YAML and Markdown formatters mangle comments,
    // front matter and tables (docs/research/strictness-stack.md). Whitespace only. The vendored
    // skills in .claude/ are left as their upstream wrote them.
    format("misc") {
        target(
            "*.md",
            "docs/**/*.md",
            ".github/**/*.yml",
            ".github/**/*.yaml",
            "*.properties",
            "gradle/**/*.properties",
            ".gitignore",
            ".gitattributes",
            ".editorconfig",
        )
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// Minecraft and Fabric API are JSpecify @NullMarked, so NullAway reads their nullness as written.
nullaway {
    // Check only @NullMarked code: no package list to keep in step.
    onlyNullMarked = true
    // Check generics too. The experimental features (JDK models, wildcards) are needed in practice:
    // without them ordinary stream code returning List<@Nullable T> fails.
    jspecifyMode = true
    jspecifyExperimental = true
    error()
    // A package without a @NullMarked package-info.java fails the build, in every source set;
    // otherwise NullAway would silently check nothing there.
    requireExplicitNullMarking { error() }
    jspecifyUnrecognizedAnnotationLocation { error() }
}

// Every compile task of every source set (main, client, test, gametest, datagen, and any added
// later) gets the same rules.
tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    // Every javac lint, and any warning fails the build. No lint is switched off.
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    options.errorprone {
        // Default checks plus the suggestion-level ones; -Werror makes every finding fatal.
        allSuggestionsAsWarnings = true
        // Mixin calls these handlers; nothing in the source does. Without this, UnusedMethod and
        // UnusedVariable flag every handler and its unread CallbackInfo.
        val mixinHandlers =
            listOf(
                    "org.spongepowered.asm.mixin.injection.Inject",
                    "org.spongepowered.asm.mixin.injection.ModifyArg",
                    "org.spongepowered.asm.mixin.injection.ModifyArgs",
                    "org.spongepowered.asm.mixin.injection.ModifyConstant",
                    "org.spongepowered.asm.mixin.injection.ModifyVariable",
                    "org.spongepowered.asm.mixin.injection.Redirect",
                    "com.llamalad7.mixinextras.injector.ModifyExpressionValue",
                    "com.llamalad7.mixinextras.injector.ModifyReceiver",
                    "com.llamalad7.mixinextras.injector.ModifyReturnValue",
                    "com.llamalad7.mixinextras.injector.v2.WrapWithCondition",
                    "com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod",
                    "com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation",
                )
                .joinToString(",")
        option("UnusedMethod:ExemptingMethodAnnotations", mixinHandlers)
        option("Unused:methodAnnotationsExemptingParameters", mixinHandlers)
        nullaway {
            // Mixin fills @Shadow fields from the target class.
            excludedFieldAnnotations.add("org.spongepowered.asm.mixin.Shadow")
        }
    }
}

// Nothing in `build` otherwise compiles some source sets (datagen, for one), so their code would
// never meet the rules above. Compile every source set as part of `check`.
tasks.check { dependsOn(sourceSets.map { it.classesTaskName }) }

// ./gradlew checkPackageInfo (part of check, so of build): every directory holding .java files,
// in every source set, needs its own package-info.java annotated @NullMarked. NullAway alone is
// weaker: it accepts @NullMarked on a class, or another source set's package-info on the classpath.
val javaSourceRoots = provider { sourceSets.flatMap { it.java.srcDirs } }

val checkPackageInfo =
    tasks.register("checkPackageInfo") {
        group = "verification"
        description = "Fails if a Java package in any source set lacks a @NullMarked package-info."
        inputs.files(javaSourceRoots).withPropertyName("javaSourceRoots")
        failOnMissingPackageInfo(javaSourceRoots, layout.projectDirectory.asFile)
    }

tasks.check { dependsOn(checkPackageInfo) }

fun Task.failOnMissingPackageInfo(sourceRoots: Provider<List<File>>, rootDir: File) {
    doLast {
        val roots = sourceRoots.get()
        // The annotation must come before the package declaration, so it marks the package.
        val nullMarkedPackage =
            Regex("""@(org\.jspecify\.annotations\.)?NullMarked\b[\s\S]*?\bpackage\s""")
        val problems =
            roots
                .filter { it.isDirectory }
                .flatMap { root ->
                    root.walkTopDown().filter { it.isFile && it.extension == "java" }
                }
                .map { it.parentFile }
                .distinct()
                .mapNotNull { dir ->
                    val info = dir.resolve("package-info.java")
                    val path = dir.relativeTo(rootDir).invariantSeparatorsPath
                    when {
                        !info.isFile -> "no package-info.java: $path"
                        !nullMarkedPackage.containsMatchIn(info.readText()) ->
                            "package-info.java not @NullMarked: $path"
                        else -> null
                    }
                }
                .sorted()
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Every Java package needs a hand-written package-info.java annotated @NullMarked " +
                    "(org.jspecify.annotations), one per package per source set.\n" +
                    problems.joinToString("\n") { "  $it" },
            )
        }
    }
}

// The errorprone plugin only treats source sets named like "test" or "fooTest" as test code, so it
// misses Loom's "gametest".
tasks.named<JavaCompile>("compileGametestJava") {
    options.errorprone.compilingTestOnlyCode = true
}

tasks.test { useJUnitPlatform() }

fun RunGameTask.checkServerBoot(runDir: File, ticks: Int) {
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
            if (!text.contains("Server boot check: ticked $ticks times, halting")) {
                add("the server never ticked $ticks times")
            }
            if (runDir.resolve("crash-reports").exists()) add("a crash report was written")
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Server boot check failed: ${problems.joinToString("; ")}. See $log",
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
