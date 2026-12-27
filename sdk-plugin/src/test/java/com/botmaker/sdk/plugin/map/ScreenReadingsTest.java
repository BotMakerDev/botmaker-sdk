// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenReadings.Reading;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** What the bot reads on a screen, and where on its picture. */
class ScreenReadingsTest {

    private static final Size SHOT = new Size(200, 100);

    private static List<Reading> readings(Area area, Size shot) {
        ScreenGraph graph = ScreenGraph.of(Map.of("HOME", screen("Home").withReadout("goldLeft", Readout.text(area))));
        return ScreenReadings.of(graph, "HOME", shot, id -> "coin".equals(id)
                ? Optional.of(new Rect(10, 20, 30, 10)) : Optional.empty());
    }

    @Test
    void isBoxedWhereItsPictureIs() {
        assertEquals(List.of(new Reading("Gold left", "text", Optional.of(new Rect(40, 20, 60, 10)))),
                readings(Area.of(picture("coin"), 1, 0, 2, 1), SHOT));
    }

    @Test
    void isBoxedInTheFrameWhenMeasuredFromIt() {
        assertEquals(Optional.of(new Rect(100, 0, 100, 50)),
                readings(Area.ofFrame(0.5, 0, 0.5, 0.5), SHOT).getFirst().box());
    }

    /** Its picture not found, or no picture of the screen: it is still named. */
    @Test
    void isNamedWithoutAPlace() {
        assertEquals(Optional.empty(), readings(Area.of(picture("gem"), 1, 0, 2, 1), SHOT).getFirst().box());
        assertEquals(Optional.empty(), readings(Area.ofFrame(0, 0, 1, 1), null).getFirst().box());
    }
}
