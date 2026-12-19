// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * What read_map's checks read of a screen's parts as the bot wrote them (plan {@code 2026-12-14-tools-read-expr-parts.md}
 * 2b-iii): the set telling it, as {@link Markers#of} says it of the screen a run evaluates, its areas' places no part is
 * found by, and whether it finds anything by an element. Only a part's leaves are evaluated, a picture, words or an
 * element: a part a method of the bot builds, or one shown only while a condition holds, is read as written.
 */
public final class ShapeChecks {

    // Factories and calls that share a reader's name: javac takes none inline.
    private static final Ref.Of1<Element, Readout> READOUT_ELEMENT = Readout::element;
    private static final Ref.Of1<Element, Readout> READOUT_CHECKED = Readout::checked;
    private static final Ref.Of1<ImageTemplate, Readout> READOUT_EACH = Readout::each;
    private static final Ref.Of1<Readout, Readout> READOUT_MARKING = Readout::marking;
    private static final Ref.Of1<Readout, Readout> READOUT_ABSENT = Readout::absent;
    private static final Ref.Of1<Readout, Readout> READOUT_UNMARKED = Readout::unmarked;
    private static final Ref.Of2<Readout, ShapeField[], Readout> READOUT_FIELDS = Readout::fields;
    private static final Ref.Of1<Mark, Mark> MARK_ABSENT = Mark::absent;
    private static final Ref.Of2<Setup, String, Setup> ROUTE = Setup::route;
    private static final Ref.Of2<ScreenVariant, List<ImageTemplate>, ScreenVariant> LOOK_MARKERS =
            ScreenVariant::markers;
    private static final Ref.Of2<ScreenVariant, List<ImageTemplate>, ScreenVariant> LOOK_ABSENT = ScreenVariant::absent;
    private static final Ref.Of2<Scrolling, List<Inside>, Scrolling> PLACES = Scrolling::places;

    private ShapeChecks() {}

    /**
     * What tells screen {@code constant} of {@code map}: its own parts that mark or are absent, a marking part shown
     * only at times aside; a tab's way-in button picked; the selected tab's looks, its group's other tabs' away; each
     * standalone look with markers. Nothing tells a screen the map lacks.
     */
    public static Markers markers(MapShape map, String constant) {
        ScreenShape screen = map.screens().get(constant);
        if (screen == null) return new Markers(List.of(), List.of());
        Sets sets = new Sets();
        screen.own().values().forEach(sets::add);
        // A tab is told by the button its own way in presses, picked; one of alsoFrom's opens it without being its tab.
        boolean opened = screen.tab() && screen.setup()
                .filter(s -> s.has(SetupExprs.FROM) || s.has(SetupExprs.FROM_WAY)).isPresent();
        Optional<InputAt> tab = opened && !screen.ways().isEmpty() ? screen.ways().getFirst().via() : Optional.empty();
        buttonAt(map, tab).ifPresent(sets::picked);
        screen.selected().ifPresent(at -> {
            Optional<Expr<Button>> selected = buttonAt(map, Optional.of(at));
            if (selected.isEmpty()) return;
            if (!tab.equals(Optional.of(at))) sets.picked(selected.get());
            // Its group's other tabs are away, each in its selected looks.
            at.part().group().map(map.groups()::get).ifPresent(group -> group.parts().forEach((field, part) -> {
                if (!field.equals(at.part().field()) && part.is(Button.class)) {
                    sets.absent.addAll(PartLooks.selected(part.as(Button.class)));
                }
            }));
        });
        sets.route = screen.setup().flatMap(s -> s.arg(ROUTE)).flatMap(SdkExprs::value).orElse(null);
        List<Expr<?>> looks = screen.setup().flatMap(s -> s.arg(SetupExprs.VARIANTS)).map(Expr::elements)
                .orElse(List.of());
        for (Expr<?> written : looks) {
            Expr<ScreenVariant> look = written.as(ScreenVariant.class);
            List<ImageTemplate> markers = look.arg(LOOK_MARKERS).map(ShapeChecks::pictures).orElse(List.of());
            if (!look.has(SetupExprs.STANDALONE) || markers.isEmpty()) continue;
            sets.looks.add(new Markers(joined(markers, sets.tabbed),
                    joined(sets.absent, look.arg(LOOK_ABSENT).map(ShapeChecks::pictures).orElse(List.of())),
                    List.of(), List.of(), sets.picked, List.of(), sets.absentTexts, sets.absentElements, sets.route));
        }
        return sets.markers();
    }

    /**
     * Whether tab {@code constant}'s own way-in button tells it, picked: found by an element, or with a Selected look;
     * false for a screen that is no tab, or whose way in presses no button.
     */
    public static boolean tabTold(MapShape map, String constant) {
        ScreenShape screen = map.screens().get(constant);
        if (screen == null || screen.ways().isEmpty()) return false;
        return buttonAt(map, screen.ways().getFirst().via())
                .filter(tab -> PartLooks.finder(tab).orElse(null) instanceof Finder.Query
                        || !PartLooks.selected(tab).isEmpty()).isPresent();
    }

    /** The button {@code at} names in {@code map}, as written; empty for none, or a part that is no button. */
    private static Optional<Expr<Button>> buttonAt(MapShape map, Optional<InputAt> at) {
        return at.flatMap(map::part).filter(part -> part.is(Button.class)).map(part -> part.as(Button.class));
    }

    /** A screen's set as it is gathered off its parts. */
    private static final class Sets {
        final List<ImageTemplate> shown = new ArrayList<>();
        final List<ImageTemplate> absent = new ArrayList<>();
        final List<Caption> texts = new ArrayList<>();
        final List<Element> elements = new ArrayList<>();
        final List<Element> picked = new ArrayList<>();
        /** A tab's own button, picked, as its pictures: every look of a tab needs it too. */
        final List<ImageTemplate> tabbed = new ArrayList<>();
        final List<List<ImageTemplate>> either = new ArrayList<>();
        final List<Caption> absentTexts = new ArrayList<>();
        final List<Element> absentElements = new ArrayList<>();
        final List<Markers> looks = new ArrayList<>();
        String route;

        void add(Expr<?> part) {
            if (atTimes(part)) return;
            Optional<Finder> by = PartLooks.finder(part);
            if (part.is(Mark.class)) {
                boolean away = part.as(Mark.class).has(MARK_ABSENT);
                switch (by.orElse(null)) {
                    case Finder.Picture(ImageTemplate picture) when picture != null -> (away ? absent : shown).add(picture);
                    case Finder.Words(Caption words) -> (away ? absentTexts : texts).add(words);
                    case Finder.Query(Element element) -> (away ? absentElements : elements).add(element);
                    case null, default -> { }
                }
            } else if (part.is(Button.class)) {
                Expr<Button> button = part.as(Button.class);
                Optional<Ref> state = button.last(List.of(PartLooks.MARKING, PartLooks.ABSENT, PartLooks.UNMARKED));
                boolean marking = state.filter(PartLooks.MARKING::equals).isPresent();
                boolean away = state.filter(PartLooks.ABSENT::equals).isPresent();
                // A button found beside another, at a spot or on a grid tells nothing (Button's constructor).
                if (!marking && !away || !tells(button)) return;
                switch (by.orElse(null)) {
                    case Finder.Query(Element element) -> (away ? absentElements : elements).add(element);
                    case Finder.Words(Caption words) -> (away ? absentTexts : texts).add(words);
                    case null, default -> {
                        List<ImageTemplate> looks = PartLooks.all(button).stream().map(Look::picture).toList();
                        if (away) absent.addAll(looks);
                        else if (looks.size() == 1) shown.add(looks.getFirst());
                        else if (!looks.isEmpty()) either.add(looks);
                    }
                }
            } else if (part.is(Readout.class)) {
                // Rows of the user's own change tell nothing of their screen (Readout's constructor).
                if (part.as(Readout.class).has(READOUT_FIELDS)) return;
                Optional<Ref> state = part.as(Readout.class).last(List.of(READOUT_MARKING, READOUT_ABSENT, READOUT_UNMARKED));
                if (state.isEmpty() || state.get().equals(READOUT_UNMARKED)) return;
                readoutElement(part).ifPresent(state.get().equals(READOUT_ABSENT) ? absentElements::add
                        : elements::add);
            }
        }

        /** {@code tab}, picked: an element in the tree, a picture by its selected looks. */
        void picked(Expr<Button> tab) {
            if (PartLooks.finder(tab).orElse(null) instanceof Finder.Query(Element element)) {
                picked.add(element);
                return;
            }
            List<ImageTemplate> looks = PartLooks.selected(tab);
            tabbed.addAll(looks);
            shown.addAll(looks);
        }

        Markers markers() {
            return new Markers(shown, absent, texts, elements, picked, either, absentTexts, absentElements, route,
                    looks);
        }
    }

    /** Whether {@code button} may mark or be absent: one found beside another, at a spot or on a grid never does. */
    private static boolean tells(Expr<Button> button) {
        return !button.has(PartLooks.GRID) && !(PartLooks.finder(button).orElse(null) instanceof Finder.Beside
                || PartLooks.finder(button).orElse(null) instanceof Finder.Spot);
    }

    /**
     * Whether {@code part} is a marking input shown only at times, {@code occasional} or with a condition: no screen's
     * set requires it ({@code Markers.marksAtTimes}).
     */
    private static boolean atTimes(Expr<?> part) {
        if (!part.is(Input.class)) return false;
        if (part.is(Button.class) && tells(part.as(Button.class)) && part.as(Button.class)
                .last(List.of(PartLooks.MARKING, PartLooks.ABSENT, PartLooks.UNMARKED))
                .filter(PartLooks.ABSENT::equals).isPresent()) {
            return false;
        }
        return InputShape.of(part).occasional()
                || part.is(Button.class) && part.as(Button.class).has(SetupExprs.BUTTON_WHEN);
    }

    /**
     * {@code constant}'s areas' places no input or readout of its own is found by, by the area's field: a place's
     * element is equal to the one a part finds, its picture has the id of the one a part finds by.
     */
    public static Map<String, List<Inside>> unusedPlaces(ScreenShape screen) {
        List<Expr<?>> found = screen.own().values().stream()
                .filter(part -> part.is(Input.class) || part.is(Readout.class)).toList();
        Map<String, List<Inside>> unused = new LinkedHashMap<>();
        screen.own().forEach((field, part) -> {
            if (!part.is(Scrolling.class)) return;
            List<Inside> none = places(part).stream().filter(place -> found.stream()
                    .noneMatch(f -> findsBy(f, place))).toList();
            if (!none.isEmpty()) unused.put(field, none);
        });
        return unused;
    }

    /** The places {@code area} is given, {@code .places(List.of(Inside.of(…)))}; one that has no value here aside. */
    private static List<Inside> places(Expr<?> area) {
        List<Expr<?>> calls = area.allArgs(PLACES);
        if (calls.isEmpty()) return List.of();
        return values(calls.getLast()).filter(Inside.class::isInstance).map(Inside.class::cast).toList();
    }

    private static boolean findsBy(Expr<?> part, Inside place) {
        if (place.element() != null) return elementOf(part).filter(place.element()::equals).isPresent();
        return place.picture() != null && pictureOf(part).map(ImageTemplate::id).filter(place.picture().id()::equals)
                .isPresent();
    }

    /** The element {@code part} is found by: a readout's, a button's or a field's; empty for none. */
    private static Optional<Element> elementOf(Expr<?> part) {
        if (part.is(Readout.class)) return readoutElement(part);
        return PartLooks.finder(part).orElse(null) instanceof Finder.Query(Element element)
                ? Optional.ofNullable(element) : Optional.empty();
    }

    /** The picture {@code part} is found by, or beside: a readout's, a button's or a field's; empty for none. */
    private static Optional<ImageTemplate> pictureOf(Expr<?> part) {
        if (part.is(Readout.class)) {
            return part.args(READOUT_EACH).stream().findFirst().flatMap(SdkExprs::value)
                    .filter(ImageTemplate.class::isInstance).map(ImageTemplate.class::cast);
        }
        return switch (PartLooks.finder(part).orElse(null)) {
            case Finder.Picture(ImageTemplate picture) -> Optional.ofNullable(picture);
            case Finder.Beside(Finder.Picture(ImageTemplate anchor), double across, double down) ->
                    Optional.ofNullable(anchor);
            // An element button's picture is its shot, kept beside Elements.
            case Finder.Query(Element element) when element != null && element.shot() != null ->
                    Optional.of(new ImageTemplate(element.shot()));
            case null, default -> Optional.empty();
        };
    }

    /** The element a readout's factory reads, {@code Readout.element(…)} or {@code Readout.checked(…)}; else empty. */
    private static Optional<Element> readoutElement(Expr<?> readout) {
        List<Expr<?>> args = readout.has(READOUT_ELEMENT) ? readout.args(READOUT_ELEMENT)
                : readout.has(READOUT_CHECKED) ? readout.args(READOUT_CHECKED) : List.of();
        return args.stream().findFirst().flatMap(SdkExprs::value).filter(Element.class::isInstance)
                .map(Element.class::cast);
    }

    /**
     * Whether {@code screen} finds anything by an element: a mark, a button or a readout of its own, or what tells it
     * ({@code told}).
     */
    public static boolean usesElements(ScreenShape screen, Markers told) {
        if (!told.elements().isEmpty() || !told.picked().isEmpty()) return true;
        return screen.own().values().stream().anyMatch(part -> part.is(Readout.class)
                ? readoutElement(part).isPresent()
                : part.is(Button.class) && PartLooks.finder(part).orElse(null) instanceof Finder.Query);
    }

    /** The pictures a list argument names, as written or as one constant; one that has no value here aside. */
    private static List<ImageTemplate> pictures(Expr<?> list) {
        return values(list).filter(ImageTemplate.class::isInstance).map(ImageTemplate.class::cast).toList();
    }

    private static Stream<?> values(Expr<?> list) {
        return !list.elements().isEmpty() ? list.elements().stream().flatMap(e -> SdkExprs.value(e).stream())
                : SdkExprs.value(list).orElse(null) instanceof List<?> held ? held.stream() : Stream.empty();
    }

    private static List<ImageTemplate> joined(List<ImageTemplate> a, List<ImageTemplate> b) {
        List<ImageTemplate> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }
}
