# Public API vs internal plumbing

- **The line between the two is one question: can a bot *write the name down*?** A type it can only ever
  *receive* — from a factory, as an event, as a return value — belongs in `internal`, however public its
  methods are. The `CaptureSource` implementations (`Desktop`, `Monitor`, `NamedWindow`, `SessionSource`)
  only ever arrive from `CaptureSource.desktop()/monitor()/window()` and `Source.current()`, and the
  observation stack (`Bots`, `BotObserver`, `Surface`, `ClickEvent`, `MatchEvent`, `SwipeEvent`) only ever
  reached `internal.observe.IpcObserver`, so all of them are `internal`. **The palette mirrors this**: a
  class that leaves `api` leaves the palette.

- **The palette is the plugin's steps.** `plugin/SdkPalette` offers an `api` class (its own menu entry) with
  `offer`, and hides, labels, leads (`byDefault`), fills, marks as read off the screen or untraced a member by
  method reference; the library carries no mark of it (2026-12-19, plugin engine phase 4: the annotations
  `@Palette`, `@Hidden`, `@Fills`… went). A value type is never offered: what an offered call takes or returns
  is catalogued by reach (the recognition set — imports, "does `Point` mean ours or `java.awt`'s"), and plumbing
  no offered call reaches (`Debug`, `Watchdog`, `Session`) is not catalogued at all (2026-09-30; facades are
  alphabetical). The host reads it as `SdkPlugin.catalog()`; members are discovered in the class file's own declaration order
  (`SourceOrder`, alphabetical on any failure). **Constructors are not catalogued**: a palette entry inserts
  a *call*.

- **Nothing records into a method.** 🗺's *Record into* appended typed map calls to an activity's body; it went
  with flows on 2026-11-09. What a screen does is a `Do` field of it. The macro recorder's `@Records` marks and
  `PictureAt` went on 2026-10-22: they wrote raw clicks at a spot.

- **No `api` signature may name a type a bot cannot write**: not `internal` (`PluginLayersTest`, by
  reflection), and not `botmaker-shared` or OpenCV, which are freely breakable. `ImageTemplate.getMat()`
  (`org.opencv.core.Mat`) is package-private for this reason, a window handle is reached through
  **`internal.capture.WindowBacked`** (`WindowBacked.of(source)`), an emulator source is
  `CaptureSource.emulator(name)`, and OCR lives here rather than in shared (`api.text`; `internal.ocr` the
  engine). **`../docs/refactor/22-api-audit.md` is the record** of the shared audit.

- **`com.botmaker.sdk.api.*` is what a bot writes, in packages named by what a bot does** (2026-10-01):
  `api.bot`, `api.screens`, `api.plan`, `api.capture`, `api.input` (`Mouse`, `MouseButton`, `Keyboard`, `Key`, `Combo`,
  `KeySequence`), `api.time` (`Wait`, `Time`), `api.vision`, `api.text` (OCR), `api.geometry` (`Point`,
  `Rect`, `Size`), `api.sound`, `api.random` (`Chance`), `api.console` (`Debug`).
  The plugin module's are `api.ask` (`Ask`), `api.values` (`SdkValue`) and `api.explore` (the exploring runs):
  **no package has classes in both modules**, or a host refuses the library (`PluginLayersTest`, 2026-12-21).
  **The `api` root holds no classes**. Plumbing the plugin half needs and a bot never names is public in
  `internal`: `internal.launch` (`Game`, `Target`, `LaunchTarget`), `internal.emulator`, `internal.bot`
  (`Session`, `Watchdog`, `BotStuckException`), `internal.capture.Window`.
  **One exception (2026-11-04, the user's call): `api.values.SdkValue.Holder`.** A bot never names it, but the
  contract checks at compile time that a value's holder is a constant of the enum its marker's `Id` names
  (`enum Id implements ManagedId<Holder>`), so it sits beside `Id`. The `ManagedId` it names is a contract type
  in an `api` signature; it counts as the annotation exception.

- **The package tree is `api` / `internal` / `plugin`, and nothing else** (`../docs/refactor/34-plugin-package-tree.md`,
  enforced by `plugin/PluginLayersTest`). `api` and `internal` are what a bot links: no JavaFX, no toolkit, no
  `com.botmaker.sdk.plugin` name. `plugin/` is the Studio half: `SdkPlugin` (the declaration),
  `SdkToolbarItems`, `types/` (`SdkTypes`, `RunTypes`, `ScreenTypes`, `PlanTypes`, `CaptureTypes`, `SettingsTypes`),
  `editors/`, and one package per feature — `map`, `plan`, `pictures`, `screen`, `source`, `settings`, `view`
  (what Remote Pilot shows of a run), `emulator`, `launch`, `setup`. **No class under `plugin/` reads or writes Java text**: an
  editor reads the value the host hands it and hands one back.

- **`api.*` breaks freely (2026-10-01, the maintainer's ruling).** Studio's refactor-safe upgrade drops a
  statement whose method is gone, so the never-delete rule, its japicmp gate and the "2.0.0 is the one
  sanctioned break" wording are retired. Delete outright; no `@Deprecated` is owed.

- **A rename or removal says nothing in the SDK** (2026-10-16): `@ReplacedBy` and `ApiPointersTest` went. A
  bot's author carries a bot over with `@Migrate` rules in the bot (contract's `com.botmaker.plugin.api.meta`),
  which Studio resolves against the jar the bot moves from, so an element may go in one release with no
  deprecated overlap. Say what replaced what in `CHANGELOG.md`, which is what the author reads.
