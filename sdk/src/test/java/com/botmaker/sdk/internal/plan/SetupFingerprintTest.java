// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** The setup's fingerprint: what changes it and what does not (2026-12-07). */
class SetupFingerprintTest {

    private static final Goal GRAPHICS = Goal.of(() -> true);
    private static final Goal SOUND = Goal.of(() -> true);
    private static final Goal TUTORIAL = Goal.done(() -> null).since(Reset.daily(LocalTime.of(5, 0)));
    private static final Map<Goal, String> NAMES = Map.of(GRAPHICS, "GRAPHICS_LOW", SOUND, "SOUND_OFF",
            TUTORIAL, "TUTORIAL_SKIPPED");
    private static final Function<Goal, String> NAME = NAMES::get;

    private static MapScreen screen(String marker, Setup setup) {
        return MapFixtures.screen(List.of(new ImageTemplate("images/" + marker + ".png")), setup);
    }

    /** Title, Download (setup-only), Home (ready) and Shop, an unrelated screen. */
    private static Map<String, MapScreen> screens() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("TITLE", screen("title", Setup.named("Title")));
        screens.put("DOWNLOAD", screen("download", Setup.named("Download").setupOnly()));
        screens.put("HOME", screen("home", Setup.named("Home").ready()));
        screens.put("SHOP", screen("shop", Setup.named("Shop")));
        return screens;
    }

    private static String of(Plan plan, Map<String, MapScreen> screens) {
        return SetupFingerprint.of(plan, ScreenGraph.of(screens), NAME);
    }

    private static final Plan PLAN = Plan.of(Plan.tier(GRAPHICS, SOUND), Plan.tier(TUTORIAL));

    @Test
    void sameSetupSameFingerprint() {
        String once = of(PLAN, screens());
        assertEquals(once, of(Plan.of(Plan.tier(GRAPHICS, SOUND), Plan.tier(TUTORIAL)), screens()));
        assertEquals(SetupFingerprint.LENGTH, once.length());
    }

    @Test
    void aGoalAddedChangesIt() {
        assertNotEquals(of(Plan.of(Plan.tier(GRAPHICS)), screens()), of(Plan.of(Plan.tier(GRAPHICS, SOUND)), screens()));
        assertNotEquals(of(Plan.NONE, screens()), of(Plan.of(Plan.tier(GRAPHICS)), screens()));
    }

    @Test
    void aTierReorderedChangesIt() {
        assertNotEquals(of(PLAN, screens()), of(Plan.of(Plan.tier(TUTORIAL), Plan.tier(GRAPHICS, SOUND)), screens()));
    }

    @Test
    void aGoalsDataPartChangesIt() {
        Goal sooner = Goal.done(() -> null).within(Duration.ofHours(4));
        Function<Goal, String> names = goal -> goal == sooner ? "TUTORIAL_SKIPPED" : NAME.apply(goal);
        assertNotEquals(of(Plan.of(Plan.tier(TUTORIAL)), screens()),
                SetupFingerprint.of(Plan.of(Plan.tier(sooner)), ScreenGraph.of(screens()), names),
                "the same name counted within a time instead of since a reset");
    }

    @Test
    void aReadyScreenMovedChangesIt() {
        Map<String, MapScreen> moved = screens();
        moved.put("TITLE", screen("title", Setup.named("Title").ready()));
        moved.put("HOME", screen("home", Setup.named("Home")));
        assertNotEquals(of(PLAN, screens()), of(PLAN, moved));

        Map<String, MapScreen> recut = screens();
        recut.put("HOME", screen("home_v2", Setup.named("Home").ready()));
        assertNotEquals(of(PLAN, screens()), of(PLAN, recut), "the ready screen told by another picture");
    }

    @Test
    void goalsSwappedInOneTierChangeNothing() {
        assertEquals(of(PLAN, screens()), of(Plan.of(Plan.tier(SOUND, GRAPHICS), Plan.tier(TUTORIAL)), screens()));
    }

    @Test
    void aSetupOnlyScreensKindChangesIt() {
        Map<String, MapScreen> popup = screens();
        popup.put("DOWNLOAD", screen("download", Setup.named("Download").popup().setupOnly()));
        assertNotEquals(of(PLAN, screens()), of(PLAN, popup));
        assertEquals("ec9534a493e6e1e6", of(PLAN, popup), "a changed hash makes every bot redo its game setup");
        Map<String, MapScreen> overlay = screens();
        overlay.put("DOWNLOAD", screen("download", Setup.named("Download").overlay().setupOnly()));
        assertEquals(of(PLAN, popup), of(PLAN, overlay));
    }

    @Test
    void anUnrelatedScreenChangesNothing() {
        Map<String, MapScreen> changed = screens();
        changed.put("SHOP", screen("shop_v2", Setup.named("Shop").popup()));
        changed.put("ARENA", screen("arena", Setup.named("Arena")));
        assertEquals(of(PLAN, screens()), of(PLAN, changed));
    }
}
