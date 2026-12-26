// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.sdk.plugin.SdkPlugin;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Navigate;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.ObjectRow;
import com.botmaker.sdk.plugin.editors.ScreenEditors.Choice;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator.ReplaceUnderscores;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A screen in a block: {@code Navigate} is offered, its slot is the screen picker's, and the picker lists the map. */
@DisplayNameGeneration(ReplaceUnderscores.class)
class ScreenEditorsTest {

    private static final Executable TO = TestContexts.call((Ref.Of1<Screen, ?>) Navigate::to);

    private static boolean claimed(ValueContext ctx) {
        return SdkEditors.ALL.stream().anyMatch(editor -> editor.matches(ctx));
    }

    @Test
    void navigate_is_offered_in_the_palette() {
        assertTrue(new SdkPlugin().catalog().facades().stream()
                .anyMatch(facade -> facade.type() == Navigate.class && facade.offered()));
    }

    @Test
    void a_dropped_or_picked_screen_is_the_pickers() {
        assertTrue(claimed(TestContexts.slot(TO, 0, "null")));
        assertTrue(claimed(TestContexts.slot(TO, 0, "Screens.CAMPAIGN")));
    }

    /** Each screen {@code Navigate} takes is drawn by the picker: what the palette check counts on. */
    @Test
    void every_screen_navigate_takes_is_the_pickers() {
        for (Method method : Navigate.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers())) continue;
            for (int i = 0; i < method.getParameterCount(); i++) {
                if (method.getParameterTypes()[i] != Screen.class) continue;
                assertTrue(claimed(TestContexts.slot(method, i, "null")), method.getName() + " is not the picker's");
            }
        }
    }

    /** Each input and pick a press takes has its picker: the input picker, the pick editor. */
    @Test
    void every_input_and_pick_navigate_takes_is_drawn() {
        int seen = 0;
        for (Method method : Navigate.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers())) continue;
            for (int i = 0; i < method.getParameterCount(); i++) {
                Class<?> type = method.getParameterTypes()[i];
                if (type != Button.class && type != Hotkey.class && type != Custom.class && type != Pick.class) continue;
                assertTrue(claimed(TestContexts.slot(method, i, "null")), method.getName() + "'s " + type.getSimpleName());
                seen++;
            }
        }
        assertEquals(7, seen, "press(Button), press(Button, Pick), press(Hotkey), press(Custom), state(Button), type(Button, …)");
    }

    /**
     * A button slot is offered a screen's buttons, a strip's members under it and no hotkey; a strip slot only the
     * strips; any input, all of them.
     */
    @Test
    void the_input_picker_offers_only_what_its_slot_takes() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.market", "Button.of(Pictures.MARKET)");
        screens.put("HOME.tavern", "Button.of(Pictures.TAVERN_HOME)");
        screens.put("HOME.quests", "Hotkey.of(Key.Q)");
        screens.put("HOME.column", "Strip.of(Scroll.wheel(-5), List.of(Pictures.TAVERN_HOME, Pictures.ARENA_HOME))");
        screens.put("HOME.arena", "Button.of(Pictures.ARENA_HOME)");
        ScreenShape home = MapSeeds.shape(screens, Map.of()).screen("HOME").orElseThrow();

        List<InputPicker.Choice> buttons = InputPicker.choices(home, Button.class);
        assertEquals(List.of("market", "column", "tavern", "arena"),
                buttons.stream().map(InputPicker.Choice::field).toList());
        assertEquals(List.of(true, false, true, true),
                buttons.stream().map(c -> InputPicker.pickable(c, Button.class)).toList(), "the strip is a heading");
        assertEquals("column", buttons.get(2).strip());
        assertEquals(List.of("column"), InputPicker.choices(home, Strip.class).stream()
                .map(InputPicker.Choice::field).toList());
        assertEquals(List.of("quests"), InputPicker.choices(home, Hotkey.class).stream()
                .map(InputPicker.Choice::field).toList());
        assertEquals(5, InputPicker.choices(home, Input.class).size());
    }

    /** Each row says what the bot wrote, whatever method of the bot the input holds. */
    @Test
    void a_row_says_what_kind_of_input_it_is() {
        Map<String, String> rows = new LinkedHashMap<>();
        rows.put("Button.of(Pictures.OK).when(Bot::eventOn)", "button");
        rows.put("Button.of(Pictures.OK).repeated()", "button, repeated");
        rows.put("Button.of(Pictures.OK).repeated().repeats(false)", "button");
        rows.put("Button.of(Pictures.OK).dragsOnto(Pictures.SLOT)", "drag");
        rows.put("Button.of(Pictures.OK).dragsOnto(Pictures.SLOT).gesture(Gesture.DOUBLE_CLICK)", "button");
        rows.put("TextField.of(Pictures.SEARCH).typesParameter(Login::email).info()", "text field, info");
        rows.put("Hotkey.of(Key.Q)", Hotkey.of(Key.Q).label());
        rows.put("Custom.of(Bot::solve)", "custom code");
        rows.put("Strip.of(Scroll.wheel(-5), List.of(Pictures.A, Pictures.B)).locked(Pictures.LOCK)", "strip of 2");
        rows.put("Strip.of(Scroll.wheel(-5), List.of(Pictures.A, Pictures.B)).members(List.of(Pictures.A))", "strip of 1");
        rows.put("Scrolling.of(Area.of(Pictures.LIST, 0, 0, 1, 1), Bot.scroll()).axes(Axes.HORIZONTAL)",
                "area horizontal from list");
        rows.put("Button.of(Caption.of(Words.of(\"Claim\"), Area.of(Pictures.A, 0, 0, 1, 1)))", "text \"Claim\"");
        rows.put("Tree.of(List.of(Node.of(Pictures.A), Node.of(Pictures.B).after(List.of(Pictures.A))))", "tree of 2");

        rows.forEach((java, said) -> assertEquals("it  —  " + said, InputPicker.rowText(
                new InputPicker.Choice("it", ObjectRow.read(Input.class, java), null), true), java));
    }

    /** A strip is boxed over the band its members were cut in; a hotkey nowhere. */
    @Test
    void a_strips_box_spans_its_members() {
        Expr<Strip> column = ObjectRow.read(Strip.class,
                "Strip.of(Scroll.wheel(-5), List.of(Pictures.TAVERN_HOME, Pictures.ARENA_HOME))");
        Map<String, FrameCut> cuts = Map.of("tavern_home", FrameCut.of(1280, 720, new Rect(10, 100, 40, 40)),
                "arena_home", FrameCut.of(1280, 720, new Rect(12, 200, 40, 40)));

        assertEquals(Optional.of(new InputPicker.Cut(new Rect(10, 100, 42, 140), 1280)),
                InputPicker.place(column, cuts, null));
        assertEquals(Optional.empty(), InputPicker.place(ObjectRow.read(Hotkey.class, "Hotkey.of(Key.Q)"), cuts, null));
    }

    /** A row with no call is not: a screen is an argument. */
    @Test
    void a_row_is_not() {
        assertFalse(claimed(TestContexts.row(Screen.class, "null")));
    }

    @Test
    void the_picker_lists_the_maps_screens_in_order_and_a_window_that_opens_by_itself_only_when_asked() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.homeMap", "Mark.of(Pictures.HOME_MAP)");
        screens.put("HOME.campaign", "Button.of(Pictures.CAMPAIGN)");
        screens.put("REWARD", "Setup.named(\"Reward\").popup()");
        screens.put("REWARD.reward", "Mark.of(Pictures.REWARD)");
        screens.put("CAMPAIGN", "Setup.named(\"Campaign\").from(Screens.HOME.campaign)");

        screens.put("DETAILS", "Setup.named(\"Details\").from(Screens.CAMPAIGN.chest).overlay()");
        screens.put("CAMPAIGN.chest", "Button.of(Pictures.CHEST)");

        MapShape map = MapSeeds.shape(screens, Map.of());
        assertEquals(List.of(new Choice("HOME", "Home", "home_map"), new Choice("CAMPAIGN", "Campaign", null),
                new Choice("DETAILS", "Details", null)), ScreenEditors.choices(map, false));
        assertEquals(List.of("HOME", "REWARD", "CAMPAIGN", "DETAILS"),
                ScreenEditors.choices(map, true).stream().map(Choice::constant).toList());
    }

    /** A plan presses what is on a window a button opened; a window the game opens has only its way out to offer. */
    @Test
    void the_inputs_of_a_window_a_button_opens_are_offered() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.chest", "Button.of(Pictures.CHEST)");
        screens.put("DETAILS", "Setup.named(\"Details\").from(Screens.HOME.chest).overlay()");
        screens.put("DETAILS.buy", "Button.of(Pictures.BUY)");
        screens.put("REWARD", "Setup.named(\"Reward\").overlay()");
        screens.put("REWARD.claim", "Button.of(Pictures.CLAIM)");
        MapShape map = MapSeeds.shape(screens, Map.of());

        assertEquals(List.of("HOME", "DETAILS"), InputPicker.offered(map, Button.class).stream()
                .map(MapShape.ScreenShape::constant).toList());
        assertEquals(List.of("HOME", "DETAILS", "REWARD"), InputPicker.offered(map, Input.class).stream()
                .map(MapShape.ScreenShape::constant).toList());
    }
}
