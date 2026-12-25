// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.input;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.shared.capture.NativeControllerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link Mouse} acts on the source it is given, or the current one, and on the desktop only when that is there. */
class MouseSourceTest {

    private static final Point A = new Point(10, 20);
    private static final Point B = new Point(30, 40);

    private final RecordingOwnSource source = RecordingOwnSource.emulator();
    private RecordingNativeController desktop;

    @BeforeEach
    void setUp() {
        desktop = new RecordingNativeController();
        NativeControllerFactory.setForTesting(desktop);
    }

    @AfterEach
    void tearDown() {
        Source.set(null);
        NativeControllerFactory.setForTesting(null);
    }

    @Test
    void aGivenSourceGetsItsGestures() {
        Mouse.click(source, 10, 20);
        Mouse.doubleClick(source, 1, 2);
        Mouse.drag(source, A, B, 300);

        assertEquals(List.of("click 10,20", "click 1,2", "click 1,2", "drag 10,20 30,40 300"), source.events());
        assertDesktopGotNothing();
    }

    @Test
    void theCurrentSourceGetsTheOthers() {
        Source.set(source);

        Mouse.click(A);
        Mouse.click(3, 4);
        Mouse.doubleClick(B);
        Mouse.drag(A, B);
        Mouse.hold(MouseButton.LEFT, A, Duration.ofMillis(500));
        Mouse.scrollDown(2);

        assertEquals(List.of("click 10,20", "click 3,4", "click 30,40", "click 30,40", "drag 10,20 30,40 0",
                "drag 10,20 10,20 500", "scroll 100,50 -2"), source.events());
        assertDesktopGotNothing();
    }

    @Test
    void aRegionOfASourceIsThatSource() {
        CaptureSource region = source.region(new Rect(5, 6, 50, 40));

        Mouse.click(region, 1, 1);
        assertRefused("Mouse.rightClick", () -> Mouse.rightClick(region, 1, 1));

        assertEquals(List.of("click 6,7"), source.events());
        assertDesktopGotNothing();
    }

    @Test
    void whatASourceCannotDoIsRefusedByName() {
        Source.set(source);

        Map<String, List<Executable>> calls = Map.of(
                "Mouse.move", List.of(() -> Mouse.move(A), () -> Mouse.move(1, 2)),
                "Mouse.down", List.of(() -> Mouse.down(MouseButton.LEFT), () -> Mouse.down(MouseButton.LEFT, A)),
                "Mouse.up", List.of(() -> Mouse.up(MouseButton.LEFT)),
                "Mouse.hold", List.of(() -> Mouse.hold(MouseButton.RIGHT, A, Duration.ofMillis(5))),
                "Mouse.rightClick", List.of(() -> Mouse.rightClick(A), () -> Mouse.rightClick(source, 1, 2)),
                "Mouse.middleClick", List.of(() -> Mouse.middleClick(A), () -> Mouse.middleClick(source, 1, 2)));
        calls.forEach((name, forms) -> forms.forEach(form -> assertRefused(name, form)));

        assertEquals(List.of(), source.events());
        assertDesktopGotNothing();
    }

    @Test
    void aWebsiteIsNeitherDraggedNorDoubleClicked() {
        RecordingOwnSource website = RecordingOwnSource.website();

        assertRefused("Mouse.drag", () -> Mouse.drag(website, A, B, 100));
        assertRefused("Mouse.doubleClick", () -> Mouse.doubleClick(website, 1, 2));

        assertEquals(List.of(), website.events());
        assertDesktopGotNothing();
    }

    @Test
    void aClosedWindowIsNotClicked() {
        CaptureSource closed = CaptureSource.window("nothing.exe", "");

        for (CaptureSource window : List.of(closed, closed.region(new Rect(1, 1, 10, 10)))) {
            for (Executable call : List.<Executable>of(
                    () -> Mouse.click(window, 5, 5), () -> Mouse.doubleClick(window, 5, 5),
                    () -> Mouse.rightClick(window, 5, 5), () -> Mouse.drag(window, A, B, 0))) {
                assertEquals("The window is not open.", assertThrows(IllegalStateException.class, call).getMessage());
            }
        }

        assertDesktopGotNothing();
    }

    @Test
    void anOpenWindowIsClickedFromItsCorner() {
        Mouse.click(CaptureSource.window("testgame.exe", ""), 5, 6);

        assertTrue(desktop.events.stream().anyMatch(event -> event.contains("105,56")), desktop.events::toString);
    }

    @Test
    void aDragWithAPointMissingDoesNothing() {
        Mouse.drag(null, B);
        Mouse.drag(A, null, 50);
        Mouse.drag(source, null, B, 50);

        assertEquals(List.of(), source.events());
        assertDesktopGotNothing();
    }

    @Test
    void aDragThatFailsLetsTheButtonGo() {
        RecordingNativeController failing = new RecordingNativeController() {
            @Override
            public void mouseMove(int x, int y) {
                super.mouseMove(x, y);
                if (x == B.x()) throw new IllegalStateException("no pointer");
            }
        };
        NativeControllerFactory.setForTesting(failing);

        assertThrows(IllegalStateException.class, () -> Mouse.drag(A, B));

        assertEquals(List.of("mouseMove(10,20)", "mouseButton(1,true)", "mouseMove(30,40)", "mouseButton(1,false)"),
                failing.events);
    }

    private void assertRefused(String name, Executable call) {
        String message = assertThrows(UnsupportedOperationException.class, call, name).getMessage();
        assertTrue(message.startsWith(name + " "), message);
    }

    /** Nothing pressed, moved or turned; looking for a window is no input. */
    private void assertDesktopGotNothing() {
        assertEquals(List.of(), desktop.events.stream().filter(event -> !event.startsWith("get")).toList());
        assertEquals(List.of(), desktop.windowInput);
    }
}
