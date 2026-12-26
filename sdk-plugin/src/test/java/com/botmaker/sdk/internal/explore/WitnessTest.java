// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What code checks before a goal counts as reached. */
class WitnessTest {

    private static Witness.Frame frame(String screen, List<String> texts) {
        return new Witness.Frame("f1", Optional.ofNullable(screen), Set.of("Home", "SignIn")::contains, texts);
    }

    /** How the text {@code mark} holds on a frame that reads {@code line}. */
    private static Optional<WitnessCheck> read(String mark, String line) {
        return Witness.how(new Witness.Check.Text(mark), frame("Home", List.of(line)));
    }

    @Test
    void theGoalScreenHoldsOnlyWhenTheFrameIsOnItAndTheMapHasIt() {
        assertTrue(Witness.holds(new Witness.Check.ScreenOnMap("SignIn"), frame("SignIn", List.of())));
        assertFalse(Witness.holds(new Witness.Check.ScreenOnMap("SignIn"), frame("Home", List.of())));
        assertFalse(Witness.holds(new Witness.Check.ScreenOnMap("Shop"), frame("Shop", List.of())),
                "a screen the map lacks is no witness");
        assertFalse(Witness.holds(new Witness.Check.ScreenOnMap("SignIn"), frame(null, List.of())));
    }

    @Test
    void aMarkHoldsByItsTextInAnyCase() {
        assertEquals(Optional.of(WitnessCheck.TEXT), read("signed  in", "You are Signed in as Ann"));
        assertEquals(Optional.empty(), read("signed in", "Sign in"));
        assertEquals(Optional.empty(), read(" ", " "));
        assertEquals(Optional.empty(), read(null, "Home"));
    }

    @Test
    void aMarkHoldsByWholeWordsOnly() {
        assertEquals(Optional.empty(), read("set", "Settings"));
        assertEquals(Optional.empty(), read("set", "Reset"));
        assertEquals(Optional.empty(), read("level 1", "Level 12"));
        assertEquals(Optional.of(WitnessCheck.TEXT), read("set", "Settings: set"), "a later whole word counts");
        assertEquals(Optional.of(WitnessCheck.TEXT), read("Welcome!", "Welcome!Ann"), "a mark that ends on a sign");
        assertEquals(Optional.of(WitnessCheck.TEXT), read("登录成功", "您已登录成功了"), "no space parts these words");
        assertEquals(Optional.empty(), read("नमस", "नमस्ते"), "a mark on a letter goes on the word");
        assertEquals(Optional.of(WitnessCheck.TEXT), read("नमस्ते", "नमस्ते Ann"));
    }

    @Test
    void aMarkUnderThreeCharactersIsRefused() {
        assertTrue(Witness.tooShort(" in "));
        assertEquals(Optional.empty(), read("in", "Signed in"));
        assertFalse(Witness.tooShort("won"));
        assertEquals(Optional.of(WitnessCheck.TEXT), read("won", "You won"));
    }
}
