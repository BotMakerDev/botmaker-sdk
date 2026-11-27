// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.text.Words;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** set_clue: an element found by words it contains, its count the user's left out. */
class ElementCluesTest {

    @Test
    void itsWordsGiveWayItsOtherCluesStay() {
        Element seeAll = Element.byHolding(Words.of("See all 29 apps")).inside(Element.byId("list")).index(0);

        Element now = ElementClues.withContaining(seeAll, Words.of("See all"));

        assertEquals(Element.byContaining(Words.of("See all")).inside(Element.byId("list")).index(0), now);
    }

    @Test
    void aLabelHoldingTheCountGoesToo() {
        Element seeAll = Element.byLabel(Words.of("See all 29 apps")).inside(Element.byId("list"));

        assertEquals(Element.byContaining(Words.of("See all")).inside(Element.byId("list")),
                ElementClues.withContaining(seeAll, Words.of("See all")));
    }

    @Test
    void anIdStaysBesideTheWords() {
        Element title = Element.byId("title").text(Words.of("Brave"));

        assertEquals(Element.byId("title").containing(Words.of("Br")),
                ElementClues.withContaining(title, Words.of("Br")));
    }
}
