# bikemod

Bikemod is a [Fabric](https://fabricmc.net/) mod for the latest Minecraft release, built for multiplayer. It is required on both the client and the server.

## Build and test

You need nothing installed but Git. The Gradle wrapper finds a JDK 25 on your machine or downloads one (see `gradle/gradle-daemon-jvm.properties`).

| Command | What it does |
| --- | --- |
| `./gradlew build` | Checks formatting, compiles every source set under the strictness rules, runs the unit tests and the server game tests, checks the committed datagen output is current and that every Java package has a `@NullMarked` `package-info.java`, and writes `build/libs/bikemod-0.0.0-dev+<game version>.jar` and its sources jar |
| `./gradlew spotlessApply` | Formats Java, the Gradle Kotlin scripts and hand-written JSON, and fixes trailing whitespace and final newlines in Markdown, YAML and properties files. `build` fails until this has been run |
| `./gradlew test` | Unit tests only |
| `./gradlew runClientGameTest` | Client game tests; screenshots land in `build/run/clientGameTest/screenshots` |
| `./gradlew runServerBoot` | Boots a dedicated server with the mod (writing `eula=true`), stops it after a fixed number of ticks (`serverBootTicks` in `build.gradle.kts`), and fails unless the log shows it started |
| `./gradlew runDatagen` | Regenerates resources into `src/main/generated`; commit the result |
| `./gradlew checkDatagen` | Fails if `src/main/generated` differs from fresh datagen output (part of `build`) |
| `./gradlew runClient` | Starts a development client with the mod |
| `./gradlew runServer` | Starts a development dedicated server with the mod (accept the EULA in `run/eula.txt` first) |

A release build takes its version from the command line: `./gradlew build -Pversion=1.0.0` gives `bikemod-1.0.0+<game version>.jar`.

Releases are made by pushing a SemVer tag on a commit on `main`, such as `v1.0.0` or `v1.0.0-rc.1`: `.github/workflows/release.yml` reruns CI on it, builds and attests the jars, and publishes a GitHub Release with notes grouped by pull request label. `.github/scripts/release-plan.test.sh` tests its tag rules locally.

Every warning breaks the build: javac's `-Xlint:all`, Error Prone and NullAway all run with `-Werror` on every source set. Every Java package needs its own hand-written `package-info.java` marked `@NullMarked` (from `org.jspecify.annotations`), one per package in each source set, even where another source set has the same package; `checkPackageInfo` (part of `build`) fails otherwise.

## Layout

| Source set | Holds | Ships in the jar |
| --- | --- | --- |
| `src/main` | Common code, loaded on both sides; `src/main/generated` holds committed datagen output | Yes |
| `src/client` | Client-only code | Yes |
| `src/test` | Unit tests | No |
| `src/gametest` | Server and client game tests | No |
| `src/datagen` | Data generators | No |
| `src/serverBoot` | The hook that stops `runServerBoot`'s server | No |

## Agent skills

This repo vendors [Matt Pocock's agent skills](https://github.com/mattpocock/skills) in `.claude/skills/`. Their per-repo configuration (issue tracker, triage labels, domain docs) is in `docs/agents/`. Agents working on mod code start with `docs/agents/minecraft.md`.

## License

[MIT](LICENSE)

<!-- proof: a pull request with no release-note label -->
