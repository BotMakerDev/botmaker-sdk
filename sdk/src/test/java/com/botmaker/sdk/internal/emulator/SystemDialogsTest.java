// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.emulator.SystemDialogs.Act;
import com.botmaker.sdk.internal.emulator.SystemDialogs.Count;
import com.botmaker.shared.emulator.SystemDialog;
import com.botmaker.shared.emulator.SystemDialog.Shown;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemDialogsTest {

    private static final Optional<Shown> HUNG = Optional.of(new Shown(SystemDialog.NOT_RESPONDING, true));

    @Test
    void anOwedRestartIsSaidOnceAndARestartForgetsOneOwedMeanwhile() {
        SystemDialogs.clear();
        SystemDialogs.owe("The game no longer runs, com.ldmnq.launcher3 is in front: restarting it");
        SystemDialogs.owe("a second reason");
        BotStuckException stuck = assertThrows(BotStuckException.class, Watchdog::owedRestart);
        assertEquals("The game no longer runs, com.ldmnq.launcher3 is in front: restarting it", stuck.getMessage());
        assertTrue(Watchdog.takeRestartNext(), "the recovery restarts rather than walking home");
        assertDoesNotThrow(Watchdog::owedRestart, "said once");

        SystemDialogs.owe("seen gone between the restart's stop and start");
        Watchdog.restarted();
        assertDoesNotThrow(Watchdog::owedRestart);
    }

    @Test
    void aGameThatStopsAnsweringIsWaitedForTwiceThenRestarted() {
        Count count = new Count();
        assertEquals(Act.BACK, count.seen(HUNG, 0));
        assertEquals(Act.NOTHING, count.seen(Optional.empty(), 5_000));
        assertEquals(Act.BACK, count.seen(HUNG, 10_000));
        assertEquals(Act.NOTHING, count.seen(Optional.empty(), 15_000));
        assertEquals(Act.BACK_AND_RESTART, count.seen(HUNG, 20_000));
        assertEquals(Act.BACK, count.seen(HUNG, 25_000), "a restart counts again from none");
    }

    /** Each Wait pressed closes its dialog: the next seen is another, though no look found the game clear between. */
    @Test
    void dialogsAnsweredOneAfterAnotherCountEach() {
        Count count = new Count();
        assertEquals(Act.BACK, count.seen(HUNG, 0));
        count.answered();
        assertEquals(Act.BACK, count.seen(HUNG, 6_000));
        count.answered();
        assertEquals(Act.BACK_AND_RESTART, count.seen(HUNG, 12_000));
    }

    /** The minute is the dialog's own: one that shows long after another was closed is waited on as the first was. */
    @Test
    void aDialogLongAfterAnotherIsWaitedOnToo() {
        Count looked = new Count();
        assertEquals(Act.BACK, looked.seen(HUNG, 0));
        assertEquals(Act.NOTHING, looked.seen(Optional.empty(), 2_000));
        assertEquals(Act.BACK, looked.seen(HUNG, 70_000));

        Count answered = new Count();
        assertEquals(Act.BACK, answered.seen(HUNG, 0));
        answered.answered();
        assertEquals(Act.BACK, answered.seen(HUNG, 70_000));
        assertEquals(Act.BACK_AND_RESTART, answered.seen(HUNG, 70_000 + SystemDialogs.HUNG_MS), "its own minute");
    }

    /** A game that worked under its dialog and then stands still has its minute from the first look that found it so. */
    @Test
    void aGameThatStopsWorkingUnderItsDialogIsRestartedAMinuteLater() {
        Count count = new Count();
        assertEquals(Act.BACK, count.seen(HUNG, 0, true));
        assertEquals(Act.BACK, count.seen(HUNG, 10_000));
        assertEquals(Act.BACK, count.seen(HUNG, 40_000));
        assertEquals(Act.BACK_AND_RESTART, count.seen(HUNG, 10_000 + SystemDialogs.HUNG_MS));
    }

    /** A game that works under its dialogs is waited on, past the three times, until it has worked three minutes. */
    @Test
    void aGameThatWorksIsWaitedOnUntilItHasWorkedTooLong() {
        Count count = new Count();
        for (long at = 0; at < SystemDialogs.WORKING_MS; at += 6_000) {
            assertEquals(Act.BACK, count.seen(HUNG, at, true));
            count.answered();
        }
        assertEquals(Act.BACK_AND_RESTART, count.seen(HUNG, SystemDialogs.WORKING_MS, true));
    }

    /** Dialogs while it worked count for nothing once it stops: three idle ones restart it. */
    @Test
    void workingDialogsCountNothingTowardTheThree() {
        Count count = new Count();
        assertEquals(Act.BACK, count.seen(HUNG, 0, true));
        count.answered();
        assertEquals(Act.BACK, count.seen(HUNG, 6_000, true));
        count.answered();
        assertEquals(Act.BACK, count.seen(HUNG, 12_000, false));
        count.answered();
        assertEquals(Act.BACK, count.seen(HUNG, 18_000, false));
        count.answered();
        assertEquals(Act.BACK_AND_RESTART, count.seen(HUNG, 24_000, false));
    }

    @Test
    void theGamesCpuTimeIsReadFromItsStatAndItsFocus() {
        String stat = "7871 (zjcs android) S 366 366 0 0 -1 4194624 595569 10079 83 11 17412 2857 8 30 10 -10";
        assertEquals(17412 + 2857, GameCpu.ticks(stat).getAsLong(), "a name with a space");
        assertEquals(OptionalLong.empty(), GameCpu.ticks("cat: /proc//stat: No such file"));
        assertEquals(Optional.of("com.zjcs.android.us"), GameCpu.focusedApp(
                "  mFocusedApp=ActivityRecord{2001a57 u0 com.zjcs.android.us/com.leiting.unity.AppActivity t31}"));
    }

    /** Stuck again right after the restart it ordered: the run stops instead of restarting it again. */
    @Test
    void aGameStuckAgainRightAfterItsRestartStopsTheRun() {
        Count count = new Count();
        hangThreeTimes(count, 0, Act.BACK_AND_RESTART);
        count.restarted(30_000);
        hangThreeTimes(count, 40_000, Act.STOP);
    }

    /** Stuck again only after CALM_MS: a restart helped for a while, so it is restarted again. */
    @Test
    void aGameStuckLongAfterItsRestartIsRestartedAgain() {
        Count count = new Count();
        hangThreeTimes(count, 0, Act.BACK_AND_RESTART);
        count.restarted(30_000);
        hangThreeTimes(count, 30_000 + SystemDialogs.CALM_MS, Act.BACK_AND_RESTART);
    }

    /** A restart it did not order (a walk home that failed) makes a hang after it no reason to stop. */
    @Test
    void aRestartItDidNotOrderStopsNothing() {
        Count count = new Count();
        count.restarted(0);
        hangThreeTimes(count, 10_000, Act.BACK_AND_RESTART);
    }

    private static void hangThreeTimes(Count count, long from, Act last) {
        assertEquals(Act.BACK, count.seen(HUNG, from));
        count.answered();
        assertEquals(Act.BACK, count.seen(HUNG, from + 6_000));
        count.answered();
        assertEquals(last, count.seen(HUNG, from + 12_000));
    }

    /** A Wait that missed leaves one dialog up across looks: it counts once, and a minute of it restarts. */
    @Test
    void oneDialogStillUpCountsOnce() {
        Count count = new Count();
        for (long at = 0; at < SystemDialogs.HUNG_MS; at += 2_000) assertEquals(Act.BACK, count.seen(HUNG, at));
        assertEquals(Act.BACK_AND_RESTART, count.seen(HUNG, SystemDialogs.HUNG_MS));
    }

    @Test
    void aMinuteOfNotAnsweringRestartsItWhateverTheCount() {
        Count count = new Count();
        assertEquals(Act.BACK, count.seen(HUNG, 0));
        assertEquals(Act.BACK_AND_RESTART, count.seen(HUNG, SystemDialogs.HUNG_MS));
    }

    @Test
    void aCalmSpellForgetsTheEarlierOnes() {
        Count count = new Count();
        count.seen(HUNG, 0);
        count.seen(HUNG, 1_000);
        count.seen(Optional.empty(), 1_000 + SystemDialogs.CALM_MS + 1);
        assertEquals(Act.BACK, count.seen(HUNG, 1_000 + SystemDialogs.CALM_MS + 2));
    }

    @Test
    void aCrashRestartsAtOnceAndAPermissionIsDenied() {
        Count count = new Count();
        assertEquals(Act.BACK_AND_RESTART, count.seen(Optional.of(new Shown(SystemDialog.CRASHED, true)), 0));
        assertEquals(Act.BACK, count.seen(Optional.of(new Shown(SystemDialog.PERMISSION, true)), 0));
    }

    @Test
    void anotherAppThatStopsAnsweringIsClosedAndNeverRestartsTheGame() {
        Count count = new Count();
        Optional<Shown> other = Optional.of(new Shown(SystemDialog.NOT_RESPONDING, false));
        for (int i = 0; i < 5; i++) assertEquals(Act.BACK, count.seen(other, i * 1_000L));
        assertEquals(Act.BACK, count.seen(Optional.of(new Shown(SystemDialog.CRASHED, false)), 6_000));
    }

    @Test
    void anInputThatWaitsOnTheGameHasItsDialogsLookedAtBesideIt() {
        AtomicInteger looks = new AtomicInteger();
        SystemDialogs.whileWaiting(() -> sleep(400), looks::incrementAndGet, 50);
        assertEquals(1, looks.get(), "looked at once it waited past its time, then every two seconds");

        looks.set(0);
        SystemDialogs.whileWaiting(() -> {}, looks::incrementAndGet, 200);
        sleep(400);
        assertEquals(0, looks.get(), "an input that answered at once is not looked beside, nor after");
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
