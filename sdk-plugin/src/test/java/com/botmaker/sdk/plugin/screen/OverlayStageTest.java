// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.screen;

import com.botmaker.plugin.toolkit.testing.TestScreen;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How long an overlay goes on asking to be raised above a fullscreen window. */
class OverlayStageTest {

    /** Two of the timer's turns, and some room. */
    private static final long TWO_TURNS_MS = 1_800;

    @Test
    void anOverlayShownAgainIsRaisedAgain() throws InterruptedException {
        AtomicInteger asked = new AtomicInteger();
        Stage stage = TestScreen.onFx(() -> {
            Stage overlay = new Stage();
            overlay.setScene(new Scene(new Pane(), 20, 20));
            overlay.show();
            OverlayStage.promoteAboveFullscreen(overlay, () -> {
                asked.incrementAndGet();
                return false;
            });
            return overlay;
        });
        try {
            assertTrue(askedWithin(asked) > 0, "while shown");
            hide(stage);
            assertEquals(0, askedWithin(asked), "while hidden");
            TestScreen.onFx(() -> {
                stage.show();
                return null;
            });
            assertTrue(askedAgain(asked), "once shown again, more than the once of showing it");
        } finally {
            hide(stage);
        }
    }

    /** Whether it is asked twice more, waiting far longer than two turns take on a busy machine. */
    private static boolean askedAgain(AtomicInteger asked) throws InterruptedException {
        int before = asked.get();
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (asked.get() < before + 2 && System.nanoTime() < until) Thread.sleep(50);
        return asked.get() >= before + 2;
    }

    private static void hide(Stage stage) {
        TestScreen.onFx(() -> {
            stage.hide();
            return null;
        });
    }

    private static int askedWithin(AtomicInteger asked) throws InterruptedException {
        asked.set(0);
        Thread.sleep(TWO_TURNS_MS);
        return asked.get();
    }
}
