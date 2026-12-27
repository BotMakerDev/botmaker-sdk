// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A pick restyles the shot drawn, those drawn in a row of their own too, as a drawing made with that pick styles it. */
class RepickTest {

    private static final String BOX = "screen-shot-box-picked";
    private static final String INNER = "screen-inner-picked";

    @Test
    void aPickMovesTheStyleToItsBoxAndOneInARow() {
        Rectangle buy = new Rectangle();
        Rectangle sell = new Rectangle();
        ScreenCanvas.pickable(buy, "buy", BOX, "buy");
        ScreenCanvas.pickable(sell, "sell", BOX, "buy");
        StackPane first = new StackPane();
        StackPane second = new StackPane();
        ScreenCanvas.pickable(first, "first", INNER, "buy");
        ScreenCanvas.pickable(second, "second", INNER, "buy");
        // Drawn in a scroll pane on the board, which needs the toolkit these tests do not start.
        HBox row = new HBox(first, second);
        StackPane shot = new StackPane(new Pane(buy, sell, row));
        assertTrue(buy.getStyleClass().contains(BOX), "drawn picked");

        ScreenCanvas.repick(shot, "second");
        assertFalse(buy.getStyleClass().contains(BOX));
        assertFalse(sell.getStyleClass().contains(BOX));
        assertTrue(second.getStyleClass().contains(INNER), "one in a row is reached");

        ScreenCanvas.repick(shot, "sell");
        ScreenCanvas.repick(shot, "sell");
        assertEquals(1, sell.getStyleClass().stream().filter(BOX::equals).count(), "picked twice, styled once");
        assertFalse(second.getStyleClass().contains(INNER));

        ScreenCanvas.repick(shot, null);
        assertFalse(sell.getStyleClass().contains(BOX), "none picked");
    }
}
