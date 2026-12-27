// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.key;
import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static com.botmaker.sdk.internal.screens.MapFixtures.with;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The screen map read as a graph: Discovery's order (breadth first), the ways a run may take, and what is not always
 * there. Each input is a field of its screen, and a way names the field it goes through.
 */
class ScreenGraphTest {

    /**
     * Home opens Campaign and Engineer; Campaign opens Map; Home's gold is left to try. Each way in names its input
     * by reference, as an editor holds it, so a test can change one screen and keep the others' ways in.
     */
    private static Map<String, MapScreen> firestone() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home"), Setup.named("Home"), click("campaign"), click("engineer"),
                click("gold")));
        screens.put("CAMPAIGN", screen(marks("campaign_title"), Setup.named("Campaign")
                        .from(ref("HOME", "campaign")),
                click("claim").tried(), click("map"), click("gems").never("spends gems")));
        screens.put("MAP", screen(marks("map_title"), Setup.named("Map").from(ref("CAMPAIGN", "map")),
                key(Key.ESCAPE).tried()));
        screens.put("ENGINEER", screen(Setup.named("Engineer").from(ref("HOME", "engineer"))));
        return screens;
    }

    @Test
    void aScreensPicturesAreItsMarkerItsInputsTheirLocksAndItsWayBackEachOnce() {
        Map<String, MapScreen> screens = firestone();
        screens.put("CAMPAIGN", screen(marks("campaign_title"), screens.get("CAMPAIGN").setup().back(click("close_x")),
                click("claim"),
                click("arena").locked(picture("padlock")), key(Key.ESCAPE)));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of("campaign_title", "claim", "arena", "padlock", "close_x"), graph.pictures("CAMPAIGN"));
        assertEquals(List.of(), graph.pictures("ENGINEER"), "no marker yet, nothing cut");
        assertEquals(List.of(), graph.pictures("NOWHERE"));
    }

    /** An app's readout is an element, measured from no picture (2026-11-27: read_map threw on Settings' Battery). */
    @Test
    void anElementReadoutAddsNoPicture() {
        Map<String, MapScreen> screens = firestone();
        screens.put("MAP", screens.get("MAP").withReadout("level", Readout.element(Element.byId("level"))));

        assertEquals(List.of("map_title"), ScreenGraph.of(screens).pictures("MAP"));
    }

    @Test
    void aScreensLooksAreItsToo_andAPictureGoingTakesItOffTheScreenButNotOffAWayIn() {
        Map<String, MapScreen> screens = firestone();
        Button claim = click("claim").looks(List.of(Look.of(picture("claim_badge"), MapFixtures.BADGE)));
        screens.put("CAMPAIGN", screen(marks("campaign_title"), screens.get("CAMPAIGN").setup()
                .variants(List.of(ScreenVariant.named("Halloween").markers(marks("pumpkin"))
                        .inputs(List.of(ref("CAMPAIGN", "candy"))))), claim, click("map"),
                click("candy").occasional()));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of("campaign_title", "pumpkin", "claim", "claim_badge", "map", "candy"),
                graph.pictures("CAMPAIGN"));
        assertEquals(List.of("candy"), graph.unseen("CAMPAIGN"), "a look's input comes and goes with it");

        MapScreen campaign = screens.get("CAMPAIGN");
        assertEquals(click("claim"), ScreenGraph.without(campaign, "claim_badge").inputs().get("claim"),
                "a button's look goes, the button stays");
        MapScreen candyless = ScreenGraph.without(campaign, "candy");
        assertFalse(candyless.inputs().containsKey("candy"));
        assertEquals(List.of(), candyless.variants().getFirst().inputs(), "the look names it no more");
        assertEquals(List.of(), ScreenGraph.without(campaign, "pumpkin").variants(),
                "a look told by the picture alone goes with it, or it would match every frame");
        assertEquals(campaign.from(), ScreenGraph.without(campaign, "campaign").from(), "a way in is kept");
        assertTrue(graph.enteredBy("CAMPAIGN", "campaign"), "so the picture it opens by stays used");
        assertFalse(graph.enteredBy("CAMPAIGN", "candy"));
        Setup withLooks = MapScreen.withVariant(MapScreen.withVariant(campaign.setup(), ScreenVariant.named("Winter")),
                ScreenVariant.named("Halloween").markers(marks("bat")));
        assertEquals(List.of("Halloween", "Winter"), withLooks.variants().stream().map(ScreenVariant::name).toList(),
                "a look edited keeps its place");

        MapScreen stripped = screen("Home", click("tavern"), click("arena"), click("campaign"),
                MapFixtures.list(Scroll.wheel(-5), marks("tavern", "arena", "campaign")));
        MapScreen arenaless = ScreenGraph.without(stripped, "arena");
        assertEquals(List.of("tavern", "campaign"), arenaless.areas().get("tavern_list").members().stream()
                .map(ImageTemplate::id).toList(), "a picture gone is off its list");
        assertEquals(List.of(), ScreenGraph.without(ScreenGraph.without(arenaless, "tavern"), "campaign").areas()
                .get("tavern_list").members(), "an area of no member stays");
    }

    @Test
    void aButtonLeadsWhereItsLookItsCopyAndItsMethodSay() {
        Map<String, MapScreen> screens = firestone();
        screens.put("ENGINEER", screens.get("ENGINEER").setup(s -> s.alsoFrom(List.of(
                Way.of(ref("HOME", "campaign")).whenLooks(State.DISABLED),
                Way.of(ref("HOME", "campaign")).pick(Pick.nth(2, Order.NORTH))))));
        ScreenGraph graph = ScreenGraph.of(screens);

        List<ScreenGraph.Lead> leads = graph.leads("HOME", "campaign");
        assertEquals(List.of("CAMPAIGN", "ENGINEER", "ENGINEER"), leads.stream().map(ScreenGraph.Lead::to).toList());
        assertEquals(State.DISABLED, leads.get(1).state());
        assertEquals(Pick.nth(2, Order.NORTH), leads.get(2).pick());
        ScreenGraph.Edge copy = graph.edges().stream().filter(e -> e.pick() != null).findFirst().orElseThrow();
        assertEquals("campaign #2 from the north", copy.label());
    }

    @Test
    void anInputThatOpenedAScreenIsTriedAndTheTreeReadsOffEachScreensWayIn() {
        ScreenGraph graph = ScreenGraph.of(firestone());

        assertEquals(Optional.of("HOME"), graph.parent("CAMPAIGN"));
        assertEquals(List.of("CAMPAIGN", "ENGINEER"), graph.children("HOME"));
        assertEquals(Optional.of("CAMPAIGN"), graph.opens("HOME", "campaign"));
        assertEquals(List.of("gold"), graph.untried("HOME"));
        assertTrue(graph.untried("CAMPAIGN").isEmpty(), "in place, opened and never are all tried");
        assertEquals(OptionalInt.of(2), graph.depth("MAP"));
        assertEquals(Set.of("CAMPAIGN", "HOME"), graph.above("MAP"));
        assertEquals(Set.of("CAMPAIGN", "HOME"), graph.dependsOn("MAP"));
    }

    /** Breadth first (the user's call, 2026-10-16): a screen's own inputs, then the screens they opened, shallowest first. */
    @Test
    void discoveryExploresTheShallowestScreenWithInputsLeftFirst() {
        Map<String, MapScreen> screens = allCut(firestone());
        assertEquals(Optional.of("HOME"), ScreenGraph.of(screens).nextToExplore(),
                "Home's gold before Engineer, which it opened");

        screens.put("HOME", with(screens.get("HOME"), click("gold").tried()));
        screens.put("MAP", with(screens.get("MAP"), click("node")));
        assertEquals(Optional.of("ENGINEER"), ScreenGraph.of(screens).nextToExplore(), "Engineer, a step down, "
                + "before Map, two");
        Map<String, MapScreen> fickle = new LinkedHashMap<>(screens);
        fickle.put("HOME", with(fickle.get("HOME"), click("engineer").occasional()));
        assertEquals(Optional.of("MAP"), ScreenGraph.of(fickle).nextToExplore(),
                "a screen whose way in comes and goes waits for every other");
        fickle.put("HOME", with(fickle.get("HOME"), click("engineer").locked(picture("padlock"))));
        fickle.put("MAP", with(fickle.get("MAP"), click("node").tried()));
        assertEquals(Optional.empty(), ScreenGraph.of(fickle).nextToExplore(), "a locked screen is none to go to");

        screens.put("ENGINEER", with(screens.get("ENGINEER"), click("upgrade").tried()));
        assertEquals(Optional.of("MAP"), ScreenGraph.of(screens).nextToExplore());
        screens.put("MAP", with(screens.get("MAP"), click("node").tried()));
        assertEquals(Optional.empty(), ScreenGraph.of(screens).nextToExplore(), "nothing left");
    }

    /** Help, rules and leaderboards only tell: tried last on their screen, and explored after every other screen. */
    @Test
    void informationIsTriedAndExploredLast() {
        Map<String, MapScreen> screens = allCut(firestone());
        Input ranks = click("ranks").info();
        screens.put("HOME", screen(screens.get("HOME").setup(), click("help_button"), ranks, click("campaign"),
                click("engineer"), click("gold")));
        assertEquals(List.of("gold", "help_button", "ranks"), ScreenGraph.of(screens).untried("HOME"));
        assertTrue(ScreenGraph.isInfo(null, click("i")) && ScreenGraph.isInfo(null, click("how_to_play")));
        assertTrue(ScreenGraph.isInfo("infoLuck", click("x")), "a field's words count as a picture's");
        assertFalse(ScreenGraph.isInfo(null, click("rank_up")) || ScreenGraph.isInfo(null, click("tier_i_reward"))
                || ScreenGraph.isInfo(null, click("guide_arrow")), "a rank-up or a tier's button does work");

        screens.put("HOME", with(screens.get("HOME"), ranks.tried(), click("gold").tried()));
        Map<String, MapScreen> withHelp = new LinkedHashMap<>();
        withHelp.put("HOME", screens.get("HOME"));
        withHelp.put("RULES", screen(Setup.named("Rules").from(ref("HOME", "help_button"))));
        screens.forEach(withHelp::putIfAbsent);
        withHelp.put("MAP", with(withHelp.get("MAP"), click("node")));
        ScreenGraph graph = ScreenGraph.of(withHelp);
        assertEquals(Optional.of("ENGINEER"), graph.nextToExplore(), "Rules, declared first, opened by help, waits");
        withHelp.put("ENGINEER", with(withHelp.get("ENGINEER"), click("upgrade").tried()));
        assertEquals(Optional.of("MAP"), ScreenGraph.of(withHelp).nextToExplore(), "a deeper screen before help");
        withHelp.put("MAP", with(withHelp.get("MAP"), click("node").tried()));
        assertEquals(Optional.of("RULES"), ScreenGraph.of(withHelp).nextToExplore());
    }

    @Test
    void anInputsStatusIsLinkedStaysNotPressedFailedOrUntried() {
        Map<String, MapScreen> screens = firestone();
        screens.put("CAMPAIGN", with(screens.get("CAMPAIGN"), click("arena").locked(picture("padlock")),
                click("chest").failed("nothing changed"), click("shop")));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(InputStatus.LINKED, graph.status("CAMPAIGN", "map"), "it opens Map");
        assertEquals(InputStatus.STAYS, graph.status("CAMPAIGN", "claim"));
        assertEquals(InputStatus.NOT_PRESSED, graph.status("CAMPAIGN", "gems"), "never done");
        assertEquals(InputStatus.NOT_PRESSED, graph.status("CAMPAIGN", "arena"), "locked");
        assertEquals(InputStatus.FAILED, graph.status("CAMPAIGN", "chest"));
        assertEquals(InputStatus.UNTRIED, graph.status("CAMPAIGN", "shop"));
        assertEquals(List.of("chest", "shop"), graph.left("CAMPAIGN"), "a failed input is still to press");
        assertEquals(null, click("chest").failed("x").tried().failed(), "a press that took clears the failure");
    }

    /** Review Focus 1: inputs never pressed are accounted for, so the run leaves the screen instead of circling. */
    @Test
    void aScreenOfOnlyNeverAndLockedInputsIsDone() {
        Map<String, MapScreen> screens = firestone();
        screens.put("SHOP", screen(marks("shop_title"), Setup.named("Shop").from(ref("HOME", "gold"))
                .allCut(), click("buy_gems").never("real money"), click("vip").locked(picture("padlock"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of(), graph.left("SHOP"));
        assertTrue(graph.done("SHOP"));
    }

    @Test
    void aPictureScreenIsDoneOnlyOnceAllCut() {
        Map<String, MapScreen> screens = firestone();
        assertEquals(List.of(), ScreenGraph.of(screens).left("CAMPAIGN"), "claim stays, map is linked, gems never");
        assertFalse(ScreenGraph.of(screens).done("CAMPAIGN"), "an element nobody cut may be on it still");

        screens.put("CAMPAIGN", screens.get("CAMPAIGN").setup(Setup::allCut));
        assertTrue(ScreenGraph.of(screens).done("CAMPAIGN"));
        assertFalse(ScreenGraph.of(screens).done("ENGINEER"), "nothing cut is never done");
    }

    @Test
    void aFailedInputIsOwedAsFailedNotUntried() {
        Map<String, MapScreen> screens = firestone();
        screens.put("CAMPAIGN", with(screens.get("CAMPAIGN"), click("shop").failed("nothing changed"))
                .setup(Setup::allCut));
        ScreenGraph graph = ScreenGraph.of(screens);
        assertEquals(InputStatus.FAILED, graph.status("CAMPAIGN", "shop"));
        assertFalse(graph.done("CAMPAIGN"), "a failed press holds its screen back");
        assertTrue(graph.owed().contains("Campaign: failed shop"), graph.owed().toString());
        assertTrue(graph.owed().stream().noneMatch(o -> o.startsWith("Campaign: untried")), graph.owed().toString());
    }

    @Test
    void nextFinishesHereThenTheNearest() {
        Map<String, MapScreen> screens = firestone();
        screens.put("HOME", with(screens.get("HOME"), click("gold").tried()).setup(Setup::allCut));
        screens.put("CAMPAIGN", with(screens.get("CAMPAIGN"), click("shop")).setup(Setup::allCut));
        assertEquals(Optional.of("CAMPAIGN"), ScreenGraph.of(screens).nextToExplore(Optional.of("CAMPAIGN")),
                "its shop is still to press");

        screens.put("CAMPAIGN", with(screens.get("CAMPAIGN"), click("shop").tried()));
        ScreenGraph graph = ScreenGraph.of(screens);
        assertTrue(graph.done("CAMPAIGN"));
        assertEquals(Optional.of("ENGINEER"), graph.nextToExplore(), "breadth first: Engineer, a step down");
        assertEquals(Optional.of("MAP"), graph.nextToExplore(Optional.of("CAMPAIGN")),
                "Map one way away, not Engineer two");
    }

    @Test
    void nextWithNoPlaceIsTodaysOrder() {
        ScreenGraph graph = ScreenGraph.of(firestone());
        assertEquals(Optional.of("HOME"), graph.nextToExplore(Optional.empty()));
        assertEquals(graph.nextToExplore(), graph.nextToExplore(Optional.of("NOWHERE")), "a screen not on the map");
    }

    @Test
    void aWayInOtherThanTheTreesAndAWayBackMakeShorterPaths() {
        Map<String, MapScreen> screens = firestone();
        ScreenGraph tree = ScreenGraph.of(screens);
        List<ScreenGraph.Edge> viaHome = tree.pathTo("MAP", "ENGINEER", edge -> true).orElseThrow();
        assertEquals(List.of("CAMPAIGN", "HOME", "ENGINEER"), viaHome.stream().map(ScreenGraph.Edge::to).toList());
        assertTrue(viaHome.getFirst().back() && viaHome.getFirst().via() == null, "the default way out");

        screens.put("MAP", with(screens.get("MAP"), click("engineer_shortcut")));
        screens.put("ENGINEER", screens.get("ENGINEER").setup(s -> s.alsoFrom(List.of(
                Way.of(ref("MAP", "engineer_shortcut"))))));
        List<ScreenGraph.Edge> shortcut = ScreenGraph.of(screens).pathTo("MAP", "ENGINEER", edge -> true)
                .orElseThrow();
        assertEquals(1, shortcut.size());
        assertEquals(click("engineer_shortcut"), shortcut.getFirst().via());
        assertEquals(PartKey.own("engineer_shortcut"), shortcut.getFirst().input());

        assertEquals(Optional.empty(), tree.pathTo("MAP", "ENGINEER", edge -> !edge.back()), "no way back allowed");
        assertEquals(Optional.of(List.of()), tree.pathTo("MAP", "MAP", edge -> true));
    }

    /** Root to Target through Slow, taking {@code slow}, or through Fast1 and Fast2, each taking {@code fast}. */
    private static Map<String, MapScreen> slowOrFast(Duration slow, Duration fast) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("ROOT", screen("Root", click("to_slow"), click("to_fast")));
        screens.put("SLOW", screen(Setup.named("Slow").from(ref("ROOT", "to_slow")).takes(slow), click("slow_on")));
        screens.put("FAST1", screen(Setup.named("Fast1").from(ref("ROOT", "to_fast")).takes(fast),
                click("fast_on")));
        screens.put("FAST2", screen(Setup.named("Fast2").from(ref("FAST1", "fast_on")).takes(fast),
                click("fast_end")));
        screens.put("TARGET", screen(Setup.named("Target").from(ref("SLOW", "slow_on"))
                .alsoFrom(List.of(Way.of(ref("FAST2", "fast_end"))))));
        return screens;
    }

    /** A walk takes the quicker path by each screen's measured time, not the one of fewest steps (2026-10-22). */
    @Test
    void aSlowEdgeLosesToTwoFastOnes() {
        ScreenGraph graph = ScreenGraph.of(slowOrFast(Duration.ofSeconds(5), Duration.ofMillis(200)));
        List<ScreenGraph.Edge> path = graph.pathTo("ROOT", "TARGET", edge -> true).orElseThrow();
        assertEquals(List.of("FAST1", "FAST2", "TARGET"), path.stream().map(ScreenGraph.Edge::to).toList(),
                "0.5 + 0.5 + 1.3 s beats 5.3 + 1.3 s");
    }

    /** A map with no time measured walks the path of fewest steps, the first of them in map order. */
    @Test
    void noCostsGiveTheBfsPath() {
        ScreenGraph graph = ScreenGraph.of(slowOrFast(null, null));
        assertEquals(List.of("SLOW", "TARGET"), graph.pathTo("ROOT", "TARGET", edge -> true).orElseThrow().stream()
                .map(ScreenGraph.Edge::to).toList());
        assertEquals(List.of("CAMPAIGN", "HOME", "ENGINEER"), ScreenGraph.of(firestone())
                .pathTo("MAP", "ENGINEER", edge -> true).orElseThrow().stream().map(ScreenGraph.Edge::to).toList());
    }

    /**
     * A way back returns where the game came from: a page opened from Center goes back to Center, so no path enters it
     * from Center to leave by the way back to its parent (User Agreement, from Menu user center and Consent, went
     * round, 2026-11-03). Begun on the page, its way back is the parent's.
     */
    @Test
    void aWayBackFollowsOnlyAWayInFromWhereItLeads() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("ROOT", screen("Root", click("to_hub"), click("to_legal")));
        screens.put("HUB", screen(Setup.named("Hub").from(ref("ROOT", "to_hub")).takes(Duration.ofSeconds(5)),
                click("to_center")));
        screens.put("CENTER", screen(Setup.named("Center").from(ref("HUB", "to_center")), click("uc_legal")));
        screens.put("LEGAL", screen(Setup.named("Legal").from(ref("ROOT", "to_legal"))
                .alsoFrom(List.of(Way.of(ref("CENTER", "uc_legal"))))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of("HUB", "ROOT"), graph.pathTo("CENTER", "ROOT", edge -> true).orElseThrow().stream()
                .map(ScreenGraph.Edge::to).toList(), "not Legal, whose way back leads to Center again");
        assertEquals(List.of("ROOT"), graph.pathTo("LEGAL", "ROOT", edge -> true).orElseThrow().stream()
                .map(ScreenGraph.Edge::to).toList());
    }

    @Test
    void aLoopOfWaysInEndsEveryWalk() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").from(ref("B", "to_a")), click("to_b")));
        screens.put("B", screen(Setup.named("B").from(ref("A", "to_b")), click("to_a")));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(OptionalInt.empty(), graph.depth("A"));
        assertEquals(Optional.empty(), graph.nextToExplore(), "a loop starts nowhere: no screen to go to");
        assertEquals(ScreenGraph.Presence.LOCKED, graph.presence("A"), "no way in starts anywhere");
        assertTrue(graph.pathTo("A", "B", edge -> true).isPresent());

        screens.put("ROOT", screen("Root", click("to_a")));
        screens.put("A", screens.get("A").setup(s -> s.alsoFrom(List.of(Way.of(ref("ROOT", "to_a"))))));
        ScreenGraph reached = ScreenGraph.of(screens);
        assertEquals(ScreenGraph.Presence.ALWAYS, reached.presence("A"));
        assertEquals(ScreenGraph.Presence.ALWAYS, reached.presence("B"), "a loop met first does not lock the rest");
    }

    @Test
    void whatComesAndGoesOrIsLockedIsReadOffTheWaysIn() {
        Map<String, MapScreen> screens = firestone();
        screens.put("HOME", with(screens.get("HOME"), click("event").occasional(),
                click("guild").locked(picture("padlock"))));
        screens.put("CAMPAIGN", with(screens.get("CAMPAIGN"), click("guild")));
        screens.put("EVENT", screen(Setup.named("Event").from(ref("HOME", "event")), click("shop")));
        screens.put("SHOP", screen(Setup.named("Event shop").from(ref("EVENT", "shop"))));
        screens.put("GUILD", screen(Setup.named("Guild").from(ref("HOME", "guild"))));
        screens.put("OFFER", screen(Setup.named("Offer").back(click("close_x")).popup()));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(ScreenGraph.Presence.ALWAYS, graph.presence("MAP"));
        assertEquals(ScreenGraph.Presence.SOMETIMES, graph.presence("EVENT"));
        assertEquals(ScreenGraph.Presence.SOMETIMES, graph.presence("SHOP"), "behind a screen that comes and goes");
        assertEquals(ScreenGraph.Presence.LOCKED, graph.presence("GUILD"));
        assertEquals(ScreenGraph.Presence.ALWAYS, graph.presence("OFFER"));
        assertEquals(OptionalInt.empty(), graph.depth("OFFER"), "a popup is outside the tree");

        screens.put("GUILD", screens.get("GUILD").setup(s -> s.alsoFrom(List.of(Way.of(ref("CAMPAIGN", "guild"))))));
        assertEquals(ScreenGraph.Presence.ALWAYS, ScreenGraph.of(screens).presence("GUILD"), "the best way in");
    }

    /** A run exploring on its own asks only about inputs that say nothing of whether it may press them. */
    @Test
    void untaggedListsOnlyInputsWithNoVerdict() {
        Map<String, MapScreen> screens = firestone();
        screens.put("HOME", screen(marks("home"), Setup.named("Home"), click("campaign").free(),
                click("engineer"), click("gold").info(), click("chest").spends(ScreenTypes.fact("Progress::gems")),
                MapFixtures.list(Scroll.wheel(-5), marks("engineer")).free()));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of(new InputName("CAMPAIGN", "claim"), new InputName("CAMPAIGN", "map"),
                new InputName("MAP", "key_escape")), graph.untagged(),
                "free, spends, never, read only and a free list's member are judged; the rest are asked");
    }

    /** A list's traits are its members' defaults (the user's call, 2026-10-16). */
    @Test
    void aListThatComesAndGoesMakesEachMemberComeAndGo() {
        Map<String, MapScreen> screens = firestone();
        screens.put("HOME", with(screens.get("HOME"),
                MapFixtures.list(Scroll.wheel(-5), marks("campaign", "engineer")).occasional().info()));
        ScreenGraph graph = ScreenGraph.of(screens);

        Input campaign = graph.input("HOME", "campaign").orElseThrow();
        assertTrue(campaign.isOccasional());
        assertTrue(campaign.isInfo());
        assertEquals(ScreenGraph.Presence.SOMETIMES, graph.presence("CAMPAIGN"));
        assertFalse(graph.input("HOME", "gold").orElseThrow().isOccasional(), "a button off the list is its own");
        assertEquals(Optional.of(HeldList.of(graph.screens().get("HOME").areas().get("campaign_list"))),
                graph.screens().get("HOME").listOf(campaign));
    }

    /** A leaving list, a row of Home buttons deep down, makes each member leaving, as its other traits do. */
    @Test
    void aLeavingListMakesEachMemberLeaving() {
        Map<String, MapScreen> screens = firestone();
        screens.put("HOME", with(screens.get("HOME"),
                MapFixtures.list(Scroll.wheel(-5), marks("campaign", "engineer")).leaving()));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertTrue(graph.input("HOME", "campaign").orElseThrow().isLeaving());
        assertFalse(graph.input("HOME", "gold").orElseThrow().isLeaving(), "a button off the list is its own");
    }

    @Test
    void anInputThatComesAndGoesNeverSeenIsOwedWithoutHoldingItsScreen() {
        Map<String, MapScreen> screens = firestone();
        screens.put("MAP", with(screens.get("MAP"), click("loot").occasional()));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of(), graph.left("MAP"));
        assertEquals(List.of(
                "Home: untried gold",
                "Campaign: not all cut (cut what is left, then allCut)",
                "Map: not all cut (cut what is left, then allCut)",
                "Map: never seen to try loot (comes and goes)",
                "Engineer: marker",
                "Engineer: no input cut yet"), graph.owed(), "a picture screen with nothing left still owes its allCut");
    }

    @Test
    void aFinishedScreenIsAMenuWhenEveryInputItTriedOpenedOne() {
        Map<String, MapScreen> screens = firestone();
        screens.put("HOME", screen(screens.get("HOME").setup(), click("campaign"), click("engineer"),
                MapFixtures.list(Scroll.wheel(-5), marks("left_column")).tried(),
                click("guild").locked(picture("padlock"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(Optional.of(ScreenGraph.Shape.MENU), graph.shape("HOME"),
                "a list or a locked tile is no activity");
        assertEquals(Optional.of(ScreenGraph.Shape.ACTIVITY), graph.shape("CAMPAIGN"));
        assertEquals(Optional.empty(), graph.shape("ENGINEER"));
    }

    /** A way back that is a field of the screen is tried by being its way back, and is no activity of it. */
    @Test
    void aScreensWayBackIsAFieldOfItsOwn() {
        Map<String, MapScreen> screens = firestone();
        screens.put("MAP", screen(screens.get("MAP").setup().back(ref("MAP", "close")), click("close")));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertTrue(graph.isBack("MAP", "close"));
        assertTrue(graph.untried("MAP").isEmpty());
        assertEquals(Optional.empty(), graph.shape("MAP"), "nothing on it but its way back");
        ScreenGraph.Edge back = graph.edges().stream().filter(e -> e.back() && e.from().equals("MAP")).findFirst()
                .orElseThrow();
        assertEquals(PartKey.own("close"), back.input());
        assertEquals(click("close"), back.via());
        assertEquals(Optional.of(click("close")), graph.backOf("MAP").map(ScreenGraph.Edge::via));
        // 2026-11-27: Settings' Navigate up, its way back, went nowhere when clicked on the Screens panel.
        assertEquals(Optional.of(back.to()), graph.goesTo("MAP", "close"), "a click on it goes where it returns");
        assertEquals(Optional.empty(), graph.opens("MAP", "close"), "it opens no screen of its own");
    }

    /**
     * Back on Google services shows Account added (2026-12-07): a screen whose Escape, Android's Back, opens another
     * screen has no default way back to the one it opened from, so a walk there finds no way rather than going round.
     * A close button, or a way back of its own, still is one.
     */
    @Test
    void aScreenWhoseEscapeOpensAnotherHasNoDefaultWayBack() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("TERMS", screen(marks("terms"), Setup.named("Terms"), click("agree")));
        screens.put("SERVICES", screen(marks("services"), Setup.named("Services").from(ref("TERMS", "agree")),
                key(Key.ESCAPE)));
        String escape = MapFixtures.fieldOf(key(Key.ESCAPE));
        screens.put("ADDED", screen(marks("added"), Setup.named("Added").from(ref("SERVICES", escape))
                .back(ref("ADDED", "next")), click("next")));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertTrue(graph.edges().stream().noneMatch(e -> e.back() && e.from().equals("SERVICES")),
                graph.edges().toString());
        assertTrue(graph.edges().contains(new ScreenGraph.Edge("SERVICES", "ADDED", PartKey.own(escape), key(Key.ESCAPE), false)));
        assertTrue(graph.edges().stream().anyMatch(e -> e.back() && e.from().equals("ADDED") && e.to().equals("SERVICES")),
                "a way back of its own stays");

        ScreenGraph closing = graph.withClose(click(ScreenGraph.CLOSE));
        assertTrue(closing.edges().contains(new ScreenGraph.Edge("SERVICES", "TERMS", null, null, true)),
                "with a close button, the default way back is that button, not Back");
    }

    /** Escape into a popup over the page, or open only at times, says nothing of where Back leads: the way back stays. */
    @Test
    void anEscapeIntoAPopupOrOpenAtTimesKeepsTheDefaultWayBack() {
        String escape = MapFixtures.fieldOf(key(Key.ESCAPE));
        Map<String, MapScreen> popup = new LinkedHashMap<>();
        popup.put("TERMS", screen(marks("terms"), Setup.named("Terms"), click("agree")));
        popup.put("SERVICES", screen(marks("services"), Setup.named("Services").from(ref("TERMS", "agree")),
                key(Key.ESCAPE)));
        popup.put("QUIT", screen(marks("quit"), Setup.named("Quit?").popup().from(ref("SERVICES", escape))));
        assertTrue(ScreenGraph.of(popup).edges().contains(new ScreenGraph.Edge("SERVICES", "TERMS", null, null, true)),
                "Escape opening a popup");

        Map<String, MapScreen> atTimes = new LinkedHashMap<>();
        atTimes.put("TERMS", screen(marks("terms"), Setup.named("Terms"), click("agree")));
        atTimes.put("SERVICES", screen(marks("services"), Setup.named("Services").from(ref("TERMS", "agree")),
                key(Key.ESCAPE)));
        atTimes.put("ADDED", screen(marks("added"), Setup.named("Added")
                .fromWay(Way.of(ref("SERVICES", escape)).when(() -> true))));
        assertTrue(ScreenGraph.of(atTimes).edges().contains(new ScreenGraph.Edge("SERVICES", "TERMS", null, null, true)),
                "Escape opening a page only at times");
    }

    @Test
    void aReferenceNamesItsConstantOrItsFieldAndTheEdgesRunBothWays() {
        ScreenGraph graph = ScreenGraph.of(firestone());

        assertEquals(Optional.of("CAMPAIGN"), graph.constantOf(BotConstants.screen("CAMPAIGN")));
        assertEquals(Optional.empty(), graph.constantOf(BotConstants.screen("GONE")));
        assertEquals(Optional.of(new BotConstants.InputName("HOME", "gold")), graph.nameOf(ref("HOME", "gold")));
        assertEquals(Optional.empty(), graph.nameOf(ref("HOME", "nowhere")), "a field the screen lost names none");
        assertEquals("Map", graph.shown("MAP"));
        assertTrue(graph.edges().contains(new ScreenGraph.Edge("MAP", "CAMPAIGN", null, null, true)));
        assertTrue(graph.edges().contains(new ScreenGraph.Edge("HOME", "CAMPAIGN", PartKey.own("campaign"), click("campaign"),
                false)));
    }

    /** What a bot's {@code Screens} holds, read by {@link ScreenMaps#read}. */
    static final class Screens {
        static final class Home extends Screen {
            public final Button campaign = click("campaign");

            @Override
            public Setup setup() {
                return Setup.named("Home");
            }
        }

        static final Home HOME = new Home();

        static final class Campaign extends Screen {
            public final Button claim = click("claim");

            @Override
            public Setup setup() {
                return Setup.named("Campaign").from(HOME.campaign).back(CAMPAIGN.claim);
            }
        }

        static final Campaign CAMPAIGN = new Campaign();
        static Screen notFinal = new Home();
    }

    @Test
    void theMapIsTheHoldersScreenConstantsInDeclaredOrderEachInputByItsField() {
        ScreenGraph graph = ScreenMaps.read(Screens.class);

        assertEquals(List.of("HOME", "CAMPAIGN"), List.copyOf(graph.screens().keySet()));
        assertEquals(Optional.of("HOME"), graph.parent("CAMPAIGN"), "the very field named is the screen's");
        assertTrue(graph.isBack("CAMPAIGN", "claim"), "a setup names its own fields through its constant");
        assertEquals(Optional.of("CAMPAIGN"), graph.constantOf(Screens.CAMPAIGN));
        assertEquals(Optional.empty(), graph.constantOf(Screens.notFinal), "an equal screen is not the constant");
        assertSame(Screens.HOME, graph.instance("HOME").orElseThrow());
        assertEquals(Optional.of(new BotConstants.InputName("HOME", "campaign")), graph.nameOf(Screens.HOME.campaign));
        assertEquals(Optional.empty(), ScreenMaps.beside(String.class));
    }

    /** A field name for an input: its words in lowerCamelCase, numbered when taken. */
    @Test
    void aNewFieldIsNamedFromWhatItActsOn() {
        MapScreen home = screen("Home");
        assertEquals("beerBuyTavern", home.fieldFor("beer_buy_tavern"));
        assertEquals("keyQ", home.fieldFor("key Q"));
        assertEquals("n10x", home.fieldFor("10x"));
        assertEquals("newInput", home.fieldFor("new"), "no keyword");
        assertEquals("input", home.fieldFor("—"));
        assertEquals("slotWeapon", home.fieldFor("slotWeapon"), "a field name given keeps its words");
        assertEquals("boltrayGames", home.fieldFor("BOLTRAY GAMES"));
        MapScreen taken = new MapScreen(Setup.named("Home"), Map.of("beerBuy", click("beer_buy")));
        assertEquals("beerBuy2", taken.fieldFor("beer buy"));
    }

    @Test
    void theScreensAWayIntoAScreenIsOnAreItsFromAndAlsoFrom() {
        Map<String, MapScreen> screens = firestone();
        screens.put("HOME", with(screens.get("HOME"), click("map")));
        screens.put("MAP", screens.get("MAP").setup(s -> s.alsoFrom(List.of(Way.of(ref("HOME", "map"))))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of("CAMPAIGN", "HOME"), List.copyOf(graph.opensFrom("MAP")));
        assertEquals(List.of(), List.copyOf(graph.opensFrom("HOME")));
    }

    /**
     * An overlay an input opens is a place of the map: a parent, a depth, paths to it, and it closes to what it
     * covers.
     */
    @Test
    void anOverlayAnInputOpensIsAPlaceOfTheMap() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("Home"), click("item"), click("cart"), click("event").occasional()));
        screens.put("CART", screen(Setup.named("Cart").from(ref("HOME", "cart"))));
        screens.put("ITEM_INFO", screen(Setup.named("Item info").overlay().from(ref("HOME", "item"))
                .back(click("close_x")), click("smith")));
        screens.put("SMITH", screen(Setup.named("Smith").from(ref("ITEM_INFO", "smith"))));
        screens.put("OFFER", screen(Setup.named("Offer").overlay().back(click("close_x"))));
        screens.put("STORY", screen(Setup.named("Story").overlay()
                .fromWay(Way.onItsOwn(BotConstants.screen("OFFER"))).back(click("skip"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals(List.of("OFFER", "STORY"), screens.keySet().stream().filter(graph::onlyByItself).toList());
        assertEquals(Optional.of("HOME"), graph.parent("ITEM_INFO"));
        assertEquals(OptionalInt.of(1), graph.depth("ITEM_INFO"));
        assertEquals(OptionalInt.of(2), graph.depth("SMITH"));
        assertEquals(OptionalInt.empty(), graph.depth("OFFER"));
        assertEquals(List.of("ITEM_INFO", "SMITH"), names(graph.pathTo("HOME", "SMITH", null, edge -> true)));
        assertEquals(List.of("HOME"), names(graph.pathTo("ITEM_INFO", "HOME", null, edge -> true)));
        assertEquals(1, graph.pathTo("ITEM_INFO", "CART", "CART", edge -> true).orElseThrow().size(),
                "opened over Cart, it closes to Cart");
        assertEquals(2, graph.pathTo("ITEM_INFO", "CART", null, edge -> true).orElseThrow().size(), "by Home else");
        assertEquals(2, graph.pathTo("ITEM_INFO", "HOME", "CART", edge -> true).orElseThrow().size());
        assertEquals(Optional.empty(), graph.pathTo("HOME", "OFFER", null, edge -> true));
    }

    private static List<String> names(Optional<List<ScreenGraph.Edge>> path) {
        return path.orElseThrow().stream().map(ScreenGraph.Edge::to).toList();
    }

    /** A popup shows over any screen: its inputs are tried while it shows, and Discovery never walks to it. */
    @Test
    void aPopupIsNoScreenToExploreNext() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(upMap(click("mail").tried()).screens());
        screens.put("OFFER", screen(marks("offer"), Setup.named("Offer").popup(), click("buy")));
        assertEquals(Optional.empty(), ScreenGraph.of(screens).nextToExplore());
    }

    /** A screen that says why it has no marker owes it no more, and holds no other screen back. */
    @Test
    void aMarkerTheScreenSaysWhyItLacksIsOwedNoMore() {
        assertTrue(ScreenGraph.markerWithReason("marker — every icon here animates"));
        assertTrue(ScreenGraph.markerWithReason("Marker - it scrolls"));
        assertFalse(ScreenGraph.markerWithReason("marker"));
        assertFalse(ScreenGraph.markerWithReason("marker-less icons"));
        assertFalse(ScreenGraph.markerWithReason("weekly tab picture"));

        Map<String, MapScreen> screens = firestone();
        assertTrue(ScreenGraph.of(screens).owed().contains("Engineer: marker"));
        screens.put("ENGINEER", screens.get("ENGINEER").setup(s -> s.owes(List.of("marker — every icon animates",
                "its timer"))));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertTrue(graph.owed().contains("Engineer: its timer"), graph.owed().toString());
        assertTrue(graph.owed().stream().noneMatch(line -> line.startsWith("Engineer: marker")), graph.owed().toString());
    }

    /** A screen finished sends the game to the next screen to explore, wherever it is; none when all is done. */
    @Test
    void aFinishedScreenGoesToTheNextScreenToExplore() {
        assertEquals(Optional.of("HOME"), upMap(click("mail")).nextToExplore(), "Home's mail");
        assertEquals(Optional.empty(), upMap(click("mail").tried()).nextToExplore(), "all finished");

        Map<String, MapScreen> screens = new LinkedHashMap<>(upMap(click("mail").tried()).screens());
        screens.put("MAP", with(screens.get("MAP"), click("zoom")));
        assertEquals(Optional.of("MAP"), ScreenGraph.of(screens).nextToExplore(), "Map's zoom, two steps down");
    }

    /** Home ▸ Campaign ▸ Map, each tried out but Home's {@code mail}. */
    private static ScreenGraph upMap(Input mail) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home"), Setup.named("Home"), click("campaign"), mail));
        screens.put("CAMPAIGN", screen(marks("campaign_title"), Setup.named("Campaign")
                .from(ref("HOME", "campaign")), click("map"), click("claim").tried()));
        screens.put("MAP", screen(marks("map_title"), Setup.named("Map").from(ref("CAMPAIGN", "map")),
                click("x").tried()));
        return ScreenGraph.of(allCut(screens));
    }

    /** {@code screens}, each marked all cut: its inputs here are all it shows. */
    private static Map<String, MapScreen> allCut(Map<String, MapScreen> screens) {
        Map<String, MapScreen> cut = new LinkedHashMap<>();
        screens.forEach((c, s) -> cut.put(c, s.setup(Setup::allCut)));
        return cut;
    }

    /**
     * The game opens on Loading, which Home follows on its own; Home's fight opens Entering battle, a transition that
     * Battle follows on its own in 30 s at most.
     */
    static Map<String, MapScreen> loading() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("LOADING", screen(marks("loading"), Setup.named("Loading").start()));
        screens.put("HOME", screen(marks("home"), Setup.named("Home").after(BotConstants.screen("LOADING")),
                click("fight")));
        screens.put("ENTERING", screen(marks("entering"), Setup.named("Entering battle")
                .from(ref("HOME", "fight")).loads(Duration.ofSeconds(30))));
        screens.put("BATTLE", screen(marks("battle"), Setup.named("Battle")
                .after(BotConstants.screen("ENTERING"))));
        return screens;
    }

    /**
     * Home, which reads its gold, and its fight: Battle, loading up to 30 s, that ends on its own on Victory or
     * Defeat; an Offer popup may show over any of them.
     */
    static Map<String, MapScreen> fight() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home"), Setup.named("Home"), click("fight"))
                .withReadout("gold", Readout.digits(MapFixtures.area(10, 10, 80, 20), new DigitSet("digits/gold"))));
        screens.put("BATTLE", screen(marks("battle"), Setup.named("Battle").from(ref("HOME", "fight"))
                .loads(Duration.ofSeconds(30))));
        screens.put("VICTORY", screen(marks("victory"), Setup.named("Victory")
                .after(BotConstants.screen("BATTLE"))));
        screens.put("DEFEAT", screen(marks("defeat"), Setup.named("Defeat")
                .after(BotConstants.screen("BATTLE"))));
        screens.put("OFFER", screen(marks("offer"), Setup.named("Offer").back(click("close_x")).popup()));
        return screens;
    }

    @Test
    void twoScreensAfterOneAreBothItsResults() {
        ScreenGraph graph = ScreenGraph.of(fight());
        assertEquals(List.of("VICTORY", "DEFEAT"), graph.results("BATTLE"));
        assertEquals(List.of(), graph.results("HOME"), "Battle is pressed into, not followed on its own");
        assertEquals(List.of(), graph.results("VICTORY"));
        assertEquals(30_000, graph.loadMs("BATTLE"));
        assertEquals(Optional.of(new BotConstants.InputName("HOME", "gold")),
                graph.nameOf(graph.screens().get("HOME").readouts().get("gold")));
        assertEquals(Optional.empty(), graph.nameOf(Readout.text(MapFixtures.area(0, 0, 1, 1))), "a readout of no screen");
        assertEquals(Optional.empty(), graph.screens().get("HOME").subjectField());
        MapScreen hero = graph.screens().get("HOME").withReadout("name", Readout.text(MapFixtures.area(0, 0, 9, 9)).subject());
        assertEquals(Optional.of("name"), hero.subjectField());
        assertEquals("gold2", hero.fieldFor("gold"), "a readout's name is taken");
    }

    @Test
    void theStartScreenIsTheRootAndTheScreenAfterItFollowsOnItsOwn() {
        ScreenGraph graph = ScreenGraph.of(loading());
        assertEquals(Optional.of("LOADING"), graph.root(), "the start screen, though Home is declared without a way");
        assertEquals(Optional.of("LOADING"), graph.parent("HOME"));
        assertEquals(OptionalInt.of(1), graph.depth("HOME"));
        assertTrue(graph.followsOnItsOwn("HOME"));
        assertEquals(List.of("HOME"), graph.followers("LOADING"));
        assertEquals(List.of("BATTLE"), graph.followers("ENTERING"));
        assertEquals(ScreenGraph.Presence.ALWAYS, graph.presence("BATTLE"));
        assertFalse(graph.noneCut("LOADING"), "a start screen has nothing to cut but its marker");
        assertTrue(graph.done("LOADING"), "a start screen need not say it is all cut");
    }

    @Test
    void aBandTheNextScreenFollowsIsDoneOnceSaidAllCut() {
        Map<String, MapScreen> screens = loading();
        assertTrue(ScreenGraph.of(screens).noneCut("ENTERING"), "not said all cut: something may be left to cut");
        screens.put("ENTERING", screens.get("ENTERING").setup(Setup::allCut));
        ScreenGraph graph = ScreenGraph.of(screens);
        assertFalse(graph.noneCut("ENTERING"), "Battle follows it on its own: it shows no input");
        assertTrue(graph.done("ENTERING"));
        assertTrue(graph.owed().stream().noneMatch(o -> o.startsWith("Entering battle: no input")));
    }

    @Test
    void aWayOnItsOwnIsAnEdgeWithNoInputAndNoWayBack() {
        ScreenGraph graph = ScreenGraph.of(loading());
        ScreenGraph.Edge own = new ScreenGraph.Edge("LOADING", "HOME", null, null, false);
        assertTrue(own.onItsOwn());
        assertEquals("on its own", own.label());
        assertTrue(graph.edges().contains(own));
        assertTrue(graph.edges().stream().noneMatch(e -> e.back() && (e.to().equals("LOADING")
                || e.to().equals("ENTERING"))), "the game never shows a loading screen again by going back");
        assertEquals(List.of("HOME", "ENTERING", "BATTLE"), graph.pathTo("LOADING", "BATTLE", e -> true)
                .orElseThrow().stream().map(ScreenGraph.Edge::to).toList());
        assertEquals(30_000, graph.loadMs("ENTERING"));
        assertEquals(60_000, graph.loadMs("LOADING"), "the default");
    }

    /** Past a transition the way back skips it, and home is where loading ends, never the start screen. */
    @Test
    void aScreenAfterATransitionGoesBackAboveItAndHomeIsWhereLoadingEnds() {
        ScreenGraph graph = ScreenGraph.of(loading());
        assertTrue(graph.edges().contains(new ScreenGraph.Edge("BATTLE", "HOME", null, null, true)),
                "Battle goes back to Home, which opened Entering battle");
        assertEquals(Optional.of("HOME"), graph.home());
        Map<String, MapScreen> splash = loading();
        splash.put("SPLASH", screen(marks("splash"), Setup.named("Splash")
                .after(BotConstants.screen("LOADING"))));
        splash.put("HOME", screen(marks("home"), Setup.named("Home").after(BotConstants.screen("SPLASH")),
                click("fight")));
        assertEquals(Optional.of("HOME"), ScreenGraph.of(splash).home(), "through Splash");
        assertEquals(Optional.of("HOME"), ScreenGraph.of(firestone()).home(), "no start screen: the root");
    }
}
