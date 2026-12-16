// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.screens.MapForm;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The cards and edges 🗺 Screens draws, read off the bot's Java as written, as the evaluated map gives them. */
class ScreenCardsRulesTest {

    private static final Map<String, String> STAGES = Map.of("CAMPAIGN", "surveyed");

    /** {@code ScreenCardsTest}'s map, evaluated. */
    private static ScreenGraph evaluated() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home"), Setup.named("Home"), click("campaign"), click("engineer"),
                click("gold"), Hotkey.of(Key.M), click("arena").locked(picture("padlock")), click("event").occasional()));
        screens.put("CAMPAIGN", screen(marks("campaign_title"), Setup.named("Campaign")
                        .from(ref("HOME", "campaign")).allCut(),
                click("claim").tried(), click("map"), click("gems").never("spends gems")));
        screens.put("MAP", screen(marks("map_title"), Setup.named("Map").from(ref("CAMPAIGN", "map"))
                .alsoFrom(List.of(Way.of(ref("HOME", "key_m")))), Hotkey.of(Key.ESCAPE).tried()));
        screens.put("ENGINEER", screen(Setup.named("Engineer").from(ref("HOME", "engineer"))));
        screens.put("ARENA", screen(marks("arena_title"), Setup.named("Arena").from(ref("HOME", "arena"))));
        screens.put("REWARD", screen(marks("reward"), Setup.named("Reward").back(click("close_x")).popup()));
        return ScreenGraph.of(screens);
    }

    /** The same map as the bot writes it. */
    private static Map<String, String> written() {
        Map<String, String> s = new LinkedHashMap<>();
        s.put("HOME", "Setup.named(\"Home\")");
        s.put("HOME.campaign", "Button.of(Pictures.CAMPAIGN)");
        s.put("HOME.engineer", "Button.of(Pictures.ENGINEER)");
        s.put("HOME.gold", "Button.of(Pictures.GOLD)");
        s.put("HOME.key_m", "Hotkey.of(Key.M)");
        s.put("HOME.arena", "Button.of(Pictures.ARENA).locked(Pictures.PADLOCK)");
        s.put("HOME.event", "Button.of(Pictures.EVENT).occasional()");
        s.put("HOME.mark_home", "Mark.of(Pictures.HOME)");
        s.put("CAMPAIGN", "Setup.named(\"Campaign\").from(Screens.HOME.campaign).allCut()");
        s.put("CAMPAIGN.claim", "Button.of(Pictures.CLAIM).tried()");
        s.put("CAMPAIGN.map", "Button.of(Pictures.MAP)");
        s.put("CAMPAIGN.gems", "Button.of(Pictures.GEMS).never(\"spends gems\")");
        s.put("CAMPAIGN.mark_campaign_title", "Mark.of(Pictures.CAMPAIGN_TITLE)");
        s.put("MAP", "Setup.named(\"Map\").from(Screens.CAMPAIGN.map).alsoFrom(List.of(Way.of(Screens.HOME.key_m)))");
        s.put("MAP.key_escape", "Hotkey.of(Key.ESCAPE).tried()");
        s.put("MAP.mark_map_title", "Mark.of(Pictures.MAP_TITLE)");
        s.put("ENGINEER", "Setup.named(\"Engineer\").from(Screens.HOME.engineer)");
        s.put("ARENA", "Setup.named(\"Arena\").from(Screens.HOME.arena)");
        s.put("ARENA.mark_arena_title", "Mark.of(Pictures.ARENA_TITLE)");
        s.put("REWARD", "Setup.named(\"Reward\").back(Button.of(Pictures.CLOSE_X)).popup()");
        s.put("REWARD.mark_reward", "Mark.of(Pictures.REWARD)");
        return s;
    }

    private static MapRules rules(Map<String, String> screens) {
        return MapRules.of(MapSeeds.shape(screens, Map.of()), false);
    }

    /** What {@link MapForm} says of {@code map}, each part and way as held left out: what the laws read. */
    private static String said(MapForm<?, ?> map) {
        StringBuilder out = new StringBuilder("close " + map.close() + "\n");
        map.screens().values().forEach(s -> {
            out.append(s.constant()).append(' ').append(List.of(s.popup(), s.start(), s.tab(), s.allCut(), s.said()))
                    .append(" groups ").append(s.groups()).append(" back ").append(s.back())
                    .append(" in place ").append(s.inPlace().isPresent()).append(" backTo ").append(s.backTo())
                    .append(" panelOf ").append(s.panelOf()).append(" selected ").append(s.selected()).append('\n');
            s.parts().forEach((key, part) -> out.append("  ").append(key).append(' ').append(part.kind()).append(' ')
                    .append(part.traits()).append(' ').append(part.members()).append(part.escape() ? " escape\n" : "\n"));
            s.ways().forEach(way -> out.append("  way ").append(way.via()).append(' ').append(way.after())
                    .append(way.conditioned() ? " conditioned\n" : "\n"));
        });
        map.groups().values().forEach(g -> {
            out.append("group ").append(g.constant()).append(" back ").append(g.back()).append('\n');
            g.parts().forEach((field, part) -> out.append("  ").append(field).append(' ').append(part.kind())
                    .append(' ').append(part.traits()).append('\n'));
        });
        return out.toString();
    }

    @Test
    void bothReadersGiveTheSameForm() {
        assertEquals(said(evaluated().laws().map()), said(rules(written()).laws().map()));
    }

    @Test
    void bothWaysGiveEqualCards() {
        assertEquals(ScreenCards.cards(evaluated(), STAGES), ScreenCards.cards(rules(written()), STAGES));
    }

    @Test
    void bothWaysGiveEqualEdgesPathsAndTerms() {
        ScreenGraph graph = evaluated();
        MapRules rules = rules(written());
        assertEquals(ScreenCards.links(graph), ScreenCards.links(rules));
        assertEquals(ScreenCards.root(graph), rules.root());
        for (String constant : graph.screens().keySet()) {
            assertEquals(ScreenCards.path(graph, constant), ScreenCards.path(rules, constant), constant);
            assertEquals(ScreenCards.terms(graph, constant), ScreenCards.terms(rules, constant), constant);
        }
    }

    @Test
    void aWayOpenOnlyWhileAMethodOfTheBotReadsAsWritten() {
        Map<String, String> screens = written();
        screens.put("HOME.party", "Button.of(Pictures.PARTY)");
        screens.put("PARTY", "Setup.named(\"Party\").fromWay(Way.of(Screens.HOME.party).when(Bot::eventOn))");
        MapRules rules = rules(screens);
        Link party = ScreenCards.links(rules).stream().filter(l -> l.to().equals("PARTY")).findFirst().orElseThrow();
        assertEquals("Bot::eventOn", party.when());
        assertTrue(party.entrance());
        Card card = ScreenCards.card(rules, "PARTY", "");
        assertEquals("Party", card.name());
        assertEquals(List.of("Home", "Party"), ScreenCards.path(rules, "PARTY"));
    }

    @Test
    void theConstantViewFindsItsScreenByItsSetupAsWritten() {
        Map<String, String> screens = written();
        screens.put("HOME.party", "Button.of(Pictures.PARTY)");
        screens.put("PARTY", "Setup.named(\"Party\").fromWay(Way.of(Screens.HOME.party).when(Bot::eventOn))");
        screens.put("SHOP", "Setup.named(\"Shop\").from(Screens.HOME.gold)");
        screens.put("STALL", "Setup.named(\"Shop\").from(Screens.HOME.engineer)");
        MapShape map = rules(screens).map();
        // The slot's setup is read apart from the map's, as the editor reads it: equal as written, never as the same read.
        MapShape slots = rules(screens).map();
        for (String constant : List.of("PARTY", "SHOP", "STALL")) {
            assertEquals(Optional.of(constant), ScreenConstantView.constantOf(map,
                    slots.screen(constant).orElseThrow().setup()), "a way by a method of the bot, and look-alikes apart");
        }
        assertEquals(Optional.empty(), ScreenConstantView.constantOf(MapShape.EMPTY,
                map.screen("PARTY").orElseThrow().setup()), "a map that did not read: the slot draws as written");
        assertEquals(Optional.empty(), ScreenConstantView.constantOf(map, Optional.empty()));
    }
}
