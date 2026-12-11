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
- **The game test, datagen and server boot mods have a fixed `"version": "0.0.0"`.** Only `processResources` (the `main` source set) expands `${version}`.
- **`runGameTest` counts one test that is not bikemod's.** With bikemod's one server game test it reports `All 2 required tests passed`; the other runs in the `minecraft:default` environment.
- **Server game tests do not catch a side crash; `runServerBoot` does (checked).** The research's open question 3, answered by planting `Class.forName("net.minecraft.client.Minecraft")` (and, separately, bikemod's own `BikemodClient`) in `Bikemod.onInitialize`: `./gradlew build` stayed green, with `runGameTest` passing, because Loom puts `client` on the `gametest` classpath. `runServerBoot` failed with `ClassNotFoundException`.
- **The server boot hook has its own source set, `serverBoot`, not a property switch (way A, own wiring).** Its classpath is `main`'s plus `main`'s output, never `client`; it is its own mod, `bikemod-server-boot`, with `environment: server`. It halts unconditionally, since only `runServerBoot` loads it, so there is no `-Dfabric.autoTest`-style switch; its one system property, `bikemod.serverBoot.ticks`, only carries the tick count from `build.gradle.kts` so the hook and the log check share one number. The Mixin audit Fabric API's hook runs is left out: bikemod has no mixins yet.
- **A crash in a mod initializer on the dedicated server exits 0.** The planted `ClassNotFoundException` above ended the `runServerBoot` process with exit 0; only the log check failed the task. A missing EULA (`eula=false`) also exited 0 and was caught the same way. Do not trust the exit code.
- **Run configs use Loom 1.19's property API.** `configName`, `source(...)`, `runDir(...)`, `ideConfigGenerated(...)`, `vmArgs` and `property(...)` are deprecated in Loom 1.19.7; the build uses `displayName`, `sourceSet`, `runDirectory`, `generateRunConfig` and `systemProperties`. `vmArgs` on a run that inherits another is read-only (`UnsupportedOperationException`).
- **The datagen check reruns datagen into `build/datagenCheck/generated`** through a second run, `datagenCheck`, that inherits Loom's `datagen` run and overrides the system property `fabric-api.datagen.output-dir`. `checkDatagen` compares that tree with `src/main/generated` byte for byte, ignoring `.cache/`, and `check` depends on it. Rerunning into `src/main/generated` itself inside `build` was avoided: it would rewrite a source directory that `processResources` reads.
- **Datagen writes an empty `assets/bikemod/lang/en_us.json`.** With no providers datagen wrote nothing, leaving no committed output to check. An English language provider with no entries gives the check a real file; translations go there when there is something to name. `src/main/generated/.cache/` is git-ignored (Loom also leaves it out of the jar).
- **Client game tests run on macOS too.** On this Mac (Apple silicon, no Xvfb) `runClientGameTest` opened a window and rendered with `Vulkan, using drivers: 1.2.350 MoltenVK 1.4.2`; the test joined the in-process dedicated server and wrote its screenshot.
- **Client game tests on GitHub Actions (`ubuntu-24.04`) work as the research said.** With `mesa-vulkan-drivers` installed and no display step, the client logged `Using graphics backend Vulkan, using drivers: 1.4.318 llvmpipe Mesa 25.2.8-0ubuntu0.24.04.5 (LLVM 20.1.2)`, joined the in-process dedicated server and wrote `0000_bikemod_joined_dedicated_server.png`; `runClientGameTest` took 1m41s with a cold cache. The log also shows harmless errors from a client with no account, sound or speech: Realms authentication, `Failed to open OpenAL device`, `Failed to load library flite`.
- **CI (`.github/workflows/ci.yml`) differs from the research's sketch in these ways.** The client job is named `client-test`, not `client-game-tests`. The `server-boot` job runs `runServerBoot`, which writes its own `eula.txt` and checks the log for `Done (...)!` and the hook's halt line, so the workflow has no EULA or grep step. Jobs need nothing but `contents: read`, so the research's `permissions: {}` plus per-job grants (from the zizmor sketch) became the spec's top-level `contents: read`; zizmor `--pedantic` accepts it. actionlint runs from its own image, `docker://rhysd/actionlint:<version>@sha256:<digest>`, not the download script fetched from a branch (the image ships shellcheck). The release-note label check is a step in the `ci` gate, so `pull_request` also triggers on `labeled` and `unlabeled`; adding or removing a label reruns the whole suite (superseded pull request runs are cancelled). Pushes to `main` are not cancelled, so each one writes the Gradle cache. The concurrency group is prefixed `ci-` so a caller's group under `workflow_call` does not collide with it; the release workflow must not use that prefix.
- **Maven Central rate-limits GitHub's runners (HTTP 429), which broke cold-cache CI runs.** In about one job in three, resolving the foojay settings plugin failed with `UnknownPluginException`. `--info` showed three `HTTP 429` answers from `repo.maven.apache.org`, 1 s and 2 s apart; after its last try Gradle disables the repository for the rest of the build (`ErrorHandlingModuleComponentRepository`, Gradle 9.8.2). Raising the retries alone (the internal system properties `org.gradle.internal.repository.max.tentatives=6` and `org.gradle.internal.repository.initial.backoff=2000`, now in `gradle.properties`) was not enough: a later run still got 429s after two and a half minutes. Putting the Plugin Portal first did not help either, because the portal redirects its Central artifacts to `repo.maven.apache.org`. **So CI resolves Maven Central through Google's mirror** (`https://maven-central.storage-download.googleapis.com/maven2/`), using Gradle 9.8's incubating Maven mirror support: the local action `.github/actions/setup-build` writes `~/.m2/settings.xml` with a `mirrorOf` `central` entry, and `org.gradle.mirror.maven.settings=true` into the Gradle user home. Local builds are unchanged. Checked: the mirror served the POMs that had failed, byte for byte the same as Central. A brand-new artifact may reach the mirror a little after Central.
- **The CI jobs use `./.github/actions/setup-build` with `# zizmor: ignore[self-repository]`.** zizmor 1.33.1 asks for GitHub's `$/` self-repository syntax (July 2026); actionlint 1.7.12, the newest release, rejects `$/`. Switch to `$/` and drop the ignores once actionlint accepts it.
- **The release workflow (`.github/workflows/release.yml`) differs from the research's sketch in these ways.** It has no Modrinth step, no `release` environment and no secrets.
  - It triggers on every `v*` tag, not the glob `v[0-9]+.[0-9]+.[0-9]+`. That glob would skip a stray tag silently and cannot match a suffixed tag like `v1.0.0-rc.1`; instead a first `plan` job runs `.github/scripts/release-plan.sh`, which fails the run unless the tag is SemVer 2.0.0 behind a `v` and its commit is on `origin/main`. `build` and `ci` need `plan`, so nothing builds after a refusal.
  - Tags with build metadata (`v1.0.0+foo`) are refused: the build appends `+<game version>` itself, and a version has only one `+`.
  - The checks run before the build, not after it as in the research's `check-version.sh`. The `build` job then checks that the jar's `fabric.mod.json` version is the tag's version plus `+<game version>`.
  - The jar names carry the full mod version, game version included; the title carries only the tag's version: tag `v0.1.0` gives `bikemod-0.1.0+26.4.jar`, `bikemod-0.1.0+26.4-sources.jar` and the title `Bikemod 0.1.0 (beta)`. "(beta)" marks every `0.x`; only a tag with a suffix gets the prerelease flag (the research's sketch flagged every `0.x` as a prerelease).
  - Both jars are attested, not only the mod jar.
  - The notes call passes `configuration_file_path=.github/release.yml` and `target_commitish` explicitly; `previous_tag_name` is the nearest `v[0-9]*` tag reachable from the tagged commit's parent, empty for the first release.
  - `.github/scripts/release-plan.test.sh` tests the tag rules, title, prerelease flag, on-main check and previous tag against throwaway git repositories. The `lint-workflows` job in CI runs it, since no real tag can be pushed to try the workflow.
  - The reusable CI call is `uses: ./.github/workflows/ci.yml # zizmor: ignore[self-repository]`, for the same actionlint reason as the local action.
  - The Gradle cache is only read on a tag run (setup-gradle writes it only from the default branch), so a release build cannot write a cache entry.
  - Not run for real: that GitHub keeps the `+` in asset names, `gh release view` finding the draft by its tag (gh's source falls back to drafts), and the attestation permissions. The proof ticket's first real tag checks them.
- **JDK 25 for the Gradle daemon.** `gradle/gradle-daemon-jvm.properties` was written by `./gradlew updateDaemonJvm --jvm-version=25` with the foojay resolver plugin in `settings.gradle.kts`, so it carries download URLs per platform. Checked: launching the wrapper from JDK 21 with an empty `GRADLE_USER_HOME` downloaded Temurin 25.0.5.1 and the build passed. If the JVM that launches the wrapper is already 25, Gradle uses it and downloads nothing. The wrapper itself still needs some Java on `PATH` to start.
- **`check` compiles every source set.** `./gradlew build` never compiled the `datagen` source set, so a fault planted there passed the whole build. `build.gradle.kts` makes `check` depend on every source set's classes task, so the strictness rules reach any source set, including ones added later.
- **The strictness stack has no `toml` step.** The research formats `gradle/libs.versions.toml` if one exists; there is none, so the step is left out.
- **The `misc` whitespace step also covers `.editorconfig`, `gradle/**/*.properties` and `.github/**/*.yaml`**, and leaves out the vendored skills in `.claude/` (kept as upstream wrote them). `.editorconfig` no longer exempts Markdown from trimming trailing whitespace, since Spotless trims it.
- **`RequireExplicitNullMarking` alone is weaker than "one `package-info.java` per package per source set", so the build adds `checkPackageInfo`.** NullAway sees `main`'s `package-info` on the test classpath, so a `test` class in a package `main` marks passed without its own file (answers the research's open question 7); it also accepts `@NullMarked` on the class instead of the package. `checkPackageInfo` (part of `check`, so of `build`) walks every source set's Java directories and fails for any directory holding `.java` files without a `package-info.java` that puts `@NullMarked` before its `package` line. Checked: a package planted in `client` with only a class-level `@NullMarked`, and one in `datagen` whose `package-info.java` lacked the annotation, both failed `./gradlew build`.
- **No mod icon yet.** `fabric.mod.json` has no `icon` field.
- **The Renovate config differs from the research's sketch in these ways.** Checked with `renovate-config-validator` and a local `renovate --platform=local --dry-run=lookup` (Renovate 44.264.1), once as committed and once with older versions planted.
  - It is `renovate.json` at the root, where the app's onboarding pull request put it, not `.github/renovate.json5`. Notes are `description` fields.
  - **Fabric Loader and Fabric API are read from `gradle.properties` by regex custom managers**, like Minecraft. `build.gradle.kts` reads them through `providers.gradleProperty(...)`, which the Gradle manager does not follow: the dry run found neither, nor `com.mojang:minecraft` (the rule disabling that one is kept as a guard). The Fabric maven is set on the custom managers. Fabric API's `compatibility` regex works: with `0.169.3+26.4.1` published, the dry run proposed nothing for `0.169.3+26.4`. The Minecraft datasource works: with `26.3` planted it proposed `26.4` from Mojang's manifest.
  - **Spotless's formatter versions** (`googleJavaFormat("…")`, `ktfmt("…")`) are not read by the Gradle manager either; two more regex managers cover them.
  - **actionlint** is the `docker://rhysd/actionlint:<version>@sha256:<digest>` step in `ci.yml`. Renovate's `github-actions` manager reads it as a Docker image and updates tag and digest together (checked with a local `--dry-run=lookup`: 1.7.10 planted, 1.7.12 and its digest proposed, in the `strictness tools` branch). It replaced a release tarball checked against an `ACTIONLINT_SHA256` that Renovate could not update, so every actionlint bump failed CI. The digest is the multi-arch index, as `docker-content-digest` on the registry's manifest for the tag. **zizmor**'s `version:` is found by Renovate's built-in knowledge of `zizmor-action` (as the `ghcr.io/zizmorcore/zizmor` image), so it needs no custom manager.
  - Groups: `Minecraft and Fabric` (Minecraft, Loader, Fabric API); `Loom and Gradle` (Loom, the wrapper, the foojay settings plugin); `strictness tools` (Spotless, Error Prone and NullAway with their plugins, google-java-format, ktfmt, actionlint, zizmor); `GitHub Actions` (every `uses:` pin, the local composite action's included, and the `ubuntu-24.04` runner labels). `config:recommended` keeps `separateMajorMinor`, so a major update in a group comes as its own `major-<group>` pull request.
  - The JDK version `actions/setup-java` reads (`java-version: 25`) is disabled: the game sets it.
  - Schedule `* 0-11 * * 1` in UTC (Monday morning); `vulnerabilityAlerts` with `schedule: ["at any time"]`, plus `osvVulnerabilityAlerts`, so security fixes skip the schedule without turning on the repository's Dependabot alerts.
- **The hosted Renovate app does not refresh the Gradle wrapper jar (seen 2026-12-11).** Its first run (dashboard #31) opened "Update Gradle to v9.9.4" (#34, under the onboarding config) and, after the real config landed and its branch was unblocked from the dashboard, "chore(deps): update gradle to v9.9.4" (#37, label `dependencies`, no auto-merge). Both change only the `distributionUrl` line of `gradle/wrapper/gradle-wrapper.properties`; `gradle-wrapper.jar`, `gradlew` and `gradlew.bat` stay as they were, as the research expected on the free hosted plan (no `allowedUnsafeExecutions`). The build still works, since the old wrapper downloads any distribution. To refresh them, check out the Renovate branch, run `./gradlew wrapper --gradle-version <new>` (twice: the second run uses the new wrapper to write its own files) and push the result to that branch. The file has no `distributionSha256Sum`, so nothing else goes stale.
- **Renovate's titles are plain (`Update gradle to v9.9.4`).** The app picked up the semantic convention (`chore(deps): …`) from the onboarding commit; `semanticCommits: "disabled"` in `renovate.json` turns it off, since the squash title becomes the release-note line. Pull requests opened before that keep their old title until Renovate next updates them.
- **Repository protection (applied 2026-12-11 through `gh api`).**
  - Ruleset `main` (id 29306652) is the research's shape with one required check, `ci` (GitHub Actions app, integration id 15368), instead of one per tier: the `ci` job in `ci.yml` is the gate. GitHub now also returns `require_extra_approval_for_unattributed_changes` on the pull request rule, defaulting to `true` on create; it is set to `false` so the rule is exactly "0 approvals". Checked: an empty commit pushed straight to `main` was refused with `GH013: Repository rule violations found for refs/heads/main` ("Changes must be made through a pull request", "Required status check "ci" is expected").
  - Ruleset `release tags` (id 29306683) targets `refs/tags/v*` with the rules `creation`, `update` and `deletion`, and one bypass actor: the repository **admin** role (`RepositoryRole`, actor id 5, `always`). On a personal repository the owner is the only admin (collaborators get write), and user accounts cannot be bypass actors, so the admin role is how "only the owner" is written. Update and deletion are blocked too, since moving or deleting a release tag is creating one by another name. Workflows and apps (Renovate included) cannot create `v*` tags. Not tried with a real tag, since tagging belongs to the release ticket.
  - Immutable releases are on (`PUT /repos/r4stered/bikemod/immutable-releases`; `GET` answers `{"enabled":true}`). A published release's assets and tag can no longer change, which fits the release workflow's draft, upload, then publish order.
  - The repository's own merge settings (merge commits and rebase merges still allowed) were left alone; the ruleset's `allowed_merge_methods: ["squash"]` is what refuses the others on `main`.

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
| **Server game test** (a `@GameTest` method taking `GameTestHelper`; `net.fabricmc.fabric.api.gametest.v1.GameTest`) | Behaviour in a real level on the logical server: entities, blocks, ticking. Example: `BikemodGameTest`. | `src/gametest/java`, entrypoint `fabric-gametest` | `./gradlew runGameTest`; `./gradlew build` runs them all |
| **Client game test** (`FabricClientGameTest`) | A real client in a world: rendering, input, client-server round trips. `context.worldBuilder().createServer()` starts a dedicated server to `connect()` to; `context.takeScreenshot(name)` captures evidence into `build/run/clientGameTest/screenshots`. Example: `BikemodClientGameTest`. | `src/gametest/java`, entrypoint `fabric-client-gametest` | `./gradlew runClientGameTest` |
| **Dedicated server boot** | A client-only class loading on a physical server. The task writes `eula=true`, boots a dedicated server with bikemod, a test-only hook halts it after `serverBootTicks` ticks (set once in `build.gradle.kts`, passed to the hook as the system property `bikemod.serverBoot.ticks`), and the task fails unless the log shows `Done (...)!` and the hook's halt line. | `src/serverBoot/java` (the hook; sees `main` only, never ships) | `./gradlew runServerBoot` |
| **Generated resources are current** | Committed datagen output that no longer matches its generators. Fix with `./gradlew runDatagen` and commit `src/main/generated`. | `src/datagen/java`; output in `src/main/generated` | `./gradlew checkDatagen`; `./gradlew build` runs it |
| **Manual play** | Feel. | | `./gradlew runClient` (or `runServer`) |

The full suite is `./gradlew build` (unit tests, server game tests, the datagen check, the `package-info.java` check) plus `./gradlew runClientGameTest` and `./gradlew runServerBoot`.

Game tests are switched on through Loom's `fabricApi { configureTests { ... } }`; the Fabric docs page "Automated Testing" has the setup.

Each run task has its own run directory: `run/` for `runClient` and `runServer`, `build/run/gameTest`, `build/run/clientGameTest`, `build/run/serverBoot` and `build/run/datagenCheck` for the test tiers. The log is `<run dir>/logs/latest.log`; crashes land in `<run dir>/crash-reports/`. A log line names its thread (`Server thread`, `Render thread`), which tells you the logical side it ran on.

## Seams

The game is the adapter side. Put behaviour worth testing (how the bike accelerates, steers, wears, is owned) in modules whose interfaces take and return plain values, so a unit test reaches them without booting Minecraft. Entities, payload handlers, renderers and event listeners stay thin: they translate between the game and those modules.

Reach for a server game test when the behaviour *is* the interaction with the level, and a client game test only for what the server cannot observe.

## Bug classes

Seed the hypothesis list from these before anything exotic:

- **Side crash**: a client-only class loads on the dedicated server. Singleplayer and the server game tests hide it; `runServerBoot` goes red.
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
