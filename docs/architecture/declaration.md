# Declaration

- **`SdkPlugin` is one declaration** on the contract's `DeclaredPlugin`:
  `StudioPlugin.declare().types(SdkTypes.class, RunTypes.class, …).editors(…).values(SdkValues.class)
  .toolbar(…).runOverlay(…).overlay(…).assistant(…).trial(Bot::trial).readiness(…)`. It names no id and no
  name: the pom's `botmaker.plugin` property names the class, its coordinate is the plugin's id and its
  `<name>` (*BotMaker SDK*) what Studio shows (2026-10-27). Every surface is named by its holder class
  (2026-10-28), which implements the step's holder interface and lists what it gives (`SdkTypes.types()`,
  `SdkEditors.editors()`, `SdkToolbarItems.toolbar()`, `SdkAssistant.tools()`, …); the host builds it only when it
  asks, so constructing the plugin links nothing (`SdkPluginHeadlessTest`: a headless host constructs it too, and
  `javafx-controls`, the toolkit and ZXing are `optional` here). `onProjectOpened`/`onProjectClosing`
  bind the game button, readiness, the VM keeper and `SdkLog` (the plugin half's warnings, to
  `StudioServices.log()`) to the open project. `SdkPluginSurfaceTest` runs the
  toolkit's `PluginTests.assertDeclared` and `assertListsEveryField` over every holder.
- **The overlay editor's part is `plugin/overlay/SdkOverlay`.**
  - It declares no targets since 2026-11-09: they were activity bodies, gone with flows.
  - The watched screen is `Sdk.captureSource()`.
  - The probes are `SdkProbes`, which use `ImageFinder.bestMatch` and the project's confidence. A click's
    probe is `Probe.acting`.
  - The tools are `SdkTools`, with `PictureCuts` for the save.
- **The assistant's tools are `plugin/assist/SdkAssist`.**
  - Writes hop to the FX thread through `FxCall`, the only class there that links JavaFX.
- **A type is declared once, in `plugin/types/SdkTypes`**, as a contract `PluginType.value(X.class)` whose
  steps ask for the fresh value, the editor (`() -> X::editor`) and the Java (`writtenAs(Owner::factory,
  X::part, …)`, `writtenAsRecord()`, `writtenAsEach` or `writtenAsConstant()`). A result nobody edits is
  declared by the host: `SdkPalette` names its method in a `fills(Vision::lastMatch, "Picture match")` step. A part never picked on its own is `ComponentType.part(X.class).writtenAs(…)`, a
  field of a holder `SdkPlugin` names; a `Run` is its parts (`RunTypes`), a `CaptureSource` six calls
  (`CaptureTypes`). The host takes what each holder's `types()` and `components()` list, in that order, which
  is the menu's order and the order two shapes of one class are tried. Adding a type is one constant, listed.
- **Factories are method references, with one string exception that stays**:
  - `CaptureTypes`' `REGION` and `REGION_CHAIN` name `CaptureSource.region` through `Ref.member`, because the static
    `region(src, r)` and the instance `src.region(r)` share a name and an arity and javac cannot reference
    either, and both are what a bot writes — a new-named factory would still leave this one.
  It is not to be proposed for removal again without new facts. (The second, `FlowTypes`' activity body
  written as the text `Collect::body`, went with flows on 2026-11-09.)
- **Toolbar buttons are `SdkToolbarItems`**: one `ToolbarItem.id(…)` constant per button, each pressing its
  feature's own `open(ActionContext)` (`ScreenMap.open`, `SourcePicker.choose`,
  `CaptureValue.pointHere`, …). Nothing holds a project in a static: a feature takes `StudioServices` from
  the context it is handed. The bar holds six: the game button, 📱 Emulators, 👤 Accounts, 🗺 Screens,
  ⌖ Point bot at… and ✂ Cut picture (`onBar(10)`, `20`, `30`, `60`, `100`, `110`; the last two were the
  overlay's until 2026-11-13; 🎮 Pilot is Studio's own button since 2026-11-27; one flat order since
  2026-10-28, when toolbar groups went: Studio gives the plugin a tab of its own). 🎯 Goals, 🖼 Manage Pictures and ✂ Capture
  Templates left the bar on 2026-11-09 (spec `2026-11-09-screens-rail-design.md`): Pictures are a view
  of the Screens window's left rail (`plugin/map/ScreensRail`, each built by its class's `view(…)`), Goals a tab beside
  its map (`SidePanel`), and Screens cuts pictures from its panel.
