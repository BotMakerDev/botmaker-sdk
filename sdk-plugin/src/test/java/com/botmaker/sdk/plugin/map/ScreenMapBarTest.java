// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.plugin.run.SdkRuns;
import com.botmaker.sdk.plugin.source.GamePick;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 🗺 Screens' bar at the window's least width, headless: no label cut, and the rest in ⋯. */
class ScreenMapBarTest extends ApplicationTest {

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
    Path project;

    private volatile boolean running;
    private volatile OptionalLong pid = OptionalLong.empty();
    private final List<RunEntry> started = new ArrayList<>();
    private final List<Map<String, ?>> startedWith = new ArrayList<>();
    private final Runs runs = new Runs() {
        @Override
        public void start() {
        }

        @Override
        public void start(RunEntry entry, Map<String, ?> arguments) {
            started.add(entry);
            startedWith.add(Map.copyOf(arguments));
        }

        @Override
        public void stop() {
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        @Override
        public OptionalLong pid() {
            return pid;
        }

        @Override
        public AutoCloseable onStateChanged(Consumer<Boolean> listener) {
            return () -> {
            };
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
        stage.setScene(new Scene((BorderPane) map.windowNode(), ScreenMap.LEAST_WIDTH, 460));
        stage.show();
    }

    @AfterEach
    void stopTheMap() {
        // Its poll and the live board would outlive the test on the shared toolkit.
        interact(map::stop);
        GamePick.listedBy(null);
    }

    @Test
    void noBarLabelIsCut() {
        WaitForAsyncUtils.waitForFxEvents();
        Parent bar = (Parent) map.bar();
        double width = bar.getLayoutBounds().getWidth();
        List<Labeled> labeled = new ArrayList<>();
        for (Node each : bar.getChildrenUnmodifiable()) if (each instanceof Labeled one) labeled.add(one);
        assertFalse(labeled.isEmpty());
        for (Labeled one : labeled) {
            // The count beside the buttons is the one label that may give way.
            if (one.getStyleClass().contains("screen-panel-path")) continue;
            Text drawn = (Text) one.lookup(".text");
            assertEquals(one.getText(), drawn.getText(), "cut: " + one.getText());
            Bounds at = one.getBoundsInParent();
            assertTrue(at.getMaxX() <= width + 0.5, "past the window's edge: " + one.getText());
        }
    }

    private String field() {
        return ((TextField) map.runBar().lookup(".text-field")).getText();
    }

    private void waitFor(String what, BooleanSupplier met) throws TimeoutException {
        WaitForAsyncUtils.waitFor(20, TimeUnit.SECONDS, () -> {
            WaitForAsyncUtils.waitForFxEvents();
            return met.getAsBoolean();
        });
        assertTrue(met.getAsBoolean(), what);
    }

    private boolean shows(String text) {
        return ((Parent) map.runBar()).getChildrenUnmodifiable().stream()
                .anyMatch(node -> node instanceof Labeled one && one.getText().contains(text));
    }

    @Test
    void startStartsKeepExploringWithWhatIsTyped() {
        interact(() -> {
            ((TextField) map.runBar().lookup(".text-field")).setText("the shop");
            ((Parent) map.runBar()).getChildrenUnmodifiable().stream().filter(SplitMenuButton.class::isInstance)
                    .map(SplitMenuButton.class::cast).findFirst().orElseThrow().fire();
        });
        assertEquals(List.of(SdkRuns.KEEP_EXPLORING), started.stream().map(RunEntry::title).toList());
        assertEquals(List.of(Map.of("goal", "the shop")), startedWith);
        assertEquals("the shop", field());
    }

    @Test
    void whileAnExploreRunGoesTheRowIsItsTimeItsCountAndStop() throws Exception {
        Journal journal = Journal.begin(project, System.currentTimeMillis());
        journal.append(new ExploreEvent.Began(false, "", false, System.currentTimeMillis()));
        running = true;
        waitFor("the run's line", () -> shows("0 new screens"));
        assertTrue(shows("■ Stop"));
        assertFalse(shows("▶"), "nothing to start");
        assertNull(map.runBar().lookup(".text-field"));
        journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, System.currentTimeMillis()));
        running = false;
        waitFor("▶ again", () -> shows("▶"));
    }

    /** A run that starts opens its tab beside the map, once: a screen picked while it goes stays in front. */
    @Test
    void aRunThatStartsOpensItsTabOnce() throws Exception {
        assertEquals(SidePanel.Tab.SCREEN, map.side().showing());
        Journal journal = Journal.begin(project, System.currentTimeMillis());
        journal.append(new ExploreEvent.Began(false, "", false, System.currentTimeMillis()));
        running = true;
        waitFor("the run's tab", () -> map.side().showing() == SidePanel.Tab.RUN);

        interact(() -> map.side().screen("HOME"));
        journal.append(new ExploreEvent.Stopped(new Stop("unknown-1", StopKind.UNKNOWN_SCREEN, "", "", "", List.of(),
                List.of(), Map.of(), List.of(), "a screen not on the map", System.currentTimeMillis()), false,
                System.currentTimeMillis()));
        waitFor("a later read", () -> shows("on a screen not on the map yet"));
        assertEquals(SidePanel.Tab.SCREEN, map.side().showing());
    }

    /** What to map is kept for the bot: the next window opens on it, and emptied it is forgotten. */
    @Test
    void whatToMapIsKeptForTheBot() {
        start("the shop");
        again();
        assertEquals("the shop", field());
        start("");
        assertEquals(Map.of(), startedWith.getLast());
        again();
        assertEquals("", field());
    }

    private void start(String whatToMap) {
        interact(() -> {
            ((TextField) map.runBar().lookup(".text-field")).setText(whatToMap);
            ((Parent) map.runBar()).getChildrenUnmodifiable().stream().filter(SplitMenuButton.class::isInstance)
                    .map(SplitMenuButton.class::cast).findFirst().orElseThrow().fire();
        });
    }

    /** The window closed and opened anew. */
    private void again() {
        interact(() -> {
            map.stop();
            map = new ScreenMap(services(project), true);
        });
    }

    /** An older explore run was killed and wrote no end; the bot's own run going now is not it. */
    @Test
    void anOrdinaryRunIsNoExploreRun() throws Exception {
        Journal journal = Journal.begin(project, 1_000);
        journal.append(new ExploreEvent.Began(false, "", false, 1_000));
        pid = OptionalLong.of(ProcessHandle.current().pid());
        running = true;
        waitFor("▶ off", () -> ((Parent) map.runBar()).getChildrenUnmodifiable().stream()
                .anyMatch(node -> node instanceof SplitMenuButton && node.isDisable()));
        assertFalse(shows("■"));
    }

    @Test
    void overflowHoldsTheRest() {
        List<String> texts = new ArrayList<>();
        interact(() -> map.moreItems().forEach(item -> texts.add(item.getText())));
        List<String> starts = List.of("Tidy", "⛶ Full screen", "↶ Undo", "↷ Redo");
        assertEquals(starts.size(), texts.size(), texts.toString());
        for (int i = 0; i < starts.size(); i++) {
            assertTrue(texts.get(i).startsWith(starts.get(i)), texts.get(i));
        }
    }

    private StudioServices services(Path project) {
        return new StudioServices() {
            @Override
            public Runs runs() {
                return runs;
            }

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

            @Override
            public History history() {
                return History.NONE;
            }

            @Override
            public Optional<Path> stateDir() {
                return Optional.of(project.resolve("state"));
            }
        };
    }
}
