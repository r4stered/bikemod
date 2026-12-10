# bikemod

Bikemod is a [Fabric](https://fabricmc.net/) mod for the latest Minecraft release, built for multiplayer. It is required on both the client and the server.

## Build and test

You need nothing installed but Git. The Gradle wrapper finds a JDK 25 on your machine or downloads one (see `gradle/gradle-daemon-jvm.properties`).

| Command | What it does |
| --- | --- |
| `./gradlew build` | Checks formatting, compiles every source set under the strictness rules, runs the unit tests and the server game tests, and writes `build/libs/bikemod-0.0.0-dev+<game version>.jar` and its sources jar |
| `./gradlew spotlessApply` | Formats Java, the Gradle Kotlin scripts and hand-written JSON, and fixes trailing whitespace and final newlines in Markdown, YAML and properties files. `build` fails until this has been run |
| `./gradlew test` | Unit tests only |
| `./gradlew runClientGameTest` | Client game tests |
| `./gradlew runDatagen` | Regenerates resources into `src/main/generated` |
| `./gradlew runClient` | Starts a development client with the mod |
| `./gradlew runServer` | Starts a development dedicated server with the mod (accept the EULA in `run/eula.txt` first) |

A release build takes its version from the command line: `./gradlew build -Pversion=1.0.0` gives `bikemod-1.0.0+<game version>.jar`.

Every warning breaks the build: javac's `-Xlint:all`, Error Prone and NullAway all run with `-Werror` on every source set. Each new Java package needs a `package-info.java` marked `@NullMarked` (from `org.jspecify.annotations`), or the build fails.

## Layout

| Source set | Holds | Ships in the jar |
| --- | --- | --- |
| `src/main` | Common code, loaded on both sides | Yes |
| `src/client` | Client-only code | Yes |
| `src/test` | Unit tests | No |
| `src/gametest` | Server and client game tests | No |
| `src/datagen` | Data generators | No |

## Agent skills

This repo vendors [Matt Pocock's agent skills](https://github.com/mattpocock/skills) in `.claude/skills/`. Their per-repo configuration (issue tracker, triage labels, domain docs) is in `docs/agents/`. Agents working on mod code start with `docs/agents/minecraft.md`.

## License

[MIT](LICENSE)
