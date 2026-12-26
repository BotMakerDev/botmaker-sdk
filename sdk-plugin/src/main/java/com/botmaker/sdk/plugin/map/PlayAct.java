// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.internal.input.Hands;

import java.time.Duration;

/** One thing the user did on the picture of the game they play, in the picture's own pixels. */
sealed interface PlayAct {

    /** Sends it to the game. Off the FX thread: a hold and a drag take their time. */
    void on(Hands hands);

    /** A press of a button: what it opens is noted. */
    sealed interface Pressing extends PlayAct {
        Point at();
    }

    record Click(Point at) implements Pressing {
        @Override
        public void on(Hands hands) {
            hands.click(at.x(), at.y());
        }
    }

    record Hold(Point at, Duration held) implements Pressing {
        @Override
        public void on(Hands hands) {
            hands.press(at.x(), at.y(), Gesture.HOLD, held.toMillis());
        }
    }

    /** What moves a list: nothing of it is noted. */
    sealed interface Sliding extends PlayAct {}

    /** Sent whole once the user let go, so the game does not follow the pointer meanwhile. */
    record Drag(Point from, Point to, Duration took) implements Sliding {
        @Override
        public void on(Hands hands) {
            hands.drag(from.x(), from.y(), to.x(), to.y(), took.toMillis());
        }
    }

    /** {@code notches} of the wheel, up when positive. */
    record Wheel(Point at, int notches) implements Sliding {
        @Override
        public void on(Hands hands) {
            hands.scroll(at.x(), at.y(), notches);
        }
    }

    /** The game's own back: Escape in a window, Back on a device. */
    record BackKey() implements PlayAct {
        static final Combo KEY = Combo.of(Key.ESCAPE);

        @Override
        public void on(Hands hands) {
            hands.keys(KEY);
        }
    }

    /** What is typed into the game: sent, never noted, and never said, since it may be a password. */
    sealed interface Typed extends PlayAct {}

    record Text(String text) implements Typed {
        @Override
        public void on(Hands hands) {
            hands.text(text);
        }

        @Override
        public String toString() {
            return "Text[…]";
        }
    }

    /** A key that types no letter: Enter, Backspace, an arrow. */
    record Stroke(Key key) implements Typed {
        @Override
        public void on(Hands hands) {
            hands.key(key);
        }
    }
}
