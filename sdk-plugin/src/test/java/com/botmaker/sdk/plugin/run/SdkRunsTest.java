// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.plugin.api.assist.ToolSchema;
import com.botmaker.plugin.api.run.RunArguments;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.sdk.api.explore.Discover;
import com.botmaker.sdk.api.explore.ExploreMap;
import com.botmaker.sdk.api.explore.KeepExploring;
import com.botmaker.sdk.api.explore.SetupWalk;
import com.botmaker.sdk.api.explore.WalkToScreen;
import com.botmaker.sdk.internal.explore.DiscoverArgs;
import com.botmaker.sdk.internal.explore.ExploreBudget;
import com.botmaker.sdk.internal.mapcheck.MapCheckBudget;
import com.botmaker.sdk.plugin.SdkPlugin;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SdkRunsTest {

    @Test
    void theSdkDeclaresExploreMapKeepExploringAndDiscover() {
        List<RunEntry> entries = new SdkPlugin().runEntries();

        assertEquals(List.of("Explore map", "Keep exploring", "Walk to screen", "Set up the game", "Discover"),
                entries.stream().map(RunEntry::title).toList());
        assertEquals(List.of(ExploreMap.class.getName(), KeepExploring.class.getName(), WalkToScreen.class.getName(),
                SetupWalk.class.getName(), Discover.class.getName()), entries.stream().map(RunEntry::mainClass).toList());
        assertEquals(List.of(false, false, false, false, true), entries.stream().map(RunEntry::onBar).toList(),
                "the explores start from the bar above the map, the walks from the tools, Discover from the toolbar: a "
                        + "blank bot has no map");
    }

    @Test
    void eachTakesItsBudgetAndNeedsNone() {
        List<RunEntry> entries = new SdkPlugin().runEntries();

        assertEquals(List.of(List.of("minutes", "tryOn"),
                List.of("minutes", "maxScreens", "maxPresses", "maxCalls", "goal", "testAccount", "keepGameRunning",
                        "reviewMap"),
                List.of("screen"), List.of("instance"),
                List.of("url", "minutes", "maxPages", "show", "goal", "goalScreen", "maxPresses")), entries.stream()
                .map(e -> e.schema().fields().stream().map(ToolSchema.Field::name).toList()).toList());
        assertEquals(List.of(false, false, true, true, false), entries.stream().map(RunEntry::needsArguments).toList(),
                "the window starts the explores and Discover with none; a walk is told its screen or instance");

        String before = System.getProperty(RunArguments.PROPERTY);
        try {
            System.setProperty(RunArguments.PROPERTY, entries.get(1).arguments(Map.of("maxScreens", 4)));
            assertEquals(new ExploreBudget(null, 4), RunArguments.read(ExploreBudget.class));
            assertFalse(RunArguments.read(ExploreBudget.class).onTestAccount(), "the user's own unless they say so");
            System.setProperty(RunArguments.PROPERTY, entries.get(1).arguments(Map.of("testAccount", true)));
            assertTrue(RunArguments.read(ExploreBudget.class).onTestAccount());
            System.setProperty(RunArguments.PROPERTY, entries.get(1).arguments(Map.of("goal", " sign in ")));
            ExploreBudget toward = RunArguments.read(ExploreBudget.class);
            assertEquals("sign in", toward.goal());
            assertEquals("sign in", toward.toward(null).goal(), "a goal is carried as a Discover's, for the crew");
            assertNull(ExploreBudget.NONE.toward(null), "no goal, no Discover");
            DiscoverArgs site = new DiscoverArgs("https://site.example", 9, null, true, "old", "Old", null);
            assertEquals(site, ExploreBudget.NONE.toward(site), "no goal: the kept arguments as they are");
            assertEquals(new DiscoverArgs("https://site.example", 9, null, true, "sign in", null, null),
                    toward.toward(site), "a goal turns the kept ones toward it: the website kept, the old screen not");
            System.setProperty(RunArguments.PROPERTY, entries.get(0).arguments(Map.of("minutes", 5)));
            assertEquals(Duration.ofMinutes(5), RunArguments.read(MapCheckBudget.class).budgets().whole());
            System.clearProperty(RunArguments.PROPERTY);
            assertEquals(ExploreBudget.NONE, RunArguments.read(ExploreBudget.class));
        } finally {
            if (before == null) System.clearProperty(RunArguments.PROPERTY);
            else System.setProperty(RunArguments.PROPERTY, before);
        }
        assertThrows(IllegalArgumentException.class, () -> entries.get(0).arguments(Map.of("maxScreens", 4)),
                "Explore map walks its map: no count of screens");
    }
}
