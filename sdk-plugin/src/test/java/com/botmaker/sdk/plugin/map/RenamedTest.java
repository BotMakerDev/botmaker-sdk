// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RenamedTest {

    @Test
    void aScreenUnderAnotherConstantIsTheSameOne() {
        ScreenGraph was = map(Map.of("HOME", MapFixtures.screen("Home"), "SHOP",
                MapFixtures.screen("Shop", MapFixtures.click("buy"))));
        assertEquals(Optional.of(new Renamed("SHOP", "STORE")), Renamed.of(was, map(Map.of("HOME",
                MapFixtures.screen("Home"), "STORE", MapFixtures.screen("Store", MapFixtures.click("buy"))))));

        assertEquals(Optional.empty(), Renamed.of(was, map(Map.of("HOME", MapFixtures.screen("Home"), "MINE",
                MapFixtures.screen("Mine")))), "one deleted, another added");
        assertEquals(Optional.empty(), Renamed.of(was, map(Map.of("HOME", MapFixtures.screen("Home")))));
    }

    private static ScreenGraph map(Map<String, MapScreen> screens) {
        return ScreenGraph.of(screens, Map.of());
    }
}
