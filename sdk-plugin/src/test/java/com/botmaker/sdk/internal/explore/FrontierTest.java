// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.internal.screens.MapWalk.Arrival;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The frontier of a goal-directed run: best first, never pruned, parked past its cap or when it needs the user. */
class FrontierTest {

    private static Frontier depths(Map<String, Integer> depths) {
        return new Frontier(screen -> depths.getOrDefault(screen, 0));
    }

    private static String next(Frontier frontier, int cap) {
        return frontier.next(cap).map(Frontier.Entry::key).orElse("");
    }

    @Test
    void theBestRankComesFirstAndEqualsInTheOrderRanked() {
        Frontier frontier = depths(Map.of());
        frontier.add("A", "low", 1, PressTag.SAFE);
        frontier.add("A", "first", 5, PressTag.SAFE);
        frontier.add("B", "second", 5, PressTag.SAFE);

        assertEquals("A.first", next(frontier, 6));
        frontier.pressed("A", "first");
        assertEquals("B.second", next(frontier, 6));
    }

    @Test
    void anOffGoalPressStaysAndComesOnceTheBetterOnesAreGone() {
        Frontier frontier = depths(Map.of());
        frontier.add("A", "off", 0, null);
        frontier.add("A", "on", 9, null);

        frontier.pressed("A", "on");

        assertEquals("A.off", next(frontier, 6));
    }

    @Test
    void aRankAgainReplacesTheOlderOne() {
        Frontier frontier = depths(Map.of());
        frontier.add("A", "x", 1, PressTag.SAFE);
        frontier.add("A", "y", 5, PressTag.SAFE);
        frontier.add("A", "x", 9, PressTag.SAFE);

        assertEquals("A.x", next(frontier, 6));
    }

    @Test
    void pastTheDepthCapIsParkedAndResumeTakesItBack() {
        Frontier frontier = depths(Map.of("Deep", 7));
        frontier.add("Deep", "x", 9, PressTag.SAFE);
        frontier.add("A", "y", 1, PressTag.SAFE);

        assertEquals("A.y", next(frontier, 6));
        assertEquals(List.of("Deep.x"), frontier.parked().stream().map(p -> p.entry().key()).toList());
        assertEquals(Frontier.Hold.DEPTH, frontier.parked().getFirst().hold());

        assertEquals(1, frontier.resume().size());
        assertEquals("Deep.x", next(frontier, 7));
    }

    @Test
    void riskyAndDestructivePressesWaitOnTheUserAndAreNeverReturned() {
        Frontier frontier = depths(Map.of());
        frontier.add("A", "risky", 9, PressTag.RISKY);
        frontier.add("A", "gone", 8, PressTag.DESTRUCTIVE);
        frontier.add("A", "odd", 7, PressTag.UNKNOWN);

        assertEquals(Optional.empty(), frontier.next(6));
        assertEquals(3, frontier.needsYou().size());
        assertTrue(frontier.resume().isEmpty(), "resume never takes back what needs the user");
        assertTrue(frontier.held("A", "risky"));
        assertFalse(frontier.held("A", "other"));
        assertTrue(frontier.isEmpty());
    }

    @Test
    void theDenylistTagsAnUntaggedOrSafePressDestructive() {
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("Sign out", null));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("delete_account", PressTag.SAFE));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("Buy now", PressTag.SAFE));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("deleteAccount", null));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("buyGems", null));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("signOutButton", null));
        assertEquals(PressTag.SAFE, Frontier.tagOf("Buyers guide", null));
        assertEquals(PressTag.SAFE, Frontier.tagOf("Docs", null));
        assertFalse(Frontier.denied(null));
    }

    /** Only the Reader's own tag makes a shop's door of a label that names buying, and of no other denied one. */
    @Test
    void aLabelThatNamesBuyingIsADoorOnlyByItsTag() {
        assertEquals(PressTag.DOOR, Frontier.tagOf("buyOrTrade", PressTag.DOOR));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("buyOrTrade", PressTag.SAFE));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("buy", PressTag.DOOR));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("deleteOrBuy", PressTag.DOOR));
        assertEquals(PressTag.DESTRUCTIVE, Frontier.tagOf("signOut", PressTag.DOOR));
    }

    /** The Reader may tag it a door again, in this run or the next, and a try may be written late: it stays left. */
    @Test
    void aDoorLeftToThePersonStaysSo() {
        Frontier frontier = Frontier.of(List.of(new ExploreEvent.Ranked("A", "buyOrTrade", 3, PressTag.DOOR, 1),
                new ExploreEvent.Ranked("A", "buyOrTrade", 3, PressTag.LEFT, 2),
                new ExploreEvent.Tried("A", "buyOrTrade", ExploreLoop.Mode.BEST, Arrival.UNKNOWN, 3)), screen -> 0);
        Frontier later = Frontier.of(List.copyOf(frontier.saved(9)), screen -> 0);

        for (Frontier one : List.of(frontier, later)) {
            for (PressTag tag : List.of(PressTag.DOOR, PressTag.SAFE)) {
                one.take(new ExploreEvent.Ranked("A", "buyOrTrade", 9, tag, 10));
                assertTrue(one.held("A", "buyOrTrade"), tag.id());
                assertTrue(one.door("A", "buyOrTrade").isEmpty(), tag.id());
                assertTrue(one.isEmpty(), tag.id());
            }
        }
    }

    /** A door pressed already is a door to the walks after it, of this run and of the next. */
    @Test
    void aDoorIsKnownOnceItWasPressed() {
        Frontier frontier = Frontier.of(List.of(new ExploreEvent.Ranked("A", "buyOrTrade", 3, PressTag.DOOR, 1),
                new ExploreEvent.Tried("A", "buyOrTrade", ExploreLoop.Mode.BEST, Arrival.AT_TARGET, 2)), screen -> 0);

        assertTrue(frontier.isEmpty());
        assertTrue(frontier.door("A", "buyOrTrade").isPresent());
        assertEquals(List.of(new ExploreEvent.Ranked("A", "buyOrTrade", 3, PressTag.DOOR, 9)), frontier.saved(9));

        frontier.take(new ExploreEvent.Ranked("A", "buyOrTrade", 3, PressTag.DESTRUCTIVE, 3));

        assertTrue(frontier.door("A", "buyOrTrade").isEmpty());
        assertTrue(frontier.held("A", "buyOrTrade"));
    }

    @Test
    void theJournalRebuildsItRanksMinusTries() {
        List<ExploreEvent> events = List.of(
                new ExploreEvent.Ranked("A", "b", 3, PressTag.SAFE, 1),
                new ExploreEvent.Ranked("A", "d", 2, PressTag.SAFE, 2),
                new ExploreEvent.Tried("A", "b", ExploreLoop.Mode.BEST, Arrival.AT_TARGET, 3));

        Frontier frontier = Frontier.of(events, screen -> 0);

        assertEquals("A.d", next(frontier, 6));
        assertEquals(List.of("A.d"), frontier.saved(9).stream().map(r -> r.screen() + "." + r.press()).toList());
    }
}
