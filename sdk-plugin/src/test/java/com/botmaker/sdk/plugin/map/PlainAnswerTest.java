// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An action's answer in the user's words, from what it changed on the map. */
class PlainAnswerTest {

    private static final String TOOL = "Opened Shop, added to the map as Screens.SHOP. " + "Before leaving it, "
            + "crop_pictures with screen Shop, then go_to_screen Home. ".repeat(6);
    private static final ScreenGraph HOME = map(Map.of("HOME", home(false)));

    @Test
    void aScreenOpenedIsSaidWithoutTheToolsNextCalls() {
        String said = PlainAnswer.of(HOME, map(Map.of("HOME", home(false), "SHOP", MapFixtures.screen("Shop"))),
                "HOME", TOOL);
        assertTrue(said.startsWith("Shop is on the map") && said.endsWith("Cut its marker next."), said);
        assertFalse(said.contains("crop_pictures"), said);
    }

    @Test
    void aTryThatOpensNothingSaysSo() {
        assertEquals("ore is tried: it opens no screen.", PlainAnswer.of(HOME, map(Map.of("HOME", home(true))), "HOME",
                TOOL));
    }

    @Test
    void aMarkerAndAnInputCutAreSaid() {
        ScreenGraph bare = map(Map.of("HOME", MapFixtures.screen("Home")));
        assertEquals("ore is on Home.\nHome has its marker.", PlainAnswer.of(bare, HOME, "HOME", TOOL));
    }

    @Test
    void severalInputsCutAreSaidInThePlural() {
        ScreenGraph two = map(Map.of("HOME", MapFixtures.screen(MapFixtures.marks("home"), Setup.named("Home"),
                MapFixtures.click("ore"), MapFixtures.click("wood"))));
        ScreenGraph none = map(Map.of("HOME", MapFixtures.screen(MapFixtures.marks("home"), Setup.named("Home"))));
        assertTrue(PlainAnswer.of(none, two, "HOME", TOOL).endsWith(" are on Home."),
                PlainAnswer.of(none, two, "HOME", TOOL));
    }

    @Test
    void withNothingChangedAShortAnswerIsWholeAndALongOneItsFirstSentences() {
        assertEquals("Give it a name, as the game shows it.", PlainAnswer.of(HOME, HOME, "HOME",
                "Give it a name, as the game shows it."));
        String said = PlainAnswer.of(HOME, HOME, "HOME", TOOL);
        assertTrue(said.startsWith("Opened Shop") && said.length() <= PlainAnswer.LONGEST, said);
    }

    @Test
    void aRefusalSaysWhyWhateverElseWasWritten() {
        String why = "ore: " + ScreenEdits.NOT_WRITTEN + "the name is taken.";
        String said = PlainAnswer.of(map(Map.of()), HOME, "HOME", "coin: saved.\n" + why + "\nThe cut refused is "
                + PlainAnswer.KEPT);
        assertEquals(why + "\nThe cut refused is " + PlainAnswer.KEPT, said);
    }

    @Test
    void aRenameIsNoNewScreen() {
        assertEquals("Home is Town now.", PlainAnswer.of(HOME, map(Map.of("TOWN", home(false))), "HOME",
                "Home is Town now."));
    }

    private static MapScreen home(boolean tried) {
        return MapFixtures.screen(MapFixtures.marks("home"), Setup.named("Home"),
                tried ? MapFixtures.click("ore").tried() : MapFixtures.click("ore"));
    }

    private static ScreenGraph map(Map<String, MapScreen> screens) {
        return ScreenGraph.of(screens, Map.of());
    }
}
