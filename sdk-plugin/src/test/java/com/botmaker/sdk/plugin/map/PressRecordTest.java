// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.plugin.map.PressBox.By;
import com.botmaker.sdk.plugin.map.PressRecord.Meaning;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a press means for the map: Home, whose {@code shop} opens Shop and whose {@code bag} leads nowhere known; Mail. */
class PressRecordTest {

    private static final PressBox NAMED = new PressBox(new Rect(0, 0, 60, 30), By.EDGES, "Quests");

    private final ScreenGraph map = map();

    @Test
    void aScreenTheMapHasNotIsNew() {
        assertEquals(Meaning.NEW_SCREEN, on("HOME").shows(null, 0.8).meaning(map));
    }

    @Test
    void theFirstScreenOfAMapIsNew() {
        assertEquals(Meaning.NEW_SCREEN, on(null).shows(null, 0).meaning(ScreenGraph.of(Map.of())));
    }

    @Test
    void startingOnAScreenOfTheMapWritesNothing() {
        assertEquals(Meaning.ON_THE_MAP, on(null).shows("HOME", 0).meaning(map));
    }

    @Test
    void anotherScreenOfTheMapIsAnArrow() {
        assertEquals(Meaning.KNOWN_SCREEN, on("HOME").shows("MAIL", 0.8).meaning(map));
    }

    @Test
    void theScreenItWasOpenedFromIsTheWayBack() {
        assertEquals(Meaning.WAY_BACK, on("SHOP").shows("HOME", 0.8).meaning(map));
    }

    @Test
    void theSameScreenHardlyChangedOpenedNothing() {
        assertEquals(Meaning.NOTHING, on("HOME").shows("HOME", 0.05).meaning(map));
    }

    /** A popup over Home leaves its title in sight, so Home is still recognised. */
    @Test
    void theSameScreenMuchChangedIsAsked() {
        PressRecord record = on("HOME").shows("HOME", 0.3);
        assertEquals(Meaning.UNCLEAR, record.meaning(map));
    }

    /** Mail has no marker yet, so it is never recognised. */
    @Test
    void aStillPictureOnAScreenWithNoMarkerOpenedNothing() {
        assertEquals(Meaning.NOTHING, on("MAIL").shows(null, 0.001).meaning(map));
    }

    @Test
    void aButtonWhoseWayIsKnownIsOnlyPressedWhereverItLed() {
        for (String shows : new String[]{"SHOP", "HOME", "MAIL", null}) {
            assertEquals(Meaning.ON_THE_MAP, on("HOME").pressing("shop").shows(shows, 0.8).meaning(map));
        }
    }

    @Test
    void aButtonOfTheMapWithNoWayYetIsLearnedFrom() {
        assertEquals(Meaning.KNOWN_SCREEN, on("HOME").pressing("bag").shows("MAIL", 0.8).meaning(map));
    }

    @Test
    void aTitleThatNamesAnotherScreenIsNoName() {
        PressRecord record = on("HOME").titled("Shop").shows(null, 0.8);
        assertTrue(record.nameTaken(map));
    }

    /** The screen changed by itself: there is no button to name. */
    @Test
    void nothingPressedNeedsNoButtonName() {
        PressRecord record = on("HOME").on(null).titled("Daily gift").shows(null, 0.8);
        assertEquals(Meaning.NEW_SCREEN, record.meaning(map));
    }

    /** Told by what was under the window, not by the screen it was opened from. */
    @Test
    void aWindowClosedShowsWhatItLayOn() {
        assertEquals(Meaning.WAY_BACK, over("MAIL", "ITEM").shows("MAIL", 0.5).meaning(map));
        assertEquals(Meaning.KNOWN_SCREEN, over("MAIL", "ITEM").shows("HOME", 0.8).meaning(map));
        assertEquals(Meaning.WAY_BACK, new Press(new Shown("HOME", List.of("REWARD", "ITEM")), NAMED, null, null)
                .showing(new Shown("HOME", List.of("REWARD")), 0.5).meaning(map), "a window over a window");
    }

    /** Blurred, the page under it is not recognised: the one it was opened from is all there is to go by. */
    @Test
    void aWindowOverAPageNotRecognisedGoesBackToItsOpener() {
        assertEquals(Meaning.WAY_BACK, over(null, "ITEM").shows("HOME", 0.8).meaning(map));
        assertEquals(Meaning.KNOWN_SCREEN, over(null, "ITEM").shows("MAIL", 0.8).meaning(map));
    }

    @Test
    void aWindowThatOpensByItselfMayUncoverAnyPage() {
        assertEquals(Meaning.WAY_BACK, over("HOME", "REWARD").shows("MAIL", 0.8).meaning(map));
        assertEquals(Meaning.KNOWN_SCREEN, over("HOME", "REWARD").showing(new Shown("HOME", List.of("ITEM")), 0.5)
                .meaning(map));
    }

    @Test
    void aWindowOfTheMapThatOpensIsAScreenOfIt() {
        PressRecord record = on("MAIL").showing(new Shown("MAIL", List.of("ITEM")), 0.5);
        assertEquals("ITEM", record.shows());
        assertEquals(Meaning.KNOWN_SCREEN, record.meaning(map));
    }

    @Test
    void theScreenStillRecognisedIsBehindWhatCame() {
        assertTrue(on("HOME").shows("HOME", 0.5).stillBehind());
        assertTrue(over("HOME", "ITEM").showing(new Shown("HOME", List.of("ITEM")), 0.5).stillBehind());
        assertFalse(over("HOME", "ITEM").shows("HOME", 0.5).stillBehind());
        assertFalse(on("HOME").shows(null, 0.8).stillBehind());
        assertFalse(on(null).shows(null, 0).stillBehind(), "the first screen is over none");
    }

    private static ScreenGraph map() {
        Input shop = MapFixtures.click("shop");
        Input bag = MapFixtures.click("bag");
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", MapFixtures.screen(Setup.named("Home"), shop, bag, MapFixtures.click("item")));
        screens.put("SHOP", MapFixtures.screen(Setup.named("Shop").from(MapFixtures.ref("HOME", "shop"))));
        screens.put("MAIL", MapFixtures.screen("Mail"));
        screens.put("ITEM", MapFixtures.screen(Setup.named("Item").overlay().from(MapFixtures.ref("HOME", "item"))));
        screens.put("REWARD", MapFixtures.screen(Setup.named("Reward").overlay()));
        return ScreenGraph.of(screens);
    }

    private static Press on(String from) {
        return new Press(shown(from), NAMED, null, null);
    }

    private static Press over(String page, String window) {
        return new Press(new Shown(page, List.of(window)), NAMED, null, null);
    }

    private static Shown shown(String page) {
        return page == null ? Shown.NONE : new Shown(page, List.of());
    }

    private record Press(Shown from, PressBox box, String input, String title) {

        Press on(PressBox other) {
            return new Press(from, other, input, title);
        }

        Press pressing(String field) {
            return new Press(from, new PressBox(NAMED.box(), By.MAP, ""), field, title);
        }

        Press titled(String read) {
            return new Press(from, box, input, read);
        }

        PressRecord shows(String screen, double changed) {
            return showing(shown(screen), changed);
        }

        PressRecord showing(Shown screen, double changed) {
            return new PressRecord(from, null, box, input, screen,
                    title == null ? null : new FrameTitle.Title(title, new Rect(0, 0, 40, 12)), changed, null, null);
        }
    }
}
