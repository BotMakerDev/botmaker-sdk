// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.run.ViewedRun;
import com.botmaker.sdk.internal.observe.RunEvent;
import com.botmaker.sdk.internal.screens.ScreenStep;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The chip row of the Run tab's live runs: which run is shown, and what each chip says. */
class RunChipsTest {

    private static List<ViewedRun> runs(String... ids) {
        return java.util.Arrays.stream(ids).map(id -> new ViewedRun(id, "GoogleSignIn")).toList();
    }

    @Test
    void followsNewest() {
        RunChips chips = new RunChips();
        assertEquals(Optional.empty(), chips.shown());

        assertTrue(chips.going(runs("a", "b")));
        assertEquals(Optional.of("b"), chips.shown());
        assertTrue(chips.going(runs("a", "b", "c")));
        assertEquals(Optional.of("c"), chips.shown());
        assertFalse(chips.going(runs("a", "b", "c")));
    }

    @Test
    void pickHolds() {
        RunChips chips = new RunChips();
        chips.going(runs("a", "b"));

        assertTrue(chips.pick("a"));
        assertFalse(chips.going(runs("a", "b", "c")));
        assertEquals(Optional.of("a"), chips.shown());
        assertFalse(chips.pick("gone"));
        assertEquals(List.of(true, false, false), chips.chips().stream().map(RunChips.Chip::shown).toList());
    }

    @Test
    void shownRunEndsFollowsNewest() {
        RunChips chips = new RunChips();
        chips.going(runs("a", "b"));
        chips.pick("a");

        assertTrue(chips.going(runs("b", "c")));
        assertEquals(Optional.of("c"), chips.shown());
        chips.going(runs("b", "c", "d"));
        assertEquals(Optional.of("d"), chips.shown());
        assertTrue(chips.going(List.of()));
        assertEquals(Optional.empty(), chips.shown());
    }

    /** A chip names its run's device once told, and the screen it last reached; never another run's. */
    @Test
    void chipSaysDeviceAndScreen() {
        RunChips chips = new RunChips();
        chips.going(runs("a", "b"));

        chips.told("a", new RunEvent.Device("Pixel 10 copy 1"));
        chips.told("a", new RunEvent.Step("", ScreenStep.action("PASSWORD", "Password"), -1));
        chips.told("b", new RunEvent.Device(""));
        chips.told("gone", new RunEvent.Device("Pixel 10 copy 9"));

        assertEquals(List.of("Pixel 10 copy 1 · Password", RunChips.PROJECT_DEVICE),
                chips.chips().stream().map(RunChips.Chip::text).toList());
        assertTrue(chips.deviceKnown("a"));
        assertFalse(chips.deviceKnown("gone"));
        chips.going(runs("b", "c"));
        assertEquals(RunChips.DEVICE_NOT_KNOWN, chips.chips().get(1).text());
        assertFalse(chips.deviceKnown("a"));
    }
}
