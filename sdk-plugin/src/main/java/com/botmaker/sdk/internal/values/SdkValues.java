// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.values;

import com.botmaker.plugin.api.ValueHolder;
import com.botmaker.plugin.api.managed.ManagedValues;
import com.botmaker.plugin.api.source.ManagedClasses;
import com.botmaker.plugin.api.source.ManagedMethod;
import com.botmaker.plugin.api.source.ManagedOpenSet;
import com.botmaker.plugin.api.source.ManagedParam;
import com.botmaker.plugin.api.source.ParamScope;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.bot.GameVm;
import com.botmaker.sdk.api.bot.LaunchChoice;
import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.bot.Run;
import com.botmaker.sdk.api.values.SdkValue;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.plan.SetupGoal;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.ScreenField;
import com.botmaker.sdk.api.screens.Shades;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.PictureTag;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.InstalledRun;
import com.botmaker.sdk.internal.capture.AmbientSource;
import com.botmaker.sdk.internal.capture.AutoCapture;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.screens.ShadeFit;
import com.botmaker.sdk.internal.emulator.BotReference;
import com.botmaker.sdk.internal.emulator.DeviceLook;
import com.botmaker.sdk.internal.emulator.GameVersions;
import com.botmaker.sdk.internal.vision.BotScreen;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;
import com.botmaker.shared.platform.Os;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

/**
 * The SDK's managed values, each declared once, and what a run does with each one.
 *
 * <p>One declaration per {@link SdkValue.Id} constant, which a bot writes as {@code @SdkValue(…)}: the
 * plugin names this class ({@code .values(SdkValues.class)}), so each value {@link #values()} lists is one of
 * its {@code managedValues()}, in list order; its windows open each one through a toolkit
 * {@code ManagedHandle}, and {@link #claim()} hands each to the runtime typed. {@code PLANS} and {@code GOALS} are
 * what the bot wants, {@code RUN} the game's notes, {@code SETUP_PLAN} what sets the game up on its reference device, {@code SCREEN} the size its pictures were cut at, and {@code PICTURES}, {@code TAGS},
 * {@code DIGITS}, {@code TEXTS}, {@code ELEMENTS}, {@code STATES} and {@code SCREEN_MAP} the classes of
 * constants the bot grows, and {@code SHAPES} its records of the user's own data. {@code PLAN} is the
 * run's parameter, methods of the SDK's group {@code params/com_github_botmakerdev_botmaker_sdk/sdk_plugin/Running.java}, and
 * {@code LAUNCH_TARGET} and {@code CAPTURE} (where pixels are read from) the game's, in {@code Game.java} beside it
 * (2026-11-05: a group per holder, which is its category); {@code Bot.run} reads them by their marks and nothing
 * claims them. {@code LAUNCH_TARGETS} and {@code VM} are the author's game data in
 * {@code Sdk.java}. How the bot clicks, looks and recovers ({@code FOUND_DELAY} to {@code RESTARTS_WITHIN}) are the
 * author's own methods of {@code Sdk.java} (2026-12-03, the user's call); where its game runs ({@code GAME_RUNS_IN} to
 * {@code INPUT_BACKEND}) is one parameter each in {@code Settings.java} (2026-11-09: they were one {@code BotSettings}
 * method). {@link SettingParams} reads both into {@code BotSettings.current()}.
 *
 * <p><b>It is {@code internal} because a bot never names it</b>, and the plugin half may. It names contract,
 * {@code api} and shared types only — no toolkit — so it is safe in a bot. {@link com.botmaker.sdk.api.bot.Bot#run} calls
 * {@link #claim()} before installing, which is the only ordering anyone has to get right.
 */
public final class SdkValues implements ValueHolder {

    /**
     * The plans — {@code static final Plan DAILY = Plan.of(…)}, each tiers of the goals of {@code Goals.java}. A
     * reference to one, as the {@code plan} parameter holds, reads as its name.
     */
    public static final ManagedOpenSet.OfConstants<Plan> PLANS = ManagedValue.openSet(SdkValue.Id.PLANS)
            .of(Plan.class)
            .referredToAs(BotConstants::plan)
            .in(SdkValue.Holder.PLANS)
            .because("These are the bot's plans: what matters most, as tiers of the goals in Goals.java. Pick one"
                    + " in the Runner to run it.");

    /**
     * The goals — {@code static final Goal ENOUGH_GOLD = Goal.of(…)}, each what is wanted, named by the actions that
     * serve it and the plans that order it. A reference to one, inside an action's {@code .serves(…)} or a tier, reads
     * as its name.
     */
    public static final ManagedOpenSet.OfConstants<Goal> GOALS = ManagedValue.openSet(SdkValue.Id.GOALS)
            .of(Goal.class)
            .referredToAs(BotConstants::goal)
            .in(SdkValue.Holder.GOALS)
            .because("These are the bot's goals: what is wanted, served by the actions of Screens.java and ordered"
                    + " by the plans of Plans.java. See them in 🗺 Screens, on the Goals tab beside the map.");

    /** The game's notes — {@code Run.of().notes(…)}. */
    public static final ManagedMethod<Run> RUN = ManagedValue.method(SdkValue.Id.RUN)
            .in(SdkValue.Holder.SDK)
            .holds(Run.class, Run.NONE)
            .because("This holds what automating the game taught that holds across its screens. Change it in"
                    + " Sdk.java's run().");

    /**
     * The picture constants — {@code static final ImageTemplate COLLECT = new ImageTemplate(…)}. 🖼 Manage
     * Pictures renames the file, the constant and every use of it together; the canvas can only rename the one
     * it is looking at, which would leave the bot calling a name that is gone.
     */
    public static final ManagedOpenSet.OfConstants<ImageTemplate> PICTURES = ManagedValue.openSet(SdkValue.Id.PICTURES)
            .of(ImageTemplate.class)
            .in(SdkValue.Holder.PICTURES)
            .because("Picture constants are managed in 🗺 Screens ▸ 🧩 Elements, which renames the picture and every"
                    + " use of it together.");

    /**
     * The pictures' own tags — {@code static final PictureTag UI = PictureTag.named("UI")}, which a picture names
     * in {@code .tags(List.of(Tags.UI))} (2026-10-14). A tag inside a picture is a reference to the constant, read by
     * name ({@link BotConstants#tag}), so two tags of one name in two spellings stay one constant.
     */
    public static final ManagedOpenSet.OfConstants<PictureTag> TAGS = ManagedValue.openSet(SdkValue.Id.TAGS)
            .of(PictureTag.class)
            .referredToAs(BotConstants::tag)
            .in(SdkValue.Holder.TAGS)
            .because("Tags.java holds the groups 🗺 Screens ▸ 🧩 Elements files pictures under. Add, rename or delete one"
                    + " there, which changes every picture it holds together.");

    /**
     * The game fonts' digits — {@code static final DigitSet GOLD = new DigitSet("digits/gold")},
     * a folder of {@code 0.png} to {@code 9.png} that {@code Text.readDigits} reads a number with. The assistant's
     * {@code save_digits} cuts the digits of a number on screen into it and adds the constant.
     */
    public static final ManagedOpenSet.OfConstants<DigitSet> DIGITS = ManagedValue.openSet(SdkValue.Id.DIGITS)
            .of(DigitSet.class)
            .in(SdkValue.Holder.DIGITS)
            .because("Digits.java holds the game fonts' digit pictures. Ask Claude to save_digits on a number the"
                    + " game shows to add or fix one.");

    /**
     * The bot's texts — {@code static final Words GUILD = Words.of("Dragons")}, which a text field of the map types
     * ({@code Button.types(Texts.GUILD)}). A field's text set in 🗺 Screens, or by the assistant's set_input, adds
     * one (2026-10-22).
     */
    public static final ManagedOpenSet.OfConstants<Words> TEXTS = ManagedValue.openSet(SdkValue.Id.TEXTS)
            .of(Words.class)
            .in(SdkValue.Holder.TEXTS)
            .because("Texts.java holds the texts the bot types. Set a text field's text in 🗺 Screens to add one.");

    /**
     * An app's inputs found in the screen's tree — {@code static final Element BATTERY =
     * Element.byId("title").text(Texts.BATTERY)}, which a button of the map presses on an emulator's app. Picking one
     * on a frozen frame in 🗺 Screens adds one (2026-10-31).
     */
    public static final ManagedOpenSet.OfConstants<Element> ELEMENTS = ManagedValue.openSet(SdkValue.Id.ELEMENTS)
            .of(Element.class)
            .in(SdkValue.Holder.ELEMENTS)
            .because("Elements.java holds the app inputs the bot finds in the screen's tree. Pick one on a frozen"
                    + " frame in 🗺 Screens to add one.");

    /**
     * The shapes of the user's own data — {@code public record RecentApp(String name, String lastOpened) {}} — that
     * a shaped readout reads each row of a list into ({@code ShapeField.of(Shapes.RecentApp::name, …)}, 2026-11-27).
     * A host declares one through {@code PluginValues.addRecord}; nothing renames or removes one through the contract.
     */
    public static final ManagedOpenSet.OfRecords SHAPES = ManagedValue.openSet(SdkValue.Id.SHAPES)
            .ofRecords()
            .in(SdkValue.Holder.SHAPES)
            .because("Shapes.java holds the shapes of the user's own data the app shows: a list's rows are read"
                    + " into them, never written into the map.");

    /**
     * What the bot's buttons' looks mean beyond the SDK's normal, selected and disabled —
     * {@code final class States { enum Blocks implements ButtonState { MAXED } enum Presses implements ButtonState
     * { BADGE } }} (2026-11-02, the user's call). The enum a constant is in says whether a button showing it is
     * pressed. Naming a new state on a look in 🗺 Screens, or to the assistant, adds it.
     */
    public static final ManagedOpenSet.EnumGroups<ButtonState> STATES = ManagedValue.openSet(SdkValue.Id.STATES)
            .ofEnumGroups(ButtonState.class, BotConstants::state)
            .groupedAs(BotConstants.StateGroup.class, BotConstants::stateGroup)
            .in(SdkValue.Holder.STATES)
            .because("States.java holds what the bot's buttons' looks mean: Blocks is never pressed, Presses is."
                    + " Name a new state on a look in 🗺 Screens to add one.");

    /**
     * How the game shows a button changed by colour, a glow, a size or a place — {@code Shades.of(new
     * Shade(Shade.Kind.DIM, …, State.DISABLED, Shade.Geometry.NONE))}: learned on one button seen both ways and
     * applied to all, never chosen (2026-11-02). None written: no button is seen in a shade.
     */
    public static final ManagedMethod<Shades> SHADES = ManagedValue.method(SdkValue.Id.SHADES)
            .in(SdkValue.Holder.SDK)
            .holds(Shades.class, Shades.none())
            .because("These are how the game shows a button dimmed, greyed or tinted, each learned from one button"
                    + " seen both ways. Discovery and the assistant write them; a run applies them to every button.");

    /**
     * The game's screens — {@code static final class Campaign extends Screen} with its constant {@code CAMPAIGN}: its
     * inputs and readouts are its fields ({@code public final Button claim = Button.of(…)}), the rest its {@link
     * Screen#setup}. A
     * screen and an input are named by their constant and field, read by name like a plan ({@link
     * BotConstants#screen}, {@link BotConstants#input}), so one equal to another, or not filled in yet, is still its
     * own.
     */
    public static final ManagedClasses<Screen> SCREEN_MAP = ManagedValue.openSet(SdkValue.Id.SCREEN_MAP)
            .ofClasses(Screen.class)
            .fields(ScreenField.class, BotConstants::input)
            .setup(Screen::setup)
            .referredToAs(BotConstants::screen)
            .in(SdkValue.Holder.SCREENS)
            .because("Screens.java is the game's map, as Discovery found it. Fill it in with ▶ Try in 🗺 Screens, or"
                    + " ask Claude to try_input on the game.");

    /**
     * What many screens show alike — {@code static final class NavBar extends Group} with its constant
     * {@code NAV_BAR}: its parts are its fields, the rest its {@link Group#setup}. A screen shows it by
     * {@code .has(List.of(Groups.NAV_BAR))} and holds its parts as {@code NAV_BAR.home}. A set of its own, beside
     * {@link #SCREEN_MAP}, so a group is never read as a screen (2026-12-07, the user's call).
     */
    public static final ManagedClasses<Group> GROUPS = ManagedValue.openSet(SdkValue.Id.GROUPS)
            .ofClasses(Group.class)
            .fields(ScreenField.class, BotConstants::input)
            .setup(Group::setup)
            .referredToAs(BotConstants::group)
            .in(SdkValue.Holder.GROUPS)
            .because("Groups.java holds what many screens show alike — a nav bar, a popup's frame, a confirm"
                    + " dialog — cut once and shown by each screen whose setup has it.");

    /**
     * The bot's screen size — {@code new Size(1280, 720)}: the frame its pictures were cut from, which a picture
     * names apart only when it was cut from another ({@code .in(Size)}). Written by the first picture cut while it
     * is {@code 0×0}, which is no size: pictures are matched as they are, and a private display is made at the
     * session default.
     */
    public static final ManagedMethod<Size> SCREEN = ManagedValue.method(SdkValue.Id.SCREEN)
            .in(SdkValue.Holder.SDK)
            .holds(Size.class, new Size(0, 0))
            .because("This is the size the bot's pictures were cut at. The first picture cut sets it; a private"
                    + " display is made at it and a game window is resized to it when the bot starts.");

    /**
     * The reference device the bot's map was made on — {@code ReferenceVersion.NONE} until an Android launch target
     * names one (2026-12-06). Its recipe, not the bot, holds the emulator's size, density and look: a run and the look
     * and act tools confirm them on the device ({@code internal.emulator.BotReference}), and a run is refused on any
     * device but a copy of it.
     */
    public static final ManagedMethod<ReferenceVersion> REFERENCE_DEVICE =
            ManagedValue.method(SdkValue.Id.REFERENCE_DEVICE)
                    .in(SdkValue.Holder.SDK)
                    .holds(ReferenceVersion.class, ReferenceVersion.NONE)
                    .because("This is the reference device the bot's map was made on. BotMaker builds it on each PC"
                            + " from the SDK's recipe, so the bot's pictures and words hold everywhere; a run plays on"
                            + " a copy of it, and on no other device.");

    /**
     * How the reference device draws: {@code Renderer.FAST} unless the author picks {@code EXACT} (2026-12-07, the
     * user's call; EXACT until then). Each is a reference device of its own on a PC
     * ({@code internal.emulator.BotReference}); a runner cannot switch it.
     */
    public static final ManagedMethod<Renderer> RENDERER = ManagedValue.method(SdkValue.Id.RENDERER)
            .in(SdkValue.Holder.SDK)
            .holds(Renderer.class, BotReference.INITIAL_RENDERER)
            .because("This is how the reference device draws: Fast draws on the graphics card, its pictures "
                    + "differing slightly between cards; Exact gives the same pixels on every PC, drawn slowly in "
                    + "software.");

    /**
     * Whether the game keeps its progress on the device (2026-12-08, spec {@code 2026-12-08-kept-devices-design.md}):
     * a bot that does is dealt only kept devices of its reference, each with the account that plays there
     * ({@code SdkPools}); one that does not plays on read-only copies.
     */
    public static final ManagedMethod<Boolean> KEEPS_STATE = ManagedValue.method(SdkValue.Id.KEEPS_STATE)
            .in(SdkValue.Holder.SDK)
            .holds(Boolean.class, false)
            .because("Whether the game keeps its progress on the device. When it does, each run plays on a kept"
                    + " device of the reference device, whose saves stay between runs; make one in the Emulators"
                    + " window's Reference devices tab.");

    /**
     * The game versions the map was made on — none until a picture is cut on a reference device, which writes the
     * version of each Android app the bot launches there (2026-12-06). A run reads them by mark
     * ({@code internal.emulator.GameVersions}): one on another version warns, and goes on.
     */
    public static final ManagedMethod<List<GameVersion>> MAPPED_ON = ManagedValue.method(SdkValue.Id.MAPPED_ON)
            .in(SdkValue.Holder.SDK)
            .startsAs(SdkValues::noVersions)
            .because("These are the game versions the bot's map was made on. BotMaker writes them as pictures are cut"
                    + " on the reference device; a run on another version says so, and goes on.");

    /**
     * Whether BotMaker updates the bot's Android games — {@code GameUpdates.FOLLOWS_LATEST} until the author pins them
     * (2026-12-06): read when a run reaches the game's forced-update screen ({@code Setup.forcedUpdate()}).
     */
    public static final ManagedMethod<GameUpdates> GAME_UPDATES = ManagedValue.method(SdkValue.Id.GAME_UPDATES)
            .in(SdkValue.Holder.SDK)
            .holds(GameUpdates.class, GameUpdates.FOLLOWS_LATEST)
            .because("This says whether BotMaker updates the bot's games: following the latest, an update the game"
                    + " forces is installed; pinned, this PC never updates them.");

    private static final String RUN_PARAM ="The SDK reads this parameter in the bot's main. Change its value in the"
            + " Runner or in Project ▸ Parameters.";

    /**
     * What a run runs — {@code public Plan plan()} in the SDK's parameter group, one of the {@code Plans}, read by
     * {@code Bot.run} by its mark. Like each parameter below, the host writes it there on bind.
     */
    public static final ManagedParam<Plan> PLAN = ManagedValue.param(SdkValue.Id.PLAN)
            .in(SdkValue.Holder.RUNNING)
            .startsAs(SdkValues::noPlan)
            .shown("What the bot runs: one of its plans")
            .because(RUN_PARAM);

    /**
     * What sets the game up on the reference device's game layer beyond reaching its ready screen —
     * {@code Sdk.setupPlan()} (2026-12-07), the author's own goals (graphics, sound, a tutorial skipped), none at
     * first. The setup walk runs it once per game version, never a bot's run, and always ends on
     * {@link SetupGoal#READY}, which no plan holds: the grammar writes only a goal of the bot's own {@code Goals}.
     */
    public static final ManagedMethod<Plan> SETUP_PLAN = ManagedValue.method(SdkValue.Id.SETUP_PLAN)
            .in(SdkValue.Holder.SDK)
            .holds(Plan.class, Plan.NONE)
            .because("This says what sets the game up on its reference device: content downloaded, first-run screens"
                    + " done. BotMaker runs it once per game version and keeps the result for every run.");

    private static final String GAME_PARAM = "The SDK reads this parameter when the bot starts its game. Pick the"
            + " game in 🎮 Game, in the Runner or in Project ▸ Parameters.";

    /**
     * The launchers the bot supports, preferred first — {@code public static List<Launcher> launchTargets()} in
     * {@code Sdk.java}, each a launch spec ({@code Launcher.of("steam:1145350")}). The bot's author lists them, so
     * it is the bot's data, not a parameter (2026-11-04, the user's rule); a run takes {@link #LAUNCH_TARGET}'s pick,
     * else the first its computer's system can launch ({@code LaunchKind.runsOn}), so nothing about a platform is
     * written. Empty: the bot starts no game, and is run against one already open.
     */
    public static final ManagedMethod<List<Launcher>> LAUNCH_TARGETS = ManagedValue.method(SdkValue.Id.LAUNCH_TARGETS)
            .in(SdkValue.Holder.SDK)
            .startsAs(SdkValues::noTargets)
            .because("This is the list of games the bot supports. Add or remove a game in 🎮 Game.");

    /**
     * Which of {@link #LAUNCH_TARGETS} a run starts — {@code public LaunchChoice launchTarget()}, picked in the
     * Runner by the person running the bot (2026-10-19: apart from the author's list, which a pick used to reorder
     * and grow). None: the first this computer can launch.
     */
    public static final ManagedParam<LaunchChoice> LAUNCH_TARGET = ManagedValue.param(SdkValue.Id.LAUNCH_TARGET)
            .in(SdkValue.Holder.GAME)
            .startsAs(SdkValues::firstAvailable)
            .shown("Which of the bot's games this computer launches")
            .because(GAME_PARAM);

    /**
     * Where the bot reads pixels from — {@code public CaptureSource captureSource()}, the game's window as the
     * person running the bot picked it (2026-10-13: a parameter, so the Runner shows it). {@code Bot.run} reads
     * it by its mark ({@code InstalledGame}).
     */
    public static final ManagedParam<CaptureSource> CAPTURE = ManagedValue.param(SdkValue.Id.CAPTURE)
            .in(SdkValue.Holder.GAME)
            .startsAs(SdkValues::automaticCapture)
            .shown("The game's window: where the bot reads pixels from")
            .because("This is where the bot reads pixels from. Choose it in the Runner or in Project ▸ Parameters.");

    /**
     * Where a run plays — {@code public Place place()} (2026-11-26, spec {@code 2026-11-26-run-places-design.md} §1;
     * it was {@code Instance instance()}), declared while a run has a place to be dealt ({@link #playsSomewhere}). The
     * SDK's pool ({@code SdkPools}) deals each of several runs one of this PC's places into it; one run uses its value,
     * which starts naming none, so it plays where the capture source and {@code RunIn.where} say. A run reads it by its
     * mark ({@code InstalledGame}): an Android place over the capture source's own name, a PC place over
     * {@code RunIn.where}.
     */
    public static final ManagedParam<Place> PLACE = ManagedValue.param(SdkValue.Id.PLACE)
            .in(SdkValue.Holder.GAME)
            .startsAs(SdkValues::noPlace)
            .shown("Where this run plays")
            .when(SdkValues::playsSomewhere)
            .because("This is where the bot plays. Several runs at once are each given their own place.");

    /**
     * The game account a run plays — {@code public Account account()} (2026-11-27, spec
     * {@code 2026-11-27-claimed-accounts-design.md}), declared while a run has a place to be dealt
     * ({@link #playsSomewhere}): an account follows its place. The SDK's second pool ({@code SdkPools.ACCOUNTS}) deals
     * each of several runs one of this PC's account book's accounts for the bot's launch targets; one run uses its
     * value, which starts naming none. Its id is deprecated (2026-11-30): a bot's own {@code GoogleAccount} parameter,
     * which {@code SdkPools.GOOGLE_ACCOUNTS} deals, replaces it once the bots move off it.
     */
    @SuppressWarnings("removal")
    public static final ManagedParam<Account> ACCOUNT = ManagedValue.param(SdkValue.Id.ACCOUNT)
            .in(SdkValue.Holder.GAME)
            .startsAs(Account::none)
            .shown("The game account this run plays")
            // Never listed (2026-12-03, the user's call): nothing reads it since a bot's own GoogleAccount replaced it.
            .when(scope -> false)
            .because("This is the account the bot plays the game as. Several runs at once are each given one of this"
                    + " PC's accounts, kept in the Emulators window's Accounts.");

    /** Whether {@code source} reads an emulator's screen, itself or a region of it. */
    public static boolean onEmulator(CaptureSource source) {
        return source != null && !(source instanceof AmbientSource) && source.base() instanceof EmulatorSource;
    }

    /**
     * Whether a run of the bot is dealt a place (spec {@code 2026-11-26-run-places-design.md} §2): it plays on an
     * emulator instance ({@link #playsOnEmulator}), or it lists a game this computer runs that is no Android app, which
     * plays on this desktop, a private display or a game VM, and its capture follows that game: a window set by hand
     * is read on this desktop, so a run dealt another place would not see its game.
     */
    static boolean playsSomewhere(ParamScope scope) {
        if (playsOnEmulator(scope)) return true;
        List<String> specs = InstalledGame.specs(scope.value(LAUNCH_TARGETS).orElse(null));
        if (specs == null) return false;
        CaptureSource capture = scope.value(CAPTURE).orElse(null);
        Os os = Os.current();
        return specs.stream().map(LaunchSpec::parse)
                .anyMatch(spec -> spec != null && spec.kind() != LaunchKind.EMULATOR_APP && spec.runsOn(os)
                        && AutoCapture.isAutomatic(capture, spec));
    }

    /**
     * Whether the bot's run plays on an emulator instance: its capture is an emulator's, or it is automatic and the
     * game this computer launches is an emulator or phone app (an automatic source's {@code base()} is the host's own,
     * so it is never asked).
     */
    static boolean playsOnEmulator(ParamScope scope) {
        CaptureSource capture = scope.value(CAPTURE).orElse(null);
        if (onEmulator(capture)) return true;
        List<String> specs = InstalledGame.specs(scope.value(LAUNCH_TARGETS).orElse(null));
        if (specs == null) return false;
        String spec = InstalledGame.pick(specs, scope.value(LAUNCH_TARGET).map(LaunchChoice::spec).orElse(""),
                Os.current());
        LaunchSpec target = spec == null ? null : LaunchSpec.parse(spec);
        return target != null && target.kind() == LaunchKind.EMULATOR_APP && AutoCapture.isAutomatic(capture, target);
    }

    /**
     * The game VM the game runs in when {@code gameRunsIn()} says a VM — {@code public static GameVm vm()} in
     * {@code Sdk.java}, by name; {@code GameVm.of("")} for the one VM there is. The author's, so bot data (2026-11-04,
     * the user's rule); a {@code GameVm} since 2026-11-09, drawn as this computer's VMs with their setup and screen.
     */
    public static final ManagedMethod<GameVm> VM = ManagedValue.method(SdkValue.Id.VM)
            .in(SdkValue.Holder.SDK)
            .holds(GameVm.class, GameVm.of(""))
            .because("This is the game VM the game runs in. Pick it, or set one up, in Sdk.java's vm().");

    /**
     * The game server's time zone — {@code public ZoneId gameZone()}, {@code ZoneId.of("Europe/Paris")}, which a
     * {@code Reset} with no zone of its own is read in. A parameter, since one game's servers sit in several zones and
     * the runner plays on one. A {@code ZoneId} since 2026-11-09, the user's call: it starts as the zone of the
     * computer that binds it, since a value cannot say "this computer's" (an {@code Optional} would, but the grammar
     * writes none). The {@code String} it was is another type: an upgrade removes it and bind writes this one.
     */
    public static final ManagedParam<ZoneId> GAME_ZONE = ManagedValue.param(SdkValue.Id.GAME_ZONE)
            .in(SdkValue.Holder.GAME)
            .startsAs(SdkValues::thisComputersZone)
            .shown("The game server's time zone, that its daily reset is read in")
            .because("The SDK reads this parameter whenever a daily asks for the game's last reset. Set the"
                    + " server's zone, such as Europe/Paris, in the Runner or in Project ▸ Parameters.");

    /**
     * Words a run exploring on its own refuses to press beside — {@code public static List<String> guardWords()} in
     * {@code Sdk.java}, the author's, matched case-blind as whole words (2026-11-09). Seeded empty: the guards are
     * general, currency signs are built in, and the author adds the app's own words and language.
     */
    public static final ManagedMethod<List<String>> GUARD_WORDS = ManagedValue.method(SdkValue.Id.GUARD_WORDS)
            .in(SdkValue.Holder.SDK)
            .startsAs(SdkValues::noWords)
            .because("These are words a run exploring on its own never presses beside unless the input spends, such"
                    + " as Buy or Delete in the app's language. Currency signs are refused without being listed.");

    private static final String SETTING = "The SDK reads this parameter when the bot starts. Change its value in the"
            + " Runner or in Project ▸ Parameters ▸ Settings. (The tuning values are in Sdk.java.)";

    /*
     * How the bot clicks, looks and recovers (2026-12-03, the user's call): the author tunes each against the game,
     * so each is the bot's own Java in Sdk.java, the same for every user and every caller, not a private parameter.
     * The run reads them as it always did (InstalledGame.settings, by their marks).
     */

    private static final String TUNED = "The SDK reads this when the bot starts. The author tunes it against the game:"
            + " it is part of the bot, not a setting of whoever runs it.";

    /** The pause after a match is found — {@code public static int foundDelay()}, in ms. */
    public static final ManagedMethod<Integer> FOUND_DELAY = ManagedValue.method(SdkValue.Id.FOUND_DELAY)
            .in(SdkValue.Holder.SDK)
            .holds(Integer.class, BotSettings.DEFAULT_FOUND_DELAY)
            .because("Pause after a picture is found, in ms: long enough for the game's animation to settle. " + TUNED);

    /** The pause after a match is not found — {@code public static int notFoundDelay()}, in ms. */
    public static final ManagedMethod<Integer> NOT_FOUND_DELAY = ManagedValue.method(SdkValue.Id.NOT_FOUND_DELAY)
            .in(SdkValue.Holder.SDK)
            .holds(Integer.class, BotSettings.DEFAULT_NOT_FOUND_DELAY)
            .because("Pause after a picture is not found, in ms: how fast the bot looks again. " + TUNED);

    /** Whether a click lands on a random point of the match — {@code public static boolean randomClicks()}. */
    public static final ManagedMethod<Boolean> RANDOM_CLICKS = ManagedValue.method(SdkValue.Id.RANDOM_CLICKS)
            .in(SdkValue.Holder.SDK)
            .holds(Boolean.class, BotSettings.DEFAULT_RANDOMIZE_CLICKS)
            .because("Click a random point of what was found rather than its centre. " + TUNED);

    /** How sure a match has to be — {@code public static double confidence()}, 0..1. */
    public static final ManagedMethod<Double> CONFIDENCE = ManagedValue.method(SdkValue.Id.CONFIDENCE)
            .in(SdkValue.Holder.SDK)
            .holds(Double.class, BotSettings.DEFAULT_CONFIDENCE)
            .because("How sure a match has to be, from 0 to 1: lower finds more, and finds wrong things more. " + TUNED);

    /** How far a good picture must beat a look-alike — {@code public static double compareMargin()}, 0..1. */
    public static final ManagedMethod<Double> COMPARE_MARGIN = ManagedValue.method(SdkValue.Id.COMPARE_MARGIN)
            .in(SdkValue.Holder.SDK)
            .holds(Double.class, BotSettings.DEFAULT_COMPARE_MARGIN)
            .because("How far a picture must beat its look-alike, from 0 to 1. " + TUNED);

    /** The rounds a vision loop runs before the bot is stuck — {@code public static int maxRounds()}. */
    public static final ManagedMethod<Integer> MAX_ROUNDS = ManagedValue.method(SdkValue.Id.MAX_ROUNDS)
            .in(SdkValue.Holder.SDK)
            .holds(Integer.class, BotSettings.DEFAULT_MAX_ROUNDS)
            .because("Rounds a repeated look runs before the bot counts as stuck. " + TUNED);

    /** How long a loop's round gives its action to show — {@code public static int patience()}, in ms. */
    public static final ManagedMethod<Integer> PATIENCE = ManagedValue.method(SdkValue.Id.PATIENCE)
            .in(SdkValue.Holder.SDK)
            .holds(Integer.class, BotSettings.DEFAULT_PATIENCE)
            .because("How long, in ms, the bot waits for a press to show before it acts again. " + TUNED);

    /** How long the screen may stay still while the bot acts — {@code public static int frozenAfter()}, in ms. */
    public static final ManagedMethod<Integer> FROZEN_AFTER = ManagedValue.method(SdkValue.Id.FROZEN_AFTER)
            .in(SdkValue.Holder.SDK)
            .holds(Integer.class, BotSettings.DEFAULT_FROZEN_AFTER)
            .because("How long, in ms, the screen may stay still while the bot acts before the game counts as frozen. "
                    + TUNED);

    /** How long a plan run may act with no progress — {@code public static Duration stuckAfter()}. */
    public static final ManagedMethod<Duration> STUCK_AFTER = ManagedValue.method(SdkValue.Id.STUCK_AFTER)
            .in(SdkValue.Holder.SDK)
            .holds(Duration.class, BotSettings.DEFAULT_STUCK_AFTER)
            .because("How long a run may act with no progress before it goes home or restarts the game. " + TUNED);

    /** The game restarts a run allows within {@link #RESTARTS_WITHIN} — {@code public static int restartCap()}. */
    public static final ManagedMethod<Integer> RESTART_CAP = ManagedValue.method(SdkValue.Id.RESTART_CAP)
            .in(SdkValue.Holder.SDK)
            .holds(Integer.class, BotSettings.DEFAULT_RESTART_CAP)
            .because("Game restarts allowed in a while before the bot stops instead. " + TUNED);

    /** The time {@link #RESTART_CAP} counts over — {@code public static Duration restartsWithin()}. */
    public static final ManagedMethod<Duration> RESTARTS_WITHIN = ManagedValue.method(SdkValue.Id.RESTARTS_WITHIN)
            .in(SdkValue.Holder.SDK)
            .holds(Duration.class, BotSettings.DEFAULT_RESTARTS_WITHIN)
            .because("The while the game restarts are counted over. " + TUNED);

    /** Where the game runs — {@code public BotSettings.Where gameRunsIn()}. */
    public static final ManagedParam<BotSettings.Where> GAME_RUNS_IN = ManagedValue.param(SdkValue.Id.GAME_RUNS_IN)
            .in(SdkValue.Holder.SETTINGS)
            .startsAs(SdkValues::gameRunsIn)
            .shown("Where the game runs: a private display, a game VM, or your desktop")
            .because(SETTING);

    /** On the desktop, the real mouse and keyboard — {@code public boolean takeOver()}. */
    public static final ManagedParam<Boolean> TAKE_OVER = ManagedValue.param(SdkValue.Id.TAKE_OVER)
            .in(SdkValue.Holder.SETTINGS)
            .startsAs(SdkValues::takeOver)
            .shown("On your desktop, drive the real mouse and keyboard: for a game that ignores sent clicks")
            .because(SETTING);

    /** Which private display hosts the game — {@code public BotSettings.DisplayBackend displayBackend()}. */
    public static final ManagedParam<BotSettings.DisplayBackend> DISPLAY_BACKEND =
            ManagedValue.param(SdkValue.Id.DISPLAY_BACKEND)
                    .in(SdkValue.Holder.SETTINGS)
                    .startsAs(SdkValues::displayBackend)
                    .shown("Which private display hosts the game")
                    .because(SETTING);

    /** Which Linux backend delivers a take-over — {@code public BotSettings.InputBackend inputBackend()}. */
    public static final ManagedParam<BotSettings.InputBackend> INPUT_BACKEND =
            ManagedValue.param(SdkValue.Id.INPUT_BACKEND)
                    .in(SdkValue.Holder.SETTINGS)
                    .startsAs(SdkValues::inputBackend)
                    .shown("Which Linux backend drives the real mouse and keyboard")
                    .because(SETTING);

    private static boolean claimed;

    private SdkValues() {}

    @Override
    public List<ManagedValue<?>> values() {
        return List.of(PLANS, GOALS, RUN, PICTURES, TAGS, DIGITS, TEXTS, ELEMENTS, SHAPES, STATES, SCREEN_MAP,
                GROUPS, SCREEN, REFERENCE_DEVICE, RENDERER, KEEPS_STATE, MAPPED_ON, GAME_UPDATES, SHADES, PLAN, SETUP_PLAN, LAUNCH_TARGETS, LAUNCH_TARGET, CAPTURE, PLACE, ACCOUNT, VM, GAME_ZONE,
                GUARD_WORDS,
                FOUND_DELAY, NOT_FOUND_DELAY, RANDOM_CLICKS, CONFIDENCE, COMPARE_MARGIN, MAX_ROUNDS, PATIENCE,
                FROZEN_AFTER, STUCK_AFTER, RESTART_CAP, RESTARTS_WITHIN, GAME_RUNS_IN, TAKE_OVER, DISPLAY_BACKEND,
                INPUT_BACKEND);
    }

    // The settings that stay parameters, first values: BotSettings.DEFAULTS, field by field.

    private static BotSettings.Where gameRunsIn() {
        return BotSettings.DEFAULTS.where();
    }

    private static boolean takeOver() {
        return BotSettings.DEFAULTS.takeOver();
    }

    private static BotSettings.DisplayBackend displayBackend() {
        return BotSettings.DEFAULTS.runIn().displayBackend();
    }

    private static BotSettings.InputBackend inputBackend() {
        return BotSettings.DEFAULTS.runIn().inputBackend();
    }

    /** {@link #PLAN}'s type and first value: nothing until the runner picks a plan. */
    private static Plan noPlan() {
        return Plan.NONE;
    }

    /** {@link #LAUNCH_TARGET}'s: no pick, so the first launcher this computer can launch. */
    private static LaunchChoice firstAvailable() {
        return LaunchChoice.of("");
    }

    /** {@link #GAME_ZONE}'s: this computer's zone, until the runner names the server's. */
    private static ZoneId thisComputersZone() {
        return ZoneId.systemDefault();
    }

    /** {@link #CAPTURE}'s: where the game's launch target says its pixels are (2026-11-25). */
    private static CaptureSource automaticCapture() {
        return CaptureSource.automatic();
    }

    /** {@link #PLACE}'s: an Android place naming none, so the capture source's own instance is used. */
    private static Place noPlace() {
        return Place.android("");
    }

    /** {@link #LAUNCH_TARGETS}': none, so the bot is run against a game already open. */
    private static List<Launcher> noTargets() {
        return List.of();
    }

    /** {@link #MAPPED_ON}'s: none, until a picture is cut on a reference device. */
    private static List<GameVersion> noVersions() {
        return List.of();
    }

    /** {@link #GUARD_WORDS}': none, until the author lists the app's own words. */
    private static List<String> noWords() {
        return List.of();
    }

    /**
     * Registers this plugin's values with {@link ManagedValues}. Idempotent, and cheap enough to be called on
     * every {@code Bot.run} rather than guarded by its caller.
     */
    public static synchronized void claim() {
        if (claimed) {
            return;
        }
        claimed = true;
        ManagedValues.claim(RUN, InstalledRun::use);
        ManagedValues.claim(SCREEN, BotScreen::use);
        ManagedValues.claim(REFERENCE_DEVICE, BotReference::use);
        ManagedValues.claim(RENDERER, BotReference::drawnBy);
        ManagedValues.claim(KEEPS_STATE, BotReference::keepsState);
        ManagedValues.claim(MAPPED_ON, GameVersions::mappedOn);
        ManagedValues.claim(GAME_UPDATES, GameVersions::updates);
        ManagedValues.claim(SHADES, ShadeFit::use);
        // The launchers and the VM: InstalledGame reads them by their marks, with the parameters beside them; the
        // guard words, Explore's LivePlay by theirs; the setup plan, SetupWalk and Bot by its. Unclaimed, a run said
        // every bot's guardWords() (and setupPlan(), 2026-12-07) was ignored.
        ManagedValues.claim(LAUNCH_TARGETS, DeviceLook::useTargets);
        ManagedValues.claim(VM, vm -> { });
        ManagedValues.claim(GUARD_WORDS, words -> { });
        ManagedValues.claim(SETUP_PLAN, plan -> { });
        // The tuning values, values of the bot since 2026-12-03: InstalledGame reads them by their marks through
        // SettingParams, beside the machine settings still parameters. Unclaimed, a run said each was ignored.
        for (SettingParams.Field<?> field : SettingParams.ALL) {
            if (field.param() instanceof ManagedMethod<?> value) ManagedValues.claim(value, read -> { });
        }
    }
}
