// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.plugin.MapSeeds;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What tells a screen, read off its parts as the bot wrote them, as a run's {@code Markers.of} reads it. */
class ShapeChecksTest {

    @Test
    void aButtonBesideOrOnAGridTellsNothing() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.title", "Mark.of(Pictures.TITLE)");
        screens.put("HOME.play", "Button.of(Pictures.PLAY).marking()");
        screens.put("HOME.near", "Button.beside(Pictures.ANCHOR, 1, 0).marking()");
        screens.put("HOME.cells", "Button.of(Pictures.CELL).grid(Grid.of(2, 2, 1, 1)).absent()");
        Markers told = ShapeChecks.markers(MapSeeds.shape(screens, Map.of()), "HOME");

        assertEquals(List.of("title", "play"), told.shown().stream().map(ImageTemplate::id).toList());
        assertEquals(List.of(), told.absent());
    }

    @Test
    void aReadoutOfRowsTellsNothing() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.level", "Readout.element(Element.byId(\"level\")).marking()");
        screens.put("HOME.rows", "Readout.element(Element.byId(\"rows\")).fields(new ShapeField(null, "
                + "Readout.element(Element.byId(\"name\")))).marking()");
        Markers told = ShapeChecks.markers(MapSeeds.shape(screens, Map.of()), "HOME");

        assertEquals(1, told.elements().size(), "the level only: " + told.elements());
    }
}
