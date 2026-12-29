// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.plugin.toolkit.ManagedHandle;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.plugin.emulator.window.EmulatorsModel;
import com.botmaker.sdk.plugin.launch.GameCatalog;
import com.botmaker.sdk.plugin.launch.QuickLaunch;
import com.botmaker.sdk.plugin.launch.SessionHandoff;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.plugin.emulator.SetupLayers;
import com.botmaker.sdk.plugin.pictures.MappedOn;
import com.botmaker.sdk.plugin.pictures.ResourceMove;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.screen.CaptureLabels;
import com.botmaker.sdk.plugin.screen.CaptureValue;
import com.botmaker.sdk.plugin.screen.OpenWindows;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.sdk.plugin.settings.SettingsValue;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.emulator.BotReference;
import com.botmaker.sdk.internal.values.SettingParams;
import com.botmaker.shared.capture.GenericWindow;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.shared.emulator.ApkDownload;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstanceScanner;
import com.botmaker.shared.emulator.EmulatorLiveness;
import com.botmaker.shared.emulator.Platforms.PlatformStatus;
import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.launch.AndroidInstall;
import com.botmaker.shared.launch.GameInstall;
import com.botmaker.shared.launch.GameReadiness;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchPreparation;
import com.botmaker.shared.launch.LaunchSpec;
import com.botmaker.shared.launch.Launcher;
import com.botmaker.session.PrivateSession;
import com.botmaker.session.display.SessionBackends;
import com.botmaker.session.launch.BackgroundLauncher;

import java.awt.Rectangle;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Where the bot looks and how it runs: its capture source, its settings (the Settings parameters), the emulator it
 * watches, and what it launches. All are the bot's Java, written on the FX thread as their windows write them: the
 * launch target is the first of its {@code launchTargets} this computer's system can launch. Nothing here starts an
 * emulator or a run; {@code launch_game} alone starts the game, on this desktop or in the private display, as a run
 * would.
 */
final class SetupTools {

    /**
     * One of the bot's settings, as setup's {@code set_setting} names it: how it is read off a {@link BotSettings} and
     * how a typed value makes a new one. A closed set the assistant picks from by name.
     */
    enum Setting {
        FOUND_DELAY("found_delay", "Pause after a match, ms",
                s -> String.valueOf(s.clicks().foundDelay()),
                (s, v) -> s.foundDelay(whole(v, 0))),
        NOT_FOUND_DELAY("not_found_delay", "Pause after a miss, ms",
                s -> String.valueOf(s.clicks().notFoundDelay()),
                (s, v) -> s.notFoundDelay(whole(v, 0))),
        RANDOMIZE_CLICKS("randomize_clicks", "Click a random point inside a match",
                s -> String.valueOf(s.clicks().randomize()),
                (s, v) -> s.randomizeClicks(yes(v))),
        CONFIDENCE("confidence", "How sure a picture match must be, 0 to 1",
                s -> String.valueOf(s.vision().confidence()),
                (s, v) -> s.confidence(unit(v))),
        COMPARE_MARGIN("compare_margin", "How far ahead the best of several pictures must be, 0 to 1",
                s -> String.valueOf(s.vision().compareMargin()),
                (s, v) -> s.compareMargin(unit(v))),
        MAX_ROUNDS("max_rounds", "Rounds a vision loop runs before the bot is stuck, 1 or more",
                s -> String.valueOf(s.maxRounds()),
                (s, v) -> s.maxRounds(whole(v, 1))),
        PATIENCE("patience", "How long a vision loop gives each action to show, ms",
                s -> String.valueOf(s.patience()),
                (s, v) -> s.patience(whole(v, 0))),
        FROZEN_AFTER("frozen_after", "How long the screen may stay still while the bot acts before the game is "
                + "frozen, ms, 1000 or more",
                s -> String.valueOf(s.frozenAfter()),
                (s, v) -> s.frozenAfter(whole(v, 1000))),
        RUN_THE_GAME_IN("run_the_game_in", "Where the game runs",
                s -> s.where().id(),
                (s, v) -> s.where(choice(BotSettings.Where.values(), v, BotSettings.Where::id))),
        TAKE_OVER("take_over", "On my desktop, take over the mouse and keyboard (some games ignore window events)",
                s -> String.valueOf(s.takeOver()),
                (s, v) -> s.takeOver(yes(v))),
        DISPLAY_BACKEND("display_backend", "Which private display hosts the game",
                s -> s.runIn().displayBackend().id(),
                (s, v) -> s.displayBackend(choice(BotSettings.DisplayBackend.values(), v,
                        BotSettings.DisplayBackend::id))),
        INPUT_BACKEND("input_backend", "Which Linux backend delivers a take-over",
                s -> s.runIn().inputBackend().id(),
                (s, v) -> s.inputBackend(choice(BotSettings.InputBackend.values(), v, BotSettings.InputBackend::id)));

        private final String id;
        private final String displayName;
        private final Function<BotSettings, String> read;
        private final BiFunction<BotSettings, String, BotSettings> write;

        Setting(String id, String displayName, Function<BotSettings, String> read,
                BiFunction<BotSettings, String, BotSettings> write) {
            this.id = id;
            this.displayName = displayName;
            this.read = read;
            this.write = write;
        }

        String id() {
            return id;
        }

        String displayName() {
            return displayName;
        }

        String read(BotSettings settings) {
            return read.apply(settings);
        }

        /** {@code settings} with this one set to {@code typed}; refused with the sentence to show. */
        BotSettings write(BotSettings settings, String typed) {
            return write.apply(settings, typed == null ? "" : typed.trim());
        }
    }

    /** One of setup's actions: the bot's setup read, or one part of it set. Nothing starts. */
    sealed interface Step {
    }

    @Describe("where the bot looks, what it launches, its settings")
    record Read() implements Step {
    }

    @Describe("point the bot at an open window, by its class (and title)")
    record SetCaptureSource(@Describe("its title in list_windows") String window) implements Step {
    }

    @Describe("a setting: a method of Sdk.java or a Settings parameter")
    record SetSetting(@Describe("which setting; read lists them") Setting setting,
                      @Describe("a number, true or false, or an id")
                      String value) implements Step {
    }

    @Describe("point the bot at an emulator; launch app on it")
    record UseEmulator(@Describe("as list_emulators names it") String name,
                       @Describe(value = "an app's package on it", optional = true) String app)
            implements Step {
    }

    @Describe("make a target first in Sdk.launchTargets")
    record SetLaunchTarget(@Describe("as list_games names it (steam:620); cli: and exe: are the user's")
                           String target) implements Step {
    }

    @Describe("is the target's game installed, and from where")
    record Readiness() implements Step {
    }

    @Describe("install the target's game in the background")
    record InstallGame(@Describe(value = "an .apk/.xapk the user named", optional = true) String file)
            implements Step {
    }

    @Describe("update it, as install_game")
    record UpdateGame() implements Step {
    }

    @Describe("walk the setup plan on the reference device, kept as the game's layer")
    record RebuildSetupLayer() implements Step {
    }

    @Describe("kept devices (writable copies keeping saves): account masked, games, disk, state")
    record KeptDevices() implements Step {
    }

    @Describe("make a kept device in the background; only the user deletes one")
    record NewKeptDevice(@Describe("android-34 v1 fast, or its AVD") String reference)
            implements Step {
    }

    @Describe("read-only copies of each reference device run at once, each one more place; none: says the count")
    record ReferenceCopies(@Describe(value = "the new count, 1 to " + PcSettings.MAX_COPIES, optional = true)
                           Integer copies) implements Step {
    }

    @Describe("only when the user asks: browser sign-in to Play's Google account; google_status says how")
    record GoogleSignIn() implements Step {
    }

    @Describe("the Google account's email, and how the last sign-in went")
    record GoogleStatus() implements Step {
    }

    @Describe("forget the Google account, or stop a sign-in")
    record GoogleSignOut() implements Step {
    }

    @Describe("set Sdk.screen(), the size pictures are cut at")
    record SetScreenSize(@Describe("px") int width, @Describe("px; above width for portrait") int height)
            implements Step {
    }

    @Describe("set Sdk.renderer(): fast (graphics card) or exact (same on every PC)")
    record SetRenderer(@Describe("fast or exact") Renderer renderer) implements Step {
    }

    @Describe("set Sdk.referenceDevice(), which the bot is mapped and runs on; none: a phone")
    record SetReferenceDevice(@Describe("android_34_v2") ReferenceVersion version) implements Step {
    }

    @Describe("add words Keep exploring never presses; only the user removes one")
    record AddGuardWords(@Describe("whole words: Big Bang") List<String> words) implements Step {
    }

    @Describe("set Sdk.keepsState(): true: runs play on a kept device, saves kept")
    record SetKeepsState(@Describe("true or false") boolean keeps) implements Step {
    }

    @Describe("the values a run keeps and their age")
    record GameFacts() implements Step {
    }

    @Describe("set a kept value back to its start")
    record Forget(@Describe("Progress::gold") String fact) implements Step {
    }

    @Describe("the target emulator's checks, and whether fix repairs each")
    record EmulatorChecks() implements Step {
    }

    @Describe("what an instance should be against what it is; needs no bot")
    record Configuration(@Describe("the instance's name, as list_emulators gives it") String instance)
            implements Step {
    }

    @Describe("run a failed check's fix; the user may get a password window")
    record Fix(@Describe("its id in emulator_checks") String check,
               @Describe(value = "true: undo the last fix", optional = true) Boolean undo)
            implements Step {
    }

    record Launch(@Describe(value = "wait up to this many seconds (max " + MAX_LAUNCH_WAIT + ") for its window",
            optional = true) Integer seconds) {
    }

    /** The longest launch_game waits: below the 60 s an MCP client commonly gives a call. */
    static final int MAX_LAUNCH_WAIT = 50;

    static final List<AssistantTool<?>> TOOLS = List.of(
            ToolTiming.actions("setup", "Reads or sets where the bot looks, what it launches and its settings; "
                    + "installs or updates its game; signs in to Google for Play's files; checks and fixes its emulator",
                    Step.class,
                    SetupTools::setup),
            AssistantTool.named("list_windows")
                    .describedAs("The windows open on the desktop now, each with its class and size, for "
                            + "setup's set_capture_source")
                    .takesNothing().handledBy(SetupTools::listWindows),
            AssistantTool.named("list_emulators")
                    .describedAs("The Android emulators set up on this computer, each with whether it is running")
                    .takesNothing().handledBy(SetupTools::listEmulators),
            AssistantTool.named("list_games")
                    .describedAs("The games this computer's launchers have, each with its set_launch_target target")
                    .takesNothing().handledBy(SetupTools::listGames),
            AssistantTool.named("launch_game")
                    .describedAs("Starts the bot's launch target without running it: here, or in the private display "
                            + "the settings say, which the look tools read and the next run joins; with seconds, "
                            + "answers once its window is open")
                    .takes(Launch.class).handledBy(SetupTools::launchGame));

    private SetupTools() {}

    static AgentReply setup(Step step, AgentContext context) {
        return switch (step) {
            case Read read -> read(context);
            case SetCaptureSource window -> setCaptureSource(window, context);
            case SetSetting setting -> setSetting(setting, context);
            case SetScreenSize size -> setScreenSize(size, context);
            case SetRenderer renderer -> setRenderer(renderer.renderer(), context);
            case SetReferenceDevice reference -> setReferenceDevice(reference.version(), context);
            case AddGuardWords guard -> addGuardWords(guard.words(), context);
            case SetKeepsState keeps -> setKeepsState(keeps.keeps(), context);
            case UseEmulator emulator -> useEmulator(emulator, context);
            case SetLaunchTarget target -> setLaunchTarget(target, context);
            case Readiness readiness -> readiness(context);
            case InstallGame install -> install(install.file(), false, context);
            case UpdateGame update -> install(null, true, context);
            case RebuildSetupLayer ignored -> rebuildSetupLayer(context);
            case KeptDevices ignored -> KeptTools.list(context);
            case NewKeptDevice kept -> KeptTools.make(kept.reference(), context);
            case ReferenceCopies copies -> KeptTools.copies(copies.copies(), context);
            case GoogleSignIn ignored -> AgentReply.text(GoogleSignIns.SHARED.start());
            case GoogleStatus ignored -> AgentReply.text(GoogleSignIns.SHARED.status());
            case GoogleSignOut ignored -> AgentReply.text(GoogleSignIns.SHARED.signOut());
            case EmulatorChecks checks -> ChecksTools.checks(context);
            case Configuration configuration -> configuration(configuration, context);
            case Fix fix -> ChecksTools.fix(fix.check(), Boolean.TRUE.equals(fix.undo()), context);
            case GameFacts ignored -> FxCall.call(() -> gameFacts(context.services().pluginValues().runParameters()));
            case Forget forget -> FxCall.call(() -> forget(forget.fact(), context));
        };
    }

    /** Each value a run keeps, and how long ago a run wrote it. */
    private static AgentReply gameFacts(List<RunParameter> facts) {
        if (facts.isEmpty()) return AgentReply.text("No facts yet: edit_map add_fact adds one.");
        Instant now = Instant.now();
        StringBuilder out = new StringBuilder();
        for (RunParameter fact : facts) {
            out.append(fact.group()).append("::").append(fact.name()).append(' ').append(fact.type()).append(" = ")
                    .append(fact.value()).append(", ").append(fact.keptAt()
                            .map(at -> "written " + Duration.between(at, now).toMinutes() + " min ago")
                            .orElse("no run wrote it")).append('\n');
        }
        return AgentReply.text(out.toString().strip());
    }

    /** {@code fact}, {@code Progress::gold}, set back to its starting value. */
    private static AgentReply forget(String fact, AgentContext context) {
        Optional<SdkExprs.Fact> named = SdkExprs.fact(context.services(), fact);
        if (named.isEmpty()) return AgentReply.refused("No fact " + fact + ": name one as game_facts lists it.");
        RunParameter found = named.get().parameter();
        Optional<String> refused = context.services().pluginValues().forgetRunParameter(found.group(), found.name());
        return refused.map(AgentReply::refused).orElseGet(() -> AgentReply.text(
                fact.strip() + " is back to its starting value; a run reads it again."));
    }

    /** The install or update setup started last, until the next one; null before any. */
    private static final AtomicReference<CompletableFuture<GameInstall.Result>> INSTALLING = new AtomicReference<>();

    /** Installs on their own daemon thread: one waiting minutes on a download never holds up launch_game. */
    private static final Executor INSTALLS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sdk-install-game");
        t.setDaemon(true);
        return t;
    });

    /** What the last install said while it runs; its result once done. */
    private static final AtomicReference<String> INSTALL_LINE = new AtomicReference<>();

    static AgentReply readiness(AgentContext context) {
        LaunchSpec spec = launchSpec(context);
        if (spec == null) return AgentReply.refused(NOTHING_LAUNCHED);
        // The token reaches the launchers' probes and adb: held to the plain ids set_launch_target takes.
        String unsafe = ASSISTANT_KINDS.contains(spec.kind()) ? unsafe(spec) : null;
        if (unsafe != null) return AgentReply.refused(unsafe);
        // Readiness reads what is installed; it installs nothing, so no signer is pinned.
        GameInstall game = GameInstall.of(spec, ApkDownload.acknowledged(), "");
        GameReadiness readiness = game.readiness();
        StringBuilder out = new StringBuilder(spec.describe() + ": " + readiness.state().displayName()
                + (readiness.reason().isBlank() ? "." : " — " + readiness.reason()));
        if (game instanceof GameInstall.None) {
            out.append("\nBotMaker installs no ").append(spec.kind().displayName()).append(" game.");
        } else {
            out.append("\nInstalls from ").append(game.source()).append('.');
        }
        CompletableFuture<GameInstall.Result> last = INSTALLING.get();
        if (last != null) {
            out.append(last.isDone() ? "\nLast install: " : "\nInstalling now: ").append(INSTALL_LINE.get());
        }
        return AgentReply.text(out.toString());
    }

    /**
     * install_game and update_game: started in the background, since a download or the user's press in a launcher
     * takes minutes; readiness says how it went. A file is one the user named: only an app file, added to the APK
     * library and installed.
     */
    static AgentReply install(String file, boolean update, AgentContext context) {
        LaunchSpec spec = launchSpec(context);
        if (spec == null) return AgentReply.refused(NOTHING_LAUNCHED);
        String unsafe = ASSISTANT_KINDS.contains(spec.kind()) ? unsafe(spec) : spec.describe()
                + " is a command line or an executable: BotMaker installs nothing for it.";
        if (unsafe != null) return AgentReply.refused(unsafe);
        // Only the key the bot's map was made on, or one rotated from it, is installed (2026-12-11).
        String signer;
        try {
            signer = FxCall.call(() -> MappedOn.signer(context.services(), spec.emulatorPackage()));
        } catch (IllegalStateException unread) {
            return AgentReply.refused(unread.getMessage());
        }
        GameInstall game = GameInstall.of(spec, ApkDownload.acknowledged(), signer);
        if (game instanceof GameInstall.None) {
            return AgentReply.refused("BotMaker installs no " + spec.kind().displayName() + " game: install it in its "
                    + "launcher.");
        }
        Path app = null;
        if (file != null && !file.isBlank()) {
            if (!(game instanceof AndroidInstall)) {
                return AgentReply.refused("A file installs an Android game only; " + spec.describe() + " comes from "
                        + game.source() + ".");
            }
            try {
                app = Path.of(file.strip());
            } catch (InvalidPathException e) {
                return AgentReply.refused(file + " is no path on this computer.");
            }
            String name = app.getFileName() == null ? "" : app.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!Files.isRegularFile(app) || !(name.endsWith(".apk") || name.endsWith(".xapk")
                    || name.endsWith(".apks"))) {
                return AgentReply.refused(file + " is no .apk, .xapk or .apks file on this computer.");
            }
        }
        Path named = app;
        String doing = (update ? "Updating " : "Installing ") + spec.describe();
        Consumer<String> progress = INSTALL_LINE::set;
        CompletableFuture<GameInstall.Result> started;
        // Checked and started as one: two calls at once start one install, never two in a row.
        synchronized (INSTALLING) {
            CompletableFuture<GameInstall.Result> running = INSTALLING.get();
            if (running != null && !running.isDone()) {
                return AgentReply.text("An install is still running: " + INSTALL_LINE.get() + " setup's readiness "
                        + "says when it ends.");
            }
            INSTALL_LINE.set(doing + "…");
            // The result line is written before the future completes, so a done future always has it.
            started = CompletableFuture.supplyAsync(() -> {
                try {
                    GameInstall.Result result = setUpAfter(named != null
                            ? ((AndroidInstall) game).fromFile(named, progress)
                            : update ? game.update(progress) : game.install(progress), spec, context, progress);
                    INSTALL_LINE.set(result.outcome().displayName() + ": " + result.message());
                    return result;
                } catch (RuntimeException e) {
                    INSTALL_LINE.set(doing + " failed: " + e);
                    throw e;
                }
            }, INSTALLS);
            INSTALLING.set(started);
        }
        try {
            GameInstall.Result result = started.get(20, TimeUnit.SECONDS);
            return result.outcome().done() || result.outcome() == GameInstall.Outcome.WAITING_FOR_USER
                    ? AgentReply.text(result.outcome().displayName() + ": " + result.message())
                    : AgentReply.refused(result.message());
        } catch (TimeoutException slow) {
            return AgentReply.text(doing + " from " + game.source() + " in the background: " + INSTALL_LINE.get()
                    + " setup's readiness says when it ends.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return AgentReply.text(doing + " in the background.");
        } catch (ExecutionException e) {
            return AgentReply.refused(doing + " failed: " + e.getCause());
        }
    }

    /**
     * {@code installed}, followed by the game's setup layer when it installed an Android game of a bot mapped on a
     * reference device whose map marks a ready screen (2026-12-07): the setup is walked and kept at once, so the first
     * run does not download the game's content again.
     */
    private static GameInstall.Result setUpAfter(GameInstall.Result installed, LaunchSpec spec, AgentContext context,
                                                 Consumer<String> progress) {
        if (installed.outcome() != GameInstall.Outcome.INSTALLED && installed.outcome() != GameInstall.Outcome.UPDATED
                || spec.kind() != LaunchKind.EMULATOR_APP) {
            return installed;
        }
        Optional<ReferenceDevice> recipe = FxCall.call(() -> ScreenSize.playsOn(context.services()));
        boolean ready = FxCall.call(() -> ScreenMapRead.shape(context.services()).ready().isPresent());
        if (recipe.isEmpty() || !ready) return installed;
        String setUp;
        try {
            setUp = SetupLayers.rebuild(context.services(), spec, recipe.get(), progress).words();
        } catch (RuntimeException e) {
            // The install stands whatever the setup does.
            setUp = "The game was not set up: " + e.getMessage();
        }
        return new GameInstall.Result(installed.outcome(), installed.message() + " " + setUp);
    }

    /** rebuild_setup_layer: the game set up again on its reference device, in the background as an install is. */
    static AgentReply rebuildSetupLayer(AgentContext context) {
        LaunchSpec spec = launchSpec(context);
        if (spec == null) return AgentReply.refused(NOTHING_LAUNCHED);
        Optional<ReferenceDevice> recipe = FxCall.call(() -> ScreenSize.playsOn(context.services()));
        if (spec.kind() != LaunchKind.EMULATOR_APP || recipe.isEmpty()) {
            return AgentReply.refused("Only an Android game of a bot mapped on a reference device gets a setup layer.");
        }
        synchronized (INSTALLING) {
            CompletableFuture<GameInstall.Result> running = INSTALLING.get();
            if (running != null && !running.isDone()) {
                return AgentReply.text("An install is still running: " + INSTALL_LINE.get() + " setup's readiness "
                        + "says when it ends.");
            }
            INSTALL_LINE.set("Setting " + spec.describe() + " up on the reference device…");
            INSTALLING.set(CompletableFuture.supplyAsync(() -> rebuilt(spec.describe(), INSTALL_LINE::set,
                    () -> SetupLayers.rebuild(context.services(), spec, recipe.get(), INSTALL_LINE::set)), INSTALLS));
        }
        return AgentReply.text("Setting the game up on the reference device in the background (up to "
                + SetupLayers.WALK_WAIT.toMinutes() + " minutes of walking, plus its boot): setup's readiness says how "
                + "it went.");
    }

    /** How {@code rebuild}, {@code game}'s setup, went: its last words said to {@code line}, a failure's too. */
    static GameInstall.Result rebuilt(String game, Consumer<String> line, Supplier<SetupLayers.Verdict> rebuild) {
        try {
            SetupLayers.Verdict verdict = rebuild.get();
            line.accept(verdict.words());
            return new GameInstall.Result(verdict instanceof SetupLayers.Saved ? GameInstall.Outcome.INSTALLED
                    : GameInstall.Outcome.FAILED, verdict.words());
        } catch (RuntimeException e) {
            line.accept("Setting " + game + " up on the reference device failed: " + e);
            throw e;
        }
    }

    private static final String NOTHING_LAUNCHED = "The bot launches nothing on this computer. list_games and "
            + "setup's set_launch_target pick what it starts.";

    private static LaunchSpec launchSpec(AgentContext context) {
        String current = FxCall.call(() -> LaunchTargetValue.played(context.services()));
        return current == null ? null : LaunchSpec.parse(current);
    }

    /** Reads this PC's emulators and the SDK's values of this PC: slow, and never a write. */
    static AgentReply configuration(Configuration of, AgentContext context) {
        if (of.instance() == null || of.instance().isBlank()) return AgentReply.refused("Name an instance.");
        String reference = of.instance().strip();
        List<EmulatorsModel.InstanceRow> rows = EmulatorsModel.named(
                EmulatorsModel.Source.live(context.services()), reference);
        String said = ConfigurationSaid.said(rows, reference);
        return rows.isEmpty() ? AgentReply.refused(said) : AgentReply.text(said);
    }

    /** The capture source, the launch target and every setting, in one answer. */
    static AgentReply read(AgentContext context) {
        CaptureSource source = FxCall.call(() -> CaptureValue.current(context.services()));
        String looks = "Looks at: " + (source == null ? "nothing BotMaker can read in Sdk.captureSource: the whole "
                + "desktop, or what the code says." : CaptureLabels.longLabel(source) + ".");
        String current = LaunchTargetValue.current(context.services());
        String launches = "Launches: " + (current == null ? "nothing; the bot runs against what is already open."
                : current + " — " + LaunchSpec.describe(current) + ".");
        return AgentReply.text(looks + "\n" + launches + "\nSettings:\n" + settings(context));
    }

    static AgentReply setCaptureSource(SetCaptureSource title, AgentContext context) {
        if (title.window() == null || title.window().isBlank()) return AgentReply.refused("Name a window.");
        // The bot's capture setting is what this writes: with no bot, say so before looking for the window.
        Optional<String> noBot = context.services() == null ? Optional.empty() : noBot(context.services());
        if (noBot.isPresent()) return AgentReply.refused(noBot.get());
        PrivateSession display = liveDisplay(context.services());
        // The game's private display first: it holds the game, and the desktop may show a copy of its title.
        Optional<CaptureSource> window = display == null ? CaptureValue.windowTitled(title.window())
                : CaptureValue.windowTitled(title.window(), display.controller());
        if (window.isEmpty() && display != null) {
            // A run looks inside the display: a desktop window of that title is not one it would find.
            return AgentReply.refused("No window \"" + title.window().trim() + "\" is open in the private display "
                    + display.displayName() + ", where the game runs: list_windows lists the ones there.");
        }
        if (window.isEmpty()) {
            return AgentReply.refused("No open window \"" + title.window().trim() + "\" has a window class to find it "
                    + "by: list_windows lists the ones that do.");
        }
        String refused = FxCall.call(() -> CaptureValue.write(context.services(), window.get()).orElse(null));
        return refused == null ? AgentReply.text("The bot now looks at " + CaptureLabels.longLabel(window.get()) + ".")
                : AgentReply.refused(refused);
    }

    static AgentReply listWindows(AssistantTool.None none, AgentContext context) {
        List<GenericWindow> found;
        try {
            found = NativeControllerFactory.get().getAllWindows();
        } catch (RuntimeException | LinkageError e) {
            return AgentReply.refused("The open windows cannot be listed here: " + e.getMessage());
        }
        List<String> desktop = windowLines(found);
        // The game runs in a private display: its windows are there, not on the desktop (2026-10-30, Balatro).
        PrivateSession display = liveDisplay(context.services());
        if (display != null) {
            List<GenericWindow> inside;
            try {
                inside = display.controller().getAllWindows();
            } catch (RuntimeException | LinkageError e) {
                inside = List.of();
            }
            List<String> lines = new ArrayList<>();
            lines.add("In the private display " + display.displayName() + ", where the game runs:");
            List<String> game = windowLines(inside);
            lines.addAll(game.isEmpty() ? List.of("  no named window yet") : game.stream().map(l -> "  " + l).toList());
            lines.add("On your desktop:");
            lines.addAll(desktop.isEmpty() ? List.of("  no named window") : desktop.stream().map(l -> "  " + l).toList());
            return AgentReply.text(String.join("\n", lines));
        }
        return AgentReply.text(desktop.isEmpty() ? "No named window is open." : String.join("\n", desktop));
    }

    /** One line per title, with the class the bot would find it by; BotMaker's own windows are never the game. */
    private static List<String> windowLines(List<GenericWindow> found) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> lines = new ArrayList<>();
        for (GenericWindow window : OpenWindows.pickable(found)) {
            String title = window.getTitle();
            if (!seen.add(title)) continue;
            Rectangle r = window.getRect();
            lines.add("\"" + title + "\" class " + (window.getWindowClass() == null ? "unknown (cannot be picked)"
                    : window.getWindowClass()) + (r == null ? "" : ", " + r.width + "×" + r.height + " at " + r.x
                    + "," + r.y));
        }
        return lines;
    }

    /**
     * The private display the game runs in, when the settings say one and it is up; null otherwise, and with no bot
     * open, whose services refuse a bot's folder (2026-11-10): the desktop's windows need none.
     */
    static PrivateSession liveDisplay(StudioServices services) {
        if (services == null || noBot(services).isPresent() || services.resourcesDir() == null) return null;
        BotSettings settings = FxCall.call(() -> SettingsValue.current(services));
        if (settings.where() != BotSettings.Where.PRIVATE_DISPLAY) return null;
        try {
            return SessionHandoff.rejoin(services,
                    BackgroundLauncher.forProject(ResourceMove.resourcesRoot(services.resourcesDir())));
        } catch (RuntimeException | LinkageError noDisplay) {
            return null;    // the desktop's windows are still listed
        }
    }

    /**
     * Why there is no bot here, when the services say so: the core's with no bot open refuse a bot's folder with the
     * sentence the assistant should get ({@code open_project}); empty with a bot open.
     */
    static Optional<String> noBot(StudioServices services) {
        try {
            services.resourcesDir();
            return Optional.empty();
        } catch (IllegalStateException noBot) {
            return Optional.of(noBot.getMessage());
        }
    }

    /** One line a setting, its id, value and label, then the choices the choice settings take. */
    private static String settings(AgentContext context) {
        BotSettings settings = FxCall.call(() -> SettingsValue.current(context.services()));
        List<String> lines = new ArrayList<>();
        for (Setting setting : Setting.values()) {
            lines.add(setting.id() + " = " + setting.read(settings) + " — " + setting.displayName());
        }
        lines.add("run_the_game_in is one of " + ids(BotSettings.Where.values(), BotSettings.Where::id)
                + "; input_backend one of " + ids(BotSettings.InputBackend.values(), BotSettings.InputBackend::id)
                + "; display_backend one of " + ids(BotSettings.DisplayBackend.values(),
                BotSettings.DisplayBackend::id) + ". take_over only applies to my-desktop.");
        return String.join("\n", lines);
    }

    static AgentReply setSetting(SetSetting change, AgentContext context) {
        StudioServices services = context.services();
        return FxCall.call(() -> {
            // One method of Sdk.java or parameter of the Settings group, written first when the project lacks it.
            BotSettings before = SettingsValue.current(services);
            BotSettings after;
            try {
                after = change.setting().write(before, change.value());
            } catch (IllegalArgumentException e) {
                return AgentReply.refused(change.setting().id() + ": " + e.getMessage());
            }
            if (after.equals(before)) {
                return AgentReply.text(change.setting().id() + " is already " + change.setting().read(after) + ".");
            }
            Optional<String> refused = SettingsValue.write(services, before, after);
            if (refused.isPresent()) return AgentReply.refused(refused.get());
            String where = SettingParams.ALL.stream()
                    .filter(field -> !Objects.equals(field.read().apply(before), field.read().apply(after)))
                    .map(SettingsValue::named).collect(Collectors.joining(", "));
            return AgentReply.text(change.setting().id() + " is now " + change.setting().read(after) + " in "
                    + where + ".");
        });
    }

    /**
     * set_screen_size: {@code Sdk.screen()} set, the pictures cut at the old size marked as such
     * ({@link ScreenSize#change}). Areas and spots are measured from their anchor picture, so they follow it.
     */
    /** Sdk.java is the plugin's, read-only on the canvas: its renderer changes here, as the screen size does. */
    static AgentReply setRenderer(Renderer renderer, AgentContext context) {
        if (renderer == null || renderer == Renderer.UNKNOWN) return AgentReply.refused("A renderer is fast or exact.");
        return FxCall.call(() -> {
            ManagedHandle<Renderer> handle = ManagedHandle.of(SdkValues.RENDERER);
            if (handle.read(context.services()).filter(renderer::equals).isPresent()) {
                return AgentReply.text("Sdk.renderer() is already " + renderer.displayName() + ".");
            }
            Optional<String> refused = handle.write(context.services(), renderer);
            if (refused.isPresent()) return AgentReply.refused(refused.get());
            return AgentReply.text("Sdk.renderer() is now " + renderer.displayName() + ": captures and runs boot "
                    + "its own reference AVD, whose game and setup layer readiness says.");
        });
    }

    /** Sdk.java is the plugin's: its reference version changes here, to one this BotMaker builds. */
    static AgentReply setReferenceDevice(ReferenceVersion reference, AgentContext context) {
        if (reference == null || reference == ReferenceVersion.UNKNOWN
                || reference != ReferenceVersion.NONE && BotReference.recipeOf(reference).isEmpty()) {
            return AgentReply.refused("none, or a reference device this BotMaker builds: "
                    + Arrays.stream(ReferenceVersion.values())
                    .filter(version -> BotReference.recipeOf(version).isPresent())
                    .map(version -> version.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "))
                    + ".");
        }
        return FxCall.call(() -> {
            ManagedHandle<ReferenceVersion> handle = ManagedHandle.of(SdkValues.REFERENCE_DEVICE);
            if (handle.read(context.services()).filter(reference::equals).isPresent()) {
                return AgentReply.text("Sdk.referenceDevice() is already " + reference.displayName() + ".");
            }
            Optional<String> refused = handle.write(context.services(), reference);
            if (refused.isPresent()) return AgentReply.refused(refused.get());
            if (reference == ReferenceVersion.NONE) {
                return AgentReply.text("Sdk.referenceDevice() names none now: the bot is mapped and runs on the device "
                        + "it is set to, as that is.");
            }
            return AgentReply.text("Sdk.referenceDevice() is now " + reference.displayName() + ": captures and runs "
                    + "boot its AVD, and kept_devices lists the kept devices it plays on.");
        });
    }

    /** The bot's guard words with {@code words} after them: added alone, so no assistant takes a guard away. */
    static AgentReply addGuardWords(List<String> words, AgentContext context) {
        List<String> asked = words == null ? List.of()
                : words.stream().filter(Objects::nonNull).map(String::strip).filter(word -> !word.isEmpty()).toList();
        if (asked.isEmpty()) return AgentReply.refused("Name at least one word.");
        return FxCall.call(() -> {
            ManagedHandle<List<String>> handle = ManagedHandle.of(SdkValues.GUARD_WORDS);
            Optional<ValueContext> value = handle.openOrCreate(context.services());
            Optional<List<String>> before = value.flatMap(handle::read);
            // Never written over a list that cannot be read: its words would be lost.
            if (before.isEmpty()) return AgentReply.refused("Sdk.guardWords() isn't a list of words this tool reads.");
            List<String> after = withWords(before.get(), asked);
            if (!after.equals(before.get())) {
                Optional<String> refused = handle.write(context.services(), after);
                if (refused.isPresent()) return AgentReply.refused(refused.get());
            }
            return AgentReply.text("Sdk.guardWords(): " + String.join(", ", after) + ".");
        });
    }

    /** {@code before}, then each of {@code added} it lacks in any case. */
    static List<String> withWords(List<String> before, List<String> added) {
        List<String> all = new ArrayList<>(before);
        for (String word : added) {
            if (all.stream().noneMatch(word::equalsIgnoreCase)) all.add(word);
        }
        return List.copyOf(all);
    }

    static AgentReply setKeepsState(boolean keeps, AgentContext context) {
        return FxCall.call(() -> {
            ManagedHandle<Boolean> handle = ManagedHandle.of(SdkValues.KEEPS_STATE);
            if (handle.read(context.services()).orElse(SdkValues.KEEPS_STATE.initial()) == keeps) {
                return AgentReply.text("Sdk.keepsState() is already " + keeps + ".");
            }
            Optional<String> refused = handle.write(context.services(), keeps);
            if (refused.isPresent()) return AgentReply.refused(refused.get());
            if (keeps && ScreenSize.playsOn(context.services()).isEmpty()) {
                return AgentReply.text("Sdk.keepsState() is now true, but the bot names no reference device, so its"
                        + " runs play anywhere as before: kept devices are copies of a reference device.");
            }
            return AgentReply.text("Sdk.keepsState() is now " + keeps + (keeps
                    ? ": each run plays on a kept device of the reference device, its saves kept; kept_devices lists"
                    + " them, new_kept_device makes one."
                    : ": each run plays on a read-only copy of the reference device, its saves gone at its end."));
        });
    }

    static AgentReply setScreenSize(SetScreenSize change, AgentContext context) {
        if (change.width() <= 0 || change.height() <= 0) {
            return AgentReply.refused("A screen size is a width and a height above 0.");
        }
        Size size = new Size(change.width(), change.height());
        return FxCall.call(() -> {
            ScreenSize.Changed changed;
            try {
                changed = ScreenSize.change(context.services(), size);
            } catch (IllegalArgumentException | IllegalStateException refused) {
                return AgentReply.refused(refused.getMessage());
            }
            if (changed.before().filter(size::equals).isPresent()) {
                return AgentReply.text("The bot's screen size is already " + size + ".");
            }
            List<String> lines = new ArrayList<>(List.of("The bot's screen size is now " + size
                    + " in Sdk.screen(); its private display is made at it, and a run brings the game to it."));
            changed.before().ifPresent(old -> lines.add("Pictures and digits cut at " + old + " are written .in("
                    + old + ") and scaled; recut them for exact matches. Areas and spots follow their anchor"
                    + " picture."));
            if (!changed.unmarked().isEmpty()) {
                lines.add("Written by hand, left as they are: " + String.join(", ", changed.unmarked()));
            }
            return AgentReply.text(String.join("\n", lines));
        });
    }

    static AgentReply listEmulators(AssistantTool.None none, AgentContext context) {
        EmulatorInstanceScanner.Scan scan = new EmulatorInstanceScanner().scan();
        if (scan.instances().isEmpty()) {
            List<String> lines = new ArrayList<>(List.of("No emulator is set up:"));
            for (PlatformStatus status : scan.statuses()) lines.add("• " + status.statusLine());
            return AgentReply.text(String.join("\n", lines));
        }
        List<String> lines = new ArrayList<>();
        for (EmulatorInstance instance : scan.instances()) {
            EmulatorLiveness liveness = EmulatorLiveness.check(instance, scan.instances());
            String problem = liveness.problem(instance);
            // A phone by its serial, which stays put, with the model it shows once USB debugging is allowed.
            String named = instance.reference().equals(instance.name()) ? "" : " (" + instance.name() + ")";
            lines.add("\"" + instance.reference() + "\"" + named + " — " + instance.brand() + ", " + liveness.label()
                    + (problem == null ? "" : " (" + problem + ")"));
        }
        return AgentReply.text(String.join("\n", lines));
    }

    static AgentReply useEmulator(UseEmulator use, AgentContext context) {
        if (use.name() == null || use.name().isBlank()) return AgentReply.refused("Name an emulator.");
        String name = use.name().trim();
        List<EmulatorInstance> instances = new EmulatorInstanceScanner().scan().instances();
        // Saved by its reference (a phone's serial), found by that or by the name it shows.
        Optional<String> known = instances.stream()
                .filter(i -> i.reference().equalsIgnoreCase(name) || i.name().equalsIgnoreCase(name))
                .map(EmulatorInstance::reference).findFirst();
        if (known.isEmpty()) {
            return AgentReply.refused("No emulator called \"" + name + "\"; there are "
                    + instances.stream().map(EmulatorInstance::reference).toList() + ".");
        }
        String app = use.app() == null || use.app().isBlank() ? null : use.app().trim();
        String target = app == null ? null : "emu-app:" + app + "@" + known.get();
        if (target != null) {
            LaunchSpec spec = LaunchSpec.parse(target);
            String unsafe = spec == null ? "\"" + app + "\" is not an app's package." : unsafe(spec);
            if (unsafe != null) return AgentReply.refused(unsafe);
        }
        String refused = FxCall.call(() -> {
            String why = CaptureValue.write(context.services(), CaptureSource.emulator(known.get()))
                    .orElse(null);
            if (why == null && target != null) why = LaunchTargetValue.set(context.services(), target).orElse(null);
            return why;
        });
        if (refused != null) return AgentReply.refused(refused);
        return AgentReply.text("The bot now looks at " + known.get() + (target == null ? "."
                : ", and this computer launches " + app + " on it when the bot starts."));
    }

    static AgentReply setLaunchTarget(SetLaunchTarget target, AgentContext context) {
        LaunchSpec spec = LaunchSpec.parse(target.target());
        if (spec == null || !ASSISTANT_KINDS.contains(spec.kind())) {
            return AgentReply.refused("\"" + target.target() + "\" is not a launch target the assistant may set: it "
                    + "is kind:value, the kind one of " + ASSISTANT_KINDS.stream().map(LaunchKind::id).toList()
                    + ". A command line or an executable is set by you, in the launch chooser.");
        }
        String unsafe = unsafe(spec);
        if (unsafe != null) return AgentReply.refused(unsafe);
        String refused = FxCall.call(() -> LaunchTargetValue.set(context.services(), spec.spec()).orElse(null));
        if (refused != null) return AgentReply.refused(refused);
        return AgentReply.text("This computer now launches " + spec.describe() + " when the bot starts.");
    }

    static AgentReply listGames(AssistantTool.None none, AgentContext context) {
        List<GameCatalog.Section> sections = GameCatalog.scan();
        List<String> lines = new ArrayList<>();
        for (GameCatalog.Section section : sections) {
            // Folded sections are every other app in the menu: not games, and setup's set_launch_target takes no
            // desktop entry anyway.
            if (section.folded() || section.items().isEmpty()) continue;
            lines.add(section.title() + (section.stopped() ? " (not running)" : "") + ":");
            for (GameCatalog.Item item : section.items()) {
                LaunchSpec spec = LaunchSpec.parse(item.spec());
                boolean settable = spec != null && ASSISTANT_KINDS.contains(spec.kind());
                lines.add("  " + item.name() + " — " + item.spec() + (settable ? "" : " (set by you, in the chooser)"));
            }
        }
        return AgentReply.text(lines.isEmpty() ? "No launcher on this computer lists a game." : String.join("\n", lines));
    }

    static AgentReply launchGame(Launch launch, AgentContext context) {
        StudioServices services = context.services();
        String current = FxCall.call(() -> LaunchTargetValue.played(services));
        if (current == null) {
            return AgentReply.refused("The bot launches nothing on this computer. list_games and setup's "
                    + "set_launch_target pick what it starts.");
        }
        BotSettings settings = FxCall.call(() -> SettingsValue.current(services));
        if (settings.where() == BotSettings.Where.VM) {
            return AgentReply.refused("The game runs in a game VM: a run starts it there, and a game on this desktop "
                    + "would not be the one the bot sees. run_bot launches it; setup's set_setting run_the_game_in "
                    + "my-desktop launches it here.");
        }
        LaunchSpec spec = LaunchSpec.parse(current);
        if (spec == null) return AgentReply.refused("\"" + current + "\" is not a launch target BotMaker reads.");
        // Before unsafe, which calls a Waydroid it cannot discover "not set up" when the check knows why.
        Optional<String> stopped = ChecksTools.stoppingLaunch(spec);
        if (stopped.isPresent()) return AgentReply.refused(stopped.get());
        // The same line setup's set_launch_target draws: a command line or an executable the user set runs on their Run,
        // never because text read off a screen asked the assistant to start it now.
        String unsafe = ASSISTANT_KINDS.contains(spec.kind()) ? unsafe(spec) : spec.describe() + " is a command "
                + "line or an executable: it starts when you run the bot, not from the assistant.";
        if (unsafe != null) return AgentReply.refused(unsafe);
        // As ▶ Launch asks first: a game not there, a launcher signed out or a download running is said with its fix.
        // A game running already is past all of them.
        GameReadiness readiness = Launcher.isRunning(spec) ? GameReadiness.ready() : GameReadiness.of(spec);
        switch (readiness.state()) {
            case NOT_INSTALLED -> {
                return AgentReply.refused(readiness.reason() + " setup's install_game installs it.");
            }
            case SIGNED_OUT -> {
                return AgentReply.refused(readiness.reason() + " The user signs in; then launch_game again.");
            }
            case PAGE_GONE -> {
                return AgentReply.refused(readiness.reason() + " The user picks it in the Game window.");
            }
            case UPDATING -> {
                return AgentReply.refused(readiness.reason() + " launch_game again once it is done; setup's readiness "
                        + "says when.");
            }
            default -> { }
        }
        if (QuickLaunch.usesBackgroundSession(spec, settings.where() == BotSettings.Where.PRIVATE_DISPLAY)) {
            return launchPrivately(spec, launch, services);
        }
        CaptureSource source = FxCall.call(() -> CaptureValue.current(services));
        boolean watched = source != null && source.hasWindowIdentity();
        if (Launcher.isRunning(spec)) {
            return AgentReply.text(spec.describe() + " is running already" + (watched && !source.isPresent()
                    ? ", but the window the bot looks at (" + CaptureLabels.longLabel(source) + ") is not open." : "."));
        }
        // On this desktop: a run must not join a private display an earlier launch offered.
        FxCall.call(() -> {
            SessionHandoff.offer(services, null, null);
            return null;
        });
        // Off this thread: a cold emulator app is minutes of start, and the call answers within MAX_LAUNCH_WAIT.
        // Waydroid renders at the bot's screen size, set before a cold start (as ▶ Launch does).
        Optional<Size> screen = FxCall.call(() -> ScreenSize.read(services));
        CompletableFuture<Void> started = CompletableFuture.runAsync(() -> {
            screen.ifPresent(size -> LaunchPreparation.prepare(spec, size.width(), size.height()));
            // Google's account picker, should the game open it, answered with the instance's default account
            QuickLaunch.startHere(spec, services, words -> { }, services.log()::info);
        }, LAUNCHING);
        int wait = launch.seconds() == null ? 0 : Math.min(Math.max(launch.seconds(), 0), MAX_LAUNCH_WAIT);
        long until = System.nanoTime() + Math.max(wait, 2) * 1_000_000_000L;
        while (System.nanoTime() < until) {
            if (started.isCompletedExceptionally()) {
                Throwable why = started.handle((ok, e) -> e.getCause() == null ? e : e.getCause()).join();
                return AgentReply.refused(spec.describe() + " could not be launched: " + why.getMessage());
            }
            if (wait > 0 && watched && source.isPresent()) {
                return AgentReply.text("Launched " + spec.describe() + "; " + CaptureLabels.longLabel(source)
                        + " is open.");
            }
            if (wait == 0 && started.isDone()) break;
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (wait == 0 || !watched) {
            return AgentReply.text((started.isDone() ? "Launched " : "Launching ") + spec.describe() + ".");
        }
        return AgentReply.text((started.isDone() ? "Launched " : "Still launching ") + spec.describe() + ", but after "
                + wait + "s the window the bot looks at (" + CaptureLabels.longLabel(source) + ") is not open yet. "
                + "list_windows shows what is.");
    }

    /**
     * launch_game when the game runs in a private display: brought up there as ▶ Launch does, so the look tools
     * read it and the next run joins it rather than launching a second copy (2026-10-13). A display already up
     * answers that it is.
     */
    private static AgentReply launchPrivately(LaunchSpec spec, Launch launch, StudioServices services) {
        if (services.resourcesDir() == null) return AgentReply.refused(Frames.noProject());
        BackgroundLauncher launcher = BackgroundLauncher.forProject(ResourceMove.resourcesRoot(services.resourcesDir()));
        PrivateSession live = SessionHandoff.rejoin(services, launcher);
        String replaced = "";
        if (live != null && FxCall.call(() -> SessionHandoff.runsOther(services, spec))) {
            // The bot's target changed since the display came up: the game there is not the one asked for.
            replaced = "Closed the private display " + live.displayName() + ", which ran the bot's earlier target. ";
            launcher.stop();
            FxCall.call(() -> {
                SessionHandoff.offer(services, null, null);
                return null;
            });
        } else if (live != null && QuickLaunch.gameStopped(spec)) {
            // A translator's Fix stops the session and the display outlives it, or the app was stopped and its window
            // went: no game is on it any more (a force-stopped Sword x Staff left nothing to capture, 2026-11-02).
            replaced = "Closed the private display " + live.displayName() + ", whose game had stopped. ";
            launcher.stop();
            FxCall.call(() -> {
                SessionHandoff.offer(services, null, null);
                return null;
            });
        } else if (live != null) {
            return AgentReply.text(spec.describe() + " is running already in the private display "
                    + live.displayName() + ".");
        }
        Optional<CompletableFuture<String>> starting = bringUp(answer -> FxCall.call(() -> {
            QuickLaunch.launchPrivately(spec, services, answer);
            return null;
        }));
        if (starting.isEmpty()) {
            return AgentReply.text("A private display is still coming up for " + spec.describe()
                    + ": screenshot shows it once it is.");
        }
        CompletableFuture<String> done = starting.get();
        int wait = launch.seconds() == null ? 0 : Math.min(Math.max(launch.seconds(), 0), MAX_LAUNCH_WAIT);
        try {
            // The waiting said as waiting, and the note on why a private display is not resized left to the windows
            // that show one: an assistant drags nothing.
            String up = ToolTiming.timed(ToolTiming.Phase.WAIT, () -> done.get(Math.max(wait, 2), TimeUnit.SECONDS));
            return AgentReply.text(replaced + up.replace(" " + SessionBackends.FIXED_SIZE_NOTE, ""));
        } catch (ExecutionException refused) {
            Throwable why = refused.getCause();
            return AgentReply.refused(replaced + spec.describe() + " could not be launched: "
                    + Objects.requireNonNullElse(why.getMessage(), why.toString()));
        } catch (TimeoutException slow) {
            return AgentReply.text(replaced + "Bringing up a private display and launching " + spec.describe() + " in it. "
                    + (wait > 0 ? "It is not up after " + wait + "s; " : "")
                    + "screenshot shows it once it is.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return AgentReply.text("Launching " + spec.describe() + " in a private display.");
        } catch (Exception unexpected) {
            return AgentReply.refused(spec.describe() + " could not be launched: " + unexpected.getMessage());
        }
    }

    /**
     * What {@code launch} says of the display it brings up, once it does: its message, or the failure it answers with.
     * Empty, and nothing launched, while another is still coming up: the session is held only once the game's window is
     * up, and until then a second call would start a second one.
     */
    static Optional<CompletableFuture<String>> bringUp(Consumer<BiConsumer<Boolean, String>> launch) {
        CompletableFuture<String> done = new CompletableFuture<>();
        if (!STARTING.compareAndSet(null, done)) return Optional.empty();
        done.whenComplete((message, why) -> STARTING.compareAndSet(done, null));
        try {
            launch.accept((ok, message) -> {
                if (ok) done.complete(message);
                else done.completeExceptionally(new IllegalStateException(message));
            });
        } catch (RuntimeException | Error failed) {
            // Never left coming up: every later launch would wait on a display that is not.
            done.completeExceptionally(failed);
        }
        return Optional.of(done);
    }

    /** The private display launch_game is bringing up, until it is held or refused; null when none. */
    private static final AtomicReference<CompletableFuture<String>> STARTING = new AtomicReference<>();

    /** One launch at a time, on a daemon thread, so a slow one never holds the assistant's call. */
    private static final java.util.concurrent.Executor LAUNCHING = java.util.concurrent.Executors
            .newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "sdk-launch-game");
                t.setDaemon(true);
                return t;
            });

    /**
     * The launch kinds the assistant may set: each names an entry a launcher already knows. Not {@code cli:} or
     * {@code exe:} — those run whatever they say on the next Run, and the assistant reads text off the game's
     * screen, so a line there could have it plant a command. The user sets those in the launch chooser. Lutris, Linux's
     * launcher since 2026-10-29, was missing: list_games named Ubisoft Connect {@code lutris:2}, which this refused.
     */
    static final Set<LaunchKind> ASSISTANT_KINDS = Set.of(LaunchKind.STEAM, LaunchKind.LUTRIS, LaunchKind.EPIC,
            LaunchKind.HEROIC, LaunchKind.FAUGUS, LaunchKind.EMULATOR_APP);

    /** An Android package: dot-separated Java-like names, at least two. */
    static final java.util.regex.Pattern PACKAGE =
            java.util.regex.Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");

    /**
     * A launcher's own id for a game: no character a command line gives a meaning to, and a letter or digit
     * first, so it is never read as an option ({@code -…}).
     */
    private static final java.util.regex.Pattern PLAIN = java.util.regex.Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    /**
     * Why {@code spec} may not be kept as the assistant wrote it, or null: its token reaches a launcher's
     * command line or an {@code adb shell}, so only plain ids pass.
     */
    static String unsafe(LaunchSpec spec) {
        if (spec.kind() == LaunchKind.EMULATOR_APP) {
            String pkg = spec.emulatorPackage();
            String instance = spec.emulatorInstance();
            if (pkg == null || !PACKAGE.matcher(pkg).matches()) {
                return "\"" + pkg + "\" is not an app's package, like com.example.game.";
            }
            // The name may hold spaces ("Pixel 7"), so it is held to what the scan found, not to a pattern: a
            // reference (a phone's serial) or a name. None named plays where the run is placed (2026-11-27).
            if (instance != null && new EmulatorInstanceScanner().scan().instances().stream()
                    .noneMatch(i -> instance.equals(i.reference()) || instance.equals(i.name()))) {
                return "\"" + instance + "\" is not an emulator set up here; list_emulators names them.";
            }
            return null;
        }
        return PLAIN.matcher(spec.token()).matches() ? null
                : "\"" + spec.token() + "\" is not a " + spec.kind().displayName() + "'s id: letters, digits, '.', "
                        + "'_' and '-' only.";
    }

    private static int whole(String typed, int least) {
        try {
            int value = Integer.parseInt(typed);
            if (value < least) throw new IllegalArgumentException("it is " + least + " or more, not " + typed);
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("it is a whole number, not \"" + typed + "\"");
        }
    }

    private static double unit(String typed) {
        try {
            double value = Double.parseDouble(typed);
            if (!(value >= 0 && value <= 1)) throw new IllegalArgumentException("it is between 0 and 1, not " + typed);
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("it is a number between 0 and 1, not \"" + typed + "\"");
        }
    }

    private static boolean yes(String typed) {
        if (typed.equalsIgnoreCase("true")) return true;
        if (typed.equalsIgnoreCase("false")) return false;
        throw new IllegalArgumentException("it is true or false, not \"" + typed + "\"");
    }

    private static <E extends Enum<E>> E choice(E[] values, String typed, Function<E, String> id) {
        for (E value : values) {
            if (id.apply(value).equalsIgnoreCase(typed) || value.name().equalsIgnoreCase(typed)) return value;
        }
        throw new IllegalArgumentException("it is one of " + ids(values, id) + ", not \"" + typed + "\"");
    }

    private static <E> List<String> ids(E[] values, Function<E, String> id) {
        return Arrays.stream(values).map(id).map(s -> s.toLowerCase(Locale.ROOT)).toList();
    }
}
