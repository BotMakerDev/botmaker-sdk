// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.bot;

import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.plugin.api.source.ManagedMethod;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The setup plan's seed and its shared goal's check (2026-12-07). */
class SetupPlanSeedTest {

    private static MapScreen screen(String marker, Setup setup) {
        return MapFixtures.screen(List.of(new ImageTemplate("images/" + marker + ".png")), setup);
    }

    @Test
    void theSeedHoldsNoGoalOfItsOwn() {
        assertEquals(Plan.NONE, assertInstanceOf(ManagedMethod.class, SdkValues.SETUP_PLAN).initial(),
                "a new bot's setup plan is empty: the walk ends on SetupGoal.READY whatever the plan holds");
    }

    @Test
    void readyIsTheMarkedScreenAndUnknownWithNoMark() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("TITLE", screen("title", Setup.named("Title")));
        screens.put("DOWNLOAD", screen("download", Setup.named("Download").setupOnly()));
        ScreenGraph unmarked = ScreenGraph.of(screens);
        assertThrows(IllegalStateException.class, () -> unmarked.isReady(Optional.of("TITLE")),
                "no ready mark: the goal's check throws, so the goal is unknown, never no");

        screens.put("HOME", screen("home", Setup.named("Home").ready()));
        ScreenGraph marked = ScreenGraph.of(screens);
        assertEquals(Optional.of("HOME"), marked.ready());
        assertEquals(List.of("DOWNLOAD"), marked.setupOnly());
        assertTrue(marked.isReady(Optional.of("HOME")));
        assertFalse(marked.isReady(Optional.of("TITLE")));
        assertFalse(marked.isReady(Optional.empty()), "no screen seen is not ready");

        Map<String, MapScreen> popupFirst = new LinkedHashMap<>();
        popupFirst.put("OFFER", screen("offer", Setup.named("Offer").popup().ready()));
        popupFirst.putAll(screens);
        assertEquals(Optional.of("HOME"), ScreenGraph.of(popupFirst).ready(), "a popup marked by hand is no ready screen");
    }
}
