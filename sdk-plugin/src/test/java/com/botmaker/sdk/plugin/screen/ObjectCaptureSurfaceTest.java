// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.screen;

import com.botmaker.plugin.toolkit.testing.TestScreen;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When the object drawn on the capture surface can be taken. */
class ObjectCaptureSurfaceTest extends ApplicationTest {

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

    @Override
    public void start(Stage stage) {}

    @Test
    void nothingIsCapturedWhileAStrokeIsBeingSolved() throws InterruptedException {
        AtomicInteger captured = new AtomicInteger();
        ObjectCaptureSurface surface = TestScreen.onFx(() -> ObjectCaptureSurface.open(
                new EditorFrame(scene(), "test", new Rectangle(0, 0, 200, 160), false),
                cut -> captured.incrementAndGet(), () -> {}));
        try {
            TestScreen.onFx(() -> {
                drag(48, 38, 142, 122);
                return null;
            });
            assertTrue(enabledWithin(20_000), "the box is solved, so its object can be taken");
            TestScreen.onFx(() -> {
                drag(70, 60, 80, 70);
                assertTrue(capture().isDisabled(), "the stroke is not in the object yet");
                capture().fire();
                return null;
            });
            assertEquals(0, captured.get());
            assertTrue(enabledWithin(20_000), "the stroke is solved");
            TestScreen.onFx(() -> {
                capture().fire();
                return null;
            });
            assertEquals(1, captured.get());
        } finally {
            TestScreen.onFx(() -> {
                surface.close();
                return null;
            });
        }
        assertFalse(TestScreen.onFx(() -> shown(Button.class).isPresent()));
    }

    /** Noise with a plain textured rectangle in it: what a rough box around it cuts out. */
    private static BufferedImage scene() {
        BufferedImage image = new BufferedImage(200, 160, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(11);
        for (int y = 0; y < 160; y++) {
            for (int x = 0; x < 200; x++) image.setRGB(x, y, random.nextInt(0xFFFFFF));
        }
        for (int y = 50; y < 110; y++) {
            for (int x = 60; x < 130; x++) image.setRGB(x, y, ((x + y) % 8 < 4) ? 0x808080 : 0x888888);
        }
        return image;
    }

    private static boolean enabledWithin(long ms) throws InterruptedException {
        long deadline = System.nanoTime() + ms * 1_000_000;
        while (System.nanoTime() < deadline) {
            if (TestScreen.onFx(() -> !capture().isDisabled())) return true;
            Thread.sleep(20);
        }
        return false;
    }

    private static void drag(double fromX, double fromY, double toX, double toY) {
        Node image = shown(ImageView.class).orElseThrow();
        mouse(image, MouseEvent.MOUSE_PRESSED, fromX, fromY);
        mouse(image, MouseEvent.MOUSE_DRAGGED, toX, toY);
        mouse(image, MouseEvent.MOUSE_RELEASED, toX, toY);
    }

    private static void mouse(Node on, EventType<MouseEvent> type, double x, double y) {
        Event.fireEvent(on, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1, false, false, false, false,
                true, false, false, false, false, false, null));
    }

    private static Button capture() {
        return nodes().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getText().contains("Capture")).findFirst().orElseThrow();
    }

    /** The first node of {@code type} shown: of the images, the frame itself, which is under the others. */
    private static <T extends Node> Optional<T> shown(Class<T> type) {
        return nodes().filter(type::isInstance).map(type::cast).findFirst();
    }

    private static Stream<Node> nodes() {
        return Window.getWindows().stream().flatMap(window -> under(window.getScene().getRoot()));
    }

    private static Stream<Node> under(Node node) {
        return Stream.concat(Stream.of(node), node instanceof Parent parent
                ? parent.getChildrenUnmodifiable().stream().flatMap(ObjectCaptureSurfaceTest::under) : Stream.empty());
    }
}
