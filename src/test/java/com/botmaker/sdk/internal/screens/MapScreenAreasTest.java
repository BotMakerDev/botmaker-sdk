// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A screen's scrolling areas and the places they hold for its parts, as a run and an editor read them (2026-11-28). */
class MapScreenAreasTest {

    private static final ImageTemplate ABOUT = new ImageTemplate("images/about_phone.png");

    private static final Scrolling LIST = Scrolling.of(Area.of(new ImageTemplate("images/search_bar.png"), 0, 1.2, 1,
            9), Scroll.drag(Order.NORTH, 600, Duration.ofMillis(300))).tall(3.1)
            .places(List.of(Inside.of(ABOUT, 0.5, 2.7)));

    /** A bot's {@code Screens} class: the area places its part, in any field order. */
    public static final class Bot {

        public static final Settings SETTINGS = new Settings();

        public static final class Settings extends Screen {
            public final Button about = Button.of(ABOUT);
            public final Button search = Button.of(new ImageTemplate("images/search_bar.png"));
            public final Scrolling list = LIST;

            @Override
            public Setup setup() {
                return Setup.named("Settings");
            }
        }
    }

    @Test
    void anAreaPlacesItsPartWhereverTheFieldsSit() {
        MapScreen settings = ScreenMaps.read(Bot.class).screens().get("SETTINGS");
        Button about = (Button) settings.inputs().get("about");
        assertEquals(Set.of("list"), settings.areas().keySet());
        assertEquals(Optional.of("list"), settings.areaFieldOf(about));
        assertEquals(Optional.of(LIST), settings.areaOf(about));
        assertEquals(Inside.of(ABOUT, 0.5, 2.7), settings.insideOf(about));
        assertEquals(Optional.empty(), settings.areaFieldOf((Button) settings.inputs().get("search")),
                "on the part that stays");
    }

    @Test
    void aReadoutOfAPlacedRowSitsInTheAreaToo() {
        Scrolling list = LIST.places(List.of(Inside.of(Element.byId("about"), 0.5, 2.7),
                Inside.of(Element.byId("version"), 0.5, 2.9)));
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("list", list);
        inputs.put("about", Button.of(Element.byId("about")));
        inputs.put("other", Button.of(Element.byId("other")));
        Readout version = Readout.element(Element.byId("version"));
        MapScreen settings = new MapScreen(Setup.named("Settings"), inputs, Map.of("version", version));
        assertEquals(Optional.of("list"), settings.areaFieldOf((Button) inputs.get("about")));
        assertEquals(Optional.of("list"), settings.areaFieldOf(version));
        assertEquals(Optional.empty(), settings.areaFieldOf((Button) inputs.get("other")), "a part no area places");
    }

    @Test
    void placingMovesAPartFromAnotherAreaAndReplacesItsOldPlace() {
        Scrolling other = Scrolling.of(Area.ofFrame(0, 0, 1, 1),Scroll.drag(Order.NORTH, 600, Duration.ofMillis(300)))
                .places(List.of(Inside.of(Element.byId("about"), 0.1, 0.1)));
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("list", LIST);
        inputs.put("other", other);
        inputs.put("about", Button.of(Element.byId("about")));
        MapScreen screen = new MapScreen(Setup.named("Settings"), inputs);

        MapScreen placed = screen.placing("list", Inside.of(Element.byId("about"), 0.5, 1.5))
                .placing("list", Inside.of(Element.byId("about"), 0.5, 1.8));
        assertEquals(Optional.of("list"), placed.areaFieldOf((Button) placed.inputs().get("about")));
        assertEquals(Inside.of(Element.byId("about"), 0.5, 1.8), placed.insideOf((Button) placed.inputs().get("about")),
                "one place a part, the latest");
        assertEquals(List.of(), placed.areas().get("other").places(), "moved, not copied");
    }

    @Test
    void removingTheLastPartFoundByAFinderDropsItsPlace() {
        Scrolling list = LIST.places(List.of(Inside.of(Element.byId("about"), 0.5, 2.7)));
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("list", list);
        inputs.put("about", Button.of(Element.byId("about")));
        Readout version = Readout.element(Element.byId("about"));
        MapScreen screen = new MapScreen(Setup.named("Settings"), inputs, Map.of("aboutText", version));

        MapScreen kept = screen.withoutInput("about");
        assertEquals(1, kept.areas().get("list").places().size(), "a readout of the same row keeps the place");

        MapScreen gone = new MapScreen(Setup.named("Settings"), inputs).withoutInput("about");
        assertEquals(List.of(), gone.areas().get("list").places());
        assertEquals(Map.of(), gone.unusedPlaces());
    }

    @Test
    void removingAnElementButtonKeepsThePlaceOfAPictureButtonOfItsShot() {
        ImageTemplate shot = new ImageTemplate("elements/about.png");
        Element about = Element.byId("about").shot("elements/about.png");
        Scrolling list = LIST.places(List.of(Inside.of(shot, 0.5, 2.7)));
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("list", list);
        inputs.put("row", Button.of(about));
        inputs.put("picture", Button.of(shot));
        MapScreen gone = new MapScreen(Setup.named("Settings"), inputs).withoutInput("row");
        assertEquals(List.of(Inside.of(shot, 0.5, 2.7)), gone.areas().get("list").places());
    }

    @Test
    void aPlaceNoPartIsFoundByIsReported() {
        Scrolling list = LIST.places(List.of(Inside.of(Element.byId("gone"), 0.5, 2.7)));
        MapScreen screen = new MapScreen(Setup.named("Settings"), Map.of("list", list));
        assertEquals(Map.of("list", List.of(Inside.of(Element.byId("gone"), 0.5, 2.7))), screen.unusedPlaces());
    }

    @Test
    void anAreaPlacesEachFinderOnce() {
        assertThrows(IllegalArgumentException.class, () -> LIST.places(List.of(Inside.of(ABOUT, 0, 0),
                Inside.of(new ImageTemplate("images/about_phone.png"), 1, 1))), "pictures compared by id");
        Scrolling replaced = MapScreen.placing(LIST, Inside.of(ABOUT, 0.2, 0.4));
        assertEquals(List.of(Inside.of(ABOUT, 0.2, 0.4)), replaced.places());
        assertEquals(List.of(), MapScreen.unplacing(replaced, null, ABOUT).places());
        assertNull(MapScreen.unplacing(replaced, null, ABOUT).placeOf(null, ABOUT).orElse(null));
        assertThrows(IllegalArgumentException.class, () -> Inside.of(ABOUT, -1, 0), "no place above the content");
        assertThrows(IllegalArgumentException.class, () -> Inside.of((Element) null, 0, 0), "a place finds a part");
    }
}
