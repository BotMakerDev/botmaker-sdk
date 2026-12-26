// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.capture.Place;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.control.MenuButton;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The place pill's menu: opened at once, its places read off the FX thread. */
class PlaceEditorsTest extends ApplicationTest {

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

    private MenuButton pill;

    @Override
    public void start(Stage stage) {}

    private void open(Supplier<List<Place>> places) {
        interact(() -> {
            if (pill == null) {
                pill = PlaceEditors.place(TestContexts.typedSlot(Place.class, "Place.android(\"\")"), places);
            }
            pill.getOnShowing().handle(new Event(Event.ANY));
        });
    }

    private List<String> items() {
        return pill.getItems().stream().map(item -> item.getText()).toList();
    }

    private void waitForItem(String text) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            WaitForAsyncUtils.waitForFxEvents();
            return items().stream().anyMatch(item -> item.contains(text));
        });
    }

    @Test
    void thePlacesAreReadOffTheFxThread() throws Exception {
        AtomicBoolean onFx = new AtomicBoolean();
        open(() -> {
            onFx.set(Platform.isFxApplicationThread());
            return List.of(Place.android("Pixel 9"));
        });
        waitForItem("Pixel 9");
        assertFalse(onFx.get(), "the menu waits for the PC to be read");
        assertEquals(2, items().size(), items().toString());
    }

    @Test
    void aReadThatFailsIsSaidInTheMenu() throws Exception {
        open(() -> {
            throw new IllegalStateException("no emulator answers");
        });
        waitForItem("no emulator answers");
        assertTrue(pill.getItems().getLast().isDisable());
        assertEquals(2, items().size(), items().toString());
    }

    @Test
    void aMenuOpenedAgainTakesItsOwnReadOnly() throws Exception {
        CountDownLatch slow = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        Supplier<List<Place>> places = () -> {
            if (!first.getAndSet(false)) return List.of(Place.android("Pixel 9"));
            try {
                slow.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return List.of(Place.android("Pixel 8"));
        };
        open(places);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !first.get());
        open(places);
        waitForItem("Pixel 9");
        slow.countDown();
        Thread.sleep(200);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(2, items().size(), items().toString());
    }
}
