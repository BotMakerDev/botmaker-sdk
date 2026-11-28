// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.MapScreen;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A marker of a part inside a scrolling area is not written, from the assistant or the 🗺 panel alike: the part
 * scrolls in and out (2026-11-28).
 */
class MarkerInAreaTest {

    private static MapScreen settings() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("search", Button.of(new ImageTemplate("images/search_bar.png")));
        inputs.put("list", Scrolling.of(Area.ofFrame(0, 0.2, 1, 0.8), Scroll.wheel(-3)).tall(3));
        inputs.put("about", Button.of(Element.byId("about")).in(Inside.of(BotConstants.input("SETTINGS", "list"),
                0.5, 2.7)));
        return new MapScreen(Setup.named("Settings"), inputs, Map.of());
    }

    @Test
    void aPartInAnAreaIsNamedAndAPartThatStaysIsNot() {
        MapScreen screen = settings();
        assertEquals(Optional.of("list"), ScreenEdits.inArea("SETTINGS", screen, part -> part instanceof Button button
                && Element.byId("about").equals(button.element())));
        assertEquals(Optional.empty(), ScreenEdits.inArea("SETTINGS", screen, part -> part instanceof Button button
                && new ImageTemplate("images/search_bar.png").equals(button.picture())));
        assertEquals(Optional.empty(), ScreenEdits.inArea("BARE", new MapScreen(Setup.named("Bare"), Map.of()),
                part -> true), "a screen with no area");
        String refused = ScreenEdits.scrollsAway("Elements.ABOUT", "list");
        assertTrue(refused.startsWith(ScreenEdits.NOT_WRITTEN), refused);
    }

    @Test
    void aBoxOfTheFrameStaysInsideItHoweverItIsBuilt() {
        assertTrue(Area.ofFrame(0, 0, 1, 1).isOfFrame());
        assertThrows(IllegalArgumentException.class, () -> new Area(null, 0.8, 0, 0.5, 1));
    }
}
