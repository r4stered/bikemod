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

// The errorprone plugin only treats source sets named like "test" or "fooTest" as test code, so it
// misses Loom's "gametest".
tasks.named<JavaCompile>("compileGametestJava") {
    options.errorprone.compilingTestOnlyCode = true
}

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
