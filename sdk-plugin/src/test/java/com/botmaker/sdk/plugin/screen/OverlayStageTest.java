// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.screen;

import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How long an overlay goes on asking to be raised above a fullscreen window. */
class OverlayStageTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed. The first window class to
        // run starts it for them all, so each starts it this way: after TestScreen's start the map's clicks do nothing.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    /** Two of the timer's turns, and some room. */
    private static final long TWO_TURNS_MS = 1_800;

    private Stage overlay;

    @Override
    public void start(Stage stage) {
        overlay = stage;
        overlay.setScene(new Scene(new Pane(), 20, 20));
        overlay.show();
    }

    @Test
    void anOverlayShownAgainIsRaisedAgain() throws InterruptedException {
        AtomicInteger asked = new AtomicInteger();
        interact(() -> OverlayStage.promoteAboveFullscreen(overlay, () -> {
            asked.incrementAndGet();
            return false;
        }));
        try {
            assertTrue(askedWithin(asked) > 0, "while shown");
            interact(overlay::hide);
            assertEquals(0, askedWithin(asked), "while hidden");
            interact(overlay::show);
            assertTrue(askedAgain(asked), "once shown again, more than the once of showing it");
        } finally {
            interact(overlay::hide);
        }
    }

    /** Whether it is asked twice more, waiting far longer than two turns take on a busy machine. */
    private static boolean askedAgain(AtomicInteger asked) throws InterruptedException {
        int before = asked.get();
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (asked.get() < before + 2 && System.nanoTime() < until) Thread.sleep(50);
        return asked.get() >= before + 2;
    }

    private static int askedWithin(AtomicInteger asked) throws InterruptedException {
        asked.set(0);
        Thread.sleep(TWO_TURNS_MS);
        return asked.get();
    }
}
