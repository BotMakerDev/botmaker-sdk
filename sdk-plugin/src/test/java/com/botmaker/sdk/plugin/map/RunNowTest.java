// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.explore.Agent;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.StopRole;
import com.botmaker.sdk.internal.screens.MapWalk;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Who an explore run has at work, on what, why and since when, off its journal. */
class RunNowTest {

    private static final ExploreEvent BEGAN = new ExploreEvent.Began(false, "reach the shop", 1_000);
    private static final ExploreEvent PRESSED =
            new ExploreEvent.Tried("HOME", "shop", ExploreLoop.Mode.UNTRIED, MapWalk.Arrival.UNKNOWN, 3_000);
    private static final Stop UNKNOWN = new Stop("unknown-1", StopKind.UNKNOWN_SCREEN, "", "HOME.shop→?", "", List.of(),
            List.of(), Map.of(), List.of("shop"), "a screen not on the map", 4_000);

    private static Optional<RunNow> now(ExploreEvent... events) {
        return RunNow.of(new JournalView(List.of(events), List.of(events), List.of()), 10_000);
    }

    private static ExploreEvent stopped(Stop stop) {
        return new ExploreEvent.Stopped(stop, false, stop.at());
    }

    @Test
    void theExplorerPresses() {
        assertEquals(Optional.of(new RunNow(Agent.EXPLORER, "pressed HOME.shop", "it was never pressed", 3_000)),
                now(BEGAN, PRESSED));
    }

    @Test
    void aRunJustBegunStarts() {
        assertEquals(Optional.of(new RunNow(Agent.EXPLORER, "starts", "", 1_000)), now(BEGAN));
    }

    @Test
    void aLeasedStopNamesItsWorkerAndThePressThatLedThere() {
        assertEquals(Optional.of(new RunNow(Agent.READER, "reads a screen not on the map", "HOME.shop was pressed",
                5_000)), now(BEGAN, PRESSED, stopped(UNKNOWN),
                new ExploreEvent.Leased("unknown-1", StopRole.CARTOGRAPHER, 1, 124_000, 5_000)));
    }

    @Test
    void aUsageLimitSaysUntilWhen() {
        RunNow now = now(BEGAN, PRESSED, stopped(UNKNOWN), new ExploreEvent.Limited("unknown-1", 100_000, 5_000))
                .orElseThrow();
        assertEquals(Agent.READER, now.who());
        assertEquals("waits for the usage limit, until " + ExploreLines.clock(100_000), now.what());
    }

    @Test
    void aStopHandedToTheUserAsksItsQuestion() {
        assertEquals(Optional.of(new RunNow(Agent.UNKNOWN, "waits on you: spends or never?", "HOME.shop was pressed",
                4_000)), now(BEGAN, PRESSED, stopped(UNKNOWN),
                new ExploreEvent.Asked("unknown-1", "spends or never?", 5_000)));
    }

    /** Claude drives a run without a crew by its tools; no press led to this stop, and none is made up. */
    @Test
    void aRunWithNoCrewWaitsOnClaude() {
        Stop gold = new Stop("MISSING_FACT-1", StopKind.MISSING_FACT, "HOME", "HOME#10,10", "", List.of(), List.of(),
                Map.of(), List.of(), "the gold no readout reads", 2_000);
        assertEquals(Optional.of(new RunNow(Agent.UNKNOWN, "waits on Claude: HOME: the gold no readout reads", "",
                2_000)), now(new ExploreEvent.Began(false, 1_000), stopped(gold)));
    }

    @Test
    void nothingForNoRunOrAnEndedOne() {
        assertEquals(Optional.empty(), now());
        assertEquals(Optional.empty(), now(BEGAN, PRESSED, new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 5_000)));
    }
}
