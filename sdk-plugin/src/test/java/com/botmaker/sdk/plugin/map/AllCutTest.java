// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When the panel offers to say that a screen's inputs are all cut: once nothing else of it is left. */
class AllCutTest {

    @Test
    void itIsOfferedOnceNothingElseIsLeft() {
        assertTrue(offered(MapFixtures.screen(MapFixtures.marks("home"), Setup.named("Home"),
                MapFixtures.click("ore").tried())));
        assertFalse(offered(MapFixtures.screen(MapFixtures.marks("home"), Setup.named("Home"),
                MapFixtures.click("ore"))), "an input is left to try");
        assertFalse(offered(MapFixtures.screen(MapFixtures.marks("home"), Setup.named("Home"))), "nothing is cut");
        assertFalse(offered(MapFixtures.screen("Home", MapFixtures.click("ore").tried())), "it owes its marker");
        assertFalse(offered(MapFixtures.screen(MapFixtures.marks("home"), Setup.named("Home").allCut(),
                MapFixtures.click("ore").tried())), "it is said already");
    }

    private static boolean offered(MapScreen screen) {
        return ScreenPanel.owesAllCut(screen, ScreenCards.rows(ScreenGraph.of(Map.of("HOME", screen), Map.of()),
                "HOME"));
    }
}
