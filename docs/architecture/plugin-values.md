# A plugin's values are Java this plugin ships

`../docs/refactor/33-plugin-java.md`. Each value is marked `@SdkValue(SdkValue.Id.…)` (`api.values.SdkValue`,
meta-annotated `@ManagedMarker`), so a misspelt id is a compile error. A project's files are in
`src/main/java/<bot package>/plugins/sdk/`; the core writes, from what the plugin declares, each one a project lacks
when it opens it (templates are gone since 2026-10-23): **`Sdk.java`** — `RUN` returning a `Run` (the game's
home and setup, whichever plan runs), `LAUNCH_TARGETS` the games the bot supports,
`VM` its virtual machine (a `GameVm`; the settings are parameters of the `Settings` group since 2026-11-09, but the 11 tuning ones, `foundDelay` to `restartsWithin`, are static methods of `Sdk.java` since 2026-12-03), each written as a chain of named calls — then
**`Pictures.java`**, `PICTURES` on the type, one `ImageTemplate` constant per picture, filed under its tags by its own
chain (`.tags(List.of(Tags.UI))`, 2026-10-14),
**`Tags.java`** (`TAGS`: one `PictureTag.named("UI")` per custom tag 🗺 Screens ▸ 🖼 Pictures groups pictures under,
which a picture refers to by its constant),
**`Goals.java`** (`GOALS`, an open set, 2026-11-06: one `Goal` constant per thing the bot wants, `Goal.of(Need.atLeast(
Progress::gold, 100))`, `Goal.of(GameLogic::eventFinished)` or `Goal.done(() -> Screens.HOME.claim).within(…)`) and
**`Plans.java`** (`PLANS`: one `Plan` constant per plan, its tiers of goals, `Plan.of(Plan.tier(Goals.A), …)`). What
is done on a screen is a `Do` field of that screen in `Screens.java`, beside the input it presses, never a value of its
own (`screens.md` § Actions). `Zones.java` (`ZONES`, named boxes in the bot's pixels) went on 2026-11-09 for an
`Area` measured from a picture, written in place in the readout, caption or drag that uses it (`screens.md` § Areas);
`Spots.java` (`SPOTS`) went on 2026-10-15: a bot clicks pictures, never places. They replaced `POINTS`/`REGIONS` (desktop `Point`s, source `Rect`s, 2026-10-06),
which nothing converts. **`Digits.java`** (`DIGITS`,
2026-10-11) holds a `DigitSet` per game font, a folder of `0.png`–`9.png` under `src/main/resources/digits/`
that the assistant's `save_digits` cuts (`plugin/pictures/DigitCuts`) and `Text.readDigits` reads with
(`internal/vision/DigitReader`). They are the user's: the host
rewrites the expression a marked method returns and the constants of a marked type, and nothing else,
a body that is not exactly `return <expr>;` is read-only with a reason, and Studio locks the whole file on the
canvas while this plugin is loaded (its values change in this plugin's windows). A project without them gets
them from the host on bind, from the `ManagedValue`s `SdkValues` declares.

**A parameter is the user's, and private (2026-11-04).** `PLAN` (which of the `Plans` a run runs, picked in the
Runner; `Plan.NONE` runs nothing; it replaced `ROUTINE` and `FLOW` when flows were deleted, 2026-11-09, with no rule
moving a bot's pick) is a method of
`params/com_github_botmakerdev_botmaker_sdk/sdk_plugin/Running.java` (`DO_SETUP` beside it went on 2026-12-07, for the
author's `SETUP_PLAN` in `Sdk.java`), `LAUNCH_TARGET` and `CAPTURE` of `Game.java` beside it
(`Holder.RUNNING`, `Holder.GAME`, 2026-11-05; each group is a category; `CAPTURE` starts as
`CaptureSource.automatic()`, 2026-11-25, and the window a run picks for a desktop game is a value of this PC in
`Runs.java`, never the parameter), committed with the author's defaults, the user's values kept by the core on this
computer (2026-12-04); `ParamGroups` finds the groups from the holder
(`…plugins.<g>.<a>.Sdk` reads every `@Param` class of `…params.<g>.<a>`). What the author alone sets (`LAUNCH_TARGETS`, `VM`) is a marked
method above, in the committed holder. A fact is a method of the bot's own `@Facts` group in `params/bot/`,
`@Param.Shown(changes = DURING_RUN)`, holding its value only; a screen's readout says where it is read and how long a
reading holds, `Readout.into(Progress::gold).staleAfter(…)` (2026-11-06; `@GameState`, `@ReadOn`, `@StaleAfter` and
`@Assumed` were deleted on 2026-11-22): a run writes it (`Params.set`) and keeps its time
in `@Param.Kept`, `Params.when(Progress::gold).atLeast(5)` tests it, and the assistant adds, lists and forgets it
through `edit_map` `add_fact` and `setup` `game_facts`/`forget`. The assistant never sees a parameter changed outside
a run. A game account is plain user data, with nothing here around it.

**`Params` is bot-api's; the SDK keeps what needs it** (2026-11-29, spec `2026-11-29-bot-contract-design.md` §5.1): a
bot with no plugin sets and reads its parameters too, and a called bot's values cross between bots, so `@Param`,
`Params` and `Secret` live in `botmaker-bot-api` (`com.botmaker.bot.params`, `…secrets`). The memory of a run (values
set, their kept time, staleness: `ParamsMemory`) is bot-api's, by reflection on JDK types only. What needs the SDK
stays here, found by bot-api through `ServiceLoader`: `internal.params.RunParams` (bot-api's `ParamsWriter`) writes a
kept value into `params/`, and `SdkRefresh` (its `Refresh`) reads a fact again on its screen through `RunFacts`. With
no SDK on the class path, `refresh` answers what `known` does and nothing is written. A call hands the called bot what
this run set or forgot (`ParamsMemory.setValues()`, `forgotten()`); umbrella `docs/refactor/47-bot-calls.md`.

**Nothing is stored anywhere else.** There is no `activities.json`, `capture.json`, `capture.source`, `Wire`,
`ProjectData`, parameters JSON, `templates.json` (the picture tags, gone 2026-10-14) or generated source, and
**no reader of those files**, and nothing deletes anyone's old file. A later change to a managed
value's shape converts nothing either: Studio's upgrade repairs the bot's values as it repairs its code, an id
that is gone removed and a value that no longer compiles reset to its first value and marked `@Refactor`
(`../docs/refactor/25-compatibility.md` §12, 2026-10-11). What one computer launches
is a parameter, `LAUNCH_TARGET`; what a bot was tested on is its gallery entry.
