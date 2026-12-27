// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Edge;
import com.botmaker.sdk.plugin.map.Neighbours.Neighbour;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a screen picked on the map opens and what opens it, and the way between two. */
class NeighboursTest {

    /**
     * Home opens Shop by five buttons, Shop goes back by its own, Shop opens Offer, which has no way back; Home's
     * button to Closed failed; Reward opens by itself, its one button untried.
     */
    static ScreenGraph map() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("Home").start(), click("shop1"), click("shop2"), click("shop3"),
                click("shop4"), click("shop5"), click("closed").failed("nothing moved"), click("bag")));
        screens.put("SHOP", screen(Setup.named("Shop").from(ref("HOME", "shop1")).alsoFrom(List.of(
                Way.of(ref("HOME", "shop2")), Way.of(ref("HOME", "shop3")), Way.of(ref("HOME", "shop4")),
                Way.of(ref("HOME", "shop5")))).back(click("home")), click("offer")));
        screens.put("OFFER", screen(Setup.named("Offer").from(ref("SHOP", "offer"))));
        screens.put("CLOSED", screen(Setup.named("Closed").from(ref("HOME", "closed"))));
        screens.put("BAG", screen(Setup.named("Bag").fromWay(Way.of(ref("HOME", "bag")).when(() -> true))));
        screens.put("REWARD", screen(Setup.named("Reward").overlay(), click("claim")));
        return ScreenGraph.of(screens);
    }

    private static Neighbour one(List<Neighbour> all, String screen) {
        return all.stream().filter(n -> n.screen().equals(screen)).findFirst().orElseThrow();
    }

    @Test
    void fiveButtonsToOneScreenAreOneEntry() {
        Neighbours home = Neighbours.of(map(), "HOME");
        assertEquals(List.of("SHOP", "CLOSED", "BAG"), home.out().stream().map(Neighbour::screen).toList());
        assertEquals(List.of("shop1", "shop2", "shop3", "shop4", "shop5"),
                one(home.out(), "SHOP").buttons().stream().map(Edge::label).toList());
    }

    @Test
    void aScreenBothWaysIsInBoth() {
        Neighbours shop = Neighbours.of(map(), "SHOP");
        assertTrue(shop.out().stream().anyMatch(n -> n.screen().equals("HOME")), shop.out().toString());
        assertTrue(shop.in().stream().anyMatch(n -> n.screen().equals("HOME")), shop.in().toString());
    }

    @Test
    void aWayBackWithNothingToPressIsNoWay() {
        assertEquals(List.of(), Neighbours.of(map(), "OFFER").out(), "Offer has no way back, the bot no close button");
        assertFalse(WayBetween.of(map(), "OFFER", "HOME").known());
        ScreenGraph closes = map().withClose(click("close_x"));
        assertEquals(List.of("SHOP"), Neighbours.of(closes, "OFFER").out().stream().map(Neighbour::screen).toList());
        assertEquals(2, WayBetween.of(closes, "OFFER", "HOME").presses());
    }

    @Test
    void aScreenThatOpensByItselfHasNoWayInAndSaysSo() {
        Neighbours reward = Neighbours.of(map(), "REWARD");
        assertEquals(List.of(), reward.in());
        assertTrue(reward.byItself());
        assertFalse(Neighbours.of(map(), "SHOP").byItself());
    }

    @Test
    void aButtonThatFailedAndOneOpenAtTimesAreTold() {
        Neighbours home = Neighbours.of(map(), "HOME");
        assertTrue(one(home.out(), "CLOSED").failed());
        assertFalse(one(home.out(), "CLOSED").conditional());
        assertTrue(one(home.out(), "BAG").conditional());
        assertFalse(one(home.out(), "SHOP").failed() || one(home.out(), "SHOP").conditional());
    }

    @Test
    void theWayBetweenTwoScreensIsReadBothWaysRound() {
        WayBetween there = WayBetween.of(map(), "HOME", "OFFER");
        assertEquals(List.of("shop1", "offer"), there.steps().stream().map(Edge::label).toList());
        assertEquals(2, there.presses());
        assertEquals(List.of("HOME"), WayBetween.of(map(), "SHOP", "HOME").steps().stream().map(Edge::to).toList());
    }

    @Test
    void noWayGoesThroughAButtonThatFailed() {
        assertFalse(WayBetween.of(map(), "HOME", "CLOSED").known());
        assertFalse(WayBetween.of(map(), "HOME", "REWARD").known());
    }
}
