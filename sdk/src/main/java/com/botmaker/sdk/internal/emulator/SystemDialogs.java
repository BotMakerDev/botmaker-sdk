// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.shared.emulator.SystemDialog;
import com.botmaker.shared.emulator.SystemDialog.Shown;

import com.botmaker.shared.emulator.tree.TreeReaders;
import com.botmaker.shared.emulator.tree.UiTree;

import java.awt.Point;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Answers Android's own dialogs over the game while a bot runs, so no bot maps them (the user's call, 2026-11-01):
 * Wait on "isn't responding", Close app on "keeps stopping", Allow on a permission (2026-11-02), each pressed by its id in the
 * whole tree ({@link SystemDialog#answerIn}), else Back. A permission asked on a phone is left up for its owner
 * ({@link Emulator#leftAsIs}, 2026-12-25). A crash, or a game
 * that stops answering {@value #HUNG_TIMES} times or for {@value #HUNG_MS} ms, owes a restart, which
 * {@link com.botmaker.sdk.internal.bot.Watchdog#checkpoint()} turns into the run's recovery. With no dialog up, an
 * app of the emulator's own over the game is put behind it again ({@link GameInFront}).
 *
 * <p>Asked at most every {@value #EVERY_MS} ms, from {@link EmulatorSource#capture()} while the run's watchdog is
 * on, on a thread of its own: a capture never waits for {@code dumpsys}.
 */
public final class SystemDialogs {

    static final long EVERY_MS = 2_000;
    static final int HUNG_TIMES = 3;
    static final long HUNG_MS = 60_000;
    /** How long without "isn't responding" before its count starts again. */
    static final long CALM_MS = 120_000;
    /** How long a game that keeps working under "isn't responding" is waited on before it is restarted all the same. */
    static final long WORKING_MS = 180_000;
    /** The share of one core a game uses for it to count as working, not stuck: 20% of the clock's 100 ticks a second. */
    static final long WORKING_TICKS = 20;
    private static final int KEYCODE_BACK = 4;

    /** What a look at the focus asks for. */
    enum Act { NOTHING, BACK, BACK_AND_RESTART, STOP }

    /**
     * The "isn't responding" count across looks: a dialog counts once when it shows, however many looks find it
     * still up (a tap that missed); one up for {@value #HUNG_MS} ms restarts the game by itself.
     */
    static final class Count {
        private int times;
        /** Since when the dialog now up has been found over a game that stands still, or {@link #NOT_STUCK}. */
        private long since = NOT_STUCK;
        private static final long NOT_STUCK = -1;
        private long last;
        /** Whether the last look found the game's "isn't responding" up. */
        private boolean up;

        /** Since when the game has been found working under its "isn't responding", or {@link #NOT_WORKING}. */
        private long workingSince = NOT_WORKING;
        private static final long NOT_WORKING = -1;

        /** Whether its last answer ordered a restart for a game stuck under "isn't responding". */
        private boolean ordered;
        /** When the restart it ordered ended, or {@link #NEVER}. */
        private long restartedAt = NEVER;
        private static final long NEVER = -1;

        synchronized Act seen(Optional<Shown> shown, long now) {
            return seen(shown, now, false);
        }

        /**
         * {@code working}: whether the game used the CPU just now, so it is busy rather than stuck. A game that loads
         * on its main thread holds every touch past Android's five seconds (Sword x Staff under ARM translation,
         * 2026-12-11): its dialog is waited on and counts toward no restart, until it has worked for
         * {@value #WORKING_MS} ms.
         */
        synchronized Act seen(Optional<Shown> shown, long now, boolean working) {
            boolean hung = shown.isPresent() && shown.get().theApps()
                    && shown.get().dialog() == SystemDialog.NOT_RESPONDING;
            boolean wasUp = up;
            up = hung;
            if (shown.isEmpty()) {
                if (now - last > CALM_MS) {
                    times = 0;
                    workingSince = NOT_WORKING;
                }
                return Act.NOTHING;
            }
            if (hung && working) {
                if (workingSince == NOT_WORKING) workingSince = now;
                since = NOT_STUCK;
                last = now;
                if (now - workingSince < WORKING_MS) return Act.BACK;
                times = 0;
                workingSince = NOT_WORKING;
                up = false;
                return Act.BACK_AND_RESTART;
            } else if (hung) {
                workingSince = NOT_WORKING;
            }
            // Another app's dialog is closed and says nothing about the game.
            if (!shown.get().theApps()) return Act.BACK;
            return switch (shown.get().dialog()) {
                case PERMISSION -> Act.BACK;
                case CRASHED -> {
                    times = 0;
                    yield Act.BACK_AND_RESTART;
                }
                case NOT_RESPONDING -> {
                    if (!wasUp || since == NOT_STUCK) since = now;
                    if (!wasUp) times++;
                    last = now;
                    if (times < HUNG_TIMES && now - since < HUNG_MS) yield Act.BACK;
                    times = 0;
                    up = false;
                    // Stuck again within CALM_MS of the restart it ordered: a restart does not help, so the run stops
                    // instead of restarting it again (2026-12-11).
                    if (restartedAt != NEVER && now - restartedAt < CALM_MS) {
                        restartedAt = NEVER;
                        yield Act.STOP;
                    }
                    ordered = true;
                    yield Act.BACK_AND_RESTART;
                }
            };
        }

        /** A restart of the game ended at {@code now}: the one it ordered, if it ordered one. */
        synchronized void restarted(long now) {
            if (ordered) restartedAt = now;
            ordered = false;
        }

        /** Forgets a restart it ordered: an earlier run's is not this run's. */
        synchronized void forgetRestart() {
            ordered = false;
            restartedAt = NEVER;
        }

        /**
         * Its button was pressed: the dialog is gone, so the next one seen is another, though no look came between
         * (Sword x Staff, 2026-12-11: eight in 46 s, each Wait answered, counted as one).
         */
        synchronized void answered() {
            up = false;
        }
    }

    /** Forgets what an earlier run left owed: a run starts with none. */
    public static void clear() {
        restartOwed = null;
        stopOwed = null;
        COUNT.forgetRestart();
    }

    /** A restart of the game ended: it paid any restart owed meanwhile, and a hang soon after it stops the run. */
    public static void restarted() {
        restartOwed = null;
        COUNT.restarted(System.currentTimeMillis());
    }

    private static final Count COUNT = new Count();
    private static final AtomicLong ASKED = new AtomicLong();
    private static final AtomicBoolean ASKING = new AtomicBoolean();
    private static volatile String restartOwed;
    private static volatile String stopOwed;
    private static volatile boolean tried;

    private SystemDialogs() {}

    /**
     * Whether a try of the bot ({@code Bot.trial}: ▶ Try, the setup walk) is going, which answers Android's dialogs as
     * a supervised run does: a fresh boot's "System UI isn't responding" over the game stopped the setup walk on
     * 2026-12-07. Studio's look tools run no try and still never answer one.
     */
    public static void trying(boolean on) {
        tried = on;
    }

    /** Whether captures answer Android's dialogs: a supervised run's, or a try's. */
    static boolean answering() {
        return tried || Watchdog.isEnabled();
    }

    /**
     * How long an input may wait on the game before Android's dialogs are looked at beside it: Android puts up "isn't
     * responding" five seconds after a touch the game did not take.
     */
    static final long STUCK_MS = 7_000;
    private static final ScheduledExecutorService LATER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "system-dialogs-stuck");
        t.setDaemon(true);
        return t;
    });
    /**
     * Runs {@code input} on {@code emu}, and while it waits on the game past {@value #STUCK_MS} ms looks for Android's
     * dialog every {@value #EVERY_MS} ms and answers it: a touch to a game that hangs holds the shell captures and
     * looks go through, so the run saw "isn't responding" only once the touch was given up (Sword x Staff, 2026-12-10).
     */
    static void during(Emulator emu, Runnable input) {
        if (!answering()) {
            input.run();
            return;
        }
        whileWaiting(input, () -> {
            // One look at a time, the captures' watch included: a dialog is answered once. Everything it reads and
            // presses goes beside the held shell, the tree too (a dump), which the stuck input holds.
            if (!answering() || !ASKING.compareAndSet(false, true)) return;
            try {
                answer(emu, () -> TreeReaders.dumpAside(emu.device()));
            } catch (Exception e) {
                Debug.log("Android's dialogs could not be read beside a stuck input: " + e.getMessage());
            } finally {
                ASKING.set(false);
            }
        }, STUCK_MS);
    }

    /** Runs {@code input}, and {@code look} every {@value #EVERY_MS} ms from {@code afterMs} on while it goes. */
    static void whileWaiting(Runnable input, Runnable look, long afterMs) {
        ScheduledFuture<?> looking = LATER.scheduleWithFixedDelay(look, afterMs, EVERY_MS, TimeUnit.MILLISECONDS);
        try {
            input.run();
        } finally {
            looking.cancel(false);
        }
    }

    /** Looks for a dialog over {@code emu}'s app unless one was looked for in the last {@value #EVERY_MS} ms. */
    static void watch(Emulator emu, Supplier<Optional<UiTree>> wholeTree) {
        long now = System.currentTimeMillis();
        long asked = ASKED.get();
        if (now - asked < EVERY_MS || !ASKED.compareAndSet(asked, now)) return;
        if (!ASKING.compareAndSet(false, true)) return;
        Thread.ofVirtual().name("system-dialogs").start(() -> {
            boolean none;
            try {
                none = !answer(emu, wholeTree);
            } finally {
                ASKING.set(false);
            }
            // Outside the look: it goes through the held shell, and must not keep a stuck input's look waiting.
            if (none) GameInFront.keep(emu);
        });
    }

    /** Answers the dialog up, if any: whether there was one. */
    static boolean answer(Emulator emu, Supplier<Optional<UiTree>> wholeTree) {
        Optional<Shown> shown = emu.device().systemDialog();
        boolean working = shown.filter(s -> s.theApps() && s.dialog() == SystemDialog.NOT_RESPONDING).isPresent()
                && GameCpu.working(emu.device());
        Act act = COUNT.seen(shown, System.currentTimeMillis(), working);
        if (act == Act.NOTHING) return false;
        SystemDialog dialog = shown.get().dialog();
        String said = "Android says " + (shown.get().theApps() ? "the game " : "another app ") + dialog.said()
                + (working ? " while it works" : "");
        // Neither Allow nor Back, which would answer it as well.
        if (dialog == SystemDialog.PERMISSION && emu.leftAsIs()) {
            Debug.log(said + ": left to the phone's owner");
            return true;
        }
        // Its button, read off the tree; Back only when the tree cannot be read (it leaves an ANR up). Pressed beside
        // the held shell, which an input to the hung game may still hold.
        // Read before the answer, which may bring another app in front.
        if (act == Act.STOP && stopOwed == null) stopOwed = hangReport(emu);
        Optional<Point> answer = wholeTree.get().flatMap(dialog::answerIn);
        if (answer.isPresent()) {
            Debug.log(said + ": answered");
            emu.device().tapAside(answer.get().x, answer.get().y);
            COUNT.answered();
        } else {
            Debug.log(said + ": Back");
            emu.device().keyAside(KEYCODE_BACK);
        }
        if (act == Act.BACK_AND_RESTART) restartOwed = said + (dialog == SystemDialog.CRASHED ? "" : " again")
                + ": restarting it";
        return true;
    }

    /** Why the run stops: the game in focus hangs again right after its restart. */
    private static String hangReport(Emulator emu) {
        try {
            Optional<String> pkg = GameCpu.focusedApp(emu.device().aside("dumpsys window displays | grep mFocusedApp"));
            if (pkg.isPresent()) return GameSmoke.report(emu.device(), pkg.get());
        } catch (RuntimeException unread) {
            Debug.log("the game in focus could not be read: " + unread.getMessage());
        }
        return GameSmoke.report("The game", Optional.empty());
    }

    /** Why the run must stop, once: Android said the game hangs again right after the restart it ordered. */
    public static Optional<String> takeStop() {
        String owed = stopOwed;
        stopOwed = null;
        return Optional.ofNullable(owed);
    }

    /** Owes a restart for {@code why}, unless one is owed already: the first reason is the one said. */
    static void owe(String why) {
        if (restartOwed == null) restartOwed = why;
    }

    /** Why the game must be restarted, once: the next call answers empty until a dialog owes one again. */
    public static Optional<String> takeRestart() {
        String owed = restartOwed;
        restartOwed = null;
        return Optional.ofNullable(owed);
    }
}
