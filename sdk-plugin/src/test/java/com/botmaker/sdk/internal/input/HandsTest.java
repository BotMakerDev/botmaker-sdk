// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.input;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.internal.capture.Window;
import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.shared.capture.GenericWindow;
import com.botmaker.shared.capture.NativeController;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.session.PrivateSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    /** A finger is all a phone takes, shown on a private display or not; a window of this PC has the wheel. */
    @Test
    void onlyAWindowOfThisPcTakesTheWheel() {
        CaptureSource phone = (CaptureSource) Proxy.newProxyInstance(HandsTest.class.getClassLoader(),
                new Class<?>[]{CaptureSource.class}, (self, method, args) -> null);

        assertTrue(onDisplay(controller).wheels());
        assertFalse(new Hands.InSession(null, phone).wheels());
        assertFalse(new Hands.OnEmulator(phone).wheels());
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
    void aWindowsKeysAndTextGoToTheWindow() {
        List<String> sent = new ArrayList<>();
        NativeControllerFactory.setForTesting(new RecordingNativeController() {
            @Override
            public void keyDown(GenericWindow window, int key) {
                sent.add("down " + key);
            }

            @Override
            public void keyUp(GenericWindow window, int key) {
                sent.add("up " + key);
            }

            @Override
            public void typeText(GenericWindow window, String text) {
                sent.add("text " + text);
            }
        });
        Hands window = new Hands.InWindow(Window.all().getFirst());

        window.keys(Combo.of(Key.ESCAPE));
        window.text("gold");

        int escape = Key.ESCAPE.nativeCode();
        assertEquals(List.of("down " + escape, "up " + escape, "text gold"), sent);
    }

    @Test
    void aWindowIsHeldDraggedAndScrolledWhereNothingLiesOverIt() {
        RecordingNativeController open = landing(NativeController.Landing.WINDOW);
        Hands window = new Hands.InWindow(Window.all().getFirst());
        open.events.clear();

        window.press(5, 5, Gesture.HOLD, 1);
        window.scroll(5, 5, -2);
        window.drag(5, 5, 9, 9, 1);

        assertTrue(open.events.contains("mouseButton(1,true)"), open.events.toString());
        assertTrue(open.events.contains("scroll(-2)"), open.events.toString());
    }

    @ParameterizedTest
    @EnumSource(value = NativeController.Landing.class, names = {"ANOTHER", "UNKNOWN"})
    void aWindowTakesOnlyClicksWhereAnotherMayLieOverIt(NativeController.Landing landing) {
        RecordingNativeController controller = landing(landing);
        Hands window = new Hands.InWindow(Window.all().getFirst());
        controller.events.clear();

        assertThrows(Hands.Covered.class, () -> window.press(1, 1, Gesture.HOLD, 1));
        assertThrows(Hands.Covered.class, () -> window.scroll(1, 1, 1));
        assertThrows(Hands.Covered.class, () -> window.drag(1, 1, 9, 9, 100));

        assertEquals(List.of(), controller.events);
    }

    private static RecordingNativeController landing(NativeController.Landing landing) {
        RecordingNativeController controller = new RecordingNativeController() {
            @Override
            public Landing landing(GenericWindow window, int x, int y) {
                return landing;
            }
        };
        NativeControllerFactory.setForTesting(controller);
        return controller;
    }
}
