// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * A part of a {@link Screen} that scrolls, inside the part that stays (2026-11-28): Settings' list under its search
 * bar, a row of cards, a research tree. The same for an app, a website and a game drawn as pictures.
 *
 * <pre>{@code
 * public final Button aboutPhone = Button.of(Pictures.ABOUT_PHONE);
 * public final Scrolling list = Scrolling.of(Area.of(Pictures.SEARCH_BAR, -0.1, 1.2, 1.2, 9), Scroll.drag(Order.NORTH,
 *         600, Duration.ofMillis(300))).content("screens/SETTINGS@list.png").tall(3.1)
 *         .places(List.of(Inside.of(Pictures.ABOUT_PHONE, 0.5, 2.7)));
 * }</pre>
 *
 * <p>Its {@link #box} is where it shows, measured from a picture of the part that stays, or from the frame's own edges
 * for a screen that is all area ({@link Area#ofFrame}). Its whole {@link #content} is mapped once, as one picture
 * stitched from scrolled frames, {@link #wide} by {@link #tall} boxes; the area keeps each part's place there ({@link
 * #places}, an {@link Inside} naming the part's finder), never on the screen, and never the part itself: a field
 * naming another field of its own screen reads it before the screen is built. A screen is told by what stays only: a marker inside an area scrolls away, so none is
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
 * @param places       where each of its parts sits in its content, by what finds the part, one each; none when null
 */
public record Scrolling(Area box, Scroll scroll, Axes axes, String content, double wide, double tall,
                        boolean isEndless, Element element, boolean isTried, boolean isLeaving, boolean isInfo,
                        Verdict verdict, boolean isOccasional, ImageTemplate locked, BooleanSupplier when,
                        String failed, List<ImageTemplate> members, List<Inside> places)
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
        places = places == null ? List.of() : List.copyOf(places);
        for (int i = 0; i < places.size(); i++) {
            Inside place = places.get(i);
            if (places.subList(0, i).stream().anyMatch(p -> p.finds(place.element(), place.picture()))) {
                throw new IllegalArgumentException("An area places each part once: "
                        + (place.element() != null ? place.element() : place.picture().id()) + " twice");
            }
        }
    }

    /** How it is found: by its element when it has one, else by the spot of its box; null for neither. */
    public Finder by() {
        return element != null ? new Finder.Query(element) : box != null ? new Finder.Spot(box) : null;
    }

    /** The area showing in {@code box}, moved by {@code scroll} up and down, its content not mapped yet. */
    public static Scrolling of(Area box, Scroll scroll) {
        return new Scrolling(box, scroll, null, null, 1, 1, false, null, false, false, false, null, false, null, null,
                null, null, null);
    }

    /** This area, moving {@code axes}. */
    @Link
    public Scrolling axes(Axes axes) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /** This area, its whole content stitched into {@code shot}, a path in the bot's resources. */
    @Link
    public Scrolling content(String shot) {
        return new Scrolling(box, scroll, axes, shot, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /** This area, its content {@code boxes} of its box's widths across. */
    @Link
    public Scrolling wide(double boxes) {
        return new Scrolling(box, scroll, axes, content, boxes, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /** This area, its content {@code boxes} of its box's heights down. */
    @Link
    public Scrolling tall(double boxes) {
        return new Scrolling(box, scroll, axes, content, wide, boxes, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /** This area, its stitch stopped at its scroll's most steps before it met an end: a feed, a long log. */
    @Link
    public Scrolling endless() {
        return new Scrolling(box, scroll, axes, content, wide, tall, true, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /** This area, its list found in the screen's tree by {@code list} too. */
    @Link
    public Scrolling element(Element list) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, list, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /**
     * This area, holding the buttons {@code members} by their pictures, each looked for by scrolling until a survey
     * places it in the content.
     */
    public Scrolling holding(List<ImageTemplate> members) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /**
     * This area, its parts at {@code places} in its content, each named by what finds it: {@code
     * .places(List.of(Inside.of(Elements.ABOUT_PHONE, 0.5, 2.7)))}. A walk scrolls the area to a button's place before it
     * presses it; a readout is read off the view as it is.
     */
    public Scrolling places(List<Inside> places) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    /**
     * This area with {@code place} for its part, in place of the one it had: a part placed again moves. A picture it
     * held unplaced for that part it lets go.
     */
    public Scrolling placing(Inside place) {
        List<Inside> placed = new ArrayList<>(places);
        int had = indexOf(place.element(), place.picture());
        if (had < 0) placed.add(place);
        else placed.set(had, place);
        List<ImageTemplate> held = place.picture() == null ? members
                : members.stream().filter(m -> !m.id().equals(place.picture().id())).toList();
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, held, placed);
    }

    /** This area without the place of the part {@code element} or {@code picture} finds; unchanged when it has none. */
    public Scrolling unplacing(Element element, ImageTemplate picture) {
        int had = indexOf(element, picture);
        if (had < 0) return this;
        List<Inside> placed = new ArrayList<>(places);
        placed.remove(had);
        return places(placed);
    }

    /** The place of the part {@code element} or {@code picture} finds; empty when it has none here. */
    public Optional<Inside> placeOf(Element element, ImageTemplate picture) {
        int had = indexOf(element, picture);
        return had < 0 ? Optional.empty() : Optional.of(places.get(had));
    }

    private int indexOf(Element element, ImageTemplate picture) {
        for (int i = 0; i < places.size(); i++) if (places.get(i).finds(element, picture)) return i;
        return -1;
    }

    /** This area, scrolled by {@code scroll}. */
    public Scrolling scroll(Scroll scroll) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    @Override
    public Scrolling tried() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, true, isLeaving, isInfo,
                verdict, isOccasional, locked, when, null, members, places);
    }

    @Override
    public Scrolling failed(String why) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, when, why, members, places);
    }

    @Override
    public Scrolling leaving() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, true, isInfo,
                verdict, isOccasional, locked, when, failed, members, places);
    }

    @Override
    public Scrolling info() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, true,
                verdict, isOccasional, locked, when, failed, members, places);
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
                verdict, isOccasional, locked, when, failed, members, places);
    }

    @Override
    public Scrolling occasional() {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, true, locked, when, failed, members, places);
    }

    @Override
    public Scrolling locked(ImageTemplate proof) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, proof, when, failed, members, places);
    }

    @Override
    public Scrolling when(BooleanSupplier condition) {
        return new Scrolling(box, scroll, axes, content, wide, tall, isEndless, element, isTried, isLeaving, isInfo,
                verdict, isOccasional, locked, condition, failed, members, places);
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
