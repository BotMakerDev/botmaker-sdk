// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.Shown;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A frozen frame is of one screen, headless: which one, whose cuts it takes, and what puts it away. */
class FrameScreenTest extends BoardOnAGame {

    @Test
    void theFramesScreenIsPicked() {
        freeze();
        assertEquals(List.of("HOME"), selected);
    }

    @Test
    void anotherScreenPickedPutsTheFrameAway() {
        freeze();
        interact(() -> live.picked("SHOP"));
        assertFalse(shows("❄ Frozen"), texts().toString());
    }

    @Test
    void cuttingWithNothingDrawnEndsWhenAnotherScreenIsPicked() {
        freeze();
        press("✂ Cut");
        interact(() -> live.picked("SHOP"));
        assertFalse(shows("✕ Stop cutting"), texts().toString());
        assertFalse(shows("❄ Frozen"), texts().toString());
    }

    @Test
    void theCutsDrawnStayWhenAnotherScreenIsPicked() {
        freeze();
        cutABox();
        interact(() -> live.picked("SHOP"));
        theCutIsKept();
        interact(() -> live.cut("SHOP", true));
        assertTrue(said.getLast().contains("Home"), said.toString());
        theCutIsKept();
    }

    @Test
    void aScreenIsNotCutOnAnotherOnesFrame() {
        freeze();
        interact(() -> live.cut("SHOP", true));
        assertTrue(shows("60×20: Shop"), texts().toString());
        assertTrue(shows("✕ Stop cutting"), texts().toString());
    }

    @Test
    void theFrameOfAScreenOwingItsMarkerCutsThatMarker() {
        game.shown = () -> Shown.NONE;
        interact(() -> live.picked("SHOP"));
        press("❄ Freeze");
        until(() -> shows("This is Shop: cut its marker"));
        assertFalse(shows("no screen of the map"), texts().toString());
        press("This is Shop: cut its marker");
        assertTrue(shows("40×30: Shop"), texts().toString());
        assertTrue(shows("✕ Stop cutting"), texts().toString());
    }

    @Test
    void aFrameOfNoScreenOffersANewOne() {
        game.shown = () -> Shown.NONE;
        interact(() -> live.picked("HOME"));
        press("❄ Freeze");
        until(() -> shows("New screen…"));
        assertFalse(shows("cut its marker, a"), texts().toString());
    }

    @Test
    void cuttingSaysWhatToDrag() {
        freeze();
        press("✂ Cut");
        assertTrue(shows("drag a box"), texts().toString());
        assertFalse(visible("Click a box: go where it leads"), "the shot's hint is not the frame's");
    }

    @Test
    void aGameWithNoTreeKeepsTheBoardWhole() {
        game.readsTree = false;
        freeze();
        assertFalse(shows("No tree here"), texts().toString());
    }

    /** The window is every test class's: the width a test here gave it does not stay. */
    @AfterEach
    void windowFitsItsSceneAgain() {
        interact(() -> ((Stage) board.node().getScene().getWindow()).sizeToScene());
    }

    @Test
    void noButtonOfTheLineIsCutOnANarrowBoard() {
        interact(() -> board.node().getScene().getWindow().setWidth(560));
        freeze();
        press("✂ Cut");
        WaitForAsyncUtils.waitForFxEvents();
        nodes().filter(Button.class::isInstance).map(Button.class::cast).filter(FrameScreenTest::isSeen).forEach(button ->
                assertEquals(button.getText(), ((Text) button.lookup(".text")).getText(), "cut: " + button.getText()));
    }

    /** Whether nothing hides {@code node}, itself or what holds it. */
    private static boolean isSeen(Node node) {
        for (Node at = node; at != null; at = at.getParent()) if (!at.isVisible()) return false;
        return true;
    }
}
