# Running every test tier in GitHub Actions

Research for [issue #7](https://github.com/r4stered/bikemod/issues/7). Checked on 2026-12-10.

## Summary

- **Server game tests** run inside `./gradlew build` with no extra wiring: Loom's `fabricApi { configureTests { ... } }` makes a `runGameTest` task and hooks it to `check`. A failed test ends the server with an exit code equal to the number of failed tests, so the Gradle task and the job fail. The log names each failed test. A JUnit XML report is one system property away.
- **Dedicated-server boot** needs more than an exit code. A server that never starts can still exit 0 (no `eula.txt`, or a caught start-up error). The job must stop the server by itself and then prove "Done" from the log. Fabric API's own CI does the stop with a small test-only hook that halts the server after 50 ticks; that is the confirmed way.
- **Client game tests** run headless with the plain `./gradlew runClientGameTest` task. On CI Loom wraps the client in `xvfb-run` by itself; the game renders with Vulkan on Mesa's software driver, which needs one `apt-get install mesa-vulkan-drivers`. A dedicated server inside a client test is started in the same JVM by `context.worldBuilder().createServer()`. Screenshots land in `build/run/clientGameTest/screenshots`.
- **The Fabric docs' reference workflow is not the one to copy.** It uses a production run task that does not load the `gametest` source set, so in the docs' own CI it runs zero client game tests and uploads no screenshots. Fabric API's own workflow, which uses the dev run task, is the working model.
- **Run time**: a small mod with no cache takes about 1m45s for `./gradlew build` and about 1m30s for a client run. Fabric API's much larger suites take 3 to 12 minutes per job. Run as three parallel jobs, bikemod's whole suite should be done in about 3 to 4 minutes.
- **Caching**: `gradle/actions/setup-gradle` caches the Gradle user home, which holds Loom's main cache (game jars, assets). It only writes the cache on the default branch, so CI must also run on pushes to `main`. It does not cache the project's `.gradle/loom-cache` or `build/`.
- **Security**: use the `pull_request` trigger only, a top-level `permissions: contents: read`, actions pinned by full commit SHA, and no secrets in the test workflow. Fork and Dependabot pull requests then get a read-only token and no secrets by GitHub's own rules.
- **Branch protection**: one repository ruleset on `main` with an empty bypass list: pull request required (0 approvals, squash only), required status checks from the GitHub Actions app, no force push, no deletion. Merge queues and "require workflows" rules are not open to a personal repository.

## Versions checked

| Thing | Version | Source |
| --- | --- | --- |
| Minecraft | 26.4 (released 2026-12-08). 26.3 where noted. | Mojang version manifest; [Fabric API `26.4` branch][api-props] |
| Fabric API | 0.169.3+26.4, commit `f3bf805` | [gradle.properties][api-props] |
| Fabric Loader | 0.20.1, commit `cb9523b` | tag `0.20.1` |
| Loom | 1.20.1 (commit `0563847`, released 2026-12-10) and 1.19.7 (commit `87fcba9`, what Fabric API 26.4 builds with). Between the two, the files cited here differ only in how they look up source sets and in three lines of `RunGameTask`; none of it changes a claim below. | [libs.versions.toml][api-libs] |
| Gradle | 9.9.2 (Fabric API 26.4), 9.8.2 (example mod), 9.4.0 (docs reference mod) | wrapper properties |
| Java | 25 | [example mod workflow][ex-wf] |
| Fabric docs | commit `961763e` (2026-12-02). Its "latest" reference mod is on 26.3 and Loom 1.16; the 26.4 port ([PR #810](https://github.com/FabricMC/fabric-docs/pull/810)) leaves the testing page unchanged. | [docs page][docs-testing] |
| Fabric example mod | branch `26.3`, commit `2ae3675` (no `26.4` branch yet) | [workflow][ex-wf] |
| Runner image | `ubuntu-24.04`, image 20261129.29.1 | [image readme][img], run logs |
| `actions/checkout` | v7.0.1 = `3d3c42e5aac5ba805825da76410c181273ba90b1` | releases API |
| `actions/setup-java` | v6.3.0 = `d1374f8ac74474200d16ef8ecee22c7ae7a51880` | releases API |
| `gradle/actions` | v6.4.1 = `8da46b539cd8fe6ab27ca75128919a18d757604c` | releases API (tag dereferenced) |
| `actions/upload-artifact` | v7.0.2 = `cf430e030ddbb5b0abf93d22962f4752f3646cd9` | releases API |
| GitHub docs | `github/docs` commit `ca96057` | cited per claim |

Fabric's own workflows are a major version behind on some actions (`checkout@v6`, `setup-java@v5`, `wrapper-validation@v5`). The SHAs above are the newest releases on the day of the check.

Nothing in this file was run in bikemod: the repo has no Gradle project yet. Every snippet is a sketch built from the cited sources and real run logs of other projects.

## 1. Server game tests under `./gradlew build`

### How they get into `build`

`fabricApi { configureTests { ... } }` in Loom creates a run configuration named `gameTest` that inherits the `server` run, sets the system property `fabric-api.gametest`, and uses the run directory `build/run/gameTest`. It then makes `check` depend on the matching task, `runGameTest` ([FabricApiTesting.java L95-L102][loom-testing]). `build` depends on `check`, so `./gradlew build` runs every server game test. The docs say the same: "Server game tests will be run automatically with the `build` Gradle task" ([docs page, "Running Game Tests"][docs-testing]).

Seen for real in the docs repo's CI on 26.3: `./gradlew build` ran `compileGametestJava`, `acceptGameTestEula`, `runGameTest`, then `test` ([log][run-docs-mod]).

With `createSourceSet = true` the tests live in `src/gametest` with their own `fabric.mod.json`, and `modId` must be set ([GameTestSettings.java][loom-settings], [docs reference build.gradle L34-L42][docs-build]).

### What runs

With `-Dfabric-api.gametest` set, Fabric API's mixin into `net.minecraft.server.Main` skips the EULA check and starts vanilla's `GameTestServer` in place of the normal dedicated server ([MainMixin.java L34-L46][api-mainmixin], [FabricGameTestRunner.java L46-L62][api-gtrunner]). So server game tests need no `eula.txt`.

### How a failure is reported

- **Exit code.** A run with failed tests ends with a non-zero exit code equal to the number of failed required tests. In a real Fabric API run on 26.4-rc-1, four tests failed and Gradle reported `Process ... finished with non-zero exit value 4`, `> Task :runGametest FAILED`, `BUILD FAILED` ([log][run-api-fail-server]). I could not read the vanilla `GameTestServer` source to cite the line that does this (see open questions); the log is the evidence.
- **Log.** The server prints a summary and names each failed test with its message:

  ```text
  ========= 114 GAME TESTS COMPLETE IN 9.671 s ======================
  4 required tests failed :(
     - fabric-transfer-api-v1-testmod:vanilla_storage_tests_test_double_chest_comparator: Storage must not be null on tick 0
  ```

  A passing run prints `All 114 required tests passed :)` ([log][run-api-server]).
- **Start-up failure.** If the server fails to start while game tests are on, Fabric API forces `System.exit(-1)`. Its comment says why: "Otherwise gradlew test will succeed without errors, although no tests have been run" ([MainMixin.java L48-L55][api-mainmixin]).
- **JUnit XML.** Setting `-Dfabric-api.gametest.report-file=<path>` makes the run write a JUnit-style XML report ([GameTestSystemProperties.java L28][api-gtprops], [FabricGameTestRunner.java L47-L55][api-gtrunner]). Loom's `configureTests` does not set it; Fabric API sets it by hand ([root-testing.gradle L59-L66][api-roottesting]). Add it if a test-report step should show failures in the pull request.
- **Files.** The run's log is `build/run/gameTest/logs/latest.log`, not `run/logs/latest.log`. Unit test reports are in `build/reports/tests` and `build/test-results`. The docs suggest uploading `**/build/reports/` and `**/build/test-results/` when the build fails ([docs page L66-L87][docs-testing]).

### Gradle sketch

```groovy
dependencies {
	testImplementation "net.fabricmc:fabric-loader-junit:${project.loader_version}"
	// Only needed if the production run tasks in section 2 are used:
	productionRuntimeMods "net.fabricmc.fabric-api:fabric-api:${project.fabric_api_version}"
}

test {
	useJUnitPlatform()
}

fabricApi {
	configureTests {
		createSourceSet = true          // src/gametest
		modId = "bikemod-gametest"      // the id in src/gametest/resources/fabric.mod.json
		enableGameTests = true          // runGameTest, hooked to check
		enableClientGameTests = true    // runClientGameTest, not hooked to check
		eula = true                     // writes eula.txt for client tests; this accepts the Minecraft EULA
	}
}

loom {
	runs {
		gameTest {
			// Optional: JUnit XML for a report step.
			vmArg "-Dfabric-api.gametest.report-file=${layout.buildDirectory.file('reports/gametest/junit.xml').get().asFile}"
		}
	}
}
```

Sources: [docs reference build.gradle][docs-build], [docs reference root build.gradle L39][docs-rootbuild], [Loom docs "Tests"][docs-loom-api]. The `loom.runs.gameTest { vmArg ... }` block is my own wiring of Fabric API's property onto Loom's run; it is not taken from a working build.

## 2. Dedicated-server boot as a smoke test

### Why the server game tests do not cover it

The tier exists to catch a client-only class loading on a physical server ([minecraft.md][mc-md]). Server game tests cannot prove that when the tests sit in their own source set: with split source sets, Loom puts the `client` source set's output and its whole runtime classpath on the `gametest` source set ([FabricApiAbstractSourceSet.java L50-L61 and L91-L104][loom-abstract]). The game test server therefore runs with client classes within reach. Client game tests also cannot prove it: their "dedicated server" runs inside the client's JVM (section 3). This is read from source, not tested.

### What the exit code does and does not tell you

- A server with no `eula.txt` exits 0 without starting. Loom's own integration test runs a `ServerProductionRunTask` in a bare project with no `eula.txt` and expects the task to **succeed** ([RunConfigTest.groovy L239-L259][loom-runconfigtest]; that test uses Minecraft 1.21.4).
- A start-up error caught by vanilla's `Main.main` is logged and the process still ends as a success. That is why Fabric API adds its own `System.exit(-1)` for game test runs only ([MainMixin.java L48-L55][api-mainmixin]). A plain server run has no such hook.
- An error that escapes `main` (for example a `NoClassDefFoundError`) is caught by Fabric Loader, logged as a crash, and ends with exit code 1 ([FabricLauncherBase.java L87-L99][loader-base], [FabricGuiEntry.java L123-L166][loader-gui]).
- Loom's run tasks fail the build on any non-zero exit (`runServer` is a `JavaExec`; the production task calls `assertNormalExitValue()`, [AbstractProductionRunTask.java L147-L161][loom-prod]).

So a green exit code is not proof. The job needs a positive sign that the server reached "Done" and ran.

### How to make it stop on its own

A started server waits for players forever. Three ways to end it:

**A. A test-only hook that halts the server (confirmed in Fabric API's CI).** Fabric API has a run configuration `autoTestServer` that inherits its server run and sets `-Dfabric.autoTest` ([root-testing.gradle L67-L72][api-roottesting]). A test mod registers a `DedicatedServerModInitializer` that, when the property is set, counts server ticks and at tick 50 runs a Mixin audit and calls `server.halt(false)` ([FabricApiAutoTestServer.java][api-autotest]):

```java
public class FabricApiAutoTestServer implements DedicatedServerModInitializer {
	private int ticks = 0;

	@Override
	public void onInitializeServer() {
		if (System.getProperty("fabric.autoTest") != null) {
			ServerTickEvents.END_SERVER_TICK.register(server -> {
				ticks++;

				if (ticks == 50) {
					MixinEnvironment.getCurrentEnvironment().audit();
					server.halt(false);
				}
			});
		}
	}
}
```

Its CI job writes the EULA file and runs the task: `mkdir run && echo "eula=true" >> run/eula.txt`, then `./gradlew runAutoTestServer runGametest` ([build.yml L82-L94][api-wf]). In the 26.4 run the server logged `Done (3.914s)! For help, type "help"`, ran the audit, logged `Stopping server`, and the task passed; the whole task took about 25 seconds ([log][run-api-server]). The Mixin audit is a bonus: it applies every mixin and fails on one that cannot apply.

For bikemod the hook must live in code that is not shipped and that does not drag client classes onto the classpath. The `gametest` source set fails the second test (see above). A small source set that depends on `main` only, or a hook jar added to a production run (way C), would pass it. That wiring is a design choice for the spec; I found no ready example.

**B. Send `stop` on standard input (not confirmed).** Loom forwards standard input to the game for both `runServer` ([RunGameTask.java L43-L44][loom-rungame]) and the production task ([AbstractProductionRunTask.java L155][loom-prod]). `echo stop | ./gradlew runServer` should let the server start, read `stop` and shut down cleanly, with no hook code at all. I found no primary source or CI log that shows this working through Gradle, so it needs one trial run.

**C. Run the real server launcher.** Loom's `ServerProductionRunTask` runs the built mod jar plus the `productionRuntimeMods` (Fabric API) on "the same server launcher that you download from the Fabric website" ([docs: production run tasks][docs-prodrun], [ServerProductionRunTask.java][loom-prodserver]). Only shipped code is on the classpath, so it is the truest check for a side crash. It still needs A or B to stop, an `eula.txt` in its run directory (`run/` by default, [AbstractProductionRunTask.java L130][loom-prod]), and the same proof step. No workflow I found uses it this way.

### How to prove "Done"

After the task ends, in the same job:

```bash
log=run/logs/latest.log        # <run dir>/logs/latest.log
grep -Eq 'Done \([0-9.]+s\)!' "$log"            # the server finished starting
if [ -d run/crash-reports ]; then exit 1; fi    # nothing crashed after that
```

With way A the hook can also log its own line just before `halt`, and the job can grep for that line; it proves the server ticked 50 times after "Done". The `Done (...)! For help, type "help"` text is taken from real 26.4 logs ([log][run-api-server]). Give the job and the step a `timeout-minutes` so a hung server fails fast.

The EULA: a normal server run only starts with `eula=true` in `eula.txt`. Loom's `eula = true` setting writes that file for the client game test run directory only ([FabricApiTesting.java L135-L146][loom-testing]), so the boot job must write its own, as Fabric API's workflow does. Writing it is agreeing to the [Minecraft EULA](https://aka.ms/MinecraftEULA); that is the owner's call.

### Gradle sketch (way A, dev run)

```groovy
loom {
	runs {
		serverSmoke {
			inherit server
			vmArg "-Dbikemod.smoke"
			runDir "build/run/serverSmoke"
			// source: a source set that holds the hook and depends on main only (to be designed)
		}
	}
}
```

`inherit`, `vmArg`, `runDir` and `source` are the calls Fabric API 26.4 and Loom's own test project use ([root-testing.gradle L57-L82][api-roottesting], [Loom test project][loom-runconfigs]).

## 3. Client game tests, headless

### What the Fabric docs' reference workflow does

The docs tell you to register a production run task and call it from a new job ([docs page L135-L146][docs-testing]):

```groovy
tasks.register("runProductionClientGameTest", net.fabricmc.loom.task.prod.ClientProductionRunTask) {
	jvmArgs.add("-Dfabric.client.gametest")
	useXVFB = true
}
```

```yaml
client_game_test:
  runs-on: ubuntu-24.04
  steps:
    - uses: actions/checkout@v4
    - uses: actions/setup-java@v4
      with:
        distribution: temurin
        java-version: 25
    - run: sudo apt-get update
    - run: sudo apt-get install -y mesa-vulkan-drivers
    - run: ./gradlew runProductionClientGameTest
    - if: ${{ !cancelled() }}
      uses: actions/upload-artifact@v4
      with:
        path: build/run/clientGameTest/screenshots
```

([docs reference build.gradle L45-L53][docs-build], [docs workflow L101-L124][docs-wf])

So, for a display and rendering: **Xvfb** (a virtual X display, through `xvfb-run`) and **Mesa's software Vulkan driver** from the `mesa-vulkan-drivers` package.

### Why not to copy it as written

Read against the docs repo's own CI run, the reference workflow does not do what it says:

1. **It runs no tests from the `gametest` source set.** A production run task loads the main mod jar and `productionRuntimeMods` only ([AbstractProductionRunTask.java L132-L141][loom-prod]). In the docs' own run the mod list shows `example-mod` but not `example-mod-test`, and the client starts and stops in 18 seconds without making a world ([log][run-docs-client]). The same repo's `build` job does load `example-mod-test` for server game tests ([log][run-docs-mod]).
2. **The screenshot path is wrong for that task.** A production task's run directory is `run/` ([AbstractProductionRunTask.java L130][loom-prod]), but the workflow uploads `build/run/clientGameTest/screenshots`. The docs' own run warns `No files were found with the provided path` ([log][run-docs-client]). Fabric Loader's workflow, which also uses a production task, uploads `.../run/screenshots` ([loader build.yml][loader-wf]).
3. **Its warning names a property I could not find.** The page says to add `-Dfabric.client.gametest.disableNetworkSynchronizer=true` if tests fail on Actions ([docs page L141][docs-testing]). That string does not appear in the 26.4 client game test module ([TestSystemProperties.java][api-testprops]).

### What works: the dev run task, as Fabric API does it

`configureTests` also creates a `clientGameTest` run that inherits the `client` run, sets `-Dfabric.client.gametest`, uses the run directory `build/run/clientGameTest` and the `gametest` source set, and is not hooked to `check` ([FabricApiTesting.java L105-L147][loom-testing]). Its task is `runClientGameTest`.

- **Display.** Every Loom client run task wraps itself in `xvfb-run --auto-servernum` and adds `-Drenderpearl.vulkan.allowcpudevice=true` when the `CI` environment variable is set, the OS is Linux, the run is a client run, and `xvfb-run --help` works ([AbstractRunTask.java L180-L187 and L277-L310][loom-abstractrun], [XVFBExistsValueSource.java][loom-xvfb]). GitHub always sets `CI=true` ([variables reference][gh-vars]). `xvfb` is preinstalled on the `ubuntu-24.04` image ([image readme][img]). So the workflow needs no display step at all. A real failure log (Fabric API on 26.3, Loom 1.19.4) shows the wrap: `Process 'command 'xvfb-run'' finished with non-zero exit value 1` at `AbstractRunTask.execWithXvfb` ([log][run-api-fail-client]).
- **Rendering.** On 26.4 the client logs `Using graphics backend Vulkan, using drivers: 1.4.318 llvmpipe Mesa 25.2.8` on the runner ([log][run-api-client]). The driver comes from `mesa-vulkan-drivers`, which is not preinstalled: the apt log says `Selecting previously unselected package` ([log][run-api-client]). Fabric API's job installs that one package and has no display or OpenGL step ([build.yml L40-L65][api-wf]). Fabric API runs a matrix of `opengl` and `vulkan` by writing `preferredGraphicsBackend` into `options.txt`; on 26.4 the `opengl` leg's log also says `Using graphics backend Vulkan` ([log][run-api-client-gl]), so I would not build on that switch.
- **Lifecycle.** Tests run one after another on a test thread; when all are done the game closes ([package-info][api-client-pkg]). The game starts the tests on the first client tick with no loading overlay ([lifecycle MinecraftMixin.java][api-client-lifecycle]).
- **Failure.** A thrown exception stops the client, is logged as `Client gametests failed with an exception`, and is rethrown out of the client's main loop ([ThreadingImpl.java L131-L152][api-threading], [threading MinecraftMixin.java L48-L64][api-client-threadmixin]). Loader then logs `Minecraft has crashed!` and exits 1; Gradle reports `> Task :runClientGametest FAILED` ([log][run-api-fail-client]).

### How a client connects to a dedicated server inside a test

```java
try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
	try (TestDedicatedServerConnection connection = server.connect()) {
		connection.waitForChunksRender();
		context.takeScreenshot("server_in_game");
	}
}
```

([Fabric API's own test, L169-L172][api-clienttest])

- `createServer()` writes a `server.properties` in the run directory and calls `net.minecraft.server.Main.main` on a new thread **in the client's JVM**; the API calls it an "in-process dedicated server" ([DedicatedServerImplUtil.java L73-L92 and L99-L111][api-dedicated], [TestDedicatedServerContext.java L22-L28][api-dedicatedctx]).
- Defaults: `online-mode=false` so the test client can join without an account, `spawn-protection=0`, `max-players=1`, and the client is added to the whitelist ([DedicatedServerImplUtil.java L45-L62][api-dedicated], [package-info "Dedicated server properties"][api-client-pkg]).
- It needs the EULA accepted in `eula.txt`; `configureTests { eula = true }` writes it into the client test run directory ([TestDedicatedServerContext.java L26-L28][api-dedicatedctx], [FabricApiTesting.java L135-L146][loom-testing]).
- `connect()` joins the client; closing the connection disconnects, closing the context stops the server. A test must end on the title screen with no server running, or the runner throws ([FabricClientGameTestRunner.java L103-L121][api-clientrunner]).
- In Fabric API's 26.4 run one such cycle (start, `Done (0.199s)!`, join from `127.0.0.1`, screenshots, stop) took about 11 seconds ([log][run-api-client]).

The docs' example class carries `@SuppressWarnings("UnstableApiUsage")` ([example][docs-clienttest]): the client game test API is still marked unstable.

### Screenshots as artifacts

`context.takeScreenshot(name)` saves into `<game dir>/screenshots` unless the test picks another directory ([ClientGameTestContextImpl.java L440][api-ctximpl]). For `runClientGameTest` that is `build/run/clientGameTest/screenshots`. Names get a counter prefix so they sort in order ([TestScreenshotCommonOptions.java][api-shotopts]). Loom deletes the run directory before each run by default (`clearRunDirectory`, [FabricApiTesting.java L126-L133][loom-testing]).

Upload them whether the run passed or failed. Fabric API uses `if: always()`; the docs use `if: ${{ !cancelled() }}`. `actions/upload-artifact` warns but passes when the path is empty unless `if-no-files-found: error` is set; artifacts live 90 days unless `retention-days` says less; artifact names must be unique in a run ([upload-artifact README][ua]). Setting `if-no-files-found: error` on a passing run would have caught the docs' wrong path. The game log (`build/run/clientGameTest/logs`) and `crash-reports` are worth uploading with them.

### How long a run takes

All on GitHub's standard `ubuntu-24.04` runner (4 CPUs, 16 GB for public repos, [runner table][gh-runners]), with **no Gradle cache** in any of these workflows.

| Project, game version | Job | Whole job | Gradle step | Notes |
| --- | --- | --- | --- | --- |
| Docs reference mod, 26.3 ([run][run-docs]) | `mod` (`./gradlew build`) | 2m14s | 1m44s | 4 server game tests in 1.7 s; `runGameTest` task about 11 s |
| Docs reference mod, 26.3 ([run][run-docs]) | `client_game_test` | 1m41s | 1m20s | client process 18 s, but it ran no tests |
| Docs reference mod, 26.4 port ([run][run-docs-264]) | `client_game_test` | 1m54s | 1m30s | same task, same caveat; the run's `mod` job failed, which I did not look into |
| Fabric API, 26.4 ([run][run-api]) | `server_test` | 2m51s | 2m38s | boot test about 25 s; 114 game tests in 8.5 s |
| Fabric API, 26.4 ([run][run-api]) | `client_test (vulkan)` | 6m32s | 6m00s | client process 3m19s; first world joined 25 s after the task began |
| Fabric API, 26.4 ([run][run-api]) | `build` | 7m24s | 7m02s | about 50 modules |
| Fabric API, 26.4, day before ([run][run-api-2]) | `client_test` | 8m04s and 12m01s | | same suite; shows the spread between runs |

Reading it for bikemod (an estimate, not a measurement): set-up, downloads and compile cost about a minute without a cache; the client reaches a world about 25 seconds after it starts; each dedicated-server cycle adds about 10 seconds; `apt-get` adds 10 to 40 seconds. A client job with a few tests should take 2 to 3 minutes, the build job about 2 minutes, the boot job under 2. In parallel the suite should finish in 3 to 4 minutes. I found no small mod on 26.x with real client tests in CI to check this against.

## 4. Caching

### What `gradle/actions/setup-gradle` covers

- It saves and restores the Gradle user home: "the `caches` and `notifications` directories", wrapper distributions, downloaded dependencies and the local build cache ([setup-gradle.md, "Caching build state between Jobs" and L353][ga-docs]).
- Loom's user cache is `<Gradle user home>/caches/fabric-loom` ([LoomFilesBaseImpl.java L49-L51][loom-files]). It holds the Minecraft jars per version, the global `minecraftMaven` repository and the client assets ([L100-L102][loom-files], [DownloadAssetsTask.java L94][loom-assets]). It sits inside `caches`, so the action's cache takes it along.
- It validates the Gradle wrapper jar on every run by default (`validate-wrappers: true`), so a separate `wrapper-validation` step is not needed ([setup-gradle.md, "Gradle Wrapper validation"][ga-docs], [wrapper-validation.md][ga-wrapper]).
- It adds a job summary of the Gradle builds and cache use ([action.yml][ga-action]).

### What it does not cover

- **Pull request runs never write.** The cache is written only by jobs on the default branch; other refs read only ([setup-gradle.md L159][ga-docs]; the input's default is `github.ref_name != default_branch`, [action.yml L26-L31][ga-action]). GitHub's own rule is the reason: a cache made by a pull request run is scoped to its merge ref and no other run can read it ([dependency caching, "Restrictions for accessing a cache"][gh-cache]). **So the CI workflow must also run on `push` to `main`**, or no cache is ever written. That run also re-tests each squash merge.
- **The project directory.** Loom's project cache `.gradle/loom-cache` (natives, the local `minecraftMaven`, [LoomFilesBaseImpl.java L54-L107][loom-files]), `build/`, and the run directories are not in the Gradle user home and are not cached.
- **The apt package and the JDK.** `mesa-vulkan-drivers` is installed on every run (5 to 20 seconds in the logs). Java 25 is already on the runner image ([image readme][img]).
- **Sharing between jobs.** Each job restores the newest entry for its own job id first, then any entry for the same OS ([setup-gradle.md, "Finding a matching cache entry"][ga-docs]). The build job never downloads client assets, so the client job's entry is the one that holds them.

### Licence and provider

Since v6 the default "enhanced" cache provider is a closed-source component under Gradle's terms of use. It is free for public repositories. `cache-provider: basic` switches to an MIT-licensed provider that works like `setup-java`'s `cache: gradle`: one key hashed from the build files, no restore keys, so any build file change starts from an empty cache ([DISTRIBUTION.md][ga-dist], [setup-gradle.md, "Basic Caching"][ga-docs]). Do not use `setup-java`'s `cache: gradle` or `actions/cache` on the Gradle user home alongside it ([setup-gradle.md, "Incompatibility with other caching mechanisms"][ga-docs]).

### Limits and trust

A repository gets 10 GB of cache by default and entries unused for 7 days are removed ([dependency caching, "Usage limits and eviction policy"][gh-cache]). Anyone who can open a pull request can read caches from the base branch, so nothing secret may land in a cached path ([same page][gh-cache]).

### How much it saves

None of the measured workflows cache, and a small mod still builds in under two minutes. From the docs run, the cold cost before the first task is roughly: 8 s to download Gradle, 15 s to resolve plugins, 20 to 30 s of Loom set-up and asset download ([log][run-docs-client]). Expect a cache to save 30 to 60 seconds per job. Not measured.

## 5. Security defaults

**Pin actions by full commit SHA.** GitHub: pin actions to a full-length commit SHA, which guards against a backdoor being slipped in behind a tag; pin to a tag only if you trust the creator, since a tag can be moved or deleted; check the SHA is from the action's own repository and not a fork ([secure use, "Using third-party actions"][gh-secure]). The repository setting "Require actions to be pinned to a full-length commit SHA" enforces it, including for GitHub's own actions ([Actions settings][gh-actions-settings]). Dependabot version updates keep pinned actions current ([secure use][gh-secure]). The map already plans automated dependency update pull requests.

**A newer choice: workflow lockfiles.** GitHub's docs now describe `.github/workflows/actions.lock`, made by the `gh actions-lock` CLI extension, which pins every action and its nested actions and which GitHub calls stronger than SHA pinning ([lockfile concept][gh-lock]). The how-to pages carry a "GitHub Enterprise Cloud" product tag ([how-to][gh-lock-howto]), and the extension is at v0.5.1. I could not confirm it works for a personal public repository, so SHA pinning is the safe default today.

**Least-privilege `permissions`.** Set `permissions: contents: read` at the top of the workflow; GitHub says to give the token the least access needed ([GITHUB_TOKEN][gh-token]). New personal repositories already default the token to read-only `contents` and `packages`, and do not let workflows create or approve pull requests ([Actions settings, "Setting the permissions of the GITHUB_TOKEN"][gh-actions-settings]). The test workflow needs nothing more. Set `persist-credentials: false` on checkout since no step pushes ([checkout action.yml][checkout-action]).

**Wrapper validation.** Done by `setup-gradle` by default (section 4). Without `setup-gradle`, add `gradle/actions/wrapper-validation` after checkout and before any Gradle call, as the example mod does ([example workflow][ex-wf], [wrapper-validation.md][ga-wrapper]).

**Pull requests from forks.** What GitHub does on its own for the `pull_request` trigger: no secrets but `GITHUB_TOKEN` are passed, the token is read-only, and first-time contributors need a maintainer's approval before workflows run ([events: pull request events for forked repositories][gh-events-forks], [Actions settings][gh-actions-settings]). **Dependabot pull requests are treated as fork pull requests** ([same][gh-events-forks]), so the test workflow must pass with no secrets and a read-only token. It does: no tier needs either.

What must not run on fork pull requests:

- Any job that uses a secret or a write token: the release and publish jobs (Modrinth token, GitHub Release), anything that pushes or comments.
- Any `pull_request_target` or `workflow_run` workflow that checks out and runs the pull request's code. These run with the base repository's token and secrets; building fork code there is the "pwn request" hole ([securely using pull_request_target][gh-prt], [secure use, "Mitigating the risks of untrusted code checkout"][gh-secure]). The simplest rule for bikemod: never use `pull_request_target`.
- Cache writes. Already off for pull request runs (section 4).
- Self-hosted runners. None are planned; GitHub warns that fork code would run on them ([Actions settings][gh-actions-settings]).

Script injection: do not paste `${{ github.event.* }}` text such as pull request titles into `run:` scripts; pass it through an environment variable ([secure use, "Good practices for mitigating script injection attacks"][gh-secure]). This matters for the later release-notes job, not for the test jobs.

## 6. Required checks and branch protection

### Rulesets or classic branch protection

Use a **repository ruleset**. Rulesets are available on public repositories on the Free plan; several can stack; anyone with read access can see them; their state can be switched without deleting them ([about rulesets][gh-rulesets]). A ruleset applies to everyone but the actors put on its bypass list, and that list can be left empty ([creating rulesets][gh-rulesets-create]). Classic branch protection exempts admins unless "Do not allow bypassing the above settings" is ticked ([about protected branches][gh-protected]). Either way the owner can still edit or disable the rule; that is the only way round it, and it shows in the settings.

Today the repository has no ruleset and no branch protection; merge commits, rebase merges and squash merges are all allowed; auto-merge is off; the squash commit title setting is `COMMIT_OR_PR_TITLE` (read with `gh api repos/r4stered/bikemod`, 2026-12-10).

### The rules

| Rule | Setting | Why |
| --- | --- | --- |
| Require a pull request | 0 approvals; allowed merge method: squash only | "The pull request doesn't necessarily have to be approved, but it must be opened"; the rule can also fix the merge method ([available rules][gh-rules]). With one human there is nobody to approve. |
| Require status checks | the CI job names, source "GitHub Actions" | "all required status checks must pass before collaborators can merge" ([available rules][gh-rules]). Naming the app as the source stops any other token with write access from posting a fake green status ([same][gh-rules]). |
| Block force pushes, restrict deletions | on | Protects history on `main`. |
| Require linear history | optional | Squash-only already gives it. |

"Strict" status checks (branch must be up to date with `main` before merging) is a real choice: it means fewer bad merges but a re-run after every other merge ([available rules, strict and loose table][gh-rules]). With agents opening pull requests in parallel, loose checks plus the CI run on each push to `main` is the cheaper pair; strict is the safer one. A merge queue would give both, but merge queues are only for organization-owned repositories ([merge queue][gh-mq]).

### Naming the required checks

- A required check is matched by its name, which for a workflow job is the job's name as shown in the pull request's checks list (how matrix jobs are named there I did not confirm from a docs line). In the settings page a check can only be picked once it has run in the repository in the past seven days ([troubleshooting][gh-checks]), so the workflow has to land and run before the ruleset can name its jobs there.
- A check only counts if its workflow was started by `push`, `pull_request` or a few other events; a manual `workflow_dispatch` run does not satisfy it ([troubleshooting, "Checks from some workflow jobs are not evaluated"][gh-checks]).
- **Do not put `paths:` or branch filters on a required workflow.** A workflow skipped by a filter leaves its checks "Pending" and blocks the merge ([troubleshooting, "Handling skipped but required checks"][gh-checks]). A docs-only pull request therefore runs the whole suite, which fits "every pull request runs the whole suite".
- A job skipped by an `if:` reports success, and a job that `needs` a failed job is skipped and "may not block merging" ([same][gh-checks]). So required jobs should not hang off other jobs with `needs`, or should use `if: always()` and check the results.

Two shapes work:

1. **Require each tier's job** (`build`, `server-boot`, `client-game-tests`). Simple and clear in the merge box. Renaming or adding a job means editing the ruleset.
2. **Require one gate job** that `needs` all the tiers, runs with `if: always()`, and fails unless every one succeeded. The ruleset names one check forever; the list of tiers lives in the workflow file.

### What a ruleset cannot do here

A pull request can change `.github/workflows/ci.yml`, and the `pull_request` event runs the workflow file from the pull request's own merge commit ([securely using pull_request_target][gh-prt]). So a pull request can weaken the very checks that judge it. The two GitHub features that would stop this are closed to bikemod: "Require workflows to pass before merging" is set in organization settings ([available rules][gh-rules]), and "Restrict file paths" push rules are for private and internal repositories on paid plans ([about rulesets][gh-rulesets]). With agents as contributors, changes under `.github/` are the ones the owner should read by eye. A code-owner review rule cannot do it for a single owner.

### Ruleset shape

For `POST /repos/r4stered/bikemod/rulesets`. Field names are from GitHub's OpenAPI description ([`repository-rule-pull-request`, `repository-rule-required-status-checks`, `repository-ruleset-bypass-actor`][gh-openapi]). `15368` is the id of the GitHub Actions app (`gh api apps/github-actions`). Not applied; this ticket changes no settings.

```json
{
  "name": "main",
  "target": "branch",
  "enforcement": "active",
  "bypass_actors": [],
  "conditions": { "ref_name": { "include": ["~DEFAULT_BRANCH"], "exclude": [] } },
  "rules": [
    { "type": "deletion" },
    { "type": "non_fast_forward" },
    {
      "type": "pull_request",
      "parameters": {
        "required_approving_review_count": 0,
        "dismiss_stale_reviews_on_push": false,
        "require_code_owner_review": false,
        "require_last_push_approval": false,
        "required_review_thread_resolution": false,
        "allowed_merge_methods": ["squash"]
      }
    },
    {
      "type": "required_status_checks",
      "parameters": {
        "strict_required_status_checks_policy": false,
        "required_status_checks": [
          { "context": "build", "integration_id": 15368 },
          { "context": "server-boot", "integration_id": 15368 },
          { "context": "client-game-tests", "integration_id": 15368 }
        ]
      }
    }
  ]
}
```

Repository settings that go with it: allow squash merging only; turn on auto-merge if agents are to queue merges on green; set the squash commit title to the pull request title, since the map builds release notes from squash-merged pull request titles.

## Workflow sketch

One workflow, three parallel jobs, one per group of tiers. Not run anywhere yet.

```yaml
name: CI

on:
  pull_request:
  push:
    branches: [main]        # re-tests each merge and is the only run that writes the Gradle cache

permissions:
  contents: read

concurrency:
  group: ci-${{ github.event.pull_request.number || github.ref }}
  cancel-in-progress: ${{ github.event_name == 'pull_request' }}

jobs:
  # Build, linters, unit tests, server game tests.
  build:
    runs-on: ubuntu-24.04
    timeout-minutes: 15
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          persist-credentials: false
      - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
        with:
          distribution: temurin
          java-version: 25
      - uses: gradle/actions/setup-gradle@8da46b539cd8fe6ab27ca75128919a18d757604c # v6.4.1
      - run: ./gradlew build --stacktrace
      - if: ${{ !cancelled() }}
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: build-reports
          path: |
            build/reports/
            build/test-results/
            build/run/gameTest/logs/
            build/run/gameTest/crash-reports/

  # A dedicated server starts, reaches "Done", ticks, and stops.
  server-boot:
    runs-on: ubuntu-24.04
    timeout-minutes: 10
    steps:
      # checkout, setup-java, setup-gradle as above
      - run: mkdir -p build/run/serverSmoke && echo "eula=true" > build/run/serverSmoke/eula.txt
      - run: ./gradlew runServerSmoke --stacktrace
        timeout-minutes: 5
      - name: Prove the server reached Done
        run: |
          log=build/run/serverSmoke/logs/latest.log
          grep -Eq 'Done \([0-9.]+s\)!' "$log"
          if [ -d build/run/serverSmoke/crash-reports ]; then exit 1; fi
      - if: ${{ !cancelled() }}
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: server-boot-logs
          path: |
            build/run/serverSmoke/logs/
            build/run/serverSmoke/crash-reports/

  # A real client, headless, with an in-process dedicated server in the tests.
  client-game-tests:
    runs-on: ubuntu-24.04
    timeout-minutes: 20
    steps:
      # checkout, setup-java, setup-gradle as above
      - run: sudo apt-get update
      - run: sudo apt-get install -y mesa-vulkan-drivers
      - run: ./gradlew runClientGameTest --stacktrace
        timeout-minutes: 15
      - if: ${{ !cancelled() }}
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: client-game-test-screenshots
          path: build/run/clientGameTest/screenshots/
          if-no-files-found: error
      - if: ${{ !cancelled() }}
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: client-game-test-logs
          path: |
            build/run/clientGameTest/logs/
            build/run/clientGameTest/crash-reports/
```

Where each line comes from: triggers and jobs follow [Fabric API's build.yml][api-wf] and [the docs' build.yaml][docs-wf]; the `concurrency` block is modelled on the docs repo's; `mesa-vulkan-drivers` and the lack of any Xvfb step are from Fabric API's `client_test` job; the screenshot path is Loom's run directory plus the API's default; the `server-boot` job is way A from section 2 with a task name I made up.

## Notes for `docs/agents/minecraft.md`

Two lines there do not match the sources once game tests are set up through `configureTests`:

- "Every run writes to `run/logs/latest.log`": game test runs use `build/run/gameTest` and `build/run/clientGameTest` ([FabricApiTesting.java L98 and L117][loom-testing]).
- The "Dedicated server boot" row says `./gradlew runServer` goes red on a side crash. It only goes red if the process exits non-zero, it never stops by itself, and without `eula.txt` it exits 0 at once (section 2).

## Open questions

1. **Which way the boot test stops the server**, and where a halt hook would live so that it neither ships nor pulls client classes in (section 2, ways A, B, C). Way B (`echo stop | ./gradlew runServer`) and way C (production server task) need one trial run each; I found no source or log that shows them working through Gradle in CI.
2. **Vanilla exit codes.** I could not read the 26.4 game source for this ticket (mcsrc.dev asks the reader to accept the Minecraft EULA first, and there is no Gradle project to run `genSources` in). Not confirmed from source: the line in `GameTestServer` that exits with the failed-test count (confirmed from a log only); what exit code a dedicated server gives after a crash while ticking; that `Main.main` swallows start-up exceptions on 26.4 (taken from Fabric API's mixin and its comment); that the no-EULA exit is still 0 on 26.4 (Loom's test uses 1.21.4).
3. **Does a dev server run really fail on a client-only class?** The claim that the `gametest` source set has client classes on its classpath, and that a `main`-only run does not, is read from Loom's source. A prototype should plant a client reference in common code and watch which tiers go red.
4. **`mesa-vulkan-drivers`: needed or only wanted?** Both Fabric workflows install it and the 26.4 client uses it. I did not find what the client does on the runner without it (fall back to OpenGL, or fail).
5. **Client game tests through a production run.** The docs' task skips the `gametest` source set. Whether bikemod wants a second client run against the built jar (with a jar of the test mod added to `mods`) is a design choice; nothing found does it.
6. **Workflow lockfiles** (`gh actions-lock`): are they usable on a personal public repository, or Enterprise Cloud only? The docs disagree with themselves (feature flag says all of github.com; the how-to pages are tagged Enterprise Cloud).
7. **Required check shape**: each tier's job, or one gate job (section 6). And strict or loose status checks.
8. **Who guards `.github/`?** No GitHub rule open to this repository stops a pull request from editing the CI that judges it (section 6).
9. **The EULA.** `eula = true` and the boot job's `eula.txt` are the owner agreeing to the Minecraft EULA in CI. Needs the owner's yes.
10. **Cache provider**: the default closed-source "enhanced" cache (free for public repositories) or `cache-provider: basic`.
11. **Real timings for bikemod.** The 3 to 4 minute figure is an estimate from other projects' logs. I did not confirm that a pull request author cannot approve their own pull request from a docs line; the ruleset above does not depend on it.

[api-props]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/gradle.properties
[api-libs]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/gradle/libs.versions.toml#L5
[api-wf]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/.github/workflows/build.yml
[api-roottesting]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/groovy/fabric-api.root-testing.gradle#L57-L82
[api-mainmixin]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-gametest-api-v1/src/main/java/net/fabricmc/fabric/mixin/gametest/server/MainMixin.java#L32-L56
[api-gtrunner]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-gametest-api-v1/src/main/java/net/fabricmc/fabric/impl/gametest/FabricGameTestRunner.java#L46-L62
[api-gtprops]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-gametest-api-v1/src/main/java/net/fabricmc/fabric/impl/gametest/GameTestSystemProperties.java#L19-L39
[api-autotest]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-api-base/src/testmod/java/net/fabricmc/fabric/test/base/FabricApiAutoTestServer.java#L24-L40
[api-testprops]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/impl/client/gametest/TestSystemProperties.java
[api-client-pkg]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/api/client/gametest/v1/package-info.java
[api-client-lifecycle]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/mixin/client/gametest/lifecycle/MinecraftMixin.java
[api-threading]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/impl/client/gametest/threading/ThreadingImpl.java#L131-L152
[api-client-threadmixin]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/mixin/client/gametest/threading/MinecraftMixin.java#L48-L64
[api-clienttest]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/testmodClient/java/net/fabricmc/fabric/test/client/gametest/ClientGameTestTest.java#L169-L184
[api-dedicated]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/impl/client/gametest/util/DedicatedServerImplUtil.java#L45-L111
[api-dedicatedctx]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/api/client/gametest/v1/context/TestDedicatedServerContext.java#L21-L47
[api-clientrunner]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/impl/client/gametest/FabricClientGameTestRunner.java#L103-L121
[api-ctximpl]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/impl/client/gametest/context/ClientGameTestContextImpl.java#L440
[api-shotopts]: https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/api/client/gametest/v1/screenshot/TestScreenshotCommonOptions.java
[loom-testing]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/configuration/fabricapi/FabricApiTesting.java#L66-L148
[loom-settings]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/api/fabricapi/GameTestSettings.java
[loom-abstract]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/configuration/fabricapi/FabricApiAbstractSourceSet.java#L46-L104
[loom-abstractrun]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/task/AbstractRunTask.java#L180-L310
[loom-xvfb]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/util/XVFBExistsValueSource.java
[loom-rungame]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/task/RunGameTask.java#L37-L45
[loom-prod]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/task/prod/AbstractProductionRunTask.java#L126-L161
[loom-prodserver]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/task/prod/ServerProductionRunTask.java
[loom-runconfigtest]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/test/groovy/net/fabricmc/loom/test/integration/RunConfigTest.groovy#L239-L263
[loom-runconfigs]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/test/resources/projects/runconfigs/build.gradle
[loom-files]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/extension/LoomFilesBaseImpl.java#L48-L113
[loom-assets]: https://github.com/FabricMC/fabric-loom/blob/05638474fe36de8d2d318c44c32a2feebe5952fb/src/main/java/net/fabricmc/loom/task/DownloadAssetsTask.java#L94
[loader-base]: https://github.com/FabricMC/fabric-loader/blob/cb9523bc29ef775c50b6aef5e43bc56927cd8e67/src/main/java/net/fabricmc/loader/impl/launch/FabricLauncherBase.java#L87-L100
[loader-gui]: https://github.com/FabricMC/fabric-loader/blob/cb9523bc29ef775c50b6aef5e43bc56927cd8e67/src/main/java/net/fabricmc/loader/impl/gui/FabricGuiEntry.java#L123-L166
[loader-wf]: https://github.com/FabricMC/fabric-loader/blob/cb9523bc29ef775c50b6aef5e43bc56927cd8e67/.github/workflows/build.yml
[docs-testing]: https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/automatic-testing.md
[docs-build]: https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/latest/build.gradle#L1-L54
[docs-rootbuild]: https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/build.gradle#L39
[docs-wf]: https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/.github/workflows/build.yaml#L76-L124
[docs-loom-api]: https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loom/fabric-api.md#tests
[docs-prodrun]: https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loom/production-run-tasks.md
[docs-clienttest]: https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/reference/latest/src/gametest/java/com/example/docs/ExampleModClientGameTest.java
[ex-wf]: https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/.github/workflows/build.yml
[mc-md]: ../agents/minecraft.md
[img]: https://github.com/actions/runner-images/blob/ab6736e9343b4ca60ed9b56f1b08e19b70508e2b/images/ubuntu/Ubuntu2404-Readme.md
[ua]: https://github.com/actions/upload-artifact/blob/cf430e030ddbb5b0abf93d22962f4752f3646cd9/README.md
[checkout-action]: https://github.com/actions/checkout/blob/3d3c42e5aac5ba805825da76410c181273ba90b1/action.yml#L52-L54
[ga-docs]: https://github.com/gradle/actions/blob/8da46b539cd8fe6ab27ca75128919a18d757604c/docs/setup-gradle.md
[ga-action]: https://github.com/gradle/actions/blob/8da46b539cd8fe6ab27ca75128919a18d757604c/setup-gradle/action.yml
[ga-wrapper]: https://github.com/gradle/actions/blob/8da46b539cd8fe6ab27ca75128919a18d757604c/docs/wrapper-validation.md
[ga-dist]: https://github.com/gradle/actions/blob/8da46b539cd8fe6ab27ca75128919a18d757604c/DISTRIBUTION.md
[gh-secure]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/reference/security/secure-use.md
[gh-prt]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/reference/security/securely-using-pull_request_target.md
[gh-token]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/tutorials/authenticate-with-github_token.md
[gh-events-forks]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/data/reusables/developer-site/pull_request_forked_repos_link.md
[gh-actions-settings]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/managing-your-repositorys-settings-and-features/enabling-features-for-your-repository/managing-github-actions-settings-for-a-repository.md
[gh-lock]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/concepts/security/workflow-dependency-lockfiles.md
[gh-lock-howto]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/how-tos/secure-your-work/lock-workflow-dependencies.md
[gh-cache]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/reference/workflows-and-actions/dependency-caching.md
[gh-vars]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/reference/workflows-and-actions/variables.md
[gh-runners]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/data/reusables/actions/supported-github-runners.md
[gh-rulesets]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets.md
[gh-rulesets-create]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/creating-rulesets-for-a-repository.md
[gh-rules]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets.md
[gh-protected]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches.md
[gh-checks]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks.md
[gh-mq]: https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/configuring-branches-and-merges-in-your-repository/configuring-pull-request-merges/managing-a-merge-queue.md
[gh-openapi]: https://github.com/github/rest-api-description/blob/96e7bb2a6ec9eef6ca66235fe2fd6cc19d438f39/descriptions/api.github.com/api.github.com.yaml
[run-api]: https://github.com/FabricMC/fabric/actions/runs/48307506546
[run-api-2]: https://github.com/FabricMC/fabric/actions/runs/48101768743
[run-api-server]: https://github.com/FabricMC/fabric/actions/runs/48307506546/job/148315681397
[run-api-client]: https://github.com/FabricMC/fabric/actions/runs/48307506546/job/148315681416
[run-api-client-gl]: https://github.com/FabricMC/fabric/actions/runs/48307506546/job/148315681556
[run-api-fail-server]: https://github.com/FabricMC/fabric/actions/runs/47676880883/job/146168625837
[run-api-fail-client]: https://github.com/FabricMC/fabric/actions/runs/45200172772/job/137781262382
[run-docs]: https://github.com/FabricMC/fabric-docs/actions/runs/47738687120
[run-docs-mod]: https://github.com/FabricMC/fabric-docs/actions/runs/47738687120/job/146364716638
[run-docs-client]: https://github.com/FabricMC/fabric-docs/actions/runs/47738687120/job/146364716926
[run-docs-264]: https://github.com/FabricMC/fabric-docs/actions/runs/48227326266/job/148042195540
