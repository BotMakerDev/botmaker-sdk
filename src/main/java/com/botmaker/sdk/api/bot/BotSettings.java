// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.RunLocks;
import com.botmaker.plugin.api.value.Link;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.config.PointerClaims;
import com.botmaker.sdk.internal.session.SessionBootstrap;
import com.botmaker.shared.capture.NativeControllerFactory;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The bot's runtime tuning — how long it pauses around a match, how sure it has to be, and where the game runs:
 * on a private display of its own, or on the user's desktop, where it may take over the mouse and keyboard. How the
 * bot clicks, looks and recovers ({@code foundDelay} to {@code restartsWithin}) are static methods of the bot's
 * {@code Sdk.java} (2026-12-03, the author tunes them against the game); where its game runs ({@code gameRunsIn} to
 * {@code inputBackend}) are parameters of the SDK's Settings group in the bot's private {@code params/}
 * (2026-11-09; until then one {@code Sdk.settings()} method held them all):
 *
 * <pre>{@code
 * public class Sdk {
 *     @SdkValue(SdkValue.Id.CONFIDENCE)
 *     public static double confidence() {
 *         return 0.85;
 *     }
 * }
 * }</pre>
 *
 * <p>{@code Bot.run(Sdk.class, …)} reads them into one value and hands it to {@link #use} before anything runs, so
 * a click never happens on the defaults and then on the bot's own values; a setting the bot lacks keeps its
 * default. The Parameters window edits them; a bot that wants another value for a while calls
 * {@code BotSettings.use(BotSettings.current().confidence(0.9))}, built with the links after {@link #defaults()}.
 *
 * <h2>What this replaced (2026-09-27)</h2>
 *
 * <p>Until then this class was a set of static setters seeded from eight keys in a
 * {@code botmaker-project.properties} Studio wrote beside the bot's sources — a second file, in a second
 * format, that nothing but those two readers knew about, and that the compiler could not check. The settings
 * are an {@code @SdkValue} value now, like the flow and the capture source: Java the bot compiles, which a
 * developer with no BotMaker installed can read and change. A project without the method runs on
 * {@link #DEFAULTS}. What the bot <em>launches</em> is not here: that is a fact about this machine, and it
 * arrives as the {@code botmaker.launch.target} system property.
 *
 * @param clicks           the pauses around a match and where a click lands
 * <h2>Where the game runs (2026-10-07)</h2>
 *
 * <p>Four settings used to answer one question — a real-input tick, its Linux backend, a private-display tick
 * and its backend — and two of them silently did nothing in combination with the others: real input escalated
 * the user's desktop even when the bot ran on a private display, and the Linux backend never applied there.
 * {@link RunIn} asks the question once ({@link Where}), and the take-over tick only means something on the
 * desktop. The two backends are kept, for a machine that needs one pinned.
 *
 * @param vision           how sure a match has to be
 * @param loops            how long a vision loop gives each action to show, and how many rounds it runs before
 *                         the bot is stuck
 * @param runIn           where the game runs, and whether the bot takes over the mouse and keyboard there
 * @param debug           whether the SDK's debug output starts on, for a run that does not say: a
 *                         {@code -Dbotmaker.debug=true|false} on the run (Studio's Debug output toggle) wins
 * @param recovery         when a plan run is stuck, and how many restarts a run makes before it stops
 */
public record BotSettings(Clicks clicks, Vision vision, Loops loops, RunIn runIn, boolean debug, Recovery recovery) {

    /** Pause after a successful match, in ms — long enough for a game's animation to settle. */
    public static final int DEFAULT_FOUND_DELAY = 500;

    /** Pause after a failed match, in ms — how fast the bot retries when it doesn't see what it wants. */
    public static final int DEFAULT_NOT_FOUND_DELAY = 200;

    /** Whether clicks land on a random point inside the match rather than dead centre. */
    public static final boolean DEFAULT_RANDOMIZE_CLICKS = true;

    /** Template-match confidence (0..1). Lower finds more, and finds wrong things more. */
    public static final double DEFAULT_CONFIDENCE = 0.8;

    /**
     * How far the "good" template must beat every "bad" (distractor) template at the same location for
     * {@code ImageFinder.findCompare}/{@code ImageClicker.clickCompare} to accept the match. Scores are
     * TM_CCOEFF_NORMED (0..1), so two visually-similar templates (active vs. greyed-out) only resolve when
     * {@code goodScore - badScore >= margin}.
     */
    public static final double DEFAULT_COMPARE_MARGIN = 0.05;

    /**
     * How many rounds a vision loop ({@code whileFindAny}, {@code untilFind}, …) runs before it throws
     * {@code BotStuckException}: a loop whose action never ends it is a bot stuck, which the run recovers from.
     */
    public static final int DEFAULT_MAX_ROUNDS = 50;

    /**
     * How long a vision loop gives its action to show, in ms: {@code untilFind} waits this long for its picture
     * before acting again, a {@code whileFind…} this long for what it acted on to change before it looks again.
     */
    public static final int DEFAULT_PATIENCE = 3000;

    /**
     * How long the screen may stay still while the bot keeps clicking or pressing keys before the game counts as
     * frozen, in ms: the next vision loop throws {@code BotStuckException} and the run recovers. A still screen the
     * bot does not act on (a fight running its course) is never frozen.
     */
    public static final int DEFAULT_FROZEN_AFTER = 60_000;

    /** How long to wait for a launched game's window to appear, in milliseconds. */
    public static final long DEFAULT_LAUNCH_WAIT_TIMEOUT = 60000;

    /**
     * How long a plan run may go on acting with no progress — no screen change, no goal coming to be met, no press
     * proven done — before it is stuck and the run recovers: home on the map, else a restart of the game. Idling
     * toward a due time is waiting, never stuck.
     */
    public static final Duration DEFAULT_STUCK_AFTER = Duration.ofMinutes(10);

    /**
     * How many restarts of the game a run makes within {@link #DEFAULT_RESTARTS_WITHIN} before it stops with the
     * reason instead: a game that keeps needing one will not be fixed by one more. A recovery that only got home
     * does not count.
     */
    public static final int DEFAULT_RESTART_CAP = 5;

    /** The time {@link #DEFAULT_RESTART_CAP} counts restarts over. */
    public static final Duration DEFAULT_RESTARTS_WITHIN = Duration.ofMinutes(30);

    /** The pauses around a match, and whether a click lands on a random point of it rather than its centre. */
    public record Clicks(int foundDelay, int notFoundDelay, boolean randomize) {
        /** A negative pause is none. */
        public Clicks {
            foundDelay = Math.max(0, foundDelay);
            notFoundDelay = Math.max(0, notFoundDelay);
        }
    }

    /** The template-match confidence every call without its own uses, and the compare margin. Both 0..1. */
    public record Vision(double confidence, double compareMargin) {
        public Vision {
            confidence = unit(confidence, DEFAULT_CONFIDENCE);
            compareMargin = unit(compareMargin, DEFAULT_COMPARE_MARGIN);
        }
    }

    /**
     * How the vision loops end, and when a still screen is a frozen game. See {@link #DEFAULT_MAX_ROUNDS},
     * {@link #DEFAULT_PATIENCE} and {@link #DEFAULT_FROZEN_AFTER}.
     *
     * @param maxRounds   the rounds a loop runs before the bot is stuck; at least 1
     * @param patience    how long, in ms, a round gives its action to show; not negative
     * @param frozenAfter how long, in ms, the screen may stay still while the bot acts; at least one second
     */
    public record Loops(int maxRounds, int patience, int frozenAfter) {
        public Loops {
            maxRounds = Math.max(1, maxRounds);
            patience = Math.max(0, patience);
            frozenAfter = Math.max(1000, frozenAfter);
        }
    }

    /**
     * When a run is stuck, and how often it may restart the game. See {@link #DEFAULT_STUCK_AFTER},
     * {@link #DEFAULT_RESTART_CAP} and {@link #DEFAULT_RESTARTS_WITHIN}.
     *
     * @param stuckAfter     how long a plan run may act with no progress; at least a minute
     * @param restartCap     the restarts allowed within {@code restartsWithin}; at least 1
     * @param restartsWithin the time the restarts are counted over; at least a minute
     */
    public record Recovery(Duration stuckAfter, int restartCap, Duration restartsWithin) {
        public Recovery {
            stuckAfter = atLeastAMinute(stuckAfter, DEFAULT_STUCK_AFTER);
            restartCap = Math.max(1, restartCap);
            restartsWithin = atLeastAMinute(restartsWithin, DEFAULT_RESTARTS_WITHIN);
        }

        private static Duration atLeastAMinute(Duration time, Duration fallback) {
            if (time == null) return fallback;
            return time.compareTo(Duration.ofMinutes(1)) < 0 ? Duration.ofMinutes(1) : time;
        }
    }

    /**
     * Where the game runs, and what the bot does to the mouse and keyboard there.
     *
     * @param where          a private display of the bot's own (Linux), a game VM (Windows), or the user's
     *                       desktop, which is where the game runs when the place asked for isn't this
     *                       computer's
     * @param takeOver       on the desktop, drive the real mouse and keyboard rather than send events to the
     *                       game's window — some games ignore those. Nothing on a private display, which the bot
     *                       has to itself
     * @param displayBackend which private display, when {@link #where} is one
     * @param inputBackend   which Linux backend delivers a take-over
     */
    public record RunIn(Where where, boolean takeOver, DisplayBackend displayBackend, InputBackend inputBackend) {
        public RunIn {
            where = where == null ? Where.PRIVATE_DISPLAY : where;
            displayBackend = displayBackend == null ? DisplayBackend.AUTO : displayBackend;
            inputBackend = inputBackend == null ? InputBackend.AUTO : inputBackend;
        }
    }

    /** Where the game runs. */
    public enum Where {
        /** A display of the bot's own: the game never appears on the desktop and the user keeps the machine. */
        PRIVATE_DISPLAY("private-display", "A private display — you keep using your computer"),
        /** The user's desktop: the user watches the bot work, and shares the screen with it. */
        MY_DESKTOP("my-desktop", "My desktop — watch it work"),
        /**
         * A game VM that Studio set up, on Windows: the game runs in the VM's Windows and the bot drives its
         * screen. Which VM is the {@code botmaker.session.vm} run property, or the only one set up.
         */
        VM("vm", "A virtual machine — you keep using your computer");

        private final String id;
        private final String displayName;

        Where(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        /** The {@code botmaker.session.where} run property's value. */
        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        /** The value whose {@link #id()} is {@code id}, ignoring case; empty for anything else, blank included. */
        public static Optional<Where> fromId(String id) {
            return id == null ? Optional.empty() : Arrays.stream(values())
                    .filter(w -> w.id.equalsIgnoreCase(id.trim())).findFirst();
        }
    }

    /**
     * Which Linux backend delivers a take-over. {@link #AUTO} lets the controller choose; the others pin one,
     * for a machine that only works with a particular one. Ignored on Windows and on a private display.
     */
    public enum InputBackend {
        AUTO("auto", "Automatic"),
        XSENDEVENT("xsendevent", "xsendevent — sent to the window, leaves your cursor alone"),
        XTEST("xtest", "XTest — X11's own synthetic input; moves the shared cursor"),
        XDOTOOL("xdotool", "xdotool — XTest via the xdotool command; moves the shared cursor"),
        UINPUT("uinput", "uinput — a kernel virtual device the system reports as real");

        private final String id;
        private final String displayName;

        InputBackend(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        /** The {@code botmaker.linux.input} value the controller reads. */
        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }
    }

    /**
     * Which private display hosts the game. {@link #AUTO} is right almost always: gamescope, which puts a real
     * GPU in the display, for everything but an emulator app, which gets Xephyr.
     */
    public enum DisplayBackend {
        AUTO("auto", "Automatic (gamescope; Xephyr for emulator apps)"),
        GAMESCOPE("gamescope", "gamescope — a real GPU in the private display (3D games)"),
        XEPHYR("xephyr", "Xephyr — software-rendered 2D (crashes 3D games)");

        private final String id;
        private final String displayName;

        DisplayBackend(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        /** The session module's backend id; {@code auto} names none and lets the launch kind pick. */
        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }
    }

    /** What a bot runs with when it declares no settings. */
    public static final BotSettings DEFAULTS = new BotSettings(
            new Clicks(DEFAULT_FOUND_DELAY, DEFAULT_NOT_FOUND_DELAY, DEFAULT_RANDOMIZE_CLICKS),
            new Vision(DEFAULT_CONFIDENCE, DEFAULT_COMPARE_MARGIN),
            new Loops(DEFAULT_MAX_ROUNDS, DEFAULT_PATIENCE, DEFAULT_FROZEN_AFTER),
            new RunIn(Where.PRIVATE_DISPLAY, false, DisplayBackend.AUTO, InputBackend.AUTO),
            true,
            new Recovery(DEFAULT_STUCK_AFTER, DEFAULT_RESTART_CAP, DEFAULT_RESTARTS_WITHIN));

    /** A missing part is its default. */
    public BotSettings {
        recovery = recovery == null ? new Recovery(DEFAULT_STUCK_AFTER, DEFAULT_RESTART_CAP, DEFAULT_RESTARTS_WITHIN)
                : recovery;
        clicks = clicks == null ? new Clicks(DEFAULT_FOUND_DELAY, DEFAULT_NOT_FOUND_DELAY, DEFAULT_RANDOMIZE_CLICKS)
                : clicks;
        vision = vision == null ? new Vision(DEFAULT_CONFIDENCE, DEFAULT_COMPARE_MARGIN) : vision;
        loops = loops == null ? new Loops(DEFAULT_MAX_ROUNDS, DEFAULT_PATIENCE, DEFAULT_FROZEN_AFTER) : loops;
        runIn = runIn == null ? new RunIn(Where.PRIVATE_DISPLAY, false, DisplayBackend.AUTO, InputBackend.AUTO)
                : runIn;
    }

    /**
     * Whether the SDK's debug output starts on, for a run no host started.
     *
     * @deprecated since 2026-09-29 debug output is the host's to decide, for every plugin and not only the SDK:
     * Studio's 🐞 Debug button sets {@code -Dbotmaker.debug} on the run, and a run it started ignores this value
     * whenever the button says on or off. The value stays in the bot's settings (this API only grows) and still
     * applies to a bot run from a terminal; no parameter holds it.
     */
    @Deprecated
    @Override
    public boolean debug() {
        return debug;
    }

    // --- how the bot's Java writes it ---

    /** {@link #DEFAULTS}, as the call each changed setting is a link after. */
    public static BotSettings defaults() {
        return DEFAULTS;
    }

    // --- the settings in force ---

    private static volatile BotSettings current = DEFAULTS;

    /** The settings the bot is running with: its own once {@code Bot.run} has installed them. */
    public static BotSettings current() {
        return current;
    }

    /**
     * Makes {@code settings} the ones in force, from the next click on.
     *
     * <p><b>A take-over is one-way.</b> On Linux it swaps the process-wide input backend, which cannot be swapped
     * back, so a later value with {@code takeOver = false} only stops a future escalation. That is why
     * {@code Bot.run} installs the bot's settings before anything else runs: the swap has to precede the first
     * click, or the click is dropped silently. For the same reason the Linux backend is pinned only when nothing
     * has pinned it yet — an explicit {@code -Dbotmaker.linux.input} on the command line wins.
     *
     * <p><b>Nothing is taken over for a private display.</b> The swap is the user's own desktop's, and a bot on a
     * private display drives that display alone; escalating the desktop anyway was the old real-input tick's
     * bug. Where the bot runs is the resolved answer ({@code -Dbotmaker.session.where} included), not only
     * these settings'.
     *
     * <p><b>One run at a time takes over this desktop</b> (2026-11-27). Before the swap the run claims the desktop's
     * mouse and keyboard; a run dealt this desktop to take over holds them already. When another run holds them, this
     * throws and nothing changes: the run stops rather than fight for the pointer.
     *
     * @throws IllegalStateException when the take-over is refused: another run holds this desktop's mouse
     */
    public static void use(BotSettings settings) {
        BotSettings next = settings == null ? DEFAULTS : settings;
        synchronized (BotSettings.class) {
            BotSettings was = current;
            current = next;
            // Read after the new settings are in force: where the bot runs is theirs.
            boolean escalate = next.runIn.takeOver && onTheDesktop();
            if (escalate && !takenOver) {
                // The mouse and keyboard go to one run on this desktop: claimed first, or the run stops unchanged.
                try {
                    PointerClaims.claim(pointerClaims);
                } catch (IllegalStateException refused) {
                    current = was;
                    throw refused;
                }
            }
            if (next.runIn.inputBackend != InputBackend.AUTO && System.getProperty(LINUX_INPUT) == null) {
                System.setProperty(LINUX_INPUT, next.runIn.inputBackend.id());
            }
            if (escalate && !takenOver) {
                takenOver = true;
                boolean ok = NativeControllerFactory.get().useReliableInput();
                Debug.log("[Input] taking over the mouse and keyboard: "
                        + (ok ? "active" : "UNAVAILABLE — clicks may not register"));
                // Nothing was taken over: the run still posts its input, so another run may take the mouse.
                if (!ok) pointerReleases.accept(PointerClaims.LOCK);
            } else if (takenOver && !next.runIn.takeOver) {
                // Kept on: the backend it swapped in cannot be swapped back, and saying otherwise would lie.
                current = next.takeOver(true);
            }
        }
        // The run's -Dbotmaker.debug (a host's Debug output toggle) wins over the bot's own default.
        Debug.set(Runs.DEBUG.read(System.getProperty(Runs.DEBUG.name())).orElse(next.debug));
    }

    /** The system property {@code LinuxController} reads its backend from. */
    private static final String LINUX_INPUT = "botmaker.linux.input";

    /** Whether this process has swapped in the take-over backend — once, for good. Guarded by the class lock. */
    private static boolean takenOver;

    /** What takes this desktop's pointer before a take-over: the run's locks, which a test stands in for. */
    private static Predicate<Lock> pointerClaims = RunLocks::take;

    /** What gives the pointer back when the swap found no real input to use. */
    private static Consumer<Lock> pointerReleases = RunLocks::release;

    /**
     * Whether the game runs on the user's desktop: unless the bot's resolved choice is a private display on
     * Linux or a game VM on Windows. Asked again by {@code Session.set}, which can
     * move the bot to the desktop after these settings were installed.
     */
    private static boolean onTheDesktop() {
        return !SessionBootstrap.isolationRequested();
    }

    /**
     * Test seam: back to {@link #DEFAULTS} without touching the input backend or the debug switch, and forgetting
     * a take-over, which a test made on a stand-in controller.
     */
    static synchronized void resetForTesting() {
        current = DEFAULTS;
        takenOver = false;
        pointerClaims = RunLocks::take;
        pointerReleases = RunLocks::release;
    }

    /** Test seam: {@code claims} answers this run's take of the desktop pointer; {@code releases} hears it go back. */
    static synchronized void claimPointerWithForTesting(Predicate<Lock> claims, Consumer<Lock> releases) {
        pointerClaims = claims;
        pointerReleases = releases;
    }

    // --- reading one setting ---

    /** Pause after a successful match, in ms. */
    public int foundDelay() {
        return clicks.foundDelay;
    }

    /** Pause after a failed match, in ms. */
    public int notFoundDelay() {
        return clicks.notFoundDelay;
    }

    /** Whether clicks land on a random point inside the match rather than its centre. */
    public boolean randomizeClicks() {
        return clicks.randomize;
    }

    /** The default template-match confidence (0..1) every no-confidence vision call uses. */
    public double confidence() {
        return vision.confidence;
    }

    /** The default margin a good template must beat a distractor by. See {@link #DEFAULT_COMPARE_MARGIN}. */
    public double compareMargin() {
        return vision.compareMargin;
    }

    /** The rounds a vision loop runs before the bot is stuck. */
    public int maxRounds() {
        return loops.maxRounds;
    }

    /** How long, in ms, a vision loop's round gives its action to show. */
    public int patience() {
        return loops.patience;
    }

    /** How long, in ms, the screen may stay still while the bot acts before the game counts as frozen. */
    public int frozenAfter() {
        return loops.frozenAfter;
    }

    /** How long a plan run may act with no progress before it is stuck. */
    public Duration stuckAfter() {
        return recovery.stuckAfter;
    }

    /** How many restarts of the game a run makes within {@link #restartsWithin()} before it stops instead. */
    public int restartCap() {
        return recovery.restartCap;
    }

    /** The time {@link #restartCap()} counts restarts over. */
    public Duration restartsWithin() {
        return recovery.restartsWithin;
    }

    /** Where the game runs. */
    public Where where() {
        return runIn.where;
    }

    /** Whether, on the desktop, the bot drives the real mouse and keyboard. */
    public boolean takeOver() {
        return runIn.takeOver;
    }

    // --- one setting changed: a copy ---

    @Link
    public BotSettings foundDelay(int milliseconds) {
        return withClicks(new Clicks(milliseconds, clicks.notFoundDelay, clicks.randomize));
    }

    @Link
    public BotSettings notFoundDelay(int milliseconds) {
        return withClicks(new Clicks(clicks.foundDelay, milliseconds, clicks.randomize));
    }

    public BotSettings randomizeClicks(boolean randomize) {
        return withClicks(new Clicks(clicks.foundDelay, clicks.notFoundDelay, randomize));
    }

    @Link
    public BotSettings confidence(double confidence) {
        return new BotSettings(clicks, new Vision(confidence, vision.compareMargin), loops, runIn, debug, recovery);
    }

    @Link
    public BotSettings compareMargin(double margin) {
        return new BotSettings(clicks, new Vision(vision.confidence, margin), loops, runIn, debug, recovery);
    }

    @Link
    public BotSettings maxRounds(int rounds) {
        return withLoops(new Loops(rounds, loops.patience, loops.frozenAfter));
    }

    @Link
    public BotSettings patience(int milliseconds) {
        return withLoops(new Loops(loops.maxRounds, milliseconds, loops.frozenAfter));
    }

    @Link
    public BotSettings frozenAfter(int milliseconds) {
        return withLoops(new Loops(loops.maxRounds, loops.patience, milliseconds));
    }

    /** See {@link #DEFAULT_STUCK_AFTER}. */
    @Link
    public BotSettings stuckAfter(Duration time) {
        return withRecovery(new Recovery(time, recovery.restartCap, recovery.restartsWithin));
    }

    /** See {@link #DEFAULT_RESTART_CAP}. */
    @Link
    public BotSettings restartCap(int restarts) {
        return withRecovery(new Recovery(recovery.stuckAfter, restarts, recovery.restartsWithin));
    }

    /** See {@link #DEFAULT_RESTARTS_WITHIN}. */
    @Link
    public BotSettings restartsWithin(Duration time) {
        return withRecovery(new Recovery(recovery.stuckAfter, recovery.restartCap, time));
    }

    public BotSettings takeOver(boolean takeOver) {
        return withRunIn(new RunIn(runIn.where, takeOver, runIn.displayBackend, runIn.inputBackend));
    }

    public BotSettings debug(boolean on) {
        return new BotSettings(clicks, vision, loops, runIn, on, recovery);
    }

    /** Clicks land on the match's centre rather than a random point of it. */
    public BotSettings centredClicks() {
        return randomizeClicks(false);
    }

    /** The game runs {@code where}. */
    @Link
    public BotSettings where(Where where) {
        return withRunIn(new RunIn(where, runIn.takeOver, runIn.displayBackend, runIn.inputBackend));
    }

    /** On the desktop, the bot drives the real mouse and keyboard. */
    public BotSettings takesOver() {
        return takeOver(true);
    }

    /** Which private display hosts the game, when it runs on one. */
    public BotSettings displayBackend(DisplayBackend backend) {
        return withRunIn(new RunIn(runIn.where, runIn.takeOver, backend, runIn.inputBackend));
    }

    /** Which Linux backend delivers a take-over. */
    public BotSettings inputBackend(InputBackend backend) {
        return withRunIn(new RunIn(runIn.where, runIn.takeOver, runIn.displayBackend, backend));
    }

    /**
     * The SDK's debug output starts off, for a run no host started.
     *
     * @deprecated as {@link #debug()} is: debug output is the host's to decide. Kept so a value read is written
     * back whole.
     */
    @Deprecated
    public BotSettings debugOff() {
        return debug(false);
    }

    private BotSettings withClicks(Clicks next) {
        return new BotSettings(next, vision, loops, runIn, debug, recovery);
    }

    private BotSettings withLoops(Loops next) {
        return new BotSettings(clicks, vision, next, runIn, debug, recovery);
    }

    private BotSettings withRunIn(RunIn next) {
        return new BotSettings(clicks, vision, loops, next, debug, recovery);
    }

    private BotSettings withRecovery(Recovery next) {
        return new BotSettings(clicks, vision, loops, runIn, debug, next);
    }

    private static double unit(double value, double fallback) {
        return Double.isFinite(value) ? Math.max(0.0, Math.min(1.0, value)) : fallback;
    }
}
