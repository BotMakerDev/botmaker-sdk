// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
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
 * @param by           how it is found; for a button of looks, a grid or a spot, the picture it is anchored by
 * @param isTried      whether Discovery tried it and it opened no screen
 * @param isLeaving    whether it goes to a screen mapped already that it is no way into
 * @param isInfo       whether it only tells
 * @param verdict      whether a run exploring on its own may press it; {@link Verdict#NONE} when null
 * @param isOccasional whether it shows only at times
 * @param locked       the picture proving it locked on this account; null when it is not
 * @param looks        the button's other looks, each with what it means
 * @param when         when it is there, for one that comes and goes; null when not known
 * @param repeats      whether the screen shows it more than once: copies a body picks among; a grid always does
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
 * @param failed       why its last press did not take; null when none did
 */
public record Button(Finder by, boolean isTried, boolean isLeaving, boolean isInfo, Verdict verdict,
                     boolean isOccasional, ImageTemplate locked, List<Look> looks, BooleanSupplier when,
                     boolean repeats, boolean cycles, Gesture gesture, Duration hold, Typing typing, Drag drag,
                     Place place, Grid grid, ImageTemplate keeps, boolean isMarking, boolean isAbsent, String failed)
        implements Input {

    /** A button whose presses all took, or none was made. */
    public Button(Finder by, boolean isTried, boolean isLeaving, boolean isInfo, Verdict verdict,
                  boolean isOccasional, ImageTemplate locked, List<Look> looks, BooleanSupplier when, boolean repeats,
                  boolean cycles, Gesture gesture, Duration hold, Typing typing, Drag drag, Place place, Grid grid,
                  ImageTemplate keeps, boolean isMarking, boolean isAbsent) {
        this(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles, gesture,
                hold, typing, drag, place, grid, keeps, isMarking, isAbsent, null);
    }

    /** How long a button held for no time of its own is held: a long press on most phones and games. */
    public static final Duration HOLD_TIME = Duration.ofMillis(800);

    /** How long a drag of no time of its own takes from the button to its drop: slow enough for a game to follow. */
    public static final Duration DRAG_TIME = Duration.ofMillis(400);

    public Button {
        verdict = verdict == null ? Verdict.NONE : verdict;
        looks = looks == null ? List.of() : List.copyOf(looks);
        // When it is there is said only of what comes and goes.
        isOccasional = isOccasional || when != null;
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
        if (by instanceof Finder.Query || by instanceof Finder.Words) {
            grid = null;
            cycles = false;
        }
        if (by instanceof Finder.Words) {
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

    /** A button found by {@code by}, clicked at its best match. */
    public static Button of(Finder by) {
        return new Button(by, false, false, false, null, false, null, List.of(), null, false, false, null, null,
                null, null, null, null, null, false, false);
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
        return new Button(looks.isEmpty() ? null : new Finder.Picture(looks.getFirst()), false, false, false, null,
                false, null, rest, null, false, true, null, null, null, null, null, null, null, false, false);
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

    @Override
    public Button tried() {
        return new Button(by, true, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, null);
    }

    @Override
    public Button failed(String why) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats,
                cycles, gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, why);
    }

    @Override
    public Button leaving() {
        return new Button(by, isTried, true, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    @Override
    public Button info() {
        return new Button(by, isTried, isLeaving, true, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    @Override
    public Button never(String why) {
        return verdict(Verdict.never(why));
    }

    @Override
    public Button free() {
        return verdict(Verdict.FREE);
    }

    @Override
    public <G, T> Button spends(Params.Of<G, T> fact) {
        return verdict(new Verdict.Spends(fact));
    }

    @Override
    public Button verdict(Verdict verdict) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats,
                cycles, gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    @Override
    public Button occasional() {
        return new Button(by, isTried, isLeaving, isInfo, verdict, true, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    @Override
    public Button locked(ImageTemplate proof) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, proof, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    @Override
    public Button when(BooleanSupplier condition) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, condition, repeats,
                cycles, gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /** This button, found by {@code by} instead; every other trait stays. */
    public Button by(Finder by) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /** This button, also looking as each of {@code looks} says. */
    @Link
    public Button looks(List<Look> looks) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /**
     * This button, a game setting the bot needs: a run presses it at its start until it shows {@code look}, one of its
     * looks (taken as {@link State#SELECTED} when it is none of them), and stops saying which when it cannot —
     * {@code .keeps(Pictures.QUALITY_HIGH)}; null: any look will do.
     */
    @Link
    public Button keeps(ImageTemplate look) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, look, isMarking, isAbsent, failed);
    }

    /** This button, telling its screen: shown in any of its looks while the game shows it. */
    @Link
    public Button marking() {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, true, false, failed);
    }

    /** This button, telling its screen apart from one alike by never showing on it, in any of its looks. */
    @Link
    public Button absent() {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, false, true, failed);
    }

    /** This button, telling nothing of its screen: neither {@link #marking} nor {@link #absent}. */
    public Button unmarked() {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, false, false, failed);
    }

    /** This button, shown more than once on its screen: Claim on each mission card. */
    public Button repeated() {
        return repeats(true);
    }

    /** This button, shown more than once on its screen or not. */
    public Button repeats(boolean repeats) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /**
     * This button, pressed by {@code gesture}: {@code .gesture(Gesture.DOUBLE)}. A hold keeps its time; a drag is
     * pressed by a gesture no more.
     */
    public Button gesture(Gesture gesture) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, null, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /** This button, held down {@code time} then let go: {@code .hold(Duration.ofSeconds(2))}. */
    @Link
    public Button hold(Duration time) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                Gesture.HOLD, time, typing, null, place, grid, keeps, isMarking, isAbsent, failed);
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
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /** This button, a text field: clicked, then {@code text} typed into it, one of the bot's {@code Texts}. */
    @Link
    public Button types(Words text) {
        return typing(new Typing(text, isSubmitting(), isClearing()));
    }

    /** This button, a text field whose text the body gives: {@code Navigate.type(Screens.GUILD.search, name)}. */
    @Link
    public Button typed() {
        return typing(new Typing(null, isSubmitting(), isClearing()));
    }

    /**
     * This button, a text field: clicked, then {@code parameter}'s value typed as this run reads it, as text,
     * {@code .typesParameter(Login::email)}. With no value dealt it is not pressed (2026-11-17).
     */
    public <G> Button typesParameter(Params.Of<G, ?> parameter) {
        return typing(new Typing(null, parameter, false, isSubmitting(), isClearing()));
    }

    /**
     * This button, a field of a secret: clicked, then the {@link Secret} {@code secret} names typed by BotMaker from this
     * PC's credential store, {@code .typesSecret(Login::password)}; the run never holds it. With no secret dealt it is
     * not pressed (2026-11-17).
     */
    public <G> Button typesSecret(Params.Of<G, Secret> secret) {
        return typing(new Typing(null, secret, true, isSubmitting(), isClearing()));
    }

    /** This button, a text field Enter is pressed in once its text is typed. */
    @Link
    public Button submitting() {
        return typing(typing == null ? new Typing(null, true, false) : typing.with(true, typing.clears()));
    }

    /** This button, a text field emptied before its text is typed. */
    @Link
    public Button clearing() {
        return typing(typing == null ? new Typing(null, false, true) : typing.with(typing.submits(), true));
    }

    /** This button, typing as {@code typing} says once clicked, a drag clicked again; null: typing nothing. */
    public Button typing(Typing typing) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, typing == null ? drag : null, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /** This button, only ever found where {@code place} says: the Claim right of a row's title; null: anywhere. */
    @Link
    public Button place(Place place) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when, repeats, cycles,
                gesture, hold, typing, drag, place, grid, keeps, isMarking, isAbsent, failed);
    }

    /**
     * This button, a grid of spots from its anchor, each a copy a {@link Pick} names: the first where its
     * {@link #beside} puts it (else on the anchor), the others as {@code grid} steps; null: one spot.
     */
    public Button grid(Grid grid) {
        return new Button(by, isTried, isLeaving, isInfo, verdict, isOccasional, locked, looks, when,
                grid == null && this.grid != null ? false : repeats, cycles, gesture, hold, typing, drag, place,
                grid, keeps, isMarking, isAbsent, failed);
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

    /** This button with {@code look} put in place of the one of the same picture, or added last. */
    public Button withLook(Look look) {
        List<Look> now = new ArrayList<>(looks);
        int at = now.stream().map(v -> v.picture().id()).toList().indexOf(look.picture().id());
        if (at >= 0) now.set(at, look);
        else now.add(look);
        return looks(now);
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
