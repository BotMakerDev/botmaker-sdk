// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the board draws a shot in the room its lines leave, and its title. Headless. */
class ScreenBoardTest extends ApplicationTest {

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

    private ScreenBoard board;
    private Region drawn;

    @Override
    public void start(Stage stage) {
        board = new ScreenBoard();
        stage.setScene(new Scene((Parent) board.node(), 660, 620));
        stage.show();
        stage.sizeToScene();
    }

    @Test
    void theShotStaysWholeWhenTheLinesOverItTakeRoom() {
        interact(() -> board.show("HOME", "Home", "home", width -> Optional.of(shot(width))));
        WaitForAsyncUtils.waitForFxEvents();
        double alone = drawn.getPrefHeight();
        Region tall = new Region();
        tall.setMinSize(600, 200);
        interact(() -> board.line(tall));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(drawn.getPrefHeight() < alone, "drawn again");
        assertWhole();
        interact(() -> board.line());
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(alone, drawn.getPrefHeight(), 1, "as large as before once the room is back");
    }

    @Test
    void theHintNeverHidesTheScreensName() {
        interact(() -> board.show("HOME", "The treasury", "home", width -> Optional.of(shot(width))));
        WaitForAsyncUtils.waitForFxEvents();
        Label title = label("The treasury");
        assertTrue(title.getWidth() >= title.prefWidth(-1) - 1, title.getWidth() + " of " + title.prefWidth(-1));
        assertTrue(label("Click a button").isVisible());
    }

    @Test
    void withNoScreenThereIsNoBoxToClick() {
        interact(() -> board.none("The game's first screen", "Nothing is on the map yet."));
        assertFalse(label("Click a button").isVisible());
    }

    /** The next click would land beside its button. */
    @Test
    void theGamePlayedKeepsItsSizeWhateverIsSaid() {
        interact(() -> board.cover(this::shot, true));
        WaitForAsyncUtils.waitForFxEvents();
        double alone = drawn.getPrefHeight();
        interact(() -> {
            board.say("Shop is noted: it opens Market.");
            board.legend(new Label("Markers"));
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(alone, drawn.getPrefHeight(), 0.5);
        assertTrue(label("Shop is noted").isVisible());
    }

    /** A game's shot, wider than tall. */
    private Region shot(double width) {
        drawn = new Region();
        drawn.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        drawn.setPrefSize(width, width * 0.72);
        return drawn;
    }

    private void assertWhole() {
        ScrollPane view = lookup(node -> node instanceof ScrollPane pane && pane.getContent() == drawn.getParent())
                .query();
        assertTrue(drawn.getPrefHeight() <= view.getViewportBounds().getHeight(),
                drawn.getPrefHeight() + " in " + view.getViewportBounds());
    }

    private Label label(String start) {
        Node found = lookup(node -> node instanceof Label label && label.getText() != null
                && label.getText().startsWith(start)).query();
        return (Label) found;
    }
}
