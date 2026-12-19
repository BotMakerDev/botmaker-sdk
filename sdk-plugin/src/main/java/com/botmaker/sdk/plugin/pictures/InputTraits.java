// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Drag;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * How an input the bot wrote acts, in a map card's words, read off its calls (plan {@code
 * 2026-12-14-tools-read-expr-parts.md} phase 2b): {@code reads "Claim"}, {@code dragged onto slot, 800 ms}, {@code types
 * the secret Login::password, then Enter}, {@code wheel -5, step 120px, settles in 400 ms}. Only plain values are read
 * (a picture, a scroll, an area, a drag); a parameter or a method is named as written, never asked.
 */
public final class InputTraits {

    private static final Ref.Of1<Runnable, Custom> CUSTOM_OF = Custom::of;
    private static final Ref.Of2<Button, List<ImageTemplate>, Button> UNLIKE = Button::unlike;
    private static final Ref.Of2<Strip, Scroll, Strip> STRIP_SCROLL = Strip::scroll;
    private static final Ref.Of1<Tree, Tree> DRAGGED = Tree::dragged;
    private static final Ref.Of2<Tree, Integer, Tree> WHEEL = Tree::wheel;
    private static final Ref.Of2<Scrolling, Scroll, Scrolling> AREA_SCROLL = Scrolling::scroll;
    private static final Ref.Of2<Scrolling, Axes, Scrolling> AXES = Scrolling::axes;
    private static final Ref.Of2<Scrolling, String, Scrolling> CONTENT = Scrolling::content;
    private static final Ref.Of2<Scrolling, Double, Scrolling> WIDE = Scrolling::wide;
    private static final Ref.Of2<Scrolling, Double, Scrolling> TALL = Scrolling::tall;
    private static final Ref.Of1<Scrolling, Scrolling> ENDLESS = Scrolling::endless;
    private static final Ref.Of2<Scrolling, String, Scrolling> VIEWS = Scrolling::views;
    private static final Ref.Of2<Scrolling, Integer, Scrolling> COLUMNS = Scrolling::columns;
    private static final Ref.Of2<Scrolling, Integer, Scrolling> ROWS = Scrolling::rows;

    /** Every call saying what a field types; the last written is the one that counts. */
    private static final List<Ref> TYPINGS = List.of(InputExprs.TYPES, InputExprs.TYPED, InputExprs.TYPES_PARAMETER,
            InputExprs.TYPES_SECRET, InputExprs.FIELD_TYPING);

    private InputTraits() {}

    /** What {@code input} does when pressed, as a card's row says it; {@code ""} for a key, or a plain press. */
    public static String of(Expr<?> input) {
        String traits = "";
        if (input.is(Button.class)) traits = button(input);
        else if (input.is(TextField.class)) traits = field(input.as(TextField.class));
        else if (input.is(Strip.class)) traits = InputTraits.<Scroll>last(input.as(Strip.class), STRIP_SCROLL)
                .or(() -> input.args(SetupExprs.STRIP_OF).stream().findFirst().flatMap(SdkExprs::value)
                        .map(Scroll.class::cast)).map(InputTraits::scrolled).orElse("");
        else if (input.is(Tree.class)) traits = tree(input);
        else if (input.is(Scrolling.class)) traits = area(input);
        else if (input.is(Custom.class)) traits = input.args(CUSTOM_OF).stream().findFirst().flatMap(Expr::label)
                .orElse("");
        List<String> unlike = input.is(Button.class) ? InputTraits.<Expr<?>>lastArg(input.as(Button.class), UNLIKE)
                .map(list -> MapShape.pictures(list).stream().flatMap(p -> MapShape.id(p).stream()).toList())
                .orElse(List.of()) : List.of();
        if (unlike.isEmpty()) return traits;
        String said = "unlike " + String.join(", ", unlike);
        return traits.isEmpty() ? said : traits + ", " + said;
    }

    /** How a strip or an area scrolls, as try_input measured it: {@code wheel -5, step 120px, settles in 400 ms}. */
    public static String scrolled(Scroll scroll) {
        return scroll.label() + (scroll.step() == 0 ? ", not measured" : ", step " + scroll.step() + "px, settles in "
                + scroll.settle().toMillis() + " ms");
    }

    private static String button(Expr<?> input) {
        Expr<Button> button = input.as(Button.class);
        Optional<String> words = InputWords.words(input);
        if (words.isPresent()) {
            Gesture gesture = InputTraits.<Gesture>last(button, InputExprs.GESTURE)
                    .orElse(button.has(InputExprs.HOLD) ? Gesture.HOLD : Gesture.CLICK);
            return "reads " + words.get().substring("text ".length()) + (gesture == Gesture.CLICK ? ""
                    : ", " + gesture.displayName().toLowerCase(Locale.ROOT));
        }
        if (InputWords.drags(button)) return drag(button);
        if (InputWords.types(button)) {
            return InputTraits.<Typing>last(button, InputExprs.TYPING)
                    .map(t -> typing(t.text() == null ? null : t.text().text(), null, t.parameter() != null,
                            t.secret(), t.submits()))
                    .orElse(typing(null, null, true, false, false));
        }
        if (button.has(InputExprs.CYCLING)) return "cycling";
        return InputWords.repeats(input).isEmpty() ? "" : "repeated";
    }

    /** Where a drag lets go: {@code dragged onto slot_empty}, {@code dragged onto area 1.2, 0 from slot, 800 ms}. */
    private static String drag(Expr<Button> button) {
        Ref drop = button.last(List.of(InputExprs.DRAG, InputExprs.DRAGS_ONTO, InputExprs.DRAGS_INTO)).orElseThrow();
        Optional<Drag> written = last(button, InputExprs.DRAG);
        String target = drop.equals(InputExprs.DRAG) ? written.map(Drag::target).orElse("?")
                : drop.equals(InputExprs.DRAGS_ONTO) ? InputTraits.<ImageTemplate>last(button, InputExprs.DRAGS_ONTO)
                .map(ImageTemplate::id).orElse("?")
                : InputTraits.<Area>last(button, InputExprs.DRAGS_INTO).map(area -> "area " + area.said()).orElse("?");
        Optional<Duration> time = InputTraits.<Duration>last(button, InputExprs.DRAG_TIME)
                .or(() -> written.map(Drag::time)).filter(t -> !Button.DRAG_TIME.equals(t));
        return "dragged onto " + target + time.map(t -> ", " + t.toMillis() + " ms").orElse("");
    }

    /** What a text field types: its text, a parameter by reference, else the body's. */
    private static String field(Expr<TextField> field) {
        Optional<Ref> source = field.last(TYPINGS);
        Optional<Typing> typing = last(field, InputExprs.FIELD_TYPING);
        boolean submits = field.has(InputExprs.SUBMITTING) || typing.filter(Typing::submits).isPresent();
        Ref from = source.orElse(InputExprs.TYPED);
        if (from.equals(InputExprs.TYPES_PARAMETER) || from.equals(InputExprs.TYPES_SECRET)) {
            String reference = InputTraits.<Expr<?>>lastArg(field, from).flatMap(Expr::label).orElse(null);
            return typing(null, reference, true, from.equals(InputExprs.TYPES_SECRET), submits);
        }
        if (from.equals(InputExprs.TYPES)) {
            return typing(InputTraits.<Words>last(field, InputExprs.TYPES).map(Words::text).orElse(null), null, false,
                    false, submits);
        }
        if (from.equals(InputExprs.FIELD_TYPING)) {
            return typing.map(t -> typing(t.text() == null ? null : t.text().text(), null, t.parameter() != null,
                    t.secret(), submits)).orElse(typing(null, null, true, false, submits));
        }
        return typing(null, null, false, false, submits);
    }

    /**
     * The parameter the field {@code part} types, as the host labels it ({@code Login › password}, or the reference as
     * written), when that is the last of the calls saying what it types; empty for any other part, and for a
     * parameter the bot does not name.
     */
    public static Optional<String> typedParameter(Expr<?> part) {
        // A call is asked only of a part it is a step of: on any other it is refused, not absent.
        if (!part.is(TextField.class)) return Optional.empty();
        Expr<TextField> field = part.as(TextField.class);
        return field.last(TYPINGS)
                .filter(call -> call.equals(InputExprs.TYPES_PARAMETER) || call.equals(InputExprs.TYPES_SECRET))
                .flatMap(call -> InputTraits.<Expr<?>>lastArg(field, call)).flatMap(Expr::label);
    }

    /**
     * {@code types "Dragons", then Enter}, {@code types the secret Login::password}, {@code types a parameter} when it
     * cannot be named, {@code types the body's text}.
     */
    static String typing(String text, String reference, boolean parameter, boolean secret, boolean submits) {
        String what;
        if (parameter) {
            what = (reference == null ? "a " : "the ") + (secret ? "secret" : "parameter")
                    + (reference == null ? "" : " " + reference);
        } else {
            what = text == null ? "the body's text" : "\"" + text + "\"";
        }
        return "types " + what + (submits ? ", then Enter" : "");
    }

    /** {@code dragged, 3 nodes}, {@code wheel 2, 3 nodes, 1 not placed}. */
    private static String tree(Expr<?> input) {
        Expr<Tree> tree = input.as(Tree.class);
        List<Node> nodes = InputWords.held(input).flatMap(SdkExprs::value).filter(List.class::isInstance)
                .map(list -> ((List<?>) list).stream().map(Node.class::cast).toList()).orElse(List.of());
        int wheel = InputTraits.<Integer>last(tree, WHEEL).orElse(0);
        boolean dragged = tree.last(List.of(DRAGGED, WHEEL)).filter(DRAGGED::equals).isPresent();
        List<String> unplaced = Tree.of(nodes).unplaced();
        return (dragged ? "dragged, " : wheel != 0 ? "wheel " + wheel + ", " : "") + nodes.size() + " nodes"
                + (unplaced.isEmpty() ? "" : ", " + unplaced.size() + " not placed");
    }

    /** {@code area vertical from list, wheel -5, not measured, views 2 x 3}, as the area's own calls say. */
    private static String area(Expr<?> input) {
        Expr<Scrolling> area = input.as(Scrolling.class);
        List<Expr<?>> made = input.args(SetupExprs.SCROLLING_OF);
        Optional<Scrolling> box = made.isEmpty() ? Optional.empty() : SdkExprs.value(made.getFirst())
                .map(a -> Scrolling.of((Area) a, Scroll.wheel(-1)));
        if (box.isEmpty()) return "area";
        Scrolling stand = box.get();
        Optional<Axes> axes = last(area, AXES);
        if (axes.isPresent()) stand = stand.axes(axes.get());
        Optional<Scroll> scroll = InputTraits.<Scroll>last(area, AREA_SCROLL)
                .or(() -> made.size() < 2 ? Optional.empty() : SdkExprs.value(made.get(1)).map(Scroll.class::cast));
        boolean endless = area.has(ENDLESS);
        String shape;
        if (area.has(VIEWS)) {
            shape = ", views " + InputTraits.<Integer>last(area, COLUMNS).orElse(0) + " x "
                    + InputTraits.<Integer>last(area, ROWS).orElse(0) + (endless ? ", endless" : "");
        } else if (area.has(CONTENT)) {
            shape = ", content " + InputTraits.<Double>last(area, WIDE).orElse(0d) + " x "
                    + InputTraits.<Double>last(area, TALL).orElse(0d) + " boxes" + (endless ? ", endless" : "");
        } else {
            shape = ", not surveyed";
        }
        return stand.label() + ", " + scroll.map(InputTraits::scrolled).orElse("?") + shape;
    }

    /** The value of {@code call}'s last writing, when it is a plain one. */
    @SuppressWarnings("unchecked")
    private static <V> Optional<V> last(Expr<?> input, Ref call) {
        return InputTraits.<Expr<?>>lastArg(input, call).flatMap(SdkExprs::value).map(value -> (V) value);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Expr<?>> Optional<E> lastArg(Expr<?> input, Ref call) {
        List<Expr<?>> args = input.allArgs(call);
        return args.isEmpty() ? Optional.empty() : Optional.of((E) args.getLast());
    }
}
