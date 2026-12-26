// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The name asked of a new screen on the board's line, headless: a try's, and the map's first. */
class NameScreenTest extends BoardOnAGame {

    private static final String OK = "✓ Name it, then cut its marker";

    @Test
    void aScreenATryOpenedIsNamedBeforeItsMarkerIsCut() {
        opened();
        assertEquals("Shop", name().getText(), "named for its button until its title is read");
        assertFalse(shows("✕ Stop cutting"), texts().toString());
        press(OK);
        assertTrue(shows("✕ Stop cutting"), texts().toString());
        assertTrue(shows("60×20: Shop"), texts().toString());
    }

    @Test
    void theTitleReadIsOffered() {
        game.title = Optional.of("Gem shop");
        opened();
        until(() -> name().getText().equals("Gem shop"));
    }

    @Test
    void whatIsTypedStaysWhenTheTitleIsRead() {
        opened();
        interact(() -> name().setText("Store"));
        interact(() -> live.picked("SHOP"));
        assertEquals("Store", name().getText());
    }

    @Test
    void aBlankNameIsAskedAgain() {
        opened();
        interact(() -> name().setText(" "));
        press(OK);
        assertTrue(said.getLast().startsWith("Give it a name"), said.toString());
        assertTrue(shows(OK), texts().toString());
    }

    @Test
    void theFirstScreenOfAMapIsNamedOnTheLine() {
        graph = ScreenGraph.of(Map.of(), Map.of());
        game.shown = () -> Shown.NONE;
        press("❄ Freeze");
        until(() -> shows("The map's first screen"));
        assertEquals("", name().getText());
    }

    @Test
    void aTitleIsTheBiggestLineThatReadsAsAName() {
        assertEquals(Optional.of("Gem shop"), FrameTitle.of(List.of(line("12 345", 40, 95), line("« Gem  shop |", 30, 90),
                line("Buy now", 12, 96), line("Wclqx", 60, 20))));
        assertEquals(Optional.empty(), FrameTitle.of(List.of(line("x9", 40, 95))));
    }

    private void opened() {
        interact(() -> assertEquals(Optional.empty(), live.cutOpened("SHOP", false)));
        until(() -> shows("what does the game call it?"));
    }

    private TextField name() {
        return find(TextField.class, field -> field.getPromptText().startsWith("its name")).orElseThrow();
    }

    private static TextResult line(String text, int height, float confidence) {
        return new TextResult(text, new Rect(0, 0, 100, height), confidence, TextResult.Level.LINE);
    }
}
