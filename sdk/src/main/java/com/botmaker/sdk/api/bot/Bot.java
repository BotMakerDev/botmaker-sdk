// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;
import com.botmaker.bot.calls.Ending;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.sdk.internal.emulator.BotReference;
import com.botmaker.sdk.internal.emulator.GameSmoke;
import com.botmaker.sdk.internal.emulator.GameUpdate;
import com.botmaker.sdk.internal.emulator.GameVersions;
import com.botmaker.sdk.internal.emulator.KeptStart;
import com.botmaker.sdk.internal.emulator.LayerWatch;
import com.botmaker.sdk.internal.emulator.PlayServices;
import com.botmaker.sdk.internal.emulator.ReferencePc;
import com.botmaker.sdk.internal.emulator.SystemDialogs;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.internal.plan.RunGame;
import com.botmaker.sdk.internal.plan.SetupRun;
import com.botmaker.bot.params.ParamKey;
import com.botmaker.sdk.internal.bot.RestartCap;
import com.botmaker.sdk.internal.bot.RunDetails;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.config.GoogleReads;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.capture.AutoCapture.Decision.WatchLaunch;
import com.botmaker.sdk.internal.capture.AutoPicks;
import com.botmaker.sdk.internal.capture.LaunchWatch;
import com.botmaker.sdk.internal.capture.NamedWindow;
import com.botmaker.sdk.internal.bot.InstalledRun;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.internal.params.RunFacts;
import com.botmaker.sdk.internal.launch.LaunchTarget;
import com.botmaker.sdk.internal.launch.Target;
import com.botmaker.sdk.api.screens.Navigate;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.internal.screens.KeptLooks;
import com.botmaker.sdk.internal.screens.ParamTyping;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.UnknownPages;
import com.botmaker.sdk.internal.session.SessionBootstrap;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.sdk.internal.vision.BotScreen;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Bot lifecycle supervisor: the outermost loop that keeps a bot running through crashes and stuck states.
 *
 * <p>{@link #supervise} runs your bot body forever, and whenever it throws — a
 * {@link BotStuckException} from the {@link Watchdog}, or any other {@link RuntimeException} — catches it,
 * resets the watchdog and runs your recovery (typically {@code goHome()} then {@code startGame()}) to get
 * back to a known-good state before restarting. This is the "restart the bot on failure" machinery a game
 * bot needs; the body is the plan the runner picked, and the recovery hooks stay in editable user code.
 *
 * <p>{@link #run} also runs a start-up sequence <em>once</em> before the first loop pass — launch the
 * project's configured target, then the settings its map keeps ({@code Button.keeps}), then the walk to its home
 * screen — so a fresh launch actually opens the game and reaches a known screen instead of assuming it is already
 * running. A first launch leaves an already-open game alone; a recovery shuts a frozen one down first. The game itself
 * is set up once per version on the reference device, by {@code Sdk.setupPlan()} (2026-12-07), never by a run.
 *
 * <p>The bot ends when {@link #stop()} is called — from a {@code Custom} input that finds the game
 * cannot go on, or by the plan run once no goal of it comes due again. {@code stop()} unwinds the supervise loop
 * cleanly and {@code supervise} returns, rather than treating it as a crash to recover from.
 *
 * <p><b>Curated for the palette</b> (see the SDK plugin's {@code SdkPalette}): {@link #stop()} is offered, from anywhere in the call
 * stack. {@link #run} is offered inside {@code main} only: it <em>is</em> the bot, and it does not return. It
 * replaced {@code runFlow} on 2026-11-09, when flows were deleted.
 */
public class Bot {

    /**
     * For {@code extends Bot} alone — see {@link #run}. There is nothing to construct here and nothing to
     * override; the class is extendable so a bot's entry point can call {@code run(…)} unqualified, and so
     * that <em>this class is a bot's entry point</em> is a fact javac knows rather than a convention.
     */
    protected Bot() {}

    /**
     * Installs this bot's managed values (the SDK's {@code @SdkValue} ones and any other plugin's) and runs the plan
     * its {@code plan} parameter names — the whole of a bot's {@code main}. Java that needs no screen goes before it
     * in {@code main}, or in a {@code Custom} input of a screen.
     *
     * <pre>{@code
     * public final class MyBot extends Bot {
     *
     *     public static void main(String[] args) {
     *         run(Sdk.class);
     *     }
     * }
     * }</pre>
     *
     * <p>What the person running the bot chooses is the bot's own {@code @Param}s, read off {@code values} by their
     * marks ({@code @SdkValue(SdkValue.Id.PLAN)}): which of the {@code Plans} runs. The plan runs round after round
     * until no goal of it comes due again ({@code PlanRun}). A bot whose {@code plan} is {@link Plan#NONE}, or that
     * has none, launches the game and watches it until stopped, restarting it when it dies and pressing nothing,
     * popups included ({@link #watch}). What gets the game back to a known screen, at start-up and after anything
     * unexpected, is a walk to the map's home screen.
     *
     * <p>Offered in the insert menu inside {@code main} only (an entry point of the SDK plugin's {@code SdkPalette}): anywhere else it would start
     * a second supervised run inside the first.
     *
     * @param values  each plugin's values class in this bot — {@code Sdk.class}, the file that plugin shipped and
     *                this project now owns
     */
    public static void run(Class<?>... values) {
        observe();
        MissFrames.start();
        BotReference.reset();
        ReferencePc.forRun();
        GameVersions.reset();
        LayerWatch.reset();
        ParamTyping.forgetTyped();
        UnknownPages.start();
        SdkRun.channel().install(values);
        InstalledGame.install(values);
        ScreenMaps.install(values);
        RunFacts.install(values);
        watchLayer(values);
        Plan plan = plan(values);
        RunDetails.start(values);
        if (plan == null) {
            // No plan: the game is kept up and watched, nothing pressed (2026-11-12, the user's call), so a bot can be
            // tried on an emulator before it has a plan, and the live game is never touched.
            Say.info("No plan was picked: the run keeps the game up, restarting it when it dies, and presses nothing."
                    + " Pick one of the bot's plans in the Runner to play.");
            PopupGuard.enabled(false);
            // Home is wherever the game is: a recovery looks once more, and restarts the game when even that fails.
            Runnable look = () -> Source.current().capture();
            lifecycle(watch(look, Bot::gameGone), look, null);
            return;
        }
        Runnable goHome = () -> {
            Runnable home = InstalledRun.home();
            if (home != null) home.run();
        };
        PopupGuard.enabled(true);
        lifecycle(RunGame.body(plan, values), goHome, startUp());
    }

    /** How often a run with no plan looks at the game. */
    static final Duration WATCH_EVERY = Duration.ofSeconds(2);

    /** The looks in a row that find the game gone before a run with no plan restarts it. */
    static final int GONE_LOOKS = 3;

    /**
     * The body of a run with no plan: one {@code look} at the game, then a wait. An emulator's look asks Android
     * whether the game crashed, hangs or is gone, and puts it in front again; a restart that owes throws here, so the
     * supervisor restarts the game. A desktop game's look says nothing of the kind, so {@code gone} is asked after it:
     * {@value #GONE_LOOKS} looks in a row that find it gone owe the restart. A still picture is no stuck game here:
     * nothing is pressed that should move it.
     */
    static Runnable watch(Runnable look, BooleanSupplier gone) {
        AtomicInteger goneLooks = new AtomicInteger();
        return () -> {
            look.run();
            Watchdog.owedRestart();
            if (!gone.getAsBoolean()) {
                goneLooks.set(0);
            } else if (goneLooks.incrementAndGet() >= GONE_LOOKS) {
                goneLooks.set(0);
                Watchdog.restartFor("The game's window is gone and the game no longer runs");
            }
            Wait.time(WATCH_EVERY);
            Watchdog.owedRestart();
        };
    }

    /** {@link #gameGone(CaptureSource, boolean, BooleanSupplier)} of what this run reads and launches. */
    private static boolean gameGone() {
        CaptureSource source = Source.current();
        // The window first: a game started by a link has no process that names it.
        return gameGone(source, Target.current() != null,
                () -> source.base() instanceof NamedWindow window && window.isHidden() || Target.isRunning());
    }

    /**
     * Whether the {@code launched} game is gone: {@code source} is a window that is not open, and the game is not
     * {@code running} either. The window alone proves nothing: a minimized game's is not open to read, nor is that
     * of one still loading. False when the run launches nothing, since there is no game to start again.
     */
    static boolean gameGone(CaptureSource source, boolean launched, BooleanSupplier running) {
        return launched && source.hasWindowIdentity() && !source.isPresent() && !running.getAsBoolean();
    }

    /**
     * Watches the game's setup layer for this run (2026-12-07): the fingerprint of the bot's setup, taken now, and the
     * bot it is. A setup that does not read watches nothing.
     */
    private static void watchLayer(Class<?>... values) {
        try {
            Plan setup = SdkRun.channel().marks(values).setupPlan() instanceof Plan marked ? marked : Plan.NONE;
            LayerWatch.arm(SetupRun.fingerprint(setup, values), System.getProperty(ParamKey.BOT_PROPERTY));
        } catch (RuntimeException unread) {
            Debug.log("the bot's setup not read, its game layer not watched: " + unread.getMessage());
        }
    }

    /** What a run runs: the {@code plan} parameter; null when the bot has none, or it is {@link Plan#NONE}. */
    static Plan plan(Class<?>... values) {
        return SdkRun.channel().marks(values).plan() instanceof Plan plan && !plan.tiers().isEmpty() ? plan : null;
    }

    /**
     * What the game's first start owes: the settings the map keeps ({@code Button.keeps}), each pressed until it shows
     * its look; a setting that never shows stops the run saying which. Null when nothing is owed.
     */
    private static Runnable startUp() {
        if (KeptLooks.of(ScreenMaps.installed()).isEmpty()) return null;
        return () -> {
            Debug.log("settings the map keeps");
            KeptLooks.hold(ScreenMaps.installed(), Navigate::press).ifPresent(Bot::stop);
        };
    }

    /**
     * Installs this bot's managed values as {@link #run} does, then runs {@code body} once and returns —
     * what Studio's ▶ Try calls with one statement as the body, from a caller it writes outside the project's
     * sources.
     *
     * <p>No launch, no recovery, no home: a try is the statement against the screen as it is now — in the private
     * display Studio offers when the game runs in one. An exception from {@code body} is the try's failure and
     * propagates; {@link #stop()} ends it quietly.
     *
     * @param body   the statement, and the locals it reads
     * @param values each plugin's values class, as {@link #run} takes them
     */
    public static void trial(Runnable body, Class<?>... values) {
        observe();
        MissFrames.start();
        BotReference.reset();
        ReferencePc.forRun();
        GameVersions.reset();
        LayerWatch.reset();
        // A warm JVM keeps the secrets a try before typed: each try types its own once.
        ParamTyping.forgetTyped();
        UnknownPages.start();
        SdkRun.channel().install(values);
        InstalledGame.install(values);
        ScreenMaps.install(values);
        RunFacts.install(values);
        RunDetails.start(values);
        // A try launches nothing: a desktop game whose window no run picked yet is read as the whole desktop, said.
        InstalledGame.dropPendingWatch().filter(watch -> !SessionBootstrap.isolationRequested())
                .ifPresent(watch -> Say.warn(LaunchWatch.unpicked(watch.target())));
        SessionBootstrap.joinOffered();
        // Switched back on each run, so a warm JVM keeps no switch a body of the run before left off.
        PopupGuard.enabled(true);
        SystemDialogs.trying(true);
        try {
            body.run();
        } catch (BotStoppedException e) {
            Debug.log("Stopped by request.");
        } finally {
            SystemDialogs.trying(false);
        }
    }

    /**
     * Brings the game up as a run's first start does: what BotMaker's own runs in a {@link #trial} (exploring, a
     * walk) call, which have no {@link #run} around them. A bot's {@code run} does it itself.
     */
    public static void startGame() {
        launchConfiguredTarget(StartMode.COLD);
    }

    /**
     * Restarts the game as a run's recovery does, {@link #startGame}'s counterpart: the {@code inARow}-th restart in a
     * row, which waits longer each time.
     */
    public static void restartGame(int inARow) {
        Wait.time(backOff(inARow));
        launchConfiguredTarget(StartMode.RESTART);
    }

    /** Why the supervisor invokes the start-up step: the first launch, or a recovery after a crash. */
    enum StartMode {
        /** First launch, before the loop: bring the game up only if it isn't already running. */
        COLD,
        /** Recovery restart: shut the (possibly frozen) game down first, then bring it back up. */
        RESTART
    }

    /**
     * Signals a clean end of the bot. Thrown by {@link #stop()} and caught by {@link #supervise} to break the
     * loop. Private so the only public way to end the bot is {@code Bot.stop()} — users never see or throw it.
     */
    private static final class BotStoppedException extends RuntimeException {}

    /**
     * Ends the bot: unwinds the supervise loop cleanly from wherever it is called — e.g. an activity that has
     * finished its work, or a helper deep in the call stack. {@link #supervise} catches this and returns
     * instead of recovering. This is the deliberate "we're done" exit, as opposed to a crash.
     */
    public static void stop() {
        throw new BotStoppedException();
    }

    /**
     * Ends the bot, telling whoever runs it why: {@code whatToChange} is shown as the run's error. What a setup
     * calls when the game is not as the bot needs it and the bot cannot change it itself —
     * {@code Bot.stop("Set the game to windowed mode in Settings ▸ Display.")}.
     */
    public static void stop(String whatToChange) {
        Debug.error(whatToChange);
        stop();
    }

    /**
     * Runs {@code body} forever with the standard "get home, then (re)start the configured launch target"
     * lifecycle around it — a one-time cold start before the first pass, and on every crash or stuck state a
     * {@code goHome} recovery that restarts the game only when {@code goHome} fails. The launch target is this machine's {@code botmaker.launch.target}
     * property; a project with none configured launches nothing.
     *
     * <p>{@code setup} makes the game ready once, at the first start of the game: at the cold start before the
     * {@code goHome} that follows it. A setup that throws is still owed, so it runs at the next recovery: after the
     * restart, or after the {@code goHome} that got home without one. A restart after the setup returned does not
     * run it again: the game keeps its settings. Every restart is followed by a {@code goHome} of its own.
     *
     * @param body   the bot's main work (e.g. one pass of the macro loop; it is re-run continuously)
     * @param goHome navigate from wherever the bot is back to a safe/home screen
     * @param setup  the setup this run owes, or null for none
     */
    static void lifecycle(Runnable body, Runnable goHome, Runnable setup) {
        AtomicReference<Runnable> owed = new AtomicReference<>(setup);
        Runnable runOwed = () -> {
            Runnable due = owed.get();
            if (due != null) {
                Debug.log("setup");
                due.run();
                owed.set(null);
            }
        };
        // A recovery that gets home without a restart still owes a setup that threw. A setup that throws again here
        // stays owed and is said: the game got home, so it is no reason to restart it.
        Runnable homeThenOwed = () -> {
            goHome.run();
            try {
                runOwed.run();
            } catch (BotStoppedException | Ending.Failed e) {
                throw e;
            } catch (RuntimeException e) {
                Debug.error("setup failed again, still owed: " + e);
            }
        };
        supervise(body, homeThenOwed, mode -> {
            launchConfiguredTarget(mode);
            runOwed.run();
            // A restarted game is taken home: the recovery's goHome, if it ran, ran before the game came back.
            if (mode == StartMode.RESTART) {
                // The restart has ended once the game is back: a hang on this walk home is one right after it.
                Watchdog.restarted();
                Debug.log("goHome");
                goHome.run();
            }
        });
    }

    /**
     * The start-up step: bring the project's configured launch target up, choosing skip-if-already-running on a
     * first {@code COLD} launch over force-stop-then-relaunch on a {@code RESTART} recovery. Always waits for the
     * game window to appear after launching.
     */
    static void launchConfiguredTarget(StartMode mode) {
        // Automatic capture of a desktop game: the run reads the window its launch opens, on a cold start and on a
        // restart alike while none is picked (closing the game that runs is the restart). Off the desktop (a private
        // display, a game VM) the whole screen the game gets is its own already.
        boolean onDesktop = !SessionBootstrap.isolationRequested();
        Optional<WatchLaunch> pending = InstalledGame.pendingWatch().filter(watch -> onDesktop);
        if (pending.isPresent()) {
            watchLaunch(pending.get());
        } else {
            // A kept device is booted, repaired and upgraded to the bot's reference before its game starts (2026-12-08),
            // on a restart too: an emulator that crashed boots again, and a new repair runs after that boot.
            if (Source.current() instanceof EmulatorSource emulator) {
                Optional<String> notReady = KeptStart.ready(emulator.instanceName(), BotReference.recipeOf(
                        BotReference.named()).map(recipe -> recipe.drawnBy(BotReference.gpu(BotReference.renderer()))),
                        Say::info);
                if (notReady.isPresent()) stop(notReady.get());
            }
            // Once a run, before its game starts (2026-12-11): a bot that follows the latest version gets Play's newer
            // build first; anything wrong leaves the installed one, said in a line.
            if (mode == StartMode.COLD) {
                GameUpdate.beforeRun(InstalledGame.launchTarget());
                Target.startIfNotRunning();
            } else {
                Target.restart();
            }
            // Always wait for the game window to appear before starting activities
            boolean up = Target.waitForLaunch(BotSettings.DEFAULT_LAUNCH_WAIT_TIMEOUT);
            // The game runs but the window an earlier run picked is not among its windows (an update renamed it):
            // forgotten, and the launch watched again. A game only slow to come up keeps its pick.
            Optional<WatchLaunch> again = InstalledGame.rewatch()
                    .filter(watch -> onDesktop && !up && Target.isRunning());
            if (again.isPresent()) {
                Debug.log("the window picked on an earlier run did not come up: watching the launch again");
                AutoPicks.run().forget(again.get().target())
                        .ifPresent(refused -> Debug.error("the earlier pick is still kept: " + refused));
                watchLaunch(again.get());
            }
        }
        // The game is up: its version is compared with the map's once a run (2026-12-06), on an emulator, and its signer
        // too (2026-12-11): a game another key signed stops the run.
        GameVersions.checkLaunched().ifPresent(Bot::stop);
        // Once a run (2026-12-11): a game built against a newer Google Play services than the device has hangs, so the
        // run stops with how to update it instead of restarting the game.
        if (mode == StartMode.COLD && pending.isEmpty()) {
            PlayServices.checkLaunched(InstalledGame.launchTarget()).ifPresent(Bot::stop);
        }
        // The game is up on its copy: the setup layer it booted is told of a changed setup, or warns a second bot.
        LayerWatch.checkLaunched(InstalledGame.launchTarget());
        // The game is up: a window of another size than the pictures were cut at is resized, else the trace says.
        BotScreen.fit(Source.current());
        // Other apps are kept off the game: no notification covers it and, on an emulator, it asks no permission.
        if (Source.current() instanceof EmulatorSource emulator
                && Target.current() instanceof LaunchTarget.EmulatorApp app) {
            emulator.quiet(app.packageName());
        }
        // What a deal of a launch target's accounts reads: the instance's Google accounts as the run found them. On the
        // run's thread, one shell command, so the note is written while the run still has its values of this PC.
        if (mode == StartMode.COLD && Source.current() instanceof EmulatorSource emulator) {
            emulator.googleAccounts()
                    .flatMap(accounts -> GoogleReads.noteFromRun(emulator.instanceName(), accounts))
                    .ifPresent(refused -> Debug.log("the instance's Google accounts are not noted: " + refused));
        }
    }

    /**
     * Once the first screen is known (2026-12-11): whether an emulator's game takes a key at all ({@link GameSmoke}). Hung
     * the first time: restarted, by the {@link BotStuckException} thrown; hung again after that restart: the run stops,
     * saying the game needs its developer's fix, rather than restart it again and again.
     */
    private static void smokeTest(AtomicBoolean hungOnce) {
        if (!(Source.current() instanceof EmulatorSource emulator)
                || !(Target.current() instanceof LaunchTarget.EmulatorApp app)) {
            return;
        }
        if (!GameSmoke.hangs(emulator)) {
            hungOnce.set(false);
            return;
        }
        if (hungOnce.getAndSet(true)) stop(GameSmoke.report(emulator, app.packageName()));
        throw new BotStuckException("The game does not answer a key since it started: restarting it once");
    }

    /**
     * Launches the game and reads the window its launch opens ({@link LaunchWatch}); a launch that opens no game
     * window ends the run saying so, since a restart would watch the same launch again.
     */
    private static void watchLaunch(WatchLaunch watch) {
        Optional<String> missed;
        try {
            missed = LaunchWatch.launchAndPick(watch);
        } catch (CancellationException stopped) {
            throw new BotStoppedException();
        }
        if (missed.isPresent()) stop(missed.get());
        InstalledGame.watched();
    }

    /**
     * Logs a thread that dies of an exception nobody caught (2026-09-30): a helper thread's death reached stderr
     * only, never the trace. A handler the bot set itself is kept. The trace itself is the run channel's, handed
     * before {@code main} ({@code SdkRun.started}).
     */
    private static void observe() {
        if (Thread.getDefaultUncaughtExceptionHandler() == null) {
            Thread.setDefaultUncaughtExceptionHandler((thread, e) ->
                    Debug.error("thread " + thread.getName() + " died: " + e, e));
        }
    }

    /**
     * Run {@code body} forever, recovering with {@code recovery} whenever it throws. Enables the
     * {@link Watchdog} so stuck states surface as {@link BotStuckException}. Does not return under normal
     * operation.
     *
     * <p>Package-private: bots call {@link #run} —{@code supervise} is the internal loop.
     *
     * @param body     the bot's main work (e.g. one pass of the macro loop; it is re-run continuously)
     * @param recovery run after a crash/stuck to restore a known-good state before the next attempt
     */
    static void supervise(Runnable body, Runnable recovery) {
        Watchdog.enable();
        int failed = 0;
        while (true) {
            // Recoveries that fail in a row wait longer each time (2026-11-03): a game that cannot be captured was
            // restarted 456 times in 150 s, each restart a new launch and the run log 1.7 MB.
            if (failed > 0) Wait.time(backOff(failed));
            try {
                body.run();
                failed = 0;
            } catch (BotStoppedException e) {
                Debug.log("Stopped by request.");
                return;
            } catch (Ending.Failed e) {
                // The bot said it cannot go on: its run's end, no recovery's.
                throw e;
            } catch (BotStuckException e) {
                // The recovery rescues the run: a warning, unless whoever threw said the problem already.
                String recovering = "Stuck: " + e.getMessage() + " — recovering.";
                if (Say.wasTold(e)) Say.info(recovering);
                else Say.warn(recovering);
                Watchdog.reset();
                if (!recovered(recovery)) return;
                failed++;
            } catch (RuntimeException e) {
                Debug.error("Crashed: " + e + " — recovering.");
                Watchdog.reset();
                if (!recovered(recovery)) return;
                failed++;
            }
        }
    }

    /** The pause before the next pass after {@code failed} failures in a row: none after one, then 2 s doubling to 60 s. */
    static Duration backOff(int failed) {
        if (failed <= 1) return Duration.ZERO;
        return Duration.ofSeconds(Math.min(60, 1L << Math.min(failed - 1, 6)));
    }

    /**
     * Runs {@code recovery}; false when it stopped the bot, as a setup's {@code Bot.stop("…")} does after a restart. A
     * recovery that crashes is said and the loop goes on: the next pass recovers again.
     */
    private static boolean recovered(Runnable recovery) {
        try {
            recovery.run();
            return true;
        } catch (BotStoppedException e) {
            Debug.log("Stopped by request during recovery.");
            return false;
        } catch (Ending.Failed e) {
            throw e;
        } catch (RuntimeException e) {
            Debug.error("Recovery failed: " + e);
            Watchdog.reset();
            return true;
        }
    }

    /**
     * Convenience supervisor whose recovery is "get back home, or restart the game when that fails", and which
     * also runs a one-time start-up before the loop.
     *
     * <p><b>Cold start (once, before the first pass):</b> {@code startGame(COLD)} then {@code goHome} — launch
     * the game (only if it isn't already open), then navigate to a known-good screen. Without this the loop
     * began against whatever was on screen, so "launch the game in Startup" never fired on a normal run (Startup
     * only ran during recovery). A cold start that fails restarts the game: there is no home to go to yet.
     *
     * <p><b>Recovery (on every crash/stuck):</b> {@code goHome}; only when it throws (its loops ran out, the game
     * is frozen or gone) {@code startGame(RESTART)}, shutting the game down first. Until 2026-10-14 every
     * recovery restarted the game, even one {@code goHome} had already brought back.
     *
     * @param body      the bot's main work
     * @param goHome    navigate from wherever the bot is back to a safe/home screen
     * @param startGame (re)launch the game; gets {@link StartMode#COLD} at cold start, {@link StartMode#RESTART}
     *                  on recovery
     */
    static void supervise(Runnable body, Runnable goHome, Consumer<StartMode> startGame) {
        observe();
        BotSettings settings = BotSettings.current();
        RestartCap cap = new RestartCap(settings.restartCap(), settings.restartsWithin());
        AtomicBoolean smokeHung = new AtomicBoolean();
        Runnable restart = () -> {
            // Whichever path restarts it (a cold start that failed, a recovery whose goHome threw), the restart a
            // system dialog owed is paid: left set, the next ordinary recovery would restart instead of going home.
            Watchdog.takeRestartNext();
            cap.restart(Instant.now()).ifPresent(Bot::stop);
            Debug.log("restarting the game");
            startGame.accept(StartMode.RESTART);
            Watchdog.restarted();
            // The game hung on the start's smoke test: asked again once it is home after its restart.
            if (smokeHung.get()) smokeTest(smokeHung);
        };
        Runnable recovery = () -> {
            // Each step is announced because a recovery is where a bot spends its most confusing time: without
            // these, "goHome" navigating a game that is gone and "restart" waiting on a launch are one silence.
            if (Watchdog.takeRestartNext()) {
                // The game crashed, stopped answering or no longer runs: no screen of it to walk home through.
                restart.run();
                return;
            }
            Debug.log("goHome");
            try {
                goHome.run();
                Debug.log("home reached");
                return;
            } catch (BotStoppedException | Ending.Failed e) {
                throw e;
            } catch (RuntimeException e) {
                Debug.error("goHome failed: " + e);
                Watchdog.reset();
            }
            restart.run();
        };
        Watchdog.enable();
        // Cold start: open the game and reach a known screen once, before the loop. A failure here recovers
        // exactly as a mid-run failure would, so a bad first launch still self-heals instead of exiting.
        try {
            Debug.log("cold start");
            startGame.accept(StartMode.COLD);
            Debug.log("goHome");
            goHome.run();
            smokeTest(smokeHung);
        } catch (BotStoppedException e) {
            Debug.log("Stopped by request during start-up.");
            return;
        } catch (Ending.Failed e) {
            throw e;
        } catch (BotStuckException e) {
            Debug.error("Stuck during start-up: " + e.getMessage() + " — recovering.");
            Watchdog.reset();
            if (!recovered(restart)) return;
        } catch (RuntimeException e) {
            Debug.error("Crashed during start-up: " + e + " — recovering.");
            Watchdog.reset();
            if (!recovered(restart)) return;
        }
        supervise(body, recovery);
    }
}
