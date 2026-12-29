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
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A scrolling area surveyed on the game (2026-11-28): scrolled once to find its box by what moved and what stayed,
 * then taken as still views one jump apart to its end, each view the box's crop once the game held still, and scrolled
 * back to where it started. Views are never stitched (2026-12-08): a game whose layers scroll at different speeds
 * (Home's island, its sky slower than its ground) has no one content to stitch. A list goes one way; a two-way area
 * is walked from view to view, wherever one shows something on a side ({@link Grid}). It acts only through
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

    /** A view's place among the area's views: columns across from the leftmost, rows down from the top. */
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
        return new Grid(reach, over, scroll, box, most, lead.getLast()).surveyed(first);
    }

    /**
     * The walk of a two-way area, from view to view: to the nearest place not seen yet beside a view that shows something
     * on that side, until none is left. Content shaped like a star (Space Clicker's talent tree, 2026-12-29) has empty
     * corners, and walked row by row they took most of the time: here no jump goes into one. A jump toward something
     * that changes nothing is the area's edge, so blank ground is never taken for it. What stands apart from the rest by
     * more than half a box of blank ground is not found.
     */
    private static final class Grid {
        private final Reach reach;
        private final Point over;
        private final Scroll scroll;
        private final Rect box;
        private final int most;
        private final Map<View, BufferedImage> views = new LinkedHashMap<>();
        private final Blank blank;
        private final BufferedImage start;
        private BufferedImage last;
        private View at = new View(0, 0);
        /** The ways that lead no further: a view's edge of the area, or one past {@link #most}. */
        private final Set<Way> shut = new HashSet<>();
        /** What the jump onto an edge's view moved, where the edge stopped it short: the jump off it is as long. */
        private final Map<Way, Integer> cutShort = new HashMap<>();
        /** Whether a view shows something on a side, as far as what stays in place is known. */
        private final Map<Way, Boolean> shows = new HashMap<>();
        private boolean ended = true;

        /** Going {@code order} from {@code from}. */
        private record Way(View from, Order order) {
            View to() {
                return switch (order) {
                    case WEST -> new View(from.column() + 1, from.row());
                    case EAST -> new View(from.column() - 1, from.row());
                    case NORTH -> new View(from.column(), from.row() + 1);
                    default -> new View(from.column(), from.row() - 1);
                };
            }
        }

        Grid(Reach reach, Point over, Scroll scroll, Rect box, int most, BufferedImage start) {
            this.reach = reach;
            this.over = over;
            this.scroll = scroll;
            this.box = box;
            this.most = most;
            this.start = start;
            this.last = start;
            BufferedImage view = crop(start, box);
            this.blank = new Blank(view);
            views.put(at, view);
        }

        Surveyed surveyed(BufferedImage first) {
            for (Optional<Way> next = next(); next.isPresent() && !Wait.stopped(reach); next = next()) {
                go(next.get().from());
                if (!Wait.stopped(reach)) explore(next.get());
            }
            if (Wait.stopped(reach)) return Surveyed.failed(first, "The survey was stopped.");
            go(new View(0, 0));
            boolean back = !moved(start, last, box, Axes.BOTH);
            return new Surveyed(fromZero(views), box, ended, first, back, null);
        }

        /** The way to a place not seen yet that costs the fewest jumps, or none when all that shows was followed. */
        private Optional<Way> next() {
            Way best = null;
            for (Map.Entry<View, BufferedImage> view : views.entrySet()) {
                for (Order order : List.of(Order.WEST, Order.EAST, Order.NORTH, Order.SOUTH)) {
                    Way way = new Way(view.getKey(), order);
                    if (views.containsKey(way.to()) || shut.contains(way)) continue;
                    if (best != null && far(way.from()) >= far(best.from())) continue;
                    if (shows.computeIfAbsent(way, w -> blank.shows(view.getValue(), w.order()))) best = way;
                }
            }
            return Optional.ofNullable(best);
        }

        private int far(View view) {
            return Math.abs(view.column() - at.column()) + Math.abs(view.row() - at.row());
        }

        /** Jumps {@code way}, from its view, and keeps what shows there; shut when nothing moved. */
        private void explore(Way way) {
            if (beyond(way.to())) {
                shut.add(way);
                ended = false;
                return;
            }
            BufferedImage was = last;
            if (!jumped(way.order(), half(way.order()))) {
                shut.add(way);
                return;
            }
            at = way.to();
            BufferedImage view = crop(last, box);
            views.put(at, view);
            if (blank.seen(view)) shows.clear();
            FrameShift.shift(cut(was, box), cut(last, box), Axes.BOTH)
                    .map(shift -> way.order() == Order.WEST || way.order() == Order.EAST ? shift.x() : shift.y())
                    .map(Math::abs).filter(px -> px > 0 && px < half(way.order()) * 9 / 10)
                    .ifPresent(px -> cutShort.put(new Way(at, opposite(way.order())), px));
        }

        /** Whether {@code view} would make the views span more than {@link #most} jumps one way. */
        private boolean beyond(View view) {
            return views.keySet().stream().anyMatch(seen -> Math.abs(seen.column() - view.column()) > most
                    || Math.abs(seen.row() - view.row()) > most);
        }

        /** To {@code view}, across first: the area is a rectangle, so no way between two of its views leaves it. */
        private void go(View view) {
            while (!at.equals(view) && !Wait.stopped(reach)) {
                Order order = view.column() > at.column() ? Order.WEST : view.column() < at.column() ? Order.EAST
                        : view.row() > at.row() ? Order.NORTH : Order.SOUTH;
                Way way = new Way(at, order);
                jumped(order, cutShort.getOrDefault(way, half(order)));
                at = way.to();
            }
        }

        private int half(Order way) {
            return jump(scroll, way, box).px();
        }

        /** Jumps {@code px} {@code way} once: whether the box changed. */
        private boolean jumped(Order way, int px) {
            BufferedImage now = scrolled(reach, over, slowly(scroll, way, px), last, box, Axes.BOTH);
            boolean moved = moved(last, now, box, Axes.BOTH);
            last = now;
            return moved;
        }

        private static Order opposite(Order way) {
            return switch (way) {
                case WEST -> Order.EAST;
                case EAST -> Order.WEST;
                case NORTH -> Order.SOUTH;
                default -> Order.NORTH;
            };
        }
    }

    /**
     * Tells blank ground in a two-way area's views: a part of one colour, but for what stays in place while the content
     * moves (a button on top), which says nothing of the ground under it.
     */
    private static final class Blank {
        /** One pixel in this many each way is looked at. */
        private static final int STEP = 3;
        /** How far a channel may be from the ground's: a video frame blurs its colours. */
        private static final int NEAR = 16;
        /** Of the pixels looked at, one in this many shows something: less is a video frame's noise. */
        private static final int ONE_IN = 2000;

        private final BufferedImage first;
        /** The pixels looked at that were the same in every view so far, by row then column. */
        private final boolean[][] fixed;
        /** Whether no view but the first was seen: nothing is known to stay in place. */
        private boolean alone = true;

        Blank(BufferedImage first) {
            this.first = first;
            fixed = new boolean[(first.getHeight() + STEP - 1) / STEP][(first.getWidth() + STEP - 1) / STEP];
        }

        /** Takes a view in: whether what is known to stay in place changed. */
        boolean seen(BufferedImage view) {
            boolean changed = false;
            for (int j = 0; j < fixed.length; j++) {
                for (int i = 0; i < fixed[j].length; i++) {
                    boolean same = (alone || fixed[j][i])
                            && near(view.getRGB(i * STEP, j * STEP), first.getRGB(i * STEP, j * STEP));
                    changed |= same != fixed[j][i];
                    fixed[j][i] = same;
                }
            }
            alone = false;
            return changed;
        }

        /** Whether {@code view} shows something in its half that a drag {@code way} moves on from. */
        boolean shows(BufferedImage view, Order way) {
            int w = fixed[0].length;
            int h = fixed.length;
            int left = way == Order.WEST ? w / 2 : 0;
            int right = way == Order.EAST ? w / 2 : w;
            int top = way == Order.NORTH ? h / 2 : 0;
            int bottom = way == Order.SOUTH ? h / 2 : h;
            Map<Integer, Integer> counts = new HashMap<>();
            for (int j = top; j < bottom; j++) {
                for (int i = left; i < right; i++) {
                    if (!fixed[j][i]) counts.merge(view.getRGB(i * STEP, j * STEP), 1, Integer::sum);
                }
            }
            if (counts.isEmpty()) return false;
            int ground = counts.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
            int shown = counts.entrySet().stream().filter(count -> !near(count.getKey(), ground))
                    .mapToInt(Map.Entry::getValue).sum();
            return shown * ONE_IN > (right - left) * (bottom - top);
        }

        private static boolean near(int a, int b) {
            return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) <= NEAR
                    && Math.abs((a >> 8 & 255) - (b >> 8 & 255)) <= NEAR && Math.abs((a & 255) - (b & 255)) <= NEAR;
        }
    }

    /** {@code views} counted from their leftmost column and their top row: a walk may begin anywhere. */
    private static Map<View, BufferedImage> fromZero(Map<View, BufferedImage> views) {
        int left = views.keySet().stream().mapToInt(View::column).min().orElse(0);
        int top = views.keySet().stream().mapToInt(View::row).min().orElse(0);
        Map<View, BufferedImage> moved = new LinkedHashMap<>();
        views.forEach((view, crop) -> moved.put(new View(view.column() - left, view.row() - top), crop));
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
     * inside it, after one that moved from {@code before} or once {@link #QUIET_MS} passed with nothing moved; one look
     * is enough where it shows the content moved by a held drag's very length. The box
     * alone is watched: a small list still gliding after a swipe changes too little of the whole frame to tell. By the
     * scroll's settle, the last look taken.
     */
    static BufferedImage scrolled(Reach reach, Point over, Scroll scroll, BufferedImage before, Rect box,
                                          Axes axes) {
        Point from = from(over, scroll);
        // Held at its end a drag needs no slowness, and moves the content by its very length.
        Point to = scroll.drag() == null ? null : Reach.dragEnd(from, scroll);
        boolean exact = to != null && reach.dragHeld(from, to);
        if (!exact) reach.scroll(from, scroll);
        long quiet = reach.nowMs() + QUIET_MS;
        BufferedImage[] last = {null};
        boolean[] changed = {false};
        Optional<BufferedImage> held = Wait.until(reach, reach.nowMs() + scroll.settle().toMillis(), () -> {
            // All of one colour is a capture gone wrong, not the game (Space Clicker, 2026-12-29: one black frame in a
            // survey was kept as a view, and the walk lost its place).
            Optional<BufferedImage> now = reach.look().filter(frame -> !plain(frame));
            if (now.isEmpty()) return Optional.empty();
            BufferedImage was = last[0];
            last[0] = now.get();
            if (!changed[0]) changed[0] = moved(before, now.get(), box, axes);
            // Moved by the held drag's very length, it has arrived: a phone takes most of a second to give another look.
            if (exact && was == null && FrameShift.shift(cut(before, box), cut(now.get(), box), axes)
                    .filter(shift -> near(shift.x(), axes.across() ? to.x() - from.x() : 0)
                            && near(shift.y(), axes.down() ? to.y() - from.y() : 0)).isPresent()) return now;
            boolean still = was != null && !moved(was, now.get(), box, axes);
            return still && (changed[0] || reach.nowMs() >= quiet) ? now : Optional.empty();
        });
        return held.orElse(last[0] == null ? before : last[0]);
    }

    /** Within the pixel a shift is read to. */
    private static boolean near(int read, int dragged) {
        return Math.abs(read - dragged) <= 1;
    }

    /** Whether {@code frame} is of one colour all over, one pixel in eight each way looked at. */
    private static boolean plain(BufferedImage frame) {
        int colour = frame.getRGB(0, 0);
        for (int y = 0; y < frame.getHeight(); y += 8) {
            for (int x = 0; x < frame.getWidth(); x += 8) if (frame.getRGB(x, y) != colour) return false;
        }
        return true;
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
