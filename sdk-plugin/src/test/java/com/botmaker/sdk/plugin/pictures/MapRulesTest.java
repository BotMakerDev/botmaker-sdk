// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.InputStatus;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;
import com.botmaker.sdk.internal.screens.ScreenGraph.Shape;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The map's card rules read off the bot's Java as written, as {@code ScreenGraph} says them of evaluated screens. */
class MapRulesTest {

    private static final Map<String, String> SCREENS = new LinkedHashMap<>();
    private static final Map<String, String> GROUPS = new LinkedHashMap<>();

    static {
        SCREENS.put("HOME", "Setup.named(\"Home\").start().has(List.of(Groups.NAV_BAR))");
        SCREENS.put("HOME.market", "Button.of(Pictures.MARKET)");
        SCREENS.put("HOME.event", "Button.of(Pictures.EVENT)");
        SCREENS.put("HOME.arena", "Button.of(Pictures.ARENA).locked(Pictures.PADLOCK)");
        SCREENS.put("HOME.help", "Button.of(Pictures.HELP)");
        SCREENS.put("HOME.gold", "Button.of(Pictures.GOLD).tried()");
        SCREENS.put("HOME.stalls", "Strip.of(Scroll.wheel(-5), List.of(Pictures.STALL_A, Pictures.STALL_B))"
                + ".occasional()");
        SCREENS.put("HOME.stallA", "Button.of(Pictures.STALL_A)");
        SCREENS.put("MARKET", "Setup.named(\"Market\").from(Screens.HOME.market).back(Screens.MARKET.close).allCut()");
        SCREENS.put("MARKET.close", "Button.of(Pictures.CLOSE)");
        SCREENS.put("MARKET.claim", "Button.of(Pictures.CLAIM).tried()");
        SCREENS.put("ARENA", "Setup.named(\"Arena\").from(Screens.HOME.arena)");
        SCREENS.put("EVENT", "Setup.named(\"Event\").fromWay(Way.of(Screens.HOME.event).when(Bot::eventOn))");
        SCREENS.put("CHARACTER", "Setup.named(\"Character\").from(Groups.NAV_BAR.character)"
                + ".has(List.of(Groups.NAV_BAR))");
        SCREENS.put("OFFER", "Setup.named(\"Offer\").popup()");
        SCREENS.put("BAG", "Setup.named(\"Bag\").panelOf(Screens.HOME)");
        GROUPS.put("NAV_BAR", "GroupSetup.named(\"Nav bar\").back(Groups.NAV_BAR.home)");
        GROUPS.put("NAV_BAR.home", "Button.of(Pictures.NAV_HOME)");
        GROUPS.put("NAV_BAR.character", "Button.of(Pictures.NAV_CHARACTER)");
    }

    private final MapRules rules = MapRules.of(MapSeeds.shape(SCREENS, GROUPS), false);

    @Test
    void theTreeIsReadOffTheWaysIn() {
        assertEquals(Optional.of("HOME"), rules.root());
        assertEquals(Optional.of("HOME"), rules.parent("MARKET"));
        assertEquals(Optional.of("HOME"), rules.parent("EVENT"), "a way written whole");
        assertEquals(Optional.of("HOME"), rules.parent("CHARACTER"), "a group's input, from the first screen with it");
        assertEquals(Optional.empty(), rules.parent("BAG"));
        assertEquals(Optional.of("HOME"), rules.panelOf("BAG"));
        assertEquals(Set.of("HOME"), rules.opensFrom("CHARACTER"), "a group's input, on the screen showing it");
        assertEquals(Set.of(), rules.opensFrom("OFFER"), "a popup opens on its own");
        assertEquals(Set.of("HOME"), rules.dependsOn("MARKET"));
        assertTrue(rules.map().screen("BAG").orElseThrow().panel());
        assertFalse(rules.map().screen("OFFER").orElseThrow().panel());
        List<MapRules.Lead> leads = rules.leads("HOME", PartKey.own("event"));
        assertEquals(1, leads.size());
        assertEquals("EVENT", leads.getFirst().to());
        assertEquals(Optional.of("Bot::eventOn"), leads.getFirst().way().when().orElseThrow().label(),
                "a condition kept as written, never asked");
    }

    @Test
    void aNewFieldIsNamedBesideTheScreensOwnAndAResendIsAnInputAWalkPresses() {
        ScreenShape home = rules.map().screen("HOME").orElseThrow();
        assertEquals("market2", home.fieldFor("Market"));
        assertEquals("newThing", home.fieldFor("new thing"));
        assertEquals("home", home.fieldFor("home"), "a group's part is no field of its own");
        assertEquals(Optional.empty(), ScreenEdits.resendProblem(rules, "HOME", "help", 45, 1));
        assertTrue(ScreenEdits.resendProblem(rules, "HOME", "arena", 45, 1).isPresent(), "locked");
        assertTrue(ScreenEdits.resendProblem(rules, "HOME", "nothing", 45, 1).orElseThrow().contains("its inputs"));
        assertTrue(ScreenEdits.resendProblem(rules, "HOME", "help", 45, 0).isPresent(), "times below 1");
        assertTrue(ScreenEdits.resendProblem(rules, "NOWHERE", "help", 45, 1).isPresent(), "no screen");
    }

    @Test
    void aWayEditFindsTheWayAsWritten() {
        assertTrue(ScreenEdits.hasWay(rules, "MARKET", "HOME", "market"));
        assertTrue(ScreenEdits.hasWay(rules, "EVENT", "HOME", "event"), "a fromWay with its condition");
        assertFalse(ScreenEdits.hasWay(rules, "MARKET", "HOME", "event"));
        assertFalse(ScreenEdits.hasWay(rules, "CHARACTER", "HOME", "character"), "a group's part is no own field");
        assertFalse(ScreenEdits.hasWay(rules, "ARENA", "HOME", null), "a way through an input is not on its own");
        assertFalse(ScreenEdits.hasWay(rules, "NOWHERE", "HOME", "market"));
    }

    @Test
    void aNewWayIsRefusedByTheMapAsWritten() {
        assertEquals(Optional.empty(), ScreenEdits.wayRefused(rules, "MARKET", "HOME", PartKey.own("help")));
        assertEquals(Optional.of("market leads to Market already."),
                ScreenEdits.wayRefused(rules, "MARKET", "HOME", PartKey.own("market")));
        assertEquals(Optional.of("NAV_BAR.character leads to Character already."), ScreenEdits.wayRefused(rules,
                "CHARACTER", "HOME", new PartKey.OfGroup("NAV_BAR", "character")), "a group's part, as written");
        assertEquals(Optional.of("Home has no input nothing."),
                ScreenEdits.wayRefused(rules, "MARKET", "HOME", PartKey.own("nothing")));
        assertEquals(Optional.of("Offer is a popup, opened by the game itself: no way leads into it."),
                ScreenEdits.wayRefused(rules, "OFFER", "HOME", PartKey.own("help")));
        assertEquals(Optional.of("Home is the screen the game opens on: no way leads into it."),
                ScreenEdits.wayRefused(rules, "HOME", "MARKET", PartKey.own("claim")));
        assertEquals(Optional.of("no screen NOWHERE in the map."),
                ScreenEdits.wayRefused(rules, "NOWHERE", "HOME", PartKey.own("help")));
    }

    @Test
    void aScreensKindIsItsLastKindCall() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").start()");
        screens.put("BAG", "Setup.named(\"Bag\").panelOf(Screens.HOME).popup().notPopup()");
        screens.put("SACK", "Setup.named(\"Sack\").panelOf(Screens.HOME).overlay().notOverlay()");
        screens.put("GIFT", "Setup.named(\"Gift\").tab().overlay().notStart()");
        screens.put("OLD_GIFT", "Setup.named(\"Old gift\").tab().popup().notStart()");
        screens.put("PACK", "Setup.named(\"Pack\").panelOf(Screens.HOME).notPopup()");
        screens.put("SHOP", "Setup.named(\"Shop\").ready().notReady()");
        MapShape map = MapSeeds.shape(screens, Map.of());
        assertFalse(map.screen("BAG").orElseThrow().panel(), "a popup made a screen of the tree again");
        assertFalse(map.screen("SACK").orElseThrow().panel(), "an overlay made a screen of its own again");
        assertFalse(map.screen("SACK").orElseThrow().overlay());
        for (String gift : List.of("GIFT", "OLD_GIFT")) {
            assertTrue(map.screen(gift).orElseThrow().overlay(), gift);
            assertFalse(map.screen(gift).orElseThrow().tab(), gift);
        }
        assertTrue(map.screen("PACK").orElseThrow().panel(), "notPopup on no popup changes nothing");
        assertFalse(map.screen("SHOP").orElseThrow().ready());
    }

    @Test
    void whatIsTriedLeftAndDoneFollowsTheRunsRules() {
        assertEquals(List.of("help"), rules.untried("HOME"),
                "opened, locked and tried aside, and a strip's member comes and goes as its strip does");
        assertEquals(List.of("help"), rules.left("HOME"));
        assertEquals(List.of("stalls", "stallA"), rules.unseen("HOME"));
        assertTrue(rules.input("HOME", "stallA").orElseThrow().occasional());
        assertTrue(rules.isInfo("HOME", "help"));
        assertEquals(InputStatus.LINKED, rules.status("HOME", "arena"));
        assertEquals(InputStatus.STAYS, rules.status("HOME", "gold"));
        assertEquals(InputStatus.UNTRIED, rules.status("HOME", "help"));
        assertFalse(rules.done("HOME"));
        assertTrue(rules.done("MARKET"), "all cut, its close the way back and its claim tried");
        assertEquals(Optional.of(Shape.ACTIVITY), rules.shape("MARKET"));
        assertEquals(Optional.of(Shape.ACTIVITY), rules.shape("HOME"), "gold stayed");
        assertTrue(rules.noneCut("BAG"));
        assertFalse(rules.noneCut("OFFER"), "a popup closes by the usual close");
        assertTrue(rules.done("OFFER"));
    }

    @Test
    void waysBackAndPresenceComeFromTheScreensAndTheirGroups() {
        assertTrue(rules.isBack("MARKET", PartKey.own("close")));
        assertTrue(rules.isBack("HOME", PartKey.of("NAV_BAR", "home")), "the group's back, which Home shows");
        assertTrue(rules.tried("MARKET", PartKey.own("close")));
        assertTrue(rules.wayOut("MARKET").isPresent());
        assertEquals(Presence.LOCKED, rules.presence("ARENA"));
        assertEquals(Presence.ALWAYS, rules.presence("MARKET"));
        assertEquals(Presence.ALWAYS, rules.presence("OFFER"));
        assertEquals(Presence.ALWAYS, rules.presence("BAG"), "made known from none");

        List<MapRules.Edge> edges = rules.edges();
        assertTrue(edges.stream().anyMatch(e -> e.back() && e.from().equals("MARKET") && e.to().equals("HOME")
                && e.field().equals(Optional.of("close"))));
        assertTrue(edges.stream().anyMatch(e -> !e.back() && e.from().equals("HOME") && e.to().equals("CHARACTER")
                && e.input().equals(Optional.of(PartKey.of("NAV_BAR", "character")))));
        assertFalse(edges.stream().anyMatch(e -> !e.back() && e.from().equals("CHARACTER")
                && e.to().equals("CHARACTER")), "a group's input opens nothing from the screen it opens");
        assertTrue(edges.stream().anyMatch(e -> e.back() && e.from().equals("CHARACTER") && e.to().equals("HOME")
                && e.input().equals(Optional.of(PartKey.of("NAV_BAR", "home")))));
    }

    /**
     * The graph's rules read off the bot's Java: home past the loading screen, costs by the times the setups write,
     * a screen with no way back a trap, the screens a fight ends on, and the work left to explore.
     */
    @Test
    void homeTrapsAndCostsAreReadOffTheJava() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("LOADING", "Setup.named(\"Loading\").start().loads(Duration.ofSeconds(5))");
        screens.put("HOME", "Setup.named(\"Home\").after(Screens.LOADING)"
                + ".alsoFrom(List.of(Way.of(Screens.SHOP.close)))");
        screens.put("HOME.shop", "Button.of(Pictures.SHOP).free()");
        screens.put("HOME.pit", "Button.of(Pictures.PIT)");
        screens.put("HOME.fight", "Button.of(Pictures.FIGHT).free()");
        screens.put("HOME.gift", "Button.of(Pictures.GIFT)");
        screens.put("SHOP", "Setup.named(\"Shop\").from(Screens.HOME.shop).back(Screens.SHOP.close)"
                + ".takes(Duration.ofMillis(700))");
        screens.put("SHOP.close", "Button.of(Pictures.CLOSE)");
        screens.put("PIT", "Setup.named(\"Pit\").from(Screens.HOME.pit)");
        screens.put("FIGHT", "Setup.named(\"Fight\").from(Screens.HOME.fight).loads(Duration.ofSeconds(40))");
        screens.put("VICTORY", "Setup.named(\"Victory\").after(Screens.FIGHT).back(Screens.VICTORY.ok)");
        screens.put("VICTORY.ok", "Button.of(Pictures.OK).free()");
        screens.put("DEFEAT", "Setup.named(\"Defeat\").after(Screens.FIGHT).back(Screens.DEFEAT.ok)");
        screens.put("DEFEAT.ok", "Button.of(Pictures.OK).free()");
        MapRules graph = MapRules.of(MapSeeds.shape(screens, Map.of()), false);

        assertEquals(Optional.of("HOME"), graph.home(), "past the start screen it loads");
        assertEquals(5_000, graph.loadMs("LOADING"));
        assertEquals(5_000L, graph.costsFrom("LOADING").get("HOME"));
        assertEquals(1_000L, graph.costsFrom("HOME").get("SHOP"), "its 700 ms and a step");
        assertEquals(List.of("PIT"), graph.traps(), "no way back, and no usual close button");
        assertEquals(List.of("VICTORY", "DEFEAT"), graph.results("FIGHT"));
        assertEquals(List.of("SHOP", "PIT", "FIGHT"), graph.children("HOME"));
        assertEquals(2, graph.depth("SHOP").orElseThrow());
        assertEquals(List.of(InputAt.of("SHOP", "close")), graph.backWaysInto("HOME"));
        assertEquals(List.of(InputAt.of("HOME", "pit"), InputAt.of("HOME", "gift"), InputAt.of("SHOP", "close")),
                graph.untagged());
        assertEquals(Optional.of("HOME"), graph.nextWork(Optional.empty()),
                "the shallowest not done: Loading holds nothing to press");
        assertEquals(Optional.of("SHOP"), graph.nextToExplore(Optional.of("SHOP")),
                "the nearest not done: Shop itself, not all cut");
        assertEquals(Set.of("HOME"), graph.opensFrom("SHOP"));
        assertEquals("Next to explore: Home, the nearest screen not done from Shop, where the run is.",
                graph.nextWorkSaid(Optional.of("SHOP")), "Shop's close is its way back: nothing left there; "
                        + "Home's gift is untried");
    }

    /** A time written by a method of the bot is no time the editor can read: the usual one, never a failed read. */
    @Test
    void aTimeTheEditorCannotEvaluateCostsTheUsual() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.shop", "Button.of(Pictures.SHOP)");
        screens.put("SHOP", "Setup.named(\"Shop\").from(Screens.HOME.shop).takes(Bot.slow())");
        MapRules graph = MapRules.of(MapSeeds.shape(screens, Map.of()), false);

        assertEquals(1_300L, graph.costsFrom("HOME").get("SHOP"), "the usual second and a step");
    }
}
