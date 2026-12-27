// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the Run tab's feed says of an event. */
class ExploreLinesTest {

    @Test
    void aUsageLimitIsSaidWhenItHoldsAndWhenAnotherAccountLiftsIt() {
        assertTrue(ExploreLines.line(new ExploreEvent.Limited("stuck-1", 100_000, 5))
                .startsWith("⏳ Usage limit: the crew waits until "));
        assertEquals("⏳ Another account is active: the crew goes on",
                ExploreLines.line(ExploreEvent.Limited.lifted(60)));
    }

    @Test
    void aNotedListIsSaidByItsScreen() {
        assertEquals("≡ a list on ERRANDS is to be scrolled",
                ExploreLines.line(new ExploreEvent.ListNoted("ERRANDS", new Rect(0, 1, 2, 3), false, 5)));
    }
}
