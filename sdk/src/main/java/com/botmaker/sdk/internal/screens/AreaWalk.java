// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.internal.vision.Images;

import java.awt.image.BufferedImage;
import java.util.Optional;

/**
 * The walk (2026-11-28, spec § The walk): a scrolling area scrolled until a part placed in its content shows in its
 * box. Where the view is comes from the box's crop matched on the area's whole content, else from the last place and
 * how far the pixels moved ({@link FrameShift}); the area is scrolled by the difference, one of its scrolls at a time,
 * the game let settle between them. Any target: it reads pixels only, never a UI tree.
 */
public final class AreaWalk {

    /** How far inside the box's edges, of its size, a part's place must be to count as showing. */
    static final double MARGIN = 0.15;

    /** How long the box must hold still after a scroll, as the survey waits. */
    private static final long QUIET_MS = 600;

    /**
     * The score the box's whole view must reach on the content: a floating button the stitch left out of the content
     * still shows on the frame.
     */
    public static final double VIEW_SCORE = 0.8;

    private AreaWalk() {}

    /**
     * The frame once {@code area}, on {@code frame}, shows the place {@code in} names in its box, scrolled as it
     * scrolls; {@code frame} itself when it shows it already. Empty when the area's box is not on the frame, the view
     * cannot be found on {@code content}, the area stopped moving short of the place, or its most scrolls ran out.
     */
    public static Optional<BufferedImage> to(Reach reach, Scrolling area, Inside in, BufferedImage frame,
                                             BufferedImage content) {
        if (area.scroll() == null || !area.scroll().moves()) return Optional.empty();
        Optional<Rect> placed = reach.onFrame(area.box(), frame);
        if (placed.isEmpty()) return Optional.empty();
        Rect box = placed.get();
        // The content is in the survey's pixels: a box shown at another size (a window resized, another density) has
        // no view on it to match, nor places in the same pixels.
        if (!asSurveyed(area, box, content)) return Optional.empty();
        Point target = new Point((int) Math.round(in.across() * box.width()),
                (int) Math.round(in.down() * box.height()));
        // A place past the content's edges is one the survey never saw.
        if (target.x() >= content.getWidth() || target.y() >= content.getHeight()) return Optional.empty();
        boolean wheel = area.scroll().drag() == null;
        // The wheel scrolls one way only: a place out of view across it cannot be brought.
        if (wheel && (target.x() < 0 || target.x() >= box.width())) return Optional.empty();
        Optional<Point> found = view(frame, box, content, VIEW_SCORE);
        if (found.isEmpty()) return Optional.empty();
        Point at = found.get();
        BufferedImage now = frame;
        int most = Math.max(1, area.scroll().most()) * 2;
        int lastDy = 0;
        for (int i = 0; ; i++) {
            int dx = wheel ? 0 : need(target.x(), at.x(), box.width(), content.getWidth());
            int dy = need(target.y(), at.y(), box.height(), content.getHeight());
            if (dx == 0 && dy == 0) return Optional.of(now);
            // Out of scrolls, or a wheel's notch stepping over the place back and forth: as near as it gets.
            if (i == most || wheel && lastDy != 0 && Integer.signum(dy) != Integer.signum(lastDy)) {
                return shows(target, at, box) ? Optional.of(now) : Optional.empty();
            }
            lastDy = dy;
            BufferedImage before = now;
            reach.scroll(box.center(), step(area.scroll(), dx, dy));
            now = Wait.settled(reach, before, QUIET_MS, reach.nowMs() + area.scroll().settle().toMillis())
                    .orElseGet(() -> reach.look().orElse(before));
            if (Wait.stopped(reach)) return Optional.empty();
            // A scroll that moved nothing met the area's end short of the place.
            if (same(before, now, box)) return Optional.empty();
            Point was = at;
            BufferedImage after = now;
            // Moved, but where to is unsure (a row animating, a floating button): the next scroll goes on from the last
            // known place, and the scrolls left bound it.
            at = view(now, box, content, VIEW_SCORE).or(() -> shifted(was, before, after, box)).orElse(was);
        }
    }

    /** Whether {@code box} is the size the survey saw it at, to 2 %: {@code content} is that many boxes. */
    static boolean asSurveyed(Scrolling area, Rect box, BufferedImage content) {
        double high = area.tall() > 0 ? content.getHeight() / area.tall() : box.height();
        double wide = area.wide() > 0 ? content.getWidth() / area.wide() : box.width();
        return Math.abs(high - box.height()) <= box.height() * 0.02 && Math.abs(wide - box.width()) <= box.width() * 0.02;
    }

    /** Whether {@code target} shows in a {@code box} sized view at {@code at}. */
    private static boolean shows(Point target, Point at, Rect box) {
        return target.x() >= at.x() && target.x() < at.x() + box.width() && target.y() >= at.y()
                && target.y() < at.y() + box.height();
    }

    /** Whether {@code box}'s pixels are the same on {@code before} and {@code after}. */
    private static boolean same(BufferedImage before, BufferedImage after, Rect box) {
        int bottom = Math.min(box.y() + box.height(), Math.min(before.getHeight(), after.getHeight()));
        int right = Math.min(box.x() + box.width(), Math.min(before.getWidth(), after.getWidth()));
        for (int y = Math.max(0, box.y()); y < bottom; y += 2) {
            for (int x = Math.max(0, box.x()); x < right; x += 2) {
                if (before.getRGB(x, y) != after.getRGB(x, y)) return false;
            }
        }
        return true;
    }

    /**
     * Where {@code box}'s view on {@code frame} sits on {@code content}, its top left in the content's pixels, matched
     * as a picture is at {@code score}; empty when it is not there. Matched here, never through a {@link Reach}: a
     * reach finds a bot's pictures by their file, and the view is a crop of this frame.
     */
    public static Optional<Point> view(BufferedImage frame, Rect box, BufferedImage content, double score) {
        if (box.width() > content.getWidth() || box.height() > content.getHeight()) return Optional.empty();
        ImageTemplate view = ImageTemplate.of("view", Images.cut(frame, box));
        try {
            MatchResult best = ImageFinder.bestMatch(view, new StillSource(content));
            return best.isFound() && best.confidence() >= score
                    ? Optional.of(new Point(best.rect().x(), best.rect().y())) : Optional.empty();
        } finally {
            view.close();
        }
    }

    /** {@code was} moved as the box's pixels moved from {@code before} to {@code after}; empty when that is unsure. */
    private static Optional<Point> shifted(Point was, BufferedImage before, BufferedImage after, Rect box) {
        return FrameShift.of(Images.cut(before, box), Images.cut(after, box))
                .map(moved -> new Point(was.x() - moved.x(), was.y() - moved.y()));
    }

    /**
     * How far, in pixels, a view at {@code view} of {@code size} along one way of a content {@code total} long must
     * move to bring {@code target} to its middle, never past the content's edges; 0 when the target is inside its
     * margins already, or the view is as near as the edge lets it be.
     */
    static int need(int target, int view, int size, int total) {
        int margin = (int) Math.round(size * MARGIN);
        if (target >= view + margin && target <= view + size - margin) return 0;
        int wanted = Math.max(0, Math.min(Math.max(0, total - size), target - size / 2));
        // A few pixels off the edge the place shows already; a scroll that short would not move the area.
        int moved = wanted - view;
        return Math.abs(moved) < Math.max(4, margin / 3) ? 0 : moved;
    }

    /**
     * One scroll of {@code scroll}'s kind moving the view {@code dx}, {@code dy} pixels (right and down positive): the
     * wheel by its own notches up or down, a drag by the distance, at most its own length, along the longer way.
     */
    static Scroll step(Scroll scroll, int dx, int dy) {
        if (scroll.drag() == null) {
            int notches = Math.abs(scroll.notches());
            return Scroll.wheel(dy > 0 ? -notches : notches).settle(scroll.settle());
        }
        boolean down = Math.abs(dy) >= Math.abs(dx);
        int px = Math.min(Math.abs(down ? dy : dx), scroll.px());
        // Dragged north, the content goes up and the view down.
        Order way = down ? (dy > 0 ? Order.NORTH : Order.SOUTH) : (dx > 0 ? Order.WEST : Order.EAST);
        return Scroll.drag(way, px, scroll.time()).settle(scroll.settle());
    }
}
