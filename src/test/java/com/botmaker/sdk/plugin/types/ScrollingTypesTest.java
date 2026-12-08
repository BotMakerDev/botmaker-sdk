// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.plugin.SdkPlugin;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A scrolling area and the parts placed in its content (2026-11-28), taken apart and put back together, and read out of
 * the bot's Java and written back the same.
 */
class ScrollingTypesTest {


    private static <T> T roundTrip(ComponentType<T> shape, T value) {
        return shape.build(shape.components(value));
    }

    @Test
    void anAreaComesApartAndGoesBackTogetherWithEveryLink() {
        Scrolling list = Scrolling.of(Area.of(new ImageTemplate("images/search_bar.png"), -0.1, 1.2, 1.2, 9),
                        Scroll.drag(Order.NORTH, 600, Duration.ofMillis(300)))
                .content("screens/SETTINGS@list.png").tall(3.1).element(Element.byId("recycler")).occasional();
        assertEquals(list, roundTrip(ScreenTypes.SCROLLING_SHAPE, list));
        Scrolling map = Scrolling.of(Area.ofFrame(0, 0.1, 1, 0.9), Scroll.wheel(-3)).axes(Axes.BOTH).wide(4)
                .tall(2.5).endless();
        assertEquals(map, roundTrip(ScreenTypes.SCROLLING_SHAPE, map));
        assertTrue(new SdkPlugin().componentTypes().containsAll(List.of(ScreenTypes.SCROLLING_SHAPE,
                ScreenTypes.INSIDE_ELEMENT_SHAPE, ScreenTypes.INSIDE_PICTURE_SHAPE, ScreenTypes.AREA_FRAME_SHAPE)));
    }

    @Test
    void anAreaKeepsThePlacesOfItsParts() {
        ImageTemplate about = new ImageTemplate("images/about_phone.png");
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0.1, 1, 0.9), Scroll.wheel(-3)).tall(3.1)
                .places(List.of(Inside.of(about, 0.5, 2.7), Inside.of(Element.byId("version"), 0.5, 2.9)));
        assertEquals(list, roundTrip(ScreenTypes.SCROLLING_SHAPE, list));
        Inside row = Inside.of(Element.byId("about"), 0.5, 2.7);
        assertEquals(row, roundTrip(ScreenTypes.INSIDE_ELEMENT_SHAPE, row));
        assertEquals(Inside.of(about, 0.5, 2.7), roundTrip(ScreenTypes.INSIDE_PICTURE_SHAPE, Inside.of(about, 0.5, 2.7)));
        assertEquals(list.places(), list.tried().occasional().places(), "a trait keeps the places");
        assertTrue(list.placeOf(null, new ImageTemplate("images/about_phone.png")).isPresent(), "a picture by its id");
    }

    @Test
    void anAreasPlacesAreWrittenAsItsOwnLink() {
        List<ComponentType<?>> parts = new ArrayList<>(SdkTypes.ELEMENT_BY_OTHER_CLUES);
        parts.addAll(List.of(ScreenTypes.SCROLLING_SHAPE, ScreenTypes.AREA_FRAME_SHAPE, ScreenTypes.SCROLL_SHAPE,
                ScreenTypes.INSIDE_ELEMENT_SHAPE, ScreenTypes.INSIDE_PICTURE_SHAPE));
        ValueGrammar grammar = ValueGrammar.of(List.of(SdkTypes.ELEMENT, SdkTypes.AREA), parts);
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0.1, 1, 0.9), Scroll.wheel(-3)).tall(3.1)
                .places(List.of(Inside.of(Element.byId("about"), 0.5, 2.7)));
        String java = grammar.write(Scrolling.class, list).orElseThrow().source();
        assertEquals("Scrolling.of(Area.ofFrame(0.0, 0.1, 1.0, 0.9), Scroll.wheel(-3)).tall(3.1)"
                + ".places(List.of(Inside.of(Element.byId(\"about\"), 0.5, 2.7)))", java);
        String full = java.replaceAll("(?<![.\\w])(Scrolling|Area|Scroll|Inside|Element)\\.",
                Scrolling.class.getPackageName() + ".$1.").replace("List.of", "java.util.List.of");
        assertEquals(list, grammar.read(Scrolling.class, full).orElseThrow(() -> new AssertionError(java)));
    }

    /** An area surveyed as views and a part placed in one of them (2026-12-08), written and read back the same. */
    @Test
    void aViewedAreaAndAPlaceInAViewAreWrittenByTheirLinks() {
        List<ComponentType<?>> parts = new ArrayList<>(SdkTypes.ELEMENT_BY_OTHER_CLUES);
        parts.addAll(List.of(ScreenTypes.SCROLLING_SHAPE, ScreenTypes.AREA_FRAME_SHAPE, ScreenTypes.SCROLL_SHAPE,
                ScreenTypes.INSIDE_ELEMENT_SHAPE, ScreenTypes.INSIDE_PICTURE_SHAPE,
                ScreenTypes.INSIDE_ELEMENT_SIZED_SHAPE, ScreenTypes.INSIDE_PICTURE_SIZED_SHAPE));
        ValueGrammar grammar = ValueGrammar.of(List.of(SdkTypes.ELEMENT, SdkTypes.AREA), parts);
        Inside chest = Inside.of(Element.byId("chest"), 0.4, 0.6, 0.1, 0.1).column(2).row(0);
        Scrolling island = Scrolling.of(Area.ofFrame(0, 0.1, 1, 0.8), Scroll.wheel(-3)).axes(Axes.HORIZONTAL)
                .views("screens/HOME@island").columns(4).places(List.of(chest));
        String java = grammar.write(Scrolling.class, island).orElseThrow().source();
        assertEquals("Scrolling.of(Area.ofFrame(0.0, 0.1, 1.0, 0.8), Scroll.wheel(-3)).axes(Axes.HORIZONTAL)"
                + ".views(\"screens/HOME@island\").columns(4)"
                + ".places(List.of(Inside.of(Element.byId(\"chest\"), 0.4, 0.6, 0.1, 0.1).column(2).row(0)))", java);
        String full = java.replaceAll("(?<![.\\w])(Scrolling|Area|Scroll|Inside|Element|Axes)\\.",
                Scrolling.class.getPackageName() + ".$1.").replace("List.of", "java.util.List.of");
        assertEquals(island, grammar.read(Scrolling.class, full).orElseThrow(() -> new AssertionError(java)));
        assertTrue(island.isViewed());
        assertEquals("screens/HOME@island/2-0.png", island.viewFile(2, 0));
        assertTrue(chest.inView());
        assertFalse(Inside.of(Element.byId("about"), 2.7, 0.5).inView(), "a stitched place names no view");
        assertThrows(IllegalArgumentException.class,
                () -> Inside.of(Element.byId("about"), 1.4, 0.6).column(0).row(0), "a place in a view is in its box");
        assertThrows(IllegalArgumentException.class, () -> island.columns(0));
    }

    @Test
    void aPlaceWithItsSizeIsWrittenWithItAndOneWithoutStaysShort() {
        List<ComponentType<?>> parts = new ArrayList<>(SdkTypes.ELEMENT_BY_OTHER_CLUES);
        parts.addAll(List.of(ScreenTypes.INSIDE_ELEMENT_SHAPE, ScreenTypes.INSIDE_PICTURE_SHAPE,
                ScreenTypes.INSIDE_ELEMENT_SIZED_SHAPE, ScreenTypes.INSIDE_PICTURE_SIZED_SHAPE));
        ValueGrammar grammar = ValueGrammar.of(List.of(SdkTypes.ELEMENT), parts);
        Inside sized = Inside.of(Element.byId("about"), 0.5, 2.7, 0.96, 0.08);
        String java = grammar.write(Inside.class, sized).orElseThrow().source();
        assertEquals("Inside.of(Element.byId(\"about\"), 0.5, 2.7, 0.96, 0.08)", java);
        String full = java.replaceAll("(?<![.\\w])(Inside|Element)\\.", Inside.class.getPackageName() + ".$1.");
        assertEquals(sized, grammar.read(Inside.class, full).orElseThrow(() -> new AssertionError(java)));
        assertEquals("Inside.of(Element.byId(\"about\"), 0.5, 2.7)",
                grammar.write(Inside.class, Inside.of(Element.byId("about"), 0.5, 2.7)).orElseThrow().source());
        assertTrue(sized.sized());
        assertEquals(sized, sized.at(0.5, 1).at(0.5, 2.7), "a move keeps the size");
        assertThrows(IllegalArgumentException.class, () -> Inside.of(Element.byId("about"), 0, 0, -1, 0.1));
        assertTrue(new SdkPlugin().componentTypes().containsAll(List.of(ScreenTypes.INSIDE_ELEMENT_SIZED_SHAPE,
                ScreenTypes.INSIDE_PICTURE_SIZED_SHAPE)));
    }

    @Test
    void aBoxOfTheFrameIsWrittenByItsOwnFactory() {
        ValueGrammar grammar = ValueGrammar.of(List.of(SdkTypes.AREA), List.of(ScreenTypes.SCROLLING_SHAPE,
                ScreenTypes.AREA_FRAME_SHAPE, ScreenTypes.SCROLL_SHAPE));
        Scrolling map = Scrolling.of(Area.ofFrame(0, 0.1, 1, 0.9), Scroll.wheel(-3)).axes(Axes.BOTH).tall(2.5);
        String java = grammar.write(Scrolling.class, map).orElseThrow().source();
        assertEquals("Scrolling.of(Area.ofFrame(0.0, 0.1, 1.0, 0.9), Scroll.wheel(-3)).axes(Axes.BOTH).tall(2.5)",
                java);
        String full = java.replaceAll("(?<![.\\w])(Scrolling|Area|Scroll|Axes)\\.",
                Scrolling.class.getPackageName() + ".$1.");
        assertEquals(map, grammar.read(Scrolling.class, full).orElseThrow(() -> new AssertionError(java)));
        assertEquals("0, 0.1 of the frame, 1 x 0.9", map.box().said());
        assertThrows(IllegalArgumentException.class, () -> Area.ofFrame(0.5, 0, 0.8, 1), "a frame box is inside it");
    }
}
