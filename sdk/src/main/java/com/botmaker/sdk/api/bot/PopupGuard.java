// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.bot.calls.Ending;
import com.botmaker.sdk.internal.screens.Cover;
import com.botmaker.sdk.internal.screens.RunReach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.internal.trace.Trace;

import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.Set;

/**
 * The "dismiss whatever the game just interrupted us with" hook: a check the SDK runs <em>before every vision
 * step</em>, so a bot's own logic never has to ask "is a popup covering the screen right now?".
 *
 * <p>A game interrupts with daily rewards, mail, level-ups and ads. Every one of them hides the thing the next
 * {@code find} was looking for, so without a guard each activity has to open with its own defensive dismissal
 * code — and get it right. This runs one project-wide check instead, at the only place that can't be
 * forgotten: inside the finder/clicker/waiter themselves.
 *
 * <p><b>Popups are screens of the map</b> (2026-10-16): each screen of the bot's {@code Screens} whose setup is
 * {@code .overlay()}
 * says what tells it (its markers) and how it closes (its {@code back}: a close button, or the choice that closes it,
 * Offline progress' Claim). The check looks for every overlay's markers on one frame and closes the ones it finds,
 * from the top, each by its
 * {@code back} (else the game's usual close button, else Android's Back; a key only when it is its {@code back} and nothing
 * else closes it), then waits for its markers to go; one that stays,
 * or shows no way out, throws {@link BotStuckException}, so the run's recovery takes over. A map with no overlay
 * costs nothing: no frame is
 * taken. {@code Navigate} closes them the same way on its walks.
 *
 * <p><b>The overlay the run is on stays open.</b> A window the bot walked to
 * ({@code Navigate.to(Screens.ITEM_INFO)}) is a
 * place, so only what shows over it is closed. One opened by a click of the bot's own, which the map did not walk, is
 * closed as any other: go to it with {@code Navigate}.
 *
 * <p><b>An overlay the map lacks.</b> When a wait times out on a frame that shows no screen of the map, {@link
 * #uncover()} tries the map's close buttons, then on Android its Back, once, and warns that an unmapped window covered
 * the screen, so the bot's author maps it. A window that stays ends the run, its picture kept with it.
 *
 * <p><b>Reentrancy.</b> The check's own looks go through the vision code that calls it. A thread-local flag makes
 * {@link #check()} a no-op while the check is already running on that thread.
 *
 * <p><b>Where it does not run.</b> {@code ImageClicker.click(MatchResult)} deliberately isn't guarded: it
 * clicks a coordinate you already located in an earlier frame, and dismissing a popup first would move the
 * screen out from under it. The same reasoning is why the guard runs <em>before</em> a find rather than after.
 *
 * <p>Process-global, like {@link BotSettings} — a bot has one screen and one guard. {@link #enabled(boolean)} has no
 * {@code enable()}/{@code disable()} pair to hide behind: without it the guard could not be switched off at all.
 */
public final class PopupGuard {

    private PopupGuard() {}

    /** The switch a body turns around a popup-shaped step, back on at each run's start; see {@link #enabled(boolean)}. */
    private static volatile boolean enabled = true;

    /** True while this thread is inside {@link #check()} or {@link #uncover()} — the recursion stop. */
    private static final ThreadLocal<Boolean> running = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Where the warning for an unmapped window is written from. */
    private static final String SOURCE = "Screens";

    /**
     * Turns the guard on or off until it is turned again. A body that is <em>itself</em> working through a
     * popup-shaped screen turns it off around that step, so the popup is not closed underneath it, and back on
     * after. Each run starts with it on.
     */
    public static void enabled(boolean on) {
        enabled = on;
    }

    /** Whether the guard is switched on and the bot's map has an overlay it can tell. */
    public static boolean isEnabled() {
        return enabled && walk(ScreenMaps.installed()).hasPopups();
    }

    /**
     * Closes the overlays of the bot's map the game shows now but the one the run is on, unless the check is already
     * running on this thread (see
     * <b>Reentrancy</b> above), the map has none, or the guard is switched off. The vision facades call this
     * themselves before every step that takes its own capture; a bot only calls it directly to force an extra check.
     *
     * @throws BotStuckException when an overlay shows no way out, or is still shown after it
     */
    public static void check() {
        if (!enabled || Boolean.TRUE.equals(running.get()) || Thread.currentThread().isInterrupted()) return;
        ScreenWalk walk = walk(ScreenMaps.installed());
        if (!walk.hasPopups()) return;
        running.set(Boolean.TRUE);
        long startedAt = System.currentTimeMillis();
        try {
            walk.closeOverlays(new RunReach().look(), ScreenMaps.held().map(Set::of).orElse(Set.of()));
        } catch (ScreenWalk.Stayed stayed) {
            throw new BotStuckException(stayed.getMessage());
        } finally {
            running.set(Boolean.FALSE);
            trace(System.currentTimeMillis() - startedAt);
        }
    }

    /**
     * After a wait timed out: when the game shows no screen of the bot's map, clears what covers it (the map's close
     * buttons, then Android's Back, once) and warns that an unmapped window covered the screen it was last seen on.
     * Nothing while the guard is off or already running on this thread, while the map tells no screen yet, or while
     * the game may be loading.
     *
     * @throws Ending.Failed when the window stays: the run ends, saying to map it
     */
    public static void uncover() {
        if (!enabled || Boolean.TRUE.equals(running.get()) || Thread.currentThread().isInterrupted()) return;
        ScreenWalk walk = walk(ScreenMaps.installed());
        running.set(Boolean.TRUE);
        try {
            RunReach reach = new RunReach();
            Optional<BufferedImage> frame;
            try {
                frame = reach.look();
            } catch (RuntimeException uncaptured) {
                return;    // the wait already failed; a source that will not capture uncovers nothing
            }
            String near = ScreenMaps.lastSeen();
            switch (frame.map(f -> walk.uncover(f, near, reach.lastPress())).orElseGet(Cover.Clear::new)) {
                case Cover.Uncovered cleared -> {
                    ScreenMaps.seen(cleared.at());
                    SdkRun.warn(SOURCE, walk.covered(near, cleared));
                }
                case Cover.Left(String why) -> throw Ending.fail(why);
                case Cover.Clear() -> { }
            }
        } catch (ScreenWalk.Stayed stayed) {
            throw new BotStuckException(stayed.getMessage());
        } finally {
            running.set(Boolean.FALSE);
        }
    }

    private static ScreenWalk walk(ScreenGraph map) {
        return new ScreenWalk(map, new RunReach(), ScreenWalk.STEP_MS, null);
    }

    // --- Debug trace ---
    //
    // A check that takes longer than a screenshot is the thing worth seeing: the guard runs before *every*
    // vision step, so a slow one turns a bot that is working into a bot that looks hung, and the console's
    // account of that stall is otherwise a gap between two unrelated lines. That one is printed as it
    // happens.
    //
    // The other few hundred checks a second are not worth a line each — printing "checking" on entry and its
    // duration on exit would put two lines around every find in the log, which is the same drowning the
    // vision misses are collapsed to avoid. They are counted and reported as a run instead, so the trace
    // still says the guard is alive and roughly what it costs.

    /** Past this, one check is an event rather than overhead, and gets its own line. */
    private static final long SLOW_CHECK_MS = 500;

    /** The single run — there is one guard, so nothing distinguishes one check from another. */
    private static final String RUN_KEY = "check";

    private static final Trace.Runs CHECKS = new Trace.Runs();

    private static void trace(long millis) {
        if (!Debug.isEnabled()) return;
        if (millis >= SLOW_CHECK_MS) {
            // Close the quiet run first, so the slow line lands after the checks that preceded it, not
            // before them.
            report(CHECKS.flush(RUN_KEY));
            Debug.log("check took " + Trace.elapsed(millis));
            return;
        }
        report(CHECKS.tick(RUN_KEY));
    }

    private static void report(Trace.Runs.Run run) {
        if (run != null) {
            Trace.log("checked", run);
        }
    }
}
