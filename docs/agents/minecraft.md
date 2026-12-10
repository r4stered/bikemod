# Minecraft modding

bikemod is a **Fabric** mod in Java that tracks the **latest Minecraft release** and is built for **multiplayer**. The engineering skills point here for everything that is specific to that.

## Verify names before writing them

Minecraft reworks its code every game drop (four a year) and Fabric API follows. A Minecraft or Fabric identifier recalled from memory or copied from a tutorial is **stale** until proven current: everything written before 26.1 uses Yarn names and remapping, both gone now that the game ships unobfuscated under Mojang's official names.

Confirm each identifier against a primary source for the versions in `gradle.properties`, most authoritative first:

1. **The game's source.** `./gradlew genSources`, then read the class; [mcsrc.dev](https://mcsrc.dev) shows the same online.
2. **Fabric API's source and Javadoc**: `FabricMC/fabric` on GitHub, one branch per Minecraft version.
3. **Fabric docs**: docs.fabricmc.net, source in `FabricMC/fabric-docs`. Check the page's version against ours; the docs trail the newest release.
4. **Fabric's per-release posts**: the blog on fabricmc.net, source in `FabricMC/fabricmc.net` under `_posts/`. Each lists that game drop's API removals and vanilla code changes, and links a migration primer.
5. **minecraft.wiki** for how vanilla gameplay behaves. Secondary: confirm against the source when the detail is load-bearing.

`FabricMC/fabric-example-mod` is the reference build setup for each version.

## Baseline and deviations

The pinned versions live in `gradle.properties` (Minecraft, Loader, Fabric API), `build.gradle.kts` (Loom), `gradle/wrapper/gradle-wrapper.properties` (Gradle) and `gradle/gradle-daemon-jvm.properties` (JDK).

**Where the baseline came from (2026-12-10).** `FabricMC/fabric-example-mod` had no branch for the latest release, 26.4; its newest branch was `26.3`. So, as the Foundation spec says, the pins are the ones in `docs/research/toolchain-baseline.md`: Minecraft 26.4, Loader 0.20.1, Fabric API 0.169.3+26.4, Loom 1.19.7, Gradle 9.8.2 (wrapper files copied from the example mod's `26.3` branch), JDK 25. Compare against the example mod's 26.4 branch once it exists.

Where the build differs from the research, and why:

- **Loom's version is in `build.gradle.kts`, not `gradle.properties`.** A Kotlin DSL `plugins { }` block cannot read a property. The example mod's `loom_version` property is gone.
- **No `version` line in `gradle.properties`.** The research put `version=0.0.0-dev` there; the spec says the version is never in a file. `build.gradle.kts` falls back to `0.0.0-dev` when no `-Pversion` is passed, then appends `+<minecraft_version>`.
- **Datagen has its own source set** (`fabricApi.configureDataGeneration { createSourceSet = true }`), so the generator's default of datagen in `client` does not apply. The datagen source set is its own mod, `bikemod-datagen`. Its entrypoint overrides `getEffectiveModId()` to return `bikemod` so generated files belong to the real mod; `runDatagen` still logs `Running data generator for [bikemod-datagen]`.
- **The game test and datagen mods have a fixed `"version": "0.0.0"`.** Only `processResources` (the `main` source set) expands `${version}`.
- **`runGameTest` passes with no bikemod tests.** It reports one test passing in the `minecraft:default` environment; that test is not bikemod's.
- **JDK 25 for the Gradle daemon.** `gradle/gradle-daemon-jvm.properties` was written by `./gradlew updateDaemonJvm --jvm-version=25` with the foojay resolver plugin in `settings.gradle.kts`, so it carries download URLs per platform. Checked: launching the wrapper from JDK 21 with an empty `GRADLE_USER_HOME` downloaded Temurin 25.0.5.1 and the build passed. If the JVM that launches the wrapper is already 25, Gradle uses it and downloads nothing. The wrapper itself still needs some Java on `PATH` to start.
- **`check` compiles every source set.** `./gradlew build` never compiled the `datagen` source set, so a fault planted there passed the whole build. `build.gradle.kts` makes `check` depend on every source set's classes task, so the strictness rules reach any source set, including ones added later.
- **The strictness stack has no `toml` step.** The research formats `gradle/libs.versions.toml` if one exists; there is none, so the step is left out.
- **The `misc` whitespace step also covers `.editorconfig`, `gradle/**/*.properties` and `.github/**/*.yaml`**, and leaves out the vendored skills in `.claude/` (kept as upstream wrote them). `.editorconfig` no longer exempts Markdown from trimming trailing whitespace, since Spotless trims it.
- **A package that `main` already marks needs no second `package-info.java` in `test`.** NullAway sees `main`'s `package-info` on the test classpath, so `src/test/.../bikemod/BikemodTest.java` passes `RequireExplicitNullMarking` without one (answers the research's open question 7). A new package in any source set without one fails the build (checked in `gametest`). The check also accepts `@NullMarked` on the class itself instead of on the package; nothing enforces the package-level form beyond convention.
- **No mod icon yet.** `fabric.mod.json` has no `icon` field and the mod has no resources, so the client's resource pack list does not name `bikemod`.

## Sides

A server is always running: singleplayer starts an integrated one. The **logical** side is which half of the game the code is acting as (`level.isClientSide()`); the **physical** side is which program is running (the client, or the dedicated server).

- `src/main` is common code, loaded on both physical sides. `src/client` is absent from a dedicated server. Loom's `splitEnvironmentSourceSets()` turns a common-to-client reference into a compile error, so keep it on.
- Gameplay state changes on the logical server and syncs outward. The client renders, predicts and sends input.
- **Multiplayer is the base case.** A feature is done when it holds on a dedicated server with a second player watching, and survives that player relogging.

## Feedback loops

Cheapest first. Use the cheapest tier that can go red on the behaviour in question.

| Tier | Goes red on | Lives in | Run |
| --- | --- | --- | --- |
| **Unit test** (JUnit through `fabric-loader-junit`) | Logic behind a Minecraft-free interface. Registry-dependent classes work after `SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();` in `@BeforeAll`. | `src/test/java` | `./gradlew test` |
| **Server game test** (a `@GameTest` method taking `GameTestHelper`) | Behaviour in a real level on the logical server: entities, blocks, ticking. | `src/gametest/java`, entrypoint `fabric-gametest` | `./gradlew build` runs them all |
| **Client game test** (`FabricClientGameTest`) | A real client in a world: rendering, input, client-server round trips. `context.worldBuilder().createServer()` starts a dedicated server to `connect()` to; `context.takeScreenshot(name)` captures evidence. | `src/gametest/java`, entrypoint `fabric-client-gametest` | `./gradlew runClientGameTest` |
| **Dedicated server boot** | A client-only class loading on a physical server. | | `./gradlew runServer` |
| **Manual play** | Feel. | | `./gradlew runClient` |

The full suite is `./gradlew build` (unit tests and server game tests) plus `./gradlew runClientGameTest`.

Game tests are switched on through Loom's `fabricApi { configureTests { ... } }`; the Fabric docs page "Automated Testing" has the setup.

Every run writes to `run/logs/latest.log`; crashes land in `run/crash-reports/`. A log line names its thread (`Server thread`, `Render thread`), which tells you the logical side it ran on.

## Seams

The game is the adapter side. Put behaviour worth testing (how the bike accelerates, steers, wears, is owned) in modules whose interfaces take and return plain values, so a unit test reaches them without booting Minecraft. Entities, payload handlers, renderers and event listeners stay thin: they translate between the game and those modules.

Reach for a server game test when the behaviour *is* the interaction with the level, and a client game test only for what the server cannot observe.

## Bug classes

Seed the hypothesis list from these before anything exotic:

- **Side crash**: a client-only class loads on the dedicated server. Singleplayer hides it; `runServer` goes red.
- **Desync**: client and server disagree about state. Shows as rubber-banding, or something one player sees and another doesn't.
- **Unsynced or unsaved state**: a value living only in a field. Other players never see it, or it resets on relog or chunk reload.
- **Missing resource**: a purple-and-black texture, an absent model, a raw translation key. The log warns and names the path it expected.
- **Mixin misfire**: the mixin failed to apply or collides with another mod. The startup log says so; `-Dmixin.debug.export=true` dumps the transformed classes for inspection.
- **Version drift**: the code compiled against one game drop's names and behaviour and runs on another.

## Review rules

Hard rules for any diff that touches mod code:

- **Server authority.** Gameplay state changes on the logical server. A client-side change to it is prediction, and the server's answer overwrites it.
- **Validate every serverbound payload.** A client can send anything. Before acting, check on the server that the entity exists, the player is in range and allowed, and each value is in bounds.
- **Sync to trackers, on change.** Send state to the players tracking the entity or chunk (`PlayerLookup`) when it changes, rather than to everyone or every tick.
- **State survives.** Anything a player would miss after a relog is saved with the entity, item or level, and re-sent when a client starts tracking.
- **Events before mixins.** Use a Fabric API event or a class tweaker where one exists. A mixin takes the narrowest injector that works: `@Inject` before `@Redirect` before `@Overwrite`.
- **Registered ids are forever.** Renaming or removing a registered id (item, entity type, block, data component, payload) breaks existing worlds and mismatched clients. Treat it as a one-way door and call it out.
- **Protocol changes are declared.** A change to what client and server send each other moves the mod's protocol version (`fabric:mod_protocol_v1` in `fabric.mod.json`), so a mismatched pair is refused at join instead of desyncing in play.

## Vocabulary

Mojang's official names are the shared language for anything the game already has a word for (`Level`, `ItemStack`, `ServerPlayer`). Use them as-is in code, issues and tests. `GLOSSARY.md` is for bikemod's own concepts.
