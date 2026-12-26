// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShownTest {

    @Test
    void theUppermostOverlayIsOnTopElseTheScreen() {
        assertEquals(Optional.of("HOME"), new Shown("HOME", List.of()).top());
        assertEquals(Optional.of("OFFER"), new Shown("HOME", List.of("OFFER")).top());
        assertEquals(Optional.of("REPLY"), new Shown("HOME", List.of("LINE", "REPLY")).top());
        assertEquals(Optional.empty(), Shown.NONE.top());
    }

    @Test
    void anOverlayLiesOnTheOneUnderItElseOnTheScreen() {
        Shown shown = new Shown("HOME", List.of("LINE", "REPLY"));

        assertEquals(Optional.of("LINE"), shown.below("REPLY"));
        assertEquals(Optional.of("HOME"), shown.below("LINE"));
        assertEquals(Optional.empty(), shown.below("OFFER"), "not shown: it lies on nothing");
    }

    @Test
    void aScreenNotRecognisedIsNotGuessed() {
        assertEquals(Optional.empty(), new Shown(null, List.of("LINE")).below("LINE"));
    }
}
