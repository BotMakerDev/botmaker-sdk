// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A scrolling area surveyed on the game (2026-11-28): scrolled once to find its box by what moved and what stayed,
 * then taken as still views one jump apart to its end, each view the box's crop once the game held still, and scrolled
 * back to where it started. Views are never stitched (2026-12-08): a game whose layers scroll at different speeds
 * (Home's island, its sky slower than its ground) has no one content to stitch. A list goes one way; a two-way area
 * goes in rows, across to the end, a jump down, back across, until a jump down moves nothing. It acts only through
 * {@link Reach}, so a run and a tool survey alike.
 */
public final class AreaSurvey {

    /** How long a scroll that moved nothing is watched before it is taken as the end. */
    static final long QUIET_MS = 600;

    /** The share of a box that, changed, is a move whatever its shift reads ({@link #moved}). */
    static final double MOVED_SHARE = 0.25;

    /** How fast a jump's drag goes, in pixels a millisecond: slow enough that the game does not fling on ({@link #jump}). */
    static final double JUMP_PX_PER_MS = 0.2;

    private AreaSurvey() {
    }

    /** A view's place among the area's views: {@code (0, 0)} the start, columns across, rows down. */
    public record View(int column, int row) {
    }

    /**
     * What a survey found: each view's crop of the box, the box on the frame, whether the end showed in every way it
     * goes, the frame before the first scroll (the fixed part shows on it), whether the area was scrolled back to its
     * start, or, when no view was taken, why.
     */
    public record Surveyed(Map<View, BufferedImage> views, Rect box, boolean ended, BufferedImage first, boolean back,
                           String why) {

        public Surveyed {
            views = views == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(views));
        }

        static Surveyed failed(BufferedImage first, String why) {
            return new Surveyed(Map.of(), null, false, first, false, why);
        }

        public boolean found() {
            return !views.isEmpty();
        }

        /** How many columns and rows the views span: one more than the largest of each. */
        public int columns() {
            return views.keySet().stream().mapToInt(View::column).max().orElse(-1) + 1;
        }

        public int rows() {
            return views.keySet().stream().mapToInt(View::row).max().orElse(-1) + 1;
        }
    }

    /**
     * Surveys the area {@code reach} shows, scrolled by {@code scroll} ({@code axes} its way), at most {@code most}
     * jumps each way. A two-way area needs a drag: it is turned across and down. The first scroll is made over
     * {@code at} (null: the frame's centre), the rest over the box's.
     */
    public static Surveyed of(Reach reach, Scroll scroll, Axes axes, int most, Point at) {
        return of(reach, scroll, axes, most, at, null, false);
    }

    /**
     * {@link #of(Reach, Scroll, Axes, int, Point)} of an area whose box on the frame is {@code known} already (surveyed
     * before): the box is kept, not measured again from what moved. At night Home's top bar, chat and lights move with
     * the island, and the box measured was the whole frame, two views of it (2026-12-09).
     */
    public static Surveyed of(Reach reach, Scroll scroll, Axes axes, int most, Point at, Rect known) {
        return of(reach, scroll, axes, most, at, known, false);
    }

    private static Surveyed of(Reach reach, Scroll scroll, Axes axes, int most, Point at, Rect known, boolean again) {
        Optional<BufferedImage> start = reach.look();
        if (start.isEmpty()) return Surveyed.failed(null, "No frame of the game could be taken.");
        BufferedImage first = start.get();
        if (axes == Axes.BOTH && scroll.drag() == null) {
            return Surveyed.failed(first, "A two-way area is surveyed by a drag, not the wheel.");
        }
        Point centre = at != null ? at : new Point(first.getWidth() / 2, first.getHeight() / 2);
        Scroll ahead = scroll.drag() == null ? scroll
                : slowly(scroll, axes == Axes.BOTH ? Order.WEST : scroll.drag(), scroll.px());
        reach.scroll(from(centre, ahead), ahead);
        // The box is not known yet: the first scroll is let settle over the whole frame.
        BufferedImage second = Wait.settled(reach, first, QUIET_MS, reach.nowMs() + ahead.settle().toMillis())
                .orElse(first);
        Optional<Rect> moved = FrameShift.moved(first, second);
        Optional<Rect> found = moved.isPresent() && known != null ? Optional.of(known) : moved;
        if (found.isEmpty()) {
            // At its end already (a survey that failed there left it so): scrolled back to its start, surveyed once more.
            // A list only: a grid left at a corner is back along one axis only, so surveyed from its middle.
            if (!again && axes != Axes.BOTH && !Wait.stopped(reach)
                    && toStart(reach, centre, ahead.back(), first, most, axes)) {
                return of(reach, scroll, axes, most, at, known, true);
            }
            return Surveyed.failed(first, "Nothing moved when it was scrolled: no area there.");
        }
        Rect box = found.get();
        Point over = box.center();
        // A drag jumps half the box, so each view overlaps the next by half: the walk recognises
        // where it landed by that overlap. The first scroll, made before the box was known, is undone first so the
        // views start at the start; the wheel keeps its notches, its second frame already a view.
        List<BufferedImage> lead = new ArrayList<>(List.of(first, second));
        if (scroll.drag() != null) lead = new ArrayList<>(List.of(scrolled(reach, over, ahead.back(), second, box, axes)));
        Map<View, BufferedImage> views = new LinkedHashMap<>();
        if (axes != Axes.BOTH) {
            Scroll jump = scroll.drag() == null ? scroll : jump(scroll, scroll.drag(), box);
            // Left part way along (Home's island after a walk, 2026-12-09), it is scrolled back to its start first, so
            // its views start there and no view before them is lost.
            Leg before = toEnd(reach, over, jump.back(), lead.getLast(), box, most, axes);
            if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
            if (!before.moved().isEmpty()) lead = new ArrayList<>(List.of(before.moved().getLast()));
            Leg leg = toEnd(reach, over, jump, lead.getLast(), box, most, axes);
            if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
            List<BufferedImage> taken = new ArrayList<>(lead);
            taken.addAll(leg.moved());
            for (int i = 0; i < taken.size(); i++) {
                views.put(axes.across() ? new View(i, 0) : new View(0, i), crop(taken.get(i), box));
            }
            boolean back = back(reach, over, jump.back(), leg.last(lead.getLast()), box,
                    lead.size() - 1 + leg.scrolls(), axes);
            return new Surveyed(views, box, leg.ended(), first, back, null);
        }
        return new Grid(reach, over, scroll, box, most, views, lead.getLast()).surveyed(first);
    }

    /**
     * The walk of a two-way area, row by row from where it starts. A jump between two empty views looks like one that
     * moved nothing, and content shaped like a star (Space Clicker's talent tree, 2026-12-29) has empty corners: so a
     * jump inside the columns already seen counts as made whatever it shows, and only one past them ends a row. Each
     * way down starts from a view that showed something, so one that changes nothing there is the area's end.
     */
    private static final class Grid {
        private final Reach reach;
        private final Point over;
        private final Scroll scroll;
        private final Rect box;
        private final int most;
        private final Map<View, BufferedImage> views;
        private final BufferedImage start;
        private BufferedImage last;
        private int column;
        private int row;
        /** Whether the view the game is on shows nothing, as far as the last jump tells. */
        private boolean onEmpty;
        /** The columns seen so far, in any row. */
        private int least;
        private int greatest;

        Grid(Reach reach, Point over, Scroll scroll, Rect box, int most, Map<View, BufferedImage> views,
             BufferedImage start) {
            this.reach = reach;
            this.over = over;
            this.scroll = scroll;
            this.box = box;
            this.most = most;
            this.views = views;
            this.start = start;
            this.last = start;
        }

        Surveyed surveyed(BufferedImage first) {
            views.put(new View(0, 0), crop(start, box));
            boolean ended = true;
            boolean downEnded = false;
            Order across = Order.WEST;
            while (true) {
                // The near end first: a row may reach further that way than the one above it.
                ended &= sweep(opposite(across));
                ended &= sweep(across);
                if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
                toContent(across);
                if (row >= most) break;
                if (!jumped(Order.NORTH)) {
                    downEnded = true;
                    break;
                }
                row++;
                onEmpty = false;
                keep();
                across = opposite(across);
            }
            if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
            boolean back = home();
            return new Surveyed(fromZero(views, views.keySet().stream().mapToInt(View::column).min().orElse(0)), box,
                    ended && downEnded, first, back, null);
        }

        /** Jumps {@code way} once: whether the box changed. */
        private boolean jumped(Order way) {
            BufferedImage now = scrolled(reach, over, jump(scroll, way, box), last, box, Axes.BOTH);
            boolean moved = moved(last, now, box, Axes.BOTH);
            last = now;
            return moved;
        }

        /**
         * Goes {@code way} along the row until a jump past the columns seen changes nothing, each view that changed
         * kept, and that jump taken back. False when the area is wider than {@link #most} jumps.
         */
        private boolean sweep(Order way) {
            int by = way == Order.WEST ? 1 : -1;
            // Told before the sweep: each view found widens the columns, and an area that never holds still had no end.
            int jumps = most + greatest - least;
            for (int i = 0; i < jumps && !Wait.stopped(reach); i++) {
                int next = column + by;
                if ((next < least || next > greatest) && greatest - least >= most) return false;
                // On empty ground past every column seen: whether a jump there moved anything could not be told.
                if (i > 0 && onEmpty && (next < least || next > greatest)) return true;
                boolean moved = jumped(way);
                if (!moved && (next < least || next > greatest)) {
                    // Stopped at the edge, the way back moves the content; on empty ground it moves nothing either,
                    // and the camera is at this column again.
                    onEmpty = !jumped(opposite(way));
                    if (!onEmpty) {
                        column -= by;
                        keep();
                    }
                    return true;
                }
                column = next;
                onEmpty = !moved;
                if (moved) keep();
            }
            return false;
        }

        /** Keeps the view the game is on, unless this column of the row has one. */
        private void keep() {
            views.putIfAbsent(new View(column, row), crop(last, box));
            least = Math.min(least, column);
            greatest = Math.max(greatest, column);
        }

        /**
         * After a row swept {@code way}: back from its empty end to the first view that shows something. Where it ends on
         * content, or shows nothing at all, it stays.
         */
        private void toContent(Order way) {
            if (!onEmpty) return;
            int by = way == Order.WEST ? 1 : -1;
            while (column - by >= least && column - by <= greatest && !Wait.stopped(reach)) {
                boolean moved = jumped(opposite(way));
                column -= by;
                if (moved) return;
            }
        }

        private static Order opposite(Order way) {
            return way == Order.WEST ? Order.EAST : Order.WEST;
        }

        /** Back to the start by the jumps made, then on to its edge when that is not the view it began on. */
        private boolean home() {
            for (; row > 0 && !Wait.stopped(reach); row--) jumped(Order.SOUTH);
            for (; column > 0 && !Wait.stopped(reach); column--) jumped(Order.EAST);
            for (; column < 0 && !Wait.stopped(reach); column++) jumped(Order.WEST);
            if (!moved(start, last, box, Axes.BOTH)) return true;
            back(reach, over, jump(scroll, Order.SOUTH, box), last, box, 1, Axes.BOTH);
            back(reach, over, jump(scroll, Order.EAST, box), reach.look().orElse(last), box, 1, Axes.BOTH);
            // Begun part way along, an edge met on the way cost less than a jump: at the edge is not at the start.
            return reach.look().filter(now -> !moved(start, now, box, Axes.BOTH)).isPresent();
        }
    }

    /**
     * {@code views} with each column moved by {@code -least}: a fling that went one jump further one way than the
     * other leaves no column below zero.
     */
    private static Map<View, BufferedImage> fromZero(Map<View, BufferedImage> views, int least) {
        if (least == 0) return views;
        Map<View, BufferedImage> moved = new LinkedHashMap<>();
        views.forEach((view, crop) -> moved.put(new View(view.column() - least, view.row()), crop));
        return moved;
    }

    /** The jumps of one way: each frame that moved, and whether a jump that moved nothing ended them. */
    private record Leg(List<BufferedImage> moved, boolean ended) {

        /** How many scrolls were made: one per frame that moved, and the one that moved nothing. */
        int scrolls() {
            return moved.size() + (ended ? 1 : 0);
        }

        /** The frame the game was left on: the last that moved, else {@code from}. */
        BufferedImage last(BufferedImage from) {
            return moved.isEmpty() ? from : moved.getLast();
        }
    }

    /** Jumps on from {@code from} until a jump moves nothing in {@code box}, or {@code most} were made. */
    private static Leg toEnd(Reach reach, Point over, Scroll jump, BufferedImage from, Rect box, int most, Axes axes) {
        List<BufferedImage> moved = new ArrayList<>();
        BufferedImage was = from;
        while (moved.size() < most && !Wait.stopped(reach)) {
            BufferedImage now = scrolled(reach, over, jump, was, box, axes);
            if (!moved(was, now, box, axes)) return new Leg(moved, true);
            moved.add(now);
            was = now;
        }
        return new Leg(moved, false);
    }

    /**
     * {@code scroll}'s drag turned {@code way}, half of {@code box} along it, slowly: {@link #JUMP_PX_PER_MS} at most,
     * never quicker than the scroll's own time. A quick drag flings a game's camera on (Home's island, 2026-12-08: a
     * 270 px drag moved its ground 323 px over 2.5 s, 459 px over 0.4 s), and its front layer runs ahead of the finger,
     * so half a box still leaves two views overlapping.
     */
    static Scroll jump(Scroll scroll, Order way, Rect box) {
        int along = way == Order.NORTH || way == Order.SOUTH ? box.height() : box.width();
        return slowly(scroll, way, Math.max(1, along / 2));
    }

    /**
     * Whether an area that did not move ahead from {@code first} moves {@code back} over {@code centre}: then it was at its
     * end, and is scrolled back to its start. False when nothing moves either way.
     */
    private static boolean toStart(Reach reach, Point centre, Scroll back, BufferedImage first, int most, Axes axes) {
        reach.scroll(from(centre, back), back);
        BufferedImage moved = Wait.settled(reach, first, QUIET_MS, reach.nowMs() + back.settle().toMillis())
                .orElse(first);
        Optional<Rect> box = FrameShift.moved(first, moved);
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
    static BufferedImage scrolled(Reach reach, Point over, Scroll scroll, BufferedImage before, Rect box,
                                          Axes axes) {
        reach.scroll(from(over, scroll), scroll);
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

    /** What one {@link #step} did: the frame after it, and whether the content moved; it did not at the area's end. */
    public record Step(BufferedImage frame, boolean moved) {
    }

    /**
     * Scrolls the area in {@code box} of {@code before} on by one jump, down a list or across a row, touching down on
     * none of {@code off}: a drag that starts on a button may press it. Empty, with nothing done, when every place it
     * could start is on one of them. A list down that the drag left where it was is given the wheel too, where the game
     * has one ({@link Reach#wheels}): many a PC game's list takes no drag.
     */
    public static Optional<Step> step(Reach reach, BufferedImage before, Rect box, Axes axes, List<Rect> off) {
        Scroll drag = jump(Scroll.drag(axes.down() ? Order.NORTH : Order.WEST, 1, Duration.ZERO),
                axes.down() ? Order.NORTH : Order.WEST, box);
        return start(box, drag, off).map(from -> {
            // scrolled() centres a drag on the point it is given.
            int half = drag.px() / 2;
            Point over = axes.down() ? new Point(from.x(), from.y() - half) : new Point(from.x() - half, from.y());
            BufferedImage now = scrolled(reach, over, drag, before, box, axes);
            if (moved(before, now, box, axes)) return new Step(now, true);
            if (!axes.down() || !reach.wheels()) return new Step(now, false);
            Scroll wheel = Scroll.wheel(box.height() < WHEEL_PX ? -1 : WHEEL_NOTCHES);
            BufferedImage turned = scrolled(reach, from, wheel, now, box, axes);
            return new Step(turned, moved(now, turned, box, axes));
        });
    }

    /** How a {@link #step} turns the wheel, down. */
    private static final int WHEEL_NOTCHES = -3;
    /** The box under this height, in pixels, is given one notch: three may pass rows over that no part then shows. */
    private static final int WHEEL_PX = 400;
    /** How many places are tried each way for the start of a {@link #step}. */
    private static final int STARTS = 24;
    /** How far a step's drag starts from what it keeps off, in pixels: a finger lands on more than its point. */
    private static final int CLEAR_PX = 6;

    /** The first place of {@code box}, from its middle out, where {@code drag} fits, on none of {@code off}. */
    static Optional<Point> start(Rect box, Scroll drag, List<Rect> off) {
        boolean down = drag.drag() == Order.NORTH;
        int along = down ? box.height() : box.width();
        int across = down ? box.width() : box.height();
        int room = along - drag.px();
        for (int i = 0; i < STARTS; i++) {
            // From the middle of the room the drag leaves, then to either side of it by turns.
            int a = drag.px() + turn(i, room);
            for (int j = 0; j < STARTS; j++) {
                int c = turn(j, across);
                Point at = down ? new Point(box.x() + c, box.y() + a) : new Point(box.x() + a, box.y() + c);
                if (off.stream().noneMatch(rect -> holds(rect, at))) return Optional.of(at);
            }
        }
        return Optional.empty();
    }

    /** The {@code i}th place of {@code length}, its middle first, then to either side by turns, never on its edge. */
    private static int turn(int i, int length) {
        int by = (i + 1) / 2 * length / (STARTS + 2);
        return Math.clamp(length / 2 + (i % 2 == 0 ? by : -by), 0, Math.max(0, length - 1));
    }

    private static boolean holds(Rect rect, Point at) {
        return at.x() >= rect.x() - CLEAR_PX && at.x() < rect.x() + rect.width() + CLEAR_PX
                && at.y() >= rect.y() - CLEAR_PX && at.y() < rect.y() + rect.height() + CLEAR_PX;
    }

    /**
     * Where {@code scroll}'s drag starts so that it is centred on {@code over}: a long drag from the box's centre of a
     * box as wide as the frame ends off the frame, where a phone drops the touch (Home's island, 2026-12-08, 810 px from
     * x 540). The wheel and a diagonal drag start at {@code over}.
     */
    static Point from(Point over, Scroll scroll) {
        if (scroll.drag() == null) return over;
        int half = scroll.px() / 2;
        return switch (scroll.drag()) {
            case NORTH -> new Point(over.x(), over.y() + half);
            case SOUTH -> new Point(over.x(), over.y() - half);
            case EAST -> new Point(over.x() - half, over.y());
            case WEST -> new Point(over.x() + half, over.y());
            default -> over;
        };
    }

    /**
     * Whether the content inside {@code box} moved from {@code before} to {@code after}: for a list, shifted along
     * {@code axes} by more than a pixel, so a box that never holds still (Home's island, its clouds and characters,
     * 2026-12-08) still shows its end; anything changed when the shift cannot be read, and for a two-way area. More
     * than {@link #MOVED_SHARE} of the box changed is a move whatever the shift reads: a box holding layers that move at
     * their own speeds and a fixed HUD reads no shift after a jump that changed most of it (Home's island: a jump
     * changed 68 to 84 % of the box, its clouds and chat between two still looks 3 to 4.5 %).
     */
    static boolean moved(BufferedImage before, BufferedImage after, Rect box, Axes axes) {
        if (before.getWidth() != after.getWidth() || before.getHeight() != after.getHeight()) return true;
        BufferedImage was = cut(before, box);
        BufferedImage now = cut(after, box);
        if (FrameShift.moved(was, now).isEmpty()) return false;
        if (axes == Axes.BOTH || changed(was, now) > MOVED_SHARE) return true;
        return FrameShift.shift(was, now, axes).map(s -> Math.abs(s.x()) + Math.abs(s.y()) > 1).orElse(true);
    }

    /** The share of {@code was}'s pixels, one in four each way, whose colour changed by more than a shade in {@code now}. */
    private static double changed(BufferedImage was, BufferedImage now) {
        int looked = 0;
        int differ = 0;
        for (int j = 0; j < was.getHeight(); j += 4) {
            for (int i = 0; i < was.getWidth(); i += 4) {
                int p = was.getRGB(i, j);
                int q = now.getRGB(i, j);
                int d = Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255))
                        + Math.abs((p & 255) - (q & 255));
                looked++;
                if (d > 24) differ++;
            }
        }
        return looked == 0 ? 0 : (double) differ / looked;
    }

    private static BufferedImage cut(BufferedImage frame, Rect box) {
        int x = Math.max(0, box.x());
        int y = Math.max(0, box.y());
        int w = Math.min(frame.getWidth() - x, box.width());
        int h = Math.min(frame.getHeight() - y, box.height());
        return frame.getSubimage(x, y, Math.max(1, w), Math.max(1, h));
    }

    /** {@code frame}'s crop of {@code box}, a picture of its own: a view keeps no whole frame alive. */
    private static BufferedImage crop(BufferedImage frame, Rect box) {
        BufferedImage cut = cut(frame, box);
        BufferedImage view = new BufferedImage(cut.getWidth(), cut.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = view.createGraphics();
        g.drawImage(cut, 0, 0, null);
        g.dispose();
        return view;
    }

    /**
     * {@code scroll}'s drag turned to go {@code way}, {@code px} long, slowly: {@link #JUMP_PX_PER_MS} at most, never
     * quicker than the scroll's own time, so the game does not fling on past it.
     */
    static Scroll slowly(Scroll scroll, Order way, int px) {
        Duration slow = Duration.ofMillis(Math.round(px / JUMP_PX_PER_MS));
        Duration time = scroll.time().compareTo(slow) < 0 ? slow : scroll.time();
        return Scroll.drag(way, px, time).settle(scroll.settle());
    }
}
