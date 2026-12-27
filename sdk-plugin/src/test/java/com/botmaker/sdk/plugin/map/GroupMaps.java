// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;

/** Maps with groups, for the tests that draw them. */
final class GroupMaps {

    private GroupMaps() {}

    static MapGroup group(String name, Map<String, Input> inputs) {
        return new MapGroup(GroupSetup.named(name), inputs, Map.of(), Map.of());
    }

    /** Home shows the nav bar and the top bar, whose avatar is pressed beside its power icon; Shop shows neither. */
    static ScreenGraph map(int groupCount) {
        Map<String, MapGroup> groups = new LinkedHashMap<>();
        groups.put("NAV_BAR", group("Nav bar", Map.of("home", click("nav_home"))));
        groups.put("TOP_BAR", group("Top bar", Map.of("avatar", Button.beside(picture("top_power_icon"), -1, 0))));
        groups.put("ISLAND_HUD", group("Island HUD", Map.of("energy", click("energy").tried())));
        for (int n = 4; n <= groupCount; n++) groups.put("G" + n, group("G" + n, Map.of()));
        MapScreen home = screen(marks("home_title"), Setup.named("Home"), click("gate"))
                .withGroup("NAV_BAR", groups.get("NAV_BAR")).withGroup("TOP_BAR", groups.get("TOP_BAR"));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", home);
        screens.put("SHOP", screen(Setup.named("Shop"), click("buy")));
        screens.put("STAGE", screen(Setup.named("Stage"), click("fight")).withGroup("ISLAND_HUD",
                groups.get("ISLAND_HUD")));
        return ScreenGraph.of(screens, groups);
    }
}
