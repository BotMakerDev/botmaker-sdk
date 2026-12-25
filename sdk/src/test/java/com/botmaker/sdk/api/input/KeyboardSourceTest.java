// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.input;

import com.botmaker.sdk.api.capture.Source;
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

/** {@link Keyboard} gives an emulator's or a website's keys to it, and none of them to the desktop. */
class KeyboardSourceTest {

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
    void aGivenSourceGetsTextAndOneKey() {
        Keyboard.type(source, "hello");
        Keyboard.tap(source, Key.ENTER);
        Keyboard.combo(source, Key.ENTER);
        Keyboard.combo(source.region(new Rect(1, 1, 9, 9)), Combo.of(Key.ENTER).held(Duration.ofMillis(50)));

        assertEquals(List.of("text hello", "press Enter", "press Enter", "press Enter"), source.events());
        assertDesktopGotNothing();
    }

    @Test
    void theCurrentSourceGetsTextAndOneKey() {
        Source.set(source);

        Keyboard.type("hello");
        Keyboard.tap(Key.ENTER);
        Keyboard.combo(Key.ENTER);
        Keyboard.combo(Combo.of(Key.ENTER));

        assertEquals(List.of("text hello", "press Enter", "press Enter", "press Enter"), source.events());
        assertDesktopGotNothing();
    }

    @Test
    void whatASourceCannotDoIsRefusedByName() {
        Source.set(source);

        Map<String, List<Executable>> calls = Map.of(
                "Keyboard.press", List.of(() -> Keyboard.press(Key.ENTER), () -> Keyboard.press(source, Key.ENTER)),
                "Keyboard.release", List.of(() -> Keyboard.release(Key.ENTER)),
                "Keyboard.hold", List.of(() -> Keyboard.hold(Key.ENTER, Duration.ofMillis(5))),
                "Keyboard.tap", List.of(() -> Keyboard.tap(Key.F5)),
                "Keyboard.combo", List.of(() -> Keyboard.combo(Key.CTRL, Key.C),
                        () -> Keyboard.combo(Combo.of(Key.CTRL, Key.C))));
        calls.forEach((name, forms) -> forms.forEach(form -> {
            String message = assertThrows(UnsupportedOperationException.class, form, name).getMessage();
            assertTrue(message.startsWith(name + " "), message);
        }));

        assertEquals(List.of(), source.events());
        assertDesktopGotNothing();
    }

    private void assertDesktopGotNothing() {
        assertEquals(List.of(), desktop.events.stream().filter(event -> !event.startsWith("get")).toList());
        assertEquals(List.of(), desktop.windowInput);
    }
}
