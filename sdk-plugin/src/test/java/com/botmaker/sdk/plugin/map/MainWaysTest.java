// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainWaysTest {

    private static Link way(String from, String to, String field, boolean entrance, boolean back) {
        return new Link(from, to, field, null, entrance, back, "", "");
    }

    private static Link entrance(String from, String to) {
        return way(from, to, to.toLowerCase(), true, false);
    }

    private static Link on(String from, String to) {
        return way(from, to, to.toLowerCase(), false, false);
    }

    private static Link back(String from, String to) {
        return way(from, to, null, false, true);
    }

    /** Each screen's opener, off its main way. */
    private static Map<String, String> openers(List<Link> links, String... screens) {
        Map<String, String> openers = new LinkedHashMap<>();
        MainWays.of(links, List.of(screens), "HOME").forEach((to, way) -> {
            assertEquals(to, way.to());
            openers.put(to, way.from());
        });
        return openers;
    }

    @Test
    void aScreenHangsUnderItsEntranceNotAnEarlierWay() {
        assertEquals(Map.of("SHOP", "HOME", "BAG", "SHOP"),
                openers(List.of(on("HOME", "BAG"), entrance("HOME", "SHOP"), entrance("SHOP", "BAG")),
                        "HOME", "SHOP", "BAG"));
    }

    @Test
    void otherWaysReachWhatNoEntranceReaches() {
        assertEquals(Map.of("SHOP", "HOME", "BAG", "SHOP"),
                openers(List.of(entrance("SHOP", "BAG"), on("HOME", "SHOP")), "HOME", "SHOP", "BAG"));
    }

    @Test
    void aScreenOnlyAGroupsButtonOpensHasAMainWay() {
        // A group's button names no field of the screen's, so it is never an entrance.
        Link menu = way("HOME", "MAIL", null, false, false);
        assertEquals(Map.of("MAIL", menu), MainWays.of(List.of(menu, back("MAIL", "HOME")),
                List.of("HOME", "MAIL"), "HOME"));
    }

    @Test
    void aWayBackIsTheLastResort() {
        assertEquals(Map.of("SHOP", "HOME", "BAG", "HOME", "LOBBY", "SHOP"),
                openers(List.of(back("SHOP", "BAG"), entrance("HOME", "SHOP"), on("HOME", "BAG"),
                        back("SHOP", "LOBBY")), "HOME", "SHOP", "BAG", "LOBBY"));
    }

    @Test
    void whatTheRootDoesNotReachStartsAtTheScreenNothingOpens() {
        assertEquals(Map.of("DEAL", "ADVERT"), openers(List.of(on("ADVERT", "DEAL"), back("DEAL", "ADVERT")),
                "HOME", "DEAL", "ADVERT"));
    }

    @Test
    void aWayToAScreenNotShownOrToItselfCountsForNothing() {
        assertEquals(Map.of(), openers(List.of(on("HOME", "HOME"), on("HOME", "GONE"), on("GONE", "HOME")), "HOME"));
        assertEquals(Map.of(), MainWays.of(List.of(), List.of(), null));
    }

    /** Whatever the ways: one for every screen the root reaches, none for the root, and no loop. */
    @Test
    void everyScreenReachedHasOneMainWayAndNoneLoops() {
        for (int seed = 0; seed < 200; seed++) {
            Random random = new Random(seed);
            int count = 2 + random.nextInt(40);
            List<String> screens = new ArrayList<>(List.of("HOME"));
            for (int i = 1; i < count; i++) screens.add("S" + i);
            List<Link> links = new ArrayList<>();
            for (int i = 0; i < count * 2; i++) {
                links.add(way(screens.get(random.nextInt(count)), screens.get(random.nextInt(count)), "x",
                        random.nextInt(3) == 0, random.nextInt(3) == 0));
            }
            Map<String, Link> main = MainWays.of(links, screens, "HOME");
            assertFalse(main.containsKey("HOME"));
            for (String reached : reached(links)) assertTrue(reached.equals("HOME") || main.containsKey(reached));
            for (String screen : screens) {
                Set<String> seen = new HashSet<>();
                for (String at = screen; main.containsKey(at); at = main.get(at).from()) {
                    assertTrue(seen.add(at), "seed " + seed + " loops at " + at);
                }
            }
        }
    }

    private static Set<String> reached(List<Link> links) {
        Set<String> reached = new HashSet<>(Set.of("HOME"));
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Link link : links) if (reached.contains(link.from()) && reached.add(link.to())) grew = true;
        }
        return reached;
    }
}
