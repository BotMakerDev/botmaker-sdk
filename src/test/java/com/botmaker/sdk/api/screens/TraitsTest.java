// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every kind of input keeps its traits in one {@link Traits}, and says them the same way. */
class TraitsTest {

    private static final ImageTemplate SHOW = new ImageTemplate("images/show_password.png");

    private static List<Input> everyKind() {
        return List.of(Button.of(SHOW), Hotkey.of(Key.Q), Scrolling.of(Area.of(SHOW, 0, 1, 4, 6), Scroll.wheel(-5)),
                Custom.of(() -> {}));
    }

    @Test
    void leavingSetsTheTraitOnEveryInputKind() {
        for (Input input : everyKind()) {
            assertTrue(input.leaving().isLeaving(), input.getClass().getSimpleName());
            assertTrue(input.leaving().traits().isLeaving(), input.getClass().getSimpleName());
        }
    }

    @Test
    void chainKeepsOtherTraits() {
        Button button = Button.of(SHOW).leaving().occasional();
        assertTrue(button.isLeaving());
        assertTrue(button.isOccasional());
        assertEquals(new Traits(false, true, false, Verdict.NONE, true, null, null, null), button.traits());
    }

    @Test
    void neverSetsVerdictAndReason() {
        Hotkey key = Hotkey.of(Key.Q).never("spends gems");
        assertEquals("spends gems", key.never());
        assertFalse(key.isFree());
        assertNull(Hotkey.of(Key.Q).never(" ").never());
    }

    @Test
    void aConditionMakesItOccasional() {
        assertTrue(Traits.NONE.when(() -> true).isOccasional());
    }

    @Test
    void triedClearsAFailure() {
        assertNull(Button.of(SHOW).failed("HTTP 404").tried().failed());
    }
}
