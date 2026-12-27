// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.List;
import java.util.Optional;

/**
 * An input the bot wrote as a window's row names it, read off its calls (2026-12-16, plan {@code
 * 2026-12-14-tools-read-expr-parts.md} phase 2b): the words each input's own {@code label()} says when the bot runs,
 * said here without evaluating the input.
 */
public final class InputWords {

    private static final Ref.Of1<Key, Hotkey> HOTKEY_OF = Hotkey::of;
    private static final Ref.Of1<Combo, Hotkey> HOTKEY_OF_COMBO = Hotkey::of;
    private static final Ref.Of2<Params.Of<Object, Object>, Area, Caption> SAYING = Caption::saying;
    private static final Ref.Of2<Scrolling, Axes, Scrolling> AXES = Scrolling::axes;
    private static final Ref.Of2<Hotkey, Combo, Hotkey> COMBO = Hotkey::combo;
    private static final Ref.Of2<Scrolling, List<ImageTemplate>, Scrolling> AREA_MEMBERS = Scrolling::members;
    /** {@link Scrolling#members}' name until 2026-12-12, which a bot may still write. */
    @SuppressWarnings("removal")
    private static final Ref.Of2<Scrolling, List<ImageTemplate>, Scrolling> AREA_HOLDING = Scrolling::holding;
    private static final Ref.Of2<Button, Grid, Button> GRID = Button::grid;

    /** What a button whose words, picture or node cannot be read here is called, as {@link Button#label} says. */
    private static final String UNKNOWN = "?";

    private InputWords() {}

    /** The row a picker shows {@code input} on: {@code button, repeated}, {@code drag}, {@code area vertical}. */
    public static String row(Expr<?> input) {
        if (input.is(Button.class)) {
            Expr<Button> button = input.as(Button.class);
            if (words(input).isPresent()) return label(input);
            return (drags(button) ? "drag" : types(button) ? "text field" : "button") + repeats(input);
        }
        if (input.is(TextField.class)) return "text field" + repeats(input);
        return label(input);
    }

    /** What {@code input} is called: its picture's name, {@code text "Claim"}, {@code key Q}, {@code custom code}. */
    public static String label(Expr<?> input) {
        if (input.is(Custom.class)) return "custom code";
        if (input.is(Hotkey.class)) return hotkey(input).map(Hotkey::label).orElse("key " + UNKNOWN);
        if (input.is(Scrolling.class)) return area(input).map(Scrolling::label).orElse("area");
        Optional<String> words = words(input);
        if (words.isPresent()) return words.get();
        Optional<Finder> finder = PartLooks.finder(input);
        String id = finder.flatMap(PartLooks::usual).map(picture -> picture.id())
                .or(() -> finder.filter(Finder.Query.class::isInstance).map(by -> ((Finder.Query) by).element().shown()))
                .orElse(UNKNOWN);
        if (input.is(Button.class) && input.as(Button.class).has(GRID)) return "cells by " + id;
        return finder.filter(Finder.Beside.class::isInstance).isPresent() ? "beside " + id : id;
    }

    /** {@code text "Claim"} for an input found by words, {@code text the value of Farm › name} for a parameter's. */
    static Optional<String> words(Expr<?> input) {
        if (PartLooks.finder(input).orElse(null) instanceof Finder.Words(Caption caption)) {
            return Optional.of("text " + caption.said());
        }
        return PartLooks.caption(input).map(caption -> "text " + caption.args(SAYING).stream().findFirst()
                .flatMap(Expr::label).map(parameter -> "the value of " + parameter).orElse(UNKNOWN));
    }

    /**
     * The ids of the pictures the area {@code holder} holds with no place yet, by its {@code .members(…)}, as its own
     * {@code has} answers; never the proof it is locked by, nor a part it places.
     */
    public static List<String> memberIds(Expr<?> holder) {
        return unplaced(holder.as(Scrolling.class)).map(list -> ids(MapShape.pictures(list))).orElse(List.of());
    }

    /** The buttons {@code area} holds with no place in it, {@code .members(List.of(…))}, by its last such call. */
    private static Optional<Expr<?>> unplaced(Expr<Scrolling> area) {
        return area.last(List.of(AREA_MEMBERS, AREA_HOLDING)).map(call -> area.allArgs(call).getLast());
    }

    private static List<String> ids(List<Expr<ImageTemplate>> pictures) {
        return pictures.stream().flatMap(picture -> MapShape.id(picture).stream()).toList();
    }

    /** Whether {@code button} is dragged: a gesture, a hold or typing written after takes the drag's place. */
    static boolean drags(Expr<Button> button) {
        List<Ref> drags = List.of(InputExprs.DRAG, InputExprs.DRAGS_ONTO, InputExprs.DRAGS_INTO);
        return button.last(List.of(InputExprs.DRAG, InputExprs.DRAGS_ONTO, InputExprs.DRAGS_INTO, InputExprs.GESTURE,
                InputExprs.HOLD, InputExprs.TYPING)).filter(drags::contains).isPresent();
    }

    static boolean types(Expr<Button> button) {
        return button.last(List.of(InputExprs.TYPING, InputExprs.DRAG, InputExprs.DRAGS_ONTO, InputExprs.DRAGS_INTO))
                .filter(InputExprs.TYPING::equals).isPresent();
    }

    /** {@code , repeated} for a button or field the screen shows more than once. */
    static String repeats(Expr<?> input) {
        boolean repeats = input.is(Button.class)
                ? repeats(input.as(Button.class), Button::repeated, Button::repeats) || input.as(Button.class).has(GRID)
                : repeats(input.as(TextField.class), TextField::repeated, TextField::repeats);
        return repeats ? ", repeated" : "";
    }

    private static <T> boolean repeats(Expr<T> input, Ref.Of1<T, T> repeated, Ref.Of2<T, Boolean, T> repeats) {
        Optional<Ref> last = input.last(List.of(repeated, repeats));
        if (last.filter(repeats::equals).isEmpty()) return last.isPresent();
        return Boolean.TRUE.equals(SdkExprs.value(input.allArgs((Ref) repeats).getLast()).orElse(null));
    }

    private static Optional<Hotkey> hotkey(Expr<?> input) {
        List<Expr<?>> again = input.as(Hotkey.class).allArgs(COMBO);
        if (!again.isEmpty()) return SdkExprs.value(again.getLast()).map(keys -> Hotkey.of((Combo) keys));
        for (Ref factory : List.of(HOTKEY_OF, HOTKEY_OF_COMBO)) {
            if (!input.has(factory)) continue;
            return SdkExprs.value(input.args(factory).getFirst())
                    .map(keys -> keys instanceof Combo combo ? Hotkey.of(combo) : Hotkey.of((Key) keys));
        }
        return Optional.empty();
    }

    /** The area {@code input} scrolls, its box and axes alone. */
    private static Optional<Scrolling> area(Expr<?> input) {
        List<Expr<?>> args = input.args(SetupExprs.SCROLLING_OF);
        if (args.size() != 2) return Optional.empty();
        List<Expr<?>> axes = input.as(Scrolling.class).allArgs(AXES);
        // Its label says nothing of how it scrolls, so any scroll stands for one that has no value here.
        Optional<Scrolling> area = SdkExprs.value(args.getFirst())
                .map(box -> Scrolling.of((Area) box, Scroll.wheel(-1)));
        return axes.isEmpty() ? area : area.map(made -> SdkExprs.value(axes.getLast())
                .map(moved -> made.axes((Axes) moved)).orElse(made));
    }
}
