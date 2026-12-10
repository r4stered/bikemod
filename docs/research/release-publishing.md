# Release publishing: a tag to GitHub Releases and Modrinth

Research for [issue #8](https://github.com/r4stered/bikemod/issues/8). Checked on **2026-12-10**.

Versions every finding was checked against:

| Thing | Version | Source |
| --- | --- | --- |
| Minecraft | **26.4** (released 2026-12-08; `26.4.1-rc-1` is the newest snapshot) | [Mojang version manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) |
| Fabric Loader / Loom / Gradle | 0.20.1 / 1.19 / 9.8.x | [Fabric's 26.4 post](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/_posts/2026-12-08-264.md) |
| Fabric API | 0.169.3+26.4 | [Modrinth API](https://api.modrinth.com/v2/project/fabric-api/version/0.169.3%2B26.4) |
| `fabric-example-mod` | branch `26.3` @ `2ae3675` (no `26.4` branch yet) | [repo](https://github.com/FabricMC/fabric-example-mod/tree/2ae3675a718835ca03da63c7d5da92766e26ddbb) |
| Modrinth API | v2, server source `modrinth/code` @ `27066dd` | [labrinth](https://github.com/modrinth/code/tree/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth) |
| Minotaur | 2.10.0 (2026-09-17) | [repo @ `b2a9b4d`](https://github.com/modrinth/minotaur/tree/b2a9b4d29657d170e3db19d305701149c274dbe7) |
| mc-publish | 3.3.2 (2026-10-22) | [repo @ `c233765`](https://github.com/Kira-NT/mc-publish/tree/c23376546a97f5ba7984e94445da359459b14419) |
| mod-publish-plugin | 2.2.1 (2026-09-21) | [repo @ `6b79fa1`](https://github.com/modmuss50/mod-publish-plugin/tree/6b79fa193739748782c4925c436241f50ff49408) |
| GitHub CLI | 2.102.0 | `gh --version` |
| `actions/attest` | v4.2.2 | [README @ `1e69f48`](https://github.com/actions/attest/blob/1e69f48acb82d1966a394da916b4c1698aa569d6/README.md) |
| GitHub docs / REST description | `github/docs` @ `ca96057`, `rest-api-description` @ `96e7bb2` | linked below |

Nothing was created, reserved or uploaded. The snippets are sketches read against the sources above; none has run against Modrinth.

## Summary

1. **Read this first: Modrinth's AI rule may block a public listing.** Since 2026-08-13 the Content Rules say "Projects may not be published publicly if the contents are primarily or entirely a product of AI output", and AI-made icons and gallery images are banned. The map says the agent writes the code and makes the art. This is a decision for the driving dev, not a pipeline detail. See [section 2](#2-what-modrinth-needs-before-the-first-automated-upload) and the [open questions](#open-questions).
2. **All four publishing routes work with 26.x names.** Modrinth lists `26.4` as a game version, and top mods ship 26.4 builds through each tool. None of the tools is safe to re-run by itself: Modrinth accepts a second version with the same number and the same file.
3. **Recommended route:** one `release.yml` on `push` of a `v*` tag. It calls the CI workflow on the tagged commit, builds and attests the jar in a job with no secrets, then a small publish job uses `gh` for the GitHub Release and one guarded call to the Modrinth API. The same notes file feeds both.
4. **`bikemod` is free on Modrinth today** (slug, user and organisation). A dead 2016 Forge mod on GitHub used the mod id `bikemod`; nothing current does.
5. **Modrinth now sets the environment per version**, as one value. Ours is `client_and_server`. The first version must carry it, or the project cannot be sent for review.
6. **A human must** make the Modrinth account, the project, the token, the disclosures, and press "Submit for review". The first upload can come from the pipeline, into the draft project.
7. **Attestations are cheap here and worth having**: free on public repos, one step and three permissions.

## Recommended route

```
push tag v1.2.3
  ├─ ci       reuse ci.yml on the tagged commit (the full suite)
  ├─ build    no secrets: tag-vs-version guard, build jar, attest, upload artifact
  └─ publish  needs ci + build; environment "release" holds MODRINTH_TOKEN
        1. notes.md   ← GitHub generate-notes API (.github/release.yml groups by label)
        2. GitHub     ← draft release with the jar and notes.md (reuse the draft if it exists)
        3. Modrinth   ← skip if the version number is already there, else POST /v2/version
        4. GitHub     ← publish the draft
```

Why this shape:

- **`gh` for GitHub** is first-party, is on every runner, and does draft → upload → publish, which is what GitHub recommends for immutable releases ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/code-security/concepts/supply-chain-security/immutable-releases.md)).
- **A direct API call for Modrinth** because the workflow must talk to the API anyway for the re-run guard, the payload is about a dozen fixed fields, and it keeps the token out of the Gradle build. The upload is one documented endpoint ([docs](https://docs.modrinth.com/api/operations/createversion/)).
- **Runner-up: `mod-publish-plugin`** (the tool Fabric API itself releases with). Pick it if the spec would sooner have a maintained plugin track API changes than own a 40-line script. The block is in [Snippets](#alternative-gradle-plugin-blocks). The guard and the `gh` steps stay the same.

## 1. Options for publishing

All four use Modrinth API v2. All take the game version as a plain string, so `26.4` works as long as Modrinth knows it; it does ([`/v2/tag/game_version`](https://api.modrinth.com/v2/tag/game_version) lists `26.4` as a `release`).

| | mc-publish | Minotaur | mod-publish-plugin | Modrinth API directly |
| --- | --- | --- | --- | --- |
| What | GitHub Action (Node 24) | Gradle plugin by Modrinth | Gradle plugin by modmuss50 (Fabric) | `curl` + `jq` |
| Latest | v3.3.2, 2026-10-22 | 2.10.0, 2026-09-17 | 2.2.1, 2026-09-21 | n/a |
| Upkeep | One maintainer. **No release from 2023-05-30 to 2026-07-14**, then two. 26 open issues. | Modrinth-owned, slow but steady (five releases since July 2025). 10 open issues. | Active through 2026. 16 open issues. | Ours |
| Publishes to | Modrinth, GitHub, CurseForge | Modrinth only | Modrinth, GitHub, CurseForge, more | Modrinth only |
| Sets `environment` | Yes (since 3.3.1) | Yes (since 2.10.0) | Yes | Yes |
| 26.x seen in use | Iris, Sodium Extra | Simple Voice Chat | Fabric API, Sodium, Lithium, YACL, ImmediatelyFast | n/a |
| Dry run | No | `debugMode`, but still needs a token | `dryRun`, needs no token | Print the JSON |
| Re-run safe | No | No | No | Only if we write the guard |

Details and sources:

- **mc-publish.** The repo moved to `Kira-NT/mc-publish`; the old `Kir-Antipov/mc-publish` name redirects. Release dates are from the [releases list](https://github.com/Kira-NT/mc-publish/releases). It reads loaders, dependencies, environment and game versions from `fabric.mod.json`. Its Minecraft version parser was last touched on 2026-07-12 ([commit `86a511f`](https://github.com/Kira-NT/mc-publish/commit/86a511fb6)); its pattern matches a plain `26.4` ([pattern](https://github.com/Kira-NT/mc-publish/blob/c23376546a97f5ba7984e94445da359459b14419/src/games/minecraft/minecraft-version-lookup.ts#L11-L20)), and ids the pattern misses are added from Mojang's manifest ([source](https://github.com/Kira-NT/mc-publish/blob/c23376546a97f5ba7984e94445da359459b14419/src/games/minecraft/minecraft-version-lookup.ts#L155-L167)). It guesses the version type from the words `alpha` or `beta` in the version string ([source](https://github.com/Kira-NT/mc-publish/blob/c23376546a97f5ba7984e94445da359459b14419/src/utils/versioning/version-type.ts#L44-L54)), so "`0.x` is beta" needs an explicit `version-type`. It still sends `featured`, which Modrinth no longer uses ([issue #179](https://github.com/Kira-NT/mc-publish/issues/179)). Re-running uploads again ([#147](https://github.com/Kira-NT/mc-publish/issues/147), [#133](https://github.com/Kira-NT/mc-publish/issues/133), both open). Modrinth's own note: "Modrinth does not give support for `mc-publish` where we do for Minotaur" ([Minotaur README](https://github.com/modrinth/minotaur/blob/b2a9b4d29657d170e3db19d305701149c274dbe7/README.md?plain=1#L5)).
- **Minotaur.** Needs a token with `CREATE_VERSION` ([README](https://github.com/modrinth/minotaur/blob/b2a9b4d29657d170e3db19d305701149c274dbe7/README.md?plain=1#L12)). 2.10.0 added `environment` ([source](https://github.com/modrinth/minotaur/blob/b2a9b4d29657d170e3db19d305701149c274dbe7/src/main/java/com/modrinth/minotaur/TaskModrinthUpload.java#L247)). Three things to know:
  - The README says "With Loom, this MUST be set to `remapJar`" ([line 47](https://github.com/modrinth/minotaur/blob/b2a9b4d29657d170e3db19d305701149c274dbe7/README.md?plain=1#L47)). That is stale for 26.x: Fabric says "any use of `remapJar` should be switched out for `jar`" ([26.1 post](https://github.com/FabricMC/fabricmc.net/blob/471286c004f4d81d9f93f8a1580c7095757b8a71/_posts/2026-03-14-261.md)).
  - The README says the upload "Will fail if Modrinth has this version already" ([line 45](https://github.com/modrinth/minotaur/blob/b2a9b4d29657d170e3db19d305701149c274dbe7/README.md?plain=1#L45)). **The sources disagree.** Minotaur's own [issue #31](https://github.com/modrinth/minotaur/issues/31) (open since 2022) says Modrinth stopped rejecting duplicates, and the server code has no such check (see [section 6](#6-guarding-the-release)). Trust the server code.
  - Its tasks are marked not compatible with Gradle's configuration cache ([source](https://github.com/modrinth/minotaur/blob/b2a9b4d29657d170e3db19d305701149c274dbe7/src/main/java/com/modrinth/minotaur/Minotaur.java#L32)); the example mod turns the cache on ([`gradle.properties`](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/gradle.properties#L4)). It finds the loader and game version by looking for an extension named `loom` and a configuration named `minecraft` ([source](https://github.com/modrinth/minotaur/blob/b2a9b4d29657d170e3db19d305701149c274dbe7/src/main/java/com/modrinth/minotaur/TaskModrinthUpload.java#L135-L177)). Not run here against the new `net.fabricmc.fabric-loom` plugin; set both by hand to be safe.
- **mod-publish-plugin.** Fabric API's release runs `./gradlew checkVersion build publish publishMods` ([workflow](https://github.com/FabricMC/fabric/blob/013e6114992cf78077009dda3988b3c56a1a44b8/.github/workflows/release.yml), [config](https://github.com/FabricMC/fabric/blob/013e6114992cf78077009dda3988b3c56a1a44b8/build-logic/src/main/groovy/fabric-api.root-publishing.gradle#L126-L158), plugin 2.0.1). Its docs show 26.x versions ([docs](https://github.com/modmuss50/mod-publish-plugin/blob/6b79fa193739748782c4925c436241f50ff49408/docs/pages/platforms/modrinth.mdx?plain=1#L118)). The Modrinth project must be given as the 8-character id, not the slug ([source](https://github.com/modmuss50/mod-publish-plugin/blob/6b79fa193739748782c4925c436241f50ff49408/src/main/kotlin/me/modmuss50/mpp/platforms/modrinth/Modrinth.kt#L480)). It retries a failed upload up to three times on any error ([source](https://github.com/modmuss50/mod-publish-plugin/blob/6b79fa193739748782c4925c436241f50ff49408/src/main/kotlin/me/modmuss50/mpp/platforms/modrinth/Modrinth.kt#L395)); a request that timed out but landed would then be uploaded twice, so set `maxRetries = 1`. Its GitHub target always creates a new release ([source](https://github.com/modmuss50/mod-publish-plugin/blob/6b79fa193739748782c4925c436241f50ff49408/src/main/kotlin/me/modmuss50/mpp/platforms/github/Github.kt#L189-L197)), so a re-run after the release exists fails; it does not call the generate-notes API.
- **The API directly.** `POST https://api.modrinth.com/v2/version`, multipart: a `data` JSON part first, then the file ([docs](https://docs.modrinth.com/api/operations/createversion/), [server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v2/version_creation.rs#L34-L78)). The docs mark few fields as required; the server struct has no default for `version_number`, `name`, `dependencies`, `game_versions`, `version_type`, `loaders` and `featured`, so send them all. Modrinth asks for a `User-Agent` that names the project and says a generic one may be blocked ([docs](https://docs.modrinth.com/api/)). Limit: 300 requests a minute per IP (same page).

What well-kept mods use on 26.x (read from each repo's default branch today): mod-publish-plugin in Fabric API, [Sodium](https://github.com/CaffeineMC/sodium/blob/10232e3f093ca9ee87c446a2ebdc6cdda6353654/.github/workflows/publish-release.yml), Lithium, YetAnotherConfigLib, ImmediatelyFast, EntityCulling; mc-publish in [Iris](https://github.com/IrisShaders/Iris/blob/40ce065d3791c50ba14cafcab99ffa84a14da720/.github/workflows/build-release.yml), Sodium Extra, LambDynamicLights; Minotaur in Simple Voice Chat and LambDynamicLights. Fabric API and Sodium release by a manual `workflow_dispatch`, Iris on a published GitHub release; a tag push is the less common trigger among them.

## 2. What Modrinth needs before the first automated upload

**An existing project.** A version is always added to a project that exists; the upload fails with "An invalid project id was supplied" otherwise ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v3/version_creation.rs#L303-L311)). The API can create projects (`PROJECT_CREATE` scope), but the ticket keeps that with a human.

**The project id.** Eight base62 characters. Modrinth warns that "slugs and usernames can change at any moment" and says to store the id ([docs](https://docs.modrinth.com/api/)). Keep it in the repo or as an Actions variable; it is not a secret.

**Review status: a draft is enough for uploads.** The upload checks only that the project exists and that the token's user may upload to it; it does not look at the project's status ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v3/version_creation.rs#L303-L352)). And the order is forced: "At least one version is required for a project to be submitted for review" ([nag text](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/packages/moderation/src/data/nags/versions.ts), [server check](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/validate/project/versions.rs#L11-L18)). So: human makes the draft project → pipeline uploads the first version → human submits for review. This was read from source, not tried.

**What blocks "Submit for review"** for a mod (server-side "required" checks): no version; a version whose environment is missing or `unknown` ([check](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/validate/project/versions.rs#L20-L43)); no description, or one under 125 characters ([check](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/validate/project/description.rs#L17)); no licence. Icon, tags and gallery are suggestions for a mod.

**A token and its scopes.** A personal access token (starts `mrp_`), made in the account settings (<https://modrinth.com/settings/pats>), sent as the bare `Authorization` header value ([docs](https://docs.modrinth.com/api/)). Scopes ([list](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/models/v3/pats.rs#L34-L50)):

- `VERSION_CREATE` ("Create versions"): the upload ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v3/version_creation.rs#L181)).
- `PROJECT_READ` and `VERSION_READ`: so the re-run guard can see versions of a project that is still a draft or in review ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v3/versions.rs#L87-L135)). Without them the guard gets a 404 and would upload a duplicate.
- Nothing else. The tools' own docs differ here: Minotaur asks for `CREATE_VERSION` only; mod-publish-plugin asks for create, read and write versions ([docs](https://github.com/modmuss50/mod-publish-plugin/blob/6b79fa193739748782c4925c436241f50ff49408/docs/pages/platforms/modrinth.mdx?plain=1#L77-L82)). Write is not needed for a plain upload.
- A token is per user, not per project: it can act on every project that user can.
- A token **must have an expiry date** ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/internal/pats.rs#L117-L124)). Someone has to rotate it.

**Content disclosures and the AI rule.** New since 2026-08-13 ([announcement](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/packages/blog/articles/ai-policy-and-disclosures.md), [rules](https://modrinth.com/legal/rules), [rule 6 source](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/packages/ui/src/components/content/Rule6Widget.vue), [help article](https://support.modrinth.com/en/articles/16551575)):

- Rule 6.1: the "Contains AI-generated content" disclosure is required when "a substantial portion of the project's code is a product of AI output", when any asset is "primarily or entirely a product of AI output", or when the page text relies on generative AI.
- Rule 6.2: "No images uploaded to a gallery, icon, description, or any other part of a project page may be created or derived from generative AI output", and "Projects may not be published publicly if the contents are primarily or entirely a product of AI output."
- The announcement sums it up: "Fully or nearly fully AI-generated projects are no longer allowed. AI-assisted projects, where the human creator contributed in a primary and significant way, are allowed but must disclose that AI assistance was used." The help article says such projects can in most cases be made unlisted, outside public search.
- The grace period ended 2026-09-27.

The map settles that the agent writes the code and produces the art. Whether Bikemod can be listed publicly under rule 6.2 is for the driving dev and, in the end, Modrinth's moderators. It does not change how the pipeline uploads.

**Other rules that touch the pipeline** ([rules](https://modrinth.com/legal/rules)): every version must list its dependencies, and metadata such as licence and environment must be accurate.

**Limits:** 50 new versions a day per user, 10,000 per project ([migration](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/migrations/20260916120000_version_limits.sql)); 500 MiB per file.

### What only a human can do

1. Make a Modrinth account and sign in.
2. Decide the AI-rule question above, and fill the disclosures truthfully.
3. Create the project (type Mod, name "Bikemod", slug `bikemod`), as a draft. Note its 8-character id.
4. Fill the listing: summary, description (125 characters or more), licence MIT, source and issues links, tags, an icon that is not AI-made.
5. Make the token (three scopes above, an expiry date) and put it in GitHub as the secret `MODRINTH_TOKEN` on a `release` environment. Rotate it before it expires.
6. Repo settings that need an admin: the `release` environment limited to `v*` tags, a tag ruleset for `v*`, and (optional) immutable releases.
7. After the first tag has uploaded a version: check it on Modrinth and press "Submit for review". Answer the moderators.

Steps 5 (the secret) and 6 can be done with `gh` by whoever holds an admin token; the token value itself must come from the human.

## 3. Is the name free?

Checked 2026-12-10, read-only.

- **Modrinth slug `bikemod`: free.** `GET /v2/project/bikemod` and `/v2/project/bikemod/check` both return 404. The `check` route looks the slug up without a visibility filter ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v3/projects/mod.rs#L2000-L2018)), so a hidden draft would have answered 200. `bike-mod`, `bike`, `bicycle` and `bicycles` are free too. No user or organisation is named `bikemod`. Slug rules: 3 to 64 characters of `a-zA-Z0-9._-` ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v3/project_creation.rs#L226-L232)). A free slug is not a reserved one; it is first come, first served.
- **Modrinth search:** `bikemod` and `bike mod` return nothing. Mods with near names: [`bikes`](https://modrinth.com/mod/bikes) ("Bikes", Fabric, 1.20 to 1.20.4, last updated 2024-06, mod id `bikes`), [`simple-bikes`](https://modrinth.com/mod/simple-bikes) (NeoForge, 1.21.1), [`bikes-are-pain`](https://modrinth.com/mod/bikes-are-pain) (Fabric and NeoForge, 1.21.x), plus Pokémon bike add-ons. None is on 26.x.
- **GitHub, mod id `bikemod`:** one hit. [`MakerTim/BikeMod`](https://github.com/MakerTim/BikeMod/blob/530bb91adbce2e727b5134e03d419928f96f18bb/src/main/resources/mcmod.info), a Forge mod last pushed 2016-09, with `"modid": "bikemod"` and name "Bike Mod". It is not on Modrinth and cannot load beside a Fabric 26.4 mod. No `fabric.mod.json`, `mods.toml`, `neoforge.mods.toml` or `quilt.mod.json` on GitHub declares `bikemod`. Nearest: [`EnderDevelopment/dirtbike-mod`](https://github.com/EnderDevelopment/dirtbike-mod/blob/f989bd7e88cf9ba44f37f4cf08db56e4c9cf990b/src/main/resources/fabric.mod.json) with id `dirtbikemod`.
- **GitHub repos named bikemod:** only `r4stered/bikemod` and `MakerTim/BikeMod` are Minecraft mods.
- **CurseForge:** not checked; the site answered 403 to a plain request. It is out of scope, but a same-named project there would be worth knowing before a first release.

## 4. How Modrinth expresses things

Fields of the version `data` JSON ([docs](https://docs.modrinth.com/api/operations/createversion/), [server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v2/version_creation.rs#L34-L78)). The live shape can be seen on [Fabric API's 26.4 version](https://api.modrinth.com/v2/project/fabric-api/version/0.169.3%2B26.4).

| Need | Field | Value for Bikemod |
| --- | --- | --- |
| Beta against release | `version_type`: `release`, `beta` or `alpha` | `beta` when the version starts `0.`, else `release` |
| Version number | `version_number`: 1 to 32 characters of ``a-zA-Z0-9!@$()`.+,_"-`` ([regex](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/util/validate.rs#L14-L15)) | `1.0.0+26.4` (the `+` is allowed) |
| Version title | `name`: 1 to 64 characters | For the spec to pick, e.g. `Bikemod 1.0.0` |
| Game versions | `game_versions`: list of ids from [`/v2/tag/game_version`](https://api.modrinth.com/v2/tag/game_version) | `["26.4"]` |
| Loaders | `loaders`: list of names from [`/v2/tag/loader`](https://api.modrinth.com/v2/tag/loader) | `["fabric"]` |
| Fabric API dependency | `dependencies`: `[{project_id, dependency_type}]`; type is `required`, `optional`, `incompatible` or `embedded` | `[{"project_id": "P7dR8mSH", "dependency_type": "required"}]` (`P7dR8mSH` is [Fabric API](https://api.modrinth.com/v2/project/fabric-api)) |
| Client and server required | `environment`: one value | `client_and_server` |
| Changelog | `changelog`: Markdown, up to 65,536 characters | the notes file |

On the environment:

- The old pair `client_side` / `server_side` (each `required`, `optional`, `unsupported`) on the project was replaced on 2025-08-28 by one value from a fixed list; `client_and_server` means the mod must be installed on both sides ([announcement](https://modrinth.com/news/article/new-environments/), [enum](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/models/exp/minecraft.rs#L136-L147)).
- It now lives **on each version**. The v2 project still shows `client_side` and `server_side`, plus an `environment` list gathered from its versions.
- If an upload leaves `environment` out, the server copies it from the project's first version, or uses `unknown` when there is none ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v2/version_creation.rs#L178-L188)). A first version with `unknown` blocks review. So always send it.
- The announcement said the value was v3-only for now; that has moved on. The v2 docs, the v2 server route and live v2 answers all carry `environment` today.
- This is Modrinth's label only. Refusing a mismatched pair at join is the mod's own job (the `fabric:mod_protocol_v1` note in `docs/agents/minecraft.md`).

## 5. Release notes

**`.github/release.yml`** groups merged pull requests by label ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/releasing-projects-on-github/automatically-generated-release-notes.md)):

- `changelog.exclude.labels` / `.authors`: leave these pull requests out.
- `changelog.categories[*].title` and `.labels` (both required): a heading and the labels that put a pull request under it. `*` is the catch-all "for pull requests that didn't match any of the previous categories".
- Each category can have its own `exclude.labels` / `exclude.authors`.

The notes list **pull request titles**, not commit messages, so the squash-commit title setting does not matter. Labels do: a pull request with no label lands in the catch-all.

**The generate-notes API**: `POST /repos/{owner}/{repo}/releases/generate-notes` with `tag_name` (required), `target_commitish`, `previous_tag_name` and `configuration_file_path`; it returns `{name, body}`. "The generated release notes are not saved anywhere" ([REST description](https://github.com/github/rest-api-description/blob/96e7bb2a6ec9eef6ca66235fe2fd6cc19d438f39/descriptions/api.github.com/api.github.com.json), path `/repos/{owner}/{repo}/releases/generate-notes`). Without `configuration_file_path` it reads `.github/release.yml`.

A probe against this repo today (it saved nothing; the repo still has 0 tags and 0 releases) returned:

```markdown
## What's Changed
* Configure agent skills and tailor them to Fabric modding by @r4stered in https://github.com/r4stered/bikemod/pull/1
* Add glossary with Bicycle as the canonical term by @r4stered in https://github.com/r4stered/bikemod/pull/2

## New Contributors
* @r4stered made their first contribution in https://github.com/r4stered/bikemod/pull/1

**Full Changelog**: https://github.com/r4stered/bikemod/commits/v0.0.0-notes-probe
```

**`gh release create`** takes `--generate-notes`, `--notes-start-tag`, `--notes-file`, `--draft`, `--prerelease`, `--verify-tag` ("Abort in case the git tag doesn't already exist") and `--latest` (`gh release create --help`, gh 2.102.0).

**Passing the same text to Modrinth.** Call the API once, save `.body` to `notes.md`, and give that file to both `gh release create --notes-file` and the Modrinth `changelog`. Do not use `--generate-notes` on the release itself; the two texts could then differ. Pass `previous_tag_name` yourself (the last `v*` tag reachable from the tagged commit) so the range does not depend on GitHub's guess.

On Modrinth the text is plain Markdown: `@name` will not link, the pull request and "Full Changelog" links still work. Whether to strip the "by @name in" tails and the "New Contributors" block for players is a small choice left open below.

## 6. Guarding the release

**The tag must match the build's version.** Compare the tag with the version inside the built jar's `fabric.mod.json`. That is the version players and Fabric Loader see, and the example mod fills it from Gradle's `version` ([`build.gradle`](https://github.com/FabricMC/fabric-example-mod/blob/2ae3675a718835ca03da63c7d5da92766e26ddbb/build.gradle#L34-L41)). Tag `v1.0.0` must meet version `1.0.0+26.4`: strip the `v`, strip from `+`, compare; and the part after `+` must equal `minecraft_version`. Snippet below.

**The full suite must pass on the tagged commit.** Give `ci.yml` an `on: workflow_call` trigger and call it from the release workflow with `uses: ./.github/workflows/ci.yml`. For a same-repo call written this way "the called workflow is from the same commit as the caller workflow" ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/data/reusables/actions/reusable-workflow-calling-syntax.md)), so the suite runs on exactly the tagged commit, and `publish` lists it in `needs`. Also check the tag sits on `main` (`git merge-base --is-ancestor`), since a tag can be pushed on any commit.

**A failed publish must be safe to re-run.** Facts that shape this:

- Modrinth does not stop duplicates. There is no unique rule on a project's version numbers (the [table](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/migrations/20200716160921_init.sql#L45) has none, and [Minotaur #31](https://github.com/modrinth/minotaur/issues/31) reports it), and the "Duplicate files are not allowed" check only looks at **other** projects ([server](https://github.com/modrinth/code/blob/27066dde539cc5f2a2fe49d9264bbb71b911d072/apps/labrinth/src/routes/v3/version_creation.rs#L1044-L1066)).
- A version can be looked up by number: `GET /v2/project/{id}/version/{number}` gives 200 or 404 (tried on Fabric API: 200 for `0.169.3+26.4`, 404 for a made-up number).
- GitHub: once a release is published, and immutable releases are on, its assets and tag are locked; a draft can still be changed ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/code-security/concepts/supply-chain-security/immutable-releases.md)).

So each step asks "is it already done?" first:

1. Notes: stateless, just run again.
2. GitHub: no release → create a draft; a draft → replace its asset; a published release → leave it.
3. Modrinth: first prove the token can see the project (`GET /v2/project/{id}` is 200). Then look the version number up: 200 → skip, and fail loudly if the file hash differs from the jar in hand; 404 → upload. Do not auto-retry the upload itself.
4. Publish the GitHub draft last. If Modrinth fails, the release stays a draft and nothing public is half-done.

Use "Re-run failed jobs", not "Re-run all jobs", so the `build` job's jar (and its attestation) is reused. The hash check in step 3 catches a rebuilt jar.

Other guards worth a line in the spec:

- `concurrency: release-${{ github.ref }}` with `cancel-in-progress: false`.
- A tag ruleset on `v*` that blocks updating and deleting tags ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets.md)).
- The Modrinth token as an **environment** secret, with the environment limited to `v*` tags ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/reference/workflows-and-actions/deployments-and-environments.md)), so no pull-request workflow can read it. Environment secrets are free on public repos.
- The tag filter `v[0-9]+.[0-9]+.[0-9]+` is valid: filters are globs where `+` means "one or more of the preceding character" ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/reference/workflows-and-actions/workflow-syntax.md?plain=1#L1663)).

## 7. Build provenance

**What it is.** A signed statement, stored by GitHub and on Sigstore's public log, that binds the jar's SHA-256 to the repo, commit and workflow that built it. It gives SLSA v1.0 Build Level 2 ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/actions/concepts/security/artifact-attestations.md)).

**The action changed.** "As of version 4, `actions/attest-build-provenance` is simply a wrapper on top of `actions/attest`", and "new implementations should use `actions/attest` instead" ([README](https://github.com/actions/attest-build-provenance/blob/9d57eef8c06cd9d6b433effeeb7a6a77b3ff94ad/README.md)). With only `subject-path` set, `actions/attest@v4` makes a build-provenance attestation ([README](https://github.com/actions/attest/blob/1e69f48acb82d1966a394da916b4c1698aa569d6/README.md)).

**Cost.** Free "for public repositories" on every current plan ([docs](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/data/reusables/gated-features/attestations.md)); bikemod is public. One step, plus job permissions `id-token: write`, `attestations: write` and `artifact-metadata: write` (the action's README; GitHub's how-to page lists `contents: read` in place of the last one. The two differ; follow the action's README and test).

**Is it worth it here?** GitHub's own caution: "Generating attestations alone doesn't provide any security benefit, the attestations must be verified", and they should be made for "software you are releasing" (same concept page). For Bikemod:

- For: it is nearly free; the jar on Modrinth is the same file, so anyone can run `gh attestation verify bikemod-1.0.0+26.4.jar --repo r4stered/bikemod` on a Modrinth download; the `publish` job can verify the jar it was handed before uploading; and it gives the split "build has no secrets, publish has no build" a checkable link.
- Against: no launcher or mod site checks attestations, so few players ever will; it is one more thing that can fail a release.
- Verdict: worth having. It is cheap, and it fits a project where agents write the code and the owner wants proof of what was built from what.

**Related and also cheap: immutable releases.** A repo setting ("Enable release immutability"). Published releases then lock their tag and assets, and GitHub makes a release attestation by itself; `gh release verify` and `gh release verify-asset` check it ([concept](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/code-security/concepts/supply-chain-security/immutable-releases.md), [how to enable](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/code-security/how-tos/secure-your-supply-chain/establish-provenance-and-integrity/prevent-release-changes.md), [verify](https://github.com/github/docs/blob/ca9605748ba09504f57a6306e300181f7ff3acc4/content/code-security/how-tos/secure-your-supply-chain/secure-your-dependencies/verify-release-integrity.md)). The draft-then-publish flow above is the one GitHub recommends for it.

## Snippets

All are sketches. Action versions are the latest majors seen today (`checkout` v7, `setup-java` v6, `upload-artifact` v7, `download-artifact` v8, `attest` v4); pinning by commit and the workflow linters belong to the CI spec.

### Release workflow sketch

```yaml
# .github/workflows/release.yml
name: release

on:
  push:
    tags: ['v[0-9]+.[0-9]+.[0-9]+']

permissions: {}

concurrency:
  group: release-${{ github.ref }}
  cancel-in-progress: false

jobs:
  ci:
    # ci.yml needs `on: workflow_call`. Runs the full suite on the tagged commit.
    uses: ./.github/workflows/ci.yml
    permissions:
      contents: read

  build:
    runs-on: ubuntu-24.04
    permissions:
      contents: read
      id-token: write
      attestations: write
      artifact-metadata: write
    outputs:
      version: ${{ steps.guard.outputs.version }}
      channel: ${{ steps.guard.outputs.channel }}
      game: ${{ steps.guard.outputs.game }}
      previous_tag: ${{ steps.guard.outputs.previous_tag }}
    steps:
      - uses: actions/checkout@v7
        with:
          fetch-depth: 0          # tags and history, for the checks below
      - name: Tag is on main
        run: git merge-base --is-ancestor "$GITHUB_SHA" origin/main
      - uses: actions/setup-java@v6
        with:
          distribution: microsoft
          java-version: '25'
      - run: ./gradlew assemble
      - id: guard
        name: Tag matches the build's version
        run: .github/scripts/check-version.sh
      - uses: actions/attest@v4
        with:
          subject-path: build/libs/bikemod-${{ steps.guard.outputs.version }}.jar
      - uses: actions/upload-artifact@v7
        with:
          name: jar
          path: build/libs/bikemod-${{ steps.guard.outputs.version }}.jar
          if-no-files-found: error

  publish:
    needs: [ci, build]
    runs-on: ubuntu-24.04
    environment: release          # holds MODRINTH_TOKEN; limited to v* tags
    permissions:
      contents: write             # create the release, call generate-notes
    env:
      GH_TOKEN: ${{ github.token }}
      GH_REPO: ${{ github.repository }}
      TAG: ${{ github.ref_name }}
      VERSION: ${{ needs.build.outputs.version }}
      CHANNEL: ${{ needs.build.outputs.channel }}
      GAME_VERSION: ${{ needs.build.outputs.game }}
      PREVIOUS_TAG: ${{ needs.build.outputs.previous_tag }}
      JAR: bikemod-${{ needs.build.outputs.version }}.jar
    steps:
      - uses: actions/checkout@v7   # only for .github/scripts
      - uses: actions/download-artifact@v8
        with:
          name: jar

      - name: Release notes
        run: |
          args=(-f "tag_name=$TAG")
          if [ -n "$PREVIOUS_TAG" ]; then args+=(-f "previous_tag_name=$PREVIOUS_TAG"); fi
          gh api -X POST "repos/$GH_REPO/releases/generate-notes" "${args[@]}" --jq .body > notes.md

      - name: GitHub draft release
        run: |
          if draft="$(gh release view "$TAG" --json isDraft --jq .isDraft 2>/dev/null)"; then
            if [ "$draft" = "true" ]; then gh release upload "$TAG" "$JAR" --clobber; fi
          else
            flags=(--draft --verify-tag --title "Bikemod $VERSION" --notes-file notes.md)
            if [ "$CHANNEL" = "beta" ]; then flags+=(--prerelease); fi
            gh release create "$TAG" "$JAR" "${flags[@]}"
          fi

      - name: Modrinth
        env:
          MODRINTH_TOKEN: ${{ secrets.MODRINTH_TOKEN }}
          MODRINTH_PROJECT_ID: ${{ vars.MODRINTH_PROJECT_ID }}
          NOTES: notes.md
        run: .github/scripts/publish-modrinth.sh

      - name: Publish the GitHub release
        run: gh release edit "$TAG" --draft=false
```

Optional extra step in `publish`, before the release is made: `gh attestation verify "$JAR" --repo "$GH_REPO"`. Not tried in a workflow here.

### The tag-versus-version guard

```bash
#!/usr/bin/env bash
# .github/scripts/check-version.sh
set -euo pipefail

tag="$GITHUB_REF_NAME"                                   # v1.0.0
[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "bad tag: $tag" >&2; exit 1; }

shopt -s nullglob
jars=(build/libs/bikemod-*.jar)
main=()
for j in "${jars[@]}"; do [[ "$j" == *-sources.jar ]] || main+=("$j"); done
[ "${#main[@]}" -eq 1 ] || { echo "expected one mod jar, found ${#main[@]}" >&2; exit 1; }

version="$(unzip -p "${main[0]}" fabric.mod.json | jq -r .version)"   # 1.0.0+26.4
game="$(sed -n 's/^minecraft_version=//p' gradle.properties)"

[ "${version%%+*}" = "${tag#v}" ] || { echo "tag $tag does not match version $version" >&2; exit 1; }
[ "${version#*+}" = "$game" ]     || { echo "version $version is not built for $game" >&2; exit 1; }
[ "$(basename "${main[0]}")" = "bikemod-$version.jar" ] || { echo "unexpected jar name" >&2; exit 1; }

case "${tag#v}" in 0.*) channel=beta ;; *) channel=release ;; esac
previous_tag="$(git describe --tags --abbrev=0 --match 'v[0-9]*' "$tag^" 2>/dev/null || true)"

{
  echo "version=$version"
  echo "channel=$channel"
  echo "game=$game"
  echo "previous_tag=$previous_tag"
} >> "$GITHUB_OUTPUT"
```

### The Modrinth upload, safe to re-run

```bash
#!/usr/bin/env bash
# .github/scripts/publish-modrinth.sh
set -euo pipefail
: "${MODRINTH_TOKEN:?}" "${MODRINTH_PROJECT_ID:?}" "${VERSION:?}" "${CHANNEL:?}" "${GAME_VERSION:?}" "${JAR:?}" "${NOTES:?}"

api=https://api.modrinth.com/v2
auth=(-H "Authorization: $MODRINTH_TOKEN" -H "User-Agent: r4stered/bikemod/$VERSION")

# 1. The token must be able to see the project, or a 404 below proves nothing.
curl -sS --fail -o /dev/null "${auth[@]}" "$api/project/$MODRINTH_PROJECT_ID"

# 2. Is this version number already there?
encoded="$(jq -rn --arg v "$VERSION" '$v | @uri')"
status="$(curl -sS -o existing.json -w '%{http_code}' "${auth[@]}" "$api/project/$MODRINTH_PROJECT_ID/version/$encoded")"
case "$status" in
  200)
    want="$(sha512sum "$JAR" | cut -d' ' -f1)"
    have="$(jq -r '.files[] | select(.primary) | .hashes.sha512' existing.json)"
    [ "$want" = "$have" ] || { echo "Modrinth has $VERSION with a different file" >&2; exit 1; }
    echo "Modrinth already has $VERSION; nothing to do"
    exit 0 ;;
  404) ;;
  *) echo "Modrinth lookup failed: HTTP $status" >&2; exit 1 ;;
esac

# 3. Upload. `data` must come before the file part.
jq -n \
  --arg project "$MODRINTH_PROJECT_ID" --arg version "$VERSION" \
  --arg channel "$CHANNEL" --arg game "$GAME_VERSION" --rawfile changelog "$NOTES" '{
    project_id: $project,
    name: ("Bikemod " + $version),
    version_number: $version,
    changelog: $changelog,
    version_type: $channel,
    game_versions: [$game],
    loaders: ["fabric"],
    environment: "client_and_server",
    dependencies: [{project_id: "P7dR8mSH", dependency_type: "required"}],
    featured: false,
    status: "listed",
    file_parts: ["file"],
    primary_file: "file"
  }' > data.json

curl -sS --fail-with-body -X POST "$api/version" "${auth[@]}" \
  -F "data=@data.json;type=application/json" \
  -F "file=@$JAR;type=application/java-archive"
```

Modrinth has a staging server (`staging-api.modrinth.com`, [docs](https://docs.modrinth.com/api/)) with its own accounts; pointing `api` at it is a way to rehearse the upload without touching the real site.

### `.github/release.yml` shape

```yaml
changelog:
  exclude:
    labels:
      - skip-changelog
  categories:
    - title: Breaking changes
      labels: [breaking]
    - title: New
      labels: [enhancement]
    - title: Fixed
      labels: [bug]
    - title: Dependencies
      labels: [dependencies]
    - title: Other changes
      labels: ['*']
```

`enhancement` and `bug` exist in the repo today; `breaking`, `dependencies` and `skip-changelog` do not. The label set is the spec's to choose.

### Alternative: Gradle plugin blocks

If the spec prefers a plugin over the script, replace only the upload in step 3; keep the lookup guard.

```groovy
// mod-publish-plugin 2.2.1; run as: ./gradlew publishModrinth
plugins { id 'me.modmuss50.mod-publish-plugin' version '2.2.1' }

publishMods {
	file = jar.archiveFile
	version = project.version                     // 1.0.0+26.4
	displayName = "Bikemod ${project.version}"
	type = project.version.toString().startsWith('0.') ? BETA : STABLE
	changelog = providers.environmentVariable('CHANGELOG').orElse('No changelog')
	modLoaders.add('fabric')
	maxRetries = 1                                // a retried upload could post twice
	dryRun = providers.environmentVariable('MODRINTH_TOKEN').getOrNull() == null

	modrinth {
		accessToken = providers.environmentVariable('MODRINTH_TOKEN')
		projectId = 'XXXXXXXX'                    // the 8-character id, not the slug
		minecraftVersions.add(project.minecraft_version)
		environment = CLIENT_AND_SERVER
		requires('fabric-api')
	}
}
```

```groovy
// Minotaur 2.10.0; run as: ./gradlew modrinth
plugins { id 'com.modrinth.minotaur' version '2.10.0' }

modrinth {
	token = System.getenv('MODRINTH_TOKEN')
	projectId = 'XXXXXXXX'
	versionNumber = project.version.toString()
	versionType = project.version.toString().startsWith('0.') ? 'beta' : 'release'
	uploadFile = jar                              // not remapJar on 26.x
	gameVersions = [project.minecraft_version]
	loaders = ['fabric']
	environment = 'client_and_server'
	changelog = System.getenv('CHANGELOG') ?: ''
	dependencies { required.project 'fabric-api' }
}
```

With either plugin the token is in the environment of a Gradle run, so the `publish` job needs Java and the build again, and must be sure it uploads the same jar that was attested.

### Human checklist for Modrinth

- [ ] Decide whether Bikemod can meet Content Rules section 6 (AI) for a public listing. If not, decide between an unlisted project and no Modrinth release.
- [ ] Create a Modrinth account.
- [ ] Create a project: type Mod, name `Bikemod`, slug `bikemod`. Leave it a draft.
- [ ] Write down the 8-character project id; save it as the Actions variable `MODRINTH_PROJECT_ID`.
- [ ] Fill in: summary, description (125+ characters), licence MIT, source and issue links, tags.
- [ ] Fill in Disclosures truthfully ("Contains AI-generated content", with the code / assets / text options that apply).
- [ ] Add an icon only if it is not AI-made; same for any gallery image.
- [ ] Create a personal access token at <https://modrinth.com/settings/pats>: scopes Create versions, Read projects, Read versions; set an expiry and a reminder to rotate it.
- [ ] In GitHub: environment `release`, limited to tags `v*`, with the secret `MODRINTH_TOKEN`.
- [ ] In GitHub: a tag ruleset for `v*` (no update, no delete); optionally "Enable release immutability".
- [ ] Push the first tag. Check that the version shows on the draft project with environment "Client and server, required on both" and Fabric API as a required dependency.
- [ ] Press "Submit for review" and answer the moderators.

## Open questions

Things this research could not settle. The first is the big one.

1. **Can Bikemod be listed publicly on Modrinth at all?** Rule 6.2 bars projects whose contents are "primarily or entirely a product of AI output"; the map has the agent writing the code and making the art. Needs the driving dev: how much of the work is theirs, what the disclosure will say, whether "unlisted" is an acceptable fallback, and where the icon and screenshots come from. Deserves its own ticket; it also touches the "Modrinth listing" item on the map.
2. **Pull request labels.** Notes grouped by label are only as good as the labels. Which labels, who sets them (the agent that opens the pull request?), and should CI fail a pull request with none?
3. **Notes for players.** Keep GitHub's "by @name in <link>" tails, "New Contributors" and "Full Changelog" in the Modrinth changelog, or trim them?
4. **Is a `0.x` GitHub release a "prerelease"?** If yes, the repo has no "latest" release until 1.0.0, because "Drafts and prereleases cannot be set as latest" ([REST docs](https://docs.github.com/en/rest/releases/releases#create-a-release)).
5. **Version title on Modrinth** (`name`): `Bikemod 1.0.0`, or with the game version as Fabric API does (`[26.4] Fabric API 0.169.3+26.4`)?
6. **Script or plugin for the upload.** This file recommends the script; mod-publish-plugin is the fallback. Either fits the workflow above.
7. **Pre-release tags** such as `v1.0.0-rc.1` are not covered by the settled rules; the tag filter above ignores them.
8. **Are later versions held for review?** The source shows uploaded files are queued for an automated scan. Whether a new version of an approved project is ever hidden until a person looks was not confirmed.

## Not verified

- No upload was made. That a draft project takes API uploads, and that the script's payload is accepted, rest on reading the server source and docs.
- How long Modrinth review takes; no primary source gives a number.
- CurseForge name check (blocked, and out of scope).
- Minotaur's Loom auto-detection with `net.fabricmc.fabric-loom` 1.19; mod-publish-plugin with the configuration cache on (Fabric API passes `--no-configuration-cache` on its release run).
- `gh release view` finding a draft by tag, and `gh attestation verify` with the default workflow token: expected to work, not run in a workflow here.
- Which exact token permission the generate-notes call needs inside Actions; the sketch gives the job `contents: write`, which the release needs anyway.
- That a second build of the same commit gives a byte-identical jar. The sketch does not rely on it; the hash check reports it.
- There is no `26.4` branch of `fabric-example-mod` yet (default is `26.3`); build facts above come from that branch plus Fabric's 26.4 post.
