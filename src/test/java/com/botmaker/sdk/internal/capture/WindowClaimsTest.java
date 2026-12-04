// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.capture;

import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.sdk.internal.config.HostAxis;
import com.botmaker.shared.capture.GenericWindow;
import com.botmaker.shared.launch.WindowIdentity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Two runs of one game on this desktop, each in its own window (run places phase 6). */
class WindowClaimsTest {

    private static final WindowIdentity GAME = WindowIdentity.parse("game.exe");
    private static final GenericWindow FIRST = window(0x3a00007L, "Game - Account 1");
    private static final GenericWindow SECOND = window(0x3c00004L, "Game - Account 2");

    private static GenericWindow window(long id, String title) {
        return new GenericWindow(id, title, new Rectangle(0, 0, 800, 600), 90, "game.exe");
    }

    /** The lock of this desktop's window {@code id}. */
    private static Lock of(String id) {
        return Lock.alone(Scope.of(HostAxis.PC, "this-pc").and(HostAxis.WINDOW, id));
    }

    @AfterEach
    void tearDown() {
        WindowClaims.resetForTesting();
    }

    @Test
    void thePickClaimsItsWindowOnceAndKeepsItWhileItIsOpen() {
        List<Lock> asked = new ArrayList<>();
        WindowClaims.claimWithForTesting(asked::add, lock -> {});

        assertSame(FIRST, WindowClaims.pick(GAME, List.of(FIRST, SECOND)).orElseThrow());
        assertSame(FIRST, WindowClaims.pick(GAME, List.of(SECOND, FIRST)).orElseThrow());
        assertEquals(List.of(of("3a00007")), asked, "taken once, not on every capture");
    }

    @Test
    void aWindowAnotherRunClaimedIsPassedForTheNext() {
        List<Lock> asked = new ArrayList<>();
        WindowClaims.claimWithForTesting(lock -> asked.add(lock) && !lock.equals(of("3a00007")), lock -> {});

        assertSame(SECOND, WindowClaims.pick(GAME, List.of(FIRST, SECOND)).orElseThrow());
        assertEquals(List.of(of("3a00007"), of("3c00004")), asked);
    }

    @Test
    void everyWindowAnotherRunsGivesNoneAndAClosedPickIsReplacedAndFreed() {
        WindowClaims.claimWithForTesting(lock -> false, lock -> {});
        assertEquals(Optional.empty(), WindowClaims.pick(GAME, List.of(FIRST, SECOND)));

        List<Lock> released = new ArrayList<>();
        WindowClaims.claimWithForTesting(lock -> true, released::add);
        WindowClaims.pick(GAME, List.of(FIRST));
        assertSame(SECOND, WindowClaims.pick(GAME, List.of(SECOND)).orElseThrow(), "its window closed: pick again");
        assertEquals(List.of(of("3a00007")), released);
    }

    @Test
    void aClosedPickIsFreedEvenWhenNoOtherWindowIsOpen() {
        List<Lock> released = new ArrayList<>();
        WindowClaims.claimWithForTesting(lock -> true, released::add);
        WindowClaims.pick(GAME, List.of(FIRST));

        assertEquals(Optional.empty(), WindowClaims.pick(GAME, List.of()));
        assertEquals(List.of(of("3a00007")), released, "X11 reuses ids: another run's new window may get it");
        WindowClaims.pick(GAME, List.of());
        assertEquals(1, released.size(), "freed once");
    }
}
