// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.bot.params.Params;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * A part of a {@link Screen} that is clicked — {@code Button.of(Pictures.CAMPAIGN_CLAIM)}, or {@code
 * Button.of(Caption.of(Texts.CLAIM, …))} for words a game shows in many languages. How it is found is one {@link
 * Finder}, {@link #by} (2026-11-30): a picture, words, a spot beside a picture, or a node of an app's tree.
 *
 * <p>A button that changes its look stays one button: each other look is one of its {@link #looks}, with what it
 * means (the user's call, 2026-10-15). Any of them finds it; a {@link State#DISABLED disabled} one is not pressed. A
 * button that steps through its looks on each press, x1 → x10 → x50, is {@link #cycling}: {@link Pick#until} presses
 * it until it shows the look a body wants (2026-10-17).
 *
 * <p>A button the screen shows more than once is {@link #repeated}: a body picks the copy it presses ({@link Pick},
 * along an {@link Order}), and a way through one names its copy ({@link Way#pick}). A button in a list that scrolls
 * or a column whose slots shift is a member of one of its screen's {@link Strip strips}, which say how it is
 * scrolled to.
 *
 * <p>A button is clicked unless its {@link #gesture} says otherwise: double-clicked, right-clicked, held a time
 * ({@link #hold(Duration)}), or only pointed at (2026-10-22).
 *
 * <p>A text field is a button that {@link #types} once clicked: one of the bot's {@code Texts}
 * ({@code .types(Texts.GUILD)}), which a walk types on its way through, or the text a body gives
 * ({@link #typed()}, {@code Navigate.type}), which no walk goes through (2026-10-22). A field may type a parameter's value
 * as this run reads it ({@link #typesParameter}, {@code .typesParameter(Login::email)}), or a {@link Secret} a parameter
 * names, which BotMaker types and the run never holds ({@link #typesSecret}, {@code .typesSecret(Login::password)}). With
 * no value dealt, such a field is not pressed (2026-11-17).
 *
 * <p>A button that is dragged is pressed, moved onto a picture ({@link #dragsOnto}) or into an area ({@link
 * #dragsInto}), and let go, in place of its gesture: a card onto its slot, a slider to its end, a swipe on a phone. A
 * drop not on the screen leaves it unpressed (2026-10-22).
 *
 * <p>A button only ever found where it sits from something else is {@link #place placed}: the Claim right of a row's
 * title. A spot whose look never repeats, an avatar, has no picture of its own: it is pressed {@link #beside} a
 * stable anchor picture, at an offset in the anchor's size, and only when the anchor is found; a {@link #grid} of such
 * spots is an inventory's cells (2026-10-22).
 *
 * <p>A button of an app was an {@link Element} the screen's tree holds ({@link #of(Element)}); no screen is mapped
 * with the tree any more (2026-11-30, {@code MapAudit} reports one). One the tree finds more than once and that is not
 * {@link #repeated} stops the run (2026-10-31).
 *
 * <p>A game setting the bot needs, Graphics' <i>Quality: High</i>, is a button that {@link #keeps} a look: a run
 * presses it at its start until it shows that look, and stops saying which when it cannot (2026-11-02). Every look it
 * may show on the way is one of its {@link #looks}: one the map lacks is no button found.
 *
 * <p>A button that shows only on its screen, or with others only there, tells the screen: it is {@link #marking}, found
 * by any of its looks, so a tab shown picked or dimmed still tells it. One that never shows there tells it apart from
 * a screen alike: {@link #absent} (2026-11-02).
 *
 * <p>Another button that looks like this one, Try again beside Accept, is one it is {@link #unlike}: a spot where the
 * other matches as well as this one, within the compare margin, is not this button. It is no look of it: it tells
 * nothing of the screen and gives no state (2026-12-02).
 *
 * @param by           how it is found; for a button of looks, a grid or a spot, the picture it is anchored by
 * @param traits       what it says besides how it acts; {@link Traits#NONE} when null
 * @param looks        the button's other looks, each with what it means
 * @param repeats     whether the screen shows it more than once: copies a body picks among; a grid always does
 * @param cycles       whether each press shows its next look, its picture then {@code looks} in turn
 * @param gesture      how it is pressed; {@link Gesture#CLICK} when null
 * @param hold         how long a {@link Gesture#HOLD} is held; {@link #HOLD_TIME} when null, none for any other
 * @param typing       what it types once clicked, for a text field; null when it is only clicked
 * @param drag         where it is dragged once pressed; null when it is pressed by its gesture
 * @param place        where it sits from something else the screen shows; null when anywhere
 * @param grid         its cells from the anchor, for a grid of spots; null when it is one
 * @param keeps        the look a run makes it show before anything else, one of its looks; null when any will do
 * @param isMarking    whether it tells its screen: shown in any of its looks while the game shows it
 * @param isAbsent     whether none of its looks shows while the game shows its screen
 * @param unlike       other buttons' pictures it must not be taken for where it matched; none when null
 */
public record Button(Finder by, Traits traits, List<Look> looks, boolean repeats, boolean cycles, Gesture gesture,
                     Duration hold, Typing typing, Drag drag, Place place, Grid grid, ImageTemplate keeps,
                     boolean isMarking, boolean isAbsent, List<ImageTemplate> unlike)
        implements Input {

    /** How long a button held for no time of its own is held: a long press on most phones and games. */
    public static final Duration HOLD_TIME = Duration.ofMillis(800);

    /** How long a drag of no time of its own takes from the button to its drop: slow enough for a game to follow. */
    public static final Duration DRAG_TIME = Duration.ofMillis(400);

    public Button {
        traits = traits == null ? Traits.NONE : traits;
        looks = looks == null ? List.of() : List.copyOf(looks);
        unlike = unlike == null ? List.of() : List.copyOf(unlike);
        // Words saying a parameter change from run to run: they tell no screen, shown or not (2026-12-09).
        if ((isMarking || isAbsent) && by instanceof Finder.Words(Caption caption) && caption.isSaying()) {
            throw new IllegalArgumentException("Words saying a parameter change from run to run: they tell no screen");
        }
        // A look-alike that is one of its own looks would hold every spot it matches: the button never found.
        if (!unlike.isEmpty()) {
            List<String> own = new ArrayList<>(looks.stream().map(look -> look.picture().id()).toList());
            if (keeps != null) own.add(keeps.id());
            Finder anchor = by instanceof Finder.Beside(Finder of, double across, double down) ? of : by;
            if (anchor instanceof Finder.Picture(ImageTemplate picture)) own.add(picture.id());
            for (ImageTemplate other : unlike) {
                if (own.contains(other.id())) {
                    throw new IllegalArgumentException("A button cannot be unlike " + other.id()
                            + ": it is one of its own looks");
                }
            }
        }
        // A drag with nowhere to go is none; a drag is its own press: no gesture, nothing typed.
        if (drag != null && drag.onto() == null && drag.into() == null) drag = null;
        if (drag != null) {
            gesture = Gesture.CLICK;
            typing = null;
        }
        gesture = gesture == null ? Gesture.CLICK : gesture;
        // Only a hold lasts a time.
        if (gesture != Gesture.HOLD) hold = null;
        // A cycling button is pressed on its picture: no spot, no grid. A spot is measured from the button's picture,
        // its anchor; a grid's cells are its copies.
        if (cycles) {
            if (by instanceof Finder.Beside(Finder of, double across, double down)) by = of;
            grid = null;
        }
        // A node of the tree is pressed where the tree puts it, and words where they are read: no grid, no steps
        // through looks, no picture to keep.
        if (by instanceof Finder.Query || by instanceof Finder.Words || by instanceof Finder.Spot) {
            grid = null;
            cycles = false;
        }
        if (by instanceof Finder.Words || by instanceof Finder.Spot) {
            keeps = null;
            looks = List.of();
        }
        repeats = repeats || grid != null;
        // A part that never shows tells nothing by showing; a spot has no look of its own to be seen by.
        if (isAbsent) isMarking = false;
        // The fields are not assigned yet: ask the parameters, not isBeside().
        if (by instanceof Finder.Beside || grid != null) {
            isMarking = false;
            isAbsent = false;
        }
    }

    /** The picture it is found by, or anchored on for a spot or a grid; null for words, and for a node with no shot. */
    public ImageTemplate picture() {
        return switch (by) {
            case null -> null;
            case Finder.Picture p -> p.picture();
            case Finder.Beside b -> b.of() instanceof Finder.Picture p ? p.picture() : null;
            case Finder.Query q -> q.element().shot() == null ? null : new ImageTemplate(q.element().shot());
            case Finder.Words w -> null;
            case Finder.Spot s -> null;
        };
    }

    /** The node of the app's tree that finds it; null when it is found otherwise. */
    public Element element() {
        return by instanceof Finder.Query q ? q.element() : null;
    }

    /** Where it is pressed from its anchor picture; null when it is pressed on the picture itself. */
    public Beside beside() {
        return by instanceof Finder.Beside(Finder.Picture(ImageTemplate anchor), double across, double down)
                ? Beside.of(anchor, across, down) : null;
    }

    /** The words it is found by; null when it is found otherwise. */
    public Caption caption() {
        return by instanceof Finder.Words w ? w.caption() : null;
    }

    /** Whether it is found by the words it says, read in their area, not by a picture. */
    public boolean isWords() {
        return by instanceof Finder.Words;
    }

    /** Whether it is found in the screen's tree, by its {@link #element}, not by its picture. */
    public boolean isElement() {
        return by instanceof Finder.Query;
    }

    /** {@code picture} clicked at its best match. */
    public static Button of(ImageTemplate picture) {
        return of(new Finder.Picture(picture));
    }

    /** The words {@code caption} says, clicked at the centre of where they are read. */
    public static Button of(Caption caption) {
        if (caption == null) throw new IllegalArgumentException("A button of words needs the caption");
        return of(new Finder.Words(caption));
    }

    /**
     * The lines of a list with no picture of its own, each a copy, read by OCR inside {@code in}: a device sheet whose
     * rows are words only, {@code Button.lines(Area.of(Pictures.SHEET_CORNER, -9, 0.2, 10, 14))}, pressed by
     * {@link Do#pressFirstSaying}. A line counts when its middle lies inside the area, which is read only while its
     * anchor shows, so a closed list has no rows (2026-12-18).
     */
    public static Button lines(Area in) {
        if (in == null) throw new IllegalArgumentException("A button of lines needs the area they are read in");
        return of(new Finder.Spot(in)).repeated();
    }

    /** The area whose lines are its copies, for a button of {@link #lines}; null for any other. */
    public Area linesIn() {
        return by instanceof Finder.Spot(Area area) ? area : null;
    }

    /** A button found by {@code by}, clicked at its best match. */
    public static Button of(Finder by) {
        return new Button(by, Traits.NONE, List.of(), false, false, null, null, null, null, null, null, null, false,
                false, List.of());
    }

    /**
     * A node of an app's tree, pressed at its centre: {@code Button.of(Elements.BATTERY)}. Its picture is the
     * element's {@link Element#shot}, shown on 🗺 Screens and never matched; none without a shot. Its looks a tree
     * tells are read from it: greyed out when not enabled, picked when selected or checked.
     */
    public static Button of(Element element) {
        if (element == null) throw new IllegalArgumentException("A button of an element needs the element");
        return of(new Finder.Query(element));
    }

    /**
     * A spot with no picture of its own, pressed {@code across} of {@code anchor}'s widths right of its centre and
     * {@code down} of its heights below, as a tree's {@link Beside} measures: Home's avatar beside its stable frame. It
     * is pressed only when {@code anchor} is found, so a wrong screen never takes a blind click.
     */
    public static Button beside(ImageTemplate anchor, double across, double down) {
        return of(new Finder.Beside(new Finder.Picture(anchor), across, down));
    }

    /**
     * A button showing each of {@code looks} in turn, one more on each press and the first again after the last:
     * {@code Button.cycling(List.of(Pictures.SPEED_X1, Pictures.SPEED_X10, Pictures.SPEED_X50))}.
     */
    public static Button cycling(List<ImageTemplate> looks) {
        List<Look> rest = looks.stream().skip(1).map(look -> Look.of(look, State.NORMAL)).toList();
        return new Button(looks.isEmpty() ? null : new Finder.Picture(looks.getFirst()), Traits.NONE,
                rest, false, true, null, null, null, null, null, null, null, false, false, List.of());
    }

    /** The looks a {@link #cycling} button shows in turn, its usual picture first. */
    public List<ImageTemplate> cycle() {
        ImageTemplate picture = picture();
        if (picture == null) return List.of();
        List<ImageTemplate> cycle = new ArrayList<>();
        cycle.add(picture);
        looks.forEach(look -> cycle.add(look.picture()));
        return cycle;
    }

    /** This button, saying {@code traits} instead; how it acts stays. Private: a link is written as called. */
    private Button with(Traits traits) {
        return new Button(by, traits, looks, repeats, cycles, gesture, hold, typing, drag, place, grid, keeps,
                isMarking, isAbsent, unlike);
    }

    @Override
    public Button tried() {
        return with(traits.tried());
    }

    @Override
    public Button untried() {
        return with(traits.untried());
    }

    @Override
    public Button failed(String why) {
        return with(traits.failed(why));
    }

    @Override
    public Button leaving() {
        return with(traits.leaving());
    }

    @Override
    public Button info() {
        return with(traits.info());
    }

    @Override
    public Button never(String why) {
        return with(traits.never(why));
    }

    @Override
    public Button free() {
        return with(traits.free());
    }

    @Override
    public <G, T> Button spends(Params.Of<G, T> fact) {
        return with(traits.spends(fact));
    }

    @Override
    public Button verdict(Verdict verdict) {
        return with(traits.verdict(verdict));
    }

    @Override
    public Button occasional() {
        return with(traits.occasional());
    }

    @Override
    public Button locked(ImageTemplate proof) {
        return with(traits.locked(proof));
    }

    @Override
    public Button when(BooleanSupplier condition) {
        return with(traits.when(condition));
    }

    /** This button, found by {@code by} instead; every other trait stays. */
    public Button by(Finder by) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /** This button, also looking as each of {@code looks} says. */
    public Button looks(List<Look> looks) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /**
     * This button, a game setting the bot needs: a run presses it at its start until it shows {@code look}, one of its
     * looks (taken as {@link State#SELECTED} when it is none of them), and stops saying which when it cannot —
     * {@code .keeps(Pictures.QUALITY_HIGH)}; null: any look will do.
     */
    public Button keeps(ImageTemplate look) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, look, isMarking, isAbsent, unlike);
    }

    /** This button, telling its screen: shown in any of its looks while the game shows it. */
    public Button marking() {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, true, false, unlike);
    }

    /** This button, telling its screen apart from one alike by never showing on it, in any of its looks. */
    public Button absent() {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, false, true, unlike);
    }

    /**
     * This button, never taken for any of {@code others}, other buttons that look like it: where one matches as well as
     * it does, within the compare margin, it is not there — {@code .unlike(List.of(Pictures.TRY_AGAIN))}; empty: none.
     * Its own picture or one of its looks is refused: the button could never be found.
     */
    public Button unlike(List<ImageTemplate> others) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, others);
    }

    /** This button, telling nothing of its screen: neither {@link #marking} nor {@link #absent}. */
    public Button unmarked() {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, false, false, unlike);
    }

    /** This button, shown more than once on its screen: Claim on each mission card. */
    public Button repeated() {
        return repeats(true);
    }

    /** This button, shown more than once on its screen or not. */
    public Button repeats(boolean repeats) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /**
     * This button, pressed by {@code gesture}: {@code .gesture(Gesture.DOUBLE)}. A hold keeps its time; a drag is
     * pressed by a gesture no more.
     */
    public Button gesture(Gesture gesture) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, null, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /** This button, held down {@code time} then let go: {@code .hold(Duration.ofSeconds(2))}. */
    public Button hold(Duration time) {
        return new Button(by, traits, looks, repeats, cycles,
                Gesture.HOLD, time, typing, null, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /** This button, dragged onto {@code target}, a picture the screen shows: a card onto its slot. */
    public Button dragsOnto(ImageTemplate target) {
        return drag(new Drag(target, null, drag == null ? null : drag.time()));
    }

    /** This button, dragged into {@code area}, measured from a picture the screen shows: a slider to its end, a swipe. */
    public Button dragsInto(Area area) {
        return drag(new Drag(null, area, drag == null ? null : drag.time()));
    }

    /** This drag, its move taking {@code time}: {@code .dragTime(Duration.ofSeconds(1))}. A button not dragged stays. */
    public Button dragTime(Duration time) {
        return drag == null ? this : drag(new Drag(drag.onto(), drag.into(), time));
    }

    /** This button, dragged as {@code drag} says once pressed, in place of its gesture and typing; null: pressed. */
    public Button drag(Drag drag) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /** This button as the text field {@link TextField} is, typing as {@code typing} says; its looks and gesture go. */
    public TextField field(Typing typing) {
        return new TextField(by, typing, traits, repeats, place);
    }

    /**
     * A text field now.
     *
     * @deprecated typing left {@code Button} (2026-11-30): a field is a {@link TextField}; Studio's upgrade rewrites it
     */
    @Deprecated(forRemoval = true)
    public TextField types(Words text) {
        return field(new Typing(text, isSubmitting(), isClearing()));
    }

    /**
     * A text field now, typing what the body gives.
     *
     * @deprecated see {@link #types}
     */
    @Deprecated(forRemoval = true)
    public TextField typed() {
        return field(new Typing(null, isSubmitting(), isClearing()));
    }

    /**
     * A text field now, typing {@code parameter}'s value.
     *
     * @deprecated see {@link #types}
     */
    @Deprecated(forRemoval = true)
    public <G> TextField typesParameter(Params.Of<G, ?> parameter) {
        return field(new Typing(null, parameter, false, isSubmitting(), isClearing()));
    }

    /**
     * A text field now, typing the {@link Secret} {@code secret} names.
     *
     * @deprecated see {@link #types}
     */
    @Deprecated(forRemoval = true)
    public <G> TextField typesSecret(Params.Of<G, Secret> secret) {
        return field(new Typing(null, secret, true, isSubmitting(), isClearing()));
    }

    /**
     * A text field now, Enter pressed once its text is typed.
     *
     * @deprecated see {@link #types}
     */
    @Deprecated(forRemoval = true)
    public TextField submitting() {
        return field(typing == null ? new Typing(null, true, false) : typing.with(true, typing.clears()));
    }

    /**
     * A text field now, emptied before its text is typed.
     *
     * @deprecated see {@link #types}
     */
    @Deprecated(forRemoval = true)
    public TextField clearing() {
        return field(typing == null ? new Typing(null, false, true) : typing.with(typing.submits(), true));
    }

    /** This button, typing as {@code typing} says once clicked, a drag clicked again; null: typing nothing. */
    public Button typing(Typing typing) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, typing == null ? drag : null, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /** This button, only ever found where {@code place} says: the Claim right of a row's title; null: anywhere. */
    public Button place(Place place) {
        return new Button(by, traits, looks, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /**
     * This button, a grid of spots from its anchor, each a copy a {@link Pick} names: the first where its
     * {@link #beside} puts it (else on the anchor), the others as {@code grid} steps; null: one spot.
     */
    public Button grid(Grid grid) {
        return new Button(by, traits, looks, grid == null && this.grid != null ? false : repeats, cycles, gesture,
                hold, typing, drag, place, grid, keeps, isMarking, isAbsent, unlike);
    }

    /** Whether it is pressed beside its picture, an anchor, not on it: a spot, or a grid's cells. */
    public boolean isBeside() {
        return by instanceof Finder.Beside || grid != null;
    }

    /**
     * Where it is pressed when its picture shows at {@code found}: there; a spot at its offset, the anchor's size; a
     * grid's cells, row by row.
     */
    public List<Rect> spots(Rect found) {
        Beside beside = beside();
        if (grid != null) return grid.cells(found, beside);
        return List.of(beside == null ? found : beside.place(found));
    }

    /** Whether it is dragged once pressed, onto a picture or into an area. */
    public boolean isDrag() {
        return drag != null;
    }

    /** How long its drag's move takes: its own time, else {@link #DRAG_TIME}; null when it is not dragged. */
    public Duration dragTime() {
        return drag == null ? null : drag.time() == null ? DRAG_TIME : drag.time();
    }

    /** Whether it is a text field, typed into once clicked. */
    public boolean isField() {
        return typing != null;
    }

    /** What it types, one of the bot's {@code Texts}; null when it is no field, or its body gives the text. */
    public Words types() {
        return typing == null ? null : typing.text();
    }

    /** Whether it is a text field whose text only a body gives ({@link #typed()}): no walk goes through it. */
    public boolean isTyped() {
        return typing != null && typing.text() == null && typing.parameter() == null;
    }

    /** The parameter whose value it types ({@link #typesParameter}, {@link #typesSecret}); null when it types none. */
    public Params.Of<?, ?> typedParameter() {
        return typing == null ? null : typing.parameter();
    }

    /** Whether its parameter is a {@link Secret} BotMaker types, never the run ({@link #typesSecret}). */
    public boolean isSecret() {
        return typing != null && typing.secret();
    }

    /** Whether Enter is pressed once its text is typed. */
    public boolean isSubmitting() {
        return typing != null && typing.submits();
    }

    /** Whether the field is emptied before its text is typed. */
    public boolean isClearing() {
        return typing != null && typing.clears();
    }

    /** How long it is held when its gesture is a hold: its own time, else {@link #HOLD_TIME}. */
    public Duration holdTime() {
        return hold == null ? HOLD_TIME : hold;
    }

    /**
     * Every look of it, the usual one first as {@link State#NORMAL}, and the look it {@link #keeps} last as
     * {@link State#SELECTED} when it is none of them: a press until it shows must see it, and the bot's Java keeps
     * only what its author wrote.
     */
    public List<Look> allLooks() {
        ImageTemplate picture = picture();
        if (picture == null) return List.of();
        List<Look> all = new ArrayList<>();
        all.add(Look.of(picture, State.NORMAL));
        all.addAll(looks);
        if (keeps != null && all.stream().noneMatch(look -> look.picture().id().equals(keeps.id()))) {
            all.add(Look.of(keeps, State.SELECTED));
        }
        return all;
    }

    /** What the look {@code pictureId} means: one of its looks' state; empty for a picture that is none of them. */
    public Optional<ButtonState> stateOf(String pictureId) {
        return allLooks().stream().filter(v -> v.picture().id().equals(pictureId)).map(Look::state).findFirst();
    }

    @Override
    public String label() {
        ImageTemplate picture = picture();
        Element element = element();
        String id = by instanceof Finder.Words(Caption caption) ? "text " + caption.said()
                : picture != null ? picture.id() : element != null ? element.shown() : "?";
        return grid != null ? "cells by " + id : by instanceof Finder.Beside ? "beside " + id : id;
    }
}
