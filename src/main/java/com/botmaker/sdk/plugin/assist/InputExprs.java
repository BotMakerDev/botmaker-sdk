// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.bot.params.Params;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Drag;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * A screen's input edited as the bot wrote it (2026-12-13, plan {@code 2026-12-13-plugin-expressions.md} phase 5):
 * what it says of itself (tried, never, locked, at times), how a button is pressed, dragged, placed or typed into, each
 * named by method reference, so the bot's other calls, its constants and its comments stay. Each edit takes and gives
 * an {@code Expr<Input>}; one of a kind's own steps takes it {@link Expr#as} that kind first.
 */
public final class InputExprs {

    // What every input says of itself, Input's own steps: a Button's .tried() is one of them.
    static final Ref.Of1<Input, Input> TRIED = Input::tried;
    static final Ref.Of2<Input, String, Input> FAILED = Input::failed;
    static final Ref.Of1<Input, Input> LEAVING = Input::leaving;
    static final Ref.Of1<Input, Input> INFO = Input::info;
    static final Ref.Of2<Input, String, Input> NEVER = Input::never;
    static final Ref.Of2<Input, Verdict, Input> VERDICT = Input::verdict;
    static final Ref.Of1<Input, Input> OCCASIONAL = Input::occasional;
    static final Ref.Of2<Input, ImageTemplate, Input> LOCKED = Input::locked;
    static final Ref.Of2<Input, BooleanSupplier, Input> WHEN = Input::when;

    // A button's steps; typed, since each name is its reader too.
    static final Ref.Of2<Button, Gesture, Button> GESTURE = Button::gesture;
    static final Ref.Of2<Button, Duration, Button> HOLD = Button::hold;
    static final Ref.Of2<Button, Drag, Button> DRAG = Button::drag;
    static final Ref.Of2<Button, ImageTemplate, Button> DRAGS_ONTO = Button::dragsOnto;
    static final Ref.Of2<Button, Area, Button> DRAGS_INTO = Button::dragsInto;
    static final Ref.Of2<Button, Duration, Button> DRAG_TIME = Button::dragTime;
    static final Ref.Of2<Button, Place, Button> PLACE = Button::place;
    static final Ref.Of2<Button, Typing, Button> TYPING = Button::typing;
    static final Ref.Of2<Button, List<Look>, Button> LOOKS = Button::looks;

    // A text field's typing and place.
    static final Ref.Of2<TextField, Words, TextField> TYPES = TextField::types;
    static final Ref.Of1<TextField, TextField> TYPED = TextField::typed;
    static final Ref.Of1<TextField, TextField> SUBMITTING = TextField::submitting;
    static final Ref.Of1<TextField, TextField> CLEARING = TextField::clearing;
    static final Ref.Of2<TextField, Typing, TextField> FIELD_TYPING = TextField::typing;
    static final Ref.Of2<TextField, Place, TextField> FIELD_PLACE = TextField::place;
    static final Ref.Of2<TextField, Params.Of<Object, Object>, TextField> TYPES_PARAMETER = TextField::typesParameter;
    static final Ref.Of2<TextField, Params.Of<Object, Secret>, TextField> TYPES_SECRET = TextField::typesSecret;

    // The factories a button and a text field are both made by, pair by pair; read by has and args.
    static final Ref.Of1<ImageTemplate, Button> BUTTON_OF = Button::of;
    static final Ref.Of1<Caption, Button> BUTTON_OF_WORDS = Button::of;
    static final Ref.Of1<Finder, Button> BUTTON_BY = Button::of;
    static final Ref.Of3<ImageTemplate, Double, Double, Button> BUTTON_BESIDE = Button::beside;
    static final Ref.Of1<List<ImageTemplate>, Button> CYCLING = Button::cycling;
    static final Ref.Of1<ImageTemplate, TextField> FIELD_OF = TextField::of;
    static final Ref.Of1<Caption, TextField> FIELD_OF_WORDS = TextField::of;
    static final Ref.Of1<Finder, TextField> FIELD_BY = TextField::of;
    static final Ref.Of3<ImageTemplate, Double, Double, TextField> FIELD_BESIDE = TextField::beside;
    private static final List<List<Ref>> KINDS = List.of(List.of(BUTTON_OF, FIELD_OF),
            List.of(BUTTON_OF_WORDS, FIELD_OF_WORDS), List.of(BUTTON_BY, FIELD_BY), List.of(BUTTON_BESIDE, FIELD_BESIDE));

    // Places, by the anchor they are measured from.
    static final Ref.Of1<ImageTemplate, Place> ABOVE = Place::above;
    static final Ref.Of1<ImageTemplate, Place> BELOW = Place::below;
    static final Ref.Of1<ImageTemplate, Place> LEFT_OF = Place::leftOf;
    static final Ref.Of1<ImageTemplate, Place> RIGHT_OF = Place::rightOf;
    static final Ref.Of1<ImageTemplate, Place> NEAREST = Place::nearest;
    static final Ref.Of2<ImageTemplate, ImageTemplate, Place> BETWEEN = Place::between;
    static final Ref.Of1<Caption, Place> ABOVE_WORDS = Place::above;
    static final Ref.Of1<Caption, Place> BELOW_WORDS = Place::below;
    static final Ref.Of1<Caption, Place> LEFT_OF_WORDS = Place::leftOf;
    static final Ref.Of1<Caption, Place> RIGHT_OF_WORDS = Place::rightOf;
    static final Ref.Of1<Caption, Place> NEAREST_WORDS = Place::nearest;

    /** What says an input's outcome when tried: taken off when it is cut again. */
    private static final List<Ref> OUTCOMES = List.of(TRIED, LEAVING, FAILED, NEVER, LOCKED);

    /** What a button says of how it is dragged. */
    private static final List<Ref> DRAGS = List.of(DRAG, DRAGS_ONTO, DRAGS_INTO, DRAG_TIME);

    /** What a button says of how it is pressed instead of a click: a gesture, a hold, a drag. */
    private static final List<Ref> PRESSES = List.of(GESTURE, HOLD, DRAG, DRAGS_ONTO, DRAGS_INTO, DRAG_TIME);

    /** What a button alone says, which a text field cannot. */
    private static final List<Ref> BUTTON_ONLY = List.of(GESTURE, HOLD, DRAG, DRAGS_ONTO, DRAGS_INTO, DRAG_TIME, LOOKS,
            TYPING);

    /** What a text field says of its typing. */
    private static final List<Ref> FIELD_TYPINGS = List.of(TYPES, TYPED, SUBMITTING, CLEARING, FIELD_TYPING);

    private InputExprs() {}

    // ---- what any input says of itself -----------------------------------------------------------------------

    /**
     * {@code input} as it was cut, untried: its calls saying tried, leaving, failed, never and locked taken out, a
     * never verdict too, the rest kept; free or spends stay, which say what it costs.
     */
    public static Expr<Input> untried(Expr<Input> input) {
        return input.removeAll(OUTCOMES).removeWhen(VERDICT, verdict -> verdict instanceof Verdict.Never);
    }

    /** {@code input} tried, opening no screen. */
    public static Expr<Input> tried(Expr<Input> input) {
        return untried(input).add(TRIED);
    }

    /** {@code input} going to a screen mapped already that it is no way into. */
    public static Expr<Input> leaving(Expr<Input> input) {
        return untried(input).add(LEAVING);
    }

    /** {@code input} never pressed because {@code why}. */
    public static Expr<Input> never(Expr<Input> input, String why) {
        return untried(input).add(NEVER, Expr.of(why));
    }

    /** {@code input} locked on this account, {@code proof} showing at its place. */
    public static Expr<Input> locked(Expr<Input> input, Expr<ImageTemplate> proof) {
        return untried(input).add(LOCKED, proof);
    }

    /** {@code input} only telling, or not ({@code info} false). */
    public static Expr<Input> info(Expr<Input> input, boolean info) {
        return info ? input.ensure(INFO) : input.remove(INFO);
    }

    /** {@code input} shown only at times, or always ({@code sometimes} false: when it is there goes too). */
    public static Expr<Input> sometimes(Expr<Input> input, boolean sometimes) {
        if (!sometimes) return input.removeAll(List.of(OCCASIONAL, WHEN));
        return input.has(WHEN) ? input : input.ensure(OCCASIONAL);
    }

    /** {@code input} there only while {@code when} answers true; null: nothing says when. */
    public static Expr<Input> when(Expr<Input> input, BooleanSupplier when) {
        Expr<BooleanSupplier> written = when == null ? null : Expr.of(when);
        return input.edited(in -> in.when(when), x -> x.setOrRemove(WHEN, written),
                written == null ? null : x -> x.add(WHEN, written));
    }

    // ---- how a button is pressed -------------------------------------------------------------------------------

    /**
     * {@code input}, a button, pressed by {@code gesture}, a hold held {@code hold} when given, else as long as it was.
     *
     * @throws IllegalArgumentException for an input that is no button
     */
    public static Expr<Input> gestured(Expr<Input> input, Gesture gesture, Duration hold) {
        boolean held = gesture == Gesture.HOLD && hold != null;
        UnaryOperator<Expr<Button>> pressed = x -> held ? x.add(HOLD, Expr.of(hold)) : x.add(GESTURE, Expr.of(gesture));
        return input.as(Button.class)
                .edited(b -> held ? b.hold(hold) : b.gesture(gesture), x -> pressed.apply(x.removeAll(PRESSES)),
                        pressed)
                .as(Input.class);
    }

    /** {@code input}, a button, pressed by its gesture again, dragged no more. */
    public static Expr<Input> undragged(Expr<Input> input) {
        return input.as(Button.class).edited(b -> b.drag(null), x -> x.removeAll(DRAGS), null).as(Input.class);
    }

    /**
     * {@code input}, a button, dragged onto {@code onto} (written {@code ontoExpr}, as the bot names it) or into {@code
     * into}, the other null; the move taking {@code time}, or as long as it took when null.
     *
     * @throws Expr.Refused for {@code onto} without how the bot names it
     */
    public static Expr<Input> dragged(Expr<Input> input, ImageTemplate onto, Expr<ImageTemplate> ontoExpr, Area into,
                                      Duration time) {
        if (onto != null && ontoExpr == null) throw new Expr.Refused("the picture it drags onto is none of the bot's.");
        UnaryOperator<Expr<Button>> drop = x -> onto != null ? x.add(DRAGS_ONTO, ontoExpr)
                : x.add(DRAGS_INTO, Expr.of(into));
        return input.as(Button.class).edited(b -> {
            Button now = onto != null ? b.dragsOnto(onto) : b.dragsInto(into);
            return time == null ? now : now.dragTime(time);
        }, x -> {
            // A time kept goes after the drag it times: before it, it times no drag.
            Expr<Duration> took = time != null ? Expr.of(time) : x.arg(DRAG_TIME).orElse(null);
            Expr<Button> now = drop.apply(x.removeAll(DRAGS));
            return took == null ? now : now.add(DRAG_TIME, took);
        }, x -> time == null ? drop.apply(x) : drop.apply(x).add(DRAG_TIME, Expr.of(time))).as(Input.class);
    }

    /**
     * {@code input}, a button or a text field, only ever found where {@code place} says, written {@code written}; null:
     * anywhere.
     *
     * @throws Expr.Refused for an input of another kind
     */
    public static Expr<Input> placed(Expr<Input> input, Place place, Expr<Place> written) {
        Input was = readable(input);
        if (was instanceof TextField) {
            return input.as(TextField.class).edited(f -> f.place(place), x -> x.setOrRemove(FIELD_PLACE, written),
                    written == null ? null : x -> x.add(FIELD_PLACE, written)).as(Input.class);
        }
        if (was instanceof Button) {
            return input.as(Button.class).edited(b -> b.place(place), x -> x.setOrRemove(PLACE, written),
                    written == null ? null : x -> x.add(PLACE, written)).as(Input.class);
        }
        throw new Expr.Refused("only a button or a text field is found by its place.");
    }

    /**
     * {@code place} as its factory call, its anchor picture as the bot names it ({@code anchor}, {@code other} for
     * between) or its words: {@code Place.rightOf(Pictures.TITLE)}. Null for none.
     */
    public static Expr<Place> place(Place place, Expr<ImageTemplate> anchor, Expr<ImageTemplate> other) {
        if (place == null) return null;
        if (place.words() != null) {
            Expr<Caption> words = Expr.of(place.words());
            return switch (place.side()) {
                case ABOVE -> Expr.call(ABOVE_WORDS, words);
                case BELOW -> Expr.call(BELOW_WORDS, words);
                case LEFT_OF -> Expr.call(LEFT_OF_WORDS, words);
                case RIGHT_OF -> Expr.call(RIGHT_OF_WORDS, words);
                case NEAREST -> Expr.call(NEAREST_WORDS, words);
                case BETWEEN, UNKNOWN -> throw new Expr.Refused("words place a button above, below, left of, right "
                        + "of or nearest them.");
            };
        }
        return switch (place.side()) {
            case ABOVE -> Expr.call(ABOVE, anchor);
            case BELOW -> Expr.call(BELOW, anchor);
            case LEFT_OF -> Expr.call(LEFT_OF, anchor);
            case RIGHT_OF -> Expr.call(RIGHT_OF, anchor);
            case NEAREST -> Expr.call(NEAREST, anchor);
            case BETWEEN -> Expr.call(BETWEEN, anchor, other);
            case UNKNOWN -> null;
        };
    }

    // ---- what a button types -------------------------------------------------------------------------------------

    /**
     * {@code input} typing as {@code typing} says, {@code text} its words as the bot names them: a button becomes a
     * text field by the factory of the same finder ({@code Button.of(Pictures.NAME)} is {@code
     * TextField.of(Pictures.NAME)}), a text field typing nothing a button again, its other calls kept.
     *
     * @throws Expr.Refused for an input that is neither, a button found in a way a text field is not, or one that
     *                      says what a text field cannot (a gesture, a drag, its looks)
     */
    public static Expr<Input> typing(Expr<Input> input, Typing typing, Expr<Words> text) {
        Input was = readable(input);
        if (was instanceof Button && typing == null) {
            return input.as(Button.class).edited(b -> b.typing(null), x -> x.remove(TYPING), null).as(Input.class);
        }
        if (was instanceof TextField && typing != null) {
            return input.as(TextField.class).edited(f -> f.typing(typing), x -> typed(x, typing, text), null)
                    .as(Input.class);
        }
        if (was instanceof Button) {
            return input.edited(in -> ((Button) in).field(typing),
                    x -> typed(madeAs(x.as(Button.class).removeAll(BUTTON_ONLY).as(Input.class), 0, 1)
                            .as(TextField.class), typing, text)
                            .as(Input.class), null);
        }
        if (was instanceof TextField) {
            return input.edited(in -> ((TextField) in).button().typing(null),
                    x -> madeAs(x.as(TextField.class).removeAll(FIELD_TYPINGS).as(Input.class), 1, 0)
                            .as(Input.class), null);
        }
        throw new Expr.Refused("only a button or a text field is typed into.");
    }

    /** {@code field}'s typing calls in place of the ones it had, saying {@code typing}. */
    private static Expr<TextField> typed(Expr<TextField> field, Typing typing, Expr<Words> text) {
        // A parameter typed stays as written unless the typing names none: no plugin builds a parameter's reference.
        Expr<TextField> now = field.removeAll(FIELD_TYPINGS);
        if (typing.parameter() == null) now = now.removeAll(List.of(TYPES_PARAMETER, TYPES_SECRET));
        if (text != null) now = now.add(TYPES, text);
        if (typing.submits()) now = now.add(SUBMITTING);
        if (typing.clears()) now = now.add(CLEARING);
        return now;
    }

    /** {@code input} made by the factory of its pair at {@code to}, in place of the one at {@code from} it has. */
    private static Expr<Input> madeAs(Expr<Input> input, int from, int to) {
        for (List<Ref> pair : KINDS) {
            if (input.has(pair.get(from))) return input.made(pair.get(to), input.args(pair.get(from)));
        }
        throw new Expr.Refused("it is found in a way only a " + (from == 0 ? "button" : "text field")
                + " is: change it in the Java.");
    }

    // ---- cycling ---------------------------------------------------------------------------------------------------

    /**
     * {@code input}, a button, stepping through its looks on each press, or not: said by its factory, so {@code
     * Button.of(Pictures.SPEED)} becomes {@code Button.cycling(List.of(Pictures.SPEED))}, its other calls kept, and
     * back to the cycle's first picture.
     *
     * @throws Expr.Refused for a button made otherwise, which cannot cycle
     * @throws IllegalArgumentException for an input that is no button
     */
    public static Expr<Input> cycles(Expr<Input> input, boolean cycles) {
        Expr<Button> button = input.as(Button.class);
        if (cycles) {
            if (button.has(CYCLING)) return input;
            List<Expr<?>> picture = button.args(BUTTON_OF);
            if (picture.isEmpty()) throw new Expr.Refused("only a button of a picture cycles through its looks.");
            return button.made(CYCLING, List.of(Expr.list(List.of(picture.getFirst())))).as(Input.class);
        }
        List<Expr<?>> cycle = button.args(CYCLING);
        if (cycle.isEmpty()) return input;
        List<Expr<?>> looks = cycle.getFirst().elements();
        if (looks.isEmpty()) throw new Expr.Refused("its cycle is written in a way this edit cannot read.");
        return button.made(BUTTON_OF, List.of(looks.getFirst())).as(Input.class);
    }

    // ---- reading -----------------------------------------------------------------------------------------------

    /** What {@code input} evaluates to; refused when it cannot be read here. */
    private static Input readable(Expr<Input> input) {
        try {
            return input.value();
        } catch (Expr.Unreadable unread) {
            throw new Expr.Refused("it cannot be read here: change it in the Java.");
        }
    }
}
