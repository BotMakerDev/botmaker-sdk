// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.api.screens.Area;
import org.junit.jupiter.api.Test;

/** edit_map add_text with saysParameter (2026-12-09): what it refuses before it reads the map. */
class AddSayingTest {

    private static final Area IN = MapFixtures.area("title", 0, 1, 10, 6);

    @Test
    void aButtonSayingAParameterNeedsItsReferenceAndAField() {
        assertTrue(ScreenEdits.addSaying(null, "CHOOSE", IN, "someone", "Choice::login", "pickAccount")
                .contains("not both"), "words and a parameter at once");
        assertTrue(ScreenEdits.addSaying(null, "CHOOSE", IN, null, "login", "pickAccount")
                .contains("method reference"), "a bare name is no parameter");
        assertTrue(ScreenEdits.addSaying(null, "CHOOSE", IN, null, "Choice::login", " ")
                .contains("tell no screen"), "never a marker: a field is needed");
        assertTrue(ScreenEdits.addSaying(null, "CHOOSE", null, null, "Choice::login", "pickAccount")
                .contains("area"), "read in an area");
    }
}
