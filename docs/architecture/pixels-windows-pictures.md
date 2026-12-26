# Pixels, windows and pictures

- **This plugin grabs its own pixels**, through `botmaker-shared`; the contract has no capture service.
  `plugin/screen/EditorFrame` has two `grabAsync` overloads and the second is not the first with a flag: an
  editor samples the target *as it is*, while a capture raises the window first so what it saves is what is
  on screen (at whatever size it is — a picture records where it was cut on its constant, `.at(Rect)` and `.in(Size)` when the frame
  is not the bot's screen size, and the matcher rescales against that). A blank per-window
  grab on Wayland falls through to a desktop capture cropped to the window. `EditorFrame.Failure` tells *no
  target* from *the grab came back blank*, because they send a user to two different places.
- **No named place in the bot's pixels** (`Zone` 2026-10-11 to 2026-11-09; `Spot` went 2026-10-15, a bot clicks
  pictures, never places): a box the bot reads or acts in is an `Area` measured from a picture in that picture's own
  widths and heights (`screens.md` § Areas), so it follows the game's scale and layout as the picture does. Only a
  capture crop (`CaptureSource.region`) is still a plain `Rect`.
- **The whole desktop is read through shared's `ScreenCapture`**, the grab a bot uses too (Robot, or under
  Wayland the first installed of Spectacle, grim, gnome-screenshot). There is no second desktop grab here.
- **One overlay, `plugin/screen/ScreenOverlay`**: a rubber band, a point lens and a colour lens over a frozen
  frame. Each shows a hint, previews the exact numbers it will write (through the slot's `PickSpace`), and
  cancels on Esc or a right-click; over a frame it is promoted above fullscreen windows (`OverlayStage`).
- **`OverlayStage` is here, not in the toolkit**: the raise is shared's
  (`NativeControllerFactory.promoteOverlayAboveFullscreen`), and the toolkit names no BotMaker upstream but the
  contract. The capture surfaces are deliberately ownerless, so a user can minimise the editor and keep
  capturing, and opt out of theming with the toolkit's `Styles.UNTHEMED`.
- **The pictures are this plugin's folder** (`plugin/pictures/TemplateLibrary`, keyed on
  `StudioServices.resourcesDir()`, with `TagCatalog` and `TemplateManifest`; since 2026-10-30 that is
  `plugins/com_github_botmakerdev_botmaker_sdk/sdk_plugin/` (the plugin module's coordinate, 2026-12-21) of the resources, a path in the Java is under it, `images/ore.png`,
  and `TemplateSource` looks there first, then at the root; `ResourceMove` moves an older bot's), and **their names are
  `Pictures` constants changed by binding**: `TemplateUses` maps a file to its constant and calls the
  contract's `PluginValues` open-set operations on `SdkValues.PICTURES` (`uses`, `add`, `rename`, `repoint`,
  `remove`); Studio resolves the constant, compiles each change as the whole bot and refuses one that breaks
  it. A path literal a user wrote is not rewritten, and a constant written by hand is not renamed. A change of several
  writes goes through `plugin/pictures/Together`, one step of the undo or nothing: a delete takes the picture off its
  screens and removes its constant (`remove`), and a repoint of several pictures declares the replacement once. What a
  delete would leave is read only (`usesLeft`), so asking writes nothing. Naming a capture (`TemplateNaming`, one class for one crop
  and a batch) refuses blank, taken and reserved names with one wording.
- **The pictures are managed in 🗺 Screens ▸ 🖼 Pictures** (2026-11-09; the 🖼 Manage Pictures window before):
  `ResourceManagerDialog.view` is a view of the Screens window's rail, built once and re-read each time it is shown
  again, its dialogs owned by the Screens window. That window is modeless, so a picture's recapture no longer
  hides it. A new picture is cut from the Screens panel, which opens `CaptureTemplates`; ✂ Capture Templates has no
  toolbar button of its own.
- **The Remote Pilot is the core's feature** (2026-11-27, `botmaker-core` `pilot/`; this plugin keeps no server, tunnel,
  token or dialog). It gives the core what a run shows through `views(SdkViews.class)` (`plugin/view/SdkRunView`,
  `RunView`), turning a telemetry frame into the phone's message with `plugin/view/TelemetrySerializer`. Telemetry
  crosses as `TelemetryFrame` bytes (`Runs.onTelemetry`), decoded with the shared codec the bot encoded it with —
  **strings and bytes cross the contract, shapes do not**.
- **The pilot streams and drives only what the project names** (2026-11-26; these classes are `botmaker-core`'s
  `pilot/` since 2026-11-27): a window or emulator that is not
  there is no frame and no input, with the reason sent to the phone (`PilotRoute.Missing`,
  `TargetCapture.whyNothing`). The screen is streamed only when the capture source is the desktop or a monitor.
  A Funnel is turned off by a shutdown hook, and `PilotPreferences.funnelOwner` lets the next start clear one
  a crash left.
- **A phone's input and stream are bounded** (2026-11-26, in `botmaker-core` since 2026-11-27): a held button belongs to the client that pressed it
  (`PilotInputService`), a tap on a covered `:0` window raises it or is refused, and each client has its own
  `SendQueue`, so a stalled phone blocks nothing. Asking for the state never switches `:0` to real device input.
