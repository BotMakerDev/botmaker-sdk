// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.PlayGame.Place;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which buttons of a screen a press on its picture is matched with. */
class PlayGameTest {

    private static final Rect SHOP = new Rect(10, 10, 80, 30);
    private static final Rect BACK = new Rect(5, 90, 40, 20);

    private final ScreenGraph map = ScreenGraph.of(Map.of("HOME", MapFixtures.screen(
            Setup.named("Home").back(MapFixtures.click("back")),
            MapFixtures.click("shop"), MapFixtures.click("imported"), MapFixtures.key(Key.ESCAPE))));

    @Test
    void aButtonIsWhereItsPictureWasCutAndTheWayBackHasNoField() {
        Map<String, FrameCut> cuts = Map.of("shop", new FrameCut(null, SHOP), "back", new FrameCut(null, BACK),
                "imported", new FrameCut(null, null));

        assertEquals(List.of(new Place(SHOP, "shop", MapFixtures.click("shop").picture()),
                new Place(BACK, null, MapFixtures.click("back").picture())), PlayGame.places(map, "HOME", cuts));
    }

    @Test
    void aScreenTheMapLacksHasNone() {
        assertEquals(List.of(), PlayGame.places(map, "SHOP", Map.of()));
    }
}
