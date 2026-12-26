// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.PressBox.By;
import com.botmaker.sdk.plugin.map.PressRecord.Meaning;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a press means for the map: Home, whose {@code shop} opens Shop and whose {@code bag} leads nowhere known; Mail. */
class PressRecordTest {

    private static final PressBox NAMED = new PressBox(new Rect(0, 0, 60, 30), By.EDGES, "Quests");
    private static final PressBox UNNAMED = new PressBox(new Rect(0, 0, 60, 30), By.EDGES, "");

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
        assertFalse(record.keepsItself(map));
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
        assertTrue(on("HOME").pressing("bag").shows("MAIL", 0.8).keepsItself(map), "the map names it");
    }

    @Test
    void goingOnKeepsANewScreenOnlyWhenBothNamesWereRead() {
        assertTrue(on("HOME").titled("Quests").shows(null, 0.8).keepsItself(map));
        assertFalse(on("HOME").shows(null, 0.8).keepsItself(map), "no title was read");
        assertFalse(on("HOME").on(UNNAMED).titled("Quests").shows(null, 0.8).keepsItself(map), "no button name");
        assertFalse(on("HOME").on(UNNAMED).shows("MAIL", 0.8).keepsItself(map), "a button is written there too");
    }

    @Test
    void aTitleThatNamesAnotherScreenIsNoName() {
        PressRecord record = on("HOME").titled("Shop").shows(null, 0.8);
        assertTrue(record.nameTaken(map));
        assertFalse(record.keepsItself(map));
    }

    /** The screen changed by itself: there is no button to name. */
    @Test
    void nothingPressedNeedsNoButtonName() {
        PressRecord record = on("HOME").on(null).titled("Daily gift").shows(null, 0.8);
        assertEquals(Meaning.NEW_SCREEN, record.meaning(map));
        assertTrue(record.keepsItself(map));
    }

    private static ScreenGraph map() {
        Input shop = MapFixtures.click("shop");
        Input bag = MapFixtures.click("bag");
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", MapFixtures.screen(Setup.named("Home"), shop, bag));
        screens.put("SHOP", MapFixtures.screen(Setup.named("Shop").from(MapFixtures.ref("HOME", "shop"))));
        screens.put("MAIL", MapFixtures.screen("Mail"));
        return ScreenGraph.of(screens);
    }

    private static Press on(String from) {
        return new Press(from, NAMED, null, null);
    }

    private record Press(String from, PressBox box, String input, String title) {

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
            return new PressRecord(from, box, input, screen, title, changed, null, null);
        }
    }
}
