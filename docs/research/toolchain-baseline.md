# Toolchain baseline and how it stays current

Research for [issue #5](https://github.com/r4stered/bikemod/issues/5). Checked on **2026-12-10**.

Versions every finding was checked against, unless a line says otherwise:

| Part | Version | Where it was read |
| --- | --- | --- |
| Minecraft | 26.4 (released 2026-12-08) | [Mojang version manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) |
| Fabric Loader | 0.20.1 | [meta.fabricmc.net](https://meta.fabricmc.net/v2/versions/loader) |
| Fabric API | 0.169.3+26.4 | [Fabric maven](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml), branch [`26.4`](https://github.com/FabricMC/fabric/tree/f3bf805d92ce681953c7971e15c9105eef7692cd) |
| Loom | 1.19 line (1.19.7 newest) | [Fabric maven](https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml), branch [`dev/1.19`](https://github.com/FabricMC/fabric-loom/tree/87fcba9a93373ca519f75587ac3651f6aebd9011) |
| Gradle | 9.8.2 (reference), 9.9.4 (current) | example mod wrapper, [services.gradle.org](https://services.gradle.org/versions/current) |
| JDK | 25 | Mojang's `26.4.json` (`javaVersion.majorVersion: 25`) |
| Renovate | `main` at `68fffd0` | [renovatebot/renovate](https://github.com/renovatebot/renovate/tree/68fffd034afcc575074dd47b8afae57c561d9df3) |
| Dependabot | `main` at `5911145` | [dependabot/dependabot-core](https://github.com/dependabot/dependabot-core/tree/5911145526ba089681f28b813613a74b3181e64e) |

Nothing here was built or run. Every claim comes from reading source, docs and live version endpoints. See [Not verified](#not-verified).

## Summary

1. **Baseline.** Minecraft **26.4**, Fabric Loader **0.20.1**, Fabric API **0.169.3+26.4**, Loom **1.19** (pin **1.19.7**), Gradle **9.8.2** or newer, JDK **25**. `fabric-example-mod` has **no `26.4` branch yet**: it is generated once a week, on Saturdays, and 26.4 came out on a Tuesday. The numbers above are what the generator will write, read from its templates and the live version endpoints.
2. **Reference build.** One Gradle project, Groovy DSL, plugin `net.fabricmc.fabric-loom` (no remapping, plain `implementation`), `splitEnvironmentSourceSets()` with `src/main` and `src/client`. The example mod itself has no tests and no datagen. Those come from Loom's `fabricApi { configureTests { ... } }` and `fabricApi { configureDataGeneration { ... } }`, shown in the Fabric docs. `fabric:mod_protocol_v1` goes under `custom` in `fabric.mod.json`; the short form is one version range string.
3. **Update bot.** **Renovate covers more.** It reads `gradle.properties` out of the box, so the reference build's shape works as is. It needs three small rules: where the Fabric maven is, how Fabric API's `+26.4` suffix works, and where to look up Minecraft versions. **Dependabot cannot update a version held in `gradle.properties`** (the request for it has been open since January 2020), has no way to look up Minecraft, and has no way to keep Fabric API on the right game line. What stays manual with Renovate: moving Fabric API to a new game line (`+26.4` to `+26.5`), the port itself, and the Java version.
4. **Version from tag.** The reference build keeps `version` in `gradle.properties` and expands it into `fabric.mod.json`. To get `1.0.0+26.4` from tag `v1.0.0`: the release workflow passes `-Pversion=1.0.0` (the tag without `v`), and `build.gradle` appends `+${minecraft_version}`. Fabric API builds its own `0.169.3+26.4` the same way, by adding the suffix in the build.

## 1. Latest release and what the reference build pins

### The latest release is 26.4

Mojang's manifest lists `26.4` as `latest.release`, released 2026-12-08T09:55:40Z. Its version file asks for Java 25 (`"javaVersion": {"component": "java-runtime-epsilon", "majorVersion": 25}`). Source: [version manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json), [26.4.json](https://piston-meta.mojang.com/v1/packages/3a6156214e8e872d28b5b9e8a0ec6d668db7508c/26.4.json).

A hotfix is already on the way: `26.4.1-rc-1` came out on 2026-12-10, and Fabric API has a `26.4.1` branch and a pre-release `0.169.3+26.4.1` ([Fabric API releases](https://github.com/FabricMC/fabric/releases)). The baseline may be 26.4.1 by the time the Foundation is built.

### The example mod has no 26.4 branch yet

`FabricMC/fabric-example-mod` is not written by hand. A workflow in `FabricMC/fabricmc.net` generates one branch per stable game version with the site's template generator and pushes it ([deploy-template.yml](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/.github/workflows/deploy-template.yml#L72)). It runs on `cron: 37 7 * * SAT` ([line 5](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/.github/workflows/deploy-template.yml#L5)) or by hand. The last run was 2026-12-05, three days before 26.4. So today the newest branch, and the default branch, is `26.3` ([commit `2ae3675`](https://github.com/FabricMC/fabric-example-mod/tree/2ae3675a718835ca03da63c7d5da92766e26ddbb)). The next scheduled run is Saturday 2026-12-12.

What the `26.3` branch pins today:

| Part | `26.3` branch | Source |
| --- | --- | --- |
| Minecraft | `minecraft_version=26.3` | [gradle.properties](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/gradle.properties) |
| Fabric Loader | `loader_version=0.20.1` | same |
| Fabric API | `fabric_api_version=0.169.0+26.3` | same |
| Loom | `loom_version=1.19-SNAPSHOT` | same |
| Gradle | 9.8.2 | [gradle-wrapper.properties](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/gradle/wrapper/gradle-wrapper.properties) |
| JDK | 25 (`options.release = 25`, `VERSION_25`, CI `java-version: '25'`, `distribution: 'microsoft'`) | [build.gradle](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/build.gradle), [build.yml](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/.github/workflows/build.yml) |

### What the generator will write for 26.4

Read from the generator at [fabricmc.net `471286c`](https://github.com/FabricMC/fabricmc.net/tree/471286c004f4d81d9f93f8a1580c7095757b8a71) (2026-12-08, the commit that added the 26.4 post):

| Part | Value for 26.4 | How the generator picks it |
| --- | --- | --- |
| Minecraft | `26.4` | every stable version in [meta `/v2/versions/game`](https://meta.fabricmc.net/v2/versions/game) gets a branch |
| Fabric Loader | `0.20.1` | newest loader marked `stable` in meta ([Api.ts#L54](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/Api.ts#L54)) |
| Fabric API | `0.169.3+26.4` | last version in the maven metadata that ends in `+26.4` ([Api.ts#L90](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/Api.ts#L90)) |
| Loom | `1.19-SNAPSHOT` | hard-coded in the template ([gradle.properties.eta#L13](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/template/templates/gradle/gradle.properties.eta#L13)) |
| Gradle | `9.8.2` | wrapper files shipped with the template ([gradle-wrapper.properties](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/template/templates/gradle/wrapper/gradle/wrapper/gradle-wrapper.properties#L3)) |
| JDK | 25 | any game version 26 or above ([java.ts#L43](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/template/java.ts#L43)) |

Fabric's 26.4 post agrees on the line: "Developers should use Loom 1.19 and Gradle 9.8.0 (at the time of writing)" and names Loader 0.20.1 ([2026-12-08-264.md#L14](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/_posts/2026-12-08-264.md?plain=1#L14)).

### Where the sources differ

| Source | Loom | Gradle |
| --- | --- | --- |
| Fabric's 26.4 post | 1.19 | 9.8.0 |
| Template generator (so the example mod) | `1.19-SNAPSHOT` | 9.8.2 |
| Fabric API's own build, branch `26.4` | `1.19.7` ([libs.versions.toml#L5](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/gradle/libs.versions.toml#L5)) | 9.9.2 ([wrapper](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/gradle/wrapper/gradle-wrapper.properties)) |
| Fabric docs reference project (still on 26.3) | `1.16-SNAPSHOT` | 9.4.0 |

They agree on Loom 1.19. They differ on which Gradle 9.8 or 9.9 patch. Two hard limits settle the range:

- Loom 1.19.7's published module says it needs **Gradle 9.8.0 or newer**, and a **Java 25 JVM to run Gradle itself** (`org.gradle.plugin.api-version: 9.8.0`, `org.gradle.jvm.version: 25` in [fabric-loom-1.19.7.module](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.19.7/fabric-loom-1.19.7.module)).
- Loom **1.20.1** was published on 2026-12-10 and needs **Gradle 9.9.0 or newer** ([fabric-loom-1.20.1.module](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.20.1/fabric-loom-1.20.1.module)). No Fabric source recommends it yet; it has a tag but no GitHub release.

Gradle's current release is 9.9.4, from 2026-12-10 ([services.gradle.org](https://services.gradle.org/versions/current)). Fabric API building with Loom 1.19.7 on Gradle 9.9.2 shows the 1.19 line works on 9.9.

### Pinned versions for the spec

| Property | Value | Note |
| --- | --- | --- |
| `minecraft_version` | `26.4` | or `26.4.1` if it is out |
| `loader_version` | `0.20.1` | |
| `fabric_api_version` | `0.169.3+26.4` | suffix must match the game version |
| `loom_version` | `1.19.7` | a release, not `1.19-SNAPSHOT`: see below |
| Gradle wrapper | `9.8.2` | what the generator ships; any 9.8 or 9.9 works with Loom 1.19 |
| JDK | 25 | to compile, to run the game, and to run Gradle |

**Pin a Loom release, not the snapshot.** `1.19-SNAPSHOT` is a moving target: the same build file can resolve a different plugin tomorrow, and an update bot has nothing to bump. Releases `1.19.1` to `1.19.7` are on the Fabric maven, and Fabric API pins `1.19.7`. This is the one place the spec should differ from the example mod.

## 2. What the reference build looks like

### Project shape

From the `26.3` branch ([tree](https://github.com/FabricMC/fabric-example-mod/tree/2ae3675a718835ca03da63c7d5da92766e26ddbb)); the 26.4 output differs only in the version numbers.

```
build.gradle  gradle.properties  settings.gradle  gradlew  gradlew.bat  gradle/wrapper/
.github/workflows/build.yml  LICENSE  README.md  .gitignore  .gitattributes
src/main/java/...                      common code and mixins
src/main/resources/fabric.mod.json     plus modid.mixins.json, assets/modid/icon.png
src/client/java/...                    client entrypoint and client mixins
src/client/resources/modid.client.mixins.json
```

`settings.gradle` names the Fabric maven for plugins, and sets the project name, which becomes the jar name:

```groovy
pluginManagement {
	repositories {
		maven {
			name = 'Fabric'
			url = 'https://maven.fabricmc.net/'
		}
		mavenCentral()
		gradlePluginPortal()
	}
}

// Should match your modid
rootProject.name = 'modid'
```

`gradle.properties` holds every version:

```properties
org.gradle.jvmargs=-Xmx1G
org.gradle.parallel=true
org.gradle.configuration-cache=true

minecraft_version=26.3
loader_version=0.20.1
loom_version=1.19-SNAPSHOT

version=1.0.0
group=com.example

fabric_api_version=0.169.0+26.3
```

`build.gradle`, trimmed of comments and the empty `maven-publish` block:

```groovy
plugins {
	id 'net.fabricmc.fabric-loom' version "${loom_version}"
	id 'maven-publish'
}

repositories {
	// empty: Loom adds the Fabric and Mojang repositories itself
}

loom {
	splitEnvironmentSourceSets()

	mods {
		"modid" {
			sourceSet sourceSets.main
			sourceSet sourceSets.client
		}
	}
}

dependencies {
	minecraft "com.mojang:minecraft:${project.minecraft_version}"
	implementation "net.fabricmc:fabric-loader:${project.loader_version}"
	implementation "net.fabricmc.fabric-api:fabric-api:${project.fabric_api_version}"
}

processResources {
	def version = project.version
	inputs.property "version", version

	filesMatching("fabric.mod.json") {
		expand "version": version
	}
}

tasks.withType(JavaCompile).configureEach {
	it.options.release = 25
}

java {
	withSourcesJar()
	sourceCompatibility = JavaVersion.VERSION_25
	targetCompatibility = JavaVersion.VERSION_25
}

jar {
	def projectName = project.name
	inputs.property "projectName", projectName

	from("LICENSE") {
		rename { "${it}_$projectName"}
	}
}
```

What changed against older tutorials, all visible in the generator's template ([build.gradle.eta](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/template/templates/gradle/groovy/build.gradle.eta)):

- The plugin id is `net.fabricmc.fabric-loom`. The `-remap` variant and the old `fabric-loom` id are for 1.21.11 and older ([Loom docs, Plugin IDs](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loom/index.md?plain=1#L29)).
- There is no `mappings` line and no `modImplementation`. Dependencies are plain `implementation`.
- The configuration cache is on (`org.gradle.configuration-cache=true`). Build logic must read the environment through `providers`, not `System.getenv`.
- No `base { archivesName }`: the jar is named after `rootProject.name`.

### Split source sets

`loom { splitEnvironmentSourceSets() }` plus the `mods { ... }` block listing both source sets, as above. The client mixin config is listed in `fabric.mod.json` with `"environment": "client"`. The Loom docs explain the point: client code in its own source set turns a common-to-client call into a compile error, and the build still makes one jar ([Loom docs, Split Client & Common Code](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loom/index.md?plain=1#L78)).

### Tests

The example mod has none. The setup comes from the Fabric docs page [Automated Testing](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/automatic-testing.md) and its reference project. That project is on 26.3, Fabric API `0.166.2+26.3` and Loom `1.16-SNAPSHOT` ([reference/latest/build.gradle](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/latest/build.gradle#L1-L2), [reference/build.gradle](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/build.gradle#L2)), so the option names below were also checked against Loom `dev/1.19` source.

**Unit tests** ([docs](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/automatic-testing.md?plain=1#L16)):

```groovy
dependencies {
	testImplementation "net.fabricmc:fabric-loader-junit:${project.loader_version}"
}

test {
	useJUnitPlatform()
}
```

`fabric-loader-junit` is versioned with the loader (0.20.1 is on the Fabric maven).

**Game tests** ([reference/latest/build.gradle#L33-L43](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/latest/build.gradle#L33-L43)):

```groovy
fabricApi {
	configureTests {
		createSourceSet = true
		modId = "bikemod-test"      // the test mod's own id, not the main mod id
		enableGameTests = true       // default true
		enableClientGameTests = true // default true
		eula = true                  // "By setting this to true, you agree to the Minecraft EULA."
	}
}
```

What Loom 1.19 does with it ([FabricApiTesting.java](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/configuration/fabricapi/FabricApiTesting.java#L72-L103), [GameTestSettings.java](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/api/fabricapi/GameTestSettings.java)):

- Defaults: `createSourceSet = false`, `enableGameTests = true`, `enableClientGameTests = true`, `eula = false`, `clearRunDirectory = true`, `username = "Player0"`.
- `createSourceSet = true` makes a `gametest` source set (`src/gametest/java`, `src/gametest/resources`) that sees `main` and, with split sources, `client`. `modId` must then be set. The test code stays out of the mod jar.
- `runGameTest` (server game tests) is created from the `server` run with `-Dfabric-api.gametest`, runs in `build/run/gameTest`, and **`check` depends on it**. So `./gradlew build` runs server game tests.
- `runClientGameTest` is created from the `client` run with `-Dfabric.client.gametest`, runs in `build/run/clientGameTest`. **`check` does not depend on it**; it is its own command.
- Both the DSL methods and `GameTestSettings` are marked `@ApiStatus.Experimental` in Loom.

The test source set needs its own `fabric.mod.json` in `src/gametest/resources/` ([docs reference](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/latest/src/gametest/resources/fabric.mod.json)):

```json
{
  "schemaVersion": 1,
  "id": "bikemod-test",
  "version": "1.0.0",
  "name": "Bikemod tests",
  "environment": "*",
  "entrypoints": {
    "fabric-gametest": ["io.github.r4stered.bikemod.test.BikemodGameTest"],
    "fabric-client-gametest": ["io.github.r4stered.bikemod.test.BikemodClientGameTest"]
  }
}
```

The entrypoint keys `fabric-gametest` and `fabric-client-gametest` are confirmed in Fabric API `26.4` source ([TestAnnotationLocator.java](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-gametest-api-v1/src/main/java/net/fabricmc/fabric/impl/gametest/TestAnnotationLocator.java#L47), [FabricClientGameTestRunner.java](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/impl/client/gametest/FabricClientGameTestRunner.java#L36)). The class names in the snippet are placeholders.

**Client game tests in CI.** The docs do not run `runClientGameTest` in CI. They add a production run task and a separate job ([reference/latest/build.gradle#L45-L53](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/latest/build.gradle#L45-L53), [build.yaml#L102](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/.github/workflows/build.yaml#L102)):

```groovy
dependencies {
	productionRuntimeMods "net.fabricmc.fabric-api:fabric-api:${project.fabric_api_version}"
}

tasks.register("runProductionClientGameTest", net.fabricmc.loom.task.prod.ClientProductionRunTask) {
	jvmArgs.add("-Dfabric.client.gametest")
	// Defaults to true only on Linux and when the "CI" environment variable is set.
	useXVFB = true
}
```

The docs' CI job installs `mesa-vulkan-drivers`, runs `./gradlew runProductionClientGameTest`, and uploads `build/run/clientGameTest/screenshots`. The docs warn that the client game test "may fail on GitHub Actions due to an error in the network synchronizer" and give `-Dfabric.client.gametest.disableNetworkSynchronizer=true` as the way round it ([automatic-testing.md#L135](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/automatic-testing.md?plain=1#L135)). Loom 1.19 passes `-Drenderpearl.vulkan.allowcpudevice=true` when it runs under XVFB ([ClientProductionRunTask.java](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/task/prod/ClientProductionRunTask.java#L223-L230)). The pipeline ticket should take this up; it is only noted here.

### Datagen

The generator's "data generation" option adds this block ([build.gradle.eta#L35-L41](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/template/templates/gradle/groovy/build.gradle.eta#L35-L41)), puts a `DataGeneratorEntrypoint` class in the client source set, and lists it under the `fabric-datagen` entrypoint ([modentrypoint.ts](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/template/modentrypoint.ts#L156-L175)):

```groovy
fabricApi {
	configureDataGeneration {
		client = true
		modId = "bikemod"
	}
}
```

What Loom 1.19 does with it ([FabricApiDataGeneration.java#L63-L68](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/configuration/fabricapi/FabricApiDataGeneration.java#L63-L68), [Loom docs](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loom/fabric-api.md?plain=1#L17)):

- Defaults: output `src/main/generated`, `createRunConfiguration = true`, `createSourceSet = false`, `strictValidation = false`, `addToResources = true`, `client = false`.
- It adds the `runDatagen` task, adds `src/main/generated` to the main resources, and keeps `.cache/**` out of the jar.
- `client = true` runs datagen on the client, which model and other client providers need.
- `createSourceSet = true` moves datagen code to a `datagen` source set (with its own mod id) so it is not shipped in the jar.

The Fabric docs' own CI runs `./gradlew runDatagen` and then fails if the working tree changed ([build.yaml](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/.github/workflows/build.yaml#L84-L100)). That is a ready pattern for "generated files are checked in and CI proves they are fresh".

### `fabric.mod.json`

What the generator writes for 26.4 ([modjson.ts](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/scripts/src/lib/template/modjson.ts#L21-L44)), with bikemod's settled names filled in and the mod protocol added:

```json
{
	"schemaVersion": 1,
	"id": "bikemod",
	"version": "${version}",
	"name": "Bikemod",
	"description": "...",
	"authors": ["..."],
	"contact": {
		"homepage": "...",
		"sources": "https://github.com/r4stered/bikemod"
	},
	"license": "MIT",
	"icon": "assets/bikemod/icon.png",
	"environment": "*",
	"entrypoints": {
		"main": ["io.github.r4stered.bikemod.Bikemod"],
		"client": ["io.github.r4stered.bikemod.client.BikemodClient"],
		"fabric-datagen": ["io.github.r4stered.bikemod.client.BikemodDataGenerator"]
	},
	"mixins": [
		"bikemod.mixins.json",
		{
			"config": "bikemod.client.mixins.json",
			"environment": "client"
		}
	],
	"depends": {
		"fabricloader": ">=0.20.1",
		"minecraft": "~26.4",
		"java": ">=25",
		"fabric-api": "*"
	},
	"custom": {
		"fabric:mod_protocol_v1": "..."
	}
}
```

Notes:

- `depends` is as the generator writes it: loader at or above the pinned one, `~26.4` (26.4 and its hotfixes, not 26.5), Java 25 or above, any Fabric API.
- The mixin files and the `mixins` list are only needed if the mod has mixins. The generator's mixin configs use `"compatibilityLevel": "JAVA_25"`.
- The field list and the version range rules are on the docs page [fabric.mod.json](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loader/fabric-mod-json.md). It states: "Build metadata, that is whatever follows the `+` in a version, is ignored for version comparison" ([line 234](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loader/fabric-mod-json.md?plain=1#L234)). So `1.0.0+26.4` is a valid version, and Loader compares it as `1.0.0`.

### `fabric:mod_protocol_v1`

The Mod Protocol API is module `fabric-mod-protocol-api-v1` (1.0.5 in Fabric API 0.169.3+26.4). Fabric's 26.4 post says it came in with Fabric API 0.167.0 ([post](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/_posts/2026-12-08-264.md?plain=1#L56-L60)). The whole API package is marked `@ApiStatus.Experimental` ([package-info.java#L73](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-mod-protocol-api-v1/src/main/java/net/fabricmc/fabric/api/modprotocol/v1/package-info.java#L73)).

The value lives under `custom` and has three forms ([README](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-mod-protocol-api-v1/README.md), parser: [ModProtocolLocator.java](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-mod-protocol-api-v1/src/main/java/net/fabricmc/fabric/impl/modprotocol/ModProtocolLocator.java#L38)):

1. **A string**: a version range in the same format as `depends`. The protocol id is `mod:<mod id>`, the protocol's name and version come from the mod's own metadata, and the range is required of both client and server.

   ```json
   "custom": { "fabric:mod_protocol_v1": "1.2.x" }
   ```

2. **An object**, every field optional: `id`, `name`, `version`, `require`, `require_client`, `require_server`. `version` defaults to the mod's version. Leaving out the `require` fields means "allow all".

   ```json
   "custom": {
     "fabric:mod_protocol_v1": { "version": "1", "require": "1" }
   }
   ```

   (The numbers are only an example.)

3. **An array** of such objects, where `id`, `name` and `version` must all be set.

The README says the check runs in the configuration phase of joining, and that the server list shows "Incompatible mods" for a mismatch. With the string form the protocol version is the mod version, so with bikemod's scheme it would be `1.0.0+26.4` and the range is matched against that. With the object form the protocol can have its own number that only moves when the wire format moves. Which one bikemod uses is a netcode decision, not a toolchain one.

## 3. Renovate or Dependabot

### What the build pins

| Pin | Where it lives in the reference shape |
| --- | --- |
| Loom (a Gradle plugin) | `loom_version` in `gradle.properties`, used in `plugins { }` |
| Fabric Loader, `fabric-loader-junit` | `loader_version` in `gradle.properties` |
| Fabric API | `fabric_api_version` in `gradle.properties` |
| Minecraft | `minecraft_version` in `gradle.properties` |
| Other plugins and libraries (formatter, static analysis, null checking) | `build.gradle` or `gradle.properties` |
| Gradle wrapper | `gradle/wrapper/gradle-wrapper.properties`, plus the jar and scripts |
| Workflow actions | `.github/workflows/*.yml` |
| Java version | `build.gradle`, mixin configs, `fabric.mod.json`, workflow |

### Coverage

| Pin | Renovate | Dependabot |
| --- | --- | --- |
| Versions in `gradle.properties` | **Yes**, built in | **No** |
| Plugins and libraries with the version written in `build.gradle` | Yes | Yes |
| Version catalog (`gradle/libs.versions.toml`) | Yes | Yes |
| Artifacts on the Fabric maven | Yes, with one rule (below) | Only if the Fabric maven is written in a `repositories` block |
| Fabric API staying on the `+26.4` line | Yes, with one rule (below) | No way to say it |
| Minecraft version | Yes, with a custom datasource (below) | No |
| Gradle wrapper | Yes; the jar and scripts need Renovate to be allowed to run `./gradlew` | Yes, runs Gradle |
| Workflow actions | Yes | Yes |
| Built into GitHub | No: an app to install, or a workflow to host | Yes |

**Renovate covers more.** The sources for each row follow.

#### Renovate

- **`gradle.properties`.** The `gradle` manager's file patterns include `gradle.properties` ([index.ts#L21-L23](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle/index.ts#L21-L23)), and the docs list "Dependencies with version definitions in `gradle.properties` files" ([java.md#L34](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/docs/usage/java.md?plain=1#L34)). The parser reads `"group:name:${var}"` strings, strips a leading `project.` from the variable name ([common.ts#L96](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle/parser/common.ts#L96)), and writes the new version back to the file that defines the variable ([handlers.ts#L73](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle/parser/handlers.ts#L73)). So `"net.fabricmc:fabric-loader:${project.loader_version}"` is understood as written.
- **Plugins.** `id 'x' version "${loom_version}"` is parsed and the variable is resolved the same way ([handlers.ts#L368](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle/parser/handlers.ts#L368)). Plugin lookups use the repositories in `pluginManagement { }` in `settings.gradle`, which in the reference build names the Fabric maven ([registry-urls.ts#L205](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle/parser/registry-urls.ts#L205), [extract.ts#L149](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle/extract.ts#L149)). Loom's plugin marker is on the Fabric maven ([metadata](https://maven.fabricmc.net/net/fabricmc/fabric-loom/net.fabricmc.fabric-loom.gradle.plugin/maven-metadata.xml)).
- **The Fabric maven for libraries.** Renovate does not run Gradle; it reads `repositories { }` blocks. In the reference build that block is empty, because Loom adds the Fabric and Mojang repositories at build time ([LoomRepositoryPlugin.java#L72](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/LoomRepositoryPlugin.java#L72)). `fabric-loader`, `fabric-api` and `fabric-loader-junit` are not on Maven Central (checked: 404 there, 200 on the Fabric maven). So Renovate needs a `registryUrls` rule for them.
- **Fabric API's suffix.** Fabric API publishes one line per game version with the same numbers: `0.169.0+26.3`, `0.169.0+26.4`, `0.169.3+26.4.1`. Renovate's Gradle versioning treats `+` as a plain separator ([compare.ts#L29](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/versioning/gradle/compare.ts#L29)), so by default it would offer another game's build. Renovate's `regex` versioning has a `compatibility` group for this: "A proposed Renovate update will never change the specified compatibility value" ([regex readme](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/versioning/regex/readme.md?plain=1#L11)).
- **Minecraft.** `com.mojang:minecraft` is not in any maven repository Renovate can query; Loom makes it up. Renovate's custom datasources can read any JSON endpoint and reshape it with JSONata ([custom datasource readme](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/datasource/custom/readme.md)), and a regex custom manager can point one line of `gradle.properties` at it ([regex manager readme](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/custom/regex/readme.md)). Mojang's version manifest is the endpoint.
- **Gradle wrapper.** The `gradle-wrapper` manager bumps `distributionUrl`. To refresh `gradle-wrapper.jar`, `gradlew` and `gradlew.bat` it runs `./gradlew :wrapper`, and only if the Renovate **administrator** has put `gradleWrapper` in `allowedUnsafeExecutions` ([artifacts.ts#L156](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle-wrapper/artifacts.ts#L156), [self-hosted-configuration.md#L187](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/docs/usage/self-hosted-configuration.md?plain=1#L187)). The default is an empty list. On the hosted Mend app, only paying plans can set it ([environment-variables.md#L24](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/docs/usage/mend-hosted/environment-variables.md?plain=1#L24)). Without it, the pull request changes only the `distributionUrl` line. The build still works, since the old wrapper jar can download any Gradle version, but the jar and scripts go stale. If `distributionSha256Sum` is set in the properties file, it is only updated on the path that runs Gradle, so without that permission the pull request would carry the old checksum and fail.
- **Workflow actions.** The `github-actions` manager updates `uses:` lines, can pin them to commit SHAs (`helpers:pinGitHubActionDigests`), and also reads `java-version` for `actions/setup-java`, but only for the `temurin` and `adopt` distributions ([github-actions readme](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/github-actions/readme.md), [java-version-dynamic.ts#L13](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/github-actions/known-actions/java-version-dynamic.ts#L13)). The example mod uses `microsoft`, which Renovate will leave alone.
- **Tool versions set in plugin blocks.** Renovate knows `toolVersion`-style settings for a fixed list: checkstyle, pmd, spotbugs, googleJavaFormat, jacoco and a few more ([common.ts#L19](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/modules/manager/gradle/parser/common.ts#L19)). A tool pinned some other way needs a regex custom manager or a normal dependency line.

#### Dependabot

- **No `gradle.properties`.** GitHub's docs list what the Gradle ecosystem updates: `build.gradle`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.lockfile`, and the wrapper files ([supported-package-managers.md](https://github.com/github/docs/blob/a624c74d23e805b17edd03b5c49ac670acc60f77/data/reusables/dependabot/supported-package-managers.md?plain=1#L167-L181)). `gradle.properties` is not there. The source agrees: property values are looked up only in build files and scripts they `apply from` ([property_value_finder.rb#L102](https://github.com/dependabot/dependabot-core/blob/5911145526ba089681f28b813613a74b3181e64e/gradle/lib/dependabot/gradle/file_parser/property_value_finder.rb#L102)), the value must be a quoted string ([line 40](https://github.com/dependabot/dependabot-core/blob/5911145526ba089681f28b813613a74b3181e64e/gradle/lib/dependabot/gradle/file_parser/property_value_finder.rb#L40)), and a dependency whose property cannot be resolved is dropped: "If we can't evaluate a property they we won't be able to update this dependency" ([file_parser.rb#L582-L584](https://github.com/dependabot/dependabot-core/blob/5911145526ba089681f28b813613a74b3181e64e/gradle/lib/dependabot/gradle/file_parser.rb#L582-L584)). The request for it, [dependabot-core#1618](https://github.com/dependabot/dependabot-core/issues/1618), is still open.
- So with the reference shape Dependabot would update **only the wrapper and the workflow actions**. To use it, every pin would have to move into `build.gradle` or a version catalog, and the Fabric maven would have to be written in a `repositories` block.
- **Even then, two pins stay out of reach.** Dependabot has no custom datasource, so nothing can look up Minecraft. And its `ignore` option takes names, version ranges and semver update types only ([dependabot-options-reference.md](https://github.com/github/docs/blob/a3bdd10f5d0108ee3bb2eb9de2e951f2ea09254a/content/code-security/reference/supply-chain-security/dependabot-options-reference.md?plain=1#L403-L407)); there is no way to say "only versions ending in `+26.4`".
- **Wrapper and actions.** Both supported. The wrapper update runs Gradle and refreshes all four files ([supported-package-managers.md#L176-L181](https://github.com/github/docs/blob/a624c74d23e805b17edd03b5c49ac670acc60f77/data/reusables/dependabot/supported-package-managers.md?plain=1#L176-L181), [file_fetcher.rb#L27](https://github.com/dependabot/dependabot-core/blob/5911145526ba089681f28b813613a74b3181e64e/gradle/lib/dependabot/gradle/file_fetcher.rb#L27)).

### Renovate config sketch

**Not run.** It was written from the docs and source cited above. Check it with `renovate-config-validator` and one dry run before trusting it.

```json5
// .github/renovate.json5
{
  $schema: "https://docs.renovatebot.com/renovate-schema.json",
  extends: ["config:recommended"],

  packageRules: [
    {
      description: "Fabric artifacts are on the Fabric maven. Loom adds it at build time, so Renovate cannot see it in build.gradle.",
      matchManagers: ["gradle"],
      matchPackageNames: ["/^net\\.fabricmc[.:]/"],
      registryUrls: ["https://maven.fabricmc.net/"],
    },
    {
      description: "Fabric API: stay on the line for the current game version (the +26.4 suffix).",
      matchPackageNames: ["net.fabricmc.fabric-api:fabric-api"],
      versioning: "regex:^(?<major>\\d+)\\.(?<minor>\\d+)\\.(?<patch>\\d+)\\+(?<compatibility>.+)$",
    },
    {
      description: "Minecraft is not a maven artifact. The custom manager below handles it.",
      matchManagers: ["gradle"],
      matchPackageNames: ["com.mojang:minecraft"],
      enabled: false,
    },
    {
      description: "A new Loom line can need a newer Gradle (1.20 needs 9.9), so move them together.",
      matchPackageNames: ["gradle", "net.fabricmc.fabric-loom"],
      groupName: "Gradle and Loom",
    },
  ],

  customManagers: [
    {
      customType: "regex",
      managerFilePatterns: ["/(^|/)gradle\\.properties$/"],
      matchStrings: ["(?:^|\\n)minecraft_version=(?<currentValue>\\S+)"],
      depNameTemplate: "minecraft",
      datasourceTemplate: "custom.minecraft",
      versioningTemplate: "regex:^(?<major>\\d+)\\.(?<minor>\\d+)(\\.(?<patch>\\d+))?$",
    },
  ],

  customDatasources: {
    minecraft: {
      defaultRegistryUrlTemplate: "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json",
      transformTemplates: [
        "{\"releases\": versions[type='release'].{\"version\": id, \"releaseTimestamp\": releaseTime}}",
      ],
    },
  },
}
```

Notes on the sketch:

- `packageRules` also has `overrideDatasource` ([configuration-options.md](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/docs/usage/configuration-options.md?plain=1#L4010)). It might let the `gradle` manager's own `com.mojang:minecraft` entry use `custom.minecraft` with no custom manager. The custom manager is the pattern Renovate's docs show, so the sketch uses that.
- A Minecraft pull request will be red: the game changed and Fabric API is still on the old line. It is a signal that a game drop landed, and a branch to start the port on. If that is noise, drop the custom manager and the datasource; the map already says a game drop is a planned move.
- `config:recommended` limits Java runtime updates to LTS versions ([workarounds preset](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/lib/config/presets/internal/workarounds.preset.ts#L229)). The Java version is set by the game anyway.

### What stays manual

1. **Moving Fabric API to a new game line.** The `compatibility` rule that keeps Renovate on `+26.4` also stops it from ever proposing `+26.5` or `+26.4.1`. A person (or the game-drop routine) changes the suffix by hand; Renovate takes over again on the new line. This applies to hotfix releases too, when Fabric API publishes a new line for them.
2. **The port itself** at a game drop: code changes, `"minecraft": "~26.4"` and `"fabricloader": ">=..."` in `fabric.mod.json`.
3. **The Java version**, when a game drop raises it: `options.release`, `sourceCompatibility`, mixin `compatibilityLevel`, `"java": ">=25"`, and the workflow's `java-version`. These are five places with one number; the spec could feed them from one property.
4. **The Loom pin if it is left as `-SNAPSHOT`.** Pin a release and this goes away.
5. **The wrapper jar and scripts**, if Renovate runs somewhere it is not allowed to run `./gradlew` (see [Open questions](#open-questions)).

## 4. `1.0.0+<game version>` from a pushed tag

### What the primary sources give

- The reference build keeps `version=1.0.0` in `gradle.properties`. Gradle makes that `project.version`, and `processResources` expands it into `fabric.mod.json`'s `"version": "${version}"` (see the `build.gradle` above). The jar is named `<rootProject.name>-<version>.jar`.
- Fabric API makes its own `+<game version>` in the build, not in a file: `gradle.properties` holds `version=0.169.3`, and the build appends `+` and the branch name, which is the game version, or `+local` outside CI ([FabricApiBuildUtils.java#L83-L89](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/java/net/fabricmc/fabric/impl/build/FabricApiBuildUtils.java#L83-L89)).
- Loader ignores the part after `+` when it compares versions (cited in section 2).
- Gradle: a project property can come from the command line (`-Pname=value`), an `ORG_GRADLE_PROJECT_name` environment variable, or `gradle.properties`, in that order of priority. `providers.gradleProperty("name")` reads all of them and works with the configuration cache ([Gradle docs, Build Environment](https://docs.gradle.org/9.9.4/userguide/build_environment.html)).
- GitHub Actions: on a tag push, `github.ref_name` (also `GITHUB_REF_NAME`) is "the short ref name of the branch or tag that triggered the workflow run" ([github/docs](https://github.com/github/docs/blob/e1e4109926681494afad8098a007647dfebe2ef9/data/reusables/actions/ref_name-description.md)), so `v1.0.0`.

No Fabric source shows a tag-driven version. The rest of this section is a design built from the facts above, not a copy of a reference.

### The shape that fits the settled decisions

The tag is the only place a release number is written. The workflow hands it to Gradle; the build adds the game version.

`gradle.properties`:

```properties
# Release builds get the real number from the tag: -Pversion=1.0.0
version=0.0.0-dev
minecraft_version=26.4
```

`build.gradle`, before anything reads `project.version`:

```groovy
version = "${providers.gradleProperty('version').get()}+${providers.gradleProperty('minecraft_version').get()}"
```

Release workflow, on `push: tags: ['v*']`:

```yaml
- name: build
  run: ./gradlew build -Pversion="${GITHUB_REF_NAME#v}"
```

Result: tag `v1.0.0` on a tree with `minecraft_version=26.4` gives project version `1.0.0+26.4`, jar `bikemod-1.0.0+26.4.jar`, and `"version": "1.0.0+26.4"` in `fabric.mod.json`. A local or pull request build gives `0.0.0-dev+26.4`. The game version is never typed twice, so a tag cannot disagree with the tree it points at.

Things the spec writer should know:

- `-P` on the command line beats `gradle.properties`, so the placeholder never leaks into a release.
- "`0.x` tags publish as beta" is a check on the tag in the workflow (`v0.*`); the Gradle build does not need to know.
- The workflow should reject a tag that is not `v<major>.<minor>.<patch>` before it builds.
- `processResources` in the reference already declares `version` as an input, so the configuration cache and up-to-date checks see a changed version.

### Other shapes, for the decision session

- **The file is the source.** Keep `version=1.0.0` in `gradle.properties` as the reference does, bump it in a pull request, and have the release workflow fail if the tag and the file disagree. One more step per release, but the number is reviewed.
- **`git describe` in the build.** No workflow argument, and local builds get real numbers. It needs a full clone in CI (`fetch-depth: 0`) and a `ValueSource` to stay friendly to the configuration cache, as Fabric API does for its branch name ([GitBranchValueSource.java](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/java/net/fabricmc/fabric/impl/build/GitBranchValueSource.java)).

## Not verified

- **Nothing was built.** No Gradle build of the 26.4 pins was run, so "Minecraft 26.4 + Loader 0.20.1 + Fabric API 0.169.3+26.4 + Loom 1.19.7 + Gradle 9.8.2 + JDK 25 builds and passes" is read from sources, not seen. The task ticket that builds the Foundation is the first real proof.
- **The 26.4 example mod branch does not exist yet.** Its contents were worked out from the generator's templates and the live endpoints. Compare with the real branch once it is pushed (expected 2026-12-12).
- **The Renovate config was not run** or validated. In particular: the JSONata transform, the `matchPackageNames` regex, and whether the Loom and Gradle group behaves well.
- **Whether the hosted Mend Renovate app runs `./gradlew`** for wrapper updates on free plans. The docs say only paying plans can set `allowedUnsafeExecutions`; they do not say what the app's own default is.
- **How the Mod Protocol check treats `+26.4`** when the string form is used. The docs say Loader ignores build metadata in comparisons, and the API uses Loader's range parser, but the matching code path was not traced.
- **Loom 1.20 for 26.4.** It was published today. Nothing from Fabric says to use it for 26.4 yet.

## Open questions

1. **Where does Renovate run?** The hosted Mend app (it has a [free tier](https://github.com/renovatebot/renovate/blob/68fffd034afcc575074dd47b8afae57c561d9df3/docs/usage/mend-hosted/overview.md?plain=1#L38) and nothing to host, but may not refresh the wrapper jar) or Renovate self-hosted in a GitHub Actions workflow (full control, including `allowedUnsafeExecutions: ["gradleWrapper"]`, but needs a token and a schedule). This decides whether wrapper updates are fully automatic.
2. **Should Renovate open Minecraft pull requests at all?** They will always be red until the port is done. The alternative is no bot for Minecraft and a game-drop routine that starts by hand.
3. **26.4 or 26.4.1?** A hotfix release candidate is out. If 26.4.1 ships before the Foundation is built, the baseline is `26.4.1` and Fabric API `…+26.4.1`.
4. **Gradle 9.8.2 or the current 9.9.x on day one?** Both satisfy Loom 1.19. Starting on 9.8.2 matches the reference and gives the bot a first easy pull request; starting on 9.9.x matches what Fabric API builds with.
5. **How does a developer get JDK 25?** Loom 1.19 needs Gradle itself to run on Java 25, so a compile toolchain alone is not enough. Gradle has "Daemon JVM criteria" (`gradle/gradle-daemon-jvm.properties`, written by `./gradlew updateDaemonJvm`) that can find or download the right JDK ([Gradle docs](https://docs.gradle.org/9.9.4/userguide/gradle_daemon.html#sec:daemon_jvm_criteria)). Whether the Foundation uses that, or just documents "install JDK 25", is open.
6. **Tag-only version, or version in a file checked against the tag?** Section 4 gives both. The settled decisions point at tag-only.
7. **Mod protocol: string form or object form?** With the string form the protocol version is the mod version; with the object form it is its own number. This belongs to the netcode ticket.
8. **Should datagen and game test code live in their own source sets?** `createSourceSet = true` keeps them out of the shipped jar and is what the docs recommend for tests. The generator's datagen default keeps datagen in the client source set.
