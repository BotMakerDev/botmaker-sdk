// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.source;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.internal.capture.NamedWindow;
import com.botmaker.shared.capture.GenericWindow;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.awt.Rectangle;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What <i>Which game?</i> lists and says, headless, on windows and devices the test makes up. */
class GamePickTest extends ApplicationTest {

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

    private static final OpenGame STOPPED = new OpenGame("Pixel", "Emulator · stopped",
            CaptureSource.emulator("Pixel"), () -> null, "Stopped");

    private Stage stage;
    private volatile List<GenericWindow> open = List.of();
    private volatile List<OpenGame> devices = List.of();
    private int picks;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @AfterEach
    void listThisComputersAgain() {
        GamePick.listedBy(null);
    }

    @Test
    void theWindowsAndDevicesAreOfferedAndNoMonitor() throws Exception {
        open = List.of(window("Dungeon", "dungeon"), window("Notes", "editor"));
        devices = List.of(STOPPED);
        show();

        until("Pixel");

        assertTrue(says("Dungeon") && says("Notes") && says("Which game?"));
        assertTrue(says("Emulator · stopped") && says("Stopped"), "a stopped emulator says so");
        assertFalse(texts().stream().anyMatch(t -> t.startsWith("Monitor") || t.startsWith("Desktop")));
    }

    @Test
    void botMakersOwnWindowsAreNotOffered() {
        GenericWindow editor = window("BotMaker Blocks - PlayWalk", "studio");
        GenericWindow screens = new GenericWindow("s", "Screens", new Rectangle(0, 0, 900, 700),
                ProcessHandle.current().pid(), "studio");
        GenericWindow anotherStudios = window("Goals", "com.botmaker.studio.BotMakerStudio");

        List<OpenGame> offered = OpenGame.windows(List.of(editor, screens, anotherStudios,
                window("Dungeon", "dungeon")));

        assertEquals(List.of("Dungeon"), offered.stream().map(OpenGame::name).toList());
        assertTrue(offered.getFirst().source() instanceof NamedWindow);
    }

    @Test
    void noWindowOpenSaysSoAndLookingAgainFindsOneOpenedSince() throws Exception {
        show();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> texts().stream().anyMatch(t ->
                t.startsWith(GamePick.NONE)));

        open = List.of(window("Dungeon", "dungeon"));
        clickOn("↻ Look again");

        until("Dungeon");
        assertFalse(texts().stream().anyMatch(t -> t.startsWith(GamePick.NONE)));
        assertTrue(says(GamePick.OTHER));
    }

    @Test
    void aPickThatCannotBeWrittenSaysWhyAndPlaysNothing() throws Exception {
        open = List.of(window("Dungeon", "dungeon"));
        show();
        until("Dungeon");

        clickOn("Dungeon");

        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(0, picks);
        assertTrue(says("Dungeon"), "it can be clicked again");
    }

    private void show() {
        GamePick.listedBy(new GamePick.Games() {
            @Override
            public List<OpenGame> windows() {
                return OpenGame.windows(open).stream().map(g -> new OpenGame(g.name(), g.kind(), g.source(),
                        () -> null, g.missing())).toList();
            }

            @Override
            public List<OpenGame> devices() {
                return devices;
            }
        });
        interact(() -> {
            stage.setScene(new Scene((Parent) new GamePick(null, () -> picks++).node(), 760, 560));
            stage.show();
        });
    }

    private static GenericWindow window(String title, String windowClass) {
        return new GenericWindow(title, title, new Rectangle(0, 0, 1280, 720), 0, windowClass);
    }

    private void until(String shown) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> says(shown));
    }

    private boolean says(String text) {
        return texts().contains(text);
    }

    private List<String> texts() {
        return WaitForAsyncUtils.waitForAsyncFx(5_000, () -> stage.getScene().getRoot().lookupAll("*").stream()
                .filter(Labeled.class::isInstance).map(l -> ((Labeled) l).getText()).toList());
    }
}
