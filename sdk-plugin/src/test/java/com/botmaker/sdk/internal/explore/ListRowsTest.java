// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Rect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How far a run reads a list the Reader noted, and which of its rows are new. */
class ListRowsTest {

    private static final Rect BOX = new Rect(0, 100, 200, 300);

    private static List<Stop.Text> rows(String... words) {
        return Stream.of(words).map(word -> new Stop.Text(word, new Rect(10, 200, 50, 20))).toList();
    }

    private static ListRows noted() {
        ListRows lists = new ListRows();
        lists.take(new ExploreEvent.ListNoted("A", BOX, false, 1));
        lists.visit("A");
        return lists;
    }

    private static ExploreEvent.Stopped asked(ListRows lists, String... words) {
        String place = lists.fresh("A", rows(words)).orElseThrow();
        return new ExploreEvent.Stopped(new Stop("s", StopKind.UNMAPPED_INPUT, "A", place, "", rows(words), List.of(),
                Map.of(), List.of(), "", 2), false, 2);
    }

    @Test
    void onlyAScreenWithAListNotedIsScrolled() {
        assertTrue(noted().goesOn("A", false));
        assertFalse(noted().goesOn("B", true));
    }

    @Test
    void aListEndsWhereAScrollMovesNothing() {
        ListRows lists = noted();
        lists.scrolled("A", true);
        assertTrue(lists.goesOn("A", false));
        lists.scrolled("A", false);
        assertFalse(lists.goesOn("A", true));
        assertTrue(lists.unread().isEmpty());
    }

    @Test
    void aListWithNoEndIsLeftAfterItsMost() {
        ListRows lists = noted();
        for (int i = 0; i < ListRows.MOST; i++) {
            assertTrue(lists.goesOn("A", false), "scroll " + i);
            lists.scrolled("A", true);
        }
        assertFalse(lists.goesOn("A", true));
        lists.visit("B");
        lists.visit("A");
        assertFalse(lists.goesOn("A", false), "read as far as it is");
    }

    /** Come back to, it may be at its start: scrolled on again for an input out of view, a fixed number of times. */
    @Test
    void aReadListIsScrolledAgainOnlyForAnInputOutOfView() {
        ListRows lists = noted();
        lists.scrolled("A", false);
        int scrolls = 1;
        for (int visit = 0; visit < 10; visit++) {
            lists.visit("B");
            lists.visit("A");
            assertFalse(lists.goesOn("A", false));
            for (; lists.goesOn("A", true); scrolls++) lists.scrolled("A", true);
        }
        assertEquals(ListRows.MOST_A_RUN, scrolls);
    }

    @Test
    void aRowIsNewByItsWordsInsideTheList() {
        ListRows lists = noted();
        lists.known("A", rows("Harbour", "Cellar 3"));

        assertTrue(lists.fresh("A", rows("Cellar 4", "Harbour")).isEmpty(), "a count is no new row");
        assertTrue(lists.fresh("A", Stream.concat(rows("Harbour").stream(),
                Stream.of(new Stop.Text("Title", new Rect(10, 10, 50, 20)))).toList()).isEmpty(), "outside the list");
        assertEquals("A#rows 1", lists.fresh("A", rows("Harbour", "Mill")).orElseThrow());
        assertTrue(lists.fresh("A", List.of()).isPresent(), "rows of pictures alone have no words to know them by");
    }

    /** What a stop asked of is not asked again, by a run restarted on its journal either. */
    @Test
    void theRowsOfAStopAreKnown() {
        ListRows lists = noted();
        ExploreEvent.Stopped asked = asked(lists, "Mill");

        ListRows restarted = noted();
        restarted.take(asked);

        assertTrue(restarted.fresh("A", rows("Mill")).isEmpty());
        assertEquals("A#rows 2", restarted.fresh("A", rows("Forge")).orElseThrow());
    }

    @Test
    void aBoxThatMovedNothingMayBeNotedAgainElsewhere() {
        ListRows lists = noted();
        lists.scrolled("A", false);
        lists.take(new ExploreEvent.ListNoted("A", BOX, false, 3));
        assertFalse(lists.goesOn("A", false), "the same box again");
        lists.take(new ExploreEvent.ListNoted("A", new Rect(0, 150, 200, 200), false, 4));
        assertTrue(lists.goesOn("A", false));
    }
}
