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
import com.botmaker.sdk.plugin.map.ShotLayers.Custom;
import com.botmaker.sdk.plugin.map.ShotLayers.Markers;
import com.botmaker.sdk.plugin.map.ShotLayers.OfGroup;
import com.botmaker.sdk.plugin.map.ShotLayers.Own;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which layer of a screen's shot each part is on, and the colour slot each group keeps. */
class ShotLayersTest {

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

    @Test
    void layersOfAPlainScreenAreItsOwnOnly() {
        assertEquals(List.of(new Own()), ShotLayers.of(map(3), "SHOP"));
    }

    @Test
    void layersListEachGroupThenCustomThenMarkers() {
        assertEquals(List.of(new Own(), new OfGroup("NAV_BAR"), new OfGroup("TOP_BAR"), new Custom(), new Markers()),
                ShotLayers.of(map(3), "HOME"));
    }

    @Test
    void aGroupKeepsItsSlotOnEveryScreen() {
        assertEquals(2, ShotLayers.slot(map(3), "ISLAND_HUD"));
        assertEquals(0, ShotLayers.slot(map(7), "G7"), "a seventh group wraps round");
        assertEquals("screen-shot-group-2", ShotLayers.style(map(3), new OfGroup("ISLAND_HUD")));
    }

    @Test
    void eachGroupRowIsOnItsGroupsLayer() {
        MapScreen home = map(3).screens().get("HOME");
        assertEquals(Map.of("NAV_BAR.home", new OfGroup("NAV_BAR"), "TOP_BAR.avatar", new OfGroup("TOP_BAR")),
                ShotLayers.groupLayers(home));
        assertEquals(ShotLayers.groupLayers(home).keySet(), ScreenCards.groupRows(map(3), "HOME").stream()
                .map(ScreenCards.Row::field).collect(Collectors.toSet()), "keyed as the rows are");
    }

    @Test
    void labelsSayWhose() {
        ScreenGraph map = map(3);
        assertEquals("Home's own", ShotLayers.label(map, "HOME", new Own()));
        assertEquals("Nav bar", ShotLayers.label(map, "HOME", new OfGroup("NAV_BAR")));
        assertEquals("Custom data", ShotLayers.label(map, "HOME", new Custom()));
        assertEquals("Markers", ShotLayers.label(map, "HOME", new Markers()));
    }
}
