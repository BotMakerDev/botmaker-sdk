// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A screen's scrolling areas and the parts it places in them, as a run and as an editor read them (2026-11-28). */
class MapScreenAreasTest {

    private static final Scrolling LIST = Scrolling.of(Area.of(new ImageTemplate("images/search_bar.png"), 0, 1.2, 1,
            9), Scroll.drag(Order.NORTH, 600, Duration.ofMillis(300))).tall(3.1);

    /** A bot's {@code Screens} class, its part in an area naming the area field above it. */
    public static final class Bot {

        public static final Settings SETTINGS = new Settings();

        public static final class Settings extends Screen {
            public final Button search = Button.of(new ImageTemplate("images/search_bar.png"));
            public final Scrolling list = LIST;
            public final Button about = Button.of(new ImageTemplate("images/about_phone.png"))
                    .in(Inside.of(list, 0.5, 2.7));

            @Override
            public Setup setup() {
                return Setup.named("Settings");
            }
        }
    }

    @Test
    void aRunsPartNamesItsAreaByTheAreaItself() {
        MapScreen settings = ScreenMaps.read(Bot.class).screens().get("SETTINGS");
        assertEquals(Set.of("list"), settings.areas().keySet());
        assertEquals(Optional.of("list"), settings.areaFieldOf("SETTINGS", settings.inputs().get("about")));
        assertEquals(Optional.of(LIST), settings.areaOf("SETTINGS", settings.inputs().get("about")));
        assertEquals(Optional.empty(), settings.areaFieldOf("SETTINGS", settings.inputs().get("search")),
                "on the part that stays");
    }

    @Test
    void anEditorsPartNamesItsAreaByAReference() {
        Map<String, com.botmaker.sdk.api.screens.Input> inputs = new LinkedHashMap<>();
        inputs.put("list", LIST);
        inputs.put("about", Button.of(Element.byId("about")).in(Inside.of(BotConstants.input("SETTINGS", "list"), 0.5,
                2.7)));
        inputs.put("lost", Button.of(Element.byId("lost")).in(Inside.of(BotConstants.input("SETTINGS", "about"), 0,
                0)));
        Readout version = Readout.element(Element.byId("version")).in(Inside.of(BotConstants.input("SETTINGS",
                "list"), 0.5, 2.9));
        inputs.put("elsewhere", Button.of(Element.byId("other")).in(Inside.of(BotConstants.input("OTHER", "list"), 0,
                0)));
        MapScreen settings = new MapScreen(Setup.named("Settings"), inputs, Map.of("version", version));
        assertEquals(Optional.of("list"), settings.areaFieldOf("SETTINGS", inputs.get("about")));
        assertEquals(Optional.of("list"), settings.areaFieldOf("SETTINGS", version), "a readout sits in an area too");
        assertEquals(Optional.empty(), settings.areaFieldOf("SETTINGS", inputs.get("lost")), "a field that is no area");
        assertEquals(Optional.empty(), settings.areaFieldOf("SETTINGS", inputs.get("elsewhere")),
                "another screen's field of the same name");
    }
}
