# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

The **BotMaker SDK** is two Maven modules (2026-12-19, plan `../docs/superpowers/plans/2026-12-19-sdk-split.md`), under
the aggregator `pom.xml`:

- **`sdk`**, the runtime library that user bots compile against (`com.github.BotMakerDev.botmaker-sdk:sdk`): `api` and
  the runtime of `internal`. It depends on **botmaker-shared**, **botmaker-session**, and **botmaker-bot-api**; it
  names no contract type and carries no palette mark (`LibraryLayerTest`, 2026-12-19). It reaches its host through
  `internal.host.RunHost`.
- **`sdk-plugin`**, **plugin #1** (`SdkPlugin`, `com.github.BotMakerDev.botmaker-sdk:sdk-plugin`, formerly
  `com.github.BotMakerDev:botmaker-sdk`): `plugin`, and the classes that only it uses under `api` and
  `internal`, in packages the library does not have, or no host loads the SDK (`PluginLayersTest`, 2026-12-21:
  `api.explore`, `api.values`, `api.ask`, `internal.values`, …). It depends on the
  library, the contract at `compile` (a bot has `@Param` and `@SdkValue`'s `@ManagedMarker`), **botmaker-plugin-basics** (its module `basics-plugin`),
  **botmaker-plugin-host** and **botmaker-java**, which brings JDT (a call's values are spelled as Java through the
  value grammar, in the bot's own JVM, by plugin-host's `RunSpeller`, bot-api's `ValueSpeller`), and
  **botmaker-plugin-toolkit**. Its palette is `SdkPalette`, steps naming the classes it offers from both modules and
  what menus and the run's trace say of their members. Its tests
  use the library's test jar (`MapFixtures`, `tree/`); `samplebot` and `SampleBotCompileTest` are here.

The sibling **botmaker-studio** app (`../botmaker-studio`) loads the plugin off an open project's classpath and never
depends on it.

This file states what is true now. How it got here — the generated sources, `activities.json`, `Wire`,
`capture.json`, the seeds, the codecs, and every dated section this file carried until 2026-09-28 — is in
`../docs/refactor/31-umbrella-history.md` (*SDK*), and the old text itself is `git show 8d2cfe4:CLAUDE.md` in
this repository. Search there before re-deriving a decision.

The architecture is in `docs/architecture/`, one file per section (moved there unchanged on 2026-10-05).

Graph algorithms over the screen map (paths, costs, presence, followers, traps) live in
`internal.screens.MapGraph`, on JGraphT, and nowhere else (2026-11-22).

## Read before touching

| Touching | Read (`docs/architecture/`) |
|---|---|
| what goes in `api` vs `internal` vs `plugin`, `SdkPalette`, recording, renames and removals | `api-vs-internal.md` |
| a class in `api.*` (`vision`, `text`, `bot`, `capture`, `ask.Ask`, `BotSettings`, `Run`) | `what-the-api-holds.md` |
| `api/plan`, `Do`, `Goals.java`/`Plans.java`, `internal/plan` (the plan run) | `screens.md` |
| `internal/*` (`observe`, `config`, `ocr`, `trace`, …) | `internal.md` |
| `Sdk.java`, `Pictures.java`, `SdkValues` | `plugin-values.md` |
| `SdkPlugin`, `SdkTypes`, `RunTypes`, `PlanTypes`, `CaptureTypes`, `SdkToolbarItems` | `declaration.md` |
| `plugin/editors`, a slot editor, a screen pick | `editors.md` |
| `EditorFrame`, `ScreenOverlay`, `OverlayStage`, `TemplateLibrary`, `plugin/view` (what Remote Pilot shows of a run) | `pixels-windows-pictures.md` |
| an `org.opencv` type, `ImageTemplate`, matching | `opencv.md` |
| `api.capture`, desktop capture, `Mouse.click` under Wayland | `screen-capture.md`, `../docs/display-pipeline.md` |
| `internal.emulator` (`Emulator`, `Emulators`) | `emulator.md` |
| `api/screens`, `internal/screens`, `plugin/map`, Discovery's tools (`MapTools`, `ScreenEdits`, `MapEdits`) | `screens.md` |

## Planning

For large changes, write the plan to a dedicated plan file before starting implementation, so work
can be resumed if a session is interrupted.

A finished change writes `CHANGELOG.md` under `## [Unreleased]`. There is no roadmap file (2026-11-10).

## Commands

```bash
mvn compile        # Build both modules
mvn test           # Run tests (JUnit Jupiter)
mvn -pl sdk test   # The library's alone
mvn install        # Install to ~/.m2 at the coordinates a bot resolves (see Local dev)
```

There are no `main`-method entry points a bot calls. Everything under `sdk/src/main` is reachable from a generated
bot, and everything that verifies it is JUnit under `sdk/src/test`; the plugin's under `sdk-plugin/`. A new
diagnostic goes in `src/test` of its module, with the JUnit the rest uses.

## Publishing

The SDK is consumed by **bot projects** (not by Studio), via JitPack as
`com.github.BotMakerDev.botmaker-sdk:sdk-plugin:<tag>` (which brings `…:sdk`). JitPack builds each git tag on demand
and serves each module under that coordinate, the groupId both module poms write; a tag's pom carries its release version and `main` a `-SNAPSHOT` (umbrella doc 43). **The maintainer
owns the SDK → JitPack publish — don't push or publish the SDK yourself;** releases are cut from the
umbrella with `sluice`. The whole `CHANGELOG.md` is copied into the jar as
`META-INF/botmaker/changelog.md` and `icon.png` as `META-INF/botmaker/icon.png`, where Studio reads every
plugin's (`botmaker-plugin-parent`, which both module poms name, copies them; `sdk-plugin` points its
`plugin-files` at the repository's root, and `sdk` turns it off).

### Local dev (test SDK changes without pushing a tag)

A bot pins `com.github.BotMakerDev.botmaker-sdk:sdk-plugin:<version>` (one still naming the former
`com.github.BotMakerDev:botmaker-sdk` is moved by Studio's upgrade), and `~/.m2` is checked before JitPack. Install
the SDK and what it builds on at their `main` `-SNAPSHOT` from the umbrella root:

```bash
mvn -pl botmaker-sdk/sdk-plugin -am install     # shared, session, contract, toolkit, host, basics, then the SDK
```

Both module poms name the repository's `pom.xml` as `<parent>` and carry no version or pin of their own: the
version, every upstream pin (properties) and their versions (`dependencyManagement`) are the repository pom's, the one
pom sluice reads and `versions:set` moves. Its own `<parent>` is `botmaker-plugin-parent`, whose flatten publishes
each module's pom without a parent.

Re-run it after each SDK edit; a bot pinned to the SDK pom's `-SNAPSHOT` resolves the fresh jar on its next
classpath resolve, and Studio's **Project ▸ Plugins & Libraries ▸ Reload plugins** re-opens the plugin loader over it. A dev-run
Studio (`AppVersion.isDevBuild()`, no jar manifest) lists local `*-SNAPSHOT` SDK builds first in its version
dropdowns, labelled `(local build)`; a packaged Studio never shows them.

## Code Style

Prefer **functional OOP**: minimize mutable class fields to avoid state-related bugs. Favor immutable
values (`record`s like `MatchResult`, `RawMatch`, `Point`/`Rect`/`Size`) and pure transformations;
pass dependencies in via parameters rather than holding mutable fields or static/singleton state.

**The three geometry types are records of `int`s, and both halves of that are deliberate.** They are
immutable, so `equals` is value equality and a getter hands back its field rather than a defensive copy —
don't reintroduce one. They are `int` because every producer is a pixel and every consumer is an input event
the native layer delivers at a whole pixel. **A fraction is rounded where it is created, never carried** —
`Rect.center`, `MatchResult.center`, `Pixel`'s centre of mass, `Mouse.drag`'s interpolation.
Keep side effects (screen capture, native library loading, process launching) at the edges. The
static facades (`ImageFinder`, `ImageClicker`, …) are stateless dispatchers.

## Rules

- **A type a bot can only receive, never write down, is `internal`**; the package tree is `api` / `internal`
  / `plugin` and nothing else (`PluginLayersTest`, `../docs/refactor/34-plugin-package-tree.md`).
- **No `api` signature names an `internal`, shared or OpenCV type.** `api.*` breaks freely (`api-vs-internal.md`).
- **Removing or reshaping an `api` element takes two releases** (2026-10-28): release N keeps it
  `@Deprecated(forRemoval = true)` and adds its `@Migrate` rule to `plugin/Migrations` (written with `value =`,
  compiled here against the element still present), unless its own body is one (`holding(x) { return members(x); }`,
  2026-12-16: `plugin validate` says which are not); release N+1 deletes the element and its rule together. Studio
  reads the rules from the SDK's sources jar; a bot's own rule wins (`../docs/refactor/25-compatibility.md` §8).
  Move the sample bot off the deprecated element in N, so `SampleBotCompileTest` stays green in N+1. One
  exception: flows (`api.flow`, `Outcome`, `ActivitySwitch`, `Routine`) were deleted outright on 2026-11-09, the
  user's call, with no deprecated release and no rule.
- **The palette is `plugin/SdkPalette`, its steps only**: it offers a class, hides, labels, fills and marks a member;
  the library carries no mark, and value types are reached, never offered (2026-12-19, plugin engine phase 4).
- **No class under `plugin/` reads or writes Java text**; an editor reads the value and hands one back.
- **Nothing is stored outside the bot's Java (`Sdk.java`, `Pictures.java`, its private `params/`) and run properties; no reader of
  the old files** (`plugin-values.md`); what a run learned of the game is the SDK's value of this PC (`DoneRecords`,
  `Runs.java`, keyed by instance and game, 2026-11-15), written by the run through `RunHostValues`. A managed value's shape changes freely: nothing converts it, and
  Studio's upgrade repairs what no longer reads (`../docs/refactor/25-compatibility.md` §12).
- **A type is declared once, in `plugin/types/SdkTypes`**; the two string factories in `declaration.md` stay.
- **All OpenCV loading goes through shared's `OpenCvNative.ensureLoaded()`** (`opencv.md`).
- **The Tess4J / lept4j / bytedeco pins move together** (`internal.md`, `pom.xml`).
- **A debug line never writes its own `[Name]`, and a line that only echoes a public call is not written**
  (`internal.md`, `../docs/refactor/40-run-trace.md`).
