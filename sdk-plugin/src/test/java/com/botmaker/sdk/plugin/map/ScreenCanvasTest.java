// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.State;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The poll's check of the files drawn answers for the cards and looks as they were when it was asked. */
class ScreenCanvasTest extends ApplicationTest {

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
    Path resources;
    private ScreenCanvas canvas;

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new StackPane(), 200, 100));
        stage.show();
    }

    private void shot(String name, long at) throws IOException {
        Path file = resources.resolve(name);
        ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        Files.setLastModifiedTime(file, FileTime.fromMillis(at));
    }

    private static Card home(Map<String, String> shots) {
        return new Card("HOME", "Home", null, State.OWES, "", "", false, true, null, ScreenGraph.Presence.ALWAYS, 0, 0,
                "", null, shots);
    }

    private void drawn() throws IOException {
        shot("plain.png", 1_000_000);
        shot("snow.png", 2_000_000);
        interact(() -> {
            canvas = new ScreenCanvas(resources, id -> 1);
            canvas.show(List.of(home(Map.of("", "plain.png", "Snow", "snow.png"))), List.of(), "HOME");
        });
    }

    @Test
    void aCheckAnswersForTheLookPickedWhenItWasAsked() throws IOException {
        drawn();
        BooleanSupplier check = canvas.filesCheck();
        LongSupplier shot = canvas.shotCheck("HOME");
        interact(() -> canvas.look("HOME", "Snow"));
        assertFalse(check.getAsBoolean(), "the plain shot is as it was drawn");
        assertEquals(1_000_000, shot.getAsLong());
        assertEquals(2_000_000, canvas.shotTime("HOME"), "asked again, it is the look's");
    }

    @Test
    void aCheckAnswersForTheCardsShownWhenItWasAsked() throws IOException {
        drawn();
        BooleanSupplier check = canvas.filesCheck();
        interact(() -> canvas.show(List.of(), List.of(), null));
        assertFalse(check.getAsBoolean());
    }

    @Test
    void aShotTakenAgainIsSeen() throws IOException {
        drawn();
        BooleanSupplier check = canvas.filesCheck();
        shot("plain.png", 3_000_000);
        assertTrue(check.getAsBoolean());
    }
}
