// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.input;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.internal.capture.Window;
import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.shared.capture.NativeController;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.session.PrivateSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The assistant's hands leave no key down, however a press ends. */
class HandsTest {

    private static final String CTRL = String.valueOf(Key.CTRL.nativeCode());
    private static final String S = String.valueOf(Key.S.nativeCode());
    /** A hold no pause can be made of: it throws once the keys are down. */
    private static final Combo UNHOLDABLE = Combo.of(Key.CTRL, Key.S).held(Duration.ofSeconds(Long.MAX_VALUE));
    private static final List<String> DOWN_AND_UP = List.of("keyDown(" + CTRL + ")", "keyDown(" + S + ")",
            "keyUp(" + S + ")", "keyUp(" + CTRL + ")");

    private final RecordingNativeController controller = new RecordingNativeController();

    @AfterEach
    void detach() {
        NativeControllerFactory.setForTesting(null);
    }

    /** A private display with no window attached, its input {@code controller}'s. */
    private static Hands onDisplay(NativeController controller) {
        return new Hands.InSession((PrivateSession) Proxy.newProxyInstance(HandsTest.class.getClassLoader(),
                new Class<?>[]{PrivateSession.class},
                (self, method, args) -> method.getName().equals("controller") ? controller : null), null);
    }

    @Test
    void aHoldThatThrowsLeavesNoKeyDownOnThePrivateDisplay() {
        assertThrows(ArithmeticException.class, () -> onDisplay(controller).keys(UNHOLDABLE));

        assertEquals(DOWN_AND_UP, controller.events);
    }

    @Test
    void aHoldThatThrowsLeavesNoKeyDownOnTheDesktop() {
        NativeControllerFactory.setForTesting(controller);

        assertThrows(ArithmeticException.class, () -> new Hands.OnDesktop(new Point(0, 0)).keys(UNHOLDABLE));

        assertEquals(DOWN_AND_UP, controller.events);
    }

    @Test
    void aKeyThatFailsToGoDownLetsTheOthersGo() {
        RecordingNativeController failing = new RecordingNativeController() {
            @Override
            public void keyDown(int nativeKeyCode) {
                super.keyDown(nativeKeyCode);
                if (nativeKeyCode == Key.S.nativeCode()) throw new IllegalStateException("the display is gone");
            }
        };

        assertThrows(IllegalStateException.class, () -> onDisplay(failing).keys(Combo.of(Key.CTRL, Key.S)));

        assertEquals(DOWN_AND_UP, failing.events);
    }

    @Test
    void aWindowIsClickedWithoutTheUsersPointer() {
        NativeControllerFactory.setForTesting(controller);
        Hands window = new Hands.InWindow(Window.all().getFirst());
        controller.events.clear();

        window.click(30, 40);
        window.press(50, 60, Gesture.CLICK, 0);

        assertEquals(List.of("postLeftClick(30,40)", "postLeftClick(50,60)"), controller.events);
    }

    @Test
    void aWindowTakesNothingButClicks() {
        NativeControllerFactory.setForTesting(controller);
        Hands window = new Hands.InWindow(Window.all().getFirst());
        controller.events.clear();

        assertThrows(UnsupportedOperationException.class, () -> window.keys(Combo.of(Key.S)));
        assertThrows(UnsupportedOperationException.class, () -> window.text("gold"));
        assertThrows(UnsupportedOperationException.class, () -> window.scroll(1, 1, 1));
        assertThrows(UnsupportedOperationException.class, () -> window.drag(1, 1, 9, 9, 100));

        assertEquals(List.of(), controller.events);
    }
}
