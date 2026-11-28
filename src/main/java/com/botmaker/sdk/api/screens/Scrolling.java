// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
import com.botmaker.sdk.api.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * A part of a {@link Screen} that scrolls, inside the part that stays (2026-11-28): Settings' list under its search
 * bar, a row of cards, a research tree. The same for an app, a website and a game drawn as pictures.
 *
 * <pre>{@code
 * public final Scrolling list = Scrolling.of(Area.of(Pictures.SEARCH_BAR, -0.1, 1.2, 1.2, 9), Scroll.drag(Order.NORTH,
 *         600, Duration.ofMillis(300))).content("screens/SETTINGS@list.png").tall(3.1);
 * public final Button aboutPhone = Button.of(Pictures.ABOUT_PHONE).in(Inside.of(list, 0.5, 2.7));
 * }</pre>
 *
 * <p>Its {@link #box} is where it shows, measured from a picture of the part that stays, or from the frame's own edges
 * for a screen that is all area ({@link Area#ofFrame}). Its whole {@link #content} is mapped once, as one picture
 * stitched from scrolled frames, {@link #wide} by {@link #tall} boxes; a part inside it keeps its place there ({@link
 * Inside}), never on the screen. A screen is told by what stays only: a marker inside an area scrolls away, so none is
 * written there.
 *
 * <p>Before a part has its place, the area may {@link #holding hold} its picture: a run then looks for it by scrolling,
 * as a strip's member was looked for, and a survey writes its place and lets it go. A {@link Strip} or a {@link Tree}
 * becomes such an area (2026-11-28, the user's call).
 *
 * <p>It is an {@link Input}: scrolling it is something done on the screen. Its traits are its parts' defaults. On a
 * target with a tree, its {@link #element} finds the list there too, a finder beside its box.
 *
 * @param box          where it shows: measured from a picture of the part that stays, or from the frame's edges
 * @param scroll       how it is moved, and what was measured of it: its step, its settle, the most steps it takes
 * @param axes         which ways it moves; {@link Axes#VERTICAL} when null
 * @param content      its whole content stitched into one picture, a path in the bot's resources; null until mapped
 * @param wide         how many of its box's widths its content is across; 1 when not mapped
 * @param tall         how many of its box's heights its content is down; 1 when not mapped
 * @param isEndless    whether the stitch stopped at its scroll's most steps before it met an end
 * @param element      what finds the list in the screen's tree; null on a target with no tree
 * @param isTried      whether Discovery scrolled it
 * @param isLeaving    whether its parts go to screens mapped already that they are no way into
 * @param isInfo       whether its parts only tell
 * @param verdict      whether a run exploring on its own may press its parts; {@link Verdict#NONE} when null
 * @param isOccasional whether it shows only at times
 * @param locked       the picture proving it locked on this account; null when it is not
 * @param when         when it is there; null when not known
 * @param failed       why its last scroll did not take; null when none did
 * @param members      the pictures of its buttons not placed in its content yet, looked for by scrolling; none when
 *                     null
 */
public record Scrolling(Area box, Scroll scroll, Axes axes, String content, double wide, double tall,
                        boolean isEndless, Element element, boolean isTried, boolean isLeaving, boolean isInfo,
                        Verdict verdict, boolean isOccasional, ImageTemplate locked, BooleanSupplier when,
                        String failed, List<ImageTemplate> members)
        implements Input {

    public Scrolling {
        Objects.requireNonNull(box, "An area shows in a box of its screen");
        Objects.requireNonNull(scroll, "An area says how it is scrolled");
        axes = axes == null ? Axes.VERTICAL : axes;
        content = content == null || content.isBlank() ? null : content;
        if (!(wide >= 1) || !(tall >= 1) || !Double.isFinite(wide) || !Double.isFinite(tall)) {
            throw new IllegalArgumentException("An area's content is at least its box each way, not " + wide + " x "
                    + tall);
        }
        verdict = verdict == null ? Verdict.NONE : verdict;
        isOccasional = isOccasional || when != null;
        members = members == null ? List.of() : List.copyOf(members);
    }

    /** The area showing in {@code box}, moved by {@code scroll} up and down, its content not mapped yet. */
    public static Scrolling of(Area box, Scroll scroll) {
        return new Scrolling(box, scroll, null, null, 1, 1, false, null, false, false, false, null, false, null, null,
                null, null);
    }

    /** This area, moving {@code axes}. */
    @Link
    public Scrolling axes(Axes axes) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    /** This area, its whole content stitched into {@code shot}, a path in the bot's resources. */
    @Link
    public Scrolling content(String shot) {
        return new Scrolling(box, scroll, axes, shot, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    /** This area, its content {@code boxes} of its box's widths across. */
    @Link
    public Scrolling wide(double boxes) {
        return new Scrolling(box, scroll, axes, content, boxes, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    /** This area, its content {@code boxes} of its box's heights down. */
    @Link
    public Scrolling tall(double boxes) {
        return new Scrolling(box, scroll, axes, content, wide, boxes, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    /** This area, its stitch stopped at its scroll's most steps before it met an end: a feed, a long log. */
    @Link
    public Scrolling endless() {
        return new Scrolling(box, scroll, axes, content, wide, tall, true, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    /** This area, its list found in the screen's tree by {@code list} too. */
    @Link
    public Scrolling element(Element list) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, list, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    /**
     * This area, holding the buttons {@code members} by their pictures, each looked for by scrolling until a survey
     * places it in the content.
     */
    public Scrolling holding(List<ImageTemplate> members) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    /** This area, scrolled by {@code scroll}. */
    public Scrolling scroll(Scroll scroll) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    @Override
    public Scrolling tried() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, true, isLeaving, isInfo,
                verdict, isOccasional, locked, when, null, members);
    }

    @Override
    public Scrolling failed(String why) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, why, members);
    }

    @Override
    public Scrolling leaving() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, true, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    @Override
    public Scrolling info() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, true,
                verdict, isOccasional, locked, when, failed, members);
    }

    @Override
    public Scrolling never(String why) {
        return verdict(Verdict.never(why));
    }

    @Override
    public Scrolling free() {
        return verdict(Verdict.FREE);
    }

    @Override
    public <G, T> Scrolling spends(Params.Of<G, T> fact) {
        return verdict(new Verdict.Spends(fact));
    }

    @Override
    public Scrolling verdict(Verdict verdict) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members);
    }

    @Override
    public Scrolling occasional() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, true, locked, when, failed, members);
    }

    @Override
    public Scrolling locked(ImageTemplate proof) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, proof, when, failed, members);
    }

    @Override
    public Scrolling when(BooleanSupplier condition) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, condition, failed, members);
    }

    /** Whether its whole content was stitched: a part inside it has a place to be scrolled to. */
    public boolean isMapped() {
        return content != null;
    }

    /** Whether it holds {@code picture} unplaced, by its id. */
    public boolean has(ImageTemplate picture) {
        return picture != null && members.stream().anyMatch(m -> m.id().equals(picture.id()));
    }

    @Override
    public String label() {
        return "area " + axes.name().toLowerCase(Locale.ROOT) + " " + (box.anchor() == null ? "of the frame"
                : "from " + box.anchor().id());
    }
}
