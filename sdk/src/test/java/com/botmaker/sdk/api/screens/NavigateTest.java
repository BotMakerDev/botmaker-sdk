// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.WindowGame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a bot's own calls answer with a window over the page. */
class NavigateTest {

    @TempDir
    Path tmp;
    private WindowGame game;

    @BeforeEach
    void play() {
        game = new WindowGame(tmp);
    }

    @AfterEach
    void leave() {
        WindowGame.leave();
    }

    @Test
    void theRunIsOnTheWindowAButtonOpened() {
        game.open.add("info");

        assertEquals(Optional.of(game.info), Navigate.where());
        assertTrue(Navigate.isOn(game.info));
        assertFalse(Navigate.isOn(game.home), "its markers show, but the game is on the window over it");
        assertEquals(Optional.of("ITEM_INFO"), ScreenMaps.held());
        assertEquals(List.of(), game.clicked, "a question presses nothing");
    }

    @Test
    void aWindowThatOpensByItselfIsNoPlace() {
        game.open.add("offer");

        assertEquals(Optional.of(game.home), Navigate.where());
        assertTrue(Navigate.isOn(game.home));
        assertEquals(Optional.empty(), ScreenMaps.held());
    }

    @Test
    void aWindowIsWalkedToKeptOpenAndLeft() {
        assertTrue(Navigate.to(game.info));
        game.open.add("offer");
        assertEquals(Pressed.Result.DONE, Navigate.press(game.info.use).result());

        assertEquals(List.of("item", "offer_close", "use"), game.clicked, "the offer alone is closed");
        assertTrue(Navigate.to(game.home));
        assertEquals("info_close", game.clicked.getLast());
        assertEquals(Optional.of(game.home), Navigate.where());
    }
}
