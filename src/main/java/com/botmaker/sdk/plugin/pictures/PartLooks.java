// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * How a button, a text field or a mark the bot wrote is found, the looks a button shows and whether it tells its
 * screen, read off its calls (2026-12-16, plan {@code 2026-12-14-tools-read-expr-parts.md} phase 2b): the part itself
 * is never evaluated, so one holding a method of the bot reads like any other; a picture, words or look it is given
 * are. Each rule is {@link Button}'s own, which settles them when the bot runs.
 */
public final class PartLooks {

    // Factories and calls that share a reader's name: javac takes none inline.
    private static final Ref.Of1<Element, Button> BUTTON_OF_ELEMENT = Button::of;
    private static final Ref.Of1<Caption, Mark> MARK_OF_WORDS = Mark::of;
    private static final Ref.Of1<Element, Mark> MARK_OF_ELEMENT = Mark::of;
    private static final Ref.Of1<Finder, Mark> MARK_BY = Mark::of;
    private static final Ref.Of2<Button, Finder, Button> FOUND_BY = Button::by;
    private static final Ref.Of2<Button, Grid, Button> GRID = Button::grid;
    private static final Ref.Of2<Button, ImageTemplate, Button> KEEPS = Button::keeps;
    private static final Ref.Of1<Button, Button> MARKING = Button::marking;
    private static final Ref.Of1<Button, Button> ABSENT = Button::absent;
    private static final Ref.Of1<Button, Button> UNMARKED = Button::unmarked;

    private static final List<Ref> BY_PICTURE = List.of(InputExprs.BUTTON_OF, InputExprs.FIELD_OF, SetupExprs.MARK_OF);
    private static final List<Ref> BY_WORDS = List.of(InputExprs.BUTTON_OF_WORDS, InputExprs.FIELD_OF_WORDS,
            MARK_OF_WORDS);
    private static final List<Ref> BY_ELEMENT = List.of(BUTTON_OF_ELEMENT, MARK_OF_ELEMENT);
    private static final List<Ref> BESIDE = List.of(InputExprs.BUTTON_BESIDE, InputExprs.FIELD_BESIDE);
    private static final List<Ref> BY_FINDER = List.of(InputExprs.BUTTON_BY, InputExprs.FIELD_BY, MARK_BY);

    private PartLooks() {}

    /**
     * How {@code part}, a button, a text field or a mark, is found; empty for a part built by a method of the bot, or
     * found by what has no value here (words saying a parameter).
     */
    public static Optional<Finder> finder(Expr<?> part) {
        try {
            if (part.is(Button.class)) {
                List<Expr<?>> by = part.as(Button.class).allArgs(FOUND_BY);
                if (!by.isEmpty()) return Optional.ofNullable((Finder) by.getLast().value());
            }
            return made(part);
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /** The caption {@code part}'s factory finds it by, as written, whether or not it has a value here. */
    static Optional<Expr<?>> caption(Expr<?> part) {
        return given(part, BY_WORDS).map(List::getFirst);
    }

    /** What {@code part}'s factory finds it by. */
    private static Optional<Finder> made(Expr<?> part) {
        Optional<Finder> found = given(part, BY_PICTURE).map(args -> picture(args.getFirst()));
        if (found.isEmpty()) {
            found = given(part, BY_WORDS).map(args -> new Finder.Words((Caption) args.getFirst().value()));
        }
        if (found.isEmpty()) {
            found = given(part, BY_ELEMENT).map(args -> new Finder.Query((Element) args.getFirst().value()));
        }
        if (found.isEmpty()) found = given(part, BY_FINDER).map(args -> (Finder) args.getFirst().value());
        if (found.isEmpty()) {
            found = given(part, BESIDE).map(args -> new Finder.Beside(picture(args.getFirst()),
                    ((Number) args.get(1).value()).doubleValue(), ((Number) args.get(2).value()).doubleValue()));
        }
        return found.or(() -> cycle(part).stream().findFirst().map(Finder.Picture::new));
    }

    private static Finder picture(Expr<?> written) {
        return new Finder.Picture((ImageTemplate) written.value());
    }

    /** The arguments of the one of {@code factories} that builds {@code part}. */
    private static Optional<List<Expr<?>>> given(Expr<?> part, List<Ref> factories) {
        return factories.stream().filter(part::has).findFirst().map(part::args);
    }

    /** The pictures a {@code Button.cycling(…)} shows in turn; none for any other part. */
    private static List<ImageTemplate> cycle(Expr<?> part) {
        Object shown = given(part, List.of(InputExprs.CYCLING)).flatMap(args -> SdkExprs.value(args.getFirst()))
                .orElse(null);
        return shown instanceof List<?> pictures ? pictures.stream().map(ImageTemplate.class::cast).toList()
                : List.of();
    }

    /**
     * Every look {@code button} may be seen in, as {@link Button#allLooks}: its usual picture, its looks, then the
     * picture it keeps. None for one found by words, or by what has no value here.
     */
    public static List<Look> all(Expr<Button> button) {
        Optional<ImageTemplate> usual = finder(button).flatMap(PartLooks::usual);
        if (usual.isEmpty()) return List.of();
        List<Look> all = new ArrayList<>();
        all.add(Look.of(usual.get(), State.NORMAL));
        all.addAll(written(button));
        List<Expr<?>> kept = button.allArgs(KEEPS);
        if (!kept.isEmpty() && SdkExprs.value(kept.getLast()).orElse(null) instanceof ImageTemplate keeps
                && all.stream().noneMatch(look -> look.picture().id().equals(keeps.id()))) {
            all.add(Look.of(keeps, State.SELECTED));
        }
        return all;
    }

    /** The looks {@code button} is given, {@code .looks(List.of(…))}, its usual picture aside; one unread left out. */
    private static List<Look> written(Expr<Button> button) {
        List<Expr<?>> calls = button.allArgs(SetupExprs.BUTTON_LOOKS);
        if (calls.isEmpty()) {
            return cycle(button).stream().skip(1).map(picture -> Look.of(picture, State.NORMAL)).toList();
        }
        Expr<?> last = calls.getLast();
        Stream<?> looks = !last.elements().isEmpty()
                ? last.elements().stream().flatMap(look -> SdkExprs.value(look).stream())
                : SdkExprs.value(last).orElse(null) instanceof List<?> held ? held.stream() : Stream.empty();
        return looks.map(Look.class::cast).toList();
    }

    /**
     * The pictures {@code button} shows while it is selected: what tells the screen its tab opens. None for one of
     * words, which has no looks, or of an element, which is picked in the screen's tree.
     */
    static List<ImageTemplate> selected(Expr<Button> button) {
        Finder by = finder(button).orElse(null);
        if (!(by instanceof Finder.Picture || by instanceof Finder.Beside)) return List.of();
        return written(button).stream().filter(look -> look.state() == State.SELECTED).map(Look::picture).toList();
    }

    /** The picture {@code finder} finds by, or measures from; empty for words, and an element with no shot. */
    public static Optional<ImageTemplate> usual(Finder finder) {
        return switch (finder) {
            case Finder.Picture(ImageTemplate picture) -> Optional.ofNullable(picture);
            case Finder.Beside(Finder.Picture(ImageTemplate anchor), double across, double down) ->
                    Optional.ofNullable(anchor);
            case Finder.Query(Element element) when element.shot() != null ->
                    Optional.of(new ImageTemplate(element.shot()));
            default -> Optional.empty();
        };
    }

    /**
     * The pictures {@code button} tells its screen by, any one of them showing; none for a button that marks nothing:
     * one away or said to mark nothing after, one shown only at times, one pressed beside its picture or by a grid's
     * cells, one of words or of an element.
     */
    static List<ImageTemplate> marking(Expr<Button> button) {
        boolean marks = button.last(List.of(MARKING, ABSENT, UNMARKED)).filter(MARKING::equals).isPresent();
        if (!marks || button.has(Button::occasional) || button.has(SetupExprs.BUTTON_WHEN) || button.has(GRID)) {
            return List.of();
        }
        if (!(finder(button).orElse(null) instanceof Finder.Picture)) return List.of();
        return all(button).stream().map(Look::picture).toList();
    }

    /** The picture {@code mark} tells its screen by; empty for one away, of words or of an element. */
    static Optional<ImageTemplate> marks(Expr<Mark> mark) {
        return mark.has(Mark::absent) || !(finder(mark).orElse(null) instanceof Finder.Picture(ImageTemplate picture))
                ? Optional.empty() : Optional.ofNullable(picture);
    }
}
