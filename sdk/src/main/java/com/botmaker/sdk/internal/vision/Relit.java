// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.vision.Features.Tokens;
import com.botmaker.shared.opencv.OpenCvNative;
import org.opencv.core.Mat;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Pictures and area views found by DINOv2 where the game re-lit them (spec {@code 2026-12-08-relit-shade-design.md}):
 * a frame's patch vectors, taken once at {@link #FRAME_WIDTH}, serve every search on it.
 *
 * <p>A picture is found by sliding its own patch grid, at the frame's working scale, over the frame's (the mean
 * cosine of aligned patches), then confirming the few best places by the cosine of the picture's image vector with
 * the crop's there, both at {@link #OBJECT_SIZE}. A place clears {@link #OBJECT_SCORE}; of those within
 * {@link #TIE} of the best, the one nearest where the picture sits wins, so a look-alike far away is never pressed.
 *
 * <p>An area's view is picked by the mean cosine of aligned patches, the box against each view, the best of every
 * shift up to {@link #SHIFT} patches each way; the best view must lead the next by {@link #VIEW_LEAD}.
 *
 * <p><b>Calibration</b> (2026-12-09, the probe's 45 frames of Home over a whole day and night,
 * {@code RelitTest.everyNightFrameFindsTheFiveObjects} and {@code everyFramePicksView6}): the five objects scored at
 * least 0.779 against their own place and at most 0.447 against another object's, so {@link #OBJECT_SCORE} is 0.61,
 * 0.17 from each; view 6 led the next view by at least 0.130 and no wrong view led, so {@link #VIEW_LEAD} is 0.07.
 * Those scores were at 224 px; {@link #OBJECT_SIZE} went to 112 px the same day (a confirmation 62 ms instead of 96
 * around a place): at least 0.747 right and at most 0.457 wrong, still 0.14 from {@link #OBJECT_SCORE} each way.
 * The fp32 model on the GPU ({@link GpuRuntime}) gives at least 0.763 right and at most 0.468 wrong, so one
 * threshold serves both.
 * The slide alone missed the 38 px HUD icon (one patch, many like places) and the chest at dusk: the place where a
 * picture sits is always confirmed as well, one more run of the model.
 */
public final class Relit {

    /** The least confirmation cosine of a found picture. */
    static final double OBJECT_SCORE = 0.61;
    /** How far the right view must lead the next. */
    static final double VIEW_LEAD = 0.07;
    /** The size a picture and a candidate crop are compared at. */
    static final int OBJECT_SIZE = 112;
    /** The width of the frame's working copy; its height is scaled and rounded to a patch. */
    static final int FRAME_WIDTH = 518;
    /** The width an area's box and its views are compared at. */
    static final int VIEW_WIDTH = 308;
    /** Confirmed scores this close to the best are a tie, broken by nearness. */
    static final double TIE = 0.02;
    /** How many patches a view may sit off the box each way. */
    static final int SHIFT = 2;
    /** How many places of the slide are confirmed by the model. */
    static final int CANDIDATES = 3;
    /**
     * How many places of a window around a picture's place are confirmed, beside the place itself: one, since the
     * window holds few like places, and each confirmation is a run of the model.
     */
    static final int AROUND_CANDIDATES = 1;
    /** How many pictures' vectors are kept at most, the least recently used dropped first. */
    static final int MOST_KEPT = 256;

    private final Patches features;
    private final Function<ImageTemplate, Optional<BufferedImage>> pixels;
    /** The vectors of the {@link #MOST_KEPT} pictures last used. */
    private final Map<Key, Kept> kept = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Kept> eldest) {
            return size() > MOST_KEPT;
        }
    };

    /**
     * What a picture's vectors were taken from: its file as it was, so one cut again is read anew, and its frames,
     * since only the first is read. {@code picture} for one with no file on disk, else null.
     */
    private record Key(TemplateCache.Source source, int frames, ImageTemplate picture) {
        static Key of(ImageTemplate picture) {
            TemplateCache.Source source = TemplateCache.source(picture.filePath());
            return new Key(source, picture.frames(), source.onDisk() ? null : picture);
        }
    }

    /** A picture's vectors: its image vector at {@link #OBJECT_SIZE}, and its patch grid per working scale. */
    private record Kept(BufferedImage image, float[] whole, Map<Long, Tokens> grids) {
    }

    /** A place of the slide, in frame patches, with its sub-patch refinement. */
    private record Place(int column, int row, double score, double x, double y) {
    }

    /** Pictures read from their files. */
    public Relit(Patches features) {
        this(features, Relit::fileImage);
    }

    /** Pictures read by {@code pixels}: a picture held in memory, or a test's. */
    public Relit(Patches features, Function<ImageTemplate, Optional<BufferedImage>> pixels) {
        this.features = features;
        this.pixels = pixels;
    }

    /** {@code image}'s patch vectors at the working scale: one run of the model, shared by every search on it. */
    public Tokens frame(BufferedImage image) {
        return features.tokens(image, FRAME_WIDTH, scaledHeight(image, FRAME_WIDTH));
    }

    /** An area's box or view at the width views are compared at. */
    public Tokens view(BufferedImage image) {
        return features.tokens(image, VIEW_WIDTH, scaledHeight(image, VIEW_WIDTH));
    }

    /**
     * Where {@code picture} is on {@code image}, whose vectors are {@code frame}: the confirmed place nearest
     * {@code near} among those tied with the best (any when {@code near} is null), in {@code image}'s pixels; empty
     * when no place clears {@link #OBJECT_SCORE} or the picture cannot be read.
     */
    public Optional<Reach.Found> find(ImageTemplate picture, Tokens frame, BufferedImage image, Point near) {
        return search(picture, frame, new Rect(0, 0, image.getWidth(), image.getHeight()), image, near, CANDIDATES);
    }

    /**
     * {@link #find}, the model run only on {@code window} of {@code image}, at the frame's working scale: a picture
     * looked for around its place costs a small grid, where the whole frame's took 1.5 s on this PC (2026-12-09, 45
     * night frames, 4 threads, a loaded machine). Empty when the window is too small for the picture.
     */
    public Optional<Reach.Found> findAround(ImageTemplate picture, BufferedImage image, Rect window, Point near) {
        Rect area = clipped(window, image);
        double scale = (double) FRAME_WIDTH / image.getWidth();
        int columns = (int) Math.round(area.width() * scale / Features.PATCH);
        int rows = (int) Math.round(area.height() * scale / Features.PATCH);
        if (columns < 1 || rows < 1) return Optional.empty();
        Tokens tokens = features.tokens(image.getSubimage(area.x(), area.y(), area.width(), area.height()),
                columns * Features.PATCH, rows * Features.PATCH);
        return search(picture, tokens, area, image, near, AROUND_CANDIDATES);
    }

    /** Where {@code picture} is in {@code area} of {@code image}, whose vectors are {@code tokens}. */
    private Optional<Reach.Found> search(ImageTemplate picture, Tokens tokens, Rect area, BufferedImage image,
                                         Point near, int most) {
        Optional<Kept> vectors = kept(picture);
        if (vectors.isEmpty()) return Optional.empty();
        BufferedImage cut = vectors.get().image();
        // Cut from a frame of its own size, else of the bot's screen; at none known, as the frame is.
        Size cutFrom = picture.frame() != null ? picture.frame() : BotScreen.size().orElse(null);
        double toImage = cutFrom == null ? 1 : (double) image.getWidth() / cutFrom.width();
        int width = Math.max(1, (int) Math.round(cut.getWidth() * toImage));
        int height = Math.max(1, (int) Math.round(cut.getHeight() * toImage));
        double perPatchX = (double) area.width() / tokens.columns();
        double perPatchY = (double) area.height() / tokens.rows();
        int columns = Math.clamp(Math.round(width / perPatchX), 1, tokens.columns());
        int rows = Math.clamp(Math.round(height / perPatchY), 1, tokens.rows());
        Tokens grid = grid(vectors.get(), columns, rows);

        List<Rect> candidates = new ArrayList<>();
        for (Place place : slide(grid, tokens, most)) {
            int x = area.x() + (int) Math.round((place.x() + columns / 2.0) * perPatchX - width / 2.0);
            int y = area.y() + (int) Math.round((place.y() + rows / 2.0) * perPatchY - height / 2.0);
            candidates.add(new Rect(x, y, width, height));
        }
        // Where it sits is always asked too: a picture of a patch or two is one of many like places to the slide.
        if (near != null && candidates.stream().noneMatch(rect -> distance(rect, near) < Math.min(width, height) / 2.0)) {
            candidates.add(new Rect(near.x() - width / 2, near.y() - height / 2, width, height));
        }
        List<Reach.Found> confirmed = new ArrayList<>();
        for (Rect candidate : candidates) {
            Rect rect = clipped(candidate, image);
            // Mostly off the frame: what is left, stretched to the model's size, would be judged as another thing.
            if (rect.width() * 2 < width || rect.height() * 2 < height) continue;
            BufferedImage crop = image.getSubimage(rect.x(), rect.y(), rect.width(), rect.height());
            double score = Features.cosine(vectors.get().whole(),
                    features.tokens(crop, OBJECT_SIZE, OBJECT_SIZE).image());
            if (score >= OBJECT_SCORE) confirmed.add(new Reach.Found(rect, score));
        }
        double best = confirmed.stream().mapToDouble(Reach.Found::score).max().orElse(0);
        return confirmed.stream().filter(found -> found.score() >= best - TIE)
                .min(Comparator.comparingDouble(found -> near == null ? -found.score() : distance(found.place(), near)));
    }

    /**
     * The view of {@code views} that {@code box} shows: the best by mean aligned-patch cosine over shifts of up to
     * {@link #SHIFT} patches, when it leads the next by {@link #VIEW_LEAD}; empty otherwise. All at one grid size.
     */
    public static Optional<AreaSurvey.View> view(Tokens box, Map<AreaSurvey.View, Tokens> views) {
        AreaSurvey.View best = null;
        double first = Double.NEGATIVE_INFINITY;
        double second = Double.NEGATIVE_INFINITY;
        for (Map.Entry<AreaSurvey.View, Tokens> each : views.entrySet()) {
            double score = shifted(box, each.getValue());
            if (score > first) {
                second = first;
                first = score;
                best = each.getKey();
            } else if (score > second) {
                second = score;
            }
        }
        // A lone view leads nothing: whatever covers the area would read as it.
        return best != null && second > Double.NEGATIVE_INFINITY && first - second >= VIEW_LEAD
                ? Optional.of(best) : Optional.empty();
    }

    /** The best mean cosine of {@code a}'s patches with {@code b}'s over shifts up to {@link #SHIFT} each way. */
    static double shifted(Tokens a, Tokens b) {
        double best = Double.NEGATIVE_INFINITY;
        for (int dy = -SHIFT; dy <= SHIFT; dy++) {
            for (int dx = -SHIFT; dx <= SHIFT; dx++) {
                double sum = 0;
                int count = 0;
                for (int row = Math.max(0, -dy); row < a.rows() && row + dy < b.rows(); row++) {
                    for (int column = Math.max(0, -dx); column < a.columns() && column + dx < b.columns(); column++) {
                        sum += Features.cosine(a.patch(column, row), b.patch(column + dx, row + dy));
                        count++;
                    }
                }
                if (count > 0) best = Math.max(best, sum / count);
            }
        }
        return best;
    }

    /**
     * The {@code most} best places of {@code grid} on {@code frame}, none within a grid's size of a better one,
     * each refined to a fraction of a patch by a parabola through its neighbours' scores.
     */
    private static List<Place> slide(Tokens grid, Tokens frame, int most) {
        int across = frame.columns() - grid.columns() + 1;
        int down = frame.rows() - grid.rows() + 1;
        double[][] scores = new double[down][across];
        int cells = grid.columns() * grid.rows();
        for (int y = 0; y < down; y++) {
            for (int x = 0; x < across; x++) {
                double sum = 0;
                for (int row = 0; row < grid.rows(); row++) {
                    for (int column = 0; column < grid.columns(); column++) {
                        sum += Features.cosine(grid.patch(column, row), frame.patch(x + column, y + row));
                    }
                }
                scores[y][x] = sum / cells;
            }
        }
        List<Place> all = new ArrayList<>();
        for (int y = 0; y < down; y++) {
            for (int x = 0; x < across; x++) all.add(new Place(x, y, scores[y][x], x, y));
        }
        all.sort(Comparator.comparingDouble(Place::score).reversed());
        List<Place> picked = new ArrayList<>();
        for (Place place : all) {
            if (picked.size() == most) break;
            boolean apart = picked.stream().allMatch(other -> Math.abs(other.column() - place.column()) >= grid.columns()
                    || Math.abs(other.row() - place.row()) >= grid.rows());
            if (apart) picked.add(refined(place, scores));
        }
        return picked;
    }

    private static Place refined(Place place, double[][] scores) {
        int x = place.column();
        int y = place.row();
        double dx = x > 0 && x < scores[y].length - 1 ? vertex(scores[y][x - 1], scores[y][x], scores[y][x + 1]) : 0;
        double dy = y > 0 && y < scores.length - 1 ? vertex(scores[y - 1][x], scores[y][x], scores[y + 1][x]) : 0;
        return new Place(x, y, place.score(), x + dx, y + dy);
    }

    /** Where a parabola through three equally spaced values peaks, from the middle one, within half a step. */
    private static double vertex(double before, double at, double after) {
        double bend = before - 2 * at + after;
        return bend >= 0 ? 0 : Math.clamp(0.5 * (before - after) / bend, -0.5, 0.5);
    }

    /** How many pictures' vectors are kept. */
    synchronized int size() {
        return kept.size();
    }

    private synchronized Optional<Kept> kept(ImageTemplate picture) {
        Key key = Key.of(picture);
        Kept known = kept.get(key);
        if (known != null) return Optional.of(known);
        Optional<Kept> read = pixels.apply(picture).map(image -> new Kept(image,
                features.tokens(image, OBJECT_SIZE, OBJECT_SIZE).image(), new HashMap<>()));
        if (key.source().stamped()) read.ifPresent(each -> kept.put(key, each));
        return read;
    }

    private synchronized Tokens grid(Kept vectors, int columns, int rows) {
        return vectors.grids().computeIfAbsent((long) columns << 32 | rows, key -> features.tokens(vectors.image(),
                columns * Features.PATCH, rows * Features.PATCH));
    }

    /** A picture file's first frame, empty when it cannot be read: a moving picture is looked for by its first pose. */
    private static Optional<BufferedImage> fileImage(ImageTemplate picture) {
        Mat mat = null;
        try {
            OpenCvNative.ensureLoaded();
            mat = TemplateCache.load(picture.filePath());
            if (mat.empty()) return Optional.empty();
            BufferedImage whole = TemplateCache.image(mat);
            return Optional.of(whole.getSubimage(0, 0, whole.getWidth() / picture.frames(), whole.getHeight()));
        } catch (RuntimeException | LinkageError unreadable) {
            return Optional.empty();
        } finally {
            if (mat != null) mat.release();
        }
    }

    private static int scaledHeight(BufferedImage image, int width) {
        int height = (int) Math.round((double) image.getHeight() * width / image.getWidth() / Features.PATCH);
        return Math.max(1, height) * Features.PATCH;
    }

    /** {@code rect}'s part inside {@code image}; empty (zero wide or high) when none is. */
    private static Rect clipped(Rect rect, BufferedImage image) {
        int left = Math.max(rect.x(), 0);
        int top = Math.max(rect.y(), 0);
        int right = Math.min(rect.x() + rect.width(), image.getWidth());
        int bottom = Math.min(rect.y() + rect.height(), image.getHeight());
        return new Rect(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
    }

    private static double distance(Rect place, Point point) {
        double x = place.x() + place.width() / 2.0 - point.x();
        double y = place.y() + place.height() / 2.0 - point.y();
        return Math.hypot(x, y);
    }
}
