// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Field;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Role;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.tree.Effect;
import com.botmaker.sdk.internal.explore.tree.Locator;
import com.botmaker.sdk.internal.explore.tree.Overlay;
import com.botmaker.sdk.internal.explore.tree.TreeAnswer;
import com.botmaker.sdk.internal.screens.InputStatus;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.assist.TreeAnswers.Known;
import com.botmaker.sdk.plugin.assist.TreeAnswers.Planned;
import com.botmaker.sdk.plugin.pictures.MapRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a run settled off a tree, planned as the bot's screens, elements and texts, and the watch that resumes it. The
 * plan reads the map as the bot's Java writes it (seeds); its changes are applied to the screens that Java evaluates to.
 */
class TreeAnswersTest {

    private static final Locator BUY = new Locator(Role.BUTTON, "Buy now", null, null, null);
    private static final Locator DOCS = new Locator(Role.LINK, "Docs", null, null, null);
    private static final Locator HEADING = new Locator(Role.HEADING, "Pricing plans", null, null, null);
    private static final Locator TOGGLE = new Locator(Role.BUTTON, "Toggle", null, null, null);
    private static final Known NONE = java(Map.of());

    @Test
    void theFirstPageIsTheStartScreenWithItsInputs() {
        Planned planned = TreeAnswers.plan(NONE, List.of(
                new TreeAnswer.NewScreen("PricingPlans", "/pricing", List.of("/pricing"), List.of(HEADING), null),
                new TreeAnswer.NewInput("PricingPlans", "buyNow", BUY, "a buy"),
                new TreeAnswer.NewInput("PricingPlans", "docs", DOCS, null)), Map.of());

        assertEquals(1, planned.added().size());
        TreeAnswers.Added added = planned.added().getFirst();
        assertEquals("PRICING_PLANS", added.constant());
        Setup setup = added.screen().setup();
        assertTrue(setup.isStart(), "a map's first screen");
        assertEquals("/pricing", setup.route());
        assertEquals(List.of(HEADING.element()),
                added.screen().marks().values().stream().map(m -> m.element()).toList());
        Button buy = (Button) added.screen().input("buyNow").orElseThrow();
        assertEquals(Verdict.never("a buy"), buy.verdict());
        assertInstanceOf(Verdict.Free.class, added.screen().input("docs").orElseThrow().verdict());
        assertEquals(3, planned.elements().size(), planned.elements().toString());
        assertTrue(planned.words().containsAll(List.of(Words.of("Buy now"), Words.of("Docs"))));
        assertTrue(planned.changes().isEmpty());
        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
    }

    /** An input left to the crew is written with no verdict; the guard's refusal still is one. */
    @Test
    void anUnjudgedInputIsWrittenWithNoVerdict() {
        Planned planned = TreeAnswers.plan(NONE, List.of(
                new TreeAnswer.NewScreen("Home", null, List.of(), List.of(HEADING), null),
                new TreeAnswer.NewInput("Home", "toggle", TOGGLE, null, null, true),
                new TreeAnswer.NewInput("Home", "buyNow", BUY, "a buy", null, true)), Map.of());

        MapScreen home = planned.added().getFirst().screen();
        assertFalse(home.input("toggle").orElseThrow().verdict() instanceof Verdict.Free);
        assertEquals(Verdict.never("a buy"), home.input("buyNow").orElseThrow().verdict());
    }

    /** A pane swapped inside a screen is written as an overlay, reached by the press that swapped it. */
    @Test
    void aPanelIsWrittenAsAnOverlay() {
        Map<String, String> java = new LinkedHashMap<>();
        java.put("HOME", "Setup.named(\"Home\").start()");
        java.put("HOME.docs", "Button.of(Pictures.DOCS).free()");
        Planned planned = TreeAnswers.plan(java(java), List.of(
                new TreeAnswer.NewScreen("Wifi", null, List.of(), List.of(HEADING), null, false, "HOME"),
                new TreeAnswer.NewWay("HOME", "docs", "Wifi")), Map.of());

        Setup wifi = planned.added().getFirst().screen().setup();
        assertTrue(wifi.isOverlay(), wifi.toString());
        assertNotNull(wifi.from());
        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
    }

    @Test
    void aRowFoundByTheTextItHoldsKeepsThoseWords() {
        Locator row = new Locator(null, null, null, null, null, "Passwords & accounts");
        Planned planned = TreeAnswers.plan(NONE, List.of(
                new TreeAnswer.NewScreen("Settings", null, List.of(), List.of(HEADING), null),
                new TreeAnswer.NewInput("Settings", "passwordsAccounts", row, null)), Map.of());

        assertTrue(planned.words().contains(Words.of("Passwords & accounts")), planned.words().toString());
    }

    /** A new input's rendered picture becomes its element's shot, copied in by the write; a held element keeps its own. */
    @Test
    void aRenderedPictureIsTheNewElementsShot() {
        Planned planned = TreeAnswers.plan(NONE, List.of(
                new TreeAnswer.NewScreen("Pricing", "/pricing", List.of("/pricing"), List.of(), null),
                new TreeAnswer.NewInput("Pricing", "buyNow", BUY, null, "/run/inputs/Pricing.buyNow.png"),
                new TreeAnswer.NewInput("Pricing", "docs", DOCS, null, "/run/inputs/Pricing.docs.png")),
                Map.of("DOCS", DOCS.element().shot("elements/docs.png")));

        Button buy = (Button) planned.added().getFirst().screen().input("buyNow").orElseThrow();
        String shot = buy.element().shot();
        assertEquals(Map.of(shot, "/run/inputs/Pricing.buyNow.png"), planned.pictures());
        assertEquals(shot, planned.elements().values().iterator().next().shot());
        Button docs = (Button) planned.added().getFirst().screen().input("docs").orElseThrow();
        assertEquals("elements/docs.png", docs.element().shot());
    }

    @Test
    void aDialogAPressOpensIsReachedByItAndTheNoteMarksItsInput() {
        Planned planned = TreeAnswers.plan(java(mapJava()), List.of(
                new TreeAnswer.NewScreen("Signup", null, List.of(), List.of(HEADING),
                        new Overlay(Overlay.Kind.DIALOG, "Signup")),
                new TreeAnswer.NewWay("A", "open", "Signup"),
                new TreeAnswer.InputNote("A", "toggle", "Changes the theme")),
                Map.of("TOGGLE", TOGGLE.element()));

        Setup dialog = planned.added().getFirst().screen().setup();
        assertTrue(dialog.isOverlay(), "the page stays in view under it, whatever opened it");
        assertFalse(dialog.isStart());
        assertNotNull(dialog.from(), "its way in");
        MapScreen a = changed(map(), planned, "A");
        assertEquals("toggle: Changes the theme", a.setup().notes());
        assertTrue(a.input("toggle").orElseThrow().isTried(), "pressed and noted");
        assertEquals(Set.of("PRICING_PLANS"), planned.elements().keySet(), "the bot's own TOGGLE kept");
    }

    /** The tab a page has selected is the page itself, over nothing: no overlay, pressed to or not. */
    @Test
    void aPageWithATabSelectedIsNoOverlay() {
        Planned planned = TreeAnswers.plan(java(mapJava()), List.of(
                new TreeAnswer.NewScreen("Prices", "/", List.of("/"), List.of(),
                        new Overlay(Overlay.Kind.TAB, "Prices"))), Map.of());

        assertFalse(planned.added().getFirst().screen().setup().isOverlay());
    }

    /** A dialog told by its page's route alone would be seen over the page each time the page shows. */
    @Test
    void aDialogNothingOfItsOwnTellsIsNoOverlay() {
        Planned planned = TreeAnswers.plan(java(mapJava()), List.of(
                new TreeAnswer.NewScreen("Signup", "/", List.of("/"), List.of(),
                        new Overlay(Overlay.Kind.DIALOG, "Signup")),
                new TreeAnswer.NewWay("A", "open", "Signup")), Map.of());

        assertFalse(planned.added().getFirst().screen().setup().isOverlay());
    }

    @Test
    void aSiblingPageWidensTheRouteAndAWayToAKnownScreenIsAdded() {
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").route("/case/a").examples(List.of("/case/a")),
                Map.of()));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").route(\"/case/a\").examples(List.of(\"/case/a\"))");
        Planned planned = TreeAnswers.plan(java(java), List.of(
                new TreeAnswer.NewRoute("CASE", "/case/{slug}", List.of("/case/a", "/case/b")),
                new TreeAnswer.NewWay("A", "open", "Case")), Map.of());

        MapScreen kase = changed(screens, planned, "CASE");
        assertEquals("/case/{slug}", kase.setup().route());
        assertEquals(List.of("/case/a", "/case/b"), kase.setup().examples());
        assertEquals(1, kase.setup().alsoFrom().size() + (kase.setup().from() == null ? 0 : 1), "its way in");
        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
    }

    /** An input pressed again says only what it does now: a new note replaces its old one, a way drops it. */
    @Test
    void aPressAgainReplacesWhatTheInputsNoteSaid() {
        Map<String, MapScreen> screens = map();
        screens.compute("A", (c, s) -> s.setup(x -> x.notes("open: Fails: blocked write: POST /monitoring\n"
                + "toggle: Fails: console error: CORS\nopener: Does nothing a visitor sees")));
        screens.put("CASE", new MapScreen(Setup.named("Case").route("/case"), Map.of()));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").route(\"/case\")");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.NewWay("A", "open", "Case"),
                new TreeAnswer.InputNote("A", "toggle", "Changes the theme")), Map.of());

        assertEquals("opener: Does nothing a visitor sees\ntoggle: Changes the theme",
                changed(screens, planned, "A").setup().notes());
    }

    /** An input an older read made twice goes with its note; the one kept stays as it was. */
    @Test
    void anInputMadeTwiceGoesWithItsNote() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("home", Button.of(new Locator(Role.LINK, "Home", null, null, null).element()).free());
        inputs.put("home2", Button.of(new Locator(Role.BUTTON, "Home", null, null, null).element()).free().tried());
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").route("/case").from(BotConstants.input("A", "open"))
                .notes("home2: Does nothing a visitor sees"), inputs));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").route(\"/case\").from(Screens.A.open)"
                + ".notes(\"home2: Does nothing a visitor sees\")");
        java.put("CASE.home", "Button.of(Pictures.HOME).free()");
        java.put("CASE.home2", "Button.of(Pictures.HOME_2).free().tried()");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.SameInput("CASE", "home2", "home")),
                Map.of());

        MapScreen kase = changed(screens, planned, "CASE");
        assertEquals(List.of("home"), List.copyOf(kase.inputs().keySet()));
        assertEquals(null, kase.setup().notes(), "its note gone with it");
    }

    /**
     * An input made twice that a way still goes through is merged all the same: the way goes through the input
     * kept, once, and the copy is taken off.
     */
    @Test
    void aWayThroughTheCopyGoesThroughTheInputKept() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("pricing", Button.of(new Locator(Role.LINK, "Pricing", null, null, null).element()).free());
        inputs.put("pricing2", Button.of(new Locator(Role.BUTTON, "Pricing", null, null, null).element()).free());
        Map<String, MapScreen> screens = map();
        screens.put("HOME", new MapScreen(Setup.named("Home").route("/").from(BotConstants.input("A", "open")),
                inputs));
        screens.put("PRICING", new MapScreen(Setup.named("Pricing").route("/pricing")
                .from(BotConstants.input("HOME", "pricing2"))
                .alsoFrom(List.of(Way.of(BotConstants.input("HOME", "pricing")))), Map.of()));
        Map<String, String> java = mapJava();
        java.put("HOME", "Setup.named(\"Home\").route(\"/\").from(Screens.A.open)");
        java.put("HOME.pricing", "Button.of(Pictures.PRICING).free()");
        java.put("HOME.pricing2", "Button.of(Pictures.PRICING_2).free()");
        java.put("PRICING", "Setup.named(\"Pricing\").route(\"/pricing\").from(Screens.HOME.pricing2)"
                + ".alsoFrom(List.of(Way.of(Screens.HOME.pricing)))");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.SameInput("HOME", "pricing2",
                "pricing")), Map.of());

        MapScreen pricing = changed(screens, planned, "PRICING");
        assertEquals(List.of(new InputName("HOME", "pricing")),
                pricing.ways().stream().map(w -> BotConstants.inputName(w.via())).toList());
        assertEquals(List.of("pricing"), List.copyOf(changed(screens, planned, "HOME").inputs().keySet()));
    }

    /**
     * Two copies merged in one batch, each a way into the same screen: the screen keeps one way through the input
     * kept, as if they were merged one after the other.
     */
    @Test
    void twoCopiesMergedAtOnceLeaveOneWay() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("pricing", Button.of(new Locator(Role.LINK, "Pricing", null, null, null).element()).free());
        inputs.put("pricing2", Button.of(new Locator(Role.BUTTON, "Pricing", null, null, null).element()).free());
        inputs.put("pricing3", Button.of(new Locator(Role.TAB, "Pricing", null, null, null).element()).free());
        inputs.put("about", Button.of(new Locator(Role.LINK, "About", null, null, null).element()).free());
        Map<String, MapScreen> screens = map();
        screens.put("HOME", new MapScreen(Setup.named("Home").route("/").from(BotConstants.input("A", "open")),
                inputs));
        screens.put("PRICING", new MapScreen(Setup.named("Pricing").route("/pricing")
                .from(BotConstants.input("HOME", "pricing2"))
                .alsoFrom(List.of(Way.of(BotConstants.input("HOME", "about")),
                        Way.of(BotConstants.input("HOME", "pricing3")))), Map.of()));
        Map<String, String> java = mapJava();
        java.put("HOME", "Setup.named(\"Home\").route(\"/\").from(Screens.A.open)");
        java.put("HOME.pricing", "Button.of(Pictures.PRICING).free()");
        java.put("HOME.pricing2", "Button.of(Pictures.PRICING_2).free()");
        java.put("HOME.pricing3", "Button.of(Pictures.PRICING_3).free()");
        java.put("HOME.about", "Button.of(Pictures.ABOUT).free()");
        java.put("PRICING", "Setup.named(\"Pricing\").route(\"/pricing\").from(Screens.HOME.pricing2)"
                + ".alsoFrom(List.of(Way.of(Screens.HOME.about), Way.of(Screens.HOME.pricing3)))");
        Planned planned = TreeAnswers.plan(java(java), List.of(
                new TreeAnswer.SameInput("HOME", "pricing2", "pricing"),
                new TreeAnswer.SameInput("HOME", "pricing3", "pricing")), Map.of());

        MapScreen pricing = changed(screens, planned, "PRICING");
        assertEquals(List.of(new InputName("HOME", "pricing"), new InputName("HOME", "about")),
                pricing.ways().stream().map(w -> BotConstants.inputName(w.via())).toList());
    }

    /** A copy that is a screen's only way in and its way back is the input kept in both. */
    @Test
    void aWayAndAWayBackThroughTheCopyGoThroughTheInputKept() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("up", Button.of(new Locator(Role.LINK, "Up", null, null, null).element()).free());
        inputs.put("up2", Button.of(new Locator(Role.BUTTON, "Up", null, null, null).element()).free());
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").from(BotConstants.input("A", "toggle"))
                .back(BotConstants.input("CASE", "up2")), inputs));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").from(Screens.A.toggle).back(Screens.CASE.up2)");
        java.put("CASE.up", "Button.of(Pictures.UP).free()");
        java.put("CASE.up2", "Button.of(Pictures.UP_2).free()");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.SameInput("CASE", "up2", "up")),
                Map.of());

        MapScreen kase = changed(screens, planned, "CASE");
        assertEquals(new InputName("CASE", "up"), BotConstants.inputName(kase.setup().back()));
        assertEquals(new InputName("A", "toggle"), BotConstants.inputName(kase.setup().fromInput()),
                "a way through another input stays");
    }

    /** A link that became the way back drops its old note too, so no run presses it again for it. */
    @Test
    void aWayBackDropsTheInputsNote() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("home", Button.of(new Locator(Role.LINK, "Home", null, null, null).element()).free().tried());
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").route("/case").from(BotConstants.input("A", "open"))
                .notes("home: Fails: blocked write: POST /monitoring"), inputs));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").route(\"/case\").from(Screens.A.open)");
        java.put("CASE.home", "Button.of(Pictures.HOME).free().tried()");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.NewWay("CASE", "home", "A")),
                Map.of());

        MapScreen kase = changed(screens, planned, "CASE");
        assertEquals(null, kase.setup().notes(), "no note left");
        assertTrue(kase.setup().back() != null, "its way back");
    }

    /**
     * A page settled off the tree and reached later by two links of A hangs under A by the first: a link of it back to
     * A, the start, is its way back, never a way into the start that is refused.
     */
    @Test
    void aPageReachedOnlyFromAGoesBackToIt() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("home", Button.of(new Locator(Role.LINK, "Home", null, null, null).element()).free().tried());
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").route("/case").alsoFrom(List.of(
                Way.of(BotConstants.input("A", "open")), Way.of(BotConstants.input("A", "toggle")))), inputs));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").route(\"/case\")"
                + ".alsoFrom(List.of(Way.of(Screens.A.open), Way.of(Screens.A.toggle)))");
        java.put("CASE.home", "Button.of(Pictures.HOME).free().tried()");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.NewWay("CASE", "home", "A")),
                Map.of());

        MapScreen kase = changed(screens, planned, "CASE");
        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
        assertEquals(BotConstants.input("A", "open"), kase.setup().fromInput(), "hung under A by its first way");
        assertEquals(1, kase.setup().alsoFrom().size());
        assertTrue(kase.setup().back() != null, "its way back");
    }

    /**
     * The benchmark's third game, run five-1 (2026-12-26): every page has a Back and a Home, and Home, pressed, was
     * settled as a way to Main street, the map's first screen. It was written as a note, which no walk reads. It is a
     * way into the first screen, which stays the map's root with no way of the tree's.
     */
    @Test
    void aHomeBesideABackIsAWayIntoTheFirstScreen() {
        Map<String, String> java = new LinkedHashMap<>();
        java.put("MAIN_STREET", "Setup.named(\"Main street\")");
        java.put("MAIN_STREET.guild", "Button.of(Pictures.GUILD).free()");
        java.put("GUILD_HALL", "Setup.named(\"Guild hall\").from(Screens.MAIN_STREET.guild)"
                + ".back(Screens.GUILD_HALL.guildHallBack)");
        java.put("GUILD_HALL.guildHallBack", "Button.of(Pictures.GUILD_HALL_BACK).free()");
        java.put("GUILD_HALL.members", "Button.of(Pictures.MEMBERS).free()");
        java.put("GUILD_HALL.home", "Button.of(Pictures.HOME).free()");
        java.put("ALL_MEMBERS", "Setup.named(\"All members\").from(Screens.GUILD_HALL.members)"
                + ".back(Screens.ALL_MEMBERS.allMembersBack)");
        java.put("ALL_MEMBERS.allMembersBack", "Button.of(Pictures.ALL_MEMBERS_BACK).free()");
        java.put("ALL_MEMBERS.allMembersHome", "Button.of(Pictures.ALL_MEMBERS_HOME).free()");
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("MAIN_STREET", new MapScreen(Setup.named("Main street"), Map.of()));
        Planned planned = TreeAnswers.plan(java(java), List.of(
                new TreeAnswer.NewWay("GUILD_HALL", "home", "MAIN_STREET"),
                new TreeAnswer.NewWay("ALL_MEMBERS", "allMembersHome", "MAIN_STREET")), Map.of());

        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
        Setup main = changed(screens, planned, "MAIN_STREET").setup();
        assertEquals(List.of(Way.of(BotConstants.input("GUILD_HALL", "home")),
                Way.of(BotConstants.input("ALL_MEMBERS", "allMembersHome"))), main.alsoFrom());
        assertNull(main.from(), "the first screen hangs under none");
    }

    /**
     * A link two screens down back to the start (a site's Home in every page's header) is no way and no fault: the
     * input is noted as leading there and tried, and nothing is skipped.
     */
    @Test
    void aLinkToTheStartFromDeeperIsNotedNotSkipped() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("home", Button.of(new Locator(Role.LINK, "Home", null, null, null).element()).free());
        inputs.put("deeper", Button.of(new Locator(Role.LINK, "Deeper", null, null, null).element()).free());
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").route("/case").from(BotConstants.input("A", "open"))
                .back(BotConstants.input("CASE", "home")), inputs));
        screens.put("DEEP", new MapScreen(Setup.named("Deep").route("/deep")
                .from(BotConstants.input("CASE", "deeper")), inputs));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").route(\"/case\").from(Screens.A.open).back(Screens.CASE.home)");
        java.put("CASE.home", "Button.of(Pictures.HOME).free()");
        java.put("CASE.deeper", "Button.of(Pictures.DEEPER).free()");
        java.put("DEEP", "Setup.named(\"Deep\").route(\"/deep\").from(Screens.CASE.deeper)");
        java.put("DEEP.home", "Button.of(Pictures.HOME).free()");
        java.put("DEEP.deeper", "Button.of(Pictures.DEEPER).free()");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.NewWay("DEEP", "home", "A")),
                Map.of());

        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
        MapScreen deep = changed(screens, planned, "DEEP");
        assertEquals("home: Leads to A", deep.setup().notes());
        assertTrue(deep.input("home").orElseThrow().isTried(), "tried, so no run presses it as new");
        assertEquals(BotConstants.input("CASE", "deeper"), deep.setup().fromInput(), "its way in unchanged");
    }

    /** A way to a page no way reached yet is its tree's way in. */
    @Test
    void theFirstWayToAPageIsItsTreesWayIn() {
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").route("/case"), Map.of()));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").route(\"/case\")");
        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.NewWay("A", "open", "Case")),
                Map.of());

        assertEquals(BotConstants.input("A", "open"), changed(screens, planned, "CASE").setup().fromInput());
    }

    @Test
    void aLinkUpToTheScreenItWasReachedFromIsItsWayBack() {
        Map<String, MapScreen> screens = map();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("up", Button.of(new Locator(Role.LINK, "All", null, null, null).element()).free());
        screens.put("CASE", new MapScreen(Setup.named("Case").fromWay(Way.of(BotConstants.input("A", "open"))),
                inputs));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").fromWay(Way.of(Screens.A.open))");
        java.put("CASE.up", "Button.of(Pictures.ALL).free()");

        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.NewWay("CASE", "up", "A")), Map.of());

        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
        assertNotNull(changed(screens, planned, "CASE").setup().back(), "its way back");
    }

    /** A screen that writes a way back of its own keeps it: a link up is one more way, refused or written. */
    @Test
    void aScreenWithAWayBackKeepsIt() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("close", Button.of(new Locator(Role.BUTTON, "Close", null, null, null).element()).free());
        inputs.put("up", Button.of(new Locator(Role.LINK, "All", null, null, null).element()).free());
        Map<String, MapScreen> screens = map();
        screens.put("CASE", new MapScreen(Setup.named("Case").from(BotConstants.input("A", "open"))
                .back(BotConstants.input("CASE", "close")), inputs));
        Map<String, String> java = mapJava();
        java.put("CASE", "Setup.named(\"Case\").from(Screens.A.open).back(Screens.CASE.close)");
        java.put("CASE.close", "Button.of(Pictures.CLOSE).free()");
        java.put("CASE.up", "Button.of(Pictures.ALL).free()");

        Planned planned = TreeAnswers.plan(java(java), List.of(new TreeAnswer.NewWay("CASE", "up", "A")), Map.of());

        assertEquals(new InputName("CASE", "close"),
                BotConstants.inputName(changed(screens, planned, "CASE").setup().back()), "its own way back kept");
    }

    @Test
    void aFormsRuleIsTheWhenOfTheInputItEnablesAndItsNote() {
        Known java = java(mapJava());
        Planned planned = TreeAnswers.plan(java, List.of(new TreeAnswer.InputRule("A", "open", List.of(
                TreeAnswer.FieldCheck.valid("toggle", Field.Kind.EMAIL),
                TreeAnswer.FieldCheck.atLeast("toggle", 8)), "Enabled when toggle holds an email")), Map.of());

        assertTrue(planned.skipped().isEmpty(), planned.skipped().toString());
        MapScreen a = changed(map(), planned, "A");
        Condition.All when = assertInstanceOf(Condition.All.class, a.input("open").orElseThrow().when());
        Field.Valid valid = assertInstanceOf(Field.Valid.class, when.conditions().get(0));
        assertEquals(BotConstants.input("A", "toggle"), valid.input().get(), "the sibling, named lazily");
        assertEquals(Field.Kind.EMAIL, valid.kind());
        assertEquals(8, assertInstanceOf(Field.AtLeast.class, when.conditions().get(1)).characters());
        assertEquals("open: Enabled when toggle holds an email", a.setup().notes());

        // A second rule on the same input keeps the first: the author's or an earlier run's .when is never replaced.
        Map<String, MapScreen> ruled = new LinkedHashMap<>(Map.of("A", a));
        Planned again = TreeAnswers.plan(java, List.of(new TreeAnswer.InputRule("A", "open",
                List.of(TreeAnswer.FieldCheck.filled("toggle")), "Enabled once toggle is filled")), Map.of());
        assertEquals(when, changed(ruled, again, "A").input("open").orElseThrow().when());
    }

    @Test
    void anAnswerOnAScreenTheMapLacksIsSkipped() {
        Planned planned = TreeAnswers.plan(java(mapJava()), List.of(new TreeAnswer.InputNote("GONE", "x", "y")),
                Map.of());

        assertTrue(planned.empty());
        assertEquals(1, planned.skipped().size());
    }

    @Test
    void discoversWebsiteBecomesTheBotsLaunchTarget() {
        Planned planned = TreeAnswers.plan(NONE, List.of(new TreeAnswer.NewTarget(" web:https://site.test/ ")),
                Map.of());

        assertFalse(planned.empty(), "a target alone is written");
        assertEquals(List.of("web:https://site.test/"), planned.targets());
        assertEquals(List.of(), planned.skipped());
    }

    @Test
    void theWatchWritesASettledStopOnceAndResumesIt(@TempDir Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(false, 1));
        List<TreeAnswer> answers = List.of(new TreeAnswer.InputNote("A", "toggle", "Does nothing a visitor sees"));
        journal.append(new ExploreEvent.Settled("settled-1", answers, 2));
        journal.append(new ExploreEvent.Stopped(new Stop("settled-1", StopKind.SETTLED, "A", "A.toggle", null,
                List.of(), List.of(), Map.of(), List.of(), "notes", 2), false, 2));
        List<String> written = new ArrayList<>();
        Set<String> done = new HashSet<>();

        TreeAnswerWatch.round(journal, done, (id, said) -> {
            written.add(id + " " + said.size());
            return new TreeAnswers.Written(Optional.empty(), List.of());
        });
        assertEquals(Optional.of(new Journal.Command.Resume("settled-1", false)), journal.takeCommand());
        TreeAnswerWatch.round(journal, done, (id, said) -> {
            written.add(id);
            return new TreeAnswers.Written(Optional.empty(), List.of());
        });

        assertEquals(List.of("settled-1 1"), written, "written once");
        assertFalse(journal.commandWaiting());
    }

    @Test
    void theWatchResumesWithWhatItSkipped(@TempDir Path folder) {
        Journal journal = new Journal(folder);
        journal.append(new ExploreEvent.Began(true, 1));
        journal.append(new ExploreEvent.Settled("settled-1", List.of(new TreeAnswer.InputNote("GONE", "x", "y")), 2));
        journal.append(new ExploreEvent.Stopped(new Stop("settled-1", StopKind.SETTLED, "A", "A.toggle", null,
                List.of(), List.of(), Map.of(), List.of(), "notes", 2), false, 2));

        TreeAnswerWatch.round(journal, new HashSet<>(), (id, said) -> new TreeAnswers.Written(Optional.empty(),
                List.of("x: no screen GONE\nin the map.")));

        assertEquals(Optional.of(new Journal.Command.Resume("settled-1", false, List.of("x: no screen GONE in the map."))),
                journal.takeCommand(), "one line each, read back as written");
    }

    @Test
    void applyReturnsWhatItSkipped() {
        Planned planned = TreeAnswers.plan(java(mapJava()), List.of(new TreeAnswer.InputNote("GONE", "x", "y")),
                Map.of());

        assertEquals(List.of("x: no screen GONE in the map."), planned.skipped());
    }

    @Test
    void oneUnwritableValueKeepsTheOthers() {
        Planned planned = TreeAnswers.plan(java(mapJava()), List.of(new TreeAnswer.InputNote("A", "toggle",
                "Does nothing"), new TreeAnswer.NewScreen("Shop", "/shop", List.of("/shop"), List.of(), null)),
                Map.of());
        List<String> written = new ArrayList<>();

        List<String> unwritten = TreeAnswers.write(planned, new TreeAnswers.Writes() {
            @Override
            public Optional<String> text(Words words) {
                return Optional.empty();
            }

            @Override
            public Optional<String> elements() {
                return Optional.empty();
            }

            @Override
            public Optional<String> element(String name, Element element) {
                return Optional.empty();
            }

            @Override
            public Optional<String> screen(TreeAnswers.Added added) {
                return Optional.of("it does not compile");
            }

            @Override
            public Optional<String> change(TreeAnswers.Change change) {
                written.add(change.constant());
                return Optional.empty();
            }
        });

        assertEquals(List.of("could not write the screen " + planned.added().getFirst().constant()
                + ": it does not compile"), unwritten);
        assertEquals(List.of("A"), written, "the change after it written all the same");
    }

    /**
     * A press that failed writes the input's own trait, why it failed, and a plain note; a later press that takes clears
     * it. An old {@code field: Fails: x} note is not read: that input is untried.
     */
    @Test
    void aFailWritesTheTypedTraitAndAPlainNote() {
        Map<String, MapScreen> screens = map();
        screens.compute("A", (c, s) -> s.setup(x -> x.notes("open: Fails: console error: CORS")));
        assertEquals(InputStatus.UNTRIED, ScreenGraph.of(screens).status("A", "open"), "an old note line is not read");
        Known java = java(mapJava());

        Planned failed = TreeAnswers.plan(java, List.of(TreeAnswer.InputNote.of("A", "toggle",
                new Effect.Fails("blocked write: POST /monitoring"))), Map.of());
        MapScreen a = changed(screens, failed, "A");
        assertEquals("blocked write: POST /monitoring", a.input("toggle").orElseThrow().failed());
        assertTrue(a.setup().notes().contains("toggle: press failed, blocked write: POST /monitoring"),
                a.setup().notes());
        Map<String, MapScreen> after = new LinkedHashMap<>(screens);
        after.put("A", a);
        assertEquals(InputStatus.FAILED, ScreenGraph.of(after).status("A", "toggle"));

        Planned took = TreeAnswers.plan(java, List.of(new TreeAnswer.InputNote("A", "toggle", "Changes the theme")),
                Map.of());
        assertNull(changed(after, took, "A").input("toggle").orElseThrow().failed(), "a press that took");
    }

    /** A new screen its tree showed whole is written all cut; one with a part that scrolls is not. */
    @Test
    void aScreenItsTreeShowedWholeIsWrittenAllCut() {
        Planned planned = TreeAnswers.plan(NONE, List.of(
                new TreeAnswer.NewScreen("Shop", "/shop", List.of("/shop"), List.of(), null, true),
                new TreeAnswer.NewScreen("List", "/list", List.of("/list"), List.of(), null, false)), Map.of());

        assertTrue(planned.added().get(0).screen().setup().isAllCut());
        assertFalse(planned.added().get(1).screen().setup().isAllCut());
    }

    /** The map {@code screens} writes, read as the bot's Java. */
    private static Known java(Map<String, String> screens) {
        return TreeAnswers.known(MapRules.of(MapSeeds.shape(screens, Map.of()), false));
    }

    /** {@link #map()} as the bot writes it. */
    private static Map<String, String> mapJava() {
        Map<String, String> java = new LinkedHashMap<>();
        java.put("A", "Setup.named(\"A\").start()");
        java.put("A.open", "Button.of(Pictures.OPEN).free()");
        java.put("A.toggle", "Button.of(Pictures.TOGGLE).free()");
        return java;
    }

    /** A, the start, with a button {@code open} and a free {@code toggle}: the screens its Java evaluates to. */
    private static Map<String, MapScreen> map() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("open", Button.of(new Locator(Role.BUTTON, "Open", null, null, null).element()).free());
        inputs.put("toggle", Button.of(TOGGLE.element()).free());
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        return screens;
    }

    /** The screen {@code constant} of {@code screens} with each of the plan's changes of it applied. */
    private static MapScreen changed(Map<String, MapScreen> screens, Planned planned, String constant) {
        MapScreen screen = screens.get(constant);
        for (TreeAnswers.Change change : planned.changes()) {
            if (change.constant().equals(constant)) screen = change.change().apply(screen);
        }
        return screen;
    }
}
