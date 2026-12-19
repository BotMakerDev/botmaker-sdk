// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Axes;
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
import java.util.Map;
import java.util.Optional;

/**
 * The walk of an area surveyed as views (2026-12-08, spec § The walk): it jumps as the survey did, toward the view a
 * part's place names, column first, then row, and after each jump recognises the view it landed on by the box's crop.
 * A fling that went further than one view, or a jump that stopped short, is caught by the recognition: the next jump
 * goes on from where the area is, never from where it was meant to be. Pixels only, never a UI tree.
 */
public final class AreaViews {

    /**
     * The score the box's crop must reach on a view to be that view: a live area (clouds, characters, a day passing)
     * never matches its picture whole. Phase 6 of the plan sets it on Home's frames.
     */
    public static final double VIEW_SCORE = 0.7;

    /**
     * How far inside the box, of its size each side, the crop is cut: its middle half. The view is recognised a quarter
     * of the box off its place too, so a jump back from the end view, which the survey took short of a whole jump where
     * the area stopped, still lands on one.
     */
    private static final double INSET = 0.25;

    /** Below this spread of grey the crop holds nothing to recognise (a popup's flat veil). */
    private static final double FLAT = 4;

    private AreaViews() {}

    /**
     * The frame once {@code area}, on {@code frame}, shows the view {@code in} names, jumped to from the view it shows
     * now; {@code frame} itself when it shows it already. Empty when the box is not on the frame, {@code in} names no
     * view or one with no picture, no view is recognised (before or after a jump and a half), a jump lands on the view
     * it left (the area at its end, or held), the jump that way is one the area's scroll cannot make, or twice as many
     * jumps as there are views did not bring it.
     */
    public static Optional<BufferedImage> to(Reach reach, Scrolling area, Inside in, BufferedImage frame,
                                             Map<AreaSurvey.View, BufferedImage> views) {
        return to(reach, area, in, frame, views, null);
    }

    /**
     * {@link #to}, for {@code of}, the picture the walk brings: an area of a relit screen's picture recognises its views
     * by the picture model too when colour knows none ({@link Reach#relitView}).
     */
    public static Optional<BufferedImage> to(Reach reach, Scrolling area, Inside in, BufferedImage frame,
                                             Map<AreaSurvey.View, BufferedImage> views, ImageTemplate of) {
        if (!in.inView() || area.scroll() == null || !area.scroll().moves()) return Optional.empty();
        AreaSurvey.View target = new AreaSurvey.View(in.column(), in.row());
        // A view whose picture is gone cannot be recognised: jumping toward it would go on blind.
        if (!views.containsKey(target)) return Optional.empty();
        Optional<Rect> placed = reach.onFrame(area.box(), frame);
        if (placed.isEmpty()) return Optional.empty();
        Rect box = placed.get();
        int most = 2 * views.size();
        int jumps = 0;
        BufferedImage now = frame;
        Optional<AreaSurvey.View> at = which(reach, of, frame, box, views);
        while (at.isPresent()) {
            if (at.get().equals(target)) return Optional.of(now);
            if (jumps >= most) return Optional.empty();
            Optional<Scroll> jump = toward(area, at.get(), target, box);
            if (jump.isEmpty()) return Optional.empty();
            now = AreaSurvey.scrolled(reach, box.center(), jump.get(), now, box, area.axes());
            jumps++;
            if (Wait.stopped(reach)) return Optional.empty();
            Optional<AreaSurvey.View> landed = which(reach, of, now, box, views);
            // Between two views (a jump back from the short end view): half a jump on lands near the next one.
            if (landed.isEmpty() && jump.get().drag() != null) {
                Scroll half = Scroll.drag(jump.get().drag(), Math.max(1, jump.get().px() / 2), jump.get().time())
                        .settle(jump.get().settle());
                now = AreaSurvey.scrolled(reach, box.center(), half, now, box, area.axes());
                jumps++;
                if (Wait.stopped(reach)) return Optional.empty();
                landed = which(reach, of, now, box, views);
            }
            if (landed.equals(at)) return Optional.empty();
            at = landed;
        }
        return Optional.empty();
    }

    /** {@link #which(BufferedImage, Rect, Map)}, else, for a relit screen's area, the picture model's view. */
    static Optional<AreaSurvey.View> which(Reach reach, ImageTemplate of, BufferedImage frame, Rect box,
                                           Map<AreaSurvey.View, BufferedImage> views) {
        Optional<AreaSurvey.View> byColour = which(frame, box, views);
        return byColour.isPresent() || of == null ? byColour : reach.relitView(of, frame, box, views);
    }

    /**
     * The view {@code box} shows on {@code frame}: the one its crop, cut a little inside the box, matches best
     * ({@code TM_CCOEFF_NORMED}), at least {@link #VIEW_SCORE}; empty when none does, or the crop is flat.
     */
    public static Optional<AreaSurvey.View> which(BufferedImage frame, Rect box,
                                                  Map<AreaSurvey.View, BufferedImage> views) {
        int dx = (int) Math.round(box.width() * INSET);
        int dy = (int) Math.round(box.height() * INSET);
        Rect inner = new Rect(box.x() + dx, box.y() + dy, box.width() - 2 * dx, box.height() - 2 * dy);
        if (inner.width() <= 0 || inner.height() <= 0) return Optional.empty();
        BufferedImage crop = Images.cut(frame, inner);
        if (flat(crop)) return Optional.empty();
        ImageTemplate shown = ImageTemplate.of("view", crop);
        try {
            AreaSurvey.View best = null;
            double score = VIEW_SCORE;
            for (Map.Entry<AreaSurvey.View, BufferedImage> view : views.entrySet()) {
                BufferedImage picture = view.getValue();
                if (crop.getWidth() > picture.getWidth() || crop.getHeight() > picture.getHeight()) continue;
                MatchResult match = ImageFinder.bestMatch(shown, new StillSource(picture));
                if (match.isFound() && match.confidence() >= score) {
                    best = view.getKey();
                    score = match.confidence();
                }
            }
            return Optional.ofNullable(best);
        } finally {
            shown.close();
        }
    }

    /**
     * One jump of {@code area}'s scroll from view {@code at} toward {@code target}, as the survey jumped: a list (one
     * way) along its own scroll ahead, or back; a two-way area column first, dragged west for a column on and north for
     * a row on. A drag goes half of {@code box}, slowly ({@link AreaSurvey#jump}), the wheel by its own notches. Empty when a list's views are
     * not in one line.
     */
    static Optional<Scroll> toward(Scrolling area, AreaSurvey.View at, AreaSurvey.View target, Rect box) {
        Scroll scroll = area.scroll();
        int across = Integer.compare(target.column(), at.column());
        int down = Integer.compare(target.row(), at.row());
        if (area.axes() != Axes.BOTH || scroll.drag() == null) {
            // A list's views go one way, numbered by its own scroll's jumps.
            if (across != 0 && down != 0) return Optional.empty();
            Scroll ahead = across + down > 0 ? scroll : scroll.back();
            return Optional.of(ahead.drag() == null ? ahead : AreaSurvey.jump(scroll, ahead.drag(), box));
        }
        // Dragged west, the content goes left and the view right.
        Order way = across > 0 ? Order.WEST : across < 0 ? Order.EAST : down > 0 ? Order.NORTH : Order.SOUTH;
        return Optional.of(AreaSurvey.jump(scroll, way, box));
    }

    /** Whether {@code image}'s grey barely varies: nothing on it to recognise. */
    private static boolean flat(BufferedImage image) {
        double sum = 0;
        double squares = 0;
        int n = 0;
        for (int y = 0; y < image.getHeight(); y += 3) {
            for (int x = 0; x < image.getWidth(); x += 3) {
                int rgb = image.getRGB(x, y);
                double grey = ((rgb >> 16 & 0xff) + (rgb >> 8 & 0xff) + (rgb & 0xff)) / 3.0;
                sum += grey;
                squares += grey * grey;
                n++;
            }
        }
        if (n == 0) return true;
        double mean = sum / n;
        return Math.sqrt(Math.max(0, squares / n - mean * mean)) < FLAT;
    }
}
