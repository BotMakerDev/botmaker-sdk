// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Each part that is found says how in one {@link Finder}, whichever of its fields holds the answer. */
class FinderTest {

    private static final ImageTemplate SHOW = new ImageTemplate("images/show_password.png");
    private static final Caption CLAIM = Caption.of(Words.of("Claim"), Area.ofFrame(0, 0, 1, 1));
    private static final Element BATTERY = Element.byId("battery");

    @Test
    void aButtonOfAPictureIsFoundByIt() {
        assertEquals(new Finder.Picture(SHOW), Button.of(SHOW).by());
    }

    @Test
    void aButtonBesideAPictureIsFoundBesideIt() {
        assertEquals(new Finder.Beside(new Finder.Picture(SHOW), 0.8, -2.4), Button.beside(SHOW, 0.8, -2.4).by());
    }

    @Test
    void aButtonOfAnElementIsAQuery() {
        assertEquals(new Finder.Query(BATTERY), Button.of(BATTERY).by());
    }

    @Test
    void aTextButtonIsFoundByItsWords() {
        assertEquals(new Finder.Words(CLAIM), Button.of(CLAIM).by());
    }

    @Test
    void aSpotAndAWordsButtonTellNothingByShowing() {
        assertFalse(Button.beside(Button.of(SHOW).picture(), 1, 0).marking().isMarking(), "a spot has no look of its own");
        Button words = Button.of(CLAIM).grid(new Grid(2, 2, 0.1, 0.1)).marking();
        assertNull(words.grid(), "words are read once, not in cells");
    }

    @Test
    @SuppressWarnings("removal")
    void theDeprecatedTextButtonStillBuilds() {
        assertEquals(Button.of(CLAIM), TextButton.of(CLAIM));
    }

    @Test
    void aMarkIsFoundByWhicheverItHolds() {
        assertEquals(new Finder.Picture(SHOW), Mark.of(SHOW).by());
        assertEquals(new Finder.Words(CLAIM), Mark.of(CLAIM).by());
        assertEquals(new Finder.Query(BATTERY), Mark.of(BATTERY).by());
    }

    @Test
    void aReadoutIsFoundByItsElementItsPictureOrItsSpot() {
        Area gold = Area.of(SHOW, 1.2, 0, 3, 1);
        assertEquals(new Finder.Spot(gold), Readout.text(gold).by());
        assertEquals(new Finder.Query(BATTERY), Readout.element(BATTERY).by());
        assertEquals(new Finder.Picture(SHOW), Readout.each(SHOW).by());
    }

    @Test
    void aScrollAreaIsFoundByItsBoxOrItsElement() {
        Area box = Area.of(SHOW, 0, 1, 4, 6);
        assertEquals(new Finder.Spot(box), Scrolling.of(box, Scroll.wheel(-5)).by());
    }

    @Test
    void aFinderOfNothingIsNull() {
        assertNull(Readout.text(null).by());
    }
}
