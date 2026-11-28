// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.BotNames;
import com.botmaker.java.grammar.JavaValue;
import com.botmaker.java.grammar.SourceNode;
import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.plugin.SdkPlugin;
import org.eclipse.jdt.core.dom.QualifiedName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A scrolling area and the parts placed in its content (2026-11-28), taken apart and put back together, and read out of
 * the bot's Java and written back the same.
 */
class ScrollingTypesTest {

    /** The area field {@code list} of {@code SETTINGS}, as an editor holds a reference to it. */
    private static final Input LIST = BotConstants.input("SETTINGS", "list");

    /** The screens' fields as the core's lookup names them: {@code Screens.SETTINGS.list}. */
    private static final BotNames NAMES = new BotNames() {
        @Override
        public Optional<Object> named(QualifiedName written) {
            String[] parts = written.getFullyQualifiedName().split("\\.");
            return parts.length == 3 && parts[0].equals("Screens")
                    ? Optional.of(BotConstants.input(parts[1], parts[2])) : Optional.empty();
        }

        @Override
        public Optional<JavaValue> spell(Object value) {
            BotConstants.InputName input = value instanceof Input in ? BotConstants.inputName(in) : null;
            return input == null ? Optional.empty() : JavaValue.parse("Screens." + input.screen() + "." + input.field());
        }
    };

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
                ScreenTypes.INSIDE_SHAPE, ScreenTypes.AREA_FRAME_SHAPE)));
    }

    @Test
    void aPartKeepsItsPlaceInItsArea() {
        Button about = Button.of(new ImageTemplate("images/about_phone.png")).in(Inside.of(LIST, 0.5, 2.7)).free();
        assertEquals(about, roundTrip(ScreenTypes.BUTTON_SHAPE, about));
        Button row = Button.of(Element.byId("about")).in(Inside.of(LIST, 0.5, 2.7));
        assertEquals(row, roundTrip(ScreenTypes.BUTTON_ELEMENT_SHAPE, row));
        Readout version = Readout.element(Element.byId("version")).in(Inside.of(LIST, 0.5, 2.9));
        assertEquals(version, roundTrip(ScreenTypes.READOUT_ELEMENT_SHAPE, version));
        assertEquals(Inside.of(LIST, 0.5, 2.7), about.tried().occasional().in(), "a trait keeps its place");
        assertThrows(IllegalArgumentException.class, () -> Inside.of(LIST, -1, 0), "no place above the content");
        assertThrows(IllegalArgumentException.class, () -> Inside.of(null, 0, 0), "a place is in an area");
    }

    @Test
    void aPartInAnAreaIsWrittenNamingTheAreaField() {
        List<ComponentType<?>> parts = new ArrayList<>(SdkTypes.ELEMENT_BY_OTHER_CLUES);
        parts.addAll(List.of(ScreenTypes.BUTTON_ELEMENT_SHAPE, ScreenTypes.INSIDE_SHAPE));
        ValueGrammar grammar = ValueGrammar.of(List.of(SdkTypes.ELEMENT), parts);
        Button row = Button.of(Element.byId("about")).in(Inside.of(LIST, 0.5, 2.7));
        String java = grammar.write(Button.class, row, NAMES).orElseThrow().source();
        assertEquals("Button.of(Element.byId(\"about\")).in(Inside.of(Screens.SETTINGS.list, 0.5, 2.7))", java);
        String full = java.replace("Button.", Button.class.getName() + ".")
                .replace("Inside.", Inside.class.getName() + ".").replace("Element.", Element.class.getName() + ".");
        assertEquals(row, grammar.read(Button.class, SourceNode.parse(full).orElseThrow(), NAMES)
                .orElseThrow(() -> new AssertionError(java)));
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
