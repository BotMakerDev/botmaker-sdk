// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
import com.botmaker.sdk.api.params.Params;
import com.botmaker.sdk.api.text.DigitSet;

import java.time.Duration;
import java.util.Objects;

/**
 * What a {@link Screen} shows to be read, never pressed: the gold, a timer, the hero's name. A field of its screen
 * beside its inputs, {@code public final Readout gold = Readout.digits(Area.of(Pictures.GOLD_ICON, 1.2, 0, 3, 1), Digits.GOLD);}, read by {@link
 * Navigate#read} and {@link Navigate#number} while the game shows that screen (2026-10-22).
 *
 * <p>An app's text is read from the screen's tree, exactly as the app states it: {@code
 * Readout.element(Elements.BATTERY_LEVEL)} (2026-10-31). Such an element tells its screen when it is there only:
 * {@link #marking}, or {@link #absent} when it never is (2026-11-02). An area read tells nothing, since what it reads
 * changes. An area is measured from a picture beside the number ({@link Area}, 2026-11-09): an anchor not shown reads
 * nothing.
 *
 * <p>A list of the user's own — recent apps, friends, saves — is a part read in each copy of its row ({@link #in}):
 * the bot handles what it shows at run time and the map never holds it (2026-11-27).
 *
 * <p>A screen that shows one of several — hero N, shop item X — names which by its {@link #subject() subject}: {@code
 * Readout.text(Area.of(Pictures.HERO_PORTRAIT, 0, 1.1, 2, 0.5)).subject()}, read by {@link Navigate#subject}.
 *
 * <p>A readout that feeds a fact names it (2026-11-06): {@code Readout.digits(Area.of(Pictures.GOLD_ICON, 1.2, 0, 3, 1), Digits.GOLD)
 * .into(Progress::gold).staleAfter(Duration.ofMinutes(30))}. A run that sees its screen while the fact is unknown or
 * stale reads it there; the fact's type says how, an {@code int} the digits shown, a {@code String} the text, an
 * {@code enum} the constant it names, a {@code boolean} whether anything shows at all.
 *
 * @param area       where it is read, measured from a picture the screen shows; null: nowhere, never read
 * @param digits     the game font's digits it is read with; null to read it by OCR
 * @param isSubject  whether it names which one the screen shows
 * @param element    the node of the screen's tree whose text it reads; null to read an area
 * @param isMarking  whether its element tells its screen: in the tree while the app shows it; never for an area
 * @param isAbsent   whether its element is never in the tree while the app shows its screen; never for an area
 * @param fact       the fact of a {@code @Facts} group it is read into; null when it feeds none
 * @param staleAfter how long a reading of {@link #fact} holds; null for {@link #READING_HOLDS}
 * @param in         the row whose every copy it is read in ({@link #in(Element)}); null to read the one element
 */
public record Readout(Area area, DigitSet digits, boolean isSubject, Element element, boolean isMarking,
                      boolean isAbsent, Params.Of<?, ?> fact, Duration staleAfter, Element in) implements ScreenPart {

    /** How long a reading holds when its readout says nothing: one hour. */
    public static final Duration READING_HOLDS = Duration.ofHours(1);

    public Readout {
        if (element == null || isAbsent) isMarking = false;
        if (element == null) {
            isAbsent = false;
            in = null;
        }
        // A part of a row the user's own changes: it tells nothing of its screen.
        if (in != null) {
            isMarking = false;
            isAbsent = false;
        }
    }

    /** A readout of {@code area}, {@code digits} and {@code element}, telling nothing and feeding no fact. */
    private Readout(Area area, DigitSet digits, Element element) {
        this(area, digits, false, element, false, false, null, null, null);
    }

    /** The words {@code area} shows, read by OCR. */
    public static Readout text(Area area) {
        return new Readout(area, null, null);
    }

    /** The number {@code area} shows, read with {@code digits}' pictures. */
    public static Readout digits(Area area, DigitSet digits) {
        return new Readout(area, digits, null);
    }

    /** The text of {@code element} in the screen's tree, else its accessibility label. */
    public static Readout element(Element element) {
        if (element == null) throw new IllegalArgumentException("A readout of an element needs the element");
        return new Readout(null, null, element);
    }

    /** This readout, naming which one its screen shows: the hero's name on a hero's page. */
    @Link
    public Readout subject() {
        return new Readout(area, digits, true, element, isMarking, isAbsent, fact, staleAfter, in);
    }

    /** This readout of an element, telling its screen: in the tree while the app shows it. An area's stays as it is. */
    @Link
    public Readout marking() {
        return new Readout(area, digits, isSubject, element, true, false, fact, staleAfter, in);
    }

    /** This readout of an element, telling its screen apart from one alike by never being in the tree there. */
    @Link
    public Readout absent() {
        return new Readout(area, digits, isSubject, element, false, true, fact, staleAfter, in);
    }

    /** This readout, telling nothing of its screen: neither {@link #marking} nor {@link #absent}. */
    public Readout unmarked() {
        return new Readout(area, digits, isSubject, element, false, false, fact, staleAfter, in);
    }

    /**
     * This readout, read into {@code fact}, a method of one of the bot's {@code @Facts} groups ({@code Progress::gold}),
     * whenever its screen shows while the fact is unknown or stale.
     */
    public <G, T> Readout into(Params.Of<G, T> fact) {
        return new Readout(area, digits, isSubject, element, isMarking, isAbsent,
                Objects.requireNonNull(fact, "fact"), staleAfter, in);
    }

    /** This readout's reading, holding {@code holds} before the fact is unknown again; it means nothing without {@link #into}. */
    public Readout staleAfter(Duration holds) {
        if (holds != null && (holds.isNegative() || holds.isZero())) {
            throw new IllegalArgumentException("A reading holds a time above zero, not " + holds);
        }
        return new Readout(area, digits, isSubject, element, isMarking, isAbsent, fact, holds, in);
    }

    /**
     * This readout of an element, read in each copy of the repeated row {@code row} finds: the element looked for
     * inside the copy, else inside the row a person taps around it (2026-11-27). {@code Readout.element(
     * Elements.APP_SUMMARY).in(Elements.RECENT_APP)} reads each recent app's summary; {@link Navigate#reads} gives every
     * copy's, in the copies' order, and {@link Navigate#read} the first's. A row of the user's own is never saved by
     * its words: it is found by where it sits ({@link Element#after}) and what it holds.
     */
    @Link
    public Readout in(Element row) {
        if (element == null) {
            throw new IllegalArgumentException("Only a readout of an element is read in each copy of a row");
        }
        return new Readout(area, digits, isSubject, element, isMarking, isAbsent, fact, staleAfter,
                Objects.requireNonNull(row, "row"));
    }

    /** Whether it is read in each copy of a row: {@link #in}. */
    public boolean inEachCopy() {
        return in != null;
    }

    /** Whether it reads a number by digit pictures, not words by OCR. */
    public boolean isNumber() {
        return digits != null;
    }

    /**
     * What a window or a tool calls it: {@code "digits gold"}, {@code "text"} or {@code "element \"Battery\""}, then
     * {@code ", subject"}.
     */
    public String label() {
        String kind = element != null ? "element " + element.shown()
                : digits == null ? "text" : "digits " + digits.name();
        return kind + (in == null ? "" : " in each " + in.shown()) + (isSubject ? ", subject" : "");
    }
}
