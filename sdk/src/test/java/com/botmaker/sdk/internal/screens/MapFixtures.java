// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Maps for the tests, as Studio's tools read them: each screen a setup and its inputs, each input a field named after
 * what it acts on ({@code campaign} for the button of {@code campaign.png}, {@code key_escape}, {@code stall_list}),
 * and an input another screen names a reference to that field ({@link #ref}).
 */
public final class MapFixtures {

    private MapFixtures() {}

    /** A bot's own state that a run presses through: {@code States.Presses.BADGE}, as Studio holds it. */
    public static final ButtonState BADGE = BotConstants.state(ButtonState.PRESSES, "BADGE");

    /** A bot's own state that stops a press: {@code States.Blocks.MAXED}, as Studio holds it. */
    public static final ButtonState MAXED = BotConstants.state(ButtonState.BLOCKS, "MAXED");

    public static ImageTemplate picture(String id) {
        return new ImageTemplate("images/" + id + ".png");
    }

    /**
     * An area beside the picture {@code anchor}, {@code offsetX} and {@code offsetY} of its widths and heights from its
     * corner, {@code sizeX} by {@code sizeY} of them: for a test that reads where it is, its anchor found on a frame.
     */
    public static Area area(String anchor, double offsetX, double offsetY, double sizeX, double sizeY) {
        return Area.of(picture(anchor), offsetX, offsetY, sizeX, sizeY);
    }

    /** An area of a stand-in anchor, told apart by its numbers: for a test that never reads where it is. */
    public static Area area(double offsetX, double offsetY, double sizeX, double sizeY) {
        return area("anchor", offsetX, offsetY, sizeX, sizeY);
    }

    /** A screen's markers: the pictures {@code ids}. */
    public static List<ImageTemplate> marks(String... ids) {
        return Arrays.stream(ids).map(MapFixtures::picture).toList();
    }

    public static Button click(String id) {
        return Button.of(picture(id));
    }

    /** The field {@code field} of the screen {@code screen}, as a setup names it. */
    public static Button ref(String screen, String field) {
        return BotConstants.input(screen, field);
    }

    /** A screen of {@code setup} holding {@code inputs}, each a field named by {@link #fieldOf}. */
    public static MapScreen screen(Setup setup, Input... inputs) {
        Map<String, Input> fields = new LinkedHashMap<>();
        for (Input input : inputs) fields.put(fieldOf(input), input);
        return new MapScreen(setup, fields);
    }

    /** A screen of {@code setup} told by {@code marks}, each a {@code Mark} field {@code mark_<id>}, holding {@code inputs}. */
    public static MapScreen screen(List<ImageTemplate> marks, Setup setup, Input... inputs) {
        return told(marks, screen(setup, inputs));
    }

    /** {@code screen} told by {@code marks} too, each a {@code Mark} field {@code mark_<id>}. */
    public static MapScreen told(List<ImageTemplate> marks, MapScreen screen) {
        MapScreen now = screen;
        for (ImageTemplate mark : marks) now = now.withMark("mark_" + mark.id(), Mark.of(mark));
        return now;
    }

    /** A screen called {@code name} holding {@code inputs}. */
    public static MapScreen screen(String name, Input... inputs) {
        return screen(Setup.named(name), inputs);
    }

    /** The field an input is named by here: its picture's id, {@code key_<key>}, or its first member's {@code _list}. */
    public static String fieldOf(Input input) {
        return switch (input) {
            case Button words when words.isWords() ->
                    "text_" + words.caption().words().text().toLowerCase(Locale.ROOT);
            case Button button -> button.picture().id();
            case TextField field -> field.picture().id();
            case Hotkey hotkey -> "key_" + hotkey.key().name().toLowerCase(Locale.ROOT);
            case Custom ignored -> "custom";
            case Scrolling area -> area.box().isOfFrame() && !area.members().isEmpty()
                    ? area.members().getFirst().id() + "_list" : "area";
        };
    }

    /** {@code screen} with {@code inputs} too, or in place of its fields of the same name. */
    public static MapScreen with(MapScreen screen, Input... inputs) {
        MapScreen now = screen;
        for (Input input : inputs) now = now.withInput(fieldOf(input), input);
        return now;
    }

    /** A list scrolled by {@code scroll}: an area of the whole frame holding {@code members}, placed nowhere yet. */
    public static Scrolling list(Scroll scroll, List<ImageTemplate> members) {
        return Scrolling.of(Area.ofFrame(0, 0, 1, 1), scroll).members(members);
    }

    /** The hotkey {@code key}. */
    public static Hotkey key(Key key) {
        return Hotkey.of(key);
    }
}
