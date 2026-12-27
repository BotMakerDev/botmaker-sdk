// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.assist.MapAudit.Audit;
import com.botmaker.sdk.plugin.assist.MapAudit.Spot;
import com.botmaker.sdk.plugin.assist.MapAudit.Where;
import com.botmaker.sdk.plugin.pictures.MapRules;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static com.botmaker.sdk.internal.screens.MapFixtures.with;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** read_map's text: the tree as the window draws it, then what the map cannot do. */
class MapReportTest {

    /** A group is listed once with its parts and screens; each screen that has it says so, and its selected tab. */
    @Test
    void aGroupIsListedOnceAndEachScreenSaysItHasIt() {
        String text = MapReport.text(bar(), Map.of(), id -> true, null);

        assertTrue(text.contains("\n  has Nav bar [NAV_BAR], selected home\n"), text);
        assertTrue(text.contains("\n      has Nav bar [NAV_BAR]\n"), "World selects no tab: " + text);
        assertTrue(text.contains("\nGroups (what many screens show alike):\nNav bar [NAV_BAR] on Home, World,"
                + " Character\n  - home"), text);
        assertTrue(text.contains("\n  - character: "), text);
        assertFalse(text.contains("- NAV_BAR."), "a group's part is no screen's own line: " + text);
    }

    /** One screen's report lists the groups it has, whose parts its own lines leave out. */
    @Test
    void oneScreensReportListsItsGroups() {
        String text = MapReport.text(bar(), Map.of(), id -> true, "WORLD");

        assertTrue(text.contains("\nNav bar [NAV_BAR] on Home, World, Character\n  - home"), text);
    }

    /** A nav bar on three screens, Home and Character each with its tab selected, and a popup off Home. */
    private static MapRules bar() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").has(List.of(Groups.NAV_BAR)).selected(Groups.NAV_BAR.home)");
        screens.put("HOME.world", "Button.of(Pictures.WORLD)");
        screens.put("HOME.gift", "Button.of(Pictures.GIFT)");
        screens.put("WORLD", "Setup.named(\"World\").from(Screens.HOME.world).has(List.of(Groups.NAV_BAR))");
        screens.put("WORLD.title", "Mark.of(Pictures.WORLD_TITLE)");
        screens.put("CHARACTER", "Setup.named(\"Character\").from(Groups.NAV_BAR.character)"
                + ".has(List.of(Groups.NAV_BAR)).selected(Groups.NAV_BAR.character)");
        screens.put("GIFT", "Setup.named(\"Gift\").from(Screens.HOME.gift).popup().back(Screens.GIFT.ok)");
        screens.put("GIFT.ok", "Button.of(Pictures.OK).marking()");
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("NAV_BAR", "GroupSetup.named(\"Nav bar\")");
        groups.put("NAV_BAR.home", "Button.of(Pictures.NAV_HOME)"
                + ".looks(List.of(Look.of(Pictures.NAV_HOME_SELECTED, State.SELECTED))).marking()");
        groups.put("NAV_BAR.character", "Button.of(Pictures.NAV_CHARACTER)"
                + ".looks(List.of(Look.of(Pictures.NAV_CHARACTER_SELECTED, State.SELECTED))).marking()");
        groups.put("NAV_BAR.shop", "Button.of(Pictures.NAV_SHOP).marking()");
        return MapRules.of(MapSeeds.shape(screens, groups), false);
    }

    /**
     * An app's screen told by its tree: its element marker is said, and its element button's shot, kept beside
     * Elements, is no picture missing from Pictures (Sword x Staff's consent page, 2026-11-01).
     */
    @Test
    void anAppsElementsAreItsMarkerAndNoMissingPicture() {
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("CONSENT", "Setup.named(\"Consent\").start()");
        seeds.put("CONSENT.confirm", "Button.of(Element.byText(Words.of(\"Confirm\")).shot(\"elements/confirm.png\"))"
                + ".free()");
        seeds.put("CONSENT.userAgreement", "Mark.of(Element.byLabel(Words.of(\"User Agreement\")))");
        String text = MapReport.text(rules(seeds), Map.of(), id -> false, "CONSENT");
        assertTrue(text.contains("marker element \"User Agreement\""), text);
        assertTrue(text.contains(" · free"), "a verdict given is said on its row: " + text);
        assertEquals(List.of(), MapReport.problems(rules(seeds), id -> false, id -> false, "CONSENT"));
    }

    /** {@link #screens()} as the bot writes it, each screen told by a mark of its own. */
    private static Map<String, String> seeds() {
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("HOME", "Setup.named(\"Home\")");
        seeds.put("HOME.home", "Mark.of(Pictures.HOME)");
        seeds.put("HOME.tavern", "Button.of(Pictures.TAVERN)");
        seeds.put("HOME.event", "Button.of(Pictures.EVENT).occasional()");
        seeds.put("TAVERN", "Setup.named(\"Tavern\").from(Screens.HOME.tavern).back(Screens.TAVERN.close)");
        seeds.put("TAVERN.title", "Mark.of(Pictures.TAVERN_TITLE)");
        seeds.put("TAVERN.market", "Button.of(Pictures.MARKET)");
        seeds.put("TAVERN.play", "Button.of(Pictures.PLAY).tried()");
        seeds.put("TAVERN.close", "Button.of(Pictures.CLOSE)");
        seeds.put("MARKET", "Setup.named(\"Market\").from(Screens.TAVERN.market)");
        seeds.put("MARKET.title", "Mark.of(Pictures.MARKET_TITLE)");
        seeds.put("MARKET.gems", "Button.of(Pictures.GEMS).never(\"spends gems\")");
        seeds.put("REWARD", "Setup.named(\"Reward\").back(Button.of(Pictures.CLAIM_INLINE)).popup()");
        seeds.put("REWARD.reward", "Mark.of(Pictures.REWARD)");
        return seeds;
    }

    private static MapRules rules(Map<String, String> seeds) {
        return MapRules.of(MapSeeds.shape(seeds, Map.of()), false);
    }

    private static Map<String, MapScreen> screens() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home"), Setup.named("Home"), click("tavern"),
                click("event").occasional()));
        screens.put("TAVERN", screen(marks("tavern_title"), Setup.named("Tavern").from(ref("HOME", "tavern"))
                        .back(ref("TAVERN", "close")),
                click("market"), click("play").tried(), click("close")));
        screens.put("MARKET", screen(marks("market_title"), Setup.named("Market").from(ref("TAVERN", "market")),
                click("gems").never("spends gems")));
        screens.put("REWARD", screen(marks("reward"), Setup.named("Reward").back(click("claim_inline"))
                .popup()));
        return screens;
    }

    /** {@link #seeds()}'s map, the map shots are matched against. */
    private static ScreenGraph map() {
        return ScreenGraph.of(screens());
    }

    private static final Set<String> NAMED = Set.of("home", "tavern", "event", "tavern_title", "close", "market",
            "play", "market_title", "gems", "reward");

    @Test
    void theTreeIsIndentedUnderTheScreenThatOpensEach() {
        String text = MapReport.text(rules(seeds()), Map.of(), "TAVERN"::equals, null);
        assertTrue(text.startsWith("The map: 4 screens, 1 overlay.\nNext to explore: Home, the shallowest screen not "
                + "done.\nHome [HOME] "), text);
        assertTrue(text.contains("\n    Tavern [TAVERN] not all cut\n"
                + "      marker tavern_title · back close · shot yes\n"
                + "      in from Home by tavern\n"
                + "      - market [linked]: → Market\n"
                + "      - play [stays]: tried\n"
                + "      - close [linked]: way back\n"), text);
        assertTrue(text.contains("\n        Market [MARKET] "), text);
        assertTrue(text.contains("\nOverlays that open by themselves:\nReward [REWARD] "), text);
    }

    @Test
    void readMapNamesEachInputsStatus() {
        Map<String, String> seeds = seeds();
        seeds.put("MARKET.buy", "Button.of(Pictures.BUY).failed(\"no reply\")");
        seeds.put("MARKET.sort", "Button.of(Pictures.SORT)");
        String text = MapReport.text(rules(seeds), Map.of(), id -> true, "MARKET");
        assertTrue(text.contains("- gems [not_pressed]: "), text);
        assertTrue(text.contains("- buy [failed]: "), text);
        assertTrue(text.contains("- sort [untried]: "), text);
        String tavern = MapReport.text(rules(seeds()), Map.of(), id -> true, "TAVERN");
        assertTrue(tavern.contains("- market [linked]: → Market\n") && tavern.contains("- play [stays]: tried\n")
                && tavern.contains("- close [linked]: way back\n"), tavern);
    }

    @Test
    void theNextScreenIsTheRunsWhileARunIsLive() {
        // Home's tavern and Market's sort: Home is the shallowest not done, Market where a run stands.
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("HOME", "Setup.named(\"Home\")");
        seeds.put("HOME.tavern", "Button.of(Pictures.TAVERN)");
        seeds.put("HOME.event", "Button.of(Pictures.EVENT).occasional()");
        seeds.put("TAVERN", "Setup.named(\"Tavern\").from(Screens.HOME.tavern).back(Screens.TAVERN.close)");
        seeds.put("TAVERN.market", "Button.of(Pictures.MARKET)");
        seeds.put("TAVERN.play", "Button.of(Pictures.PLAY).tried()");
        seeds.put("TAVERN.close", "Button.of(Pictures.CLOSE)");
        seeds.put("MARKET", "Setup.named(\"Market\").from(Screens.TAVERN.market)");
        seeds.put("MARKET.gems", "Button.of(Pictures.GEMS).never(\"spends gems\")");
        seeds.put("MARKET.sort", "Button.of(Pictures.SORT).free()");
        seeds.put("REWARD", "Setup.named(\"Reward\").back(Button.of(Pictures.CLAIM_INLINE)).popup()");
        MapRules rules = MapRules.of(MapSeeds.shape(seeds, Map.of()), false);
        assertEquals("Next to explore: Home, the shallowest screen not done.", MapReport.next(rules, Optional.empty()));
        String market = MapReport.next(rules, Optional.of("MARKET"));
        assertEquals("Next to explore: Market, where the run is: it finishes a screen before it leaves it.", market);
        String text = MapReport.text(rules, Map.of(), id -> true, List.of(), null, market);
        assertTrue(text.startsWith("The map: 4 screens, 1 overlay.\nNext to explore: Market, where the run is"), text);
        assertEquals("Next to explore: Market, the nearest screen not done from Tavern, where the run is.",
                MapReport.next(rules, Optional.of("TAVERN")),
                "Tavern, only not all cut, holds nothing a run presses: it is not the run's next");
        assertEquals(MapReport.next(rules, Optional.empty()), MapReport.next(rules, Optional.of("GONE")),
                "a screen the map lost is no place to start from");
    }

    @Test
    void whatTheMapCannotDoIsSaid() {
        List<String> problems = MapReport.problems(MapRules.of(MapSeeds.shape(seeds(), Map.of()), true),
                NAMED::contains, id -> !id.equals("market_title"), null);
        assertEquals(List.of(
                "Home: tavern, event have no verdict, so a run exploring alone will not press them: set_verdict "
                        + "free, spends:<fact> or never:<why>.",
                "Home: event comes and goes and was never seen, and no method says when it is there "
                        + "(a crop_pictures box's when).",
                "Tavern: market, play, close have no verdict, so a run exploring alone will not press them: "
                        + "set_verdict free, spends:<fact> or never:<why>.",
                "Market: the picture market_title has no file.",
                "Reward: the picture claim_inline is written inline in Screens.java, not as one of the bot's Pictures."),
                problems);
    }

    @Test
    void anOverlayWithNoWayOutIsSaid() {
        // Logging in: a loading popup with no input, where a walk stopped and read_map said nothing (2026-11-09).
        Map<String, String> seeds = seeds();
        seeds.put("LOADING", "Setup.named(\"Logging in\").popup()");
        seeds.put("LOADING.spinner", "Mark.of(Pictures.REWARD)");
        List<String> problems = MapReport.problems(rules(seeds), id -> true, id -> true, "LOADING");
        assertEquals(List.of("Logging in: an overlay with no way out mapped, so a walk that meets it stops unless the "
                + "usual close button shows: map its close button, or set_kind screen when it goes by itself."),
                problems);
    }

    @Test
    void anOverlayAButtonOpensIsWrittenOnceUnderItsOpener() {
        Map<String, String> seeds = seeds();
        seeds.put("INFO", "Setup.named(\"Item info\").overlay().from(Screens.MARKET.gems)");
        String text = MapReport.text(rules(seeds), Map.of(), id -> true, null);
        assertTrue(text.startsWith("The map: 5 screens, 2 overlays."), text);
        assertEquals(text.indexOf("Item info [INFO]"), text.lastIndexOf("Item info [INFO]"), text);
        assertTrue(text.indexOf("Item info [INFO]") < text.indexOf("Overlays that open by themselves:"), text);
    }

    @Test
    void anOverlayWithABackToIsSaid() {
        Map<String, String> seeds = seeds();
        seeds.put("INFO", "Setup.named(\"Item info\").overlay().from(Screens.MARKET.gems).back(Screens.INFO.close)"
                + ".backTo(Screens.HOME)");
        seeds.put("INFO.close", "Button.of(Pictures.CLOSE).free()");
        assertEquals(List.of("Item info: an overlay with a backTo: closed, it shows what it covered, so the backTo "
                + "says nothing. Clear it: edit_map back_to with no to."),
                MapReport.problems(rules(seeds), id -> true, id -> true, "INFO"));
    }

    @Test
    void aPageWhoseShotShowsItsOpenerMayBeAWindow() {
        ScreenGraph graph = map();
        assertEquals(List.of(), MapReport.windows(graph, Map.of()));
        assertEquals(List.of("Tavern: its shot still shows Home's markers, so it looks like a window over Home: make "
                        + "it one? edit_map set_kind overlay.",
                "Only windows with their page in view behind them are found so: one that blurs or covers it is not "
                        + "listed."), MapReport.windows(graph, Map.of("TAVERN", "HOME")));
    }

    @Test
    void aWayInThroughABackIsSaid() {
        // Camp is opened by the Back group's close, its way back.
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").has(List.of(Groups.BACK))");
        screens.put("HOME.home", "Mark.of(Pictures.HOME)");
        screens.put("CAMP", "Setup.named(\"Camp\").from(Groups.BACK.close)");
        screens.put("CAMP.camp", "Mark.of(Pictures.CAMP)");
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("BACK", "GroupSetup.named(\"Back\").back(Groups.BACK.close)");
        groups.put("BACK.close", "Button.of(Pictures.BACK)");
        MapRules rules = MapRules.of(MapSeeds.shape(screens, groups), false);
        assertEquals(List.of("Camp: its way in BACK.close is a way back, which opens nothing: say back_to Camp on the "
                + "screen it closes."), MapReport.problems(rules, id -> true, id -> true, "CAMP").stream()
                .filter(p -> p.contains("way back")).toList());
    }

    @Test
    void looksAndTheMethodsSayingWhenAreRead() {
        Map<String, String> seeds = seeds();
        seeds.put("HOME.tavern", "Button.of(Pictures.TAVERN)"
                + ".looks(List.of(Look.of(Pictures.TAVERN_BADGE, State.SELECTED)))");
        seeds.put("HOME.event", "Button.of(Pictures.EVENT).occasional().when(Bot::eventOn)");
        seeds.put("TAVERN", "Setup.named(\"Tavern\").from(Screens.HOME.tavern).fromWhen(Bot::tavernOpen)"
                + ".back(Screens.TAVERN.close).variants(List.of(ScreenVariant.named(\"Halloween\")"
                + ".markers(List.of(Pictures.PUMPKIN)).inputs(List.of(Screens.TAVERN.candy))))");
        seeds.put("TAVERN.candy", "Button.of(Pictures.CANDY)");

        String text = MapReport.text(rules(seeds), Map.of(), id -> true, null);
        assertTrue(text.contains("- event [untried]: not seen yet (comes and goes) while Bot::eventOn\n"), text);
        assertTrue(text.contains("- tavern [linked]: → Tavern (while Bot::tavernOpen); looks normal tavern → "
                + "Tavern (while Bot::tavernOpen), selected tavern_badge → Tavern (while Bot::tavernOpen)\n"), text);
        assertTrue(text.contains("in from Home by tavern (while Bot::tavernOpen)\n"), text);
        assertTrue(text.contains("look Halloween: marker pumpkin\n"), text);
        assertTrue(text.contains("- candy [untried]: untried [look Halloween]\n"), text);
        assertTrue(MapReport.problems(rules(seeds), id -> true, id -> true, null).stream()
                        .noneMatch(p -> p.contains("comes and goes")),
                "a method saying when it is there answers for what comes and goes");
    }

    /** A shaped readout is said as the JSON save_element takes, its elements by their clues. */
    @Test
    void aShapedReadoutIsSaidAsItsJson() {
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("SETTINGS", "Setup.named(\"Settings\").start()");
        seeds.put("SETTINGS.recentApps", "Mark.of(Element.byLabel(Words.of(\"Recent apps\")))");
        seeds.put("SETTINGS.recentAppRows", "Readout.element(Element.byId(\"title\")).fields(new ShapeField("
                + "Shapes.RecentApp::name, Readout.element(Element.byId(\"title\"))))");
        String text = MapReport.text(rules(seeds), Map.of(), id -> true, null);
        assertTrue(text.contains("  reads recentAppRows: rows {\"shape\":\"RecentApp\",\"each\":"), text);
        assertTrue(text.contains("\"fields\":{\"name\":"), text);
    }

    /** What a setup says of a run, each read off its own call's value: who it waits on, what ends it, what it owes. */
    @Test
    void aSetupsRunWordsAreReadOffItsCalls() {
        Map<String, String> seeds = seeds();
        seeds.put("MARKET", "Setup.named(\"Market\").from(Screens.TAVERN.market).needsYou(NeedsYou.ELSEWHERE)"
                + ".takes(Duration.ofSeconds(3)).refuses(Refusal.WRONG_PASSWORD).owes(List.of(\"its shot\"))"
                + ".forcedUpdate()");
        String text = MapReport.text(rules(seeds), Map.of(), id -> true, "MARKET");
        assertTrue(text.contains("; shows within 3.0 s of its way in\n"), text);
        assertTrue(text.contains("\n  needs you elsewhere: \"Answer the prompt the game sent you elsewhere, then the "
                + "run goes on.\"\n"), text);
        assertTrue(text.contains("\n  ends the run: Google refused the password: change it in BotMaker's Accounts "
                + "window.\n"), text);
        assertTrue(text.contains("\n  the game's forced update: ends the run"), text);
        assertTrue(text.contains("\n  owes: its shot\n"), text);
    }

    /**
     * A resend of a group's part names its field, a group back that names no part of the group is said unknown, and a
     * spends written whole in {@code verdict(…)} names its fact.
     */
    @Test
    void groupPartsAndWholeVerdictsAreNamedAsWritten() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").has(List.of(Groups.NAV_BAR)).needsYou(NeedsYou.ELSEWHERE)"
                + ".resends(Resend.of(Groups.NAV_BAR.shop, Duration.ofSeconds(30), 2))");
        screens.put("HOME.gems", "Button.of(Pictures.GEMS).verdict(new Verdict.Spends(Progress::gems))");
        screens.put("HOME.ok", "Button.of(Pictures.OK)");
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("NAV_BAR", "GroupSetup.named(\"Nav bar\").back(Screens.HOME.ok)");
        groups.put("NAV_BAR.shop", "Button.of(Pictures.NAV_SHOP).marking()");
        String text = MapReport.text(MapRules.of(MapSeeds.shape(screens, groups), false), Map.of(), id -> true, null);
        assertTrue(text.contains("\n  resends shop after 30 s unanswered, at most 2 times\n"), text);
        assertTrue(text.contains("Nav bar [NAV_BAR] on Home · back ?\n"), text);
        assertTrue(text.contains(" · spends:Progress::gems"), text);
    }

    @Test
    void theFirstScreensOtherWaysInAreSaidToo() {
        Map<String, String> seeds = seeds();
        seeds.put("TAVERN.homeButton", "Button.of(Pictures.HOME_BUTTON)");
        seeds.put("HOME", "Setup.named(\"Home\").alsoFrom(List.of(Way.of(Screens.TAVERN.homeButton)))");
        String text = MapReport.text(rules(seeds), Map.of(), id -> true, "HOME");
        assertTrue(text.contains("\n  also from Tavern by homeButton\n"), text);
    }

    @Test
    void whatAShotDoesNotShowIsSaid() {
        Rect close = new Rect(1800, 40, 40, 40);
        Audit tavern = new Audit(List.of(
                new Spot("tavern_title", true, false, true, Where.AT_PLACE, new Rect(900, 30, 80, 30), null),
                new Spot("market", false, false, true, Where.MISSING, null, new Rect(400, 500, 60, 60)),
                new Spot("play", false, false, false, Where.MISSING, null, null),
                new Spot("close", false, false, true, Where.ELSEWHERE, new Rect(1848, 40, 40, 40), close)));
        Audit market = new Audit(List.of(
                new Spot("market_title", true, false, true, Where.MISSING, null, null),
                new Spot("gems", false, false, true, Where.MISSING, null, null)));
        // Home's shot shows the button Home is told apart from Tavern by never showing.
        Audit home = new Audit(List.of(
                new Spot("home", true, false, true, Where.AT_PLACE, new Rect(10, 10, 40, 40), null),
                new Spot("upgrade", false, true, false, Where.AT_PLACE, new Rect(300, 300, 40, 40), null)));
        String text = MapReport.text(rules(seeds()), Map.of(), id -> true,
                MapReport.misfits(map(), Map.of("TAVERN", tavern, "MARKET", market, "HOME", home), null), null,
                "");
        assertTrue(text.contains("- Home: its shot shows upgrade, which Home never shows: take the shot again while "
                + "the game shows Home, or cut its markers again."), text);
        assertTrue(text.contains("- Tavern: market is not on its shot.\n"), text);
        assertTrue(text.contains("- Tavern: close sits (+48,0) from its place on its shot: placed again while the "
                + "game shows Tavern, it gets a copy of its own there.\n"), text);
        assertTrue(text.contains("- Tavern: its shot does not show play, which comes and goes or is another look "
                + "(a note).\n"), text);
        assertTrue(text.contains("- Market: its shot does not show its marker market_title: take the shot again "
                + "while the game shows Market, or cut its markers again."), text);
        assertFalse(text.contains("gems is not on"), "a shot of another moment says only that: " + text);
    }

    @Test
    void aTrapIsSaid() {
        Map<String, String> seeds = new LinkedHashMap<>();
        seeds.put("HOME", "Setup.named(\"Home\")");
        seeds.put("HOME.pit", "Button.of(Pictures.PIT)");
        seeds.put("PIT", "Setup.named(\"Pit\").from(Screens.HOME.pit)");
        assertEquals(List.of("Pit: no way leads back to Home from it, so a run that goes there is stuck: map its way "
                + "back."), MapReport.problems(rules(seeds), id -> true, id -> true, "PIT"));
    }

    @Test
    void aScreenNoWayReachesIsSaid() {
        Map<String, String> seeds = seeds();
        seeds.put("LOST", "Setup.named(\"Lost\")");
        seeds.put("LOST.gems", "Mark.of(Pictures.GEMS)");
        List<String> problems = MapReport.problems(rules(seeds), NAMED::contains, id -> true, "LOST");
        assertEquals(List.of("Lost: no way from Home reaches it, so a run cannot go there."), problems);
    }

    @Test
    void aTreesNodesAreListedByTheirLinesAndANodeNoOffsetPlacesIsSaid() {
        Map<String, String> seeds = seeds();
        seeds.put("RESEARCH", "Setup.named(\"Research\").from(Screens.HOME.tavern)");
        seeds.put("RESEARCH.research", "Mark.of(Pictures.RESEARCH)");
        seeds.put("RESEARCH.damage", "Button.of(Pictures.DAMAGE)");
        seeds.put("RESEARCH.health", "Button.of(Pictures.HEALTH)"
                + ".looks(List.of(Look.of(Pictures.HEALTH_MAX, State.DISABLED)))");
        seeds.put("RESEARCH.speed", "Button.of(Pictures.SPEED)");
        seeds.put("RESEARCH.damageTree", "Tree.of(List.of(Node.of(Pictures.DAMAGE), Node.of(Pictures.HEALTH)"
                + ".after(List.of(Pictures.DAMAGE)).beside(List.of(Beside.of(Pictures.DAMAGE, 1.2, -0.6))), "
                + "Node.of(Pictures.SPEED).after(List.of(Pictures.HEALTH)))).dragged()");

        String text = MapReport.text(MapRules.of(MapSeeds.shape(seeds, Map.of()), true), Map.of(), id -> true,
                "RESEARCH");
        assertTrue(text.contains("  damageTree nodes:\n"
                + "    damage\n"
                + "      health: from damage (1.2, -0.6); disabled health_max\n"
                + "        speed\n"), text);
        assertEquals(List.of("Research: damage, health, speed have no verdict, so a run exploring alone "
                + "will not press them: set_verdict free, spends:<fact> or never:<why>.",
                "Research: damageTree's speed has no offsets joining it to damage, so a run cannot "
                + "bring it into view: survey_area with axes BOTH places every button of it."),
                MapReport.problems(MapRules.of(MapSeeds.shape(seeds, Map.of()), true), id -> true, id -> true,
                        "RESEARCH"));
    }

    /**
     * An app is one whose map finds something by an element; a picture-only game on an emulator, whose tree is empty,
     * is never told to mark by elements (2026-11-27).
     */
    @Test
    void anAppIsAMapThatFindsSomethingByAnElement() {
        Map<String, String> game = new LinkedHashMap<>();
        game.put("HOME", "Setup.named(\"Home\")");
        game.put("HOME.home", "Mark.of(Pictures.HOME)");
        game.put("HOME.play", "Button.of(Pictures.PLAY)");
        Map<String, String> app = new LinkedHashMap<>(game);
        app.put("HOME.wifi", "Button.of(Element.byId(\"wifi\"))");
        Map<String, String> told = new LinkedHashMap<>(game);
        told.put("HOME.title", "Mark.of(Element.byId(\"title\"))");

        assertFalse(MapReport.usesTree(rules(game)));
        assertTrue(MapReport.usesTree(rules(app)));
        assertTrue(MapReport.usesTree(rules(told)), "a screen told by an element");
    }
}
