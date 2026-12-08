// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A scrolling area surveyed on the game (2026-11-28): scrolled once to find its box by what moved and what stayed,
 * scrolled on to its end, each frame taken once the game held still, the frames stitched into its whole content
 * ({@link Stitch}), and scrolled back to where it started. A list goes one way; a two-way area goes in rows, across
 * to the end, a step down, back across, until a step down moves nothing. It acts only through {@link Reach}, so a run
 * and a tool survey alike.
 */
public final class AreaSurvey {

    /** How long a scroll that moved nothing is watched before it is taken as the end. */
    static final long QUIET_MS = 600;

    private AreaSurvey() {
    }

    /**
     * What a survey found: the content and its box, the frame before the first scroll (the fixed part shows on it),
     * whether the area was scrolled back to its start, or, when nothing could be stitched, why.
     */
    public record Surveyed(Stitch.Stitched stitched, BufferedImage first, boolean back, String why) {

        static Surveyed failed(BufferedImage first, String why) {
            return new Surveyed(null, first, false, why);
        }

        public boolean found() {
            return stitched != null;
        }
    }

    /**
     * Surveys the area {@code reach} shows, scrolled by {@code scroll} ({@code axes} its way), at most {@code most}
     * scrolls each way. A two-way area needs a drag: it is turned across and down. The first scroll is made over
     * {@code at} (null: the frame's centre), the rest over the box's.
     */
    public static Surveyed of(Reach reach, Scroll scroll, Axes axes, int most, Point at) {
        return of(reach, scroll, axes, most, at, false);
    }

    private static Surveyed of(Reach reach, Scroll scroll, Axes axes, int most, Point at, boolean again) {
        Optional<BufferedImage> start = reach.look();
        if (start.isEmpty()) return Surveyed.failed(null, "No frame of the game could be taken.");
        BufferedImage first = start.get();
        if (axes == Axes.BOTH && scroll.drag() == null) {
            return Surveyed.failed(first, "A two-way area is surveyed by a drag, not the wheel.");
        }
        Point centre = at != null ? at : new Point(first.getWidth() / 2, first.getHeight() / 2);
        Scroll ahead = axes == Axes.BOTH ? toward(scroll, Order.WEST) : scroll;
        reach.scroll(centre, ahead);
        // The box is not known yet: the first scroll is let settle over the whole frame.
        BufferedImage second = Wait.settled(reach, first, QUIET_MS, reach.nowMs() + ahead.settle().toMillis())
                .orElse(first);
        Optional<Rect> box = Stitch.moved(first, second);
        if (box.isEmpty()) {
            // At its end already (a survey that failed there left it so): scrolled back to its start, surveyed once more.
            // A list only: a grid left at a corner is back along one axis only, so surveyed from its middle.
            if (!again && axes != Axes.BOTH && !Wait.stopped(reach)
                    && toStart(reach, centre, ahead.back(), first, most, axes)) {
                return of(reach, scroll, axes, most, at, true);
            }
            return Surveyed.failed(first, "Nothing moved when it was scrolled: no area there.");
        }
        Point over = box.get().center();
        if (axes != Axes.BOTH) {
            List<BufferedImage> frames = new ArrayList<>(List.of(first, second));
            int scrolls = 1 + toEnd(reach, over, scroll, frames, box.get(), most, axes);
            if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
            Optional<Stitch.Stitched> stitched;
            try {
                stitched = Stitch.of(frames, axes, most);
            } catch (RuntimeException | LinkageError broke) {
                // Never left at its end: the next survey would find nothing moving (2026-11-28).
                back(reach, over, scroll.back(), frames.getLast(), box.get(), scrolls, axes);
                throw broke;
            }
            boolean back = back(reach, over, scroll.back(), frames.getLast(), box.get(), scrolls, axes);
            return stitched.map(s -> new Surveyed(s, first, back, null))
                    .orElseGet(() -> Surveyed.failed(first, "Its frames could not be placed one on the other "
                            + "(one flat colour, or the scroll jumped further than its box)."));
        }
        List<List<BufferedImage>> rows = new ArrayList<>();
        List<BufferedImage> row = new ArrayList<>(List.of(first, second));
        Order across = Order.WEST;
        int downs = 0;
        int acrossFromStart = 1 + toEnd(reach, over, toward(scroll, across), row, box.get(), most, axes);
        rows.add(row);
        Scroll down = toward(scroll, Order.NORTH);
        while (downs < most) {
            if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
            BufferedImage was = row.getLast();
            BufferedImage now = scrolled(reach, over, down, was, box.get(), axes);
            if (!moved(was, now, box.get(), axes)) {
                // The step down that moved nothing, a row of its own: the stitch reads it as the end.
                rows.add(List.of(now));
                break;
            }
            downs++;
            across = across == Order.WEST ? Order.EAST : Order.WEST;
            row = new ArrayList<>(List.of(now));
            int made = toEnd(reach, over, toward(scroll, across), row, box.get(), most, axes);
            acrossFromStart += across == Order.WEST ? made : -made;
            rows.add(row);
        }
        if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
        Optional<Stitch.Stitched> stitched = Stitch.ofRows(rows, box.get(), most);
        BufferedImage last = rows.getLast().getLast();
        boolean up = back(reach, over, toward(scroll, Order.SOUTH), last, box.get(), downs + 1, axes);
        boolean back = back(reach, over, toward(scroll, Order.EAST), reach.look().orElse(last), box.get(),
                Math.max(1, acrossFromStart + 1), axes) && up;
        return stitched.map(s -> new Surveyed(s, first, back, null))
                .orElseGet(() -> Surveyed.failed(first, "Its rows could not be placed one on the other."));
    }

    /**
     * Scrolls on until a scroll moves nothing in {@code box}, or {@code most} more were made, each frame added to
     * {@code frames}; how many scrolls it made.
     */
    private static int toEnd(Reach reach, Point over, Scroll scroll, List<BufferedImage> frames, Rect box, int most,
                             Axes axes) {
        int made = 0;
        while (made < most && !Wait.stopped(reach)) {
            BufferedImage was = frames.getLast();
            BufferedImage now = scrolled(reach, over, scroll, was, box, axes);
            frames.add(now);
            made++;
            if (!moved(was, now, box, axes)) break;
        }
        return made;
    }

    /**
     * Whether an area that did not move ahead from {@code first} moves {@code back} over {@code centre}: then it was at its
     * end, and is scrolled back to its start. False when nothing moves either way.
     */
    private static boolean toStart(Reach reach, Point centre, Scroll back, BufferedImage first, int most, Axes axes) {
        reach.scroll(centre, back);
        BufferedImage moved = Wait.settled(reach, first, QUIET_MS, reach.nowMs() + back.settle().toMillis())
                .orElse(first);
        Optional<Rect> box = Stitch.moved(first, moved);
        return box.isPresent() && back(reach, box.get().center(), back, moved, box.get(), most, axes);
    }

    /**
     * Scrolls by {@code back} until a scroll moves nothing, at most {@code most + 1} times: back at the start. False when
     * it was still moving after them.
     */
    private static boolean back(Reach reach, Point over, Scroll back, BufferedImage from, Rect box, int most,
                                Axes axes) {
        BufferedImage was = from;
        for (int i = 0; i <= most && !Wait.stopped(reach); i++) {
            BufferedImage now = scrolled(reach, over, back, was, box, axes);
            if (!moved(was, now, box, axes)) return true;
            was = now;
        }
        return false;
    }

    /**
     * {@code scroll} made once over {@code over}, and the game's frame once {@code box} held still: two looks alike
     * inside it, after one that moved from {@code before} or once {@link #QUIET_MS} passed with nothing moved. The box
     * alone is watched: a small list still gliding after a swipe changes too little of the whole frame to tell. By the
     * scroll's settle, the last look taken.
     */
    private static BufferedImage scrolled(Reach reach, Point over, Scroll scroll, BufferedImage before, Rect box,
                                          Axes axes) {
        reach.scroll(over, scroll);
        long quiet = reach.nowMs() + QUIET_MS;
        BufferedImage[] last = {null};
        boolean[] changed = {false};
        Optional<BufferedImage> held = Wait.until(reach, reach.nowMs() + scroll.settle().toMillis(), () -> {
            Optional<BufferedImage> now = reach.look();
            if (now.isEmpty()) return Optional.empty();
            BufferedImage was = last[0];
            last[0] = now.get();
            if (!changed[0]) changed[0] = moved(before, now.get(), box, axes);
            boolean still = was != null && !moved(was, now.get(), box, axes);
            return still && (changed[0] || reach.nowMs() >= quiet) ? now : Optional.empty();
        });
        return held.orElse(last[0] == null ? before : last[0]);
    }

    /**
     * Whether the content inside {@code box} moved from {@code before} to {@code after}: for a list, shifted along
     * {@code axes} by more than a pixel, so a box that never holds still (Home's island, its clouds and characters,
     * 2026-12-08) still shows its end; anything changed when the shift cannot be read, and for a two-way area.
     */
    private static boolean moved(BufferedImage before, BufferedImage after, Rect box, Axes axes) {
        if (before.getWidth() != after.getWidth() || before.getHeight() != after.getHeight()) return true;
        BufferedImage was = cut(before, box);
        BufferedImage now = cut(after, box);
        if (Stitch.moved(was, now).isEmpty()) return false;
        if (axes == Axes.BOTH) return true;
        return Stitch.shift(was, now, axes).map(s -> Math.abs(s.x()) + Math.abs(s.y()) > 1).orElse(true);
    }

    private static BufferedImage cut(BufferedImage frame, Rect box) {
        int x = Math.max(0, box.x());
        int y = Math.max(0, box.y());
        int w = Math.min(frame.getWidth() - x, box.width());
        int h = Math.min(frame.getHeight() - y, box.height());
        return frame.getSubimage(x, y, Math.max(1, w), Math.max(1, h));
    }

    /** {@code scroll}'s drag turned to go {@code way}, the same length and time. */
    static Scroll toward(Scroll scroll, Order way) {
        return Scroll.drag(way, scroll.px(), scroll.time()).settle(scroll.settle());
    }
}
