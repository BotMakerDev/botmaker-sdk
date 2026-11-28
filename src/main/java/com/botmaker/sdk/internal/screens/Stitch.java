// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Axes;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A scrolling area's whole content, put together from the frames taken while it was scrolled (2026-11-28): each frame
 * cropped to the area's box, each crop placed against the one before it by {@link FrameShift}, then laid on one
 * picture. Pure: frames in, the content and each crop's place in it out; the scrolling is the caller's.
 *
 * <p>A list is one run of frames along its axis. A two-way area is rows of frames, taken right to the end, a step
 * down, left to the end, and so on; each row is put together across, and placed under the row above by the step down
 * between them.
 *
 * <p>The end is the first scroll that moved the content less than a quarter of the first one's step ({@link
 * com.botmaker.sdk.api.screens.Scroll}'s rule); the frames after it are left out. With no such scroll, a last scroll
 * short of three quarters of the step also ends the run, the content's end come part way through it. A content that
 * never showed its end within {@code most} scrolls is {@link Stitched#ended() not ended}: its area is endless. Each
 * point of the content takes the colour its most central views agree on, so what floats over the list at one place of
 * the box (a pinned bar, a fade at an edge, a button) is outvoted where other crops show the content clear; a point
 * only ever seen under it keeps it.
 */
public final class Stitch {

    /** Two pixels this close in each channel are the same: compression and dithering move a pixel a little. */
    private static final int SAME = 6;

    /** How far a box may move before the second scroll's is taken as the area's: under it, the same box. */
    private static final int BOX_SLACK = 4;

    /** How many views of a point, the most central, vote on its colour: a short step shows a point in many crops. */
    private static final int VIEWS = 5;

    private Stitch() {
    }

    /**
     * The content and where each crop of it sits: {@code places.get(i)} is the top-left in {@code content} of the
     * crop of the {@code i}-th frame used, {@code box} the frames' box the crops were cut from, {@code ended} whether
     * the end showed.
     */
    public record Stitched(BufferedImage content, List<Point> places, Rect box, boolean ended) {
        public Stitched {
            places = List.copyOf(places);
        }
    }

    /**
     * {@code frames}, taken one scroll apart, put together inside the box where they changed. The box is measured
     * between the first two frames, or between the second and third when the first scroll changed it (a title that
     * collapses as the list scrolls), the first frame then left out. Empty when nothing moved, or when a pair could
     * not be placed (one flat colour).
     */
    public static Optional<Stitched> of(List<BufferedImage> frames, Axes axes, int most) {
        if (frames.size() < 2) return Optional.empty();
        Optional<Rect> first = moved(frames.get(0), frames.get(1));
        if (first.isEmpty()) return Optional.empty();
        if (frames.size() > 2) {
            Optional<Rect> second = moved(frames.get(1), frames.get(2));
            if (second.isPresent() && collapsed(first.get(), second.get())) {
                return of(frames.subList(1, frames.size()), second.get(), axes, most);
            }
        }
        return of(frames, first.get(), axes, most);
    }

    /**
     * {@code frames}, taken one scroll apart along a list's axis, cropped to {@code box} and put together. A two-way
     * area is put together by {@link #ofRows}.
     */
    public static Optional<Stitched> of(List<BufferedImage> frames, Rect box, Axes axes, int most) {
        if (axes == Axes.BOTH) throw new IllegalArgumentException("A two-way area is put together by its rows");
        Optional<Run> run = run(crops(frames, box), axes, most, false);
        return run.map(r -> new Stitched(lay(r.crops(), r.places(), box), r.places(), box, r.ended()));
    }

    /**
     * Rows of frames of a two-way area, in the order taken: the first row going right, the next left, and so on, each
     * row's first frame a step down from the row above's last, and each row's frames ending where it was left. Each row
     * is put together across; the rows end at a step down that moved the content too little. The area is {@link
     * Stitched#ended() ended} when every row and the rows' own run ended within {@code most} scrolls. Empty when a pair
     * could not be placed, or the box fits no frame.
     */
    public static Optional<Stitched> ofRows(List<List<BufferedImage>> rows, Rect box, int most) {
        List<BufferedImage> crops = new ArrayList<>();
        List<Point> places = new ArrayList<>();
        boolean acrossEnded = true;
        boolean downEnded = false;
        Point rowStart = new Point(0, 0);
        BufferedImage above = null;
        int down = 0;
        int rowsUsed = 0;
        for (List<BufferedImage> row : rows) {
            if (rowsUsed > most) break;
            List<BufferedImage> cut = crops(row, box);
            if (cut.isEmpty()) return Optional.empty();
            boolean last = false;
            if (above != null) {
                // A step down: the row starts under where the row above was left.
                Optional<Point> shift = shift(above, cut.getFirst(), Axes.VERTICAL);
                if (shift.isEmpty()) return Optional.empty();
                int dy = -shift.get().y();
                if (dy == 0) {
                    downEnded = true;
                    break;
                }
                if (down == 0) down = Math.abs(dy);
                else last = stops(Math.abs(dy), down);
                Point leftAt = places.getLast();
                rowStart = new Point(leftAt.x(), leftAt.y() + dy);
            }
            // A row no wider than the box moves nothing across: one crop, at its end both ways.
            Optional<Run> run = run(cut, Axes.HORIZONTAL, Integer.MAX_VALUE, true);
            if (run.isEmpty()) return Optional.empty();
            acrossEnded &= run.get().ended();
            Point first = run.get().places().getFirst();
            for (int i = 0; i < run.get().crops().size(); i++) {
                Point at = run.get().places().get(i);
                crops.add(run.get().crops().get(i));
                places.add(new Point(rowStart.x() + at.x() - first.x(), rowStart.y() + at.y() - first.y()));
            }
            // The next step down starts from where this row was left: its last frame, at its last kept place.
            above = cut.getLast();
            rowsUsed++;
            if (last) {
                downEnded = true;
                break;
            }
        }
        if (crops.isEmpty()) return Optional.empty();
        List<Point> placed = fromOrigin(places);
        return Optional.of(new Stitched(lay(crops, placed, box), placed, box, acrossEnded && downEnded));
    }

    /**
     * The box where {@code before} and {@code after} differ: what moved. Empty when they are the same or differ in
     * size.
     */
    public static Optional<Rect> moved(BufferedImage before, BufferedImage after) {
        if (before.getWidth() != after.getWidth() || before.getHeight() != after.getHeight()) return Optional.empty();
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < before.getHeight(); y++) {
            for (int x = 0; x < before.getWidth(); x++) {
                if (same(before.getRGB(x, y), after.getRGB(x, y))) continue;
                left = Math.min(left, x);
                top = Math.min(top, y);
                right = Math.max(right, x);
                bottom = Math.max(bottom, y);
            }
        }
        return right < 0 ? Optional.empty() : Optional.of(new Rect(left, top, right - left + 1, bottom - top + 1));
    }

    /** Whether a scroll that moved the content {@code moved} px, the first having moved it {@code step}, is the end. */
    public static boolean stops(int moved, int step) {
        return moved * 4 < step;
    }

    /** One run of crops along an axis, and each one's place, from the first's at the origin. */
    private record Run(List<BufferedImage> crops, List<Point> places, boolean ended) {}

    /**
     * {@code crops} placed one after the other along {@code axes}, up to the end or {@code most} scrolls: empty when a
     * pair could not be placed, or the first scroll moved nothing.
     */
    private static Optional<Run> run(List<BufferedImage> crops, Axes axes, int most, boolean stillIsEnd) {
        if (crops.isEmpty()) return Optional.empty();
        if (crops.size() == 1 && stillIsEnd) return Optional.of(new Run(crops, List.of(new Point(0, 0)), true));
        List<BufferedImage> used = new ArrayList<>(List.of(crops.getFirst()));
        List<Point> places = new ArrayList<>(List.of(new Point(0, 0)));
        int step = 0;
        boolean stopped = false;
        int i = 1;
        for (; i < crops.size() && i <= most && !stopped; i++) {
            Optional<Point> shift = shift(crops.get(i - 1), crops.get(i), axes);
            if (shift.isEmpty()) return Optional.empty();
            int dx = -shift.get().x();
            int dy = -shift.get().y();
            int moved = Math.abs(dx) + Math.abs(dy);
            if (step == 0) {
                if (moved == 0) {
                    return stillIsEnd ? Optional.of(new Run(used, List.of(new Point(0, 0)), true)) : Optional.empty();
                }
                step = moved;
            } else {
                stopped = stops(moved, step);
            }
            // The end's own short scroll still shows the content's last pixels; one that moved nothing shows none.
            if (moved > 0) {
                Point last = places.getLast();
                places.add(new Point(last.x() + dx, last.y() + dy));
                used.add(crops.get(i));
            }
        }
        boolean allSeen = i == crops.size();
        boolean ended = stopped || allSeen && endsShort(places, step);
        return Optional.of(new Run(List.copyOf(used), fromOrigin(places), ended));
    }

    /**
     * How far the content moved from {@code before} to {@code after} along {@code axes}, in pixels. Phase correlation
     * reads a shift only up to half the crop each way and folds a longer one onto a shorter; of the shifts it could
     * mean, the one whose overlap matches best is taken. Empty when the correlation is not sure.
     */
    static Optional<Point> shift(BufferedImage before, BufferedImage after, Axes axes) {
        Optional<Point> read = FrameShift.of(before, after);
        if (read.isEmpty()) return axes == Axes.BOTH ? Optional.empty() : searched(before, after, axes);
        // Along the axis only: a list that drifts a pixel across is the correlation's noise, not the list's.
        int x = axes.across() ? read.get().x() : 0;
        int y = axes.down() ? read.get().y() : 0;
        int w = before.getWidth();
        int h = before.getHeight();
        Point best = null;
        double least = Double.MAX_VALUE;
        for (int cx : axes.across() ? new int[]{x, x - w, x + w} : new int[]{0}) {
            for (int cy : axes.down() ? new int[]{y, y - h, y + h} : new int[]{0}) {
                double differs = differs(before, after, cx, cy);
                if (differs < least) {
                    least = differs;
                    best = new Point(cx, cy);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * The shift along one axis whose overlap matches best, tried every two pixels then each pixel around the best: the
     * correlation's answer near half a crop, where it is least sure. Empty when no shift matches clearly better than
     * the rest (one flat colour matches everywhere).
     */
    private static Optional<Point> searched(BufferedImage before, BufferedImage after, Axes axes) {
        int size = axes.down() ? before.getHeight() : before.getWidth();
        int reach = size * 9 / 10;
        List<Double> all = new ArrayList<>();
        int best = 0;
        double least = Double.MAX_VALUE;
        for (int d = -reach; d <= reach; d += 2) {
            double differs = axes.down() ? differs(before, after, 0, d) : differs(before, after, d, 0);
            all.add(differs);
            if (differs < least) {
                least = differs;
                best = d;
            }
        }
        for (int d = best - 1; d <= best + 1; d++) {
            double differs = axes.down() ? differs(before, after, 0, d) : differs(before, after, d, 0);
            if (differs < least) {
                least = differs;
                best = d;
            }
        }
        double median = all.stream().sorted().toList().get(all.size() / 2);
        if (!(least < median / 2)) return Optional.empty();
        return Optional.of(axes.down() ? new Point(0, best) : new Point(best, 0));
    }

    /**
     * How much {@code after} differs from {@code before} moved by {@code (dx, dy)}, on average over their overlap;
     * the most when they overlap by less than a tenth.
     */
    private static double differs(BufferedImage before, BufferedImage after, int dx, int dy) {
        int w = before.getWidth();
        int h = before.getHeight();
        int x0 = Math.max(0, dx);
        int y0 = Math.max(0, dy);
        int x1 = Math.min(w, w + dx);
        int y1 = Math.min(h, h + dy);
        if ((x1 - x0) * 10 < w || (y1 - y0) * 10 < h) return Double.MAX_VALUE;
        long sum = 0;
        long count = 0;
        // Every other pixel each way: the overlap's blocks are far larger than that.
        for (int y = y0; y < y1; y += 2) {
            for (int x = x0; x < x1; x += 2) {
                int a = before.getRGB(x - dx, y - dy);
                int b = after.getRGB(x, y);
                sum += Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF));
                count++;
            }
        }
        return count == 0 ? Double.MAX_VALUE : (double) sum / count;
    }

    /**
     * Whether the last scroll of a run with no stopping frame moved less than three quarters of the step: the content's
     * end came part way through it, as a list's last scroll shows.
     */
    private static boolean endsShort(List<Point> places, int step) {
        if (places.size() < 3) return false;
        Point a = places.get(places.size() - 2);
        Point b = places.getLast();
        int moved = Math.abs(b.x() - a.x()) + Math.abs(b.y() - a.y());
        return moved * 4 < step * 3;
    }

    /** Each frame cut to {@code box}; frames the box does not fit are left out. */
    private static List<BufferedImage> crops(List<BufferedImage> frames, Rect box) {
        List<BufferedImage> crops = new ArrayList<>();
        for (BufferedImage frame : frames) {
            if (box.x() < 0 || box.y() < 0 || box.x() + box.width() > frame.getWidth()
                    || box.y() + box.height() > frame.getHeight()) {
                continue;
            }
            BufferedImage crop = new BufferedImage(box.width(), box.height(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = crop.createGraphics();
            g.drawImage(frame.getSubimage(box.x(), box.y(), box.width(), box.height()), 0, 0, null);
            g.dispose();
            crops.add(crop);
        }
        return crops;
    }

    /**
     * The crops laid at their places on one picture, clear where none shows. Each point takes the colour most of its
     * {@link #VIEWS} most central views agree on: what floats over the content (a search bar pinned at the box's top, a
     * fade under the navigation bar, a scroll bar, a button) sits at one place of the box, so it covers a point in one
     * view of several, and mostly near the box's edges. On a tie, a view whose pixel of the box is not the same in every
     * crop (a floating part is) wins, then the most central. (B4b, 2026-11-28: the first crop to show a point won
     * before, which took each row a scroll brought in from the box's bottom edge, faded.)
     */
    private static BufferedImage lay(List<BufferedImage> crops, List<Point> places, Rect box) {
        int n = crops.size();
        int[] px = new int[n];
        int[] py = new int[n];
        int width = 0;
        int height = 0;
        for (int c = 0; c < n; c++) {
            px[c] = places.get(c).x();
            py[c] = places.get(c).y();
            width = Math.max(width, px[c] + box.width());
            height = Math.max(height, py[c] + box.height());
        }
        int w = box.width();
        int h = box.height();
        // Central along the ways the crops moved: across that way every view of a point sits at one place.
        boolean across = spread(px) > BOX_SLACK;
        boolean down = spread(py) > BOX_SLACK;
        List<int[]> pixels = new ArrayList<>();
        for (BufferedImage crop : crops) pixels.add(crop.getRGB(0, 0, w, h, null, 0, w));
        boolean[] steady = steady(pixels, w * h, across || down);
        int[] laid = new int[width * height];
        int[] colours = new int[VIEWS];
        int[] centrality = new int[VIEWS];
        boolean[] still = new boolean[VIEWS];
        int[] row = new int[n];
        for (int y = 0; y < height; y++) {
            // The crops this row of the content crosses.
            int crossing = 0;
            for (int c = 0; c < n; c++) if (y >= py[c] && y < py[c] + h) row[crossing++] = c;
            for (int x = 0; x < width; x++) {
                int views = 0;
                for (int k = 0; k < crossing; k++) {
                    int c = row[k];
                    int cx = x - px[c];
                    int cy = y - py[c];
                    if (cx < 0 || cx >= w) continue;
                    int central = Math.min(across ? Math.min(cx, w - 1 - cx) : Integer.MAX_VALUE,
                            down ? Math.min(cy, h - 1 - cy) : Integer.MAX_VALUE);
                    // Kept most central first, the VIEWS best only.
                    int i = Math.min(views, VIEWS - 1);
                    if (views == VIEWS && central <= centrality[i]) continue;
                    while (i > 0 && centrality[i - 1] < central) {
                        colours[i] = colours[i - 1];
                        centrality[i] = centrality[i - 1];
                        still[i] = still[i - 1];
                        i--;
                    }
                    colours[i] = pixels.get(c)[cy * w + cx];
                    centrality[i] = central;
                    still[i] = steady[cy * w + cx];
                    views = Math.min(VIEWS, views + 1);
                }
                if (views == 0) continue;
                int best = 0;
                int agreed = 0;
                for (int i = 0; i < views; i++) {
                    int with = 0;
                    for (int j = 0; j < views; j++) if (same(colours[i], colours[j])) with++;
                    if (with > agreed || with == agreed && still[best] && !still[i]) {
                        agreed = with;
                        best = i;
                    }
                }
                laid[y * width + x] = 0xFF000000 | colours[best];
            }
        }
        BufferedImage content = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        content.setRGB(0, 0, width, height, laid, 0, width);
        return content;
    }

    /**
     * Which pixels of the box held one colour in every crop, the crops having {@code moved}, that colour not the
     * background's (the commonest of the first crop): a floating part's. A plain background is one colour in every
     * crop too, and is content. None when they did not move.
     */
    private static boolean[] steady(List<int[]> pixels, int size, boolean moved) {
        boolean[] steady = new boolean[size];
        if (!moved || pixels.size() < 2) return steady;
        int[] first = pixels.getFirst();
        int background = commonest(first);
        for (int p = 0; p < size; p++) {
            if (same(first[p], background)) continue;
            boolean same = true;
            for (int c = 1; c < pixels.size() && same; c++) same = same(first[p], pixels.get(c)[p]);
            steady[p] = same;
        }
        return steady;
    }

    /** The commonest colour of {@code pixels}, each channel taken to its nearest eight. */
    private static int commonest(int[] pixels) {
        int[] counts = new int[1 << 15];
        int best = 0;
        for (int rgb : pixels) {
            int key = (rgb >> 19 & 0x1F) << 10 | (rgb >> 11 & 0x1F) << 5 | (rgb >> 3 & 0x1F);
            if (++counts[key] > counts[best]) best = key;
        }
        return (best >> 10 & 0x1F) << 19 | (best >> 5 & 0x1F) << 11 | (best & 0x1F) << 3 | 0x040404;
    }

    private static int spread(int[] values) {
        int least = Integer.MAX_VALUE;
        int most = Integer.MIN_VALUE;
        for (int v : values) {
            least = Math.min(least, v);
            most = Math.max(most, v);
        }
        return most - least;
    }

    /** {@code places} moved so the least x and the least y are 0. */
    private static List<Point> fromOrigin(List<Point> places) {
        int x = places.stream().mapToInt(Point::x).min().orElse(0);
        int y = places.stream().mapToInt(Point::y).min().orElse(0);
        return places.stream().map(p -> new Point(p.x() - x, p.y() - y)).toList();
    }

    /**
     * Whether the second scroll's box is the first's with one edge moved: its sides where they were, and exactly one
     * of its top and bottom moved past the slack, as a title that collapses on the first scroll leaves it.
     */
    private static boolean collapsed(Rect first, Rect second) {
        boolean sides = Math.abs(first.x() - second.x()) <= BOX_SLACK
                && Math.abs(first.x() + first.width() - second.x() - second.width()) <= BOX_SLACK;
        boolean top = Math.abs(first.y() - second.y()) > BOX_SLACK;
        boolean bottom = Math.abs(first.y() + first.height() - second.y() - second.height()) > BOX_SLACK;
        return sides && top != bottom;
    }

    private static boolean same(int a, int b) {
        return Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) <= SAME
                && Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) <= SAME && Math.abs((a & 0xFF) - (b & 0xFF)) <= SAME;
    }
}
