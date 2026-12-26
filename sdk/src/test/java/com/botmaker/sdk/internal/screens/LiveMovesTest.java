// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.internal.screens.MapWalk.Arrival;
import com.botmaker.sdk.internal.screens.MapWalk.Took;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a press's or a walk's end reads as an arrival; the moves themselves need a game. */
class LiveMovesTest {

    private static final ScreenGraph.Edge EDGE = new ScreenGraph.Edge("A", "B", PartKey.own("b"), null, false);

    @Test
    void whereTheGameIsSaysTheArrival() {
        assertEquals(new Took(Arrival.AT_TARGET, "B"), LiveMoves.arrived(EDGE, "B", null));
        assertEquals(new Took(Arrival.UNCHANGED, "A", null), LiveMoves.arrived(EDGE, "A", null));
        assertEquals(new Took(Arrival.ELSEWHERE, "C", null), LiveMoves.arrived(EDGE, "C", null));
        assertEquals(new Took(Arrival.UNKNOWN, null, "lost"), LiveMoves.arrived(EDGE, null, "lost"));
    }

    @Test
    void aPressThatPressedNothingIsNothingHappening() {
        ScreenWalk.Press absent = new ScreenWalk.Press(Pressed.Result.ABSENT, "A", 0, "A's b is not on the screen.");
        ScreenWalk.Press done = new ScreenWalk.Press(Pressed.Result.DONE, "B", 1, "");

        assertEquals(new Took(Arrival.UNCHANGED, "A", "A's b is not on the screen."), LiveMoves.pressed(EDGE, absent));
        assertEquals(new Took(Arrival.AT_TARGET, "B"), LiveMoves.pressed(EDGE, done));
        assertEquals(new Took(Arrival.ELSEWHERE, "C", null),
                LiveMoves.pressed(EDGE, new ScreenWalk.Press(Pressed.Result.LEFT, "C", 1, "")));
    }

    @Test
    void aPressWhoseWayIsClosedNowIsNoFinding() {
        ScreenWalk.Press locked = new ScreenWalk.Press(Pressed.Result.NOT_NOW, "A", 0, "locked");
        ScreenWalk.Press greyed = new ScreenWalk.Press(Pressed.Result.DISABLED, "A", 0, "greyed");

        assertEquals(Arrival.NOT_NOW, LiveMoves.pressed(EDGE, locked).arrival());
        assertEquals(Arrival.NOT_NOW, LiveMoves.pressed(EDGE, greyed).arrival());
    }

    /** Pressed until none is left, and ended before that: the game is where the press left it. */
    @Test
    void aPressEndedEarlyIsWhereItLeftTheGame() {
        ScreenWalk.Press ended = new ScreenWalk.Press(Pressed.Result.NOT_NOW, "A", 50, "may be there still");

        assertEquals(new Took(Arrival.UNCHANGED, "A", "may be there still"), LiveMoves.pressed(EDGE, ended));
    }

    /** An explore run goes to a window, stands on it, and leaves it by its way back to the page under it. */
    @Test
    void aWindowIsAPlaceTheMovesGoToAndLeave(@TempDir Path pictures) {
        WindowGame game = new WindowGame(pictures);
        try {
            LiveMoves moves = new LiveMoves(game.map, new RunReach(), () -> { });
            ScreenGraph.Edge out = game.map.edges().stream().filter(edge -> edge.back()
                    && edge.from().equals("ITEM_INFO")).findFirst().orElseThrow();

            assertTrue(moves.goTo("ITEM_INFO"));
            assertEquals("ITEM_INFO", ScreenMaps.at());
            assertTrue(moves.open(out));
            assertEquals(List.of("item"), game.clicked, "asking about its way out leaves it open");
            assertEquals(new Took(Arrival.AT_TARGET, "HOME"), moves.take(out, 10_000));
            assertEquals(List.of("item", "info_close"), game.clicked);
        } finally {
            WindowGame.leave();
        }
    }
}
