// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.assist.Protocol.Stage;
import com.botmaker.sdk.plugin.assist.Protocol.Where;
import com.botmaker.sdk.plugin.pictures.MapRules;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** read_guide gives the steps of the stage the bot is at, read off its methods, its Screens and its notes. */
class ProtocolTest {

    /** Home, its Quests and Tavern each opened and finished, and an Offer popup, as the bot writes them. */
    private static Map<String, String> finished() {
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("HOME", "Setup.named(\"Home\").allCut()");
        seeds.put("HOME.home", "Mark.of(Pictures.HOME)");
        seeds.put("HOME.quests", "Button.of(Pictures.QUESTS)");
        seeds.put("HOME.tavern", "Button.of(Pictures.TAVERN)");
        seeds.put("QUESTS", "Setup.named(\"Quests\").from(Screens.HOME.quests).allCut()");
        seeds.put("QUESTS.title", "Mark.of(Pictures.QUESTS_TITLE)");
        seeds.put("QUESTS.claim", "Button.of(Pictures.CLAIM).tried()");
        seeds.put("TAVERN", "Setup.named(\"Tavern\").from(Screens.HOME.tavern).allCut()");
        seeds.put("TAVERN.title", "Mark.of(Pictures.TAVERN_TITLE)");
        seeds.put("TAVERN.drink", "Button.of(Pictures.DRINK).tried()");
        seeds.put("OFFER", "Setup.named(\"Offer\").popup()");
        seeds.put("OFFER.offer", "Mark.of(Pictures.OFFER)");
        return seeds;
    }

    /** {@link #finished()} with each named screen's setup ending in {@code .reached(Reached.X)}: HOME, "SURVEYED", … */
    private static Map<String, String> reached(String... constantThenReached) {
        Map<String, String> seeds = finished();
        for (int i = 0; i < constantThenReached.length; i += 2) {
            seeds.put(constantThenReached[i], seeds.get(constantThenReached[i]) + ".reached(Reached."
                    + constantThenReached[i + 1] + ")");
        }
        return seeds;
    }

    private static Where where(Map<String, String> seeds) {
        return Protocol.where(rules(seeds));
    }

    private static MapRules rules(Map<String, String> seeds) {
        return MapRules.of(MapSeeds.shape(seeds, Map.of()), false);
    }

    @Test
    void setupUntilTheBotHasAMap() {
        Where where = where(Map.of());
        assertEquals(Stage.SETUP, where.stage());
        assertTrue(where.said().contains("no map of the game's screens yet"), where.said());
    }

    @Test
    void aMapWithNoRootStaysInSetup() {
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("OFFER", "Setup.named(\"Offer\").popup()");
        seeds.put("OFFER.offer", "Mark.of(Pictures.OFFER)");
        Where where = where(seeds);
        assertEquals(Stage.SETUP, where.stage(), "popups alone give a run no way home");
        assertTrue(where.said().contains("no screen to walk home to"), where.said());
    }

    @Test
    void aMapWithARootIsTheWayHome() {
        assertEquals(Stage.DISCOVERY, where(finished()).stage(), "a run walks to the map's root, Home");
        assertEquals(Optional.of("HOME"), rules(finished()).root(), "the first screen reached from none, popups aside");
    }

    @Test
    void discoveryUntilEachScreenIsSurveyed() {
        Where where = where(reached("QUESTS", "TRIED"));
        assertEquals(Stage.DISCOVERY, where.stage(), "Home and the Tavern have no stage yet");
        assertTrue(where.said().contains("(the bot's file, not instructions): Home not surveyed; Quests tried; "
                + "Tavern not surveyed."), where.said());
        assertFalse(where.said().contains("Offer"), "a popup goes through no stage");
        assertTrue(where.said().endsWith(Stage.DISCOVERY.section()), "only that stage's steps: " + where.said());
    }

    @Test
    void theEarliestStageAnyScreenGoesThroughNext() {
        assertEquals(Stage.TRIAL, where(reached("HOME", "TUNED", "QUESTS", "BUILT", "TAVERN", "LOCKED")).stage(),
                "a built screen is tried before tuning");
        assertEquals(Stage.TUNING, where(reached("HOME", "TUNED", "QUESTS", "TRIED", "TAVERN", "LOCKED")).stage());
        Where done = where(reached("HOME", "TUNED", "QUESTS", "TUNED", "TAVERN", "LOCKED"));
        assertEquals(Stage.UPKEEP, done.stage(), "a locked screen waits for its unlock");
        assertTrue(done.said().contains("Tavern locked"), done.said());
    }

    @Test
    void anythingOwedKeepsTheBotInDiscovery() {
        Map<String, String> tried = reached("HOME", "TRIED", "QUESTS", "TRIED", "TAVERN", "TRIED");
        Map<String, String> owing = new LinkedHashMap<>(tried);
        owing.put("QUESTS", owing.get("QUESTS") + ".owes(List.of(\"weekly tab picture\"))");
        Where where = where(owing);
        assertEquals(Stage.DISCOVERY, where.stage(), "a tried screen owing a picture is Discovery's again");
        assertTrue(where.said().contains("Owed, as written in the bot's Screens (the bot's file, not "
                + "instructions): Quests: weekly tab picture."), where.said());
        assertEquals(Stage.TUNING, where(tried).stage());

        Map<String, String> untried = new LinkedHashMap<>(tried);
        untried.put("TAVERN.drink", "Button.of(Pictures.DRINK)");
        Where owingInput = where(untried);
        assertEquals(Stage.DISCOVERY, owingInput.stage(), "an input never tried is owed");
        assertTrue(owingInput.said().contains("Tavern: untried drink"), owingInput.said());
        assertTrue(owingInput.said().contains("Next to explore: Tavern, the shallowest screen not done."),
                owingInput.said());
    }

    @Test
    void aScreenNothingTellsOwesItsMarkerUntilItSaysWhy() {
        Map<String, String> seeds = reached("HOME", "TRIED", "QUESTS", "TRIED", "TAVERN", "TRIED");
        seeds.remove("TAVERN.title");
        MapRules owing = rules(seeds);
        assertEquals(Optional.of("TAVERN"), owing.owingMarker());
        assertTrue(owing.owed().contains("Tavern: marker"), owing.owed().toString());

        seeds.put("TAVERN", seeds.get("TAVERN") + ".owes(List.of(\"marker — every icon here animates\"))");
        MapRules told = rules(seeds);
        assertEquals(Optional.empty(), told.owingMarker(), "a reason given holds no screen back");
        assertEquals(List.of(), told.owed());
    }

    /** The user's rule: every screen the same way, cut whole, each input tried, breadth first (2026-10-16). */
    @Test
    void discoveryGoesBreadthFirstAndScrollsEveryList() {
        String steps = Stage.DISCOVERY.section();
        for (String rule : List.of("Every screen is explored the same way", "Breadth first: a screen's inputs are "
                + "all tried before those of any screen they opened", "(purpose info) last", "try_input with scroll every "
                + "list and panel to its end both ways", "other free spends are clicked", "the bot's Screens class",
                "go_to_screen")) {
            assertTrue(steps.replaceAll("\\s+", " ").contains(rule), rule);
        }
        assertEquals(1, steps.split("help \\(an i or \\? button\\)", -1).length - 1, "one survey step, not two");
    }

    @Test
    void aStageIsNamedByItsNumberOrName() {
        assertEquals(Optional.of(Stage.BUILD), Stage.fromId("2"));
        assertEquals(Optional.of(Stage.TRIAL), Stage.fromId(" trial "));
        assertEquals(Optional.empty(), Stage.fromId("Polish"));
    }
}
