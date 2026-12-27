// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.SpelledValues;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.source.GamePick;
import com.botmaker.sdk.plugin.source.OpenGame;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The 🗺 Screens window hidden and shown again, as Studio does with a bot's windows when another bot comes forward. */
class ScreenMapTest extends ApplicationTest {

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

    /** What an empty map lists: this computer's windows and devices are not looked at. */
    static final GamePick.Games NO_GAME = new GamePick.Games() {
        @Override
        public List<OpenGame> windows() {
            return List.of();
        }

        @Override
        public List<OpenGame> devices() {
            return List.of();
        }
    };

    @TempDir
    Path project;

    /** The project the host answers: another bot's while this one is left. */
    private volatile Path current;
    private final Values values = new Values();
    private final AtomicInteger listening = new AtomicInteger();
    private StudioServices services;
    private Stage window;

    @BeforeEach
    void openTheWindow() throws Exception {
        current = project;
        GamePick.listedBy(NO_GAME);
        services = services();
        java("HOME");
        window = open();
        until(() -> says("1 screen,"));
    }

    @AfterEach
    void closeTheWindows() {
        interact(() -> {
            current = project;
            ScreenMap.letGoAll();
            windows().forEach(Stage::hide);
        });
        ScreenMapRead.forget();
        GamePick.listedBy(null);
    }

    @Test
    void shownAgainTheMapHasWhatChangedMeanwhile() throws Exception {
        interact(window::hide);
        java("HOME", "SHOP");
        interact(window::show);

        until(() -> says("2 screens,"));

        java("HOME", "SHOP", "GUILD");
        until(() -> says("3 screens,"));
    }

    @Test
    void hiddenItReadsNothingAndAnotherBotOpenDoesNotEndIt() throws Exception {
        assertTrue(listening.get() > 0, "shown, it listens to the history");
        interact(window::hide);
        assertEquals(0, listening.get(), "hidden, it listens to nothing");
        current = project.resolve("other");
        WaitForAsyncUtils.waitForFxEvents();
        int reads = values.reads.get();
        // Past a poll of a map shown.
        Thread.sleep((long) ScreenMap.POLL.toMillis() + 500);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(reads, values.reads.get(), "hidden, it reads nothing");

        current = project;
        java("HOME", "SHOP");
        interact(window::show);
        until(() -> says("2 screens,"));
        assertTrue(listening.get() > 0);
    }

    /** Play pressed beside the graph: the game is played on a screen's board, which the graph has none of. */
    @Test
    void playFromTheGraphOpensABoard() throws Exception {
        assertEquals("Graph", front());

        clickOn("▶ Play the game");

        until(() -> front().equalsIgnoreCase("HOME"));
    }

    /** A bot with no screen: a tab to make the first one in, which its own takes the place of, renamed too. */
    @Test
    void anEmptyMapOpensOnItsFirstScreensTab() throws Exception {
        interact(() -> {
            values.screens.clear();
            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            window.hide();
        });
        java();
        window = open();
        until(() -> tabs().equals(List.of("Graph", "First screen")));
        assertEquals("First screen", front());
        assertTrue(says(GamePick.QUESTION), "it asks which game to play");
        Labeled freeze = window.getScene().getRoot().lookupAll(".button").stream().filter(Labeled.class::isInstance)
                .map(Labeled.class::cast).filter(b -> b.getText() != null && b.getText().startsWith("❄")
                        && MapGuide.FREEZE.equals(b.getTooltip() == null ? null : b.getTooltip().getText()))
                .findFirst().orElseThrow();
        // As during a grab, which leaving the board drops, as it stops the game being played.
        interact(() -> freeze.setDisable(true));

        java("HOME");
        until(() -> tabs().equals(List.of("Graph", "HOME")));
        assertEquals("HOME", front());
        assertFalse(says(GamePick.QUESTION), "a map with a screen does not ask");
        assertTrue(freeze.isDisable(), "the first screen's own tab took the place of the one it was made in, and the "
                + "board was never left");

        values.screens.remove("HOME");
        java("TOWN");
        until(() -> tabs().equals(List.of("Graph", "TOWN")));
        assertEquals("TOWN", front());
    }

    @Test
    void theWindowOfItsProjectStaysTheSameUntilItIsClosed() {
        interact(window::hide);
        interact(window::show);
        interact(() -> ScreenMap.open(services, null));
        assertEquals(List.of(window), windows(), "shown again, it is still its project's window");

        interact(() -> {
            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            window.hide();
        });
        assertEquals(0, listening.get(), "closed, it listens to nothing");
        Stage next = open();
        assertNotSame(window, next, "closed, another one opens");
    }

    @Test
    void aWindowTheHostClosedIsReplacedByTheOneItReopens() {
        interact(window::hide);

        interact(() -> assertTrue(ScreenMap.reopen("screens GOALS", services)));

        assertEquals(1, windows().size());
        assertNotSame(window, windows().getFirst(), "a view the rail no longer has opens on the map");
        Stage reopened = windows().getFirst();
        interact(() -> assertTrue(ScreenMap.reopen("screens MAP", services)));
        assertSame(reopened, windows().getFirst(), "one that shows is left as it is");
    }

    private Stage open() {
        interact(() -> ScreenMap.open(services, null));
        return windows().getFirst();
    }

    /** The Screens windows showing. */
    private static List<Stage> windows() {
        return List.copyOf(Window.getWindows()).stream().filter(Stage.class::isInstance).map(Stage.class::cast)
                .filter(s -> "Screens".equals(s.getTitle())).toList();
    }

    /** The names of the middle's tabs, in order. */
    private List<String> tabs() {
        return middle().getTabs().stream().map(Tab::getText).toList();
    }

    private String front() {
        return middle().getSelectionModel().getSelectedItem().getText();
    }

    private TabPane middle() {
        return window.getScene().getRoot().lookupAll(".tab-pane").stream().filter(TabPane.class::isInstance)
                .map(TabPane.class::cast).filter(pane -> pane.getTabs().stream()
                        .anyMatch(tab -> "Graph".equals(tab.getText()))).findFirst().orElseThrow();
    }

    /** Whether the map's summary starts with {@code words}. */
    private boolean says(String words) {
        return window.getScene().getRoot().lookupAll(".label").stream().filter(Labeled.class::isInstance)
                .map(Labeled.class::cast).anyMatch(l -> l.getText() != null && l.getText().startsWith(words));
    }

    private static void until(Callable<Boolean> met) throws TimeoutException {
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> WaitForAsyncUtils.asyncFx(met).get());
    }

    /** The bot's Java with the screens {@code constants}: its file, and what the host reads in it. */
    private void java(String... constants) throws IOException {
        for (String constant : constants) {
            values.screens.put(constant, TestContexts.row(Object.class, "").withValue(Setup.named(constant)));
        }
        Path file = project.resolve("src/main/java/com/bot/plugins/sdk/Screens.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "class Screens { /* " + String.join(" ", constants) + " */ }");
    }

    /** A host whose map has a setup a screen, counting the reads of it. */
    private static final class Values extends SpelledValues {
        final Map<String, TestContexts.Recording> screens = new ConcurrentHashMap<>();
        final AtomicInteger reads = new AtomicInteger();

        @Override
        public List<String> ids() {
            return List.of();
        }

        @Override
        public Optional<ValueContext> open(String id) {
            return Optional.empty();
        }

        @Override
        public List<String> groups(String id) {
            if (!id.equals(SdkValues.SCREEN_MAP.id())) return List.of();
            reads.incrementAndGet();
            return List.copyOf(screens.keySet());
        }

        @Override
        public List<String> members(String id) {
            return groups(id);
        }

        @Override
        public Optional<ValueContext> open(String id, String member) {
            return id.equals(SdkValues.SCREEN_MAP.id()) ? Optional.ofNullable(screens.get(member)) : Optional.empty();
        }
    }

    private StudioServices services() {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return current;
            }

            @Override
            public Path resourcesDir() {
                return project;
            }

            @Override
            public Theme theme() {
                return Theme.PLAIN;
            }

            @Override
            public Dialogs dialogs() {
                return Dialogs.NONE;
            }

            @Override
            public SpelledValues pluginValues() {
                return values;
            }

            @Override
            public History history() {
                return new Listened();
            }
        };
    }

    /** No history, counting who listens to it from the map. */
    private final class Listened implements History {
        @Override public boolean canUndo() { return false; }
        @Override public boolean canRedo() { return false; }
        @Override public String undoLabel() { return ""; }
        @Override public String redoLabel() { return ""; }
        @Override public void undo() { }
        @Override public void redo() { }

        @Override
        public AutoCloseable onChanged(Runnable listener) {
            // The read kept of the map listens for as long as it is kept: not the window's.
            if (!listener.getClass().getName().contains("ScreenMap$$")) return () -> { };
            listening.incrementAndGet();
            return listening::decrementAndGet;
        }

        @Override
        public void batch(String label, Runnable writes) {
            writes.run();
        }
    }
}
