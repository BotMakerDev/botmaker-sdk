// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.source.BotIdentity;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.plan.DoneKey;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.sdk.internal.plan.HostDone;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.plan.view.StudioPlan;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.emulator.host.MemoryHost;
import com.botmaker.sdk.plugin.plan.GoalsRead.Section;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.BotGoals;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Way;
import com.botmaker.sdk.plugin.types.KeptFacts;
import com.botmaker.sdk.plugin.values.SdkRunValues;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Goals tab, headless: its lines, and the way of the button picked as it is told to the map. */
class GoalsPanelTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    private static final String NO_TREE = "Studio has no source tree open.";

    @TempDir
    static Path project;

    /** What the panel told the map, oldest first. */
    private final List<Way> ways = new ArrayList<>();
    private final List<String> opened = new ArrayList<>();
    private GoalsPanel panel;

    @Override
    public void start(Stage stage) {
        panel = new GoalsPanel(services(), new GoalsPanel.OnMap() {
            @Override
            public void way(Way way) {
                ways.add(way);
            }

            @Override
            public void open(String constant) {
                opened.add(constant);
            }
        });
        stage.setScene(new Scene((Region) panel.node(), 440, 720));
        stage.show();
    }

    /** The panel's own first read, of a bot that has no source tree here, done: it would draw over a test's. */
    @BeforeEach
    void readOnce() throws TimeoutException {
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> texts(".goals-refused").contains(NO_TREE));
    }

    private void drawn(GoalsRead read) {
        interact(() -> panel.draw(read));
        interact(() -> ((Region) panel.node()).layout());
    }

    /** HOME opens SHOP, nothing opens LOST; the plan MAIN wants GOLD then GEMS, and no plan names SPARE. */
    private static GoalsRead read() {
        Map<String, Goal> goals = new LinkedHashMap<>();
        goals.put("GOLD_SOLD", unmet());
        goals.put("GEMS", unmet());
        goals.put("SPARE", unmet());
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("Home").start(), "shop", Map.of()));
        screens.put("SHOP", screen(Setup.named("Item Shop").from(ref("HOME", "shop")), "sell",
                Map.of("selling", press("SHOP", "sell").serves(BotConstants.goal("GOLD_SOLD")))));
        screens.put("LOST", screen(Setup.named("Lost"), "dig",
                Map.of("digging", press("LOST", "dig").serves(BotConstants.goal("GOLD_SOLD")))));
        ScreenGraph map = ScreenGraph.of(screens);
        Plan plan = Plan.of(Plan.tier(BotConstants.goal("GOLD_SOLD")), Plan.tier(BotConstants.goal("GEMS")));
        List<Section> sections = List.of(section("MAIN", plan, goals, map),
                section(null, PlanModel.NO_PLAN, goals, map));
        return new GoalsRead(sections, null, List.copyOf(goals.keySet()), List.of("MAIN"), List.of(), List.of(),
                List.copyOf(goals.keySet()), null, null);
    }

    private static Section section(String name, Plan plan, Map<String, Goal> goals, ScreenGraph map) {
        StudioPlan studio = StudioPlan.of(plan, goals, map);
        GoalsViewModel view = GoalsViewModel.of(new PlanModel(studio.plan(), studio.map(), DoneRecords.none(), null),
                studio, new BotGoals(name, List.copyOf(goals.keySet()), Map.of(), Map.of(), KeptFacts.NONE, true));
        return new Section(name, view, view.cards().stream()
                .filter(card -> name == null ? card.name().equals("SPARE") : card.tier() >= 0).toList());
    }

    private static MapScreen screen(Setup setup, String button, Map<String, Do> actions) {
        return new MapScreen(setup, Map.<String, Input>of(button, click(button)), Map.of(), Map.of(), actions);
    }

    private static Do press(String screen, String button) {
        return Do.press(BotConstants.input(screen, button));
    }

    private static Goal unmet() {
        return Goal.of(new Condition() {
            @Override
            public Answer answer() {
                return Answer.NO;
            }
        });
    }

    @Test
    void everyGoalIsUnderItsPlanAndTheFirstIsOpen() {
        drawn(read());
        assertEquals(List.of("Plan: Main", "In no plan"), texts(".goals-heading"));
        assertEquals(List.of("Do these first", "Then, once those are met or waiting"), texts(".goals-group"));
        assertEquals(List.of("▾  Gold sold", "▸  Gems", "▸  Spare"), texts(".goals-goal-name"));
        assertEquals(List.of("Item Shop: press sell", "Lost: press dig"), buttons());
        assertTrue(small().stream().anyMatch(said -> said.startsWith("1 press from Home")), small().toString());
        assertTrue(small().contains("No way is known: from Home, no button found so far leads to Lost."),
                small().toString());
        assertEquals(List.of(), ways, "nothing lit before a press");
    }

    @Test
    void aLineIsAsTallAsItsWords() {
        drawn(read());
        WaitForAsyncUtils.waitForFxEvents();
        for (Node each : panel.node().lookupAll(".goals-line")) {
            Button line = (Button) each;
            Region words = (Region) line.getGraphic();
            assertEquals(words.prefHeight(words.getWidth()), line.getHeight(), 16, line.lookup(".goals-name") + "");
        }
    }

    @Test
    void theButtonPressedShowsItsWayFromWhereTheGameIs() {
        drawn(read());
        interact(line("Item Shop: press sell")::fire);
        assertEquals("HOME", ways.getLast().from());
        assertEquals(List.of("SHOP"), ways.getLast().steps().orElseThrow().stream().map(ScreenGraph.Edge::to).toList());
        assertEquals(List.of("Item Shop: press sell"), selected());

        interact(() -> panel.at("SHOP"));
        assertEquals("SHOP", ways.getLast().from());
        assertTrue(small().contains("It is on Item Shop, where the game is."), small().toString());

        interact(line("Lost: press dig")::fire);
        assertTrue(ways.getLast().steps().isEmpty());
        assertEquals("LOST", ways.getLast().to());
        assertEquals(List.of("Lost: press dig"), selected());

        int told = ways.size();
        interact(panel::unpick);
        interact(() -> panel.at(null));
        assertEquals(List.of(), selected());
        assertEquals(told, ways.size(), "a screen was picked on the map: the game moving brings no way back");
    }

    @Test
    void whatIsOpenAndPickedLastsThroughARead() {
        drawn(read());
        interact(line("Item Shop: press sell")::fire);
        interact(line("▸  Spare")::fire);
        drawn(read());
        assertEquals(List.of("▾  Gold sold", "▸  Gems", "▾  Spare"), texts(".goals-goal-name"));
        assertEquals(List.of("Item Shop: press sell"), selected());

        interact(line("▾  Gold sold")::fire);
        assertNull(ways.getLast(), "its button is shut away: the map shows no way");
        assertEquals(List.of(), selected());
        assertTrue(small().contains("No button does it yet: give one .serves(Goals.SPARE) in Screens.java."));
    }

    @Test
    void aGoneButtonLetsGoOfItsWay() {
        drawn(read());
        interact(line("Item Shop: press sell")::fire);
        drawn(GoalsRead.none(NO_TREE));
        assertNull(ways.getLast());
        assertEquals(List.of(NO_TREE), texts(".goals-refused"));
    }

    @Test
    void theRunsButtonAndGoalAreMarked() {
        drawn(read());
        interact(() -> panel.runningOn("SHOP.selling"));
        assertEquals(List.of(GoalsPanel.NOW, "to do", "to do"), texts(".goals-state"));
        interact(() -> panel.runningOn(null));
        assertFalse(texts(".goals-state").contains(GoalsPanel.NOW));
    }

    @Test
    void whatWasDoneBeforeAccountsHasItsButton() {
        GoalsRead read = read();
        ScreenGraph map = ScreenGraph.of(Map.of("SHOP", screen(Setup.named("Item Shop"), "sell",
                Map.of("selling", press("SHOP", "sell").once()))));
        List<Step> before = new PlanModel(PlanModel.NO_PLAN, map, DoneRecords.none(), null).actions();
        GoalsRead.Account account = new GoalsRead.Account(new DoneKey("account:a", "ld/1", "g"),
                new BotIdentity("a", "Main one"), before);

        drawn(new GoalsRead(read.sections(), null, read.goals(), read.planNames(), read.facts(), read.warnings(),
                read.readGoals(), null, account));

        assertTrue(small().contains("What is done is shown for Main one."), small().toString());
        assertTrue(small().contains("SHOP.selling: done before accounts were told apart"), small().toString());
        assertEquals(1, panel.node().lookupAll(".goals-before").size());

        assertFalse(account.toString().contains("Main one"), "the account in words is for the window alone");

        drawn(read);
        assertEquals(0, panel.node().lookupAll(".goals-before").size(), "a bot set to no account says nothing of one");
    }

    /** The button's write: the account's own row, and the instance's as it was. */
    @Test
    void notDoneIsKeptForTheOneAccount() {
        MemoryHost host = new MemoryHost();
        HostDone.Row old = new HostDone.Row("ld/1", "g", "SHOP.selling", "2026-11-06T12:00:00Z", true, 0);
        host.values.put(SdkRunValues.DONE.id(), HostDone.of(old));

        assertEquals(Optional.empty(), PlanWrites.notDone(host.services(), new DoneKey("account:a", "ld/1", "g"),
                "SHOP.selling"));

        assertEquals(HostDone.of(old, new HostDone.Row("account:a", "g", "SHOP.selling", "", false, 0)),
                host.values.get(SdkRunValues.DONE.id()));
    }

    @Test
    void theMenusOfferWhatADragDoes() {
        drawn(read());
        List<List<String>> menus = panel.node().lookupAll(".goals-menu").stream().map(MenuButton.class::cast)
                .map(menu -> menu.getItems().stream().map(MenuItem::getText).toList()).toList();
        assertEquals(List.of("Move to group 2: Then, once those are met or waiting"), menus.getFirst());
        assertTrue(menus.contains(List.of("Open its screen", "Try it first", "Try it last, when nothing else can be",
                "Try it before")), menus.toString());
        interact(() -> panel.node().lookupAll(".goals-does .goals-menu").stream().map(MenuButton.class::cast)
                .findFirst().orElseThrow().getItems().getFirst().fire());
        assertEquals(List.of("SHOP"), opened);
    }

    private List<String> texts(String style) {
        return panel.node().lookupAll(style).stream().map(node -> ((Label) node).getText()).toList();
    }

    private List<String> buttons() {
        return texts(".goals-does .goals-name");
    }

    private List<String> small() {
        return texts(".goals-small");
    }

    private Button line(String name) {
        return panel.node().lookupAll(".goals-line").stream().filter(line -> named(line, name)).map(Button.class::cast)
                .findFirst().orElseThrow();
    }

    private List<String> selected() {
        return panel.node().lookupAll(".goals-does").stream()
                .filter(box -> box.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")))
                .map(box -> ((Label) box.lookup(".goals-name")).getText()).toList();
    }

    private static boolean named(Node line, String name) {
        return ((Label) line.lookup(".goals-name")).getText().equals(name);
    }

    private static StudioServices services() {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return project;
            }

            @Override
            public Path resourcesDir() {
                return project;
            }

            @Override
            public Theme theme() {
                return null;
            }

            @Override
            public Dialogs dialogs() {
                return null;
            }

            @Override
            public PluginValues pluginValues() {
                return null;
            }
        };
    }
}
