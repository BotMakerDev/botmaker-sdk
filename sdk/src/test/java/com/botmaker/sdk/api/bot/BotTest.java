// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.bot.calls.Ending;
import com.botmaker.sdk.api.bot.Bot.StartMode;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.sdk.internal.bot.Watchdog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the {@link Bot#supervise} recovery loop. Since {@code supervise} never returns under normal
 * operation, the recovery hook throws a test-only {@link Error} (which supervise deliberately does NOT
 * catch — it only catches {@link RuntimeException}/{@link BotStuckException}) to break out after a few cycles.
 */
class BotTest {

    /** Error (not RuntimeException) so it escapes supervise's catch and ends the loop. */
    private static final class StopLoop extends Error {}

    @AfterEach
    void tearDown() {
        Watchdog.disable();
        Watchdog.reset();
    }

    @Test
    void recoveriesFailingInARowWaitLongerUpToAMinute() {
        assertEquals(Duration.ZERO, Bot.backOff(0));
        assertEquals(Duration.ZERO, Bot.backOff(1));
        assertEquals(Duration.ofSeconds(2), Bot.backOff(2));
        assertEquals(Duration.ofSeconds(4), Bot.backOff(3));
        assertEquals(Duration.ofSeconds(60), Bot.backOff(7));
        assertEquals(Duration.ofSeconds(60), Bot.backOff(500));
    }

    @Test
    void superviseCatchesStuckAndRunsRecoveryEachCycle() {
        AtomicInteger body = new AtomicInteger();
        AtomicInteger recovery = new AtomicInteger();
        assertThrows(StopLoop.class, () -> Bot.supervise(
                () -> { body.incrementAndGet(); throw new BotStuckException("stuck"); },
                () -> { if (recovery.incrementAndGet() >= 3) throw new StopLoop(); }));
        assertEquals(3, body.get(), "body re-runs after each recovery");
        assertEquals(3, recovery.get());
    }

    @Test
    void superviseCatchesGenericRuntimeCrash() {
        AtomicInteger recovery = new AtomicInteger();
        assertThrows(StopLoop.class, () -> Bot.supervise(
                () -> { throw new IllegalStateException("crash"); },
                () -> { if (recovery.incrementAndGet() >= 2) throw new StopLoop(); }));
        assertEquals(2, recovery.get());
    }

    @Test
    void superviseRunsStartGameThenGoHomeOnceAtColdStartBeforeTheLoop() {
        // The reported bug: Startup never ran on a normal launch. Cold start now runs startGame then goHome,
        // once, before the first body pass — so "launch the game in Startup" actually fires.
        StringBuilder order = new StringBuilder();
        java.util.List<StartMode> modes = new java.util.ArrayList<>();
        assertThrows(StopLoop.class, () -> Bot.supervise(
                () -> { order.append("B"); throw new StopLoop(); },   // body: end the loop on the first pass
                () -> order.append("H"),                              // goHome
                mode -> { modes.add(mode); order.append("S"); }));    // startGame
        assertEquals("SHB", order.toString(),
                "cold start = startGame then goHome, once, before the first body pass");
        assertEquals(java.util.List.of(StartMode.COLD), modes, "cold start hands startGame COLD");
    }

    @Test
    void aRecoveryThatGetsHomeDoesNotRestartTheGame() {
        StringBuilder order = new StringBuilder();
        AtomicInteger passes = new AtomicInteger();
        java.util.List<StartMode> modes = new java.util.ArrayList<>();
        assertThrows(StopLoop.class, () -> Bot.supervise(
                () -> {
                    order.append("B");
                    if (passes.incrementAndGet() >= 2) throw new StopLoop();
                    throw new BotStuckException("stuck");
                },
                () -> order.append("H"),                              // goHome
                mode -> {                                             // startGame
                    modes.add(mode);
                    order.append("S");
                }));
        // cold start S,H → body B (stuck) → recovery H, home reached → body B (StopLoop)
        assertEquals("SHBHB", order.toString());
        assertEquals(java.util.List.of(StartMode.COLD), modes, "home was reached: no restart");
    }

    @Test
    void aRecoveryWhoseGoHomeFailsRestartsTheGame() {
        StringBuilder order = new StringBuilder();
        AtomicInteger homes = new AtomicInteger();
        AtomicInteger starts = new AtomicInteger();
        java.util.List<StartMode> modes = new java.util.ArrayList<>();
        assertThrows(StopLoop.class, () -> Bot.supervise(
                () -> { order.append("B"); throw new BotStuckException("stuck"); },
                () -> {                                               // goHome: fine at cold start, then stuck
                    order.append("H");
                    if (homes.incrementAndGet() >= 2) throw new BotStuckException("goHome ran out of rounds");
                },
                mode -> {                                             // startGame
                    modes.add(mode);
                    order.append("S");
                    if (starts.incrementAndGet() >= 2) throw new StopLoop();  // stop on the recovery restart
                }));
        // cold start S,H → body B (stuck) → recovery H (throws) → restart S (StopLoop)
        assertEquals("SHBHS", order.toString());
        assertEquals(java.util.List.of(StartMode.COLD, StartMode.RESTART), modes,
                "cold start is COLD; the restart after a failed goHome is RESTART");
    }

    @Test
    void theLifecycleSuppliesTheLaunchStepItself() {
        // The lifecycle is what Bot.run drives: it must run the full cold start, launch step included. With no
        // target configured the launch is a documented no-op, so what is observable — and what would have been
        // lost silently had the step been dropped — is that goHome still runs once, before the first body pass.
        com.botmaker.sdk.internal.launch.Target.set((String) null);
        StringBuilder order = new StringBuilder();
        assertThrows(StopLoop.class, () -> Bot.lifecycle(
                () -> { order.append("B"); throw new StopLoop(); },
                () -> order.append("H"), null));
        assertEquals("HB", order.toString(),
                "cold start runs the configured target then goHome, before the first body pass");
    }

    /** A run with no plan looks at the game at the cold start and every pass, and does nothing else. */
    @Test
    void aRunWithNoPlanOnlyLooksAtTheGame() {
        com.botmaker.sdk.internal.launch.Target.set((String) null);
        AtomicInteger looks = new AtomicInteger();
        Runnable look = () -> {
            if (looks.incrementAndGet() == 3) throw new StopLoop();
        };
        assertThrows(StopLoop.class, () -> Bot.lifecycle(Bot.watch(look, () -> false), look, null));
        assertEquals(3, looks.get(), "the cold start's look, then one per pass");
    }

    /** A look that fails is looked at again by the recovery, and a second failure restarts the game, then looks. */
    @Test
    void aRunWithNoPlanRestartsTheGameItCannotLookAt() {
        com.botmaker.sdk.internal.launch.Target.set((String) null);
        StringBuilder order = new StringBuilder();
        AtomicInteger looks = new AtomicInteger();
        Runnable look = () -> {
            int at = looks.incrementAndGet();
            order.append(at);
            if (at == 2 || at == 3) throw new IllegalStateException("no frame");
            if (at == 5) throw new StopLoop();
        };
        assertThrows(StopLoop.class, () -> Bot.lifecycle(Bot.watch(look, () -> false), look, null));
        // 1 cold start; 2 the pass fails; 3 the recovery's look fails too, so a restart, then 4 its home look; 5 a pass.
        assertEquals("12345", order.toString());
    }

    /** A window source with no window answers null and throws nothing: looked at a few times, then one restart. */
    @Test
    void aRunWithNoPlanRestartsTheGameWhoseWindowIsGone() {
        GameWindow window = new GameWindow();
        List<StartMode> starts = new ArrayList<>();
        AtomicInteger looks = new AtomicInteger();
        Runnable look = () -> {
            looks.incrementAndGet();
            window.capture();
            if (starts.size() == 2 || looks.get() > 8) throw new StopLoop();
        };
        assertThrows(StopLoop.class, () -> Bot.supervise(
                Bot.watch(look, () -> Bot.gameGone(window, true, () -> false)), look, mode -> {
                    starts.add(mode);
                    window.open = mode == StartMode.RESTART;
                }));
        assertEquals(List.of(StartMode.COLD, StartMode.RESTART), starts, "one restart");
        assertEquals(1 + Bot.GONE_LOOKS + 1, looks.get(), "the cold start's, those that found it gone, one after");
    }

    /** One look without the window is no dead game: a game changes its window as it loads. */
    @Test
    void aWindowBackBeforeTheLastLookIsNoRestart() {
        AtomicInteger passes = new AtomicInteger();
        Runnable watch = Bot.watch(() -> { }, () -> passes.incrementAndGet() % Bot.GONE_LOOKS != 0);
        for (int i = 0; i < Bot.GONE_LOOKS + 1; i++) watch.run();
        assertFalse(Watchdog.takeRestartNext());
    }

    @Test
    void onlyALaunchedGameWithNoWindowAndNoProcessIsGone() {
        GameWindow window = new GameWindow();
        assertTrue(Bot.gameGone(window, true, () -> false));
        assertFalse(Bot.gameGone(window, true, () -> true), "minimized, or still opening its window");
        assertFalse(Bot.gameGone(window, false, () -> false), "nothing to launch again");
        assertFalse(Bot.gameGone(CaptureSource.desktop(), true, () -> false), "the desktop is no game's window");
        window.open = true;
        assertFalse(Bot.gameGone(window, true, () -> false));
    }

    /** A window source whose window is open or not, and whose picture is null either way. */
    private static final class GameWindow implements CaptureSource {
        private boolean open;

        @Override
        public BufferedImage capture() {
            return null;
        }

        @Override
        public Point origin() {
            return new Point(0, 0);
        }

        @Override
        public boolean isPresent() {
            return open;
        }

        @Override
        public boolean hasWindowIdentity() {
            return true;
        }
    }

    @Test
    void theSetupRunsOnceAtTheFirstStartAndARestartSkipsIt() {
        com.botmaker.sdk.internal.launch.Target.set((String) null);
        StringBuilder order = new StringBuilder();
        AtomicInteger passes = new AtomicInteger();
        assertThrows(StopLoop.class, () -> Bot.lifecycle(() -> {
            order.append("B");
            if (passes.incrementAndGet() == 1) throw new IllegalStateException("crash");
            throw new StopLoop();
        }, () -> order.append("H"), () -> order.append("S")));
        // Cold start: setup, home, body. The crash: home, reached, so no restart and no setup again; body.
        assertEquals("SHBHB", order.toString());
    }

    @Test
    void aSetupThatThrewRunsAgainAfterTheRestartAndHomeFollowsIt() {
        com.botmaker.sdk.internal.launch.Target.set((String) null);
        StringBuilder order = new StringBuilder();
        AtomicInteger setups = new AtomicInteger();
        assertThrows(StopLoop.class, () -> Bot.lifecycle(() -> {
            order.append("B");
            throw new StopLoop();
        }, () -> order.append("H"), () -> {
            order.append("S");
            if (setups.incrementAndGet() == 1) throw new IllegalStateException("settings did not open");
        }));
        // Cold start: setup throws, so the game restarts: setup again, home. Then the body.
        assertEquals("SSHB", order.toString());
    }

    @Test
    void aSetupThatThrewMidRunRunsAfterTheRecoveryGetsHome() {
        com.botmaker.sdk.internal.launch.Target.set((String) null);
        StringBuilder order = new StringBuilder();
        AtomicInteger setups = new AtomicInteger();
        AtomicInteger passes = new AtomicInteger();
        assertThrows(StopLoop.class, () -> Bot.lifecycle(() -> {
            order.append("B");
            if (passes.incrementAndGet() >= 2) throw new StopLoop();
            throw new IllegalStateException("crash");
        }, () -> order.append("H"), () -> {
            order.append("S");
            if (setups.incrementAndGet() <= 2) throw new IllegalStateException("settings did not open");
        }));
        // Cold start: setup throws; restart: setup throws again (the recovery failed); body crashes; recovery: home
        // reached, so no restart, and the setup still owed runs there; body.
        assertEquals("SSBHSB", order.toString());
    }

    @Test
    void aStopDuringRecoveryEndsTheRunQuietly() {
        // A setup's Bot.stop("…") after a restart stops the bot from inside the recovery: supervise returns, nothing
        // escapes.
        AtomicInteger body = new AtomicInteger();
        Bot.supervise(() -> {
            body.incrementAndGet();
            throw new IllegalStateException("crash");
        }, () -> Bot.stop("Set the game to windowed."));
        assertEquals(1, body.get(), "the body is not run again after the recovery stopped the bot");
    }

    @Test
    void stopBreaksTheLoopAndSuperviseReturnsWithoutRecovering() {
        // Bot.stop() is the clean exit: supervise returns normally (no StopLoop needed) and never recovers.
        AtomicInteger body = new AtomicInteger();
        AtomicInteger recovery = new AtomicInteger();
        Bot.supervise(
                () -> { if (body.incrementAndGet() >= 3) Bot.stop(); },
                recovery::incrementAndGet);
        assertEquals(3, body.get(), "body runs until it calls stop()");
        assertEquals(0, recovery.get(), "stop() is a clean exit, not a crash — recovery must not run");
    }

    @Test
    void anEndingFailedEndsTheRunWithNoRecovery() {
        // Ending.fail is the run's end, its words the caller's: no recovery swallows it, in the loop or the start-up.
        AtomicInteger recovery = new AtomicInteger();
        Ending.Failed loop = assertThrows(Ending.Failed.class, () -> Bot.supervise(
                () -> Ending.fail("the plan cannot go on"), recovery::incrementAndGet));
        assertEquals("the plan cannot go on", loop.why());
        assertEquals(0, recovery.get(), "not recovered");
        assertThrows(Ending.Failed.class, () -> Bot.supervise(recovery::incrementAndGet, recovery::incrementAndGet,
                mode -> Ending.fail("no game")));
        assertEquals(0, recovery.get(), "nor at the cold start");
        assertThrows(Ending.Failed.class, () -> Bot.supervise(
                () -> { throw new IllegalStateException("crash"); }, () -> Ending.fail("cannot get home")));
    }

    @Test
    void stopDuringColdStartEndsTheBotBeforeTheLoopRuns() {
        AtomicInteger body = new AtomicInteger();
        AtomicInteger recovery = new AtomicInteger();
        Bot.supervise(
                body::incrementAndGet,                 // body: must never run
                recovery::incrementAndGet,             // goHome (recovery half)
                mode -> Bot.stop());                   // startGame stops during cold start
        assertEquals(0, body.get(), "a stop() during cold start ends the bot before the first body pass");
        assertEquals(0, recovery.get(), "and does not route through recovery");
    }

    @Test
    void aFailedColdStartRoutesThroughRecoveryInsteadOfAborting() {
        StringBuilder order = new StringBuilder();
        AtomicInteger starts = new AtomicInteger();
        assertThrows(StopLoop.class, () -> Bot.supervise(
                () -> { order.append("B"); throw new StopLoop(); },   // body ends the loop
                () -> order.append("H"),                              // goHome
                mode -> {                                             // startGame
                    order.append("S");
                    if (starts.incrementAndGet() == 1) throw new IllegalStateException("cold start boom");
                }));
        // cold start S (throws) → restart S, no home to go to yet → loop body B (StopLoop)
        assertEquals("SSB", order.toString());
    }
}
