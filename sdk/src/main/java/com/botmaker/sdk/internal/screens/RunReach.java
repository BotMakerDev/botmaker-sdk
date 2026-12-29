// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.bot.Bot;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.input.Keyboard;
import com.botmaker.sdk.api.input.Mouse;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.capture.OwnInput;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.internal.emulator.ReadableSource;
import com.botmaker.sdk.internal.launch.LaunchTarget;
import com.botmaker.sdk.internal.launch.Target;
import com.botmaker.sdk.internal.observe.HeldBoxes;
import com.botmaker.sdk.internal.observe.IpcObserver;
import com.botmaker.sdk.internal.observe.Surface;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.sdk.internal.trace.Trace;
import com.botmaker.sdk.internal.vision.BotScreen;
import com.botmaker.sdk.internal.vision.FeatureModel;
import com.botmaker.sdk.internal.vision.Features.Tokens;
import com.botmaker.sdk.internal.vision.Images;
import com.botmaker.sdk.internal.vision.Patches;
import com.botmaker.sdk.internal.vision.Relit;
import com.botmaker.sdk.internal.web.WebSource;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * A run's reach: the capture source the run reads ({@link Source#current()}), matched at the bot's confidence and
 * clicked as {@code ImageClicker} clicks, at a spread point when the bot's settings say so.
 */
public final class RunReach implements Reach {

    /** How long a key is held, as the assistant's hands hold one: a game polling its keys misses a tap with none. */
    private static final Duration KEY_HOLD = Duration.ofMillis(40);

    /** Between a double tap's two taps on an emulator: well inside a phone's double-tap time. */
    private static final long DOUBLE_TAP_MS = 80;
    /** How long the live view's line for one notch of scroll is: a mark of the way, not a measure of it. */
    private static final int SCROLL_MARK_PX = 120;

    /** The tree read for the last frame an element was looked for on. */
    private final FrameTree trees = new FrameTree();

    /** The picture model, when it is kept and loads: asked first, and only, for a relit screen's pictures. */
    private final Supplier<Optional<Patches>> model;

    /** A run's reach, the picture model the one kept in the user's cache ({@link FeatureModel}). */
    public RunReach() {
        this(() -> FeatureModel.features().map(Patches.class::cast));
    }

    /** A reach whose picture model is {@code model}: a test's. */
    RunReach(Supplier<Optional<Patches>> model) {
        this.model = model;
    }

    @Override
    public Optional<BufferedImage> look() {
        // A restart Android's dialogs owe is taken at the next look, a walk's too: one whose taps hang reaches no
        // checkpoint of the plan (Sword x Staff, 2026-12-11: a minute of "isn't responding" in a walk, no restart).
        Watchdog.owedRestart();
        Optional<BufferedImage> frame = Optional.ofNullable(Source.current().capture());
        frame.ifPresent(RunReach::looked);
        return frame;
    }

    /** The boxes the run told, whichever reach told them: a walk makes one of its own. */
    private static final HeldBoxes HELD = new HeldBoxes();
    /** The last frame looked at, which what is told next was found on. */
    private static volatile BufferedImage lastLook;

    /** Tells the run's watchers which boxes {@code frame} no longer shows, before anything is looked for on it. */
    private static void looked(BufferedImage frame) {
        if (!IpcObserver.isHeard()) return;
        lastLook = frame;
        List<Rect> gone = HELD.goneOn(frame);
        if (gone.isEmpty()) return;
        CaptureSource source = Source.current();
        for (Rect box : gone) IpcObserver.gone(Surface.of(source.base()), from(source.origin(), box));
    }

    /** Keeps {@code box}, in the frame's pixels, until the game no longer shows what it boxes. */
    private static void held(Rect box) {
        BufferedImage frame = lastLook;
        if (frame != null && IpcObserver.isHeard()) HELD.hold(frame, box);
    }

    /** {@code box} of a frame in its source's pixels, whose frame starts at {@code origin}. */
    private static Rect from(Point origin, Rect box) {
        return new Rect(box.x() + origin.x(), box.y() + origin.y(), box.width(), box.height());
    }

    @Override
    public boolean readsTrees() {
        return Source.current().base() instanceof ReadableSource;
    }

    /** The source's tree, read once per frame; read after the frame was taken, at the next element looked for. */
    @Override
    public Optional<ElementMatch.Matcher> treeOn(BufferedImage frame) {
        if (!(Source.current().base() instanceof ReadableSource source)) return Optional.empty();
        return trees.on(frame, source::tree);
    }

    @Override
    public Optional<String> path() {
        return WebSource.of(Source.current()).flatMap(WebSource::path);
    }

    @Override
    public boolean openPath(String path) {
        Optional<WebSource> web = WebSource.of(Source.current());
        web.ifPresent(source -> source.openPath(path));
        return web.isPresent();
    }

    @Override
    public boolean isWeb() {
        return WebSource.of(Source.current()).isPresent();
    }

    /** The run ends, {@code why} its error: retrying cannot change what the bot says. */
    @Override
    public void stop(String why) {
        Bot.stop(why);
    }

    @Override
    public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
        return findEach(List.of(picture), frame).getFirst();
    }

    /**
     * One frame read into the matcher once for all of {@code pictures}: a walk looks for every marker at each poll. A
     * relit screen's picture is the model's first ({@link #modelFirst}).
     */
    @Override
    public List<Optional<Rect>> findEach(List<ImageTemplate> pictures, BufferedImage frame) {
        double needs = BotSettings.current().confidence();
        List<Optional<Found>> found = new ArrayList<>(ImageFinder.bestMatches(pictures, new StillSource(frame)).stream()
                .map(best -> scored(best, needs)).toList());
        modelFirst(pictures, frame, found, false);
        told(found);
        return found.stream().map(at -> at.map(Found::place)).toList();
    }

    /**
     * Tells the run's watchers where each picture was found, as {@code ImageFinder}'s finds are told: in the source's
     * pixels, offset by its origin. The walk matches on a frame it holds, which no probe tells anyone about.
     */
    private static void told(List<Optional<Found>> found) {
        CaptureSource source = Source.current();
        Surface surface = source == null ? Surface.ofScreen() : Surface.of(source.base());
        Point origin = source == null ? new Point(0, 0) : source.origin();
        for (Optional<Found> at : found) {
            at.ifPresent(f -> {
                held(f.place());
                IpcObserver.found(surface, from(origin, f.place()), f.score());
            });
        }
    }

    @Override
    public void told(Rect place) {
        told(List.of(Optional.of(new Found(place, 1.0))));
    }

    @Override
    public void toldPressed(Point at) {
        CaptureSource source = Source.current();
        IpcObserver.pressed(Surface.ofScreen(), source == null ? at : onScreen(source, at));
    }

    @Override
    public void toldRead(Rect place) {
        CaptureSource source = Source.current();
        Surface surface = source == null ? Surface.ofScreen() : Surface.of(source.base());
        Point origin = source == null ? new Point(0, 0) : source.origin();
        held(place);
        IpcObserver.read(surface, from(origin, place));
    }

    private static Optional<Found> scored(MatchResult best, double needs) {
        return best.isFound() && best.confidence() >= needs
                ? Optional.of(new Found(best.rect(), best.confidence())) : Optional.empty();
    }

    // ---- The picture model, for the screens a relit shade names (spec 2026-12-08-relit-shade-design.md) ----

    /** The last frame the model ran on, its vectors, and the model they came from: one run per frame, every search. */
    private static final Object MODEL_LOCK = new Object();
    private static Patches madeFor;
    private static Relit relit;
    private static BufferedImage tokensOf;
    private static Tokens tokens;

    /** Each view's vectors, by its pixels' sample: a run reads an area's views anew each walk. */
    private static final Map<Long, Tokens> VIEW_TOKENS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Tokens> eldest) {
            return size() > 64;
        }
    };

    /** The relit finder on the model, made again only when the model is another. */
    private Optional<Relit> relit() {
        Optional<Patches> patches = model.get();
        if (patches.isEmpty()) return Optional.empty();
        synchronized (MODEL_LOCK) {
            if (madeFor != patches.get()) {
                madeFor = patches.get();
                relit = new Relit(madeFor);
                tokensOf = null;
                tokens = null;
                VIEW_TOKENS.clear();
            }
            return Optional.of(relit);
        }
    }

    /** {@code frame}'s vectors: the model run once per frame, however many pictures are looked for on it. */
    private static Tokens tokensOf(Relit finder, BufferedImage frame) {
        synchronized (MODEL_LOCK) {
            if (tokensOf != frame) {
                tokens = finder.frame(frame);
                tokensOf = frame;
            }
            return tokens;
        }
    }

    /**
     * Each picture of {@code pictures} a relit screen shows (Home, re-lit by the game's night) found by the model, its
     * place in {@code found} the model's; colour's kept only where the model misses (2026-12-09, the user's call: a
     * relit screen is read by the model first, day or night, so a run sees it as the mapping tools did). Every other
     * picture stays colour's. Looked for near its place when {@code near}, as colour was.
     */
    private void modelFirst(List<ImageTemplate> pictures, BufferedImage frame, List<Optional<Found>> found,
                            boolean near) {
        List<Integer> relit = new ArrayList<>();
        for (int i = 0; i < pictures.size(); i++) if (ShadeFit.relit(pictures.get(i))) relit.add(i);
        if (relit.isEmpty()) return;
        List<Optional<Found>> seen = relitEach(relit.stream().map(pictures::get).toList(), frame);
        for (int k = 0; k < relit.size(); k++) {
            Optional<Found> at = seen.get(k);
            ImageTemplate picture = pictures.get(relit.get(k));
            if (at.isEmpty() || (near && !nearPlace(picture, at.get().place(), frame))) continue;
            // Colour's match inside the model's place agrees with it, and is kept: its place is the exact one, and its
            // score the one a button's looks are weighed by (the model cannot tell a button's states apart).
            Optional<Found> byColour = found.get(relit.get(k));
            if (byColour.isEmpty() || !inside(byColour.get().place().center(), at.get().place())) {
                found.set(relit.get(k), at);
            }
        }
    }

    /** Whether {@code at}'s middle lies within {@link #MARKER_MARGIN} of {@code picture}'s place; true for none. */
    private static boolean nearPlace(ImageTemplate picture, Rect at, BufferedImage frame) {
        Rect place = picture.place();
        if (place == null) return true;
        Rect around = new Rect(place.x() - MARKER_MARGIN, place.y() - MARKER_MARGIN,
                place.width() + 2 * MARKER_MARGIN, place.height() + 2 * MARKER_MARGIN);
        return inside(at.center(), scaled(picture, around, frame));
    }

    /**
     * Each of {@code pictures} a relit screen shows, found by the model near where it sits; the others, and every one
     * when no relit shade is learned or the model is not kept, not looked for. Each search is one trace line.
     */
    @Override
    public List<Optional<Found>> relitEach(List<ImageTemplate> pictures, BufferedImage frame) {
        try {
            return relitEachOrFail(pictures, frame);
        } catch (RuntimeException | LinkageError failed) {
            modelFailed(failed);
            return pictures.stream().map(p -> Optional.<Found>empty()).toList();
        }
    }

    /** Whether a failure of the model was said: once a run, never again. */
    private static volatile boolean failureSaid;

    /** A failure of the model is the bot's no more than a miss is: said once, and the look goes on by colour. */
    private static void modelFailed(Throwable failed) {
        if (failureSaid) return;
        failureSaid = true;
        Say.warn("relit screens on colour only: the picture model failed: " + failed);
    }

    private List<Optional<Found>> relitEachOrFail(List<ImageTemplate> pictures, BufferedImage frame) {
        List<Optional<Found>> found = new ArrayList<>(pictures.stream().map(p -> Optional.<Found>empty()).toList());
        if (frame == null || pictures.stream().noneMatch(ShadeFit::relit)) return found;
        Optional<Relit> finder = relit();
        if (finder.isEmpty()) return found;
        for (int i = 0; i < pictures.size(); i++) {
            ImageTemplate picture = pictures.get(i);
            if (!ShadeFit.relit(picture)) continue;
            long start = System.nanoTime();
            // Around its place when it has one: the whole frame's pass is only for a picture with none.
            Optional<Found> at = picture.place() != null
                    ? finder.get().findAround(picture, frame, around(picture, frame), near(picture, frame))
                    : finder.get().find(picture, tokensOf(finder.get(), frame), frame, null);
            long ms = (System.nanoTime() - start) / 1_000_000;
            Trace.log("relit " + picture.id() + " " + at.map(f -> String.format("%.2f", f.score())).orElse("none")
                    + " " + ms + " ms", at.map(Found::place).orElse(null));
            found.set(i, at);
        }
        return found;
    }

    /**
     * {@code picture} found by the model anywhere on {@code frame}, kept only where its middle lies in {@code area}
     * (scaled to the frame as the picture is); empty for a picture no relit screen shows.
     */
    public Optional<Found> relitWithin(ImageTemplate picture, Rect area, BufferedImage frame) {
        if (frame == null || !ShadeFit.relit(picture)) return Optional.empty();
        Rect onFrame = scaled(picture, area, frame);
        try {
            Optional<Relit> finder = relit();
            if (finder.isEmpty()) return Optional.empty();
            long start = System.nanoTime();
            Optional<Found> at = finder.get().findAround(picture, frame, onFrame, near(picture, frame))
                    .filter(found -> inside(found.place().center(), onFrame));
            Trace.log("relit " + picture.id() + " " + at.map(f -> String.format("%.2f", f.score())).orElse("none")
                    + " " + (System.nanoTime() - start) / 1_000_000 + " ms", at.map(Found::place).orElse(null));
            return at;
        } catch (RuntimeException | LinkageError failed) {
            modelFailed(failed);
            return Optional.empty();
        }
    }

    /** Where {@code picture} sits on {@code frame}: the middle of its cut place, scaled as places are; null for none. */
    private static Point near(ImageTemplate picture, BufferedImage frame) {
        return picture.place() == null ? null : scaled(picture, picture.place(), frame).center();
    }

    /**
     * Where the model looks for {@code picture} on {@code frame}: its place grown by {@link #MARKER_MARGIN}, or by its own
     * size when larger, each way, scaled as places are. The slide needs room around the picture to tell it apart.
     */
    private static Rect around(ImageTemplate picture, BufferedImage frame) {
        Rect place = picture.place();
        int margin = Math.max(MARKER_MARGIN, Math.max(place.width(), place.height()));
        return scaled(picture, new Rect(place.x() - margin, place.y() - margin,
                place.width() + 2 * margin, place.height() + 2 * margin), frame);
    }

    /**
     * {@code rect}, in the pixels of the frame {@code picture} was cut from (its own size, else the bot's screen), in
     * {@code frame}'s: as the matcher scales a picture's place.
     */
    private static Rect scaled(ImageTemplate picture, Rect rect, BufferedImage frame) {
        Size cutFrom = picture.frame() != null ? picture.frame() : BotScreen.size().orElse(null);
        if (cutFrom == null) return rect;
        double sx = (double) frame.getWidth() / cutFrom.width();
        double sy = (double) frame.getHeight() / cutFrom.height();
        return new Rect((int) Math.round(rect.x() * sx), (int) Math.round(rect.y() * sy),
                (int) Math.round(rect.width() * sx), (int) Math.round(rect.height() * sy));
    }

    /**
     * The view the area's {@code box} shows by the model, when {@code of} is a relit screen's picture: the box's vectors
     * against each view's, at one size.
     */
    @Override
    public Optional<AreaSurvey.View> relitView(ImageTemplate of, BufferedImage frame, Rect box,
                                               Map<AreaSurvey.View, BufferedImage> views) {
        try {
            return relitViewOrFail(of, frame, box, views);
        } catch (RuntimeException | LinkageError failed) {
            modelFailed(failed);
            return Optional.empty();
        }
    }

    private Optional<AreaSurvey.View> relitViewOrFail(ImageTemplate of, BufferedImage frame, Rect box,
                                                      Map<AreaSurvey.View, BufferedImage> views) {
        if (!ShadeFit.relit(of) || views.size() < 2) return Optional.empty();
        // The box as far as it lies on the frame: a window resized since leaves part of it off.
        int x = Math.max(0, box.x());
        int y = Math.max(0, box.y());
        int right = Math.min(frame.getWidth(), box.x() + box.width());
        int bottom = Math.min(frame.getHeight(), box.y() + box.height());
        if (right - x < box.width() / 2 || bottom - y < box.height() / 2) return Optional.empty();
        Optional<Relit> finder = relit();
        if (finder.isEmpty()) return Optional.empty();
        long start = System.nanoTime();
        Tokens shown = finder.get().view(Images.cut(frame, new Rect(x, y, right - x, bottom - y)));
        Map<AreaSurvey.View, Tokens> each = new LinkedHashMap<>();
        for (Map.Entry<AreaSurvey.View, BufferedImage> view : views.entrySet()) {
            long key = sample(view.getValue());
            Tokens kept;
            synchronized (MODEL_LOCK) {
                kept = VIEW_TOKENS.get(key);
            }
            if (kept == null) {
                kept = finder.get().view(view.getValue());
                synchronized (MODEL_LOCK) {
                    VIEW_TOKENS.put(key, kept);
                }
            }
            // A view of another size gives another grid: compared only at the box's.
            if (kept.columns() == shown.columns() && kept.rows() == shown.rows()) each.put(view.getKey(), kept);
        }
        Optional<AreaSurvey.View> at = Relit.view(shown, each);
        Trace.log("relit view " + at.map(v -> v.column() + "," + v.row()).orElse("none") + " "
                + (System.nanoTime() - start) / 1_000_000 + " ms", box);
        return at;
    }

    /** {@code image}'s size and every pixel, as one 64-bit number: a view read again keeps its vectors. */
    private static long sample(BufferedImage image) {
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        long hash = 0xcbf29ce484222325L ^ ((long) image.getWidth() << 32 | image.getHeight());
        for (int pixel : pixels) hash = (hash ^ pixel) * 0x100000001b3L;
        return hash;
    }

    @Override
    public List<Double> bestScores(List<ImageTemplate> pictures, BufferedImage frame) {
        return ImageFinder.bestMatches(pictures, new StillSource(frame)).stream().map(MatchResult::confidence).toList();
    }

    @Override
    public List<Boolean> mayShowEach(List<ImageTemplate> pictures, BufferedImage frame) {
        double may = BotSettings.current().confidence() - ABSENT_SLACK;
        List<Optional<Found>> found = new ArrayList<>(ImageFinder.bestMatches(pictures, new StillSource(frame)).stream()
                .map(best -> scored(best, may)).toList());
        modelFirst(pictures, frame, found, false);
        return found.stream().map(Optional::isPresent).toList();
    }

    @Override
    public List<Optional<Found>> findEachScored(List<ImageTemplate> pictures, BufferedImage frame) {
        double needs = BotSettings.current().confidence();
        List<Optional<Found>> found = new ArrayList<>(ImageFinder.bestMatches(pictures, new StillSource(frame)).stream()
                .map(best -> best.isFound() && best.confidence() >= needs
                        ? Optional.of(new Found(best.rect(), best.confidence())) : Optional.<Found>empty())
                .toList());
        // Each picture not found, tinted as each tint shade shows it, matched on the frame prepared once.
        List<Integer> missing = new ArrayList<>();
        List<ImageTemplate> copies = new ArrayList<>();
        for (Shade tint : tints()) {
            for (int i = 0; i < found.size(); i++) {
                if (found.get(i).isPresent()) continue;
                Optional<ImageTemplate> copy = ShadeFit.tinted(pictures.get(i), tint);
                if (copy.isEmpty()) continue;
                missing.add(i);
                copies.add(copy.get());
            }
        }
        if (!copies.isEmpty()) {
            List<MatchResult> tinted = ImageFinder.bestMatches(copies, new StillSource(frame));
            for (int k = 0; k < copies.size(); k++) {
                MatchResult best = tinted.get(k);
                if (found.get(missing.get(k)).isEmpty() && best.isFound() && best.confidence() >= needs) {
                    found.set(missing.get(k), Optional.of(new Found(best.rect(), best.confidence())));
                }
            }
        }
        rescaled(pictures, frame, found, needs);
        modelFirst(pictures, frame, found, false);
        told(found);
        return found;
    }

    /** By how much a scaled copy must outscore the cut's match to replace it: a flat button scores alike at any size. */
    static final double SCALED_BETTER = 0.02;

    /**
     * Each picture drawn at each size the bot's scale shades learned, matched near where it was found, else near its
     * place (anywhere for a picture with none), all on the frame prepared once: a scaled match that scores better
     * replaces the cut's, so its place tells the scale. A small area each, so a map's poll stays nearly as fast.
     */
    private static void rescaled(List<ImageTemplate> pictures, BufferedImage frame, List<Optional<Found>> found,
                                 double needs) {
        List<Double> sizes = ShadeFit.sizes(ShadeFit.learned());
        if (sizes.isEmpty()) return;
        List<Integer> of = new ArrayList<>();
        List<ImageTemplate> copies = new ArrayList<>();
        List<ImageTemplate> own = new ArrayList<>();
        try {
            for (double size : sizes) {
                for (int i = 0; i < pictures.size(); i++) {
                    ImageTemplate picture = pictures.get(i);
                    Optional<ImageTemplate> copy = found.get(i)
                            .flatMap(at -> ShadeFit.scaledAround(picture, size, at.place(), frame));
                    copy.ifPresent(own::add);
                    if (copy.isEmpty() && found.get(i).isEmpty()) copy = ShadeFit.scaled(picture, size);
                    if (copy.isEmpty()) continue;
                    of.add(i);
                    copies.add(copy.get());
                }
            }
            if (copies.isEmpty()) return;
            List<MatchResult> bests = ImageFinder.bestMatchesNear(copies, MARKER_MARGIN, new StillSource(frame));
            for (int k = 0; k < copies.size(); k++) {
                MatchResult best = bests.get(k);
                Optional<Found> was = found.get(of.get(k));
                if (best.isFound() && best.confidence() >= needs
                        && (was.isEmpty() || best.confidence() > was.get().score() + SCALED_BETTER)) {
                    found.set(of.get(k), Optional.of(new Found(best.rect(), best.confidence())));
                }
            }
        } finally {
            // Placed on a match: copies of their own, their pixels native memory.
            own.forEach(ImageTemplate::close);
        }
    }

    /** The bot's tint shades: a tint drops a match below the confidence, so the cut is matched tinted too. */
    private static List<Shade> tints() {
        return ShadeFit.learned().stream().filter(shade -> shade.kind() == Shade.Kind.TINT).toList();
    }


    @Override
    public List<Optional<Rect>> findEachNear(List<ImageTemplate> pictures, BufferedImage frame) {
        double needs = BotSettings.current().confidence();
        List<Optional<Found>> found = new ArrayList<>(ImageFinder.bestMatchesNear(pictures, MARKER_MARGIN,
                new StillSource(frame)).stream().map(best -> scored(best, needs)).toList());
        modelFirst(pictures, frame, found, true);
        told(found);
        return found.stream().map(at -> at.map(Found::place)).toList();
    }

    @Override
    public List<Rect> findAll(ImageTemplate picture, BufferedImage frame) {
        List<Found> all = allOf(picture, frame, BotSettings.current().confidence());
        told(all.stream().map(Optional::of).toList());
        return all.stream().map(Found::place).toList();
    }

    /**
     * Every copy, and when none shows, every copy tinted as the first tint shade that finds one shows it, else drawn
     * at the first learned size that finds one.
     */
    @Override
    public List<Found> findAllScored(ImageTemplate picture, BufferedImage frame) {
        List<Found> all = allScored(picture, frame);
        told(all.stream().map(Optional::of).toList());
        return all;
    }

    private List<Found> allScored(ImageTemplate picture, BufferedImage frame) {
        double needs = BotSettings.current().confidence();
        List<Found> all = allOf(picture, frame, needs);
        if (!all.isEmpty()) return all;
        // Each copy made only when the one before found nothing.
        Stream<Supplier<Optional<ImageTemplate>>> copies = Stream.concat(
                tints().stream().map(tint -> () -> ShadeFit.tinted(picture, tint)),
                ShadeFit.sizes(ShadeFit.learned()).stream().map(size -> () -> ShadeFit.scaled(picture, size)));
        return copies.map(Supplier::get).flatMap(Optional::stream)
                .map(copy -> allOf(copy, frame, needs))
                .filter(shown -> !shown.isEmpty())
                .findFirst().orElse(all);
    }

    private static List<Found> allOf(ImageTemplate picture, BufferedImage frame, double needs) {
        return ImageFinder.allMatches(picture, new StillSource(frame), needs).stream()
                .map(match -> new Found(match.rect(), match.confidence())).toList();
    }

    /**
     * The bot's learned shade the picture's file shows where it matched: the game's always, the ones its own input
     * causes on the button that input is on.
     */
    @Override
    public Optional<Shade> shade(ImageTemplate picture, Rect found, BufferedImage frame) {
        List<Shade> shades = ShadeFit.learned();
        if (shades.isEmpty()) return Optional.empty();
        return ShadeFit.shown(picture, found, frame, shades, ShadeFit.causes(found, ShadeFit.pointer(), nowMs()));
    }

    @Override
    public OptionalDouble colourOff(ImageTemplate picture, Rect found, BufferedImage frame) {
        return ShadeFit.off(picture, found, frame);
    }

    /** Looked for only in {@code area}, scaled to the frame as the picture is: its place there, with no margin. */
    @Override
    public Optional<Rect> findWithin(ImageTemplate picture, Rect area, BufferedImage frame) {
        return findWithinScored(picture, area, frame).map(Found::place);
    }

    @Override
    public Optional<Found> findWithinScored(ImageTemplate picture, Rect area, BufferedImage frame) {
        Optional<Found> found = withinScored(picture, area, frame);
        told(List.of(found));
        return found;
    }

    private Optional<Found> withinScored(ImageTemplate picture, Rect area, BufferedImage frame) {
        ImageTemplate inArea = picture.at(area);
        try {
            MatchResult best = ImageFinder.bestMatchesNear(List.of(inArea), 0, new StillSource(frame)).getFirst();
            Optional<Found> byColour = scored(best, BotSettings.current().confidence());
            if (!ShadeFit.relit(picture)) return byColour;
            Optional<Found> byModel = relitWithin(picture, area, frame);
            // Colour inside the model's place agrees with it: its exact place and score are kept.
            if (byModel.isEmpty() || byColour.filter(c -> inside(c.place().center(), byModel.get().place())).isPresent()) {
                return byColour;
            }
            return byModel;
        } finally {
            // A copy of its own loads its pixels anew: released after the match, as native memory.
            inArea.close();
        }
    }

    private static boolean inside(Point point, Rect area) {
        return point.x() >= area.x() && point.x() < area.x() + area.width()
                && point.y() >= area.y() && point.y() < area.y() + area.height();
    }

    @Override
    public Point pointOn(Rect place) {
        if (!BotSettings.current().randomizeClicks()) return place.center();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new Point(place.x() + place.width() / 4 + random.nextInt(place.width() / 2 + 1),
                place.y() + place.height() / 4 + random.nextInt(place.height() / 2 + 1));
    }

    /**
     * A click and a hold through the source, so an emulator taps and long-presses; the other gestures as
     * {@code Mouse} does them on the source's window.
     */
    @Override
    public void press(Point at, Gesture gesture, Duration hold) {
        CaptureSource source = Source.current();
        // A website is pressed as an emulator is tapped: its node, through the guard, with no mouse of the desktop.
        boolean emulator = !onDesktop(source);
        // Stamped when let go: a hold's press shows after it as a click's does.
        try {
            pressAs(source, emulator, at, gesture, hold);
            // Told as ImageClicker tells its clicks: the live view rings where the walk pressed.
            if (gesture != Gesture.HOVER) IpcObserver.pressed(Surface.ofScreen(), onScreen(source, at));
        } finally {
            ShadeFit.moved(new ShadeFit.Pointer(at, nowMs(), gesture != Gesture.HOVER, !emulator));
        }
    }

    /** Whether {@code source}'s input is the desktop's mouse and keyboard: neither an emulator's nor a website's. */
    private static boolean onDesktop(CaptureSource source) {
        return OwnInput.of(source).isEmpty();
    }

    private void pressAs(CaptureSource source, boolean emulator, Point at, Gesture gesture, Duration hold) {
        if (emulator && gesture != Gesture.HOLD) {
            pressed(source, at, gesture);
            return;
        }
        switch (gesture) {
            case DOUBLE -> Mouse.doubleClick(source, at.x(), at.y());
            case RIGHT -> Mouse.rightClick(source, at.x(), at.y());
            case MIDDLE -> Mouse.middleClick(source, at.x(), at.y());
            // Pressed and let go where it was pressed, after the hold: a long press on an emulator too.
            case HOLD -> source.drag(onScreen(source, at), onScreen(source, at),
                    (hold == null ? Button.HOLD_TIME : hold).toMillis());
            case HOVER -> Mouse.move(onScreen(source, at));
            case CLICK, UNKNOWN -> source.click(onScreen(source, at));
        }
    }

    /**
     * {@code gesture} on an emulator, which has no mouse: a double tap for a double click, a tap for a right or middle
     * click, and nothing for a hover, which a touch screen has no way to do without pressing.
     */
    private void pressed(CaptureSource emulator, Point at, Gesture gesture) {
        switch (gesture) {
            case DOUBLE -> {
                emulator.click(onScreen(emulator, at));
                pause(DOUBLE_TAP_MS);
                emulator.click(onScreen(emulator, at));
            }
            case HOVER -> {
            }
            default -> emulator.click(onScreen(emulator, at));
        }
    }

    /** An Android emulator's while a popup or a dialog has the focus: Back closes it and nothing else. */
    @Override
    public boolean backClosesWindow() {
        return !windowOverPage().isEmpty();
    }

    @Override
    public boolean systemBack() {
        if (Source.current() == null || !(Source.current().base() instanceof EmulatorSource device)) return false;
        device.back();
        overAt = 0;
        return true;
    }

    @Override
    public boolean hasSystemBack() {
        return Source.current() != null && Source.current().base() instanceof EmulatorSource;
    }

    @Override
    public String inFront() {
        return Source.current() != null && Source.current().base() instanceof EmulatorSource device
                ? device.focusedPackage() : "";
    }

    /** The run's game, or an app under its package: {@code com.android.settings.intelligence} is the Settings app's. */
    @Override
    public boolean gameInFront() {
        if (!(Target.current() instanceof LaunchTarget.EmulatorApp app)) return false;
        String front = inFront();
        return front.equals(app.packageName()) || front.startsWith(app.packageName() + ".");
    }

    @Override
    public Instant lastPress() {
        return Instant.ofEpochMilli(Watchdog.lastActed());
    }

    @Override
    public void keep(String what, BufferedImage frame) {
        MissFrames.missed(what, Source.current(), frame);
    }

    /** Asked once a second at most: a walk plans by it for each way back, and each ask is a shell call. */
    @Override
    public String windowOverPage() {
        if (Source.current() == null || !(Source.current().base() instanceof EmulatorSource device)) return "";
        long now = System.nanoTime();
        if (overAt == 0 || now - overAt > OVER_FRESH_NS) {
            over = device.windowOverPage();
            overAt = now;
        }
        return over;
    }

    private static final long OVER_FRESH_NS = 1_000_000_000L;
    private long overAt;
    private String over = "";

    @Override
    public void keys(Combo combo) {
        if (Source.current().base() instanceof WebSource web) {
            web.keys(combo);
            return;
        }
        // An emulator's key goes over adb: the desktop's keyboard pressed the user's focused window instead, Enter
        // after a secret typed (2026-11-29). A combo or a key Android lacks is refused rather than sent there.
        if (Source.current().base() instanceof EmulatorSource emulator) {
            if (!emulator.press(combo)) {
                throw new UnsupportedOperationException("An emulator takes one key Android has, not " + combo + ".");
            }
            return;
        }
        Keyboard.combo(Source.current(), combo.hold().isZero() ? combo.held(KEY_HOLD) : combo);
    }

    /**
     * Typed on the source's window, cleared by Ctrl+A; on an emulator through its own text input, which has no
     * select-all, so a field there is emptied by deletes first.
     */
    @Override
    public void type(String text, boolean clears, boolean submits) {
        CaptureSource source = Source.current();
        if (source.base() instanceof EmulatorSource emulator) {
            if (clears) emulator.clearField();
            emulator.text(text);
            if (submits) emulator.key(EmulatorSource.KEYCODE_ENTER);
            return;
        }
        if (source.base() instanceof WebSource web) {
            web.type(text, clears, submits);
            return;
        }
        if (clears) Keyboard.combo(source, Combo.of(Key.CTRL, Key.A).held(KEY_HOLD));
        Keyboard.type(source, text);
        if (submits) Keyboard.combo(source, Combo.of(Key.ENTER).held(KEY_HOLD));
    }

    @Override
    public void scroll(Point at, int notches) {
        CaptureSource source = Source.current();
        source.scroll(onScreen(source, at), notches);
        // Drawn as a short line along the scroll, SCROLL_MARK_PX a notch.
        Point from = onScreen(source, at);
        IpcObserver.swiped(Surface.ofScreen(), from, new Point(from.x(), from.y() - notches * SCROLL_MARK_PX), 0);
        // The cursor rests where it scrolled; nothing there was pressed.
        ShadeFit.moved(new ShadeFit.Pointer(at, nowMs(), false, onDesktop(source)));
    }

    @Override
    public void drag(Point from, Point to, Duration time) {
        CaptureSource source = Source.current();
        source.drag(onScreen(source, from), onScreen(source, to), time.toMillis());
        IpcObserver.swiped(Surface.ofScreen(), onScreen(source, from), onScreen(source, to), time.toMillis());
        ShadeFit.moved(new ShadeFit.Pointer(to, nowMs(), false, onDesktop(source)));
    }

    @Override
    public boolean dragHeld(Point from, Point to) {
        CaptureSource source = Source.current();
        if (!(source instanceof EmulatorSource device)) return false;
        long began = nowMs();
        if (!device.dragHeld(onScreen(source, from), onScreen(source, to))) return false;
        IpcObserver.swiped(Surface.ofScreen(), onScreen(source, from), onScreen(source, to), nowMs() - began);
        ShadeFit.moved(new ShadeFit.Pointer(to, nowMs(), false, false));
        return true;
    }

    /** The run's own verdict: every capture and input of the run counts, the walk's and the bot's. */
    @Override
    public Optional<String> frozen() {
        return Watchdog.frozen();
    }

    @Override
    public long nowMs() {
        return System.nanoTime() / 1_000_000;
    }

    @Override
    public void pause(long ms) {
        Wait.milliseconds((int) Math.min(Integer.MAX_VALUE, Math.max(0, ms)));
    }

    /** {@code at} on the frame as the source places a click: offset by where its frame starts. */
    private static Point onScreen(CaptureSource source, Point at) {
        Point origin = source.origin();
        return new Point(origin.x() + at.x(), origin.y() + at.y());
    }
}
