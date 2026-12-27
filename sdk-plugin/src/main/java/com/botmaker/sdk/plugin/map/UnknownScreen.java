// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.screens.PageUnknown;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A screen the bot's runs met that its map lacks, as the map shows it: a "?" card beside the screen it was reached
 * from. Pages that look alike are one screen, however many runs met it.
 *
 * <p>How alike two pages are was set by comparing the small pictures of every two screens of three mapped games and
 * apps (2026-12-27). An app's white pages are up to 98 % alike while being different screens, so where both pages show
 * words it is where the words stand that decides; it also knows a screen again whose background moves.
 *
 * @param id     its card's constant, {@code ?<run>/<file>} of the first page that shows it: no screen's name
 * @param page   the page met last, which it is shown as
 * @param from   the screen it was reached from, as last known; null when no page says
 * @param by     the button of {@code from} that led to it; null when no page says
 * @param times  how many pages show it
 * @param firstAt when the first was met, epoch milliseconds
 * @param run    the run folder's name of {@link #page}
 * @param file   the file's name of {@link #page}
 */
record UnknownScreen(String id, PageUnknown page, String from, String by, int times, long firstAt, String run,
                     String file) {

    /** The share of a picture's pixels, or of a page's boxes, that must agree: below it two pages are two screens. */
    private static final double ALIKE_PICTURE = 0.9;
    private static final double ALIKE_BOXES = 0.8;
    /** How far a colour channel may move between two pictures of one pixel. */
    private static final int TOLERANCE = 12;
    /** The fewest words that tell a page by where they stand. */
    private static final int ENOUGH_WORDS = 3;
    /** The share two boxes must cover of both together to be one. */
    private static final double SAME_BOX = 0.5;

    /**
     * A screen of the map with its shot.
     *
     * @param small   the shot as wide as a page's picture
     * @param written when the shot's file was written, epoch milliseconds
     */
    record Mapped(String constant, BufferedImage small, long written) {}

    /**
     * What the cards of {@code met} are, the one met last first: without those that look like a page of {@code
     * ignored}, and those put on the map since they were last met.
     */
    static List<UnknownScreen> at(List<PageUnknown.Saved> met, List<PageUnknown> ignored, List<Mapped> mapped,
                                  ScreenGraph map) {
        List<Look> kept = ignored.stream().map(Look::of).toList();
        List<List<Seen>> screens = new ArrayList<>();
        met.stream().sorted(Comparator.comparingLong((PageUnknown.Saved saved) -> saved.page().atMillis()).reversed())
                .map(saved -> new Seen(saved, Look.of(saved.page()))).forEach(seen ->
                        screens.stream().filter(one -> one.getFirst().look().alike(seen.look())).findFirst()
                                .orElseGet(() -> {
                                    List<Seen> another = new ArrayList<>();
                                    screens.add(another);
                                    return another;
                                }).add(seen));
        return screens.stream().filter(one -> kept.stream().noneMatch(one.getFirst().look()::alike))
                .map(one -> of(one.stream().map(Seen::saved).toList()))
                .filter(one -> mapped.stream().noneMatch(screen -> one.isNow(screen, map))).toList();
    }

    /** The screen {@code pages} show, the one met last first. */
    private static UnknownScreen of(List<PageUnknown.Saved> pages) {
        PageUnknown.Saved last = pages.getFirst();
        PageUnknown.Saved first = pages.getLast();
        PageUnknown told = pages.stream().map(PageUnknown.Saved::page).filter(page -> page.from() != null).findFirst()
                .orElse(last.page());
        return new UnknownScreen(ScreenCanvas.UNMAPPED + first.run() + "/" + first.file(), last.page(), told.from(),
                told.by(), pages.size(), first.page().atMillis(), last.run(), last.file());
    }

    /**
     * Whether {@code screen} is this one, put on the map since it was last met: its shot is newer, and it looks like it
     * or the button that led to this one opens it.
     */
    private boolean isNow(Mapped screen, ScreenGraph map) {
        if (screen.written() <= page.atMillis()) return false;
        if (Look.of(page).picture().filter(shown -> pictures(shown, screen.small()) >= ALIKE_PICTURE).isPresent()) {
            return true;
        }
        return from != null && by != null && map.edges().stream().anyMatch(edge -> edge.from().equals(from)
                && edge.field().filter(by::equals).isPresent() && edge.to().equals(screen.constant()));
    }

    /** Its picture; empty when none could be made safe. */
    Optional<PageUnknown.Shot> shot() {
        return Optional.ofNullable(page.shot());
    }

    private record Seen(PageUnknown.Saved saved, Look look) {}

    /**
     * What a page is told by.
     *
     * @param picture its small picture, opened once however many pages it is compared with
     * @param words   where its words stand
     * @param nodes   its tree's nodes that have a place
     */
    private record Look(Optional<BufferedImage> picture, List<Rect> words, List<PageUnknown.Node> nodes) {

        static Look of(PageUnknown page) {
            List<PageUnknown.Node> nodes = new ArrayList<>();
            page.roots().forEach(root -> placed(root, nodes));
            return new Look(Optional.ofNullable(page.shot()).flatMap(PageUnknown.Shot::image),
                    page.shot() == null ? List.of() : page.shot().words(), nodes);
        }

        private static void placed(PageUnknown.Node node, List<PageUnknown.Node> into) {
            if (node.rect() != null) into.add(node);
            node.children().forEach(child -> placed(child, into));
        }

        boolean alike(Look other) {
            if (picture.isPresent() && other.picture.isPresent()) {
                if (words.size() >= ENOUGH_WORDS && other.words.size() >= ENOUGH_WORDS) {
                    return boxes(words, other.words) >= ALIKE_BOXES;
                }
                return pictures(picture.get(), other.picture.get()) >= ALIKE_PICTURE;
            }
            // A page saved before pages had a picture, or one whose picture could not be made safe: by its tree.
            return !nodes.isEmpty() && !other.nodes.isEmpty() && sameNodes(nodes, other.nodes) >= ALIKE_BOXES;
        }
    }

    /** The share of the pixels that agree; 0 for pictures of two shapes. */
    static double pictures(BufferedImage one, BufferedImage other) {
        int width = one.getWidth();
        int height = Math.min(one.getHeight(), other.getHeight());
        // Two frames of one window may round to heights a pixel apart.
        if (width != other.getWidth() || Math.abs(one.getHeight() - other.getHeight()) > 1) return 0;
        int same = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) if (near(one.getRGB(x, y), other.getRGB(x, y))) same++;
        }
        return (double) same / (width * height);
    }

    private static boolean near(int one, int other) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs((one >> shift & 0xff) - (other >> shift & 0xff)) > TOLERANCE) return false;
        }
        return true;
    }

    /** The share of the boxes of both that have their like in the other, each used once. */
    private static double boxes(List<Rect> one, List<Rect> other) {
        List<Rect> left = new ArrayList<>(other);
        int same = 0;
        for (Rect box : one) {
            Optional<Rect> like = left.stream().filter(each -> covers(box, each)).findFirst();
            if (like.isEmpty()) continue;
            left.remove(like.get());
            same++;
        }
        return 2.0 * same / (one.size() + other.size());
    }

    private static boolean covers(Rect one, Rect other) {
        long width = Math.min(one.x() + one.width(), other.x() + other.width()) - Math.max(one.x(), other.x());
        long height = Math.min(one.y() + one.height(), other.y() + other.height()) - Math.max(one.y(), other.y());
        if (width <= 0 || height <= 0) return false;
        long both = width * height;
        return both >= SAME_BOX * ((long) one.width() * one.height() + (long) other.width() * other.height() - both);
    }

    /** The share of the nodes the two trees both have: the same class and id at the same place. */
    private static double sameNodes(List<PageUnknown.Node> one, List<PageUnknown.Node> other) {
        Set<List<Object>> all = keys(one);
        Set<List<Object>> both = new HashSet<>(all);
        Set<List<Object>> others = keys(other);
        both.retainAll(others);
        all.addAll(others);
        return (double) both.size() / all.size();
    }

    private static Set<List<Object>> keys(List<PageUnknown.Node> nodes) {
        Set<List<Object>> keys = new HashSet<>();
        nodes.forEach(node -> keys.add(List.of(node.className(), node.id(), Objects.requireNonNull(node.rect()))));
        return keys;
    }
}
