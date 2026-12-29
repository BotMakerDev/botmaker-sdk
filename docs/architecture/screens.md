# Screens

The game's structure lives in the bot, as Java: the `Screens` class beside `Sdk.java` holds one
`Screen` subclass and its constant per screen. A run walks it to reach a screen; the assistant's Discovery tools and the
🗺 Screens window write it. What changed and why is in `CHANGELOG.md` (the Screens audit, 2026-10-15).

## The model (`api/screens`)

**The map holds on its reference device** (2026-12-06, spec `../docs/superpowers/specs/2026-12-05-reference-device-design.md`
in the umbrella). An Android bot names in `Sdk.referenceDevice()` the reference its map was made on
(`ReferenceVersion.ANDROID_34_V1`, seeded when an emulator app becomes its launch target). The SDK's recipe of that
version pins every setting that changes how an app draws — size, density, language, theme, font scale, turn,
animations, clock — and a run plays on a read-only copy of it, so the same pictures and words hold on every PC. A run
of such a bot dealt any other device (Waydroid, a phone, the desktop) is refused before its first click, naming the
reference it needs (`internal.emulator.BotReference.refusal`, from `InstalledGame.install`). A bot naming `NONE`, a PC
game's, plays where it is placed with the device's own look.

- **`Setup` states its kind once** (2026-11-30): `Setup.kind()` is a sealed `Kind` (`Page`, `Start`, `Overlay`, `Tab`), and its other components are three groups (`Ways`, `RunBehaviour`, `ExploreNotes`); the flat accessors (`isOverlay()`, `from()`, `notes()`…) read through them.
- **`Screen`**: its inputs are its fields, the rest is its `Setup`: a name, `markers` (pictures that all show while the game shows it) and `absent` (pictures none of
  which shows: what tells it from a screen showing the same markers; `internal/screens/Markers` is the one rule every
  reader tells a screen by, 2026-10-16), a `from` way (the tree), `alsoFrom`
  ways, a `back` input (null: the usual close button), `inputs`, looks (`ScreenVariant`), `overlay`, `notes`,
- **A screen is told by its parts that mark** (2026-11-02): a field `Mark.of(picture | Caption | Element)`, or an
  input or element readout made `.marking()`; a part `.absent()` never shows while it does. A marking button is
  found by any of its looks, so one shown dimmed or Disabled still tells its screen. A part two screens share is no
  problem: the set tells a screen. `Markers.of` merges the parts and nothing else: the setup's old lists (`markers`, `absent`, `texts`,
  `elements`) and `edit_map` `move_markers` were deleted (2026-11-30). A new `Mark` is named from its picture, words or
  element's words (`MapScreen.fieldFor`, which keeps a camelCase name's words). `MarkerSets` says, in
  `read_map`, two screens with equal sets and a set inside another with no absent part between them, naming the part
  to add. A look's (`ScreenVariant`) markers are still lists. **A standalone look's markers tell its screen too**
  (2026-12-05, the user's call): a look marked `standalone()` (`ScreenVariant.tellsScreen`) is one set of
  `Markers.looks`, with the tab's pictures and the screen's absent markers, and a screen shows when its own set or
  such a look's does. A look not marked (a decoration, Halloween) still needs the screen's own markers. The same page drawn otherwise on another device (Google's sign-in,
  its title left on an old WebView) is a look of one screen, never a second screen.
- **An app's screens are marked by elements first** (2026-11-27): an app lays itself out by density, and a density
  change moves every picture, so a screen of an app with a tree is told by an `Element` mark (`edit_map add_marker`
  with `element`; the crew's `save_element`). `read_map` says of such a screen told by pictures alone that a density
  change loses it, only when the map already uses elements. A picture-only game keeps its pictures, read at the
  density they were cut at (`emulator.md` § The bot's size and density).
- **A version computed by colour** (2026-11-02): `Sdk.shades()` (`@SdkValue(SHADES)`, `Shades.of(Shade…)`) holds the
  shades learned on the game. `Reach.stateOf` asks `Reach.shade` after a `Normal` look matches; `RunReach` fits the
  shown pixels against the cut (`internal/screens/ShadeFit`: per channel `gain × cut + offset`, or each channel from
  the cut's light for a grey; a moving picture by the frame that fits best) and takes the closest shade within its
  tolerance, a hover or press first (focus is weighed with the game's by distance). Input shades are tried only where
  `ShadeFit.causes` allows: hover under the last pointer (not on an emulator), focus on the last press, press within
  `PRESS_MS` of it — the pointer is run-wide (`ShadeFit.pointer`, reset when a run takes its shades), set by the map's
  presses, drags and scrolls only. Tint shades also match the cut tinted (`ShadeFit.tinted`; cuts and copies kept by
  file stamp, 512 at most) where the plain cut finds nothing. No shade: no computed version.
- **A re-lit screen** (2026-12-09, spec `2026-12-08-relit-shade-design.md`): where the game re-lights whole screens
  (Home's night), `Shade.relit(Screens.HOME, …)` (`Shade.Kind.RELIT`, `screens()`) names them. On those screens only,
  and only after colour misses, a picture (its markers but the absent ones, its inputs' usual pictures and its marks', never a button's other looks,
  which the model would not tell apart:
  `ShadeFit.relitPictures`, `ShadeFit.relit(ImageTemplate)`) is looked for by DINOv2-small (`internal/vision/Relit`
  over `Features`, run by ONNX Runtime; the seam is `Patches`): the frame's patch vectors once per frame at 518 px
  wide, the picture's patch grid slid over them, the best places confirmed by the image vector at 112×112, a place
  clearing `OBJECT_SCORE` 0.61, the nearest to where the picture sits winning among those within 0.02 of the best; a
  picture with a place is looked for only in a window around it (`Relit.findAround`). A picture's own
  vectors are kept by its file's path and stamp and its frames, the 256 last used. A run's looks at a relit screen ask
  the model first (`RunReach.modelFirst`), colour's find kept where it agrees.
  An area's view is picked the same way when colour picks none (`Relit.view`, a lead of `VIEW_LEAD` 0.07). Both
  values were calibrated on 45 frames of a whole day and night (`Relit`'s javadoc gives the margins). The trace says
  `relit <picture> <score> <ms> ms` once per find. On a machine with a GPU the model runs in fp32 on ONNX Runtime's
  WebGPU provider (`GpuRuntime`: Dawn over Vulkan, D3D12 or Metal, any vendor): the library comes from Microsoft's
  `onnxruntime-webgpu` wheel, pinned per platform (Linux x64, Windows x64, macOS arm64), unpacked into
  `UserDirs.cache()/onnxruntime-webgpu/<version>/<platform>/` and loaded in place of the jar's CPU one, so the pom's
  ONNX Runtime stays at the wheel's version; a library or session that fails writes `refused` there and later runs
  use the CPU's int8. The model
  (`onnx-community/dinov2-small`, revision `8b1f705a…`, `onnx/model_int8.onnx`, 24 446 700 bytes, sha256 pinned in
  `FeatureModel` only) is fetched into `UserDirs.cache()/models/dinov2-small/<revision>/`, never into a bot, by
  `learn_shade` and by `GameReady` before a run whose bot holds a relit shade; without it a run goes on by colour and
  says so once. `which_screen` proposes `relit-<screen>` when two or more pictures colour missed near their cut are
  found by the model (`plugin/assist/RelitProposals`, at most eight tried, none under a window over the screen); `edit_map learn_shade
  fit relit-home` writes the shade, or adds the screen to the one the bot has. 🗺's *How buttons answer* lists it,
  `relit on Home, Character`, with ✕ to forget it.
- **A version computed by geometry** (2026-11-02): `Shade.Kind` `GLOW`, `SCALE`, `SHIFT` (`Shade.moves()`) are told
  by the match, not its pixels' colour (`ShadeFit.moved`): a glow by `ShadeFit.ring` (the ring `geometry.ring` wide
  against the band beyond, matched to the shade's offset), a scale by the match's size against the cut's, a shift by
  its place against the picture's `at` place, each scaled from the cut's frame (`frame()` or the bot's screen) to the
  live one. `RunReach.rescaled` matches every picture drawn at each learned size (`ShadeFit.sizes`, `scaled`,
  `scaledAround`) in one `bestMatchesNear` call: near a match when found, which keeps a 40-button poll within 1.3×
  (`ScaledMatchTest`), and the better score wins.
- **Shades the game shows** (2026-11-02): `Versions.shown` lists proposals and learned GAME shades;
  `Versions.learn(services, id, meaning)` is `learn_shade`'s path. The map panel no longer shows them (2026-11-09,
  the user's call); the assistant's tools still do.
- **Discovery deduces versions** (2026-11-02, `plugin/assist/Versions`): which_screen fits every button it finds
  against its cut (`ShadeFit.fit`). A fit off the cut (`Fit.offIdentity`) is a version of that button, unless the
  largest set of alike fits (`Fit.alike`) covers 3 buttons or more and more than half the frame's: that is a shade over
  the screen (a tutorial's, a popup's), kept but never a version. Sightings are kept per button and frame in the
  cache's `map-versions` (512 at most), apart from the build-keyed `map-audit`, so they outlive an SDK rebuild. A fit
  seen alike on two buttons or more is proposed by id (`dim-3fa2`, from the group's first fit, so it holds) and
  `edit_map learn_shade` appends it to `Sdk.shades()`, cause `GAME`, `Disabled` for a dim, grey or fade and `Selected`
  for a brightening or a tint until pressing says otherwise. A part the cut lacks (`ShadeFit.addition`: the largest
  patch off the fit, 2–50 % of the button, holding 60 % of what the refit leaves) is said with its place.
- **What a version means** (2026-11-02, `Versions.meant`): try_input pressing a button by its usual picture fits it on
  the frame before (`Versions.pressed`) and keeps a `Press`: no change past the button's own box (`OWN_MARGIN`) is
  `NOTHING` (Disabled), words OCR reads in the change are a `TOAST` (a `Blocks` state named from its first four words,
  asked of the author), a screen opened or a change with no words `ACTED` (a `Presses` state asked). Presses outrank
  sightings: a version its button showed no more on a later frame is Disabled, one seen in two Studio sessions (each
  sighting carries its session) asks for a `Blocks` state. A proposal that asks (`Proposal.asks`) is learned only with
  a state (`learn_shade state`, the panel's preset), which `BotStates.declare` adds. An addition on a press that did
  nothing is cut `<picture>_disabled` and written as the button's Disabled look before the input is recorded. Sightings
  of a button shown as cut are kept only after it showed a version. The file is layout 2: layout-1 files read empty.
- **How buttons answer the bot** (2026-11-02, `Interactions`, spec
  umbrella `docs/superpowers/specs/2026-11-02-learn-interactions-design.md`): `learn_interactions` and the screen panel's
  Try on this screen find two of the screen's picture buttons shown as cut, then hover each (`SHOW_MS`), drag each from
  its centre to past its box over `HOLD_MS` reading the frame at `MID_HOLD_MS`, and Tab twice; after each step the two
  must be found where they were, else it stops. Two buttons fitted alike make an `Answer` with a shade of that cause
  meaning Normal, its id the cause's (`hover-3fa2`). The last try per project is kept in memory only;
  `Versions.learn` keeps its answer first (any state but Normal refused), replacing the shade of the same cause. The
  assistant's call never acts on the user's own desktop; the panel's does, as ▶ Try. After each press it waits for the
  game's answer (`FrameChange.answered`, `ANSWER_MS`) before checking the buttons are still there, so a press the game
  took opens its screen before the next press could land on it. Spots and elements are not tried: their picture is
  an anchor's or a shot. A game that acts on touch-down (Sword x Staff on Waydroid, 2026-11-02) takes even a press
  released off the button: the try stops there and keeps what came before.
  `reached` (SURVEYED → BUILT → TRIED → TUNED, or LOCKED), `owes`, and `at(Point)`, the corner its card was
  moved to on 🗺 Screens (none: the layout places it). A screen names the one it is reached from,
  never the ones it leads to, so no constant names one declared after it. `popup()` and `panelOf(…)` are
  the deprecated words of an overlay (`Setup.overlay()`), read as it; `popup()` hashes the same (`SetupFingerprint`).
- **`Input`**: a picture click, a key or a scroll, with `tried()` (opened nothing), `leaving()` (to a screen
  reached otherwise), `info()` (only tells: tried last), its verdict, `occasional`, `locked`, `when` and button looks
  (`variants`). The verdict (`Verdict`, 2026-11-09) says whether a run exploring alone presses it: `free()`,
  `spends(Progress::gems)` (a fact it costs), `never(why)`, or none, not pressed until judged; an info input needs
  none, and `ScreenGraph.untagged()` lists the rest that have none. A
  picture shown more than once is one input per copy, `nth` (from 1, in reading order: `Reach.readingOrder`), since
  copies may open different screens; `each` does every copy in turn (the user's call, 2026-10-16). A button is
  pressed by its `Gesture` (`.gesture(Gesture.DOUBLE)`, right, middle, hover; `.hold(Duration)` a hold, else
  `Button.HOLD_TIME`), a click when it says none; a `Hotkey` is a `Combo`, keys together or held
  (`Hotkey.of(Key)` stays the one-key spelling, its own shape). An emulator takes a tap, a double tap and a long
  press; the rest are a mouse's (2026-10-22). A text field is a `TextField` (2026-11-30; a button that types until then), found as a button is and typing once clicked (`Typing`):
  `.types(Texts.GUILD)`, a `Words` constant of the bot's `Texts` class (`@SdkValue(TEXTS)`, the user's call: texts
  kept as pictures are), which a walk types on its way through; or `.typed()`, the text a body gives
  (`Navigate.type(field, text)`, a `@Param` when the runner picks it), which `ScreenWalk` never walks through and
  ends NOT_NOW naming. `.clearing()` selects what it holds first (Ctrl+A; an emulator, with no select-all, keeps
  it), `.submitting()` presses Enter after (2026-10-22; `.clears()`/`.submits()` until 2026-11-01). A drag is a button too (`Drag`, built as a trait like the field so
  pictures, looks, copies and scrolling areas stay as they are): `.dragsOnto(Pictures.SLOT)`, let go on a picture found on the
  same frame, or `.dragsInto(area)`, at the centre of an `Area` placed beside its picture on the frame
  (a slider, a swipe); `.dragTime(Duration)`, else `Button.DRAG_TIME`. It takes the place of the gesture and the
  text; a picture drop not on the frame is no press, ABSENT saying so (2026-10-22).
- **Areas** (`api/screens/Area`, 2026-11-09; `Zone`, `Anchor` and `Zones.java` deleted outright, the user's call): every
  box the bot reads or acts in is measured from a picture the screen shows, never a fixed place.
  `Area.of(Pictures.GOLD_ICON, 1.2, 0, 3, 1)` is the box whose top-left corner is 1.2 of the icon's widths right of the
  icon's top-left corner and 0 of its heights below, 3 icons wide and 1 high; a negative offset is left or above,
  sizes are positive. The numbers are in the anchor's own units, no pixel, so a recut icon at another resolution still
  places it. Nobody types them: `Area.between(anchor, found, cut)` computes them from where the anchor was found and
  the second cut (the assistant's `anchor` + `box` fields, 🗺's cut form). A run finds the anchor on the frame and
  works in `Area.place(found)` (`Reach.onFrame(area, frame, find)`, clipped to the frame); an anchor not shown is an
  area not shown, a readout then reading nothing, which `which_screen` says (`coins nothing (coin_icon is not shown)`).
  A capture crop (`CaptureSource.region`) keeps a plain `Rect`: it has no picture to measure from.
- **Words** (`Caption.of(Texts.SETTINGS, area)`, a `Texts` constant and an `Area`): what a screen shows, read
  by OCR inside the area only. `Setup.texts(List.of(…))` tells a screen by them too: `Markers.onEach` reads them last,
  and only for a set its pictures leave in, each caption once per frame, so a screen of one frame and another title, or
  of no picture of its own, is told apart at the cost of OCR only where pictures cannot decide. `TextButton.of(caption)`
  is a fifth `Input`, clicked at the centre of the line that is its words, by a gesture as a button is. A line matches
  when it is the whole words (`LineMatch.same`): case-blind, spaces and marks at its ends dropped, edits forgiven by
  length (none up to 4 letters, one up to 8, two past), so `Claim` never matches `Claimed` nor `OK` `O` (the user's
  call, 2026-10-22; `Text.findFuzzy`'s two edits anywhere in a line match almost any line for a short label).
- **`Custom.of(Puzzles::solve)`** is the bot's own Java as an `Input`, for what is no press: a puzzle solved, a swipe
  computed (2026-11-06). `Navigate.press(custom)` or a walk over a way through it runs the method on the run's thread
  (`Reach.perform`), never twice, though the game stays where the map says it leads away. It is tried once written, so
  Discovery never does it, ExploreMap skips its ways (`LiveMoves.open`), a popup is never closed by one, and it says
  nothing of its screen's shape unless it opens a screen. Studio holds only its name (the value reader's stand-in, botmaker-java's `StandIns`), which nothing can
  run: its walks plan no way through one, ▶ Try is not offered, and try_input says why.
- **`Do.press(input)`** is what achieves something on a screen, a `public final` field beside the input it presses
  (2026-11-06, spec `2026-11-06-goals-planner-design.md`). It is no `ScreenPart`: `MapScreen.actions` holds it, read only
  off a run's classes, so Studio's map reads none yet and leaves the field as written. `DoneRecords` keeps when each was
  last done and whether its check held, in the SDK's values of this PC (`Runs.java`'s `DONE`, rows keyed by the
  account the run plays as (bot-api `RunIdentity`, 2026-12-27), else the instance, then game and `<constant>.<field>`; an
  instance's row counts for each of its accounts until that one has its own, 2026-11-15; until then the state folder's `done.json`), and
  `Readiness` says from that and its traits whether it may be done; an unknown never holds one back. A run's
  `Navigate.to` walks `.doing(DoneRecords.run())`: on each screen it comes to, what is `.onSight()` and ready is pressed
  if it shows now, nothing waited for, and the walk looks again. The assistant's walks and ExploreMap do none.
  `Navigate.press(Do)` presses whatever is due or not, and records it: the plan says when.
- **`api.plan`** holds what is wanted (2026-11-06): a `Goal` is a constant holding a check, `Goal.of(BooleanSupplier)`, which
  a `Condition` is, or `Goal.done(Supplier<Do>)`, optionally `.within(Duration)`, which reads the done-record
  (`Readiness.met`) and answers unknown for an action no screen holds. **A goal's `.when(Condition)`** (2026-11-21,
  the user's ask; the semantics are the builder's call, no case yet) says when it applies: while it says no
  (`Goal.applies`), `PlanModel.answer` gives yes, so the planner skips the goal as one met, its tier is passed over and
  an action's need of it counts as met; an unknown applies. The Goals tab says *does not apply now*. **A goal is a
  `Condition`** too, its answer its check's whatever its `when`: `Condition.all(Goals.A, Goals.B)` or a goal in any
  `.when(…)` is only asked, never worked towards; `Do.needs(Goal…)` stays the need the planner works to meet. Studio
  reads a goal's `.when` as any condition slot, a method reference's text or a fact's test. `Need` builds a `Condition` on a fact through
  `Params.when`, refusing a lambda or a method of no `@Param` class at once; `above` and `below` are the `not` of
  `atMost` and `atLeast`. A `Plan` is tiers of goals; `Plan.NONE` has none and runs nothing. A bot's plans are the `Plans` open set
  (`SdkValue.Id.PLANS`, `Plans.java` beside `Goals.java`, which holds goals only), read by name through
  `BotConstants.plan`. `Condition` also has `nor`, `nand`, `xor` and `xnor`; xor answers only once every part has.
- **`Planner.round(PlanModel)`** chooses, walking and pressing nothing (`internal.plan`, 2026-11-06). The model is the
  plan, the map with every action on it, the done-records with their clock, and the screen the game shows; a done-goal
  reads that map and those records, not the run's, and building a model refuses an `.over` cycle with a sentence. The
  `Round` says the tier, the route, what is on the way, each action's `Why`, and when the soonest waiting goal is due.
  A tier is taken when one of its goals is neither met nor waiting; a goal is waiting when nothing can be done for it
  and something only has to wait, so a goal with no way forward holds its tier. Goals on the very same check are one
  goal. Per goal: bucket, `.over` even through an action that is no choice, no sub-goal before a sub-goal, known before
  unknown, least to walk. An unmet `Goal` need recurses at most 4 deep; an unknown one is no sub-goal. On the way: each
  goal the route does not serve gives at most one ready action, not a last resort nor on-sight, on a crossed screen or
  one step off and back. Only `.within` makes a done-goal lapse, whatever the action's cadence. A ready `.last()` action
  is no choice while a better one only has to wait. It reads an action's input as a press takes it, and a way by
  `ScreenWalk.walkable`, what a walk could ever take; a way back with no button counts, though a run with no close
  button cannot take it, so a walk may still refuse what it chose. An overlay that opens
  by itself, or a screen off the map, counts from home; one an input opens counts from itself.
  `Round.doing` is the route with its on-the-way actions placed at the screen they are done from.
- **`PlanRun`** runs a plan (2026-11-06) through a `PlanRun.Game`, `RunGame` on the real game and a fake in tests. Each
  round: a goal too deep stops the run; nothing to do idles until `Round.due`, or ends (every goal met, or a tier stuck,
  said with each of its actions' `Why`). Before acting it walks to read an unknown, stale fact the next action, its
  goal needs or its tier's unknown goals read (`FactsRead` over the `Condition` tree), when a readout's screen is on the
  route or one step off and back, at most once per fact per 5 minutes. It walks to the action, rounds again on arrival
  (another choice now replans), presses, reads the action's and its goals' facts again, and writes the done-record:
  held when the press was DONE and `.checks` holds. An input absent, disabled or not now, or a screen not reached, holds
  the action off for 5 minutes (`PlanModel.heldOff`, which the planner answers `Waiting`). Each decision is one trace
  line carrying `plan.goal` and `plan.action` (`PlanValues`). `Bot.run` runs the `plan` parameter
  (`SdkValue.Id.PLAN`) by `RunGame`, and nothing when it is `Plan.NONE` or has no goals. The Runner's plan row is a
  pick among the bot's `Plans`. Flows, `Routine` and `Bot.runFlow` were deleted outright on 2026-11-09 (the user's
  call: no deprecated release, no `@Migrate` rule).
- **The Goals tab** (`GoalsPanel` in `plugin/plan`, 2026-12-27, spec
  `../docs/superpowers/specs/2026-12-27-goals-audit.md` in the umbrella) stands beside the map in 🗺 Screens and shows
  the bot's goals, read from its Java. `GoalsRead` is one read, off the FX thread: a section per plan that reads, then
  the goals no plan names. A goal opens to its buttons, numbered in the order a run tries them.
  - **A button's way** is shown on the map itself: a press gives `GoalsPanel.OnMap` the button's `GoalsViewModel.Way`,
    and `ScreenMap` draws it as it draws the way between two picked screens (`ScreenCanvas.way`), until a screen is
    picked. It starts where the game is while that is known (`GoalsPanel.at`, told by what lights the map's ring), else
    on the map's home (`PlanModel.place`). With no way, the line names the screen it is missing from and the map lights
    both. A double click shows the screen beside the map (`ScreenMap.openScreen`).
  - **How Studio reads it.** `PlanTypes` declares how `Plan`, `Goal`, `Need`, `Do` and `Retry` are written.
    `ScreenMapRead.of` keeps each `Do` field of a screen as `MapScreen.actions`. Read, a value names another only
    by reference: `Goals.X` reads as `BotConstants.goal`, `() -> Screens.S.f` as a supplier of the field's
    reference. `StudioPlan.of` swaps each reference for what it names, so the planner reads it as a run does.
  - **What it shows.** `GoalsViewModel` is pure: one card per goal of the bot, the plan's in tier order, then the others
    as `Goals.java` declares them, each saying why it is there (needed by an action, in another plan, in none). A goal
    whose value does not read shows what is written. Rows are in `Planner.round`'s `considered` order, and a row's
    way is `Planner.way`'s, a run's own. With an `.over` circle the cards stay and their buttons go.
  - **How a goal stands.** `KeptFacts` answers a goal's check over the values the last runs kept, with their age. One
    older than its readout holds (`.staleAfter`, else `Readout.READING_HOLDS`) is said as what was, never as met, since
    a run would read it again. A check of the bot's own code is known in a run only.
  - **The words.** `GoalWords` says what a goal asks and `PlanWords` why an action waits, each in one place: the cards,
    `list_goals` and a run's report share them.
  - **Edits.** `PlanEdits` works out each new value with no window, and `PlanWrites` writes it as one history step
    (`ScreenEdits.historyStep`). `plugin/plan` names `plugin/assist`, never the other way (`PluginLayersTest`). A
    button's ⋮ writes `.over`, `.first()` and `.last()`, and a drag onto another button `.over`. One that makes the
    `.over`s loop is refused with `PlanModel.overCycle`'s sentence.
  - **Tiers.** `PlanViewModel` turns the cards into the plan's tiers of goal chips: met, waiting with its due time (as
    `Planner` passes a goal over), open, or unknown until a run. The run overlay shows them; the tab shows a tier as a
    group headed by when a run gets to it. A goal moved to another group, or to one of its own, by its ⋮ or a drag onto
    the heading, rewrites `Plan.of(Plan.tier(…), …)` (`PlanEdits.moved`); a tier left empty goes. A goal written inline
    in a tier names no constant and is not moved.
  - **New goals and plans.** *+ Goal* writes `Goal.of(Need.…(fact, limit))` into `Goals`. The fact is a run parameter
    whose type a shortcut takes: a whole number, a flag or a text, since `Need`'s limits read back only as an `Integer`
    or a `String`. *+ Plan* writes a plan of one tier. A name is never one a constant of the set already has.
  - **Warnings.** `MapAudit.planWarnings` audits the goals and plans against the map: a goal no action serves, a goal
    no plan names and no action needs, an `.over` cycle (`PlanModel.overCycle`), sub-goals deeper than
    `Planner.DEEPEST`, an action on a `never` input. The Goals tab shows them above the goals; read_map lists them
    for the whole map. `StudioPlan` lives in `internal/plan` so that `plugin/assist` can tie the references together too.
  - **Discovery's proposals.** After try_input presses an input, `ServesProposal.after` reads the facts the screen's
    readouts feed on the frames before and after (`Reach.readout`), over the values a run kept, and answers each
    `Need` goal three-valued on both. A goal that turned from no to yes, and that the input's action does not serve
    yet, is said in the reply, listed by read_map and badged 🎯 on the input's row in 🗺 Screens. The proposals live
    for the Studio session only and nothing writes the bot: the author adds `.serves`, and the badge goes.
  - **During a run.** The tab marks the action from each trace line's `plan.action` (`Runs.onTrace`). The plan values
    ride on trace lines, not telemetry frames.
  - **Records.** It reads the bot's done-records from `StudioServices.stateDir()`. It never writes them.
- **Places** (the user's calls, 2026-10-22): `Place.above/below/leftOf/rightOf/nearest(anchor)` and
  `between(a, b)`, the anchor a picture or a `Caption`, found on the same frame. `Button.place(place)` keeps a button
  only where its place says (the Claim on Daily's row); `Pick.at(place)` picks a copy from a body. Column and row are
  the anchor's centre grown by its width or height, past its edge; the copy nearest the anchor wins
  (`internal/screens/Placed`); no copy, or no anchor, presses nothing (ABSENT). `Button.beside(anchor, across, down)`
  is a button with no picture of its own: its `picture` is the anchor, its `Beside` the spot's offset in the anchor's
  size (a spot the anchor's size), pressed only when the anchor is found; there is no fixed spot without an anchor.
  A slot whose content changes (Sword x Staff's gear slots) is a spot, never its item's art. try_input takes a spot by
  its field (`MapTools.spotField`), never by its anchor's picture, which names the anchor's own button.
  `.grid(Grid.of(rows, columns, across, down))` makes the spots a grid's cells, repeated, their steps in the anchor's
  size, `Pick.cell(row, column)` one of them. `Reach.copies` maps each copy of the picture to its spots, then filters
  by the place; `Reach.seen` takes the nearest for a place, the cell for a cell. 🗺 boxes a spot, and each of a grid's
  cells, where it is pressed (`ScreenCanvas.pressed`, 2026-11-30); its anchor is boxed only if it is a marker or an
  input too.
- **Readouts and results** (2026-10-22): a `Readout` is a field of its screen beside its inputs, never pressed,
  `public final Readout gold = Readout.digits(Area.of(Pictures.GOLD_ICON, 1.2, 0, 3, 1), Digits.GOLD);` or
  `Readout.text(Area.of(Pictures.HERO_FRAME, 0, 1, 1, 0.3))` by OCR.
  Both kinds are a `ScreenPart`, the type the contract's `SCREEN_MAP` fields are of; `MapScreen` keeps them apart
  (`inputs`, `readouts`). `Navigate.read(readout)` and `Navigate.number(readout)` read one off a single look, walking
  nothing: empty when that look does not show its screen. A screen of one of several (hero N) names which by a readout
  marked `.subject()`, read by `Navigate.subject(screen)`: the mark is on the readout, not a `Setup.subject(…)` link,
  because the host reads `HERO.name` anywhere as the input reference `BotConstants.input` makes, never as a readout.
  A result is a screen that follows another on its own: Victory and Defeat are each `.after(BATTLE)`, and
  `Navigate.next(BATTLE)` waits up to Battle's `loads` for whichever shows (`ScreenGraph.results`, one step on;
  `followers` goes on past them), popups closed meanwhile. A method that waited on pictures by hand,

  ```java
  if (!Navigate.press(Screens.HOME.battle).done()) return false;
  return Navigate.next(Screens.BATTLE).filter(Screens.VICTORY::equals).isPresent();
  ```

  names the map's screens only. 🗺's cut form saves words or digits *read beside a picture* as a readout of the cut's
  name, its area measured from the picture its *beside* names: a stored one, or one cut in the same go as *A picture
  to measure an area from* (`BoardCuts.Anchor`, a picture of no screen, saved before the areas). the Run tab draws
  each readout's area where its anchor shows now; read_map lists them.
- **Rows of the user's data** (2026-11-27, spec `../docs/superpowers/specs/2026-11-27-user-data-rows-design.md` in the
  umbrella): what differs per user, account or device (recent apps, a friend list, an inventory) is never in the map.
  No marker, button name or screen name holds it; a shaped readout reads it whole at run time. A shape is a record of
  the bot's `@SdkValue(SHAPES)` class `Shapes` (an `OfRecords` open set, data only). The clues live in the screen's
  readout, never on the record: `Readout.element(row).fields(ShapeField.of(Shapes.RecentApp::name,
  Readout.element(name)), …)` on a tree app, `Readout.each(picture).fields(…)` on a picture game, each field an area
  measured from that picture and placed on each copy. Each copy of the row, top first, is one record
  (`Reach.rows`, `RowShapes.build`); a field's readout may itself have fields, read inside its row only. A component
  no field reads takes its blank. A fact takes every row (`List<Shapes.X>`) or the first. A `repeated()` button
  joined to such a readout is pressed by a field's value, `Pick.where(Shapes.X::field, Params::value)`, resolved per
  frame to the nth copy (`Reach.where`); a button with another look, or one an area holds, is refused as not now,
  because its copies are counted differently from the rows. The assistant saves a list as a shape from one sample row
  (`save_element shape`, `plugin/assist/ShapeSaves`), each part by the app's id or web role, never its words. The
  row's clue gains `having(part)` for a part some of its copies lack, so a lone element sharing its frame is no row;
  `as: button` adds the repeated button, and `edit_map way_pick` sets a way's `Pick.where` by a run parameter it adds
  when missing. On the plugin side the bot's records are not loaded: an accessor is `ScreenTypes.NamedComponent`
  and a row a `RowShapes.Row` of named values. `edit_map set_clue` turns an element's words into `containing`, for a
  label holding a count of the user's. The explore crew's Reader is taught to tell such data apart, and
  `list_elements screen` marks rows the shot lacks.
- **The user's data is masked, never compared** (2026-11-28, the user's call): judging it is the agent's job, never the
  tool's. `save_element` on a row of several texts (a title and its summary) takes `users`, those that are the user's
  (`[]` for none), and refuses the row until it is given (`ElementTools.judged`); a row of one text is judged by
  `data`. The shot keeps the whole row, those texts' boxes greyed, and a mask beside it, `elements/<name>.mask.png`,
  white where pixels are compared and black over them (`internal.vision.ShotMask`). `TemplateCache` reads a picture's
  mask as its alpha, so every match of the shot (a pictures-only target's button, `read_map`'s check on its shot) is
  the matcher's masked `matchTemplate`, `TM_CCOEFF_NORMED` like every picture with transparency (`OpencvManager.runMatch`
  says why not `TM_CCORR_NORMED` or `TM_SQDIFF_NORMED`: both score an absent object above the threshold). A tree's
  element is still found by its id and the app's own words.
- **A look's state is a `ButtonState`** (2026-11-02): the SDK's `State` keeps NORMAL, SELECTED and DISABLED (BADGE,
  LOCKED, DONE and BUSY deprecated, `@Migrate.Dropped`); every other meaning is the bot's, a constant of its
  `@SdkValue(STATES)` class `States` (`SdkValues.STATES`, an `EnumGroups` open set): `enum Blocks implements
  ButtonState` holds states never pressed, `enum Presses` states pressed as usual. `blocks()` is decided by the
  enum's name, so a bot's enum needs no body. Studio holds a constant it read as `BotConstants.StateConstant(group,
  name)` and writes it back by the open set; `BotStates` (`plugin/assist`) offers, parses (`disabled`,
  `Blocks.MAXED`) and declares one, adding it to the bot's enum before the look naming it is written. A press on a
  blocking look is `Pressed.blockedBy`: DISABLED for disabled, BLOCKED for a bot's, and `Pressed.state()` says which look stopped or carried it.
- **`Way`**: a parent and the input that opens the screen. Its input is a bare copy; `ScreenGraph.via` reads the
  parent's current input that `sameAs` it, so a look, a lock or a `when` added later counts (2026-10-15).
- **Conditions** (`Input.when`, `Way.when`, `ScreenVariant.when`) are method references only
  (`Firestone::eventOn`); `ScreenTypes.isMethod` refuses anything else before it reaches the Java.
- **`Navigate.to / isOn / where / press / state`** (palette, Interaction) are the bot's calls. `press(Screens.X.field[,
  Pick])` walks to the input's screen, scrolls its list, clicks the copy, closes popups and waits where the map says
  it leads (`ScreenWalk.press`); its `Pressed.result()` is DONE, DISABLED, BLOCKED, ABSENT, NOT_NOW or LEFT, its `landed()` the
  screen after, its `state()` the look the button showed. A press that leaves the game on its screen though the map says it leads away is pressed once more
  (lag); a second stay is LEFT. What may not be done twice (`ScreenWalk.mayRepeat`: the bot's own code, a drag, a secret's
  field, a field that types without clearing) is LEFT at the first stay. `Pick.untilNone()` presses until the button is gone or disabled; stopped
  before that, by its 50 presses, the walk's time or the run's stop, it is NOT_NOW with its `times()`. `state(button)` is how
  it looks now, nothing walked or scrolled.
- **The start screen and ways on their own** (the user's calls of 2026-10-18): `Setup.start()` marks the screen the
  game opens on, its loading screen, with no way in. `Setup.after(X)` (`Way.onItsOwn`) is a way with no input: the
  screen shows by itself once X is done — Home after Loading, Battle after Entering battle; transitions are screens
  chained so, not only the start screen. A walk presses nothing on it and waits for the next marker up to X's
  `loads(Duration)` (60 s by default), then ends STUCK, "stuck loading on X".
- **An overlay** (2026-12-26) is a screen shown over another, which stays below it: a popup, a dialog, a panel.
  - One an input opens, `Setup.named("Item info").overlay().from(HOME.item)`, is a place of the map as a page is: it has
    a parent, a depth and paths, a walk goes to it and through it, and it stays open while the run is on it
    (`ScreenMaps.held`). Closed, it shows what it covered: the page a look finds under it, else the page last seen, not
    always its parent (`MapGraph.over`, `Edge.landing`).
  - One with no way in, or only ways on its own, opens by itself (`ScreenGraph.onlyByItself`): the "popup" of this page.
    It is in no tree, nothing walks to it, and whoever meets it closes it.
  - Made one (`ScreenEdits.setOverlay`: `set_kind`, a marker cut with `overlay`, *A window over a screen* in Screens' ⋯), a screen keeps its ways
    in and loses its `backTo`, which says nothing on it. The start screen, and the first screen while others are reached from
    it, cannot be one. `read_map` names an overlay that still has a `backTo`, and each page whose own shot shows its opener's
    markers (`MapAudit.overOpeners`): a window mapped as a page, most likely. One that blurs or covers its page is missed.
  - `which_screen` says both: "On Mailbox (Screens.MAILBOX); over it Reward (Screens.MAIL_CLAIM)."
  - `ScreenWalk.shown` answers `Shown(base, over)`, the page and the overlays over it, lowest first; `place` is where the
    run is: the top overlay an input opens, else the page. `Navigate.where()` and every plan read the place.
  - Its class is a top-level one of `Screens`, never nested in its opener's: Studio's open set of classes reads only
    classes nested directly in `Screens` (the user's pick, 2026-10-18).
- **A way that leads up** (`MapLaws.leadsUp`) is an input of a screen under the one it opens: a Home button on every
  page, beside the page's way back. It is written in the upper screen's `alsoFrom`, never as its `from`, so the first
  screen stays the root. A walk takes it as any way, the way back first when both are as quick. What says where a screen
  hangs leaves it out: `parent`, `opensFrom` (so `whereOn`), `dependsOn`, and the screens always there. Deleting the
  page takes it off. No way leads into a `start()` screen: the crew notes such a link on its input instead.
- **A tab** (2026-10-22) is a screen shown inside the one its tab button is on, told by that button in its
  `State.SELECTED` look: `Setup.named("Gear").from(HERO.gearTab).tab()`, the button carrying `Look.of(GEAR_TAB_ON,
  State.SELECTED)`. It needs no marker of its own (`ScreenGraph.markers` adds the look, through the reference Studio
  reads the way in as). The screen it is in, and its other tabs, are left from it as from that screen: its edges are
  copied onto each tab (`ScreenGraph.edges`), so a walk presses a sibling tab directly, and its way back is that
  screen's. A walk to the screen it is in arrives once any of its tabs shows (`ScreenGraph.tabOf`). An input of the
  screen is found on that screen's class when pressed from a tab (`ScreenGraph.holder`: its area). The
  ⋯ menu's *A tab of …* and edit_map's `set_kind tab` mark it (`ScreenEdits.setTab`).
- **Edge costs** (2026-10-22): `Setup.takes(Duration)` is how long a screen takes to show once its way in is done,
  written by try_input and ▶ Try from the time the screen took to settle (`ActTools.Entered.took`, rounded to
  100 ms) on a screen opened or reached with no time yet. `ScreenGraph.pathTo` is a Dijkstra: an edge costs the
  time its screen takes (`TAKES_MS`, 1 s, when not measured) plus `STEP_COST_MS` (300 ms), a way on its own the
  time the screen it leaves loads in; ties keep the path a search by fewest edges finds first, so a map with no time
  walks as before.
- **A look's shot** (2026-10-22): a frame showing one of a screen's looks (`ScreenWalk.lookOn`) is that look's shot,
  and leaves the screen's own; ❄ Freeze's retake, a cut marker and a walk's retake all save so. The panel's
  *Look* picker shows the screen in one look: its shot (`ScreenShots.shown`, the screen's own while the look has
  none) on the panel, the board and its card, and only the rows every look shows plus that look's own
  (`ScreenCards.rows(graph, constant, look)`).
- **The shot is named in Java** (the user's call, 2026-10-22): `Setup.shot("screens/HOME.png")` and
  `ScreenVariant.shot(…)`, a path in the bot's resources that a run never reads. A shot found by the screen's
  constant was lost by any rename that did not move the file too. The first save (`ScreenShots.save`) picks a path
  no screen names (`ScreenShots.fresh`: `screens/<CONSTANT>.png`, `screens/<CONSTANT>@<look>.png`, then `_2`…),
  writes the file and then the path into the setup, one history step; a later save writes over the file the Java
  names. A screen whose Java names no shot has none, whatever files the folder holds, with one exception
  (2026-10-30): the first read of a 🗺 Screens window or pane, once a project and Studio session, names a map's old shots (`ScreenShots.unnamed`, then
  `adopt` through `ScreenBook.updateAll`, one history step), `screens/<CONSTANT>.png` for a screen naming none and
  `screens/<CONSTANT>@<look>.png` for a look naming none, each only while the file is there and no screen or look
  names it. A delete removes the files its Java names. `ScreenShots.inResources` turns a screen's shot, as the Java
  names it, into its file; it answers empty for a path outside the resources.
- **A rename renames the constant** (2026-10-22): `edit_map rename` and the card's ⋯ *Rename* give the screen its
  name and the constant and class that name makes (`ScreenBook.constantFor(graph, name, own)`), every use renamed
  by binding (`PluginValues.renameGroup`), one history step; a name that makes the same constant keeps it. Studio's
  own rename of a member of any plugin's open set, from the canvas or the assistant's `rename`, is planned the same
  way past the file's lock (Studio's `ManagedRenames`), so `Screens.MARKET` renamed anywhere renames its class too.
  The shot stays where its Java names it.
- **A screen that needs you** (2026-11-29, spec `../docs/superpowers/specs/2026-11-29-run-waits-on-you-design.md` in
  the umbrella): `Setup.needsYou(NeedsYou.ELSEWHERE).says("Tap the number on your phone").shows(Elements.NUMBER)`.
  `api.screens.NeedsYou` is where the user acts, `ON_SCREEN` (a captcha, a code typed on the page) or `ELSEWHERE`
  (a prompt on their phone); `UNKNOWN` is read only, never written. `says` is the author's sentence and `shows` the
  element whose words and cut the run adds ("…: 64"); each is its own link, so `needsYou` sets the where alone.
  A run on such a screen tells a `RunStatus` that waits on its user: the sentence, the element cut off the frame at
  full size (the still when the cut fails or is over 512 KB), told again when the element's words change; Studio's
  Runs card, the editor's waits bar, the notice and the pilot show it amber. The SDK's `StatusView` frames the
  element's area on the live screen by matching that cut. edit_map's `set_needs_you(screen, where, says, element)`
  writes all three (no `where` clears them, `unknown` is refused, an element the bot has not saved is refused);
  read_map prints each wait.

## Scrolling areas (`api/screens/Scrolling`, spec `../docs/superpowers/specs/2026-11-28-screen-areas-design.md` in the umbrella)

A screen is a part that stays and zero or more areas that scroll, the same for an Android app, a website and a game
drawn as pictures (the user's rule of 2026-11-28: a screen's structure is BotMaker's own, a UI tree only one finder).

- **`Scrolling`** is an input, a `public final` field of its screen: its box (`Area`, measured from a picture of the part
  that stays, or `Area.ofFrame(x, y, w, h)` in fractions of the frame for a screen that is all area), how it scrolls
  (`Scroll`), its `Axes` (vertical when not said, `BOTH` for a research tree), its whole content's shot
  (`content("screens/SETTINGS@list.png")`), that content's size in boxes (`wide`, `tall`), `endless()` when the survey
  saw no end, and an `element` that finds the list in an app's tree, a finder beside the box. Its traits are its parts'
  defaults.
- **The area places its parts** (2026-11-28): a part stays a plain field, `Button.of(Pictures.ABOUT_PHONE)`, and the
  area keeps where each part's centre sits in its content, across and down in boxes, never pixels:
  `.places(List.of(Inside.of(Pictures.ABOUT_PHONE, 0.5, 2.7)))`. An `Inside` names the part by its finder, an
  `Element` or a picture (compared by id), so a readout of the same row shares the place, and field order does not
  matter: a part naming its area field would read a field not yet set while the screen class loads. Since 2026-11-28 a
  place also keeps the part's size, in boxes (`Inside.of(Pictures.ABOUT_PHONE, 0.5, 2.7, 0.96, 0.08)`), measured by the
  tool that places it, so 🗺 draws the part's real rectangle; a place written without one is drawn as a mark. An area places a
  finder once; `MapScreen.placing` moves a place from another area. Removing the last input or readout found by a
  finder drops its place, and `read_map` names a place no part is found by. A density change keeps the place. A
  marker inside an area is refused at write time: it scrolls away, so a screen is told by what stays only.
- **Held pictures** (`holding(List)`): an area may hold pictures with no place yet. A run looks for one by scrolling
  (`MapScreen.held` gives the run its `HeldList`: the area's scroll and those pictures), with the area's traits, and
  anywhere in the band they were cut in (`Reach.band`: their places, grown by the largest). `survey_area` places each
  held picture it finds on the content and lets it go; a cut placed inside the area another way lets it go too. An
  area whose last picture goes stays.
- **Stitching** (`internal/screens/Stitch`, pure): frames in, one content picture and each crop's place out. Each frame
  is cropped to the box and placed against the one before by `FrameShift`; a two-way area goes in rows. The end is
  the first scroll that moved less than a quarter of a step; with none within `most` scrolls the area is endless.
  Each point of the content takes the colour most of its five most central views agree on (central along the ways
  the crops moved); on a tie a view whose box pixel is not one colour, other than the background's, in every crop wins,
  then the most central: what floats at one place of the box (a search bar pinned at its top, a
  fade under the navigation bar, a scroll bar, a button) is outvoted where other crops show the content clear. Taking
  each point from the first crop to show it put every row a scroll brought in at the box's faded bottom edge (B4b).
- **Surveying** (`internal/screens/AreaSurvey`, `plugin/assist/AreaTools`): `survey_area {screen}` scrolls once to find
  the box by what moved and what stayed, scrolls to the end and back, saves the content beside the screen's shot,
  writes the field (one history step) and lists each line of text the content holds with its place. 🗺's ⋯ Screen ▸
  *Survey a scrolling area…* is the hand path.
- **Placing** (`plugin/assist/AreaPlaces`): `save_element` and `crop_pictures` on a surveyed area match the box's view on
  the content and write the part's place in the area's `places`, so a row alike to others is placed at its own row.
  `read_map` checks such a part on the content, not on the screen's shot.
- **The walk** (`internal/screens/AreaWalk`): before a part placed in an area is pressed, the box's crop is matched on
  the content to say where the view is (else the last place plus each scroll's `FrameShift`), and the area is scrolled
  by the difference, one scroll at a time, the game let settle between. It reads pixels only. `try_input` and
  `go_to_screen` walk the same way.
- **🗺** (layout B, `plugin/map/AreaScroll`): the panel draws a surveyed area's content over its box on the shot,
  scrolled in place by the wheel with a thin bar showing where, each placed part boxed at its place; the picked part's
  Where says its area, place and finder. Only areas one box wide are drawn so for now.
- **Views** (spec `../docs/superpowers/specs/2026-12-08-area-views-design.md` in the umbrella): an area whose layers
  move at their own speeds (Sword x Staff's Home island, its parallax) cannot be stitched, so it is surveyed as still
  views of its box one jump apart, never joined: `.views("screens/HOME@island").columns(3)`, each view
  `<column>-<row>.png` in that folder (`Scrolling.viewFile`); a list down has views `(0, i)`, one across `(i, 0)`, a
  two-way area a column × row grid. `survey_area {screen, field, axes}` takes an area so (`AreaSurvey`), and a place
  in it names its view (`Inside.column`, `row`), across and down then fractions of that view's box. A jump is half
  the box, centred on it: a drag from the centre of a frame-wide box ends off the frame. On Android 11 and later it is a
  quick drag held still before the finger lifts (`Reach.dragHeld`, `Emulator.heldDrag`), which moves the content by its
  very length and is then looked at once; elsewhere it is slow (0.2 px/ms), as a quick drag flings a game's camera on
  and its front layer runs ahead of the finger. A two-way area is walked from where it stands to the nearest place not
  seen beside a view that shows something on that side (`AreaSurvey.Grid`), so its blank corners get no view and what
  lies past more than half a box of blank ground is not found: begin with the area full of content, as the box is what
  the first scroll moves. A look all of one colour is a failed capture and is taken again. A jump moved when its shift
  reads more than a pixel or more than a quarter of the box changed (`MOVED_SHARE`): layers at their own speeds under a fixed HUD
  read no shift. The survey places the area's held pictures and the screen's buttons its shot does not show (cut on
  a view before the area was surveyed, `AreaTools.strays`). Views are colours of one hour: at Home's night the right
  view scored 0.85 only where the house is lit, elsewhere none passed 0.6 (the gradient probe decides). **The walk**
  (`internal/screens/AreaViews`) recognises the view on screen by the box's middle half matched on each view
  (`VIEW_SCORE`), jumps one view at a time towards the part's, recovers a half jump by matching again, and gives up
  when a jump lands on the same view or on none. **🗺** draws one view in the area's box, its parts boxed on it, and a
  filmstrip of the views under the shot (a grid for a two-way area); a thumbnail's click or a picked part shows its
  view. Stitched areas stay as they are until AndroidSettings is surveyed again.
- **A list or a skill tree is an area** (`Strip`, `Tree` and `Node` were deleted 2026-12-27): `edit_map group`, a scroll
  tried over a cut, a new screen opened by a scroll, a cut said to be a scrolling area's button (`BoardCuts.Member`) and
  🗺's *Scrolling area…* each write an area over the frame holding the buttons (`ScreenEdits.holding`, `setHeld`), named
  after its first button (`tavernArea`). `edit_map link` is refused and names `survey_area`: a map keeps no line between
  buttons. An area both ways that was not surveyed scrolls one way only. A bot that still has one of the three types is
  converted by the rules SDK 1.15.x ships, when its upgrade goes through that release.

## The graph and the walk (`internal/screens`)

- **`ScreenGraph`** is the one pure model every consumer reads: edges, `pathTo`, `presence` (a screen only
  behind an `occasional` input shows at times, one behind a `locked` input is locked: read off the edges, never
  flagged), shape, the pictures each screen uses, and what each screen owes (`owed`; an `owes` entry
  "marker — why" stands for the marker).
- **Done-ness is the graph's** (2026-11-20, spec `../docs/superpowers/specs/2026-11-20-explore-screen-done-design.md`
  in the umbrella; one meaning for the run, the MCP and the window). `status(screen, field)` is an `InputStatus`:
  `LINKED` (a way from it is mapped, or it is the way back), `STAYS` (pressed, no screen change, its effect typed on
  the input), `NOT_PRESSED` (a verdict other than free, or locked), `FAILED` (pressed, the press did not take) or
  `UNTRIED`; an input that comes and goes is left aside. `left(screen)` lists the `UNTRIED` and `FAILED` ones, the
  screen's own work first and information inputs (`isInfo`: kind INFO, or help, rules, a leaderboard by name) last.
  `done(screen)` is all cut and nothing left. All cut is the screen's `Setup.isAllCut()`: a screen read off a tree
  gets it from its `TreeAnswer` (`allCut`, written by `TreeAnswers`), a picture-only screen from the Cartographer
  (`write_notes allCut`, at the screen's `UNKNOWN_SCREEN` stop), so a screen nobody marked is never done. Overlays that open by themselves and start screens keep the
  exceptions `noneCut` had.
- **The next screen** is `nextToExplore(at)` (2026-11-20, in place of 2026-10-16's breadth first): `at` itself while
  it is not done (finish here), else the not-done screen nearest `at` by the map's ways; ties, and a call with no
  `at` (no run live), go by presence, information last, depth, then declared order; a locked screen or an overlay that opens by itself is
  never next. A
  walk on the web costs about 12.6 s a press, so a run never crosses the map back to a shallow screen. The run
  passes a predicate that leaves out its set-aside screens and the ways it found missing this visit
  (`notSeenHere`); the MCP (`Protocol`, `NotesTools`, `read_map`'s `MapReport`) and 🗺 Screens ask `ScreenGraph.nextWork(live)`, with the live
  run's screen when the journal has one (`Journal.liveAt`). Nothing goes to an overlay that opens by itself.
- **`ScreenWalk`** finds where the game is (`where`: the place, an overlay first; its page by `whereOn`: a screen opened from another, by any way in, hides it; of two
  shown that neither hides, the one told by more markers wins; the screens one step from where the game was first,
  every screen only when none of them shows; markers looked for near their cut place, `Reach.findEachNear`, the
  place and `MARKER_MARGIN` both scaled from the cut frame; when no screen shows near, the screens one step away
  over the whole frame, a window of another shape having moved the UI pinned to its edges — never every screen,
  which took 11 s a poll) and
  walks one edge at a time: do the input, wait for the next marker up to twice the time the screen
  `Setup.takes` (at least `LEAST_STEP_MS`, 2 s; `STEP_MS`, 10 s, for a screen not measured), close a popup that
  shows, plan again from where a stray step landed. A step still on its screen after its time is done once more; one
  that may not be done twice (`mayRepeat`) is waited for once more instead, and its input is not taken again from that
  screen in that walk. A way back is done once the left screen's marker is gone,
  wherever it lands. Ends: ARRIVED, NOT_NOW, LOCKED, MISSING (the map names a picture the game no longer shows:
  Upkeep), STUCK, STOPPED.
- **Overlays are closed** (2026-10-16; no run method) but the one the run is on, or walks from or to.
  `closeOverlays(frame, keep)` closes each other one a frame shows, the upper first, by its
  `back` (else the usual close button), waits for its markers to go, and throws `Stayed` if they stay or nothing
  can close it. With no close button in the map, or a refused one, Android's Back closes a popup that has the focus. It
  is pressed once more when the popup is still shown, focus included, after the whole wait: with a keyboard open, the
  first closes only the keyboard. `PopupGuard.check` calls it before every vision step, keeping the overlay held; with no overlay in the map it takes
  no frame. A raw click that opens an overlay does not hold it, so the next vision step closes it: `Navigate.press` and
  `Navigate.to` hold it.
  `uncover` clears a window the map lacks when a frame shows no screen of it: one of the map's close buttons (each
  way back that clicks a picture), then **Android's Back, once**, since Back can quit a game or leave it. Back waits until
  the last seen screen's load and a step's time have passed since the last input and the picture holds still; it is never
  pressed on a screen another follows on its own, on what a key brought up, while another app is in front, where the
  `PressGate` refuses it, or again before a screen of the map was seen (`ScreenMaps.backSpent`, kept over a recovery and a
  restart). A mapped quit question it brings up is answered by its own way out alone. **A window that stays ends the
  run** (`Cover.Left`, thrown as `Ending.fail`, which no recovery takes up), and so does one on a platform with no Back:
  the words say what was pressed and to map the window in Screens, and its picture is kept with the run. A window
  behind which the page is still recognised goes unseen. **A walk presses a key last** (2026-11-28; Escape asked to quit the
  game or closed the wrong screen, 2026-11-03): a way that is a key, or Android's Back on a page, is taken only when no
  way without one leads there, and that Back never where the page's Escape is mapped to open another screen. A key that
  lands off the map ends the walk MISSING; so does a way back with no input, no close button and no Back, "map the button
  that does it". A `Navigate` walk (`uncovering()`) uncovers once,
  after a second look, and says so ("An unmapped window covered Home; Back closed it: map it."); the assistant's walks
  never do. A timed-out wait does the same through `PopupGuard.uncover`, and a plan's press that ends on no screen of the map
  through `RunGame`. A mapping walk (`LiveMoves`) is told of a window that stays, and goes on by its own recovery.
- **A run recovers through its home**: a `BotStuckException` from a press or a `Custom` method ends the round, the
  run goes home and the plan picks again. `InstalledRun.home()` is a walk to `ScreenGraph.home()` (the run's
  own home method went on 2026-12-07): the `root()` (the start screen, else the first screen reached from none, overlays aside), or
  past a start screen the one its loading ends on. Nothing leads back to a start screen. (Activities, their screen
  pills on 🗺 and Live's *Record into* went with flows on 2026-11-09.) *Record: A · input → B* stays the map's: it
  writes a way in.
- **`Reach`** is what acts: `RunReach` for a run (the bot's capture, confidence and click spread),
  `ToolReach` for the assistant. `perform` is the one place an input is done, each through `press(Point, Gesture,
  Duration)`, `keys(Combo)`, a field's `type(text, clears, submits)` and a drag's `drag(from, dropOn(…), time)`
  (`press(Button, Rect, frame)`, false when the drop is missing); words are found by `findText(caption, frame)`,
  the area placed beside its anchor on the frame and cut out, then `read` (OCR, a test's fake). A list member not in view is scrolled
  to over a member that shows (past them all, where the last one showed; none yet, the band's middle),
  its `Scroll.most` times each way. After each scroll the list is looked at until two looks agree (`Reach.settled`, up
  to `SCROLL_SETTLE_MAX_MS`; members still where they were are watched to the limit, as a game may glide late); a
  scroll after which every member that shows sits where it was (`Reach.still`, 4 px) met the end and turns back once.
  A walk plans with a list member that comes and goes, out of view, only when no other way is open.
- **Telemetry**: Navigate fires `on screen <CONSTANT>` (`ScreenStep`); the run bar and 🗺 Screens show its name.

## The assistant's tools (`plugin/assist`)

- **`ScreenBook`** reads and writes `Screens.java` through the host, on the FX thread; `plugin/pictures/ScreenMapRead`
  is the one safe read the editors, picture groups and the constant view share. Writes that do not name each other go in
  `ScreenBook.together`, all or none. One that names what the write before it declares goes through
  `ScreenBook.inOrder`, whose answer says what was written and what was not (`ScreenEdits.WRITTEN_IN_PART`).
- **The editor's map is the Java as written** (2026-12-14 to 12-17, plan `../docs/superpowers/plans/2026-12-14-tools-read-expr-parts.md`
  in the umbrella): `plugin/pictures/MapShape`, read by `MapShapes.read` off the `Expr`s of `Screens.java` and
  `Groups.java`, never evaluated, holds each screen's and group's parts, ways in and way back. A run walks its own
  `ScreenGraph` of real screens; the tools, cards, checks (`ShapeChecks`) and the graph a live picture is matched
  against read the shape, so a way written by a lambda or a method of the bot is a part like any other. A write edits
  one part: `ScreenWrites` queues a screen's changed fields and setup calls, `PartExprs` rewrites only the calls that
  say what changed, keeping the rest, its constants and comments. What only a run can say (a field typing a
  parameter) the tool does not guess: it answers that a run is needed, naming the parameter.
- **Discovery** (`MapTools`): `crop_pictures` cuts a screen's inputs, marker, back, looks (`variantOf`,
  `screenLook`, `when`), `sometimes` and `overlay`; `place_pictures` puts pictures the bot already has on a screen;
  `try_input` clicks each input of its list and records what it did — opened a new screen (owing its marker), led to a mapped one
  (a way in or its way back, found with `whereOn`), changed it in place, or nothing. An input
  that opens an overlay is its way in, as any page's; the way back is told by what the overlay lay on, so closing one opened
  over several pages is no way into any (`MapTools.goesBack`). It ends at a window that opens by itself, tried only while it
  shows. Whether
  it left the screen is its own markers going while the screen holds still a second, never the share changed
  (`Departure`, 2026-11-03: an animated background changes much, a tab little); back again is a redraw in place; a
  screen with no marker of its own is told by its buttons' pictures, else the try is refused. Its
  `match` tries one copy of a repeated picture (the picture's one cut split into an untried input per copy first), and
  `which_screen` with `everywhere` numbers the copies;
  `not_a_screen` turns a screen back into a tried input on each of its ways in; `go_to_screen` and
  `which_screen` walk the map as a run does; `read_map` prints it (`plugin/map/MapReport`). The tool refuses while a
  screen owes its marker; a screen finished walks to `nextToExplore`.
- **Cuts** are a box, a round or a free polygon (`plugin/screen/CutShape`, `PictureCuts.cut/ellipse/polygon`): outside
  the shape is transparent and the matcher masks by alpha, so a small round icon over a moving background is cut
  whole without it. `crop_pictures` and its replace take `shape`/`points`; the Capture window's ✎ toggles the shape.
- **`edit_map`** (`MapEdits`) fixes a wrong record by hand, nothing clicked: rename, delete, `set_kind` (screen,
  overlay, start, tab), notes, an input's result, kind or copies (`repeated`), reset or remove an input, use one as
  the way back, remove a way, a way's, input's or look's `when`, a new screen under another. Each action is the
  `ScreenEdits` method the window's menus call.
- **An input is named by its field** in `edit_map` and `try_input` (`picture: beerBuy`), as `read_map` lists it, or
  by its picture as before; an area's field tries a picture it holds that shows, by its notches
  (refused when it is dragged). `read_map`, the 🗺 rows and the
  constant view say what the class form adds (`ScreenCards.Row.traits`): `repeated`, and an area's scroll as measured
  (`wheel -5, step 120px, settles in 400 ms`, or `not measured`).
- `Protocol` and `SdkAssist.GUIDE` say when each runs (Discovery, Upkeep).

## Keep exploring's build rate (2026-11-20, plan `../docs/superpowers/plans/2026-11-20-map-build-rate.md` in the umbrella)

The rate that counts is how fast the map gets built, screen by screen, on every target (a PC game, an Android app, a
website), not how fast one press goes: a whole screen should be built in a minute or two.

- **A screen's clock** (`internal/explore/ScreenClock`) is the time the run spent on it since it first reached it, charged each
  round to the screen the run was on. It is split by what the time went to (`Spent`): pressing, settling, walking,
  waiting on Claude.
- **Built** means nothing on it is open (`ExploreLoop.open`, one line a kind): every input the run pictures has its
  picture (a website's; an app's element is found by its tree, so none is held open for a shot), every way and input
  is tried and has its verdict, no way waits on its condition, no stop is parked on it (a missing fact or condition
  counts by name), and, in a run that plays a plan, no input spends a fact with no action of the plan's goals pressing
  it. Leaving a screen writes `ExploreEvent.Built` or `ExploreEvent.Building` with what is open, the latter only when
  that changed, so a hub passed again and again says it once. A parked stop arriving on a built screen opens it again.
- **The budget** (`Settings.screenBudget`, a `ScreenBudget`, 2026-11-20): the presses the screen has had and still has left, times the press
  call's time measured this run, never below 2 minutes nor above 15, never shrinking; a screen whose clock runs past
  it unbuilt is set aside
  (`ExploreEvent.SetAside`). The run walks to the nearest other open screen and comes back once no other is open, for
  a ranked press on it too. The same walk made three times with nothing pressed since is made no more until a press or
  a changed map (`ExploreLoop.walks`): walks that lead round end, and the run stops on what is still open.
  Back and still unbuilt after a second budget, the run stops as `StopKind.LOW_YIELD`, saying what is open and where
  the clock went. A `resume` gives the screen a fresh clock, answered once it builds; `resume ignore` leaves it as it
  is for the run, across a restart too. A low-yield stop holds nothing open itself, and a parked one is answered when
  its screen builds.
- **A restart** (`restoreClocks`) reads the journal back: built screens stay built with their clocks, open ones keep
  theirs, set-aside ones stay aside.
- **What reads it**: the journal's `JournalView.build()`; the explore tool's `status` and `wait` end with one line
  (`map: 4 built (median 1m40s), 2 open: PRICING 3m12s (9 untried)`, `ExploreTools`), and the map's Run tab lists it.
- **A website's settle** is shared's `WebPage.settled`: quiet 500 ms with nothing it waits for in flight. It does not
  wait for a streaming request (`EventSource`, `WebSocket`, `Media`), nor for a worker's own script (type `Script`,
  initiator `other`), which loads in the worker's target and never finishes on the tab's. A `style` change counts
  only when it shows or hides a node (its inline `display` or `visibility`). Every input counts as activity, so a
  settle after a press waits at least the quiet half second. nunu.ai's home page settled at the 10 s cap before;
  it settles in about 4 s now, Chromium's start included.

## Dev discovery (2026-11-19, spec `../docs/superpowers/specs/2026-11-19-dev-discovery-design.md` in the umbrella)

A stop that is Discover's own mistake, not the game's, is part of *Keep exploring*'s flow: the run holds it, the SDK is
fixed and rebuilt, and the run restarts on the new jar and replays it.

- **Only on a `-SNAPSHOT` SDK** (`internal/explore/DevBuild`), which only a dev-mode project loads. On a released SDK
  each source below raises the plain stop of its kind instead: a bot's author is never told to edit the SDK.
- **A fault** is a stop of kind `StopKind.FAULT`, with an `ExploreEvent.Faulted` saying what found it, its evidence
  and the SDK version (`ExploreLoop.fault`). Its sources:
  - `skipped`: the plugin side left out lines of what the run settled.
  - `did-not-take`: the same place settles again right after its answer was written.
  - `exception`: Discover's own code threw.
  - `claude`: Claude calls the open stop one, `explore fault <id> <why>`.
  - A replayed fault's place raising its old stop again comes back as a fault ("the stop came back … after the SDK's
    reload").
- **Held, never parked**: only the SDK's reload, `explore resume <id> ignore` (a misreading, which deletes the memory)
  or the run's end lets it go. A plain `resume` of it changes nothing but says `ExploreLoop.FAULT_RESUMES`.
- **`resume.json`** (`ResumeFile`), beside the journal, is written before the run holds: the fault, the stop kind its
  place raised, its source, the screens seen, presses tried, ways that worked and text places answered, and the time
  and presses spent of the run's budget: a restart has what is left, one started with arguments of its own the whole
  of theirs. It is run data, never in `params/`, a version, a publish or a `.bmk`. A *Keep exploring* that finds it starts there
  (`ExploreEvent.Restarted`, ↻ in the Run tab's *Events*), walks back to the fault's place and replays it: the plain
  stop passes it
  (✔ fixed, `replayed`), the stop again is "the fix did not take".
- **`explore reload_sdk <id>`** (`ExploreTools.reloadSdk`) is refused unless `<id>` is the fault held now. It calls the
  contract's `StudioServices.devReload` with *Keep exploring*'s `RunEntry`; the core (`DevReloads`) loads the
  admitted classpath on a loader of its own first and refuses, with nothing stopped, a jar that does not load or no
  longer declares the run. Then, off the call's thread, it stops the run, reloads the plugins and starts the entry
  with no arguments, so the budget is the default. What fails after that is on the status line and in the core's log
  only; `explore wait` answers the replay.
- **A resume reloads the bot only when it changed** (`Generation`, 2026-11-21): a SHA-256 of `src/main/java` and
  `src/main/resources` equal to the last generation's compiles nothing (`Unchanged`, same generation number); a
  resume with `ignore` reloads nothing at all. Each new generation closes the loader of the one it replaces, except
  generation 0, whose classes the run's entry holds to its end. A changed bot is compiled whole: one class may have
  inlined another's constant, and a deleted class would linger.

## Who takes a stop: the agents and the run companion (2026-11-21, audit `../docs/audits/2026-11-20-sdk-explore-audit.md` §2.3 in the umbrella)

A run exploring on its own hands each stop to one role, so no agent sees a stop it cannot fix. Each `StopKind` has
its `StopRole`, which every stop line of the journal carries as `role`.

- **Settler**: the run's own side. What a page's tree answers (`TreeAnswer`) is written into the bot by the run's
  companion, `plugin/SdkCompanions` → `TreeAnswerWatch`, declared by the SDK's `companions(…)` step: the core
  starts it with a Keep exploring or Discover run and stops it at the run's end, once however many clients are
  connected (contract `run.RunCompanion`). Its code stays in the SDK.
- **Cartographer**: a Claude session with the map tools only. It takes stops about the map, its pictures,
  conditions and verdicts: `explore wait role cartographer`, fix, `resume`. A verdict that can spend real money, or a
  call only the user makes, it hands on with `explore ask <id> <why>`, which parks the stop for the user (`park <id>`
  in the journal).
- **Mechanic** (`--dev` only): a session in a worktree lane of botmaker-sdk, on a Discover fault or the bot's code
  throwing. It turns the fault into a failing test, fixes it, commits in its lane, installs the lane's SDK and calls
  `explore reload_sdk`. The lane's branch is the user's to merge.
- **User**: the guard, stuck and asked stops, and what only they decide. The map's Run tab lists them under *For you*,
  with resume and ignore. Claude never takes one: `resume` and `fault` refuse a user's stop, open or parked, and a
  `wait` with no role passes over them ("Still running … It waits on <id>, the user's").
- **The watcher** (`tools/explore-watch.sh <bot> [--stops N] [--dev]` in the umbrella) runs the agents headless: a
  fresh interactive `claude` per batch of N stops in the tmux session `explore`, each ending its last reply with
  `EXPLORE: done` (`tools/hooks/explore-mark.sh`), `cswap switch` on a usage limit, subscription only. `--dry-run`
  prints what it would hand to whom from the latest run.

## A run given a goal: the crew (2026-11-24, spec `../docs/superpowers/specs/2026-11-24-explore-agents-design.md` in the umbrella)

A Keep exploring run started with a goal (`ExploreGoal`: what to reach in words, and optionally the screen whose
reaching is the goal) is worked by a crew the core hosts, each member a role of `StopRole`, and the journal is their
only channel.

- **Explorer**: `ExploreLoop` itself, deterministic. Toward a goal it presses the frontier's best-ranked press first,
  never one ranked destructive or risky, never a label on the denylist (`Frontier.denied`), and counts a press and an
  agent session against the budget (`Settings.spending(presses, calls)`, `End.BUDGET`). It ends `DONE` only on a
  witness (`Witnessed`): the goal's screen reached, or a proposed done whose mark the frame shown now reads; a done
  with no witness is a `Finding(NO_WITNESS)` and the run goes on.
  **Whether a tree tells the screen is asked of each screen** (`TreeTells`, 2026-12-26): it needs a heading
  or a named part other than the view the app draws on, which is all a Unity game's tree holds on every screen; an input
  tells too, but not alone over such a view. With none, a
  screen the map lacks is an `UNKNOWN_SCREEN` stop with its frame, the Reader's; Android's own page or sheet over the
  game is still written from its tree.
  **The run presses every free button itself** (2026-12-26), one a tree finds or not. One found by its picture, words or
  spot is first looked for (`Play.shows`); absent, it is looked for again on the next visit, then given up. When no tree
  tells the screen, the markers the frame shows judge the press: another screen of the map is a way, the same one a note
  whatever moved behind it, and none an `UNKNOWN_SCREEN` stop holding the frame before the press too (`Stop.beforePath`).
  The same screen whose markers all show clearly darker than before the press, for five looks a second apart
  (`Play.markerLight`, `ExploreLoop.darkened`), is an `UNKNOWN_SCREEN` stop too: a window the map lacks opened over it.
  Resumed with it still open over the same screen, the game is restarted. Missed: one that darkens nothing, one that
  fades in after the first look, and any over a screen with no picture marker but the pressed button's.
  A press during which an overlay was closed gets no note: the overlay may be what it opened. It is its way in when the
  overlay has none and was added since this same press first met a screen the map lacked (`ExploreLoop.openedAgain`).
  **An overlay a button opens is explored as a page is**: its inputs are pressed, and it is left by its way back to what
  it covers. With none the run can press, the game is started again once (`leftWindow`). One that opens by itself is
  closed where it is met, and no walk is for it. A dialog or a menu a tree tells is written as an overlay, whatever
  opened it (`TreeAnswers`, `Overlay.overPage`), unless only its page's route tells it.
  A run ending `UNREACHABLE` writes a finding naming each input left and why.
- **Coordinator** (`plugin/assist/Coordinator`, stepped by `CoordinatorHost` in the core's run companion): a pure step
  over the journal that beats, leases a stop to its role's worker with an expiry, takes back a lease that ran out
  (`Released(false, "timeout")`) and leases it again up to its attempts, parks a stop whose role is absent, and ends a
  run with no progress for its quiet time. A watchdog ends the run `STUCK: coordinator silent` when its beat is older
  than the heartbeat. **A clean exit is no success by itself** (2026-12-26): a Reader that ends with its stop neither
  resumed nor handed to the user failed its try (`Released(false, "settled nothing")`, `JournalView.unsettled`), so the
  stop is leased again, then parked, and the run goes on. While a usage limit holds, `AccountWatch` looks every 15
  seconds at which account `claude` is signed in to; another one than the refused session's lifts the limit
  (`Limited.lifted`). The account is compared in memory only, never written. **The workers' server is asked first**
  (2026-12-26): before a crew's first lease, `WorkerServer` starts the server of `worker-mcp.json`, lists its tools and
  the plugin version it serves, and compares them with this plugin's own `explore` and `read_map` schemas. An action or a
  field missing there, or no answer twice, leaves the Reader and the Evaluator absent (their stops are parked) and
  writes a `NO_TOOLS` finding with both versions. The copy of `worker-mcp.json` in the run's folder names the run's bot
  (`BOTMAKER_BOT`), so a worker's calls go there whichever bot Studio shows. A worker's session refuses every served tool its role does not name
  (`--disallowedTools`), so it does not see them.
- **Reader** (the Cartographer's role): a Claude session per stop that looks, queues map edits (`EditQueued`, ids
  `<stop>-N`), ranks the screen's presses (`Ranked`, 0 to 10, tagged) and resumes. One writer carries the edits out
  (`EditWriter`): each id once, so a host restarted with edits queued writes none twice, none once the
  run ended, and never one that acts on the game (`MapEdits.OnGame`). The Reader cuts its pictures on the
  stop's own frame (`crop_pictures` through `apply_edit`, 2026-11-24), never a fresh screenshot, and may not resume
  with `ignore` a frame it drew nothing of. **A stop with no elements is a game's** (2026-12-26, `ReaderPrompt`): its
  prompt, `reader-game-prompt.md`, asks for the screen's name, a marker, its buttons with their verdicts and its way
  back, all as pictures. The Reader marks a window as it adds it, by one test: a window that leaves the screen behind it
  in view is an overlay. One that no press opened is given no way in. In a game, a button that starts a fight or claims a free gift is `free` and ranked `safe`, in
  every Reader prompt that judges or ranks (the user's word, 2026-12-26); one that costs something or shows a price is
  `never`. **An item's button with no price is pressed on a test account only** (the user's word, 2026-12-26): the run
  is told so by its argument `testAccount` (`ExploreBudget`, off unless given), the journal keeps it (`Began`,
  `Restarted`, `JournalView.testAccount`), and the game, verdicts and stuck prompts then say it (`ReaderPrompt.ITEMS`).
  The bot's map never holds such a button as `free`, which the next run, on the user's own account, would press: it is
  `never` with one fixed reason (`ScreenGraph.TEST_ACCOUNT_ONLY`), and only the run told its account is a test one reads
  that as free (`ScreenGraph.onTestAccount`, `verdict`). It is the mark of a button that
  opens or shows an item: one whose picture, field or words confirm, accept or take something stays `never` there,
  whatever the Reader said (benchmark `last-3-lookalikes-4`: Confirm on an item's window). A tick with no word, cut
  under a name that says nothing, only the prompt keeps out. What a run may press is asked of `ScreenGraph.verdict`, not
  of the input.
  **What the bot's notes forbid stays unpressed** (2026-12-29): the Reader is given the whole game's notes, the start
  screens' and those of the stop's screen (`NotesTools.forCrew`), put above its prompt's own verdicts, and does not start
  when they cannot be read. The run itself refuses a press whose name holds one of the author's guard words
  (`Guards.named`), as one with such a word beside it. **A game the user keeps open is never restarted**: with the
  argument `keepGameRunning`, the run brings it back in front instead (`LivePlay.backInFront`). What a door opened that is
  then still shown holds the run for the user (`ExploreLoop.heldBehind`), and a bot with no launch target cannot start
  so: nothing would tell the game from what is in front of it.
  **A run reviews a known map only when asked** (2026-12-29, argument `reviewMap`, with a goal): a screen whose inputs all
  have a verdict raises no stop, so the crew has nothing to do on it, whatever the map lacks. With it, each screen the map
  held at the start and does not say is all cut raises one `StopKind.NOT_ALL_CUT` as the run reaches it
  (`ExploreLoop.review`), whose Reader (`reader-review-prompt.md`) compares the frame with the map, cuts what is missing
  and writes how the screen stands: `write_notes` with `owes` and `allCut` alone (`EditWriter.stateAlone`), since the
  notes' words are the user's.
  Nothing else marks an account as a test one, and the map's bar does not offer it: `run_bot` with `args` gives
  it. Three seconds after a stop the run keeps a second frame (`Stop.laterPath`, `Pauses`); a cut that frame does not
  show once, where it was cut, is refused (`PictureTools.gone`), unless the game had gone on to another screen by then
  (`PictureTools.left`): the cut is saved. `look` shows a frame shrunk and says by how much, since
  boxes are in the saved frame's pixels. A rank of a screen or an input the map does not hold is refused with the names
  it holds (`ExploreTools.rank`). **Verdicts are asked for one screen at a time** (2026-12-26, `ExploreLoop.judge`): the
  first time the run stands on a screen with inputs that lack one, those of the parts it
  shares included, one `NO_VERDICT` stop on that screen names them all. An input is named by one stop, and again only
  when that stop's resume left it without a verdict; one added while the screen's stop is parked gets a stop of its own. A
  way refused meanwhile is pressed once its input has a verdict, and a parked stop whose inputs all have one closes at
  the reload. Every
  worker's prompt lists the map's screen names and asks for `read_map` with `screen`, since a whole map's text is cut
  before the worker sees it. A screen the Evaluator flags as wrongly mapped (`MapFlagged`) comes back
  to it as a stop `bad_map-N` holding that screen's frame only. **A STUCK stop on a goal run is the Reader's first**
  (2026-11-24, `JournalView.roleOf`, not `StopRole.of`: a kind alone cannot know the run's goal, so the journal's
  `role` still says user): its prompt gives the goal, the frame's texts and the presses the map holds; it adds a
  press toward the goal by `crop_pictures` with `screen` (an untried input; `edit_map set_input` refuses an input the
  screen lacks), ranks and resumes. Ranks alone add nothing, and a resume with nothing added is refused
  (`NOTHING_ADDED`): a Reader that finds nothing to draw or add hands the stop to the user (`explore` action `ask`),
  with why. Its try is spent until the run presses something: a later stuck there before any press is the
  user's, so a press the run cannot take is never added in a loop. A run with no goal keeps STUCK the user's.
- **The rows of a list** (2026-12-28): the Reader cuts one of rows of one kind (players, items, days), and each of
  rows that may open different screens, at most six a stop. When those go on past the list's edge it notes the list's
  box (`explore` action `note_list`, `ExploreEvent.ListNoted`). Once nothing in view is left to press, the run scrolls
  the list on by half its box (`AreaSurvey.step`) and stops for the Reader (`UNMAPPED_INPUT`, place `<SCREEN>#rows N`)
  where words show that it had not read in that box; digits do not count. `ListRows` holds how far each list was read:
  it ends when a scroll moves nothing, or after 8 scrolls a visit and 24 a run. The drag starts on no line of text and
  on no input of the screen, refused or not; with no such place, or the text unread, nothing is dragged. A list of a
  PC game that the drag did not move is given the wheel at the same point (`Reach.wheels`). A screen come
  back to has its list scrolled again for an input out of view. **The map does not hold the list**: outside the run, a
  walk through a row out of view does not scroll to it, until the list is an area (§ Scrolling areas).
- **A shop's door** (2026-12-28, `PressTag.DOOR`): a button that joins buying to another thing done in a shop, shows
  no price and opens a page is `free` and ranked `door` by the Reader. `Frontier.DENIED` still refuses the buying
  words to every other tag. The run presses a door only when `Door.refusal` finds nothing against it: a name or a text
  that names buying says that joined pair and nothing else (`Frontier.mayBeDoor`: Buy and sell, never Buy now), it is
  on no window over another screen, and the text read on and beside it at that moment shows no digit and no currency
  sign. Text that cannot be read refuses it. When a payment sheet shows after the press, or the game is no longer in
  front, a walk makes no other press (`ExploreLoop.behindDoor`), the run goes back, and the button is the person's for
  good: `PressTag.LEFT`, the run's own tag, which no later rank or try takes back, in later runs either.
- **The text beside a press is read twice** (2026-12-28): from the whole frame, and from the button's own place enlarged
  (`CloseRead`), which finds the labels and prices on coloured buttons that the first misses. `Guards` refuses a free
  press for a currency sign, an amount with cents (`8.99`), a text that is a misread price alone (`SO.99`), or one of
  `GUARD_WORDS`. A sign the enlarged read alone finds counts only with a digit in the same text, as it takes a coin or an
  arrow for a lone `¢`. **Known gap**: a price whose every digit is misread (`$ SHY`), or that neither read finds, is
  pressed when the AI marked its button `free`. `Door` takes any digit or sign of either read as a price.
- **Each worker's session streams** (2026-11-24): `claude` runs with `--output-format stream-json`, each line written
  as it comes to `Journal.workerLog(stopId)` (`explore/<run>/workers/<stopId>.log`), every session of a stop one
  after the other; `WorkerLog.read(path, from)` reads on from an offset as typed lines (start, thinking, said, tool
  call and answer, end), picture data slimmed to its size.
- **Evaluator**: a session started after K presses with no progress, after a safety net of presses, and at the run's
  end. `progress` tells it what the run may press next apart from what it leaves to the user (risky, destructive or
  denied). It records findings (drift, stuck, bad map, SDK fault) and proposes done with a mark; its stuck ends the run.
- **Mechanic** (dev mode): one bounded try per SDK fault in a sandboxed worktree lane, its branch the user's to merge.

`ExploreRegressionTest` replays goal runs recorded under `src/test/resources/explore-goal-runs/<goal>/run.json`
(screens, the text each frame reads, which screens the map tells at the start, the Reader's and the Evaluator's
answers) against the real loop and Coordinator, with fake workers, and pins the faults: a hung Reader, a silent
Coordinator, a restart with edits queued, done without a witness, a destructive press.

## The window (`plugin/map`)

- **`ScreenMap`**: one window per project (and a narrow copy in the overlay editor). Every 1.5 s it reads the map
  on a virtual thread only when `Screens.java` was written since (`ScreensFile`), or after 20 polls anyway, and at
  once after the user's own edit (a read the other overtook draws nothing). One read of a 45-screen map takes about
  a second. It redraws only when a `ScreenCards` value or a picture's file time changed; an empty read is trusted
  on the second in a row. The card a run is on is lit from telemetry.
- **An explore run on the map** (spec `../docs/superpowers/specs/2026-12-27-map-and-explore-one-page-design.md` in the
  umbrella). `RunBar`, the full window's second row, has *What to map* and ▶ Keep exploring (▾ for one pass); while an
  explore run goes, its time, its new screens, how many screens need the user, where it is and ■. Once a second while
  it shows it reads the run's journal off the FX thread and works out `RunStates`, pure: each screen *done*, *in
  progress* (`ScreenGraph.left`, or a verdict missing) or *needs you* (a stop of `JournalView.forUser`), the screens
  added, the last press that arrived, and the unknown screen the run stands on or whose edits are being written.
  `ScreenCanvas.states` draws them: a sign and a bar's colour per card, *new*, the link taken in yellow, and a dashed
  card (`ScreenCanvas.UNMAPPED`, in no `ScreenGraph`) beside the screen it was found from. The ring is telemetry's,
  or the journal's when that is newer. **`ExploreRuns`** starts, stops and reads explore runs for the bar and
  the *Run* tab, and `live` says whether the journal's run is the one going; no run, or the bot's own, gives
  `RunStates.NONE`.
- **The screens the bot's runs met that the map lacks** (2026-12-27) are dashed "?" cards too, each beside the screen it
  was reached from. A run saves such a page as a `PageUnknown`: its masked tree where the source reads one, the screen
  and button it came from, and a 72 pixel wide picture with fields, addresses and digits painted over first
  (`UnknownPages` has the rules, and saves nothing around a typed secret). `UnknownReads` reads the last runs' folders
  with the map's poll, and `UnknownScreen.at`, pure, makes one card of the pages that look alike: by where their words
  stand, else by the picture, else by the tree. A card goes once a screen whose shot is newer looks like it or is opened
  by its button. *＋ Map this screen* presses the button that led there only when its verdict is `Verdict.Free`, as ▶ Try
  does; any other is left to the user, who then freezes the game. *Ignore* copies the page to `unknown-ignored/` in the
  plugin's state folder.
- **The rail** (`ScreensRail`, 2026-11-09, spec `../docs/superpowers/specs/2026-11-09-screens-rail-design.md` in the
  umbrella) is the window's left edge: 🗺 Map and 🧩 Elements, one view in the centre at a time. Each view is
  built on its first press and kept (`ScreenMap.showView`); a press on the view shown keeps it. Elements was a toolbar
  window before. The toolbar keeps the game button and 🗺 Screens (beside 📱 Emulators, 👤 Accounts, ⌖ Point bot at… and ✂
  Cut picture).
- **Beside the map** (`SidePanel`, 2026-12-27) stand three tabs, *Screen* (`ScreenPanel`), *Run* (`RunPanel`) and
  *Goals* (`GoalsPanel`), one in the scene at a time. A run that starts, or that the window finds going, opens *Run*
  once, ▤ Panel turned on for it without changing what the user chose; a new pick, a click on a card, on a link or on
  what a gate names opens *Screen*.
- **An explore run is started** from `RunBar` through `ExploreRuns`. Both explore runs are `SdkRuns` entries off the
  toolbar (`RunEntry.offBar`): ▶ Keep exploring starts the long one, its ▾ the single pass; ■ is the host's stop.
  ***What to map*** (`ExploreAim`): filled, the run starts with that `goal`
  (`services.runs().start(entry, arguments)`, which the core checks against the entry's `takes`), so it has its crew;
  empty, with no goal. `ExploreBudget.toward(kept)` turns the goal into the Discover arguments the crew and a restart
  read, a pending Discover's website and browser kept, its goal screen only for the same goal. The text is kept per bot
  in `explore-goal.txt` in the SDK's state folder (`StudioServices.stateDir()`), cleared with the field. An empty field
  while a held fault's memory is pending still resumes that run's goal.
- **`RunPanel`** reads once a second, only while its tab shows in a window that shows, on a virtual thread: the run's
  `Journal` as a `JournalView`, parsed again only when `events.jsonl`'s or `queue.json`'s size or time changed. A run is
  live only while the journal has no Ended line **and** the host runs it: a run killed from Studio reads *ended*, its
  time counted to its last event, and pins nothing. Top down: the game (`ExploreRunTab.game`), its frame now
  (`ScreenDesk.here`) or the live run watched, a chip per run (`RunChips`), fitted whole by width and height
  (`FramePane`), its areas boxed (`FrameBoxes`), its screen's name and the facts it reads
  (`pluginValues().runParameters()`); then **`RunNow`**, pure: who works, on what, for how long, and why when the
  journal says (how the press was chosen, or the press that led to the stop), or how the last run ended; what the run maps and
  the way it came; a chip per agent (`AgentCards`), a dot while it works, whose click opens *Crew* on it. Four tabs:
  - **Events** (`ExploreRunTab.events`): the feed newest first, with the open stop and Claude's last tool call pinned
    above it while the run is live.
  - **Crew** (`ExploreCrewTab`): the agent picked by its chip, its sessions read off its workers' logs (`CrewSessions`,
    the stops `JournalView.leased(role)` names), only while the tab shows, the newest followed and the others in a
    picker, each keeping its newest 2,000 lines. The Explorer and the Coordinator are the run's own code, with no log.
  - **For you (n)** (`ExploreYoursTab`): the stops waiting on the user, with Resume and Ignore. An
    answer that could not be written is said in its row.
  - **Summary**: how the run ended or that it goes on, the findings left open with their evidence, the goal's
    witness and the Mechanic's branches (`ExploreLines.summaryLines`).
- **Reads on the FX thread** go through `ScreenMapRead.orEmpty` (`plugin/pictures`): one read per FX event, shared
  by every card and editor drawn in it, dropped after it; a write calls `forget()`. A picture opens on its own cut
  (`TemplateUses.cut`), never on every picture constant's. A read after a step is skipped while the files beside
  `Screens.java` hash the same (`ScreenMapRead.stamp`, 2026-10-22): an edit to a body, or an undo back to the
  text last read, reads nothing; the hash takes milliseconds, a read of fifty screens up to a second.
- **The chain's layout** is the host's: a `setup()` chain that fits 120 columns stays on one line, a longer one is
  one call per line (Studio's `SourceFormatter.formatValue`, 2026-10-22), laid out only where a write changed it.
- **Search** (*Find a screen…*, `GraphCanvas.searchField`): each card's terms are `ScreenCards.terms` — its name,
  constant, `input <field>`, `picture <id>` and `notes …`; a term's label is shown, never searched. At most 12 hits
  are listed under the field, inside the map (a popup window would take the field's keys): names that begin with
  the query, then names that hold it, then other terms, each row the screen's marker, name and what matched.
  ↑ ↓ Enter or a click picks one: the map zooms to it at readable size (`zoomTo`, eased over 250 ms) and selects it;
  Esc clears the field and fits the map. Every hit is also lit on the map.
- **`ScreenCards`** decides, apart from JavaFX, each card (state, progress, `pills`), each link (`label()` names
  the default way back), and each input's row. **`ScreenCanvas`** draws them in **groups** (the
  user's pick of 2026-12-27, spec `../docs/superpowers/specs/2026-12-27-map-links-audit.md` in the umbrella): a small
  card per screen, 74 × 104, its shot cropped, a bar in its state's colour and its name on two lines; the pills and
  what was tried are in its tooltip and the panel.
  - **`MainWays`** picks one way into each screen, breadth first from the start screen: entrances, then the other ways
    on, a group's button among them, then ways back. A line is drawn for it inside a group, and one arrow between two
    groups for all of theirs, with a number when it opens several screens. The bar counts the links not drawn.
  - **`ScreenClusters`** makes the groups: Louvain modularity over the ways taken undirected, weighted by how many
    join a pair, in the map's order. While the map grows the groups are kept: a new screen joins, at its end, the group
    of the screen that opens it, a screen nothing opens the group *No way in*, and no screen changes group. **Tidy**, or
    the window opened again, works them out afresh.
  - **`GroupLayout`** is the layout, pure arithmetic: in a group each screen has what it opens at its right, in rows
    whose lines never cross; the boxes are packed under a skyline, in the order a seeded swap search finds best for
    the window (some 60 ms for 80 screens, once). A width is kept until another shows the map 1.15 times bigger.
    A name is never under 11 px at **Fit**: a map too big for that is as wide as the window and scrolls down.
  - **A pick** (`GraphCanvas.setOnSelection`, read by `ScreenMap.emphasise`) brings out a part of the map and dims the
    rest, without laying it out again (`GraphCanvas.setOver`, `setLinksFaint`). One screen: **`Neighbours`**, each
    other screen once however many buttons join the two, its ways out blue and its ways in orange, with the button's
    picture on the card. Two (Shift-click): **`WayBetween`**, `ScreenGraph.pathTo` through no button that failed, its
    steps numbered. Neither counts a way back with nothing to press (`Neighbours.leadsNowhere`), as
    `ScreenGraph.traps` does not. `ScreenCanvas.way` and `light` bring out any path or set of screens.
  - At rest a card says how many of its inputs were never pressed (*3?*) and *no way back* (`ScreenGraph.traps`), and a
    line whose button failed is red, its reason in its right-click menu.

  A card placed by hand keeps its `at`, and only its own links are routed again (the toolkit's `Placement.pinned`).
  It caches at most 400 images and places input boxes on any frame shape (`boxOn`, letterboxed). A card's shot loads in
  the background, sized by the file's header (`ScreenShots.size`); the panel's shot loads at once, since its boxes
  need its shape.
- **`ScreenPanel`** is the picked screen, drawn by `ScreenView` (2026-12-27): its picture, then each of its buttons
  once, under the part of the screen it is in, then what is rarer, folded: *Opened from*, *How the bot knows this
  screen* (its markers, on the picture while it is open), looks, way back, notes. `ScreenParts` says the parts, read
  off the map and never stored: a shared bar (a group), a scrolling area, and the rest; a part's frame is dashed when it
  is only drawn around its buttons. `ButtonList` says each button's line. A button picked, by its box or by its line,
  shows `ButtonSettings` in the list's place: what it opens (`ScreenEdits.changeWay` moves its way in one ↶ step),
  whether it may be pressed, ▶ Try it (greyed, with its reason, on one marked never pressed), *Cut its picture again*,
  Remove, and *More settings*. Around it stand 🧭 Go here, *＋ Add a button*, ✂ Cut marker (for two picked, the way between them, ⇄ Other way round and 🧭 Go there
  now), and the hand
  edits of `ScreenHands`, all off while a try or a walk runs. Its boxes are where `MapAudit` (assist) finds each
  picture on the shot, made on a virtual thread and kept by file times and places; `read_map` lists the same audit:
  a shot without its marker, a picture off its place or not on the shot. **`ScreenDesk`** runs Try and Go here by the
  assistant's own code, so the window and the assistant cannot record an input two ways.
  Notes typed and not saved are kept for each screen (`NotesEdit`), and the box says when the map's changed under them.
- **Gestures** are `GraphCanvas`'s (the toolkit): the wheel zooms about the pointer, a right drag pans, a left
  drag moves a card or the selected ones (Ctrl/Shift+click, a box drag). A move is written as each moved card's
  `at(new Point(x, y))` in `Screens.java` (`ScreenEdits.move`), so the map looks the same on the next open and on
  another computer; the first move pins every card shown, so the others stay put. **Tidy** (`ScreenEdits.tidy`)
  drops every `at` and groups the map afresh.
- **Undo** is Studio's own, through the contract's `StudioServices.history()`: each hand edit, move and Tidy is one
  `History.batch` step beside the user's code edits. ↶/↷ and Ctrl+Z/Ctrl+Y (`plugin/HistoryKeys`) walk that history, and the assistant's MCP `undo`/`redo` walk it too. Nothing in the window
  keeps an undo of its own. A button cut and its picture are one step (`PictureTools`, `ScreenBook.step`). The history
  holds the bot's Java, not its images: `PictureSwaps` puts back the image of a picture cut again from the window when
  ↶ or ↷ moves its cut, while the window lives and as long as nothing else wrote the file. A picture cut again at the
  same place changes no Java, so there is no step to take back, and the answer says so.
- **`PictureView`** is one window beside the map: an input's picture at whole-pixel zoom, never blurred, with
  "← <screen>" back to its screen.
- **`MapGuide`** is the toolbar's **?** legend, and holds the tooltips it repeats.
- Around it: the `Navigate` screen picker and the `Pick`/`Order` editors (`plugin/editors/ScreenEditors`), the
  input picker (`InputPicker`: a screen, then its fields of the slot's type on its shot), the `Screens.java` tab
  (`ScreenConstantView`: one line per screen — marker, name, how far Discovery got, a button to the map — whose ▸
  builds its full card on first open, kept open for the session), Manage Pictures' groups by screen (`plugin/pictures/ScreenGroups`).

## By hand (the user's calls of 2026-10-18)

🗺 maps a game without the assistant. Every hand edit is the `ScreenEdits` or `PictureTools` call the tools make, so
the window and the assistant write `Screens.java` one way. **`HandParityTest`** lists each `MapEdits.Edit` and each
map tool against the hand path that covers it, and fails on one with none.

- **The bar** (2026-11-09, spec `../docs/superpowers/specs/2026-11-09-screens-rail-design.md` in the umbrella):
  Find a screen, ▶▶ Next untried, − Fit +, ▤ Panel, ⋯ and the count. Every button keeps its width; only
  the count gives way (`ScreenMapBarTest`, at the window's least width). ⋯ holds Tidy,
  ⛶ Full screen (F11), ↶ Undo and ↷ Redo, each saying what it takes back, and *Missed frames ▸* when the latest run
  saved one. The text outline and the PNG export are gone. The window hides the panel (▤), remembered per computer.
- **The middle is always the map; a screen, the game played and a frozen frame are in the panel's *Screen* tab**
  (`ScreenPanel`; 2026-12-27, the user's call). Its bar has ‹ Back, ▶ Play, ❄ Freeze and ▶ Launch whatever it shows,
  and what the last action answered stays under it (`AnswerLine`). ‹ Back goes through the screens looked at
  (`LookedAt`), forgotten once the window closes. A screen renamed stays the one shown (`Renamed`, told by two reads of
  the map: one screen gone and one come with the same fields). Each of its pictures is drawn by
  `ScreenCanvas.shotWithParts`: a box in the colour of the part of the screen it is in (`ScreenParts`), a marker a
  white and black double line (`-bm-shot-marker`, fixed whatever the theme). A click on a box picks it (by `PartKey`:
  `Own` a screen's field, `OfGroup` a group's part) and shows its settings; the screen it opens is a link there. A
  group's part stays picked on every screen showing it. A spot is boxed where it is pressed; a readout is only in
  the wide view, filled violet, named with its kind under *Read from this screen* and not clickable (`ScreenReadings`);
  only the bot's Java or the assistant changes one.
- **The game in the panel** (`GameView`): while the game is played or a frame is frozen, it stands in place of the
  screen and the panel is wide by itself (`ScreenPanel.isWide`), then as it was. *Smaller* and Esc put a frame aside
  (`GameView.aside`); Esc on a cut begun or picked is the cut's own first, and does nothing while the game is played.
  Another tab of the panel stops playing and leaves a frame as it is.
- **A click and a double-click on the map**: a card clicked shows its
  screen in the panel, the map still in view, and a double-click or *Enlarge* gives it most of the window
  (`WideScreen`, 2026-12-27), so folding is in the
  card's right-click menu (`ScreenCanvas.fold`; the overlay's pane keeps the double-click). **The wide view** names each
  button around the picture, placed by `NamesAround`, which knows no JavaFX: at both sides of a tall picture, under a
  wide one, along a website's page. Lines tie a name to its button; numbers do where there is no room for lines. A
  button picked shows its settings in the names' place and the picture stays. While the picture is still searched
  (seconds, on a long page), buttons without a place are said to be looked for, not missing. `ScreenPanel` shows it in place of the
  narrow `ScreenView`. `ScreenPanel` is also
  the inspector: the picked input's *More settings* (`InputInspector`, keyed by `PartKey`; a group's part shows what it does,
  how it is pressed and its looks, each change written to the group by `PartEdits.set`, for every screen showing it,
  one ↶ step; a group written by hand is read-only; typing, drag, copies, place and ▶ Try are a screen's own
  inputs' only), else the screen. Each folded part of it, and each part of the input inspector, is a `PanelParts` pane: folded by its
  title, its caption (`MapGuide.Part`) always under it, open at first when the input's kind needs it
  (`Part.opensFor`) and then as this computer last left it. ＋ Hotkey and ＋ Scrolling area are in ⋯ Screen.
  **▶▶ Next untried** picks `ScreenGraph.nextToExplore`'s first untried input, its settings in the panel. A ▶ Try that adds a
  screen owing its marker picks it, shows it big, asks its name and starts its marker cut (`ScreenPanel.cutOpened`, once
  the map is read again after the try) on the shot the try took, a frame frozen before dropped; a frame holding cuts or
  unsaved ticked rows stays, and the panel says so (`LiveBoard.cutOpened`).
  **Leads to…** records a way into a screen already mapped (`ScreenEdits.addWay`, `MapEdits.AddWay` for the tools).
- **What an action answered** is said under the panel in the user's words (`PlainAnswer`): what changed on the
  map between the read before and the one after, else the answer's first sentences. A refusal says why first. The
  answer itself is the assistant's and stays as it is, under *Details*.
- **An empty map asks *Which game?*** (`GamePick`, in `plugin/source`) in the panel, opened once for it: a tile for each open
  window, emulator and phone (`OpenGame`, which `SourcePicker`'s tiles are made from too), listed each time it comes on
  screen. A click writes the capture source, then plays. It starts no adb server and no emulator, so a phone on a cable
  may be missing until *My game is not here…* opens the whole chooser.
- **▶ Play** (`PlayBoard`) maps a game by playing it in the panel: a click on the live picture is sent to the game, and
  what it opens is put on the map.
  - The panel is wide while playing, and the picture keeps its size whatever is said, so a button never moves under
    the pointer. The picture's source is found once, at the start (`ScreenDesk.feed`): finding it on each look asked the
    FX thread, 46 ms a picture against 5.
  - One daemon thread, `play-board`, reads the game, sends the presses and waits for each to settle
    (`internal/vision/FrameChange`); the board and the map are the FX thread's. The game is behind `PlayGame`, which a
    test fakes.
  - A press is a `PressRecord`: the frames before and after, what of the map each showed (`Shown`: the page and the
    windows over it), the button's box (`PressBox`: a button's edges around the
    click, by `ButtonBox` of botmaker-shared, else the word under it) and the title read (`FrameTitle`), which is both the
    name offered and the marker. What is unsure is asked beside the picture (`PlayQuestions`): the screen's name, the
    button's, a box or a marker to draw, or whether a changed picture is a new screen at all.
  - A new screen asks "Did it open over Market?", ticked when Market is still recognised after the press. Kept ticked, it
    is an overlay: opened by the button, or with no way in when no button was pressed. A change of at least 30% with no
    press is asked about while the page is still recognised, once: not again as it goes away.
  - A window's way back is the button that shows what it lay on, wherever the map opens it from. A second button that
    closes it is noted as leaving it, never as a way into one page.
  - The next press accepts an open question when nothing is missing from it; a missing name holds the press. Each
    answer kept is one step of the history (`assist/PlayKeeps.keep`), so Undo takes it back and asks it again. An undo
    leaves the pictures' files, which a redo needs: `PlayKeeps` cuts the next keep's picture in place of one it left.
  - What the user does on the picture is a `PlayAct`, told apart once the mouse button is let go: a click; a hold, from
    500 ms on, sent and written as long as it was held; a drag, past 8 pixels; the wheel, its notches gathered into one
    scroll; the Back key; what is typed. Nothing is written of a drag, the wheel or a key typed. A hold on a button the
    map clicks, or the other way round, is sent and not written.
  - A click and a key go to the game's window itself. A hold, a drag and the wheel go to a point of the screen, so
    `Hands.InWindow` first asks whether they would land on the game (`NativeController.landing`, Linux only so far) and
    refuses them otherwise. A native Wayland window over the game is not seen by that check.
  - A key sent to a window without the focus is dropped by some toolkits (Java's, Tk), and the bot's keys go the same
    way, so playing never takes the focus for one: a Back key that changed nothing says so.
  - On a screen scrolled since playing began, the map's buttons are looked for by their pictures before they are drawn
    or a press is taken as one of them (`PlayGame.placed`).
  - The board says "Waiting for the game…" until a press settles, 10 s at most. After 2 s in which a button only lit up, a
    second press ends the first, which then opens nothing, and is a press of its own.
    A new screen whose marker also shows on another screen is refused, and its marker is then drawn by hand.
  - The first screen seen is written as the start screen. A button that leads to it later takes that mark off, for
    nothing leads back to a loading screen; it stays the map's first.
  - Written: a new screen, its marker, the button that opened it, a second way into a known screen, a way back, and
    "opens nothing" once the game has answered some press. A close button with no words is named `<screen>_back`. Not
    written: a change no press made, a press on a screen the map lacks, two presses before the game settled, and a
    group's button, which is every screen's of the group.
  - A window is clicked without the user's pointer (`Hands.InWindow`). After three presses that change nothing, playing
    offers the user's own pointer. A phone, an emulator or a whole desktop is refused with the reason.
  - *Save a picture before and after each press* (`PlayShots`, off each time the window opens) writes, for each press
    noted alone, `<time>-before.png`, `<time>-after.png`, then `<time>-press.json`: the bot, when the press settled,
    what it was, its point in the picture's pixels, and what of the map each picture showed at that moment: what was on
    top (`before`, `after`, null for none), the page (`pageBefore`, `pageAfter`) and the windows over it, the lowest
    first (`windowsBefore`, `windowsAfter`).
    They go to `plugins/<group>/<artifact>/play-pictures` of BotMaker's data folder, one folder for every bot, never
    in a project. Not saved: a drag, the wheel, two presses before the game settled, a press on a screen the map
    lacks, anything while *Type into the game* is on, a screen typed on since the window opened, or a window over it, one
    with a text field, and one whose name or title reads like a sign-in page in English. No other sign-in page is told apart, which
    the option says. A picture that cannot be written is said and switches the option off. No run reads them.
  - A run of the bot, ❄ Freeze, a busy panel, a closed window or a covered one ends or pauses playing, and says so.
- **❄ Freeze** (`LiveBoard`): one lossless frame of the game, grabbed off the FX thread through `ScreenDesk.look`
  when pressed (`LiveBoard.grabOne`), where the project's capture reads now; ❄ Again grabs another. The line
  names the screen the frame shows (`which_screen`'s matcher); retake a screen's shot, or a new screen under the one
  it shows. A frame of no screen of the map offers New screen… first (its parent, or "none: the game
  opens on it", a start screen); once written, the frame is that screen's and cutting starts on its marker.
  **A new screen is named on the line** (`LiveBoard.Naming`): one a try opened, called as the button that opened it
  unless its name was typed for the try, and the map's first. The title read off the frame is offered (`FrameTitle`:
  the tallest line of its top that reads as a name), never put over what the user typed; the name given, by
  `ScreenEdits.rename` or `newStartScreen`, the marker's cut starts.
  **A frame is of one screen**: the read picks the screen it shows (`frozenOn`), and another screen picked
  (`LiveBoard.picked`) puts the frame away. One that holds cuts, a shape begun, ticked rows or a watch is kept aside
  instead: nothing is asked, the panel says it is kept with *Go back to it*, and picking its screen shows it again. ✂ on
  another screen and a new ❄ Freeze or ▶ Play are then refused, naming what is kept. A frame of no screen, with a screen picked that owes its marker, offers that
  marker's cut first. A target with no tree (`Frozen.treeless`) shows no list beside the frame.
  Missed frames (`missed_frames`, from the bar's ⋯) open frozen, refused while cutting as ❄ Again is. A
  read of the game that fails is said and leaves the board free (`Async.load`); what the board reads goes through
  `BoardReads`, which a test replaces. ▶ Launch starts the game when it is not up.
- **Cuts on the frozen frame** (`CutLayer`, `CutForm`, `assist/BoardCuts`): a box, an oval or a polygon drawn on the
  board, ▨ the part a run skips, then each cut said what it is — a marker (set, add or absent), a button, the way
  back, a look of a button or of the screen, a scrolling area's button, a picture to measure an area from, words or digits read
  beside a picture (`save_digits` for the glyphs) or a new image for a picture — with crop_pictures' tags, sometimes, overlay and "only while". The kinds are offered by
  what a cut is for (`CutForm.Intent`: tells the screen, acts, reads or fixes), and each cut's name is suggested
  (`CutNames`): the words OCR reads on it, else `<screen>_<kind>_<n>`, taken by no picture or other cut, and
  replaced while the field still holds it. The pixels are the frame's,
  never grabbed again. **The game may be off**: with no frame of the screen frozen, *＋ Add a button*, ✂ Cut marker and
  *Cut its picture again* (`LiveBoard.cutAgain`, the form opened on *a new image for a picture*) draw on its kept
  picture, which is lossless and as large as the frame. A website's kept picture taller than the bot's screen is its
  whole page, where a place is none on the screen: it is refused, and ❄ Freeze is asked for. ▾ keeps the cut over the game window (`CaptureTemplates`) as a fallback. An object cut
  (the magic wand) is not on the board: crop_pictures has no shape for it.
  - A free shape closes on a click on its first corner, ✓ Close shape, a double-click or Enter; a drawn cut is
    picked by a click, moved by a drag, resized by its corners (a box or an oval) and taken off with Delete.
  - **Nothing fails silently**: `BoardCuts.save` returns what it said and the places it refused; each refusal shows
    on the panel's answer line (`AnswerLine.say`), a refused cut stays drawn, and the form or New screen reopens with the
    reason.
  - Every cut of one save marked a new scrolling area makes one area, in order (`BoardCuts.joined`); *Buttons → one
    scrolling area* marks them all.
- **The input inspector** (`InputInspector`), by the input's class:
  - **a button or a hotkey**: its result, information only, comes and goes, never, locked; a button's looks and
    whether they cycle, repeated and each way's copy (`ScreenEdits.setWayPick`); a hotkey's key. ▶ Try runs
    try_input's code (`ScreenDesk.Trying`): which copy, the name of the screen it opens, settle time, stay.
  - **an area**: its scroll until it is surveyed (`ScreenEdits.setAreaScroll`: the wheel and its notches, a drag, or
    none), and ▶ Scroll and measure, try_input's measure over a member in view. A dragged area is kept but not
    measured: try_input measures the wheel only.
  - A button's Scrolling area… puts it in one of the screen's, or in a new one; Out
    of the area takes it out. The panel's ＋ Scrolling area… (`askNewArea`) makes one from a checklist of the screen's
    buttons in none, the ways it moves and its scroll (`ScrollPick`, shared with Set scroll).
- **A screen's ⋯** also has Overlay (shows over another screen), Start screen, and The next screen shows within…; Opened from
  has ＋ After a screen, on its own…. edit_map does the same by `set_kind` (`as` screen, start, overlay) and an
  `add_way` with no input, given `seconds`.
