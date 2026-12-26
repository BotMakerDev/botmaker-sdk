// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.screens.MapForm;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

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
            out.append(s.constant()).append(' ').append(List.of(s.overlay(), s.start(), s.tab(), s.allCut(), s.said()))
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
    void aKindWrittenOverAnotherReadsAsTheRunAppliesIt() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(evaluated().screens());
        Map<String, String> written = written();
        screens.put("OPENING", screen(marks("opening"), Setup.named("Opening").popup().start()));
        written.put("OPENING", "Setup.named(\"Opening\").popup().start()");
        written.put("OPENING.mark_opening", "Mark.of(Pictures.OPENING)");
        screens.put("BACK", screen(marks("back_page"), Setup.named("Back").from(ref("HOME", "gold")).popup()
                .notPopup().notStart()));
        written.put("BACK", "Setup.named(\"Back\").from(Screens.HOME.gold).popup().notPopup().notStart()");
        written.put("BACK.mark_back_page", "Mark.of(Pictures.BACK_PAGE)");
        assertEquals(said(ScreenGraph.of(screens).laws().map()), said(rules(written).laws().map()));
    }

    @Test
    void aBackNamingNoInputOfTheMapIsAWayBackForBoth() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(evaluated().screens());
        Map<String, String> written = written();
        screens.put("LOST", screen(Setup.named("Lost").from(ref("HOME", "event")).back(ref("GONE", "close"))));
        written.put("LOST", "Setup.named(\"Lost\").from(Screens.HOME.event).back(Screens.GONE.close)");
        ScreenGraph graph = ScreenGraph.of(screens);
        MapRules rules = rules(written);
        assertEquals(said(graph.laws().map()), said(rules.laws().map()));
        assertEquals(rules.noneCut("LOST"), graph.laws().noneCut("LOST"));
        assertTrue(!graph.laws().noneCut("LOST"), "a screen with a way back is cut");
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

    /** A map of every kind of input a row names: strips, trees and areas with their members, looks, fields, a group. */
    private static ScreenGraph everyKind() {
        MapGroup bar = ShotLayersTest.group("Bar", Map.of("home", click("nav_home").tried()));
        MapScreen list = screen(marks("list"), Setup.named("List").variants(List.of(
                        ScreenVariant.named("Halloween").inputs(List.of(ref("LIST", "pumpkin"))))),
                click("ore"), click("iron").tried(), click("skill"), click("row"), click("padlock"), click("pumpkin"),
                click("drag_me").dragsOnto(picture("slot")),
                click("quest").looks(List.of(Look.of(picture("quest_lit"), State.SELECTED))),
                TextField.of(picture("name_box")),
                Strip.of(Scroll.wheel(-5), List.of(picture("ore"), picture("iron"), picture("name_box"))).occasional()
                        .locked(picture("padlock")))
                .withInput("skills", Tree.of(List.of(Node.of(picture("skill")),
                        Node.of(picture("skill_two")).after(List.of(picture("pumpkin"))))).never("spends points"))
                .withInput("rows", Scrolling.of(Area.of(picture("header"), 0, 1, 1, 4), Scroll.wheel(-3))
                        .members(List.of(picture("row"))).info())
                .withGroup("BAR", bar);
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("LIST", list);
        screens.put("QUEST", screen(marks("quest_title"), Setup.named("Quest")
                .fromWay(Way.of(ref("LIST", "quest")).whenLooks(State.SELECTED))));
        screens.put("QUESTS", screen(marks("quests_title"), Setup.named("Quests").from(ref("LIST", "quest"))));
        return ScreenGraph.of(screens, Map.of("BAR", bar));
    }

    /** {@link #everyKind} as the bot writes it. */
    private static MapRules everyKindWritten() {
        Map<String, String> s = new LinkedHashMap<>();
        s.put("LIST", "Setup.named(\"List\").variants(List.of(ScreenVariant.named(\"Halloween\")"
                + ".inputs(List.of(Screens.LIST.pumpkin)))).has(List.of(Groups.BAR))");
        s.put("LIST.ore", "Button.of(Pictures.ORE)");
        s.put("LIST.iron", "Button.of(Pictures.IRON).tried()");
        s.put("LIST.skill", "Button.of(Pictures.SKILL)");
        s.put("LIST.row", "Button.of(Pictures.ROW)");
        s.put("LIST.padlock", "Button.of(Pictures.PADLOCK)");
        s.put("LIST.pumpkin", "Button.of(Pictures.PUMPKIN)");
        s.put("LIST.drag_me", "Button.of(Pictures.DRAG_ME).dragsOnto(Pictures.SLOT)");
        s.put("LIST.quest", "Button.of(Pictures.QUEST).looks(List.of(Look.of(Pictures.QUEST_LIT, State.SELECTED)))");
        s.put("LIST.name_box", "TextField.of(Pictures.NAME_BOX)");
        s.put("LIST.ore_strip", "Strip.of(Scroll.wheel(-5), List.of(Pictures.ORE, Pictures.IRON, Pictures.NAME_BOX))"
                + ".occasional().locked(Pictures.PADLOCK)");
        s.put("LIST.skills", "Tree.of(List.of(Node.of(Pictures.SKILL), Node.of(Pictures.SKILL_TWO)"
                + ".after(List.of(Pictures.PUMPKIN)))).never(\"spends points\")");
        s.put("LIST.rows", "Scrolling.of(Area.of(Pictures.HEADER, 0, 1, 1, 4), Scroll.wheel(-3))"
                + ".members(List.of(Pictures.ROW)).info()");
        s.put("LIST.mark_list", "Mark.of(Pictures.LIST)");
        s.put("QUEST", "Setup.named(\"Quest\").fromWay(Way.of(Screens.LIST.quest).whenLooks(State.SELECTED))");
        s.put("QUEST.mark_quest_title", "Mark.of(Pictures.QUEST_TITLE)");
        s.put("QUESTS", "Setup.named(\"Quests\").from(Screens.LIST.quest)");
        s.put("QUESTS.mark_quests_title", "Mark.of(Pictures.QUESTS_TITLE)");
        return MapRules.of(MapSeeds.shape(s, Map.of("BAR", "GroupSetup.named(\"Bar\")",
                "BAR.home", "Button.of(Pictures.NAV_HOME).tried()")), false);
    }

    /** One row's words a line, so a difference names its row. */
    private static String lines(List<Row> rows) {
        return String.join("\n", rows.stream().map(Row::toString).toList());
    }

    @Test
    void bothWaysGiveEqualRows() {
        ScreenGraph graph = evaluated();
        MapRules rules = rules(written());
        for (String constant : graph.screens().keySet()) {
            assertEquals(lines(ScreenCards.rows(graph, constant)), lines(ScreenCards.rows(rules, constant)), constant);
        }
        ScreenGraph every = everyKind();
        MapRules everyRules = everyKindWritten();
        assertEquals(lines(ScreenCards.rows(every, "LIST")), lines(ScreenCards.rows(everyRules, "LIST")));
        PartKey home = PartKey.of("BAR", "home");
        assertEquals(InputRows.of(every).row("LIST", home, "Bar's home"),
                InputRows.of(everyRules).row("LIST", home, "Bar's home"), "a group's part too");
    }

    @Test
    void aMemberTakesWhatItsHolderSaysBothWays() {
        ScreenGraph graph = everyKind();
        MapRules rules = everyKindWritten();
        for (String field : graph.fields("LIST")) {
            PartKey key = PartKey.own(field);
            assertEquals(graph.laws().input("LIST", key), rules.laws().input("LIST", key), field);
        }
        assertTrue(rules.laws().input("LIST", PartKey.own("ore")).orElseThrow().occasional(), "as its strip");
        assertTrue(rules.laws().input("LIST", PartKey.own("name_box")).orElseThrow().occasional(), "a text field too");
        assertEquals(Optional.of("spends points"),
                rules.laws().input("LIST", PartKey.own("skill")).orElseThrow().never(), "as its tree");
        assertTrue(rules.laws().input("LIST", PartKey.own("row")).orElseThrow().info(), "as its area");
        assertEquals(Optional.empty(), rules.laws().holder("LIST", PartKey.own("padlock")),
                "the proof a strip is locked by is no member of it");
        assertEquals(Optional.empty(), rules.laws().holder("LIST", PartKey.own("pumpkin")),
                "the node another one follows is named there, not held");
    }

    @Test
    void aMemberShowsWhileItsStripDoesAndNoConditionIsAsked() {
        Map<String, String> screens = written();
        screens.put("HOME.ores", "Strip.of(Scroll.wheel(-5), List.of(Pictures.GOLD, Pictures.EVENT)).when(Bot::eventOn)");
        screens.put("HOME.event", "Button.of(Pictures.EVENT).when(Bot::partyOn)");
        Map<String, String> when = ScreenCards.rows(rules(screens), "HOME").stream()
                .collect(Collectors.toMap(Row::field, Row::when));
        assertEquals("Bot::eventOn", when.get("ores"));
        assertEquals("Bot::eventOn", when.get("gold"), "its strip's, having none of its own");
        assertEquals("Bot::partyOn", when.get("event"), "its own first");
        assertEquals("", when.get("campaign"));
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
