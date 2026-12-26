// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.explore;

import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop.End;
import com.botmaker.sdk.internal.explore.FindingKind;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The last line of a run that explores says why it ended, as its journal does. */
class ExploreEntryTest {

    private static final String WINDOW = ": another window stayed in front of the game, nothing could be pressed.";
    private static final ExploreEvent WAITS = new ExploreEvent.Finding(FindingKind.STUCK,
            "HARBOR.battle, MARKET.freeGift", "the goal was not reached; 2 press(es) wait on you", 4);

    /** The map benchmark's run of 2026-12-26 blamed a window that was never there. */
    @Test
    void aRunStuckOnTheUsersPressesNamesThem() {
        assertEquals(": the goal was not reached; 2 press(es) wait on you: HARBOR.battle, MARKET.freeGift.",
                ExploreEntry.why(End.STUCK, true, List.of(stopped(StopKind.GUARD, 1),
                        new ExploreEvent.Fixed("s-1", "the game is in front again", 2), WAITS)));
    }

    @Test
    void aRunStuckBehindAWindowSaysSo() {
        assertEquals(WINDOW, ExploreEntry.why(End.STUCK, false, List.of(stopped(StopKind.GUARD, 1))));
        assertEquals(WINDOW, ExploreEntry.why(End.STUCK, true, List.of(WAITS, stopped(StopKind.GUARD, 5))),
                "what was said before the window came is not why it ended");
    }

    private static ExploreEvent stopped(StopKind kind, long at) {
        return new ExploreEvent.Stopped(new Stop("s-1", kind, "A", "A", "", List.of(), List.of(), Map.of(), List.of(),
                "why", at), false, at);
    }
}
