// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.shared.emulator.SystemDialog;
import com.botmaker.shared.emulator.SystemDialog.Shown;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameSmokeTest {

    private static final Optional<Shown> HUNG = Optional.of(new Shown(SystemDialog.NOT_RESPONDING, true));

    @Test
    void hungOnlyWithTheGamesDialogUpAndItsMainThreadFlat() {
        assertTrue(GameSmoke.hung(HUNG, () -> false));
        assertFalse(GameSmoke.hung(HUNG, () -> true), "working under its dialog: loading, not hung");
        assertFalse(GameSmoke.hung(Optional.empty(), () -> false), "no dialog");
        assertFalse(GameSmoke.hung(Optional.of(new Shown(SystemDialog.NOT_RESPONDING, false)), () -> false),
                "another app's dialog");
        assertFalse(GameSmoke.hung(Optional.of(new Shown(SystemDialog.CRASHED, true)), () -> false), "a crash");
    }

    @Test
    void aKeyTakenEndsTheWatchAtOnceAndAKeyHeldWatchesForTheDialog() {
        long[] clock = {0};
        int[] looks = {0};
        assertFalse(GameSmoke.watch(0, CompletableFuture.completedFuture(20L), () -> {
            looks[0]++;
            return Optional.empty();
        }, () -> false, () -> clock[0]));
        assertEquals(0, looks[0], "the key came back at once: nothing watched");

        // A key held: the dialog comes up on the second look, the main thread flat.
        int[] second = {0};
        assertTrue(GameSmoke.watch(0, new CompletableFuture<>(), () -> ++second[0] < 2 ? Optional.empty() : HUNG,
                () -> false, () -> clock[0]));

        // A key back only after five seconds, with the dialog it waited on: still told hung.
        assertTrue(GameSmoke.watch(0, CompletableFuture.completedFuture(5_000L), () -> HUNG, () -> false,
                () -> clock[0]));

        // A key held and no dialog: the watch ends at its time, not hung.
        long start = System.nanoTime();
        assertFalse(GameSmoke.watch(0, new CompletableFuture<>(), Optional::empty, () -> false,
                () -> clock[0] += GameSmoke.WATCH_MS / 2));
        assertTrue(System.nanoTime() - start < 5_000_000_000L);
    }

    @Test
    void theReportSaysSinceWhenAndThatTheSetupIsFine() {
        assertEquals(Optional.of("2026-12-09"), GameSmoke.updatedOn(
                "    firstInstallTime=2026-12-08 10:00:01\n    lastUpdateTime=2026-12-09 19:06:16\n"));
        assertEquals(Optional.empty(), GameSmoke.updatedOn("Unable to find package"));
        assertEquals("Sword x Staff stops responding when touched since its update on 2026-12-09. Your setup is fine;"
                + " this needs a fix from the game's developer. The run stopped instead of restarting it again.",
                GameSmoke.report("Sword x Staff", Optional.of("2026-12-09")));
        assertTrue(GameSmoke.report("Sword x Staff", Optional.empty()).startsWith(
                "Sword x Staff stops responding when touched since its last update."));
    }
}
