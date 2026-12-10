# Strictness stack for a Loom project

Research for [#6](https://github.com/r4stered/bikemod/issues/6). Checked on 2026-12-10.

## Summary

The whole stack works on a Loom build of the current game. A scratch clone of `fabric-example-mod`, moved to Minecraft 26.4 and given four source sets (`main`, `client`, `test`, `gametest`), an entity, an item, a payload, a codec and three mixins, passes `./gradlew spotlessCheck build` with every tool below switched on as a build-breaking error. That run includes the unit test and the server game tests.

Recommended stack:

| Job | Tool | Setting |
| --- | --- | --- |
| Format Java | Spotless 8.12.0 with google-java-format 2.0.0 | default Google style |
| Format the build scripts | Spotless `kotlinGradle` with ktfmt 0.65.1 | `kotlinlangStyle()` |
| Format hand-written JSON | Spotless `json` with Gson | 2 spaces, generated folders left out |
| Other text (Markdown, YAML, properties) | Spotless generic steps | trim trailing space, end with a newline; no real formatter |
| javac | `-Xlint:all -Werror` | no lint switched off |
| Static analysis | Error Prone 2.53.0 through `net.ltgt.errorprone` 5.2.0 | default checks plus all suggestions; `-Werror` turns every warning into an error |
| Null checking | NullAway 0.14.4 through `net.ltgt.nullaway` 3.3.0 | `onlyNullMarked`, JSpecify mode with the experimental features, `RequireExplicitNullMarking` as an error |
| Workflows | actionlint 1.7.12 and zizmor 1.33.1 | own CI job, zizmor in `pedantic` persona and failing the job |
| Left out | Checkstyle, PMD, SpotBugs | each one gave false alarms on normal mod code and little that the stack above does not already catch |

Five things break and need a fix in the build file. All five are in the snippet under [The build file](#the-build-file):

1. Guava (a Minecraft library) uses Error Prone's annotations, but the game does not ship them. Once Error Prone is on, javac's `classfile` lint warns about them and `-Werror` fails the build. Fix: add `error_prone_annotations` as `compileOnly` to every source set.
2. Error Prone's `UnusedMethod` and `UnusedVariable` flag mixin handlers, because only Mixin calls them. Fix: two Error Prone options that name the mixin injector annotations.
3. NullAway flags every `@Shadow` field as "not initialized". Fix: `ExcludedFieldAnnotations=org.spongepowered.asm.mixin.Shadow`.
4. The Error Prone plugin does not see Loom's `gametest` source set as test code. Fix: set `compilingTestOnlyCode` on `compileGametestJava`.
5. palantir-java-format cannot parse Java 22+ unnamed patterns (`_`). Fix: use google-java-format.

Two findings change the question itself:

- Minecraft is not unannotated. Every package of Minecraft 26.4 and of Fabric API 0.169.3+26.4 is JSpecify `@NullMarked`, and NullAway reads that. Passing `null` to a Minecraft method, or using a `@Nullable` Minecraft return value without a check, is a compile error in the mod.
- Loom no longer adds the Mixin annotation processor. A 26.4 build has no annotation processor at all until Error Prone is added, so there is nothing for Error Prone to clash with.

## Versions and method

| Thing | Version | Source |
| --- | --- | --- |
| Minecraft | 26.4, released 2026-12-08 | [Mojang version manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) |
| JDK the game needs | 25 (`javaVersion.majorVersion`) | [26.4 version file](https://piston-meta.mojang.com/v1/packages/3a6156214e8e872d28b5b9e8a0ec6d668db7508c/26.4.json) |
| JDK used | Temurin 25.0.5.1, for the Gradle daemon and for javac | fetched by Gradle's toolchain support |
| Fabric API | 0.169.3+26.4 | [Fabric maven](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml) |
| Fabric Loader | 0.20.1 | [26.4 post](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/_posts/2026-12-08-264.md?plain=1#L14) |
| Loom | 1.19.7 | Fabric says "Loom 1.19" for 26.4 ([same post](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/_posts/2026-12-08-264.md?plain=1#L14)); Fabric API's 26.4 branch pins [1.19.7](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/gradle/libs.versions.toml#L5) |
| Gradle | 9.8.2 | wrapper of [`fabric-example-mod`](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/gradle/wrapper/gradle-wrapper.properties) |
| Spotless Gradle plugin | 8.12.0 | [changelog](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/CHANGES.md) |
| google-java-format | 2.0.0 | [release](https://github.com/google/google-java-format/releases/tag/v2.0.0) |
| palantir-java-format | 2.103.0 | [tag](https://github.com/palantir/palantir-java-format/tree/2.103.0) |
| ktfmt | 0.65.1 | [release](https://github.com/facebook/ktfmt/releases/tag/v0.65.1) |
| Error Prone | 2.53.0 | [release](https://github.com/google/error-prone/releases/tag/v2.53.0) |
| `net.ltgt.errorprone` | 5.2.0 | [README](https://github.com/tbroyer/gradle-errorprone-plugin/blob/6bb46a14f0b6e97b2315aa44dc31e1776255f620/README.md) |
| NullAway | 0.14.4 | [release](https://github.com/uber/NullAway/releases/tag/v0.14.4) |
| `net.ltgt.nullaway` | 3.3.0 | [README](https://github.com/tbroyer/gradle-nullaway-plugin/blob/d3c7aa60888d9b4db35ccd1a2cbf3857946dc098/README.md) |
| JSpecify | 1.0.1, shipped by the game | library list in the [26.4 version file](https://piston-meta.mojang.com/v1/packages/3a6156214e8e872d28b5b9e8a0ec6d668db7508c/26.4.json) |
| Checkstyle, PMD, SpotBugs | 14.5.0, 7.30.0, 4.10.5 (plugin 6.5.15) | release pages |
| actionlint | 1.7.12 | [release](https://github.com/rhysd/actionlint/releases/tag/v1.7.12) |
| zizmor | 1.33.1, action v0.9.2 | [release](https://github.com/zizmorcore/zizmor/releases/tag/v1.33.1) |

`fabric-example-mod` still says 26.3 on its newest branch ([`gradle.properties`](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/gradle.properties)); it has no 26.4 branch yet. The scratch build moved it to 26.4 by hand.

Each claim below is marked **ran** (I built or ran it in the scratch project) or **read** (taken from the tool's own source or docs). The scratch project ran on Windows 11. CI will run on Linux; every tool here except actionlint and zizmor runs on the JVM, but nothing was run on Linux.

One setup fact every tool depends on: Loom 1.19 is itself compiled for Java 25 ([`build.gradle`](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/build.gradle#L187-L193), read), so the Gradle daemon must run on JDK 25, not only the compiler. With JDK 21 on `PATH` the build still works if `gradle/gradle-daemon-jvm.properties` asks for 25 and the foojay resolver plugin is in `settings.gradle.kts` (ran). So the formatter and Error Prone both run on JDK 25.

## Formatter

**Use Spotless with google-java-format 2.0.0.**

- **It supports the JDK.** google-java-format's lowest supported Java version is 21 ([README](https://github.com/google/google-java-format/blob/246202f548df50e63159e95912d42ddb5411a93a/README.md?plain=1#L22-L24), read). Spotless needs JRE 17+ and Gradle 7.3+ ([README](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/README.md?plain=1#L166), read). On the JDK 25 daemon it formatted pattern `switch`, `case null, default`, record patterns, unnamed patterns (`_`) and `///` Markdown comments with no extra JVM flags (ran).
- **palantir-java-format fails on Java 25 code.** Version 2.103.0 ran on the JDK 25 daemon for plain code, but on `o instanceof Point(int x, _)` Spotless stopped with `palantir-java-format error: expected token: '_'; generated ) instead` (ran). Its README only claims [Java 21 support](https://github.com/palantir/palantir-java-format/blob/2.103.0/README.md#java-21-support) (read).
- **The old reason to pick Palantir is gone.** google-java-format 2.0.0 has a new layout engine that keeps a lambda on the line of its call, and it can change the 100-column limit ([release notes](https://github.com/google/google-java-format/releases/tag/v2.0.0), read). Spotless 8.11.0 made 2.0.0 its default and added `maxLineLength(int)` and `cleanup(false)` ([changelog](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/CHANGES.md), read).
- **Style.** Default Google style is 2 spaces and 100 columns. `.aosp()` gives 4 spaces ([README](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/README.md?plain=1#L444-L453), read). Fabric's own code uses tabs, kept by Checkstyle and not by a formatter ([`fabric-api.lint.gradle`](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/groovy/fabric-api.lint.gradle), read); no auto-formatter here gives that style.
- **Annotations.** google-java-format left `private @Nullable Entity vehicle;` and `@Shadow private Level level;` as written (ran). Do not add Spotless's `formatAnnotations()`: it treats Mixin's `@Unique` as a type annotation, which gave uneven output with Palantir (ran).
- **One command, checked in CI.** `./gradlew spotlessApply` fixes; `spotlessCheck` fails the build and is part of `check` by default ([README](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/README.md?plain=1#L2147), read; ran: `build` ran `spotlessCheck`). Spotless offers a git hook but does not need one ([README](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/README.md?plain=1#L172-L184), read).

What else to format:

| Files | Verdict | Why |
| --- | --- | --- |
| `*.gradle.kts` | Yes: `kotlinGradle { ktfmt("0.65.1").kotlinlangStyle() }` | Ran. It reformatted the build file (line wraps, trailing commas) and the result still builds. |
| Hand-written JSON (`fabric.mod.json`, mixin configs) | Yes: `gson().indentWithSpaces(2)`, with `targetExclude("src/**/generated/**")` | Ran. It turns the template's tabs into 2 spaces and puts each array item on its own line. The `${version}` placeholder is untouched. Fabric API does the same for its lang files ([`fabric-api.lint.gradle`](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/groovy/fabric-api.lint.gradle#L24-L28), read). |
| `gradle/libs.versions.toml`, if one exists | Yes: `toml { versionCatalog() }` | Ran. It sorts the keys and evens out spacing. |
| Workflow YAML | No formatter. Whitespace steps only. | Ran. Spotless's built-in YAML step (Jackson) deleted every comment, quoted every string and rewrote `on: [pull_request, push]` as a block list. The other choice, Prettier, needs Node and npm on every machine and in CI ([README](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/README.md?plain=1#L1633-L1635), read). actionlint and zizmor check these files instead. |
| Markdown | No formatter. Whitespace steps only. | Ran. With default settings Flexmark broke the YAML front matter of a skill file (it turned the closing `---` into a long rule). With `.extensions("YamlFrontMatter")` the front matter survived, but it still pads every table cell to the widest cell, which made 200-column lines in `docs/agents/minecraft.md`. |

Line endings: Spotless takes them from git and says not to change that ([README](https://github.com/diffplug/spotless/blob/e5df788483d5a8cd81070a9c023c14792f8bc6b9/plugin-gradle/README.md?plain=1#L2064-L2070), read). The example mod's `.gitattributes` only covers `gradlew` and `*.bat`. Add `* text=auto eol=lf` so a Windows checkout and Linux CI agree (not run).

## javac: `-Xlint:all -Werror`

**Works with no lint switched off.**

- The plain example mod, and then the fuller scratch mod, compile clean under `-Xlint:all -Werror` on all four source sets (ran).
- The lints are live: a probe file gave `[serial]`, `[deprecation]`, `[rawtypes]` and `[lossy-conversions]` warnings and the build failed with `warnings found and -Werror specified` (ran). `[this-escape]` fires when a constructor of a non-final public class calls a method a subclass could override (ran with javac 25 directly).

What trips in a Loom build:

| Lint | What happens | What to do |
| --- | --- | --- |
| `classfile` | Fires only once Error Prone is on. Error Prone reads Guava's classes; they carry `@DoNotCall`, `@InlineMe`, `@DoNotMock`, and those annotation classes are not on the classpath. 31 warnings such as `Cannot find annotation method 'value()' in type 'DoNotCall': class file for com.google.errorprone.annotations.DoNotCall not found` (ran). | Add `com.google.errorprone:error_prone_annotations` as `compileOnly` to every source set (ran: warnings gone). Do not switch the lint off. CC: Tweaked's 26.3 build also carries this library ([`libs.versions.toml`](https://github.com/cc-tweaked/CC-Tweaked/blob/79961bdd8eefb51554bfd55b0f30f8732bf6d505/gradle/libs.versions.toml), read). |
| `deprecation`, `removal` | Minecraft marks some of its own API `@Deprecated`: 114 classes in the 26.4 jars mention it, 12 with `forRemoval` (ran: byte scan of the jars). Calling `Block.builtInRegistryHolder()` failed the build (ran). Others seen with `javap`: `Entity.hurt`, `Entity.getOnPosLegacy`, `Item.builtInRegistryHolder`. | No blanket switch-off. Use the replacement, or put `@SuppressWarnings("deprecation")` on the one method that needs it. |
| `this-escape` | Real warnings on constructors that call overridable methods. CC: Tweaked switches it off because they break it too often ([convention plugin](https://github.com/cc-tweaked/CC-Tweaked/blob/79961bdd8eefb51554bfd55b0f30f8732bf6d505/build-logic/base/src/main/kotlin/cc-tweaked.java-convention.gradle.kts), read). | Keep it on for new code. Make classes or the called methods `final`, or suppress per class. |
| `processing` | Did not fire: the build has no annotation processor that claims annotations (ran). CC: Tweaked switches it off because they get "No processor claimed any of these annotations" (same file, read). | Nothing now. If a real annotation processor is ever added, expect this lint to need `-Xlint:-processing`. |
| `serial`, `rawtypes`, `unchecked`, `cast`, the rest | Normal javac behaviour. Nothing Loom-specific seen. | Fix the code. |

Mixin, generated sources, annotation processors:

- **No Mixin annotation processor.** Loom's Mixin extension says the processor "is no longer enabled by default" and `useLegacyMixinAp` defaults to `false` ([`MixinExtensionApiImpl.java`](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/extension/MixinExtensionApiImpl.java#L47-L59), [`CompileConfiguration.java`](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/configuration/CompileConfiguration.java#L163), read). A probe task showed an empty annotation processor path and no extra compiler arguments on every compile task (ran).
- **Mixin classes compile clean under the lints.** `@Shadow` fields, a `@Shadow` abstract method, `@Unique`, `@Inject` handlers, the `(Entity) (Object) this` cast, `@Accessor` and `@Invoker` gave no javac warning (ran).
- **No generated Java sources.** Data generation writes resources, not Java, so there is nothing to exclude.

## Static analysis: Error Prone

**Works on JDK 25 and alongside Loom and mixins.**

- Error Prone 2.43 and later need JDK 21 or newer to run ([plugin README](https://github.com/tbroyer/gradle-errorprone-plugin/blob/6bb46a14f0b6e97b2315aa44dc31e1776255f620/README.md#requirements), read). 2.53.0 ran on JDK 25 with `--release 25` (ran).
- The plugin adds Error Prone to each source set's `annotationProcessor` configuration and passes `-Xplugin:ErrorProne`. On JDK 16+ it forks the compiler and adds the `--add-exports` flags itself ([README](https://github.com/tbroyer/gradle-errorprone-plugin/blob/6bb46a14f0b6e97b2315aa44dc31e1776255f620/README.md#jdk-16-support), read; ran with no manual JVM flags). Gradle's configuration cache stayed on (ran).
- It is the only thing on the processor path, so it cannot clash with a Mixin processor (ran, see above).
- Pin the version. The plugin warns that a floating version can fail the build when a new release adds checks ([README](https://github.com/tbroyer/gradle-errorprone-plugin/blob/6bb46a14f0b6e97b2315aa44dc31e1776255f620/README.md#usage), read).

Which bug patterns to raise to errors:

- **None by name.** Error Prone's default-on checks are errors or warnings. With `-Werror` every warning already fails the build (ran: `UnusedMethod` and `ReferenceEquality` warnings stopped the build). Naming checks one by one would add nothing.
- **Add `allSuggestionsAsWarnings = true`.** It promotes the suggestion-level checks. On the scratch mod it gave zero findings (ran), so it costs nothing today. It maps to `-XepAllSuggestionsAsWarnings` ([flags](https://errorprone.info/docs/flags), read).
- **Do not use `allDisabledChecksAsWarnings`.** On the scratch mod it gave 38 warnings, none useful (ran): `AddNullMarkedToClass` (14; it wants the annotation on each class, against the package-level marking used here), `MissingJavadoc` (12), `IdentifierName` (5; it rejects Mixin's `modid$name` naming), `Varifier`, `Java8ApiChecker`, `AnnotationPosition`, `UnnecessarilyFullyQualified`.

What must be configured, and why:

| Check | Problem | Fix |
| --- | --- | --- |
| `UnusedMethod` | "Method 'modid$onTick' is never used" on private `@Inject` handlers (ran). Only Mixin calls them. | `-XepOpt:UnusedMethod:ExemptingMethodAnnotations=<injector annotations>` ([source](https://github.com/google/error-prone/blob/5c3574f9d796d44b95154b865d268f102104a015/core/src/main/java/com/google/errorprone/bugpatterns/WellKnownKeep.java#L182), read; ran: warnings gone). |
| `UnusedVariable` | "The parameter 'ci' is never read" on a handler that does not use its `CallbackInfo` (ran). | `-XepOpt:Unused:methodAnnotationsExemptingParameters=<same list>` ([source](https://github.com/google/error-prone/blob/5c3574f9d796d44b95154b865d268f102104a015/core/src/main/java/com/google/errorprone/bugpatterns/UnusedVariable.java#L185-L189), read; ran). |

The list covers Mixin's `Inject`, `ModifyArg`, `ModifyArgs`, `ModifyConstant`, `ModifyVariable`, `Redirect` and MixinExtras' `ModifyExpressionValue`, `ModifyReceiver`, `ModifyReturnValue`, `WrapWithCondition` (v2), `WrapMethod`, `WrapOperation`. The MixinExtras class names were checked against `mixinextras-fabric-0.5.5.jar`, which Fabric Loader 0.20.1 puts on the classpath (ran). The other documented way out is `@SuppressWarnings("unused")` on each handler ([UnusedMethod docs](https://github.com/google/error-prone/blob/5c3574f9d796d44b95154b865d268f102104a015/docs/bugpattern/UnusedMethod.md), read).

With those two options the scratch mod is clean. Real-world notes from CC: Tweaked's Minecraft 26.3 build, which runs Error Prone 2.50.0 and NullAway 0.14.3 on Loom 1.19.3 ([convention plugin](https://github.com/cc-tweaked/CC-Tweaked/blob/79961bdd8eefb51554bfd55b0f30f8732bf6d505/build-logic/base/src/main/kotlin/cc-tweaked.java-convention.gradle.kts), read): they switch off `ReferenceEquality`, `FutureReturnValueIgnored` ("too many false positives with Netty"), `InlineMeSuggester` ("Minecraft uses @Deprecated liberally"), `EnumOrdinal`, `OperatorPrecedence` and a few tied to their own code. None of these fired on the scratch mod. Treat them as the likely first candidates if a check turns out noisy, not as things to switch off up front.

Fabric API itself does not use Error Prone or NullAway. Its checks are Checkstyle 13.5.0 and Spotless 8.6.0 for licence headers, import order and whitespace ([`fabric-api.lint.gradle`](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/groovy/fabric-api.lint.gradle), [`libs.versions.toml`](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/gradle/libs.versions.toml), read).

## Null checking: NullAway with JSpecify

**How Minecraft annotates nullness now.** Every package is `@NullMarked` with JSpecify, and nullable things carry `org.jspecify.annotations.Nullable`. A scan of the 26.4 jars Loom produced (ran):

| Jar | Packages with classes | `@NullMarked` packages | Classes that use JSpecify `@Nullable` | Other nullness annotations |
| --- | --- | --- | --- | --- |
| `minecraft-common` 26.4 | 327 | all | 1434 | 1 class uses JSpecify `@NonNull`; 14 use JetBrains `@Contract` |
| `minecraft-clientOnly` 26.4 | 239 | all | 925 | 3 use JetBrains `@Contract` |

The annotations are kept in the class files (`RuntimeVisibleAnnotations` on `package-info`, type annotations on fields such as `Entity.vehicle`; ran with `javap`). The game ships `org.jspecify:jspecify:1.0.1` as a library, so the annotations are on the mod's compile classpath with no extra dependency (ran).

**Fabric API does the same.** All 278 packages in the 45 module jars of 0.169.3+26.4 are `@NullMarked`; 333 classes use JSpecify `@Nullable` (ran). Its build writes a `@NullMarked` `package-info.java` for every package and fails if a hand-written one lacks it ([`GeneratePackageInfosTask.java`](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/java/net/fabricmc/fabric/impl/build/GeneratePackageInfosTask.java#L83-L85), read), and its Checkstyle config bans `org.jetbrains.annotations.Nullable` ([`checkstyle.xml`](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/checkstyle.xml#L85-L87), read).

**Can the mod's package be null-marked with Minecraft treated as unannotated?** The mod's packages can be null-marked, yes. Minecraft is then treated as *annotated*, and that is the better result:

- NullAway treats any `@NullMarked` code as annotated, whatever the flags say ([Configuration wiki](https://github.com/uber/NullAway/wiki/Configuration/8743f3a279b4944e21ec6666cdfcae167c11e26f#only-nullmarked-version-0123-and-after), read).
- Proof in the scratch mod (ran). Each of these was a compile error:
  - `e.getVehicle().getX()`: "dereferenced expression 'e.getVehicle()' is @Nullable" (Minecraft return value).
  - `e.startRiding(null)`: "passing @Nullable parameter 'null' where @NonNull is required" (Minecraft parameter).
  - `PlayerLookup.tracking((Entity) null)`: the same error for a Fabric API parameter.
  - A loop over `List<@Nullable String>` that calls a method on each item (generics, JSpecify mode).
  - `e.setCustomName(null)` passed, because Minecraft marks that parameter `@Nullable`.
- Forcing Minecraft to count as unannotated only half works. With `UnannotatedSubPackages=net.minecraft` and `UnannotatedClasses=net.minecraft.world.entity.Entity` both set, the null-argument error went away but the nullable-return error stayed (ran; I did not test which of the two options did it). There is no reason to do this.

**Settings.**

- `onlyNullMarked = true`: only `@NullMarked` code is checked; no package list to keep in step ([plugin README](https://github.com/tbroyer/gradle-nullaway-plugin/blob/d3c7aa60888d9b4db35ccd1a2cbf3857946dc098/README.md#usage), read).
- A `package-info.java` with `@NullMarked` in every package of every source set, and `requireExplicitNullMarking { error() }` so a package without one fails the build. Without the annotation NullAway silently checks nothing in that package ([JSpecify Support wiki](https://github.com/uber/NullAway/wiki/JSpecify-Support/8743f3a279b4944e21ec6666cdfcae167c11e26f#requireexplicitnullmarking-checker), read). Ran: with no `package-info.java` every class failed with `[RequireExplicitNullMarking]`.
- `jspecifyUnrecognizedAnnotationLocation { error() }`: rejects `@Nullable` written where JSpecify gives it no meaning (same wiki page, read; ran clean).
- `error()`: NullAway is a warning by default ([`NullAway.java`](https://github.com/uber/NullAway/blob/5be6a1d8059c43bd61059faf6097a50b41e5ad8f/nullaway/src/main/java/com/uber/nullaway/NullAway.java#L169), read). `-Werror` would catch it anyway, but an explicit error reads better in the log.
- `jspecifyMode = true` checks generics too. It needs javac 22 or newer, or an extra flag on older JDKs; JDK 25 needs nothing ([wiki](https://github.com/uber/NullAway/wiki/JSpecify-Support/8743f3a279b4944e21ec6666cdfcae167c11e26f#supported-jdk-versions), read).
- `jspecifyExperimental = true` is needed in practice. With JSpecify mode alone, `m.values().stream().map(v -> v == null ? null : v.trim()).toList()` returned as `List<@Nullable String>` failed with "incompatible types: List<String> cannot be converted to List<@Nullable String>" (ran). With the experimental features (JDK nullness models, wildcard handling) the same code passed, and so did everything else (ran). NullAway's authors expect to make these the default and ask projects to turn them on now ([wiki](https://github.com/uber/NullAway/wiki/JSpecify-Support/8743f3a279b4944e21ec6666cdfcae167c11e26f#jspecify-mode), read). CC: Tweaked's 26.3 build sets both ([convention plugin](https://github.com/cc-tweaked/CC-Tweaked/blob/79961bdd8eefb51554bfd55b0f30f8732bf6d505/build-logic/base/src/main/kotlin/cc-tweaked.java-convention.gradle.kts), read). The wiki says the mode "may report false positive warnings" and that inference for generic methods is not complete (read).

**What must be configured, and why.**

| Problem | Fix |
| --- | --- |
| `@NonNull field 'level' not initialized` on every `@Shadow` field (ran). Mixin fills these from the target class. | `excludedFieldAnnotations.add("org.spongepowered.asm.mixin.Shadow")`. The flag adds to NullAway's built-in list, it does not replace it ([source](https://github.com/uber/NullAway/blob/5be6a1d8059c43bd61059faf6097a50b41e5ad8f/nullaway/src/main/java/com/uber/nullaway/ErrorProneCLIFlagsConfig.java#L395-L403), read). Ran: errors gone. CC: Tweaked sets the same option (read). |

Nothing else was needed. Entity registration, `Item.useOn`, a `CustomPacketPayload` record with `StreamCodec.composite`, a `RecordCodecBuilder` codec and a `ServerPlayNetworking` receiver all passed (ran). Mixin's own library and DataFixerUpper (`com.mojang.serialization`) are not null-marked, so NullAway assumes their returns are non-null; that is NullAway's normal rule for unannotated code.

## Checkstyle, PMD, SpotBugs

All three run on JDK 25, on Java 25 class files and on all four Loom source sets (ran, through Gradle's `checkstyle` and `pmd` plugins and `com.github.spotbugs` 6.5.15). Support is also stated: Checkstyle 13+ needs JDK 21 to run ([13.0.0 notes](https://github.com/checkstyle/checkstyle/releases/tag/checkstyle-13.0.0), read); PMD has parsed Java 25 since 7.16.0 ([language table](https://github.com/pmd/pmd/blob/pmd_releases/7.30.0/docs/pages/pmd/languages/java.md), read); SpotBugs lists JDK 25 fixes ([changelog](https://github.com/spotbugs/spotbugs/blob/4.10.5/CHANGELOG.md), read).

**Leave all three out.**

| Tool | What it found on the scratch mod (ran) | Why not |
| --- | --- | --- |
| Checkstyle 14.5.0, `google_checks.xml` | 32 findings: 27 missing Javadoc, 5 naming rules that reject Mixin's `modid$name` names. | Layout rules repeat what the formatter already settles. What is left is naming and Javadoc policy, which nobody asked for. Fabric API uses it because it has no auto-formatter. |
| PMD 7.30.0, Gradle's default rules | 5 findings. `CloseResource: Ensure that resources like this Level object are closed after use` on a method that holds a `Level` in a local variable. `TestClassWithoutTestCases` on both game test classes. `AvoidFieldNameMatchingMethodName` twice, on a field that shares its name with a method. | `Level` is `AutoCloseable`, so the first rule would fire on most gameplay methods. Each such rule needs a hand-kept ruleset. Its bug rules overlap Error Prone. |
| SpotBugs 4.10.5 | 4 findings. `BC: Impossible cast from EntityMixin to Entity` (high rank) on the standard `(Entity) (Object) this` mixin cast. `DLS: Dead store to $L5` on an unnamed pattern. Two true "unwritten field" hits on a probe class. | The mixin cast is in almost every mixin, so every mixin needs an exclusion. It reads bytecode, so it lags new language features. It is a second, slower pass that mostly repeats Error Prone and NullAway. |

## Workflow linters

**actionlint** checks workflow syntax, expressions, action inputs, runner labels, and runs shellcheck on `run:` scripts when shellcheck is installed ([checks](https://github.com/rhysd/actionlint/blob/914e7df21a07ef503a81201c76d2b11c789d3fca/docs/checks.md), read).

- Normal CI use: fetch the binary with the project's download script and run `./actionlint`; with no arguments it checks every workflow in the repo. shellcheck is already on GitHub's Ubuntu runners. A Docker image is the other documented way ([usage](https://github.com/rhysd/actionlint/blob/914e7df21a07ef503a81201c76d2b11c789d3fca/docs/usage.md#use-actionlint-on-github-actions), read).
- Exit code 1 means problems were found, so the step fails the job with no extra flags ([usage](https://github.com/rhysd/actionlint/blob/914e7df21a07ef503a81201c76d2b11c789d3fca/docs/usage.md#exit-status), read).
- Pass the version to the script. The docs fetch the script from `main`; the copy at tag v1.7.12 still defaults to 1.7.11 ([script](https://github.com/rhysd/actionlint/blob/914e7df21a07ef503a81201c76d2b11c789d3fca/scripts/download-actionlint.bash#L46), read).
- Ran: the 1.7.12 Windows binary, checksum matched against the release's checksum file, passed the example mod's `build.yml` with exit 0. shellcheck was not installed, so that part did not run.
- 1.7.12 is from 2026-03-30 and is still the newest release.

**zizmor** audits workflows for security problems ([audits](https://github.com/zizmorcore/zizmor/blob/0af0be985a4cae71ecfaa64ef574a94b35dc722a/docs/audits.md), read).

- Normal CI use: the official `zizmorcore/zizmor-action`, or `uvx zizmor@<version>` by hand ([integrations](https://github.com/zizmorcore/zizmor/blob/0af0be985a4cae71ecfaa64ef574a94b35dc722a/docs/integrations.md), read).
- **The action's default does not fail the job.** By default it uploads results to GitHub code scanning (`advanced-security: true`) and "will not fail when zizmor produces findings". Set `advanced-security: false` to print findings and fail the job; that also removes the need for the `security-events: write` permission ([action README](https://github.com/zizmorcore/zizmor-action/blob/1b4550e929643b8b26a62303c6bd64814271a4f1/README.md), read). Run directly, zizmor exits 11 to 14 by highest severity, except in SARIF mode ([usage](https://github.com/zizmorcore/zizmor/blob/0af0be985a4cae71ecfaa64ef574a94b35dc722a/docs/usage.md#exit-codes), read).
- Three personas: `regular` (default), `pedantic` (adds code smells), `auditor` (noisier still) ([usage](https://github.com/zizmorcore/zizmor/blob/0af0be985a4cae71ecfaa64ef574a94b35dc722a/docs/usage.md#using-personas), read).
- **The Fabric template workflow fails zizmor.** Ran, offline audits, on the example mod's `build.yml`: exit 14 with four `unpinned-uses` errors (actions pinned by tag, not commit hash), one `excessive-permissions` (no `permissions:` block) and one `artipacked` (checkout keeps its credentials). `--pedantic` adds `concurrency-limits`, `anonymous-definition` and a second `excessive-permissions`. So bikemod's workflows must pin every action to a commit hash, set `permissions: {}` at the top and grant per job, set `persist-credentials: false` on checkout, and set a `concurrency:` group.
- The action defaults to the online audits (it has a token); the CLI defaults to offline ([action README](https://github.com/zizmorcore/zizmor-action/blob/1b4550e929643b8b26a62303c6bd64814271a4f1/README.md#online-audits), read). Only the offline audits were run here.

A workflow that passes both tools (ran locally: actionlint 1.7.12 exit 0; `zizmor --offline --pedantic` "No findings to report". Not run on GitHub):

```yaml
name: lint-workflows

on:
  pull_request:
  push:
    branches: [main]

permissions: {}

concurrency:
  group: ${{ github.workflow }}-${{ github.ref }}
  cancel-in-progress: true

jobs:
  actionlint:
    name: actionlint
    runs-on: ubuntu-24.04
    permissions:
      contents: read
    steps:
      - name: Check out
        uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          persist-credentials: false
      - name: Run actionlint
        env:
          ACTIONLINT_VERSION: 1.7.12
        run: |
          bash <(curl -fsSL "https://raw.githubusercontent.com/rhysd/actionlint/v${ACTIONLINT_VERSION}/scripts/download-actionlint.bash") "${ACTIONLINT_VERSION}"
          ./actionlint -color

  zizmor:
    name: zizmor
    runs-on: ubuntu-24.04
    permissions:
      contents: read
    steps:
      - name: Check out
        uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          persist-credentials: false
      - name: Run zizmor
        uses: zizmorcore/zizmor-action@1b4550e929643b8b26a62303c6bd64814271a4f1 # v0.9.2
        with:
          advanced-security: false
          persona: pedantic
          version: 1.33.1
```

The two hashes are the release commits of `actions/checkout` v7.0.1 and `zizmor-action` v0.9.2 as of today.

## Do the same rules fit all source sets?

**Yes, with one line for `gametest`.**

- Loom's `splitEnvironmentSourceSets()` makes `client`; `fabricApi.configureTests { createSourceSet = true }` makes a real Gradle source set named `gametest` ([`FabricApiTesting.java`](https://github.com/FabricMC/fabric-loom/blob/87fcba9a93373ca519f75587ac3651f6aebd9011/src/main/java/net/fabricmc/loom/configuration/fabricapi/FabricApiTesting.java#L64-L72), [docs](https://github.com/FabricMC/fabric-docs/blob/961763ebd23e65de7dce7f72926a89ad90d727c0/develop/loom/fabric-api.md?plain=1#L76-L108), read). So there are four compile tasks: `compileJava`, `compileClientJava`, `compileTestJava`, `compileGametestJava` (ran).
- `tasks.withType<JavaCompile>()` reaches all four, so the javac flags, Error Prone and NullAway options are set once. The errorprone plugin wires Error Prone into every source set by itself ([plugin source](https://github.com/tbroyer/gradle-errorprone-plugin/blob/6bb46a14f0b6e97b2315aa44dc31e1776255f620/src/main/java/net/ltgt/gradle/errorprone/ErrorPronePlugin.java#L127-L137), read). Proof: the same bad file in `client`, `test` and `gametest` gave a NullAway error and a `ReferenceEquality` warning in each (ran).
- Spotless's `java` block formats every source set's Java by default (ran: files in all four were reformatted).
- **`gametest` is not seen as test code.** The plugin sets `-XepCompilingTestOnlyCode` only for source sets whose name matches `^(t|.*T)est(\p{javaUpperCase}.*)?$` ([plugin source](https://github.com/tbroyer/gradle-errorprone-plugin/blob/6bb46a14f0b6e97b2315aa44dc31e1776255f620/src/main/java/net/ltgt/gradle/errorprone/ErrorPronePlugin.java#L48), read). `test` matches; `gametest` does not, because of the small `t` (ran: probe printed `testOnly=true` for `compileTestJava`, `false` for `compileGametestJava`). The flag changes how some checks behave ([README](https://github.com/tbroyer/gradle-errorprone-plugin/blob/6bb46a14f0b6e97b2315aa44dc31e1776255f620/README.md#properties), read). Set it by hand.
- Every package in every source set needs its own `@NullMarked` `package-info.java`, tests included; `RequireExplicitNullMarking` enforces it (ran with one per package per source set).
- No source set needed a looser rule. The JUnit test (`fabric-loader-junit`, with `Bootstrap.bootStrap()`) and the server game test compiled and ran under the full stack; the client game test class compiled under it but was not run (ran). CC: Tweaked switches NullAway off for `test` (read); that was not needed here.
- The Mixin exemptions apply to every source set but only matter where mixins live (`main` and `client`).

## The build file

This is the scratch project's `build.gradle.kts` as it ran, already formatted by its own `spotlessApply`. With it, `./gradlew clean spotlessCheck build` passed: four Spotless checks, four compile tasks, `test`, and `runGameTest` ("All 2 required tests passed").

```kotlin
import net.ltgt.gradle.errorprone.errorprone
import net.ltgt.gradle.nullaway.nullaway

plugins {
    id("net.fabricmc.fabric-loom") version "1.19.7"
    id("com.diffplug.spotless") version "8.12.0"
    id("net.ltgt.errorprone") version "5.2.0"
    id("net.ltgt.nullaway") version "3.3.0"
}

group = providers.gradleProperty("group").get()

version = providers.gradleProperty("version").get()

loom {
    splitEnvironmentSourceSets()

    mods {
        register("modid") {
            sourceSet(sourceSets.main.get())
            sourceSet(sourceSets["client"])
        }
    }
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "modid-gametest"
        eula = true
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation(
        "net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}",
    )
    testImplementation(
        "net.fabricmc:fabric-loader-junit:${providers.gradleProperty("loader_version").get()}",
    )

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

spotless {
    java { googleJavaFormat("2.0.0") }
    kotlinGradle { ktfmt("0.65.1").kotlinlangStyle() }
    json {
        target("src/**/*.json")
        targetExclude("src/**/generated/**")
        gson().indentWithSpaces(2)
    }
    format("misc") {
        target(
            "*.md",
            "docs/**/*.md",
            ".github/**/*.yml",
            ".gitignore",
            ".gitattributes",
            "*.properties",
        )
        trimTrailingWhitespace()
        endWithNewline()
    }
}

nullaway {
    onlyNullMarked = true
    jspecifyMode = true
    jspecifyExperimental = true
    error()
    requireExplicitNullMarking { error() }
    jspecifyUnrecognizedAnnotationLocation { error() }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    options.errorprone {
        allSuggestionsAsWarnings = true
        // Mixin calls these handlers; nothing in the source does.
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

// The errorprone plugin only spots test source sets named like "test" or "fooTest".
tasks.named<JavaCompile>("compileGametestJava") {
    options.errorprone.compilingTestOnlyCode = true
}

tasks.test { useJUnitPlatform() }

tasks.processResources {
    val version = project.version
    inputs.property("version", version)
    filesMatching("fabric.mod.json") { expand("version" to version) }
}
```

Also needed around it (ran):

- `settings.gradle.kts`: the Fabric maven, `mavenCentral()` and `gradlePluginPortal()` under `pluginManagement`, plus `id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"` so Gradle can fetch JDK 25.
- `gradle/gradle-daemon-jvm.properties` with `toolchainVersion=25` (written by `./gradlew updateDaemonJvm`), so the daemon runs on JDK 25 whatever is on `PATH`.
- A `package-info.java` in each package:

  ```java
  @NullMarked
  package io.github.r4stered.bikemod;

  import org.jspecify.annotations.NullMarked;
  ```

The scratch build is in Kotlin DSL. If the build ends up in Groovy, the same plugins and options apply; Spotless would format it with `groovyGradle { greclipse() }`, as Fabric API does ([`fabric-api.lint.gradle`](https://github.com/FabricMC/fabric/blob/f3bf805d92ce681953c7971e15c9105eef7692cd/build-logic/src/main/groovy/fabric-api.lint.gradle#L33-L36), read, not run).

## Suppressions in one place

| What | Kind | Why |
| --- | --- | --- |
| `error_prone_annotations` as `compileOnly` | Extra dependency, not a suppression | Stops the `classfile` lint firing on Guava. |
| `UnusedMethod:ExemptingMethodAnnotations` | Error Prone option | Only Mixin calls handler methods; no source code does. |
| `Unused:methodAnnotationsExemptingParameters` | Error Prone option | A handler must take `CallbackInfo` even when it does not read it. |
| `NullAway:ExcludedFieldAnnotations` = `@Shadow` | NullAway option | Mixin fills shadow fields. |
| `compilingTestOnlyCode` on `compileGametestJava` | Error Prone setting | The plugin's name pattern misses `gametest`. |
| `@SuppressWarnings("deprecation")` | Per use, in code | Only where a deprecated Minecraft method has no replacement. |

No javac lint and no Error Prone check is switched off.

## Open questions

1. **Linux.** Everything ran on Windows 11. The Gradle parts should behave the same on Linux CI but were not run there. The lint workflow was linted locally, never run on GitHub; zizmor's online audits and actionlint's shellcheck pass were not exercised.
2. **Scale.** The scratch mod is about a dozen classes. A real mod will meet more Error Prone checks and more NullAway JSpecify-mode edge cases. CC: Tweaked's list of switched-off checks (`ReferenceEquality`, `FutureReturnValueIgnored`, `InlineMeSuggester`, `this-escape`) shows where friction is likely. The fallback, if JSpecify-mode false alarms pile up, is `jspecifyMode = false`: NullAway then still reads Minecraft's annotations but does not check generics (ran: the stream example passed in that mode).
3. **Client rendering code and the client game test run.** `compileClientJava` and the client game test class compile under the full stack, but the scratch client code is two small classes and `runClientGameTest` was not run.
4. **Indent and line width.** Google style (2 spaces, 100 columns) is what ran. `.aosp()` (4 spaces) and `maxLineLength(n)` are documented but were not run. This is a taste call for the decision session.
5. **zizmor mode.** The repo is public, so uploading results to code scanning would work, but that mode never fails the job. The snippet uses the failing mode with the `pedantic` persona. Whether to also upload SARIF is undecided.
6. **Markdown and YAML style.** Only whitespace is enforced. If real Markdown formatting is wanted, Flexmark needs the `YamlFrontMatter` extension and its table padding accepted; a real YAML formatter means bringing Node into the build.
7. **`package-info.java` upkeep.** One per package per source set, by hand, guarded by `RequireExplicitNullMarking`. Fabric API generates them in its build instead. Whether `client` classes placed in a package that `main` already marks still need their own file was not tested.
8. **Mixin handler list.** It names the injector annotations of Mixin 0.8.7 and MixinExtras 0.5.5. A new injector annotation in a later release would need adding, or its handlers would fail `UnusedMethod`.
9. **Version bumps.** Error Prone releases add and promote checks, so each bump can break the build. That is intended, but it means the automated dependency-update pull requests for Error Prone and NullAway will sometimes need code changes.
10. **Newer Loom and Gradle.** Loom 1.20.1 and Gradle 9.9.4 are out (GitHub releases, read). Fabric names Loom 1.19 for 26.4, so that is what ran; the newer ones were not tried.
