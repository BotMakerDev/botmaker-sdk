// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.vision;

import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.PopupGuard;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.observe.Bots;
import com.botmaker.sdk.internal.observe.MatchEvent;
import com.botmaker.sdk.internal.observe.Surface;
import com.botmaker.sdk.internal.vision.FastMisses;
import com.botmaker.sdk.internal.trace.Trace;
import com.botmaker.sdk.internal.vision.Coarse;
import com.botmaker.shared.opencv.OpencvManager;
import com.botmaker.shared.opencv.RawMatch;
import org.opencv.core.Mat;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Single-frame image lookup: does this template appear right now, and where?
 *
 * <p>Every matcher takes a {@link CaptureSource} — one of a {@link CaptureSource#window(String, String) window},
 * a {@link CaptureSource#monitor(int) monitor}, or the whole {@link CaptureSource#desktop() desktop} — so a
 * search can be pinned to a window or a single screen and still return absolute, clickable coordinates. A
 * search <em>region</em> is expressed as a {@link CaptureSource#region(com.botmaker.sdk.api.geometry.Rect) region of a
 * source}, not a separate parameter. The no-source overloads default to the whole desktop.
 *
 * <p>Besides {@code find}/{@code findAll}/{@code findAny} this class owns the lambda control-flow helpers
 * ({@link #whileFind}, {@link #untilFind}, {@link #ifFind}) — each is one capture that hands the matched
 * {@link MatchResult} to your action.
 *
 * <p><b>A picture that cannot be loaded is not a picture that is not there.</b> A search for that one picture throws,
 * naming its file. In a group, and in the looks that answer a score ({@link #bestMatch}, {@link #allMatches}), it is
 * one error line, once for each picture, and the other pictures are still searched for.
 *
 * <p><b>Two shapes per operation</b>: the plain form, which searches {@link Source#current()}, and the
 * {@code CaptureSource} form. How sure a match must be is {@link BotSettings}' {@code confidence}, and how far a
 * good template must out-score a bad one is its {@code compareMargin}; a bot that wants other values for a while
 * calls {@code BotSettings.use(…)}. The per-call {@code double} overloads that answered those questions a second
 * time, and the {@code ImageTemplate...} spellings of the group operations, were deleted on 2026-10-01.
 */
public class ImageFinder {

    // --- find (single template) ---

    /**
     * Finds the specified template on the current capture source.
     * <p>
     * The match result is stored in {@link Vision} and can be retrieved with
     * {@link Vision#lastMatch()}.
     *
     * @param template the image template to search for
     * @return true if the template was found, false otherwise
     */
    public static boolean find(ImageTemplate template) {
        return find(template, Source.current());
    }

    /**
     * Finds the specified template on a specific capture source. The returned match result contains absolute
     * screen coordinates, so a click can land directly on {@link Vision#lastMatch()}.
     *
     * @param template the image template to search for
     * @param source   the capture source (window, monitor, or desktop region) to search within
     * @return true if the template was found, false otherwise
     */
    public static boolean find(ImageTemplate template, CaptureSource source) {
        PopupGuard.check();
        MatchResult result = findInternal(template, source, confidence());
        Vision.setLastMatch(result);
        return result.isFound();
    }

    /**
     * The best place {@code template} sits on {@code source} at <em>any</em> score, as a result whose
     * {@link MatchResult#confidence()} is that score; a result that is not found only when nothing could be
     * matched at all (no capture, a picture larger than the frame).
     *
     * <p>For the overlay editor's live probe, which shows how close a picture is rather than only whether it
     * clears the bot's confidence. It stores nothing in {@link Vision}, sends no telemetry and writes no trace,
     * so asking it twice a second leaves no mark. A bot asks {@link #find}.
     */
    public static MatchResult bestMatch(ImageTemplate template, CaptureSource source) {
        if (!readable(template)) return MatchResult.notFound();
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) return MatchResult.notFound();
            background = OpencvManager.bufferedImageToMat(screenshot);
            RawMatch best = best(template, background);
            if (best == null) return MatchResult.notFound();
            Point origin = source.origin();
            return new MatchResult(new Point(best.x() + origin.x(), best.y() + origin.y()), best.width(),
                    best.height(), best.score(), template.id());
        } catch (RuntimeException e) {
            return MatchResult.notFound();
        } finally {
            if (background != null) background.release();
        }
    }

    /**
     * {@link #bestMatch} for many pictures on one capture: each one's best place at any score, in their order,
     * read from the same frame. For the assistant's look at which pictures a screen shows; like {@code bestMatch}
     * it stores nothing in {@link Vision}, sends no telemetry and writes no trace.
     */
    public static List<MatchResult> bestMatches(List<ImageTemplate> templates, CaptureSource source) {
        return bestMatches(templates, source, EVERYWHERE);
    }

    /**
     * {@link #bestMatches}, each picture that says where it was cut ({@link ImageTemplate#at}) looked for only
     * within {@code margin} pixels of that place, both counted in the frame it was cut from and scaled to this one
     * (a margin of 60 on a 1600-wide cut is 120 on a 3200-wide frame); one that does not is looked for everywhere.
     * For the assistant's list of what an action left on screen: a picture's own corner costs a fraction of the
     * whole frame, and a picture away from its place is not listed.
     */
    public static List<MatchResult> bestMatchesNear(List<ImageTemplate> templates, int margin, CaptureSource source) {
        return bestMatches(templates, source, Math.max(0, margin));
    }

    /**
     * Every place {@code template} shows on one capture at or above {@code confidence}, in no order: the copies of
     * one button that a screen map tells apart ({@code Input.nth}). Like {@code bestMatch} it stores nothing in
     * {@link Vision}, sends no telemetry and writes no trace.
     */
    public static List<MatchResult> allMatches(ImageTemplate template, CaptureSource source, double confidence) {
        if (!readable(template)) return List.of();
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) return List.of();
            background = OpencvManager.bufferedImageToMat(screenshot);
            Point origin = source.origin();
            return all(template, background, confidence).stream()
                    .map(r -> new MatchResult(new Point(r.x() + origin.x(), r.y() + origin.y()), r.width(),
                            r.height(), r.score(), template.id()))
                    .toList();
        } catch (RuntimeException e) {
            return List.of();
        } finally {
            if (background != null) background.release();
        }
    }

    /** A margin that means the whole frame, not a picture's place. */
    private static final int EVERYWHERE = -1;

    private static List<MatchResult> bestMatches(List<ImageTemplate> templates, CaptureSource source, int margin) {
        List<MatchResult> none = templates.stream().map(t -> MatchResult.notFound()).toList();
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) return none;
            background = OpencvManager.bufferedImageToMat(screenshot);
            List<RawMatch> bests = bestEach(templates, background, margin);
            Point origin = source.origin();
            List<MatchResult> results = new ArrayList<>();
            for (int i = 0; i < templates.size(); i++) {
                RawMatch best = bests.get(i);
                results.add(best == null ? MatchResult.notFound()
                        : new MatchResult(new Point(best.x() + origin.x(), best.y() + origin.y()), best.width(),
                        best.height(), best.score(), templates.get(i).id()));
            }
            return results;
        } catch (RuntimeException e) {
            return none;
        } finally {
            if (background != null) background.release();
        }
    }

    /**
     * Each template's best match on {@code background} at its own primary scale, as {@link OpencvManager#findBest}
     * gives it, in order: the frame prepared once and the templates matched side by side. The templates are loaded
     * here, one at a time, before any match runs: loading is not safe from several threads. One that cannot be read
     * is one error line and null, as one that matched nowhere, and the others are still matched. A {@code margin} of 0
     * or more looks for each only {@link #near} its place.
     */
    private static List<RawMatch> bestEach(List<ImageTemplate> templates, Mat background, int margin) {
        // One search per frame, side by side; each template's frames are folded back into its best below. A moving
        // picture's searches run on the shrunk frame (Coarse), each kind in one batch.
        List<OpencvManager.Search> fine = new ArrayList<>(templates.size());
        List<OpencvManager.Search> coarse = new ArrayList<>();
        List<Sight> sights = new ArrayList<>(templates.size());
        int[] firsts = new int[templates.size()];
        int[] ends = new int[templates.size()];
        try (Shot shot = new Shot(background)) {
            for (int t = 0; t < templates.size(); t++) {
                ImageTemplate template = templates.get(t);
                Sight sight = null;
                List<OpencvManager.Search> searches = fine;
                try {
                    sight = Sight.of(template, shot, template.coarse());
                    searches = sight.shrunk() ? coarse : fine;
                    firsts[t] = searches.size();
                    Rectangle area = sight.area(near(template, margin, background.width(), background.height()));
                    for (Mat frame : sight.frames()) {
                        searches.add(new OpencvManager.Search(frame, sight.authored(), area));
                    }
                } catch (RuntimeException unreadable) {
                    unreadable(template, unreadable);
                    firsts[t] = searches.size();
                    searches.add(null);
                }
                sights.add(sight);
                ends[t] = searches.size();
            }
            List<RawMatch> fineEach = fine.isEmpty() ? List.of() : OpencvManager.findBestEach(background, fine, false);
            List<RawMatch> coarseEach = coarse.isEmpty() ? List.of()
                    : OpencvManager.findBestEach(shot.small(), coarse, false);
            List<RawMatch> bests = new ArrayList<>(templates.size());
            for (int t = 0; t < templates.size(); t++) {
                Sight sight = sights.get(t);
                List<RawMatch> each = sight != null && sight.shrunk() ? coarseEach : fineEach;
                RawMatch best = null;
                for (int s = firsts[t]; s < ends[t]; s++) best = better(best, each.get(s));
                bests.add(sight == null ? best : sight.back(best));
            }
            return bests;
        }
    }

    /** A frame's pixels and, made the first time a coarse picture asks, its {@link Coarse shrunk} copy. */
    private static final class Shot implements AutoCloseable {

        private final Mat full;
        private Mat small;

        Shot(Mat full) {
            this.full = full;
        }

        Mat small() {
            if (small == null) small = Coarse.shrink(full);
            return small;
        }

        /** Releases the shrunk copy only: the frame's own pixels are the caller's. */
        @Override
        public void close() {
            if (small != null) small.release();
        }
    }

    /**
     * How a template's frames meet a {@link Shot}: as they are, or {@link #shrunk()}, both frames and shot shrunk
     * ({@link Coarse}), with what maps between the two: the shot's ratio for a place, the frame's own for a size, so a
     * match grown back has the picture's size exactly.
     */
    private record Sight(boolean shrunk, List<Mat> frames, Mat background, Dimension authored, double across,
                         double down, double wide, double high) {

        /** {@code template} on {@code shot}, {@code coarse} or as it is. */
        static Sight of(ImageTemplate template, Shot shot, boolean coarse) {
            if (!coarse) {
                return new Sight(false, template.frameMats(), shot.full, template.authoredSize(), 1, 1, 1, 1);
            }
            List<Mat> frames = template.coarseMats();
            Mat one = template.getMat();
            Mat small = shot.small();
            return new Sight(true, frames, small, Coarse.shrink(template.authoredSize()),
                    shot.full.cols() / (double) small.cols(), shot.full.rows() / (double) small.rows(),
                    one.cols() / (double) frames.getFirst().cols(), one.rows() / (double) frames.getFirst().rows());
        }

        /** An area of the shot, null for all of it, as this sight's background has it, grown to whole pixels. */
        Rectangle area(Rectangle full) {
            if (full == null || !shrunk) return full;
            int left = (int) Math.floor(full.x / across);
            int top = (int) Math.floor(full.y / down);
            int right = (int) Math.ceil((full.x + full.width) / across);
            int bottom = (int) Math.ceil((full.y + full.height) / down);
            return new Rectangle(left, top, right - left, bottom - top);
        }

        int x(int full) {
            return (int) Math.floor(full / across);
        }

        int y(int full) {
            return (int) Math.floor(full / down);
        }

        /** A match on this sight's background, in the shot's pixels; null stays null. */
        RawMatch back(RawMatch match) {
            if (match == null || !shrunk) return match;
            return new RawMatch((int) Math.round(match.x() * across), (int) Math.round(match.y() * down),
                    (int) Math.round(match.width() * wide), (int) Math.round(match.height() * high), match.score());
        }
    }

    /**
     * {@code match} over {@code template}'s frames on {@code background}, as {@link Sight} has them meet it, the best
     * of them in the background's pixels. {@code match} takes a frame, the background and the size the picture was
     * cut in.
     */
    private static RawMatch overFrames(ImageTemplate template, Mat background, FrameMatch match) {
        try (Shot shot = new Shot(background)) {
            Sight sight = Sight.of(template, shot, template.coarse());
            RawMatch best = null;
            for (Mat frame : sight.frames()) best = better(best, match.on(frame, sight.background(), sight.authored()));
            return sight.back(best);
        }
    }

    /** One frame matched on a background, as one of {@link OpencvManager}'s searches does it. */
    @FunctionalInterface
    private interface FrameMatch {
        RawMatch on(Mat frame, Mat background, Dimension authored);
    }

    /** The higher-scored of two matches, either null; the first on a tie, so an earlier frame wins. */
    private static RawMatch better(RawMatch best, RawMatch one) {
        return one != null && (best == null || one.score() > best.score()) ? one : best;
    }

    /**
     * {@code template}'s best place on {@code background} at any score, over all its frames, as
     * {@link OpencvManager#findBest} gives one; null when nothing could be matched. Every frame is matched: the
     * place a find answers is the best frame's, never the first that would do.
     */
    private static RawMatch best(ImageTemplate template, Mat background) {
        return overFrames(template, background, (frame, on, authored) -> OpencvManager.findBest(frame, on, false,
                authored));
    }

    /**
     * {@link OpencvManager#findBestMatch} over {@code template}'s frames, its fallback scales included: the
     * best-scored of the frames that clear {@code confidence}, or null when none does.
     */
    private static RawMatch bestOver(ImageTemplate template, Mat background, double confidence) {
        return overFrames(template, background, (frame, on, authored) -> OpencvManager.findBestMatch(frame, on,
                false, confidence, authored));
    }

    /**
     * Every place any frame of {@code template} shows at or above {@code confidence}, as
     * {@link OpencvManager#findMultipleMatches} gives them: one thing showing is one match, the frame that scores
     * best there, so a place two frames both match is not counted twice. A moving picture is matched shrunk on the
     * shrunk frame ({@link Coarse}).
     */
    private static List<RawMatch> all(ImageTemplate template, Mat background, double confidence) {
        if (!template.coarse()) {
            return OpencvManager.findMultipleMatches(template.getMat(), background, false, confidence,
                    template.authoredSize());
        }
        List<RawMatch> found = new ArrayList<>();
        try (Shot shot = new Shot(background)) {
            Sight sight = Sight.of(template, shot, true);
            for (Mat frame : sight.frames()) {
                OpencvManager.findMultipleMatches(frame, sight.background(), false, confidence, sight.authored())
                        .forEach(m -> found.add(sight.back(m)));
            }
        }
        found.sort(Comparator.comparingDouble(RawMatch::score).reversed());
        List<RawMatch> kept = new ArrayList<>();
        for (RawMatch one : found) {
            if (kept.stream().noneMatch(k -> overlapsMostly(k, one))) kept.add(one);
        }
        return kept;
    }

    /** Whether two matches share more than half of the smaller one's area. */
    private static boolean overlapsMostly(RawMatch a, RawMatch b) {
        int w = Math.min(a.x() + a.width(), b.x() + b.width()) - Math.max(a.x(), b.x());
        int h = Math.min(a.y() + a.height(), b.y() + b.height()) - Math.max(a.y(), b.y());
        if (w <= 0 || h <= 0) return false;
        long smaller = Math.min((long) a.width() * a.height(), (long) b.width() * b.height());
        return (long) w * h * 2 > smaller;
    }

    /**
     * Where {@code template} is looked for in a {@code width}×{@code height} frame: its place, scaled from the frame
     * it was cut from to this one, grown by {@code margin} on each side, scaled the same way: a share of the frame,
     * so a bigger window keeps the same slack; null for the whole frame (no place, or {@link #EVERYWHERE}). The
     * matcher clips it to the frame.
     */
    private static Rectangle near(ImageTemplate template, int margin, int width, int height) {
        Rect place = template.place();
        if (margin < 0 || place == null) return null;
        Dimension cut = template.authoredSize();
        double sx = cut == null ? 1 : width / (double) cut.width;
        double sy = cut == null ? 1 : height / (double) cut.height;
        int left = (int) Math.floor((place.x() - margin) * sx);
        int top = (int) Math.floor((place.y() - margin) * sy);
        int right = (int) Math.ceil((place.x() + place.width() + margin) * sx);
        int bottom = (int) Math.ceil((place.y() + place.height() + margin) * sy);
        return new Rectangle(left, top, right - left, bottom - top);
    }

    /** The pictures already told of as unreadable, by file and frames: a poll says it once, not at each look. */
    private static final Set<String> UNREADABLE = ConcurrentHashMap.newKeySet();

    /** Whether {@code template}'s picture loads; one of a group that does not is told once, and passed over. */
    static boolean readable(ImageTemplate template) {
        try {
            template.frameMats();
            return true;
        } catch (RuntimeException e) {
            unreadable(template, e);
            return false;
        }
    }

    private static void unreadable(ImageTemplate template, RuntimeException why) {
        if (UNREADABLE.add(template.filePath() + "#" + template.frames())) Debug.error(why.getMessage());
    }

    /** The confidence every match uses: {@link BotSettings}'. */
    static double confidence() {
        return BotSettings.current().confidence();
    }

    /**
     * Internal method for findAny that returns MatchResult.
     * Does not update Vision - caller is responsible for that.
     */
    static MatchResult findAnyInternal(CaptureSource source, double confidence, ImageTemplate... templates) {
        for (ImageTemplate template : templates) {
            if (!readable(template)) continue;
            MatchResult result = findInternal(template, source, confidence);
            if (result.isFound()) {
                return result;
            }
        }
        return MatchResult.notFound();
    }

    /**
     * Internal: one frame — the best match of <em>every</em> template in {@code group} that clears
     * {@code confidence}, all read from a <b>single</b> capture, together with the screenshot they were read
     * from. Does not update Vision — the caller is responsible for that.
     *
     * <p>This cannot delegate to {@link #findAnyInternal}: that one short-circuits on the first hit, which is
     * precisely the information loss {@link Matches} exists to undo. It captures once and re-matches the same
     * background {@link Mat} per template instead of calling {@link #findInternal} in a loop, so N templates
     * still cost one screenshot — the "one capture per check" property the lambda helpers promise — and so
     * every answer in the returned {@code Matches} describes the same instant.
     */
    static Vision.Frame findFrame(ImageTemplateGroup group, CaptureSource source, double confidence) {
        if (group.isEmpty()) {
            // nothing to look for — don't pay for a capture to prove it
            return new Vision.Frame(Matches.none(), source, null, group);
        }
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) {
                return new Vision.Frame(Matches.none(), source, null, group);
            }
            background = OpencvManager.bufferedImageToMat(screenshot);
            Point origin = source.origin();

            List<ImageTemplate> templates = group.templates();
            List<RawMatch> bests = bestEach(templates, background, EVERYWHERE);
            List<MatchResult> results = new ArrayList<>();
            for (int i = 0; i < templates.size(); i++) {
                ImageTemplate template = templates.get(i);
                RawMatch best = bests.get(i);
                if (best != null && best.score() >= confidence) {
                    Point location = new Point(best.x() + origin.x(), best.y() + origin.y());
                    MatchResult result = new MatchResult(
                            location, best.width(), best.height(), best.score(), template.id());
                    emitMatch(source, result);
                    traceHit(template, result);
                    results.add(result);
                } else {
                    emitMatch(source, MatchResult.miss(best != null ? best.score() : 0.0));
                    traceMiss(template, best != null ? best.score() : 0.0, confidence);
                }
            }
            return new Vision.Frame(Matches.of(results), source, screenshot, group);

        } catch (Exception e) {
            if (Debug.isEnabled()) {
                Debug.error("Error finding template group: " + e.getMessage(), e);
            }
            return new Vision.Frame(Matches.none(), source, null, group);
        } finally {
            if (background != null) {
                background.release();
            }
        }
    }

    /**
     * Internal: {@link #findFrame} with look-alikes — every {@code good} template whose best match clears
     * {@code confidence} and out-scores every {@code bad} one at that place by {@code margin}, all from one
     * capture. Does not update Vision — the caller is responsible for that.
     */
    static Vision.Frame compareFrame(ImageTemplateGroup good, ImageTemplateGroup bad, CaptureSource source,
                                     double confidence, double margin) {
        if (good.isEmpty()) {
            return new Vision.Frame(Matches.none(), source, null, good, bad);
        }
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) {
                return new Vision.Frame(Matches.none(), source, null, good, bad);
            }
            background = OpencvManager.bufferedImageToMat(screenshot);
            Point origin = source.origin();

            List<ImageTemplate> goods = good.templates();
            List<RawMatch> bests = bestEach(goods, background, EVERYWHERE);
            List<MatchResult> results = new ArrayList<>();
            for (int i = 0; i < goods.size(); i++) {
                ImageTemplate template = goods.get(i);
                RawMatch gm = bests.get(i);
                if (gm != null && gm.score() >= confidence
                        && beatsAllBads(gm, template, bad.templates(), background, margin)) {
                    MatchResult result = new MatchResult(new Point(gm.x() + origin.x(), gm.y() + origin.y()),
                            gm.width(), gm.height(), gm.score(), template.id());
                    emitMatch(source, result);
                    traceHit(template, result);
                    results.add(result);
                } else {
                    // Seen but out-scored by a look-alike is a miss here too: the frame's matches hold winners only.
                    emitMatch(source, MatchResult.miss(gm != null ? gm.score() : 0.0));
                    traceMiss(template, gm != null ? gm.score() : 0.0, confidence);
                }
            }
            return new Vision.Frame(Matches.of(results), source, screenshot, good, bad);

        } catch (Exception e) {
            if (Debug.isEnabled()) {
                Debug.error("Error comparing template group: " + e.getMessage(), e);
            }
            return new Vision.Frame(Matches.none(), source, null, good, bad);
        } finally {
            if (background != null) {
                background.release();
            }
        }
    }

    /**
     * Internal method that performs the actual find operation and returns the MatchResult.
     * Does not update Vision - caller is responsible for that. No frame, or one that cannot be read, is
     * {@link MatchResult#unread()}; a picture that cannot be loaded throws, naming its file.
     */
    static MatchResult findInternal(ImageTemplate template, CaptureSource source, double confidence) {
        // Note: a genuine native-load failure surfaces as an Error (e.g. UnsatisfiedLinkError),
        // which is intentionally NOT caught here so it cannot masquerade as "not found".
        template.frameMats();
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) {
                return MatchResult.unread();
            }
            background = OpencvManager.bufferedImageToMat(screenshot);

            // Get the raw best match (below-threshold included) so a miss can still report its real score.
            RawMatch best = best(template, background);

            if (best != null && best.score() >= confidence) {
                Point origin = source.origin();
                Point location = new Point(best.x() + origin.x(), best.y() + origin.y());
                MatchResult result = new MatchResult(
                        location, best.width(), best.height(), best.score(), template.id());
                emitMatch(source, result);
                traceHit(template, result);
                return result;
            }

            // Miss: emit telemetry carrying the best near-miss score (so the dashboard shows why it's
            // borderline), but return not-found result.
            MatchResult missResult = MatchResult.miss(best != null ? best.score() : 0.0);
            emitMatch(source, missResult);
            traceMiss(template, missResult.confidence(), confidence);
            return MatchResult.notFound();

        } catch (Exception e) {
            if (Debug.isEnabled()) {
                Debug.error("Error finding template: " + e.getMessage(), e);
            }
            return MatchResult.unread();
        } finally {
            if (background != null) {
                background.release();
            }
        }
    }

    // --- findAny: the first template in the group, in order, that clears the threshold ---

    /**
     * Finds the first template in the group (in order) that appears on the current capture source.
     * <p>
     * The match result is stored in {@link Vision} and can be retrieved with
     * {@link Vision#lastMatch()}.
     *
     * @param group the template group to search for, in priority order
     * @return true if any template in the group was found, false otherwise
     */
    public static boolean findAny(ImageTemplateGroup group) {
        return findAny(group, Source.current());
    }

    /**
     * Finds the first template in the group (in order) that appears on a specific capture source.
     *
     * @param group  the template group to search for, in priority order
     * @param source the capture source to search within
     * @return true if any template in the group was found, false otherwise
     */
    public static boolean findAny(ImageTemplateGroup group, CaptureSource source) {
        PopupGuard.check();
        MatchResult result = findAnyInternal(source, confidence(), group.toArray());
        Vision.setLastMatch(result);
        return result.isFound();
    }

    // --- Best match: evaluate fully and return the single highest-scoring match ---

    /**
     * Finds the highest-scoring match for any template in the group on the current capture source.
     * Unlike {@link #findAny(ImageTemplateGroup)}, this evaluates every template and returns the best match
     * regardless of order.
     * <p>
     * The match result is stored in {@link Vision} and can be retrieved with
     * {@link Vision#lastMatch()}.
     *
     * @param group the template group to search for
     * @return true if any template in the group was found, false otherwise
     */
    public static boolean findBest(ImageTemplateGroup group) {
        return findBest(group, Source.current());
    }

    /**
     * Finds the highest-scoring match for any template in the group on a specific capture source.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @return true if any template in the group was found, false otherwise
     */
    public static boolean findBest(ImageTemplateGroup group, CaptureSource source) {
        PopupGuard.check();
        MatchResult best = findFrame(group, source, confidence()).matches().best();
        Vision.setLastMatch(best);
        return best.isFound();
    }

    // --- Compare: a "good" template must out-score similar "bad" ones at the same location ---

    /** Padding (px) around a candidate location when re-scoring a competing template there. */
    private static final int COMPARE_PAD = 4;

    /**
     * Among the {@code good} templates, return the best-scoring match that still beats every {@code bad}
     * template at its location by {@link BotSettings}' compare margin.
     * <p>
     * The match result is stored in {@link Vision} and can be retrieved with
     * {@link Vision#lastMatch()}.
     *
     * @param good the group of good templates to search for
     * @param bad  the group of bad templates that must NOT out-score the good templates
     * @return true if a good template was found and beats all bad templates, false otherwise
     */
    public static boolean findCompare(ImageTemplateGroup good, ImageTemplateGroup bad) {
        return findCompare(good, bad, Source.current());
    }

    /**
     * {@link #findCompare(ImageTemplateGroup, ImageTemplateGroup)} searched within {@code source}.
     *
     * @param good   the group of good templates to search for
     * @param bad    the group of bad templates that must NOT out-score the good templates
     * @param source the capture source to search within
     * @return true if a good template was found and beats all bad templates, false otherwise
     */
    public static boolean findCompare(ImageTemplateGroup good, ImageTemplateGroup bad, CaptureSource source) {
        PopupGuard.check();
        MatchResult result = compare(good.templates(), bad.templates(), source, confidence(), margin());
        Vision.setLastMatch(result);
        return result.isFound();
    }

    /** The margin every compare uses: {@link BotSettings}'. */
    static double margin() {
        return BotSettings.current().compareMargin();
    }

    // --- findAnyCompare: the FIRST good template (in order) that beats every bad template ---

    /**
     * Return the first {@code good} template (in priority order) whose best match beats every
     * {@code bad} template at its location by the compare margin. Unlike {@link #findCompare} (which
     * returns the single highest-scoring good), this stops at the first good that wins — the compare
     * analogue of {@link #findAny}.
     * <p>
     * The match result is stored in {@link Vision}.
     *
     * @param good the group of good templates to search for, in priority order
     * @param bad  the group of bad templates that must NOT out-score the good template
     * @return true if a good template was found and beats all bad templates, false otherwise
     */
    public static boolean findAnyCompare(ImageTemplateGroup good, ImageTemplateGroup bad) {
        return findAnyCompare(good, bad, Source.current());
    }

    /**
     * {@link #findAnyCompare(ImageTemplateGroup, ImageTemplateGroup)} searched within {@code source}.
     *
     * @param good   the group of good templates to search for, in priority order
     * @param bad    the group of bad templates that must NOT out-score the good template
     * @param source the capture source to search within
     * @return true if a good template was found and beats all bad templates, false otherwise
     */
    public static boolean findAnyCompare(ImageTemplateGroup good, ImageTemplateGroup bad, CaptureSource source) {
        PopupGuard.check();
        MatchResult result = compareAny(good.templates(), bad.templates(), source, confidence(), margin());
        Vision.setLastMatch(result);
        return result.isFound();
    }

    // --- findAllCompare: EVERY good match (across every good template) that beats all bad templates ---

    /**
     * Find every location of every {@code good} template that beats all {@code bad} templates there by
     * the compare margin — the compare analogue of {@link #findAll}.
     * <p>
     * The list of matches is stored in {@link Vision} ({@link Vision#lastMatchList()}).
     *
     * @param good the group of good templates to search for
     * @param bad  the group of bad templates that must NOT out-score a good match
     * @return the number of winning good matches found
     */
    public static int findAllCompare(ImageTemplateGroup good, ImageTemplateGroup bad) {
        return findAllCompare(good, bad, Source.current());
    }

    /**
     * {@link #findAllCompare(ImageTemplateGroup, ImageTemplateGroup)} searched within {@code source}.
     *
     * @param good   the group of good templates to search for
     * @param bad    the group of bad templates that must NOT out-score a good match
     * @param source the capture source to search within
     * @return the number of winning good matches found
     */
    public static int findAllCompare(ImageTemplateGroup good, ImageTemplateGroup bad, CaptureSource source) {
        PopupGuard.check();
        List<MatchResult> results = compareAll(good.templates(), bad.templates(), source, confidence(), margin());
        Vision.setLastMatchList(results);
        return results.size();
    }

    /**
     * Single-capture compare: find each good template's best match, keep the highest-scoring good
     * whose location out-scores every bad template (re-scored on the same frame) by {@code margin}.
     * This is an internal method - callers are responsible for updating Vision.
     */
    static MatchResult compare(List<ImageTemplate> goods, List<ImageTemplate> bads,
                                       CaptureSource source, double confidence, double margin) {
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) {
                return MatchResult.notFound();
            }
            background = OpencvManager.bufferedImageToMat(screenshot);

            Point origin = source.origin();
            int offsetX = origin.x();
            int offsetY = origin.y();

            MatchResult best = MatchResult.notFound();
            for (ImageTemplate good : goods) {
                if (!readable(good)) continue;
                RawMatch gm = bestOver(good, background, confidence);
                if (gm == null) {
                    continue;
                }
                if (beatsAllBads(gm, good, bads, background, margin)
                        && (!best.isFound() || gm.score() > best.confidence())) {
                    best = new MatchResult(
                            new Point(gm.x() + offsetX, gm.y() + offsetY),
                            gm.width(), gm.height(), gm.score(), good.id());
                }
            }
            emitMatch(source, best);
            return best;
        } catch (Exception e) {
            if (Debug.isEnabled()) {
                Debug.error("Error in compare: " + e.getMessage(), e);
            }
            return MatchResult.notFound();
        } finally {
            if (background != null) {
                background.release();
            }
        }
    }

    /**
     * Single-capture compare, first-wins: return the first good template (in order) whose best match
     * out-scores every bad template (re-scored on the same frame) by {@code margin}. Internal — callers
     * update Vision.
     */
    static MatchResult compareAny(List<ImageTemplate> goods, List<ImageTemplate> bads,
                                          CaptureSource source, double confidence, double margin) {
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) {
                return MatchResult.notFound();
            }
            background = OpencvManager.bufferedImageToMat(screenshot);

            Point origin = source.origin();
            int offsetX = origin.x();
            int offsetY = origin.y();

            for (ImageTemplate good : goods) {
                if (!readable(good)) continue;
                RawMatch gm = bestOver(good, background, confidence);
                if (gm == null) {
                    continue;
                }
                if (beatsAllBads(gm, good, bads, background, margin)) {
                    MatchResult result = new MatchResult(
                            new Point(gm.x() + offsetX, gm.y() + offsetY),
                            gm.width(), gm.height(), gm.score(), good.id());
                    emitMatch(source, result);
                    return result;
                }
            }
            emitMatch(source, MatchResult.notFound());
            return MatchResult.notFound();
        } catch (Exception e) {
            if (Debug.isEnabled()) {
                Debug.error("Error in compareAny: " + e.getMessage(), e);
            }
            return MatchResult.notFound();
        } finally {
            if (background != null) {
                background.release();
            }
        }
    }

    /**
     * Single-capture compare, every-location: for every good template, keep each match location that
     * out-scores every bad template (re-scored on the same frame) by {@code margin}. Internal — callers
     * update Vision.
     */
    static List<MatchResult> compareAll(List<ImageTemplate> goods, List<ImageTemplate> bads,
                                                CaptureSource source, double confidence, double margin) {
        Mat background = null;
        try {
            BufferedImage screenshot = source.capture();
            if (screenshot == null) {
                return new ArrayList<>();
            }
            background = OpencvManager.bufferedImageToMat(screenshot);

            Point origin = source.origin();
            int offsetX = origin.x();
            int offsetY = origin.y();

            List<MatchResult> results = new ArrayList<>();
            for (ImageTemplate good : goods) {
                if (!readable(good)) continue;
                List<RawMatch> matches = all(good, background, confidence);
                for (RawMatch gm : matches) {
                    if (beatsAllBads(gm, good, bads, background, margin)) {
                        results.add(new MatchResult(
                                new Point(gm.x() + offsetX, gm.y() + offsetY),
                                gm.width(), gm.height(), gm.score(), good.id()));
                    }
                }
            }
            emitMatches(source, results);
            return results;
        } catch (Exception e) {
            if (Debug.isEnabled()) {
                Debug.error("Error in compareAll: " + e.getMessage(), e);
            }
            return new ArrayList<>();
        } finally {
            if (background != null) {
                background.release();
            }
        }
    }

    /**
     * Whether {@code good}'s match location out-scores every bad template (re-scored there) by {@code margin}. Each bad
     * one is scored at the scale {@code template}, the good picture, was: shrunk when it is {@link ImageTemplate#coarse()
     * coarse}, whatever the bad one is, so the two scores compare; the shot is shrunk once for all of them.
     */
    private static boolean beatsAllBads(RawMatch good, ImageTemplate template, List<ImageTemplate> bads,
                                        Mat background, double margin) {
        boolean coarse = template.coarse();
        try (Shot shot = new Shot(background)) {
            for (ImageTemplate bad : bads) {
                // Nothing to score against: the good one is not told from its look-alike, so it does not win.
                if (!readable(bad)) return false;
                if (scoreAround(Sight.of(bad, shot, coarse), good) >= good.score() - margin) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * The bad picture {@code sight} shows: its best score over its frames close around {@code good}'s place; shrunk,
     * its slack one shrunk pixel.
     */
    private static double scoreAround(Sight sight, RawMatch good) {
        double score = Double.NEGATIVE_INFINITY;
        int pad = sight.shrunk() ? 1 : COMPARE_PAD;
        for (Mat frame : sight.frames()) {
            score = Math.max(score, OpencvManager.scoreAround(frame, sight.background(), false, sight.x(good.x()),
                    sight.y(good.y()), pad));
        }
        return score;
    }

    // --- findAll (every location above the threshold) ---

    /**
     * Finds all occurrences of the template on the current capture source.
     * <p>
     * The list of match results is stored in {@link Vision} and can be retrieved with
     * {@link Vision#lastMatchList()}.
     *
     * @param template the image template to search for
     * @return the number of matches found
     */
    public static int findAll(ImageTemplate template) {
        return findAll(template, Source.current());
    }

    /**
     * Finds all occurrences of the template on a specific capture source.
     *
     * @param template the image template to search for
     * @param source   the capture source to search within
     * @return the number of matches found
     */
    public static int findAll(ImageTemplate template, CaptureSource source) {
        PopupGuard.check();
        List<MatchResult> results = findAllInternal(template, source, confidence());
        Vision.setLastMatchList(results);
        return results.size();
    }

    /**
     * Internal method that performs findAll and returns the list of results.
     * Does not update Vision - caller is responsible for that.
     */
    static List<MatchResult> findAllInternal(ImageTemplate template, CaptureSource source, double confidence) {
        template.frameMats();   // a picture that cannot be loaded throws, frame or none
        BufferedImage screenshot = source.capture();
        if (screenshot == null) {
            return new ArrayList<>();
        }
        return findAllIn(screenshot, template, source, confidence);
    }

    /**
     * Internal: every location of each template of {@code group} that loads, in its order, all read from one capture.
     * Does not update Vision - caller is responsible for that.
     */
    static List<MatchResult> findAllInternal(ImageTemplateGroup group, CaptureSource source, double confidence) {
        List<MatchResult> all = new ArrayList<>();
        List<ImageTemplate> readable = group.templates().stream().filter(ImageFinder::readable).toList();
        BufferedImage screenshot = readable.isEmpty() ? null : source.capture();
        if (screenshot == null) return all;
        for (ImageTemplate template : readable) all.addAll(findAllIn(screenshot, template, source, confidence));
        return all;
    }

    /**
     * Internal: every location of {@code template} in <em>already-captured</em> pixels, at or above
     * {@code confidence}, in absolute coordinates via {@code source}'s origin.
     *
     * <p>Split out of {@link #findAllInternal} so the frame-scoped
     * {@link ImageClicker#clickAllLast() clickAllLast} can ask "and where else is this?" of the screenshot the
     * enclosing group check already took, instead of taking another one. The two answers then describe the same
     * instant, which is the whole reason the frame retains its pixels.
     */
    static List<MatchResult> findAllIn(BufferedImage screenshot, ImageTemplate template, CaptureSource source,
                                       double confidence) {
        return findAllIn(screenshot, template, ImageTemplateGroup.of(), source, confidence);
    }

    /**
     * Internal: {@link #findAllIn(BufferedImage, ImageTemplate, CaptureSource, double)} keeping only the
     * locations that out-score every {@code bad} look-alike by the compare margin.
     */
    static List<MatchResult> findAllIn(BufferedImage screenshot, ImageTemplate template, ImageTemplateGroup bad,
                                       CaptureSource source, double confidence) {
        return lookAllIn(screenshot, template, bad, source, confidence).orElseGet(ArrayList::new);
    }

    /**
     * Internal: {@link #findAllIn(BufferedImage, ImageTemplate, ImageTemplateGroup, CaptureSource, double)}, empty
     * when the pixels could not be read; a picture that cannot be loaded throws, naming its file.
     */
    static Optional<List<MatchResult>> lookAllIn(BufferedImage screenshot, ImageTemplate template,
                                                 ImageTemplateGroup bad, CaptureSource source, double confidence) {
        template.frameMats();
        Mat background = null;
        try {
            background = OpencvManager.bufferedImageToMat(screenshot);
            Mat pixels = background;

            List<RawMatch> matches =
                    all(template, background, confidence);

            Point origin = source.origin();
            int offsetX = origin.x();
            int offsetY = origin.y();

            List<MatchResult> results = matches.stream()
                    .filter(r -> bad.isEmpty() || beatsAllBads(r, template, bad.templates(), pixels, margin()))
                    .map(r -> {
                        Point location = new Point(r.x() + offsetX, r.y() + offsetY);
                        return new MatchResult(location, r.width(), r.height(), r.score(), template.id());
                    })
                    .collect(Collectors.toList());

            emitMatches(source, results);
            return Optional.of(results);

        } catch (Exception e) {
            if (Debug.isEnabled()) {
                Debug.error("Error in findAll: " + e.getMessage(), e);
            }
            return Optional.empty();
        } finally {
            if (background != null) {
                background.release();
            }
        }
    }

    // --- findAll over an ImageTemplateGroup: every location of every template above the threshold ---

    /**
     * Finds all occurrences of every template in the group on the current capture source.
     * <p>
     * The list of match results is stored in {@link Vision} and can be retrieved with
     * {@link Vision#lastMatchList()}.
     *
     * @param group the template group to search for
     * @return the total number of matches found across all templates in the group
     */
    public static int findAll(ImageTemplateGroup group) {
        return findAll(group, Source.current());
    }

    /**
     * Finds all occurrences of every template in the group on a specific capture source.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @return the total number of matches found across all templates in the group
     */
    public static int findAll(ImageTemplateGroup group, CaptureSource source) {
        PopupGuard.check();
        List<MatchResult> all = findAllInternal(group, source, confidence());
        Vision.setLastMatchList(all);
        return all.size();
    }

    // --- Debug trace: what the bot is looking at, without the wall of misses ---
    //
    // A hit is rare and interesting, so it prints. A miss is neither: untilFind/waitFor poll many times a
    // second and every poll misses until the last one, so printing each would bury every other line in the
    // log. Misses are therefore counted per template and reported once when the run ends — the template is
    // finally found, or the run gets old enough that staying silent would read as a hang. The counter lives
    // here rather than at each call site because "how long has this template been missing" is a property of
    // the template, not of the particular find overload that happened to ask.

    private static final Trace.Runs MISSES = new Trace.Runs();

    /** Records a hit and prints it, closing (and reporting) any run of misses it just ended. */
    private static void traceHit(ImageTemplate template, MatchResult result) {
        if (!Debug.isEnabled()) return;
        reportMisses(template.id(), MISSES.flush(template.id()));
        // The centre rather than the top-left: it is the point a click would land on, so the number in the
        // log is the number to compare against where the pointer actually went.
        Point centre = result.center();
        Trace.log("find " + template.id() + " → (" + centre.x() + "," + centre.y() + ") "
                + String.format(Locale.ROOT, "%.2f", result.confidence()), result.rect());
    }

    /**
     * Records a miss scoring {@code score} against {@code confidence}: listed on a {@code FAST} reference
     * ({@link FastMisses}), printed when debugging only once its run has gone on long enough to be worth saying so.
     */
    private static void traceMiss(ImageTemplate template, double score, double confidence) {
        FastMisses.missed(template.id(), score, confidence);
        if (!Debug.isEnabled()) return;
        reportMisses(template.id(), MISSES.tick(template.id()));
    }

    private static void reportMisses(String templateId, Trace.Runs.Run run) {
        if (run != null) {
            Trace.log("" + templateId + " not found", run);
        }
    }

    // --- Observability: report each match attempt to registered BotObservers (see internal.observe.Bots) ---
    // Guarded by hasObservers() so a normal bot run (no observer) builds nothing and pays nothing.
    // The Surface is the source's whole-surface identity (window/screen); the region is its sub-rectangle
    // when the source was narrowed with CaptureSource.region(...), else null.

    private static void emitMatch(CaptureSource source, MatchResult result) {
        if (Bots.hasObservers()) {
            Bots.fireMatch(new MatchEvent(Surface.of(source.base()), source.subRegion(), result));
        }
    }

    private static void emitMatches(CaptureSource source, List<MatchResult> results) {
        if (!Bots.hasObservers()) return;
        Surface surface = Surface.of(source.base());
        if (results.isEmpty()) {
            Bots.fireMatch(new MatchEvent(surface, source.subRegion(), MatchResult.notFound()));
            return;
        }
        for (MatchResult result : results) {
            Bots.fireMatch(new MatchEvent(surface, source.subRegion(), result));
        }
    }

    // --- Lambda control-flow: act on the live match, one capture per check ---

    /**
     * Run {@code action} once with the match if {@code template} is currently visible.
     * The match result is stored in {@link Vision}.
     *
     * @param template the image template to search for
     * @param action   the action to run with the match result
     * @return true if the template was found and the action was run, false otherwise
     */
    public static boolean ifFind(ImageTemplate template, Consumer<MatchResult> action) {
        return ifFind(template, Source.current(), action);
    }

    /**
     * Run {@code action} once with the match if {@code template} is currently visible on a specific source.
     * The match result is stored in {@link Vision}.
     *
     * @param template the image template to search for
     * @param source   the capture source to search within
     * @param action   the action to run with the match result
     * @return true if the template was found and the action was run, false otherwise
     */
    public static boolean ifFind(ImageTemplate template, CaptureSource source, Consumer<MatchResult> action) {
        PopupGuard.check();
        MatchResult result = findInternal(template, source, BotSettings.current().confidence());
        Vision.setLastMatch(result);
        if (result.isFound()) {
            action.accept(result);
            return true;
        }
        return false;
    }

    /**
     * Keep running {@code action} (with the fresh match each time) as long as {@code template} stays visible.
     *
     * @param template the image template to search for
     * @param action   the action to run with each match result
     */
    public static void whileFind(ImageTemplate template, Consumer<MatchResult> action) {
        whileFind(template, Source.current(), action);
    }

    /**
     * Keep running {@code action} (with the fresh match each time) as long as {@code template} stays visible on a specific source.
     *
     * @param template the image template to search for
     * @param source   the capture source to search within
     * @param action   the action to run with each match result
     */
    public static void whileFind(ImageTemplate template, CaptureSource source, Consumer<MatchResult> action) {
        template.frameMats();   // one picture, though searched for as a group of one: it throws if it cannot load
        PopupGuard.check();
        Rounds rounds = Rounds.of(Rounds.Loop.WHILE_FIND, template, source, action);
        ImageTemplateGroup one = ImageTemplateGroup.of(template);
        Vision.Frame frame;
        try {
            while ((frame = findFrame(one, source, BotSettings.current().confidence())).matches().has(template)) {
                if (!rounds.next(frame.pixels())) break;
                MatchResult result = frame.matches().get(template);
                Vision.setLastMatch(result);
                action.accept(result);
                Rounds.awaitChange(frame, BotSettings.current().patience());
            }
        } finally {
            Vision.setLastMatch(MatchResult.notFound());
        }
    }

    /**
     * Keep running {@code action} (with a fresh frame's matches each time) as long as a {@code good} template
     * is visible where it beats every {@code bad} one by the compare margin — {@link #whileFindAny} for
     * pictures with look-alikes, such as a lit button and its greyed-out twin, which a match alone cannot tell
     * apart. The matches hold only the good templates that won.
     *
     * @param good   the templates to act on
     * @param bad    their look-alikes, never acted on
     * @param action the action to run with each frame's matches
     */
    public static void whileFindCompare(ImageTemplateGroup good, ImageTemplateGroup bad,
                                        Consumer<Matches> action) {
        whileFindCompare(good, bad, Source.current(), action);
    }

    /**
     * {@link #whileFindCompare(ImageTemplateGroup, ImageTemplateGroup, Consumer)} on a specific source.
     *
     * @param good   the templates to act on
     * @param bad    their look-alikes, never acted on
     * @param source the capture source to search within
     * @param action the action to run with each frame's matches
     */
    public static void whileFindCompare(ImageTemplateGroup good, ImageTemplateGroup bad, CaptureSource source,
                                        Consumer<Matches> action) {
        PopupGuard.check();
        Rounds rounds = Rounds.of(Rounds.Loop.WHILE_FIND_COMPARE, good, bad, source, action);
        Vision.Frame frame;
        try {
            while (!(frame = compareFrame(good, bad, source, confidence(), margin())).matches().isEmpty()) {
                if (!rounds.next(frame.pixels())) break;
                Vision.runInFrame(frame, action);
                Rounds.awaitChange(frame, BotSettings.current().patience());
            }
        } finally {
            Vision.setLastMatches(Matches.none());
        }
    }

    /**
     * Keep running {@code action} until {@code template} appears: after each action it looks every 100 ms for
     * {@link BotSettings#patience()}, then acts again; after {@link BotSettings#maxRounds()} actions the bot is
     * stuck.
     *
     * @param template the image template to search for
     * @param action   the action to run
     */
    public static void untilFind(ImageTemplate template, Runnable action) {
        untilFind(template, Source.current(), action);
    }

    /**
     * {@link #untilFind(ImageTemplate, Runnable)} giving each action {@code patience} to show instead of
     * {@link BotSettings#patience()}: a screen the game is slow to open.
     *
     * @param template the image template to search for
     * @param patience how long to look for it after each action
     * @param action   the action to run
     */
    public static void untilFind(ImageTemplate template, Duration patience, Runnable action) {
        untilFind(template, Source.current(), patience, action);
    }

    /**
     * Keep running {@code action} until {@code template} appears on a specific source.
     *
     * @param template the image template to search for
     * @param source   the capture source to search within
     * @param action   the action to run
     */
    public static void untilFind(ImageTemplate template, CaptureSource source, Runnable action) {
        untilFind(template, source, Duration.ofMillis(BotSettings.current().patience()), action);
    }

    /**
     * {@link #untilFind(ImageTemplate, Duration, Runnable)} on a specific source.
     *
     * @param template the image template to search for
     * @param source   the capture source to search within
     * @param patience how long to look for it after each action
     * @param action   the action to run
     */
    public static void untilFind(ImageTemplate template, CaptureSource source, Duration patience, Runnable action) {
        untilSeen(Rounds.of(Rounds.Loop.UNTIL_FIND, template, source, patience, action), source,
                () -> find(template, source), patience, action);
    }

    /**
     * The until-loops' rounds: {@code seen} first, then act, look for {@code patience}, and act again until it is,
     * or the loop has run out of rounds. Each round looks at one frame of {@code source} before it acts, which is
     * how the loop tells a frozen game.
     */
    private static void untilSeen(Rounds rounds, CaptureSource source, BooleanSupplier seen, Duration patience,
                                  Runnable action) {
        if (seen.getAsBoolean()) return;
        while (rounds.next(source.capture())) {
            action.run();
            if (Rounds.await(seen, patience.toMillis()) || seen.getAsBoolean()) return;
        }
    }

    // --- Lambda control-flow over a group: "Any" (at least one visible) / "All" (every one visible) ---
    //
    // Both hand your action a Matches — every template of the group that cleared the threshold in that one
    // frame, so the body can branch on the *combination* that is present. That is the question a bot actually
    // asks ("a mail popup AND its claim-all button?"), and neither of the shapes these used to have could
    // answer it: the "Any" variants passed a single MatchResult (the first hit — a second template visible in
    // the same frame was simply invisible to you), and the "All" variants passed a bare Runnable on the
    // grounds that "every template is present" has no single meaningful MatchResult. Matches is the type that
    // answers that, so both old shapes are gone.

    /**
     * Run {@code action} once with the frame's matches if any template in the group is currently visible.
     * The matches are stored in {@link Vision}.
     *
     * @param group  the template group to search for
     * @param action the action to run with the frame's matches
     * @return true if any template was found and the action was run, false otherwise
     */
    public static boolean ifFindAny(ImageTemplateGroup group, Consumer<Matches> action) {
        return ifFindAny(group, Source.current(), action);
    }

    /**
     * Run {@code action} once with the frame's matches if any template in the group is currently visible on a
     * specific source. The matches are stored in {@link Vision}.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @param action the action to run with the frame's matches
     * @return true if any template was found and the action was run, false otherwise
     */
    public static boolean ifFindAny(ImageTemplateGroup group, CaptureSource source, Consumer<Matches> action) {
        PopupGuard.check();
        Vision.Frame frame = findFrame(group, source, BotSettings.current().confidence());
        Vision.setLastMatches(frame.matches());
        if (!frame.matches().isEmpty()) {
            Vision.runInFrame(frame, action);
            return true;
        }
        return false;
    }

    /**
     * Run {@code action} once with the frame's matches if all templates in the group are currently visible.
     *
     * @param group  the template group to search for
     * @param action the action to run with the frame's matches
     * @return true if all templates were found and the action was run, false otherwise
     */
    public static boolean ifFindAll(ImageTemplateGroup group, Consumer<Matches> action) {
        return ifFindAll(group, Source.current(), action);
    }

    /**
     * Run {@code action} once with the frame's matches if all templates in the group are currently visible on a
     * specific source.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @param action the action to run with the frame's matches
     * @return true if all templates were found and the action was run, false otherwise
     */
    public static boolean ifFindAll(ImageTemplateGroup group, CaptureSource source, Consumer<Matches> action) {
        if (group.isEmpty()) return false;   // "all of nothing" is vacuously true; an empty group matches nothing
        PopupGuard.check();
        Vision.Frame frame = findFrame(group, source, BotSettings.current().confidence());
        Vision.setLastMatches(frame.matches());
        if (frame.matches().hasAll(group.toArray())) {
            Vision.runInFrame(frame, action);
            return true;
        }
        return false;
    }

    /**
     * Keep running {@code action} (with a fresh frame's matches each time) as long as any template in the group
     * stays visible.
     *
     * @param group  the template group to search for
     * @param action the action to run with each frame's matches
     */
    public static void whileFindAny(ImageTemplateGroup group, Consumer<Matches> action) {
        whileFindAny(group, Source.current(), action);
    }

    /**
     * Keep running {@code action} (with a fresh frame's matches each time) as long as any template in the group
     * stays visible on a specific source.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @param action the action to run with each frame's matches
     */
    public static void whileFindAny(ImageTemplateGroup group, CaptureSource source, Consumer<Matches> action) {
        PopupGuard.check();
        Rounds rounds = Rounds.of(Rounds.Loop.WHILE_FIND_ANY, group, source, action);
        Vision.Frame frame;
        try {
            while (!(frame = findFrame(group, source, BotSettings.current().confidence())).matches().isEmpty()) {
                if (!rounds.next(frame.pixels())) break;
                Vision.runInFrame(frame, action);
                Rounds.awaitChange(frame, BotSettings.current().patience());
            }
        } finally {
            Vision.setLastMatches(Matches.none());
        }
    }

    /**
     * Keep running {@code action} (with a fresh frame's matches each time) as long as all templates in the
     * group stay visible.
     *
     * @param group  the template group to search for
     * @param action the action to run with each frame's matches
     */
    public static void whileFindAll(ImageTemplateGroup group, Consumer<Matches> action) {
        whileFindAll(group, Source.current(), action);
    }

    /**
     * Keep running {@code action} (with a fresh frame's matches each time) as long as all templates in the
     * group stay visible on a specific source.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @param action the action to run with each frame's matches
     */
    public static void whileFindAll(ImageTemplateGroup group, CaptureSource source, Consumer<Matches> action) {
        if (group.isEmpty()) return;   // vacuous hasAll would spin this loop forever on an empty group
        PopupGuard.check();
        Rounds rounds = Rounds.of(Rounds.Loop.WHILE_FIND_ALL, group, source, action);
        Vision.Frame frame;
        try {
            while ((frame = findFrame(group, source, BotSettings.current().confidence())).matches()
                    .hasAll(group.toArray())) {
                if (!rounds.next(frame.pixels())) break;
                Vision.runInFrame(frame, action);
                Rounds.awaitChange(frame, BotSettings.current().patience());
            }
        } finally {
            Vision.setLastMatches(Matches.none());
        }
    }

    /**
     * Keep running {@code action} until any template in the group appears.
     *
     * @param group  the template group to search for
     * @param action the action to run
     */
    public static void untilFindAny(ImageTemplateGroup group, Runnable action) {
        untilFindAny(group, Source.current(), action);
    }

    /**
     * Keep running {@code action} until any template in the group appears on a specific source.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @param action the action to run
     */
    public static void untilFindAny(ImageTemplateGroup group, CaptureSource source, Runnable action) {
        if (group.isEmpty()) return;   // nothing can ever appear, so this would run action forever
        untilSeen(Rounds.of(Rounds.Loop.UNTIL_FIND_ANY, group, source, action), source, () -> findAny(group, source),
                Duration.ofMillis(BotSettings.current().patience()), action);
    }

    /**
     * Keep running {@code action} until all templates in the group appear.
     *
     * @param group  the template group to search for
     * @param action the action to run
     */
    public static void untilFindAll(ImageTemplateGroup group, Runnable action) {
        untilFindAll(group, Source.current(), action);
    }

    /**
     * Keep running {@code action} until all templates in the group appear on a specific source.
     *
     * @param group  the template group to search for
     * @param source the capture source to search within
     * @param action the action to run
     */
    public static void untilFindAll(ImageTemplateGroup group, CaptureSource source, Runnable action) {
        if (group.isEmpty()) return;   // allMatch over nothing is vacuously true; keep it "matches nothing"
        untilSeen(Rounds.of(Rounds.Loop.UNTIL_FIND_ALL, group, source, action), source,
                () -> group.templates().stream().allMatch(t -> readable(t) && find(t, source)),
                Duration.ofMillis(BotSettings.current().patience()), action);
    }
}
