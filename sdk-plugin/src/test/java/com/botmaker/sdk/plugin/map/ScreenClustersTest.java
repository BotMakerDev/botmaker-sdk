// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.map.ScreenClusters.Group;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenClustersTest {

    private static Link way(String from, String to) {
        return new Link(from, to, null, null, false, false, "", "");
    }

    @Test
    void twoTrianglesJoinedByOneWayAreTwoGroups() {
        List<String> screens = List.of("A", "B", "C", "D", "E", "F");
        // A second way between A and B, and between D and E: D has the most ways of its triangle.
        List<Link> ways = List.of(way("A", "B"), way("B", "C"), way("C", "A"), way("A", "B"),
                way("D", "E"), way("E", "F"), way("F", "D"), way("E", "D"), way("C", "D"));
        List<Group> groups = ScreenClusters.of(screens, ways);
        assertEquals(2, groups.size(), groups.toString());
        assertEquals(List.of("A", "B", "C"), groups.get(0).screens());
        assertEquals(List.of("D", "E", "F"), groups.get(1).screens());
        assertEquals("A", groups.get(0).name(), "A and B have three ways each: the first wins");
        assertEquals("D", groups.get(1).name(), "D has four ways");
    }

    @Test
    void oneCliqueIsOneGroup() {
        List<String> screens = List.of("A", "B", "C", "D");
        List<Link> ways = new ArrayList<>();
        for (String a : screens) for (String b : screens) if (!a.equals(b)) ways.add(way(a, b));
        List<Group> groups = ScreenClusters.of(screens, ways);
        assertTrue(groups.size() <= 1, groups.toString());
        if (!groups.isEmpty()) assertEquals(screens, groups.getFirst().screens());
    }

    @Test
    void noWaysNoGroups() {
        assertEquals(List.of(), ScreenClusters.of(List.of("A", "B", "C"), List.of()));
        assertEquals(List.of(), ScreenClusters.of(List.of(), List.of()));
    }

    @Test
    void sameInputSameGroups() {
        List<String> screens = List.of("A", "B", "C", "D", "E", "F", "G");
        List<Link> ways = List.of(way("A", "B"), way("B", "C"), way("C", "A"), way("D", "E"), way("E", "F"),
                way("F", "D"), way("C", "D"), way("G", "A"), way("G", "F"));
        assertEquals(ScreenClusters.of(screens, ways), ScreenClusters.of(screens, ways));
    }

    private static List<Group> kept(List<Group> before, List<String> screens, Link... ways) {
        return ScreenClusters.kept(before, screens, MainWays.of(List.of(ways), screens, "HOME"), "HOME");
    }

    private static final List<Group> TWO = List.of(new Group("HOME", List.of("HOME", "BAG")),
            new Group("SHOP", List.of("SHOP", "OFFER")));

    @Test
    void aNewScreenJoinsTheGroupThatOpensItAtItsEnd() {
        // CART comes first in the map's order, and hangs on SALE, which is new too.
        List<Group> now = kept(TWO, List.of("CART", "HOME", "BAG", "SHOP", "OFFER", "SALE"), way("HOME", "BAG"),
                way("HOME", "SHOP"), way("SHOP", "OFFER"), way("OFFER", "SALE"), way("SALE", "CART"));
        assertEquals(List.of(TWO.getFirst(), new Group("SHOP", List.of("SHOP", "OFFER", "SALE", "CART"))), now);
    }

    @Test
    void aNewScreenNothingOpensGoesWithThoseNoButtonOpens() {
        List<Group> now = kept(TWO, List.of("HOME", "BAG", "SHOP", "OFFER", "NEWS"), way("HOME", "SHOP"));
        assertEquals(List.of(TWO.get(0), TWO.get(1), new Group(ScreenClusters.NOT_OPENED, List.of("NEWS"))), now);
    }

    @Test
    void noScreenChangesGroupWhenTheWaysDo() {
        // OFFER is opened from HOME alone now, and by many buttons: it stays with SHOP until the map is regrouped.
        assertEquals(TWO, kept(TWO, List.of("HOME", "BAG", "SHOP", "OFFER"), way("HOME", "OFFER"),
                way("HOME", "OFFER"), way("BAG", "OFFER")));
    }

    @Test
    void aGroupWhoseMainScreenIsDeletedTakesItsNextOnesName() {
        assertEquals(List.of(TWO.getFirst(), new Group("OFFER", List.of("OFFER"))),
                kept(TWO, List.of("HOME", "BAG", "OFFER")));
    }

    @Test
    void everyScreenIsInOneGroup() {
        List<String> screens = List.of("HOME", "BAG", "NEWS", "REWARD");
        List<Link> links = List.of(way("HOME", "BAG"), way("REWARD", "HOME"));
        Map<String, Link> main = MainWays.of(links, screens, "HOME");
        assertEquals(List.of(new Group("HOME", List.of("HOME", "BAG")),
                        new Group(ScreenClusters.NOT_OPENED, List.of("NEWS", "REWARD"))),
                ScreenClusters.all(screens, links, Set.of("REWARD"), main, "HOME"));
        assertEquals(List.of(new Group("HOME", List.of("HOME"))),
                ScreenClusters.all(List.of("HOME"), List.of(), Set.of(), Map.of(), "HOME"), "the first screen alone");
    }
}
