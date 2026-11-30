// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Setup;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The 2026-11-30 rule: a screen is never mapped by the UI tree, so every part found by a query is said. */
class ScreenQueriesTest {

    @Test
    void queryFinderIsNamedByItsFieldAndKind() {
        Map<String, Mark> marks = new LinkedHashMap<>();
        marks.put("battery_title", Mark.of(Element.byId("battery_title")));
        Map<String, Readout> readouts = new LinkedHashMap<>();
        readouts.put("level", Readout.element(Element.byId("level")));
        Map<String, com.botmaker.sdk.api.screens.Input> inputs = new LinkedHashMap<>();
        inputs.put("on", Button.of(Element.byId("on")));
        inputs.put("ok", click("ok"));
        MapScreen screen = new MapScreen(Setup.named("Battery"), inputs, readouts, marks);

        assertEquals(List.of("on (button)", "level (readout)", "battery_title (mark)"), ScreenQueries.in(screen));
    }

    @Test
    void aScreenOfPicturesAndWordsHasNone() {
        assertEquals(List.of(), ScreenQueries.in(MapFixtures.screen("Home", click("home"))));
    }
}
