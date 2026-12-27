// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PageUnknown;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.plan.GoalsViewModel;
import com.botmaker.sdk.plugin.source.GamePick;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Labeled;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Screens picked in 🗺 Screens, headless: what the map brings out and what the panel says of it. */
class ScreenMapPickTest extends ApplicationTest {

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

    @TempDir
    static Path project;

    private final AtomicBoolean running = new AtomicBoolean();
    private final List<Consumer<Boolean>> listeners = new ArrayList<>();
    private final Runs runs = new Runs() {
        @Override
        public void start() {
        }

        @Override
        public void stop() {
        }

        @Override
        public boolean isRunning() {
            return running.get();
        }

        @Override
        public OptionalLong pid() {
            return OptionalLong.empty();
        }

        @Override
        public AutoCloseable onStateChanged(Consumer<Boolean> listener) {
            listeners.add(listener);
            return () -> listeners.remove(listener);
        }

        @Override
        public AutoCloseable onTelemetry(Consumer<byte[]> listener) {
            return () -> {
            };
        }
    };
    private ScreenMap map;

    @Override
    public void start(Stage stage) {
        GamePick.listedBy(ScreenMapTest.NO_GAME);
        map = new ScreenMap(services(project), true);
        // The window as ScreenMap.open frames it: the rail beside the map, at its least width.
        stage.setScene(new Scene((BorderPane) map.windowNode(), 1180, 720));
        stage.show();
    }

    @AfterEach
    void stopTheMap() {
        // Its poll and the live board would outlive the test on the shared toolkit.
        interact(map::stop);
        GamePick.listedBy(null);
    }

    /** The map drawn, its graph in front. */
    private void drawn(ScreenGraph graph) {
        interact(() -> map.draw(graph));
        interact(() -> tabs().getSelectionModel().select(tabs().getTabs().stream()
                .filter(tab -> "Graph".equals(tab.getText())).findFirst().orElseThrow()));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private TabPane tabs() {
        return (TabPane) map.node().lookup(".tab-pane");
    }

    /** Shift-clicks each screen of {@code names}, in order. */
    private void shiftClick(String... names) {
        for (String name : names) {
            press(KeyCode.SHIFT).clickOn(map.node().lookupAll(".screen-card-name").stream()
                    .filter(node -> ((Labeled) node).getText().equals(name)).findFirst().orElseThrow());
            release(KeyCode.SHIFT);
            WaitForAsyncUtils.waitForFxEvents();
        }
    }

    private List<String> said() {
        return map.node().lookup(".screen-panel").lookupAll(".label").stream().map(node -> ((Labeled) node).getText())
                .filter(Objects::nonNull).toList();
    }

    private Button button(String text) {
        return map.node().lookupAll(".button").stream().map(Button.class::cast)
                .filter(b -> text.equals(b.getText())).findFirst().orElseThrow();
    }

    private Set<String> marked(String mark) {
        return map.node().lookupAll(".screen-card-view").stream()
                .filter(view -> view.getPseudoClassStates().contains(PseudoClass.getPseudoClass(mark)))
                .map(view -> ((Labeled) view.lookup(".screen-card-name")).getText()).collect(Collectors.toSet());
    }

    private void says(String text) {
        assertTrue(said().contains(text), text + " in " + said());
    }

    @Test
    void oneScreenPickedListsItsWays() {
        drawn(NeighboursTest.map());
        shiftClick("Shop");
        assertEquals(Set.of("Home", "Offer"), marked("out"));
        says("shop1 and 4 more");
        says("Offer");
    }

    private String inFront() {
        return tabs().getSelectionModel().getSelectedItem().getText();
    }

    private Node card(String name) {
        return map.node().lookupAll(".screen-card-name").stream()
                .filter(node -> ((Labeled) node).getText().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void aCardClickedKeepsTheMapInViewAndADoubleClickShowsItsScreenBig() {
        drawn(NeighboursTest.map());
        clickOn(card("Shop"));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("Graph", inFront());
        says("Offer");

        // Past the time in which a second press would make the first a double click.
        sleep(700);
        doubleClickOn(card("Shop"));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("Graph", inFront());
        assertTrue(isWide());
        double wide = sideWidth();
        assertTrue(wide > map.node().getBoundsInParent().getWidth() / 2, "most of the window: " + wide);
        assertEquals(5, map.node().lookupAll(".screen-card-name").stream().map(node -> ((Labeled) node).getText())
                .filter(List.of("Home", "Shop", "Offer", "Closed", "Bag")::contains).distinct().count(),
                "nothing below it is folded");
    }

    private double sideWidth() {
        return ((Region) map.side().node()).getWidth();
    }

    private boolean isWide() {
        return !map.node().lookupAll(".screen-wide").isEmpty();
    }

    /** The map's strip picks another screen, which is wide too; Esc goes back beside the map, the screen picked still. */
    @Test
    void anotherScreenIsShownWideTooAndEscGoesBack() {
        drawn(NeighboursTest.map());
        clickOn(card("Shop"));
        WaitForAsyncUtils.waitForFxEvents();
        interact(button("Enlarge")::fire);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(isWide());
        Hyperlink opens = map.node().lookupAll(".hyperlink").stream().map(Hyperlink.class::cast)
                .filter(link -> link.getText().startsWith("opens ")).findFirst().orElseThrow();
        interact(opens::fire);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(isWide(), "still wide");
        String other = opens.getText().substring("opens ".length());
        assertTrue(map.node().lookup(".screen-wide").lookupAll(".screen-panel-name").stream()
                .anyMatch(name -> other.equals(((Labeled) name).getText())), other + " is shown");

        type(KeyCode.ESCAPE);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(isWide());
        assertEquals(440, sideWidth(), 1);
        says(other);
    }

    @Test
    void theRunIsNeverWide() {
        drawn(NeighboursTest.map());
        clickOn(card("Shop"));
        WaitForAsyncUtils.waitForFxEvents();
        interact(button("Enlarge")::fire);
        interact(() -> map.side().show(SidePanel.Tab.RUN));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(440, sideWidth(), 1);
        interact(() -> map.side().show(SidePanel.Tab.SCREEN));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(isWide());
        assertTrue(sideWidth() > 600);
    }

    /** What is marked never pressed may cost money: ▶ is greyed wherever it is, and why is said. */
    @Test
    void aButtonNeverPressedIsNotTried() {
        drawn(ScreenGraph.of(Map.of("HOME", screen(Setup.named("Home").start(),
                click("buy").never("real money"), click("bag")))));
        clickOn(card("Home"));
        WaitForAsyncUtils.waitForFxEvents();
        clickOn(row("Buy"));
        WaitForAsyncUtils.waitForFxEvents();
        says("Marked as never pressed: take the mark off to try it.");
        assertTrue(button("▶ Try it").isDisabled());

        interact(link(ScreenView.ALL_BUTTONS)::fire);
        clickOn(row("Bag"));
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(button("▶ Try it").isDisabled());
    }

    /** Its settings are greyed: why is read without opening anything. */
    @Test
    void aSharedButtonThatCannotBeChangedSaysWhy() {
        MapGroup bar = ShotLayersTest.group("Nav bar", Map.of("world", click("world"), "shop", click("shop")));
        drawn(ScreenGraph.of(Map.of("HOME", screen(Setup.named("Home").start(), click("bag"))
                .withGroup("NAV_BAR", bar)), Map.of("NAV_BAR", bar)));
        clickOn(card("Home"));
        WaitForAsyncUtils.waitForFxEvents();
        clickOn(row("World"));
        WaitForAsyncUtils.waitForFxEvents();
        says("Studio has no source tree open.");
    }

    private Node row(String name) {
        return map.node().lookup(".screen-panel").lookupAll(".screen-row-label").stream()
                .filter(node -> name.equals(((Labeled) node).getText())).findFirst().orElseThrow();
    }

    private Hyperlink link(String text) {
        return map.node().lookupAll(".hyperlink").stream().map(Hyperlink.class::cast)
                .filter(link -> text.equals(link.getText())).findFirst().orElseThrow();
    }

    @Test
    void twoScreensPickedShowTheWayAndItsOtherWayRound() {
        drawn(NeighboursTest.map());
        shiftClick("Home", "Offer");
        says("From Home to Offer");
        says("2 presses");
        assertFalse(button("🧭 Go there now").isDisabled());
        interact(button("⇄ Other way round")::fire);
        says("From Offer to Home");
        says("No way is known: from Offer, no button found so far leads to Home.");
        interact(button("Clear")::fire);
        assertEquals(Set.of(), marked("dimmed"));
        assertFalse(said().contains("From Offer to Home"));
    }

    @Test
    void noWayKnownIsSaid() {
        drawn(NeighboursTest.map());
        shiftClick("Home", "Closed");
        says("No way is known: from Home, no button found so far leads to Closed.");
        assertTrue(button("🧭 Go there now").isDisabled());
        assertEquals(Set.of("Home", "Closed"), marked("picked"));
    }

    /** A goal's button picked in the Goals tab: its way on the map, until a screen is picked there. */
    @Test
    void aGoalsWayIsShownUntilAScreenIsPicked() {
        drawn(NeighboursTest.map());
        shiftClick("Shop");
        ScreenGraph graph = NeighboursTest.map();
        List<ScreenGraph.Edge> steps = WayBetween.of(graph, "HOME", "OFFER").steps();
        interact(() -> map.goalWay(new GoalsViewModel.Way("HOME", "OFFER", Optional.of(steps), 0)));
        assertEquals(Set.of("Home", "Shop", "Offer"), marked("step"));
        assertEquals(Set.of(), marked("out"), "Shop is no longer picked");

        interact(() -> map.goalWay(new GoalsViewModel.Way("HOME", "CLOSED", Optional.empty(), 0)));
        assertEquals(Set.of("Home", "Closed"), marked("picked"), "no way: the two screens it is missing between");
        assertEquals(Set.of(), marked("step"));

        interact(() -> map.goalWay(new GoalsViewModel.Way(null, "OFFER", Optional.empty(), 0)));
        assertEquals(Set.of("Offer"), marked("picked"), "no first screen known");

        shiftClick("Shop");
        assertEquals(Set.of("Home", "Offer"), marked("out"));
        assertEquals(Set.of("Shop"), marked("picked"));
        interact(() -> map.goalWay(null));
        assertEquals(Set.of("Shop"), marked("picked"), "no way asked: what is picked stays");
    }

    /** The run's tab in front: a click on a card, the one picked already too, shows the screen's again. */
    @Test
    void aClickOnACardShowsTheScreensTab() {
        drawn(NeighboursTest.map());
        shiftClick("Shop");
        interact(() -> map.side().show(SidePanel.Tab.RUN));
        shiftClick("Shop", "Offer");
        assertEquals(SidePanel.Tab.SCREEN, map.side().showing());
        says("Offer");
    }

    private static UnknownScreen unknown(String from, String by) {
        return new UnknownScreen("?a", new PageUnknown(5, List.of()), from, by, 2, 1, "20261227-100000",
                "page-unknown-01.json");
    }

    /** A "?" card picked: how it was reached; its button, not marked free, is left to the user. */
    @Test
    void anUnknownScreenPickedSaysHowItWasReached() {
        drawn(NeighboursTest.map());
        interact(() -> map.unknown(List.of(unknown("SHOP", "offer"))));
        shiftClick("Not on the map yet");
        assertEquals(SidePanel.Tab.SCREEN, map.side().showing());
        says("Reached from Shop by offer.");
        assertFalse(button("🧭 Go to Shop").isDisabled());
        assertTrue(map.node().lookupAll(".button").stream()
                .noneMatch(b -> "＋ Map this screen".equals(((Labeled) b).getText())), "it is not free to press");

        interact(() -> map.unknown(List.of()));
        assertFalse(said().contains("Reached from Shop by offer."), "its card is gone, so is what the panel said");
    }

    @Test
    void anUnknownScreenBehindAFreeButtonIsMappedByIt() {
        drawn(ScreenGraph.of(Map.of("HOME", screen(Setup.named("Home").start(), click("shop").free()))));
        interact(() -> map.unknown(List.of(unknown("HOME", "shop"))));
        shiftClick("Not on the map yet");
        assertFalse(button("＋ Map this screen").isDisabled());
    }

    @Test
    void theWalkIsOffWhileARunPlays() {
        drawn(NeighboursTest.map());
        shiftClick("Home", "Offer");
        running.set(true);
        listeners.forEach(each -> each.accept(true));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(button("🧭 Go there now").isDisabled());
    }

    @Test
    void aPickedScreenThatGoesAwayClearsThePick() {
        drawn(NeighboursTest.map());
        shiftClick("Offer");
        Map<String, MapScreen> left = new LinkedHashMap<>(NeighboursTest.map().screens());
        left.remove("OFFER");
        drawn(ScreenGraph.of(left));
        assertEquals(Set.of(), marked("dimmed"));
        assertEquals(Set.of(), marked("picked"));
    }

    private StudioServices services(Path project) {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return project;
            }

            @Override
            public Runs runs() {
                return runs;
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

            @Override
            public History history() {
                return History.NONE;
            }
        };
    }
}
