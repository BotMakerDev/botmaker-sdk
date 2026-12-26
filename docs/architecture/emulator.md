# Android emulator (`internal.emulator`, since 2026-10-01; a bot writes `CaptureSource.emulator(name)`)

The emulator **capability** — the dadb transport (`AdbDevice`) and product discovery (`Platforms`,
`BlueStacks`/`LdPlayer`, `WindowsRegistry`, `EmulatorInstance`) — lives in **shared**
(`com.botmaker.shared.emulator`), because both the SDK (connect at runtime) and the plugin's picker need it.
dadb therefore comes in transitively via shared — it is **not** a direct SDK dependency.

The SDK owns only the facade `internal.emulator`: **`Emulator implements CaptureSource`** (wraps a shared
`AdbDevice`; `origin()` is `(0,0)` so a match's coords are already emulator pixels and the whole vision/click
stack works unchanged; `click(Point)` → `adb input tap`) and **`Emulators`** (static discovery over shared's
`Platforms`: `list`/`first`/`named`/`connect`, plus `use()`/`use(String)` connect-and-set-`Source` shorthands).

## The Emulators window (2026-11-12)

Spec `../docs/superpowers/specs/2026-11-12-emulators-window-design.md`, plan `…/plans/2026-11-12-emulators-window.md`.

- **The configuration is the SDK's values of this PC** (`plugin/emulator/host`): `@SdkHostValue`, seven method
  values in three host holders (`Emulators.java`, `Instances.java`, `Accounts.java` in
  `UserDirs.config()/plugins/com_github_botmakerdev_botmaker_sdk/sdk_plugin/`), each a list of text rows
  (`HostSettings.of(new HostSettings.Setting("ldplayer", "screen", "1080x1920@320"))`). The types are under
  `plugin`, not `api`: no bot names them and no run reads them. `HostConfig` turns the rows into shared's
  `EmulatorConfig` and back, keeping every row it does not understand; rows of text are what lets an older BotMaker
  keep a newer one's field, product or account kind. No password is a value.
- **What is not a value** (saved filters, the applies log) is JSON in that folder's `state/` (`HostConfig.stateDir`).
- **Used by** is remembered, not read: a plugin sees only the open bot, so `UsedBy.remember` notes the bot beside the
  instances its `launchTargets` name each time one is opened in a host with a screen (the user's call).
- **The window** (`plugin/emulator/window`): `EmulatorsModel` has no JavaFX and owns the rows, the columns' text
  and order, the filters and their saved form; `EmulatorsWindow`, `EmulatorsTab` and `InstancesTab` draw one
  `Snapshot`, read again by Refresh and after each operation. The window opens on `ReferenceDevicesTab`
  (2026-12-06): a card per reference version and renderer (`ReferenceDevicesModel`, no JavaFX), this PC's settings
  for all of them (`HostConfig.changeReferencePc`), and `EmulatorsTab`, the other emulators, folded at its bottom. `ApplyPlan` says what an Apply would do and is its
  operation: shared's `Apply`, then `InstanceChanges` (accounts, games), queued on shared's `EmulatorOperations`,
  which is the process's and outlives the window. A batch's `Passwords` are asked in the window's own dialog and
  cleared when its last operation ends.
- **A layer's view and the configuration grid**: `ConfigViews` (no JavaFX) turns one `Target` (an emulator or an
  instance) into its setting, account and game rows, each with where its value comes from and, for an instance, what
  it holds now; every change is a pure `EmulatorConfig` → `EmulatorConfig` written through `window.change`. The same
  class lays out the Configurations grid (a column per layer, the configured instances not found last), `compare` and
  `copy`. `ConfigView` draws a layer over the tab it was opened from, `ConfigurationsGrid` the grid, in a window of its own
  that an other emulator's *Configure…* opens (the Configurations tab until 2026-12-06), and
  `ConfigDialogs` asks a value, an account (a name and a note, never a password) or a game. A value is typed as it is
  shown (`1080x1920@320`, `4 GB`, `on`), not through the SDK's slot editors: these are not a bot's values. No export
  or import: a PC's configuration is that PC's (the user's call).
- **The Running tab and the live screen**: `RunningModel` (no JavaFX) groups the running instances and the stopped
  ones a bot expects, parses Android's `/proc/stat`, `/proc/uptime` and `/proc/meminfo`, weighs starts against
  `WindowsEmulatorChecks.availableMb()`, and maps a click on a drawn screen to the frame's pixels. `RunningTab` reads
  each running instance on one thread of its own every two seconds, only while the tab is shown, and updates its card
  in place; each showing has its own `RunningReader`, whose connections no other touches. `LiveScreenDialog` opens by itself the first time an operation needs the user; its frames, taps and
  typing share one thread and one ADB connection, and typing goes through `AdbDevice.text`, which logs the length
  only. The open bot's run is the contract's `Runs` (stop only: the contract has no *open run*).
- **Clone, Rename, Delete and the rename hand-off**: `ManageActions` puts shared's `InstanceManager` behind the
  Instances tab's row menu (`ManageModel`, no JavaFX, has the words and the offered name); a console's work is an
  operation, BlueStacks' manager is opened. A rename moves the instance's rows (`HostConfig.rename`) and adds a row to
  the host value `INSTANCE_RENAMES` (old key → new key, chains collapsed, `InstanceRenames.recorded`); a delete drops
  both (`HostConfig.forget`). A launch target names an instance by its name only, so `InstanceRenames.moves` maps an
  old name to a new one only while no instance on this PC still has the old name, and only when it leads one way.
  `UsedBy.remember` applies the map on every bind with a screen, and the window right after a rename:
  `InstanceRenames.handOff` rewrites `launchTargets`, the runner's `launchTarget` and an `EmulatorSource` capture
  (its region kept), each a plugin write Undo takes back, and logs it. The rename also moves, in the same undo step,
  each account of the book that plays at the old name (`HostConfig.movedPlaysAt`) and the instance's last Google read
  (`HostConfig.movedRead`); an instance renamed or deleted outside BotMaker leaves the link as written, which the
  Accounts window shows with ⚠ and the deal treats as none. The picker's *Manage…* opens the window
  filtered to its row (`EmulatorsWindow.open(services, instance)`).
- **Two instances per emulator, each with one account** (2026-11-15, spec
  `../docs/superpowers/specs/2026-11-14-end-to-end-instances-design.md`): the windows show LDPlayer alone
  (`EmulatorsModel.SHOWN`; the rest is still discovered and driven where a bot names it). *Make two of each* runs
  shared's `Console.make` with `Prepare.light` for each product shown; Apply's sign-ins go through shared's
  `SignInPace` and `SignInReady`, and every start through `MemoryBudget` (shared's `emulator.md` § Addresses, § Making
  instances, § Pacing). Each Instances row says itself (`InstanceRow.said`, `Group.said`) as its accessible text, so a
  screen reader and Studio's `ui` tool read the tree table by rows. `EndToEndLiveTest` drives the whole path live when
  `BOTMAKER_LIVE_GOOGLE` lists the accounts.
- **A run's place and its account** (2026-11-27, specs `../docs/superpowers/specs/2026-11-26-run-places-design.md` and
  `2026-11-27-claimed-accounts-design.md`): a run plays at a place, `api.capture.Place` (this PC, or an Android
  instance on it named by its name only; key `this-pc/android/<name>`, read by `internal.place.PlaceKeys`), which
  the SDK's first pool (`SdkPools.PLACES`) deals into `place()`; the PC is a place too and may hold several runs
  (`PluginPool.sharing`), an Android instance one. Its game account, `api.signin.Account`, is the second pool's
  (`SdkPools.ACCOUNTS`, `plugin.emulator.AccountPool`), dealt after the place from the book's entries of kind Launch
  target (`HostKnown`: what it signs in with, the place it plays at), and its words reach the Runs window with ⚠
  (`PluginPool.noting`). The instance's Google accounts it read last are `GoogleReads` in `Runs.java`. The Accounts
  window's Launch target segment (`LaunchTargetPanel`) keeps the entries; a password is a secret of the entry's key,
  never a value. An entry that signs in with one of the book's accounts may leave its name blank: it is saved under
  that account's name (`AccountsListModel.name`), and offers no password of its own.
  What changes the book and a credential store together (a rename, a removal, a merge) is `AccountChanges`, beside
  `HostBook`.
- **The bot's size and density** (`internal.emulator.EmulatorSize`, 2026-11-27; the reference's since 2026-12-06): a
  bot naming a reference device (`Sdk.referenceDevice()`, `internal.emulator.BotReference`) has its emulator brought to
  the recipe's screen and dpi with `wm size` and `wm density`, and its look (`DeviceLook`) to the recipe's language,
  theme, font scale, turn, animations and clock; on the reference they confirm what the snapshot holds. A bot naming
  none keeps the device's look, its display brought to `Sdk.screen()` at a density scaled with the size. A run
  sets both at its start (`showAt`) and puts back what was set before it when its process ends, so a side run leaves
  the main run's values behind it; the look and act tools, 🗺's board and the explore crew set them before they read or
  press (`holdAt`, through `Frames.emulator`) and put them back when the project closes (`releaseAll`, from
  `SdkPlugin.closing`). A bot killed outright leaves them: `adb shell wm size reset` and `wm density reset`.
- **Android keys and the tree** (2026-11-27): `sdk_plugin_key` presses an Android key (Back, Home, Enter, …) on an
  emulator outside a run. The tree is read through `TreeReaders` (the u2 server, else `uiautomator dump`) over a
  `TreeLease` that closes after 30 s idle; a wordless toggle is named by its row's title.
- **A game that hangs** (`internal.emulator.GameSmoke`, `SystemDialogs`, 2026-12-11): once a run has its first screen
  (after the cold start's `goHome`), `GameSmoke` sends `KEYCODE_SHIFT_LEFT` aside and watches 10 s for the game's
  "isn't responding" with its main thread flat (`GameCpu`); hung, the game is restarted once and asked again after its
  restart, and hung again the run stops with `GameSmoke.report`. `SystemDialogs.Count` answers `STOP` when its own
  restart verdict comes again within `CALM_MS` of the end of a restart it ordered (`Watchdog.restarted`), which
  `Watchdog.owedRestart` turns into `Bot.stop(report)`.
