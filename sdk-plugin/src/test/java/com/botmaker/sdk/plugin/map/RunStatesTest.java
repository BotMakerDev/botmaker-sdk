// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.screens.MapWalk.Arrival;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What each screen of the map is to the run going, read off its journal. */
class RunStatesTest {

    private static final ScreenGraph MAP = NeighboursTest.map();
    private static final String DRAWS = "edit_map";

    private static Stop stop(String id, StopKind kind, String screen, String place) {
        return new Stop(id, kind, screen, place, "", List.of(), List.of(), Map.of(), List.of(), "", 5);
    }

    private static ExploreEvent stopped(Stop stop) {
        return new ExploreEvent.Stopped(stop, false, 5);
    }

    private static ExploreEvent tried(String screen, String by, Arrival arrival, long at) {
        return new ExploreEvent.Tried(screen, by, ExploreLoop.Mode.UNTRIED, arrival, at);
    }

    /** A run going, {@code events} since it began, {@code queue} the stops parked. */
    private static JournalView run(List<Stop> queue, ExploreEvent... events) {
        List<ExploreEvent> all = new ArrayList<>(List.of(new ExploreEvent.Began(false, "", false, 1)));
        all.addAll(List.of(events));
        return new JournalView(all, all, queue);
    }

    private static RunStates at(ExploreEvent... events) {
        return RunStates.at(run(List.of(), events), MAP);
    }

    @Test
    void aScreenWithNothingLeftIsDoneAndOneWithAnInputLeftIsInProgress() {
        ScreenGraph map = ScreenGraph.of(Map.of(
                "HOME", screen("Home"),
                "SHOP", screen("Shop",
                        click("offer"))));
        RunStates states = RunStates.at(run(List.of()), map);
        assertEquals(RunState.DONE, states.of().get("HOME"));
        assertEquals(RunState.IN_PROGRESS, states.of().get("SHOP"));
        assertEquals(map.screens().keySet(), states.of().keySet(), "every screen has its state");
    }

    @Test
    void aScreenThatStillLacksAVerdictIsInProgress() {
        assertEquals(RunState.DONE, at().of().get("OFFER"));
        assertEquals(RunState.IN_PROGRESS, at(stopped(stop("1", StopKind.NO_VERDICT, "OFFER", "OFFER.buy")))
                .of().get("OFFER"));
        Stop parked = stop("1", StopKind.NO_VERDICT, "OFFER", "OFFER.buy");
        assertEquals(RunState.IN_PROGRESS, RunStates.at(run(List.of(parked), stopped(parked),
                new ExploreEvent.Parked("1", 6)), MAP).of().get("OFFER"));
    }

    @Test
    void aQuestionToTheUserWinsOverWhatIsLeft() {
        Stop stop = stop("1", StopKind.NO_VERDICT, "HOME", "HOME.bag");
        assertEquals(RunState.IN_PROGRESS, at(stopped(stop)).of().get("HOME"));
        assertEquals(RunState.NEEDS_YOU, at(stopped(stop), new ExploreEvent.Asked("1", "May it spend gems?", 6))
                .of().get("HOME"));
    }

    @Test
    void anOpenStopOnAScreenTheMapLacksIsUnknown() {
        Stop unknown = stop("7", StopKind.UNKNOWN_SCREEN, null, "HOME.bag");
        RunStates.Unmapped found = at(stopped(unknown)).unmapped().orElseThrow();
        assertEquals("7", found.stop().id());
        assertEquals("HOME", found.from());
        assertTrue(found.open());
    }

    /** Its edits may be written after the run went on, and it is on the map only once one that draws was taken. */
    @Test
    void anUnknownScreenStaysSoUntilItsEditsAreWritten() {
        Stop unknown = stop("7", StopKind.UNKNOWN_SCREEN, null, "HOME.bag");
        ExploreEvent queued = new ExploreEvent.EditQueued("e1", "7", DRAWS, "{}", 6);
        assertTrue(at(stopped(unknown), queued).unmapped().isPresent());
        ExploreEvent fixed = new ExploreEvent.Fixed("7", "", 7);
        RunStates writing = at(stopped(unknown), queued, fixed);
        assertFalse(writing.unmapped().orElseThrow().open());
        assertTrue(at(stopped(unknown), queued, new ExploreEvent.EditApplied("e1", false, "refused", 8))
                .unmapped().isPresent(), "refused, it drew nothing");
        assertEquals(Optional.empty(), at(stopped(unknown), queued,
                new ExploreEvent.EditApplied("e1", true, "", 8)).unmapped());
        assertEquals(Optional.empty(), at(stopped(unknown), fixed).unmapped());
    }

    /** A place that names no screen: the run came from the last screen of the map it was on. */
    @Test
    void anUnknownScreenOfNoPlaceComesFromTheLastScreen() {
        Stop unknown = stop("7", StopKind.UNKNOWN_SCREEN, null, "unknown");
        assertEquals("SHOP", at(tried("SHOP", "offer", Arrival.UNKNOWN, 4), stopped(unknown)).unmapped()
                .orElseThrow().from());
        assertEquals("", at(stopped(unknown)).unmapped().orElseThrow().from());
    }

    @Test
    void newAreTheScreensTheRunAdded() {
        assertEquals(Set.of("SHOP"), at(new ExploreEvent.NewScreen("HOME", null, null, 2),
                new ExploreEvent.NewScreen("SHOP", "HOME", "shop1", 3)).added(), "the first screen seen is not new");
        ExploreEvent before = new ExploreEvent.NewScreen("OFFER", "SHOP", "offer", 0);
        JournalView run = run(List.of());
        List<ExploreEvent> all = new ArrayList<>(List.of(before));
        all.addAll(run.events());
        assertEquals(Set.of(), RunStates.at(new JournalView(all, run.events(), List.of()), MAP).added());
    }

    /** A press that arrived puts the run on the screen its button opens, and that link is the one just taken. */
    @Test
    void theRunIsWhereItsLastPressLed() {
        RunStates states = at(tried("HOME", "shop2", Arrival.AT_TARGET, 4));
        assertEquals(new RunStates.Here("SHOP", 4), states.here().orElseThrow());
        assertEquals(new RunStates.Taken("HOME", "shop2", "SHOP"), states.taken().orElseThrow());
        RunStates still = at(tried("HOME", "shop2", Arrival.AT_TARGET, 4),
                tried("SHOP", "offer", Arrival.UNCHANGED, 5));
        assertEquals(new RunStates.Here("SHOP", 5), still.here().orElseThrow());
        assertEquals(states.taken(), still.taken(), "still the way it came");
        assertEquals(Optional.empty(), at(tried("HOME", "shop2", Arrival.ELSEWHERE, 4)).here(),
                "elsewhere: the next event says where");
        assertEquals(Optional.empty(), at(tried("HOME", "shop2", Arrival.AT_TARGET, 4),
                stopped(stop("7", StopKind.UNKNOWN_SCREEN, null, "SHOP.offer"))).here());
    }

    @Test
    void aScreenTheMapLacksGivesNoStateAndNoError() {
        RunStates states = at(new ExploreEvent.NewScreen("GONE", "HOME", "bag", 2),
                tried("GONE", "x", Arrival.AT_TARGET, 3), stopped(stop("1", StopKind.GUARD, "GONE", "GONE.x")));
        assertEquals(MAP.screens().keySet(), states.of().keySet());
        assertEquals(Set.of(), states.added());
        assertEquals(Optional.empty(), states.here());
        assertEquals(Optional.empty(), states.taken());
    }

    @Test
    void noRunGivesNone() {
        assertEquals(RunStates.NONE, at(new ExploreEvent.NewScreen("SHOP", "HOME", "shop1", 3),
                new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 9)));
        assertEquals(RunStates.NONE, RunStates.at(new JournalView(List.of(), List.of(), List.of()), MAP));
    }
}
