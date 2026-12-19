// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.bot;

import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstalledRunTest {

    /** A walk home stopped on a screen only the user answers keeps the game there; any other stop restarts it. */
    @Test
    void onlyAScreenTheUserAnswersHoldsAWalkHome() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", MapFixtures.screen(Setup.named("Home")));
        screens.put("PHONE", MapFixtures.screen(Setup.named("Check your phone").needsYou(NeedsYou.ELSEWHERE)));
        ScreenGraph map = ScreenGraph.of(screens);

        assertTrue(InstalledRun.waitsOnUser(map, "PHONE"));
        assertFalse(InstalledRun.waitsOnUser(map, "HOME"));
        assertFalse(InstalledRun.waitsOnUser(map, "GONE"));
        assertFalse(InstalledRun.waitsOnUser(map, null));
    }
}
