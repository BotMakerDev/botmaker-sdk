// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the game is drawn in the room its lines leave, and what the answer line under it says. Headless. */
class GameViewTest extends ApplicationTest {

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

    private AnswerLine answer;
    private GameView board;
    private Region drawn;
    private int changes;

    @Override
    public void start(Stage stage) {
        answer = new AnswerLine();
        board = new GameView(answer, () -> changes++);
        BorderPane root = new BorderPane(board.node());
        root.setBottom(answer.node());
        stage.setScene(new Scene(root, 660, 620));
        stage.show();
        stage.sizeToScene();
    }

    @Test
    void aFrameStaysWholeWhenTheLinesOverItTakeRoom() {
        interact(() -> board.cover(this::shot, false));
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

    /** The next click would land beside its button. */
    @Test
    void theGamePlayedKeepsItsSizeWhateverIsSaid() {
        interact(() -> board.cover(this::shot, true));
        WaitForAsyncUtils.waitForFxEvents();
        double alone = drawn.getPrefHeight();
        interact(() -> board.say("Shop is noted: it opens Market."));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(alone, drawn.getPrefHeight(), 0.5);
        assertEquals("Shop is noted: it opens Market.", answer.said());
    }

    @Test
    void aFramePutAsideIsKept() {
        interact(() -> board.aside(true));
        assertFalse(board.isAside(), "there is none to put aside");
        interact(() -> board.cover(this::shot, false));
        assertTrue(board.shows());
        assertTrue(board.tools().isVisible());

        interact(() -> board.aside(true));
        assertFalse(board.shows());
        assertTrue(board.isAside());
        assertFalse(board.tools().isVisible());

        interact(() -> board.aside(false));
        assertTrue(board.shows());
        assertEquals(3, changes, "each told once");
        interact(() -> board.cover(null, false));
        assertFalse(board.shows() || board.isAside());
        assertEquals(4, changes);
    }

    @Test
    void theWholeAnswerIsBehindDetails() {
        interact(() -> answer.say("Saved.", "Saved.\nThree pictures."));
        assertTrue(details().isVisible());
        interact(() -> answer.say("Saved."));
        assertFalse(details().isVisible(), "nothing more to say");
        interact(() -> answer.say(null));
        assertEquals("", answer.said());
        assertFalse(answer.node().isVisible());
    }

    private Labeled details() {
        return lookup(node -> node instanceof Labeled said && "Details".equals(said.getText())).query();
    }

    /** A game's frame, wider than tall. */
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
}
