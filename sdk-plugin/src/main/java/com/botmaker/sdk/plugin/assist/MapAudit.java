// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.Planner;
import com.botmaker.sdk.internal.plan.view.StudioPlan;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.vision.Places;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.PartLooks;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.pictures.TemplateUses;

import com.botmaker.shared.config.CacheDirs;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Whether each screen's shot shows what the screen names: its marker, and each input's and its way back's picture, at
 * its place, elsewhere, or not at all. read_map says what does not match; 🗺 Screens draws each box where its picture
 * is. Firestone's map had a replay screen whose shot was the VS splash and shared pictures 48 px off their place on
 * the screens that use them, and nothing said so (2026-10-16).
 */
public final class MapAudit {

    /** The most screens' audits kept: each is a match of every picture a screen names over its shot. */
    private static final int MOST = 256;

    /** Each audit by what it was made of: the shot's and each picture's file times, its place, the confidence. */
    private static final Map<String, Audit> MADE = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Audit> eldest) {
            return size() > MOST;
        }
    });

    /** The most pictures-on-a-shot kept: each a screen's marker looked for on another screen's shot. */
    private static final int MOST_FITTED = 65_536;

    /**
     * Each screen's marker on another screen's shot, by the shot's and the picture's file times, the confidence and how
     * the picture is looked for ({@link #key}): read_map looks for every screen's markers on every other shot, 43
     * screens on Sword x Staff, and matched them all again on each call, one or two a batch, 400 s (2026-11-02).
     */
    private static final Map<String, Fit> FITTED = Collections.synchronizedMap(
            new LinkedHashMap<>(1024, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Fit> eldest) {
                    return size() > MOST_FITTED;
                }
            });

    /** Pictures matched over a shot so far, each look one: what the tests count to see work is not done twice. */
    static final LongAdder SEARCHED = new LongAdder();
    /** Batches matched so far, each one shot's: the tests count them to see pictures are matched side by side. */
    static final LongAdder BATCHES = new LongAdder();

    /** The projects whose kept matches were read back ({@link #remember}), each once a Studio start. */
    private static final Set<Path> REMEMBERED = ConcurrentHashMap.newKeySet();
    /** The projects with a match made since {@link #keep} last wrote theirs: one with none is not written again. */
    private static final Set<Path> CHANGED = ConcurrentHashMap.newKeySet();
    /**
     * The SDK build that made the matches, its jar and the jar's time: one built otherwise may match otherwise, and
     * its file is passed over.
     */
    private static final String BUILD = build();

    private MapAudit() {}

    /**
     * Reads back the matches {@link #keep} wrote for {@code resources}' project, once: a Studio started again matches
     * only the shots and pictures changed since. A broken file, or one of another layout, is passed over.
     */
    public static void remember(Path resources) {
        if (resources != null) remember(resources, store(resources));
    }

    static void remember(Path resources, Path store) {
        if (!REMEMBERED.add(resources)) return;
        AuditFile.read(store, BUILD).ifPresent(kept -> {
            kept.made().forEach(MADE::putIfAbsent);
            kept.fitted().forEach(FITTED::putIfAbsent);
        });
    }

    /** Writes the matches made for {@code resources}' project, for {@link #remember} after the next start. */
    public static void keep(Path resources) {
        if (resources != null) keep(resources, store(resources));
    }

    static void keep(Path resources, Path store) {
        if (!CHANGED.remove(resources)) return;
        Map<String, Audit> made;
        Map<String, Fit> fitted;
        synchronized (MADE) {
            made = ours(resources, MADE);
        }
        synchronized (FITTED) {
            fitted = ours(resources, FITTED);
        }
        try {
            AuditFile.write(store, BUILD, made, fitted);
        } catch (IOException unwritten) {
            // Only a cache: the next start matches again.
        }
    }

    private static String build() {
        try {
            Path jar = Path.of(MapAudit.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return jar + "@" + Files.getLastModifiedTime(jar).toMillis();
        } catch (Exception unknown) {
            // A build not told apart: none of its files is read back.
            return "unknown@" + System.nanoTime();
        }
    }

    /** Forgets every match made or read back, as a Studio started again has none: the tests start from it. */
    static void forget() {
        MADE.clear();
        FITTED.clear();
        REMEMBERED.clear();
        CHANGED.clear();
    }

    /** The entries of {@code cache} made for {@code resources}: keys start with it, or with a shot in it. */
    private static <T> Map<String, T> ours(Path resources, Map<String, T> cache) {
        String audit = resources + "|";
        String shot = resources + File.separator;
        Map<String, T> ours = new LinkedHashMap<>();
        cache.forEach((key, value) -> {
            if (key.startsWith(audit) || key.startsWith(shot)) ours.put(key, value);
        });
        return ours;
    }

    /** Where {@code resources}' project's matches are kept: the cache's {@code map-audit}, by the folder's hash. */
    private static Path store(Path resources) {
        return store(resources, Kept.AUDIT);
    }

    /** What a project keeps in the cache, each in a folder of its own. */
    enum Kept {
        /** These matches, read back only by the SDK build that made them. */
        AUDIT("map-audit"),
        /** The versions Discovery saw ({@link Versions}), read back by any build. */
        VERSIONS("map-versions");

        private final String folder;

        Kept(String folder) {
            this.folder = folder;
        }
    }

    /** {@code resources}' project's file in the cache's {@code kind} folder, by the project folder's hash. */
    static Path store(Path resources, Kept kind) {
        String folder = resources.toAbsolutePath().normalize().toString();
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(folder.getBytes(StandardCharsets.UTF_8));
            return CacheDirs.cacheRoot().resolve(kind.folder)
                    .resolve(HexFormat.of().formatHex(hash, 0, 16) + ".bin");
        } catch (NoSuchAlgorithmException never) {
            throw new IllegalStateException(never);
        }
    }

    /** Where a picture is on a frame: at its place (or anywhere, for one with no place), elsewhere, or nowhere. */
    public enum Where { AT_PLACE, ELSEWHERE, MISSING }

    /** {@code picture} on a frame: where, and its box there when found. */
    public record Fit(String picture, Where where, Rect at) {
    }

    /**
     * One picture a screen names, as its shot shows it.
     *
     * @param picture its file's name
     * @param marker  whether it is one of the screen's markers
     * @param absent  whether it is one the screen never shows: found on the shot, the shot or the set is wrong
     * @param sure    whether the screen always shows it; one that comes and goes, a look's, a button's other look or a
     *                lock is not, and its absence is only a note
     * @param at      its box on the shot, in the shot's pixels; null when missing
     * @param place   where its place is on the shot, in the shot's pixels; null when it has none
     * @param area    the strip its input is anywhere in, on the shot; null when it
     *                sits at its place. Anywhere in it is at its place, and its absence is only a note: scrolled out
     */
    public record Spot(String picture, boolean marker, boolean absent, boolean sure, Where where, Rect at, Rect place,
                       Rect area) {

        /** A spot with no list or column. */
        public Spot(String picture, boolean marker, boolean absent, boolean sure, Where where, Rect at, Rect place) {
            this(picture, marker, absent, sure, where, at, place, null);
        }

        /** How far it sits from its place, across: 0 at its place or when either is unknown. */
        public int dx() {
            return at == null || place == null ? 0 : at.x() - place.x();
        }

        /** How far it sits from its place, down. */
        public int dy() {
            return at == null || place == null ? 0 : at.y() - place.y();
        }
    }

    /** A screen's shot checked: each picture it names, in the order the screen names them. */
    public record Audit(List<Spot> spots) {

        /** {@code picture}'s spot, by its id or file name; empty when the screen does not name it or it has no file. */
        public Optional<Spot> of(String picture) {
            String file = TemplateLibrary.sanitizeName(picture == null ? "" : picture);
            return spots.stream().filter(s -> s.picture().equals(file)).findFirst();
        }

        /**
         * Whether the shot shows the screen as its markers tell it: each marker found, no absent picture found; true for
         * a screen with none, which nothing tells apart.
         */
        public boolean showsMarker() {
            return spots.stream().filter(Spot::marker).allMatch(s -> s.where() != Where.MISSING)
                    && spots.stream().filter(Spot::absent).allMatch(s -> s.where() == Where.MISSING);
        }
    }

    /** The confidence a run holds a match to, which the audit matches at: the project's, else the SDK's default. */
    public static double confidence(StudioServices services) {
        return Frames.confidence(services);
    }

    /**
     * {@code screen}'s shot checked; empty while it has no shot, or it cannot be read. Made once for each shot and
     * pictures as they are on disk and each place {@code cuts} gives: a retake, a recut or a moved place makes it again.
     * Off the FX thread: it matches every picture the screen names.
     */
    public static Optional<Audit> of(Path resources, double confidence, Map<String, FrameCut> cuts, String constant,
                                     MapScreen screen) {
        if (resources == null || screen == null) return Optional.empty();
        remember(resources);
        Optional<Path> named = ScreenShots.file(resources, screen);
        if (named.isEmpty()) return Optional.empty();
        Path shotFile = named.get();
        String shotTime = modified(shotFile);
        if (shotTime.isEmpty()) return Optional.empty();
        Map<String, Check> checks = checks(resources, screen);
        StringBuilder key = new StringBuilder(resources + "|" + constant + "@" + shotTime + "|" + confidence);
        checks.values().forEach(c -> key.append('|').append(c).append('@')
                .append(modified(fileOf(resources, c.picture()))).append(cuts.get(c.picture())));
        Map<String, String> contents = contents(resources, screen);
        new TreeMap<>(contents).forEach((picture, c) -> key.append('|').append(picture).append('>').append(c)
                .append('@').append(modified(resources.resolve(c))));
        Audit made = MADE.get(key.toString());
        if (made != null) return Optional.of(made);
        BufferedImage shot;
        try {
            shot = ImageIO.read(shotFile.toFile());
        } catch (IOException unreadable) {
            return Optional.empty();
        }
        if (shot == null) return Optional.empty();
        List<String> names = List.copyOf(checks.keySet());
        // The card's audit alone reads element shots: a run's fit of a screen matches the bot's pictures only.
        List<Fit> fits = nth(resources, confidence, nths(screen),
                fits(name -> fileOf(resources, name), confidence, cuts, names, shot), shot);
        Size live = new Size(shot.getWidth(), shot.getHeight());
        Map<String, BufferedImage> read = new HashMap<>();
        List<Spot> spots = new ArrayList<>();
        for (Fit fit : fits) {
            Check check = checks.get(fit.picture());
            FrameCut cut = cuts.get(fit.picture());
            Rect area = check.area() == null ? null : onShot(check.area(), cut == null ? null : cut.frame(), live);
            // Anywhere in its list is where it belongs.
            Where where = fit.where() == Where.ELSEWHERE && area != null && area.contains(fit.at().center())
                    ? Where.AT_PLACE : fit.where();
            // A part placed in a surveyed area's content is checked on that content, not on the shot (2026-11-28).
            String content = contents.get(fit.picture());
            if (where == Where.MISSING && content != null) {
                BufferedImage whole = read.computeIfAbsent(content, c -> readImage(resources.resolve(c)));
                if (whole != null && fits(name -> within(fileOf(resources, name), whole), confidence, Map.of(),
                        List.of(fit.picture()), whole).getFirst().where() != Where.MISSING) {
                    where = Where.AT_PLACE;
                }
            }
            spots.add(new Spot(fit.picture(), check.marker(), check.absent(), check.sure(), where, fit.at(),
                    placeOn(cut, live), area));
        }
        Audit audit = new Audit(List.copyOf(spots));
        MADE.put(key.toString(), audit);
        CHANGED.add(resources);
        return Optional.of(audit);
    }

    /**
     * Another screen whose shot shows {@code set} as a run tells a screen, and what would tell {@code constant} apart
     * from it.
     *
     * @param screen the other screen's constant
     * @param apart  that screen's markers {@code constant}'s own shot does not show: each one, as {@code constant}'s
     *               absent picture, tells the two apart
     */
    public record Clash(String screen, List<String> apart) {
    }

    /**
     * The first screen of {@code graph} other than {@code constant} whose shot shows {@code set} (every marker found
     * near its place, as {@code cuts} gives it, no absent picture found anywhere, every one of its words read): on that
     * screen a run would take the game for {@code constant}. Rarity's title scored 0.80 on Upgrade (2026-10-16).
     * Skipped: an overlay, whose shot shows the screen under it, and a screen reached from {@code constant}, which a
     * run finds over it first. Empty with no clash, or while a picture of {@code set} has no file. Off the FX thread:
     * it reads and matches every other shot.
     *
     * <p>A marker is looked for where a run looks first ({@link Markers#onEach}): one far from its place on another
     * shot tells that run nothing. A run looks over the whole frame only when no screen shows near (a window whose
     * shape changed), and a clash there is not said.
     */
    public static Optional<Clash> clash(Path resources, double confidence, Map<String, FrameCut> cuts,
                                        ScreenGraph graph, String constant, Markers set) {
        if (resources != null) remember(resources);
        return clash(resources, confidence, cuts, graph, constant, set, screen -> shot(resources, screen));
    }

    /**
     * {@link #clash} of {@code now}, unless {@code before}, the markers it replaces, showed on that screen's shot too:
     * that shot holds {@code constant} itself (a dialogue's shot kept under it), and refusing the change would keep
     * markers that clash there as much.
     */
    public static Optional<Clash> newClash(Path resources, double confidence, Map<String, FrameCut> cuts,
                                           ScreenGraph graph, String constant, Markers now, Markers before) {
        Optional<Clash> clash = clash(resources, confidence, cuts, graph, constant, now);
        if (clash.isEmpty() || before.shown().isEmpty()) return clash;
        Set<String> was = clashes(resources, confidence, cuts, graph, constant, before, Set.of(), Integer.MAX_VALUE,
                screen -> shot(resources, screen)).stream().map(Clash::screen).collect(Collectors.toSet());
        return clashes(resources, confidence, cuts, graph, constant, now, was, 1, screen -> shot(resources, screen))
                .stream().findFirst();
    }

    /**
     * Every picture's cut, its place among them, as {@link #clash} looks near it, read on the FX thread: none while
     * Studio has no values or the FX thread does not answer (a dialog holds it).
     */
    public static Map<String, FrameCut> cuts(StudioServices services) {
        try {
            return FxCall.call(() -> services.pluginValues() == null ? Map.<String, FrameCut>of()
                    : TemplateUses.cuts(services.pluginValues()));
        } catch (RuntimeException unanswered) {
            return Map.of();
        }
    }

    /**
     * {@link #cuts(StudioServices)} of only the pictures {@link #clash} looks for on {@code graph}: each screen's
     * markers and absent pictures, opening their constants alone, never the bot's hundreds.
     */
    public static Map<String, FrameCut> cuts(StudioServices services, ScreenGraph graph) {
        Path resources = services.resourcesDir();
        if (resources == null) return Map.of();
        Set<String> names = new LinkedHashSet<>();
        for (MapScreen screen : graph.screens().values()) {
            Markers set = Markers.of(screen);
            names.addAll(files(resources, set.shown()));
            names.addAll(files(resources, set.absent()));
        }
        try {
            return FxCall.call(() -> services.pluginValues() == null ? Map.<String, FrameCut>of()
                    : TemplateUses.cuts(services.pluginValues(), names));
        } catch (RuntimeException unanswered) {
            return Map.of();
        }
    }

    /** {@link #clash(Path, double, Map, ScreenGraph, String, Markers)} reading each screen's shot through {@code shots}. */
    private static Optional<Clash> clash(Path resources, double confidence, Map<String, FrameCut> cuts,
                                         ScreenGraph graph, String constant, Markers set,
                                         Function<MapScreen, Optional<BufferedImage>> shots) {
        return clashes(resources, confidence, cuts, graph, constant, set, Set.of(), 1, shots).stream().findFirst();
    }

    /** Up to {@code most} screens {@code set} clashes with, in the map's order, {@code skip} not looked at. */
    private static List<Clash> clashes(Path resources, double confidence, Map<String, FrameCut> cuts,
                                       ScreenGraph graph, String constant, Markers set, Set<String> skip, int most,
                                       Function<MapScreen, Optional<BufferedImage>> shots) {
        List<Clash> clashes = new ArrayList<>();
        if (resources == null || !set.any()) return clashes;
        // Told by no picture and no words that all show (a group any look of which tells it, an element): a shot alone
        // cannot say, and an empty set would be found on every one.
        if (set.shown().isEmpty() && set.texts().isEmpty()) return clashes;
        List<String> shown = files(resources, set.shown());
        List<String> absent = files(resources, set.absent());
        if (shown.size() < set.shown().size()) return clashes;
        List<Sought> sought = new ArrayList<>();
        shown.forEach(p -> sought.add(new Sought(p, true)));
        absent.forEach(p -> sought.add(new Sought(p, false)));
        for (Map.Entry<String, MapScreen> other : graph.screens().entrySet()) {
            String c = other.getKey();
            if (c.equals(constant) || skip.contains(c) || other.getValue().isOverlay()
                    || graph.dependsOn(c).contains(constant)) continue;
            if (showsOn(resources, confidence, cuts, sought, set.texts(), other.getValue(), shots)) {
                clashes.add(new Clash(c, apart(resources, confidence, cuts, graph.screens().get(constant),
                        other.getValue(), shots)));
                if (clashes.size() >= most) return clashes;
            }
        }
        return clashes;
    }

    /** Whether {@code screen}'s shot shows all of {@code sought} looked near, none of the others, and {@code texts}. */
    private static boolean showsOn(Path resources, double confidence, Map<String, FrameCut> cuts, List<Sought> sought,
                                   List<Caption> texts, MapScreen screen,
                                   Function<MapScreen, Optional<BufferedImage>> shots) {
        Optional<List<Fit>> fitted = fitted(resources, confidence, cuts, sought, screen, shots);
        if (fitted.isEmpty()) return false;
        for (int i = 0; i < sought.size(); i++) {
            // A marker is looked for near its place, a picture never shown over the whole shot.
            if (sought.get(i).near() == (fitted.get().get(i).where() == Where.MISSING)) return false;
        }
        // Its words are read only where its pictures show: the shot's title may still tell the two apart.
        return texts.stream().allMatch(words -> shots.apply(screen).flatMap(shot -> Reach.findText(words, shot,
                Reach::ocr, (anchor, on) -> Frames.found(resources, confidence, anchor, on))).isPresent());
    }

    /**
     * Each page an input opens ({@code only}, or every one) whose shot still shows its opener's markers, to that
     * opener: a window mapped as a page, most likely. Found only while what is behind a window stays recognised. A tab
     * and an overlay show theirs by design, and an opener with no picture marker says nothing.
     */
    public static Map<String, String> overOpeners(Path resources, double confidence, Map<String, FrameCut> cuts,
                                           ScreenGraph graph, String only) {
        Map<String, String> over = new LinkedHashMap<>();
        if (resources == null) return over;
        Map<MapScreen, Optional<BufferedImage>> read = new IdentityHashMap<>();
        Function<MapScreen, Optional<BufferedImage>> shots = screen -> read.computeIfAbsent(screen,
                s -> shot(resources, s));
        graph.screens().forEach((c, screen) -> {
            if (only != null && !only.equals(c) || screen.isOverlay() || graph.tabParent(c).isPresent()) return;
            Optional<String> opener = graph.parent(c).filter(p -> !graph.followsOnItsOwn(c));
            if (opener.isEmpty()) return;
            Markers set = Markers.of(graph.screens().get(opener.get()));
            List<String> shown = files(resources, set.shown());
            if (shown.isEmpty() || shown.size() < set.shown().size()) return;
            List<Sought> sought = new ArrayList<>();
            shown.forEach(p -> sought.add(new Sought(p, true)));
            files(resources, set.absent()).forEach(p -> sought.add(new Sought(p, false)));
            if (showsOn(resources, confidence, cuts, sought, set.texts(), screen, shots)) over.put(c, opener.get());
        });
        return over;
    }

    /** A picture as {@link #clash} looks for it: within {@link Reach#MARKER_MARGIN} of its place, or anywhere. */
    private record Sought(String picture, boolean near) {
    }

    /**
     * Each of {@code sought} on {@code screen}'s shot, in its order. Each is matched once for the same files and the
     * same look ({@link #FITTED}); the shot is read and the ones not matched yet are matched in one batch. Empty while
     * it has no shot.
     */
    private static Optional<List<Fit>> fitted(Path resources, double confidence, Map<String, FrameCut> cuts,
                                              List<Sought> sought, MapScreen screen,
                                              Function<MapScreen, Optional<BufferedImage>> shots) {
        Optional<Path> file = ScreenShots.file(resources, screen).filter(Files::isRegularFile);
        if (file.isEmpty()) return Optional.empty();
        String on = file.get() + "@" + modified(file.get()) + "|" + confidence + "|";
        Map<Sought, String> keys = new LinkedHashMap<>();
        for (Sought s : sought) keys.computeIfAbsent(s, k -> on + key(resources, cuts, k));
        Map<Sought, Fit> found = new LinkedHashMap<>();
        List<Sought> missing = new ArrayList<>();
        keys.forEach((s, key) -> {
            Fit made = FITTED.get(key);
            if (made != null) found.put(s, made);
            else missing.add(s);
        });
        if (!missing.isEmpty()) {
            Optional<BufferedImage> shot = shots.apply(screen);
            if (shot.isEmpty()) return Optional.empty();
            List<MatchResult> matches = batch(name -> TemplateLibrary.fileForName(resources, name), cuts,
                    missing.stream().map(Sought::picture).toList(),
                    shot.get(), i -> missing.get(i).near(), Reach.MARKER_MARGIN);
            for (int i = 0; i < missing.size(); i++) {
                Sought s = missing.get(i);
                Fit fit = clears(matches.get(i), confidence) ? new Fit(s.picture(), Where.AT_PLACE,
                        matches.get(i).rect()) : new Fit(s.picture(), Where.MISSING, null);
                found.put(s, fit);
                FITTED.put(keys.get(s), fit);
                CHANGED.add(resources);
            }
        }
        return Optional.of(sought.stream().map(found::get).toList());
    }

    /**
     * {@code sought}'s key, past its shot's: the picture's file time and how its template is built — the frame it was
     * cut on (which scales it) and its frames, and its place when looked for near it. A retake, a recut or a moved
     * place looks again; one built alike shares the match.
     */
    private static String key(Path resources, Map<String, FrameCut> cuts, Sought sought) {
        FrameCut cut = cuts.get(sought.picture());
        String how = cut == null ? "as cut" : "cut on " + cut.frame() + " x" + cut.frames()
                + (sought.near() && cut.place() != null ? " near " + cut.place() : "");
        return how + ":" + sought.picture() + "@" + modified(TemplateLibrary.fileForName(resources, sought.picture()));
    }

    /**
     * Each screen ({@code only}, or every one) whose markers another screen's shot shows too, said as cutting one
     * says it: a run takes that other screen for it. A marker is checked against the shots there are when it is cut,
     * so a screen whose shot came later went unseen: Hades II's Options skull crowns its Save slots too, and a walk
     * from Save slots believed it was on Options (2026-10-30).
     */
    public static List<String> clashes(Path resources, double confidence, Map<String, FrameCut> cuts,
                                       ScreenGraph graph, String only) {
        if (resources != null) remember(resources);
        List<String> lines = new ArrayList<>();
        // Each shot is read once: every screen's markers are looked for on every other screen's shot.
        Map<MapScreen, Optional<BufferedImage>> read = new IdentityHashMap<>();
        Function<MapScreen, Optional<BufferedImage>> shots = screen -> read.computeIfAbsent(screen,
                s -> shot(resources, s));
        if (only == null) {
            // Every screen's markers on each shot in one batch, whose pictures match side by side: one or two a batch
            // left the cores idle.
            Set<Sought> every = new LinkedHashSet<>();
            for (MapScreen screen : graph.screens().values()) {
                if (screen.isOverlay()) continue;
                Markers set = Markers.of(screen);
                files(resources, set.shown()).forEach(p -> every.add(new Sought(p, true)));
                files(resources, set.absent()).forEach(p -> every.add(new Sought(p, false)));
            }
            List<Sought> sought = List.copyOf(every);
            for (MapScreen screen : graph.screens().values()) {
                if (!screen.isOverlay()) fitted(resources, confidence, cuts, sought, screen, shots);
            }
        }
        for (Map.Entry<String, MapScreen> each : graph.screens().entrySet()) {
            String c = each.getKey();
            if (only != null && !only.equals(c) || each.getValue().isOverlay()) continue;
            Markers set = Markers.of(each.getValue());
            clash(resources, confidence, cuts, graph, c, set, shots)
                    .ifPresent(clash -> lines.add(graph.shown(c) + ": " + MapTools.clashSaid(graph, c, set, clash)));
        }
        return lines;
    }

    /**
     * The map's pictures held twice through its groups (spec 2026-12-07): a screen's own field of a picture a group it
     * has holds, and one picture in two groups. Either way one of the two goes, as a run cannot tell whose it found.
     */
    static List<String> groupClashes(MapShape map) {
        return groupClashes(map, null);
    }

    /**
     * {@link #groupClashes(MapShape)} for the screen {@code only}, null for every one: its own fields, and the groups it
     * has. Read off the bot's Java as written; a part that will not read names no picture.
     */
    public static List<String> groupClashes(MapShape map, String only) {
        List<String> lines = new ArrayList<>();
        Map<String, PartKey.OfGroup> held = new LinkedHashMap<>();
        Predicate<PartKey> shown = key -> only == null
                || map.screen(only).filter(screen -> screen.parts().containsKey(key)).isPresent();
        map.groups().forEach((g, group) -> group.parts().forEach((field, part) -> picturesOf(part).forEach(id -> {
            PartKey.OfGroup key = PartKey.of(g, field);
            PartKey.OfGroup was = held.putIfAbsent(id, key);
            if (was != null && !g.equals(was.constant()) && (shown.test(was) || shown.test(key))) {
                lines.add(was + " and " + key + " are one picture, " + id + "; one of the two goes.");
            }
        })));
        map.screens().forEach((c, screen) -> {
            if (only != null && !only.equals(c)) return;
            Map<String, PartKey.OfGroup> grouped = new LinkedHashMap<>();
            screen.parts().forEach((key, part) -> {
                if (key instanceof PartKey.OfGroup of) picturesOf(part).forEach(id -> grouped.putIfAbsent(id, of));
            });
            screen.own().forEach((field, part) -> picturesOf(part).stream().filter(grouped::containsKey).findFirst()
                    .ifPresent(id -> lines.add(map.shown(c) + ": " + field + " is " + grouped.get(id)
                            + "'s picture " + id + "; one of the two goes.")));
        });
        return lines;
    }

    /** The pictures {@code part} is found or marked by, a button's in each of its looks; none for one found otherwise. */
    private static List<String> picturesOf(Expr<?> part) {
        if (part.is(Button.class)) {
            return PartLooks.all(part.as(Button.class)).stream().map(look -> look.picture().id()).distinct().toList();
        }
        return part.is(Mark.class) && PartLooks.finder(part).orElse(null) instanceof Finder.Picture(ImageTemplate p)
                && p != null ? List.of(p.id()) : List.of();
    }

    /**
     * {@code other}'s markers not anywhere on {@code screen}'s shot, as an absent picture is looked for; empty while it
     * has none.
     */
    private static List<String> apart(Path resources, double confidence, Map<String, FrameCut> cuts,
                                      MapScreen screen, MapScreen other,
                                      Function<MapScreen, Optional<BufferedImage>> shots) {
        List<Sought> theirs = files(resources, other.markers()).stream().map(p -> new Sought(p, false)).toList();
        if (theirs.isEmpty()) return List.of();
        return fitted(resources, confidence, cuts, theirs, screen, shots).orElse(List.of()).stream()
                .filter(f -> f.where() == Where.MISSING).map(Fit::picture).toList();
    }

    /** The file names of {@code pictures} that have a file. */
    private static List<String> files(Path resources, List<ImageTemplate> pictures) {
        return pictures.stream().map(p -> Frames.picture(resources, p.id())).flatMap(Optional::stream).distinct()
                .toList();
    }

    /** {@code screen}'s shot, read; empty while it has none or it does not read. */
    static Optional<BufferedImage> shot(Path resources, MapScreen screen) {
        Optional<Path> file = ScreenShots.file(resources, screen).filter(Files::isRegularFile);
        if (file.isEmpty()) return Optional.empty();
        try {
            return Optional.ofNullable(ImageIO.read(file.get().toFile()));
        } catch (IOException unreadable) {
            return Optional.empty();
        }
    }

    /**
     * Where each of {@code pictures} is on {@code frame}: looked for near its place first ({@link LookTools#NEAR}), as
     * the assistant's looks do; one not there is then looked for over the whole frame, unless it has no place, which the
     * first look already searched whole. Two batches, each frame prepared once.
     */
    static List<Fit> fits(Path resources, double confidence, Map<String, FrameCut> cuts, List<String> pictures,
                          BufferedImage frame) {
        return fits(name -> TemplateLibrary.fileForName(resources, name), confidence, cuts, pictures, frame);
    }

    /** {@link #fits(Path, double, Map, List, BufferedImage)}, each of {@code pictures} read from {@code files}. */
    private static List<Fit> fits(Function<String, Path> files, double confidence, Map<String, FrameCut> cuts,
                                  List<String> pictures, BufferedImage frame) {
        List<MatchResult> near = batch(files, cuts, pictures, frame, i -> true, LookTools.NEAR);
        List<String> away = new ArrayList<>();
        for (int i = 0; i < pictures.size(); i++) {
            if (!clears(near.get(i), confidence) && placed(cuts, pictures.get(i))) away.add(pictures.get(i));
        }
        List<MatchResult> anywhere = away.isEmpty() ? List.of() : batch(files, cuts, away, frame, i -> false, 0);
        List<Fit> fits = new ArrayList<>();
        for (int i = 0, next = 0; i < pictures.size(); i++) {
            String picture = pictures.get(i);
            if (clears(near.get(i), confidence)) fits.add(new Fit(picture, Where.AT_PLACE, near.get(i).rect()));
            else if (!placed(cuts, picture)) fits.add(new Fit(picture, Where.MISSING, null));
            else {
                MatchResult best = anywhere.get(next++);
                fits.add(clears(best, confidence) ? new Fit(picture, Where.ELSEWHERE, best.rect())
                        : new Fit(picture, Where.MISSING, null));
            }
        }
        return fits;
    }

    /** Whether {@code picture} is looked for near a place first: {@link #batch} looks for one without over the frame. */
    private static boolean placed(Map<String, FrameCut> cuts, String picture) {
        FrameCut cut = cuts.get(picture);
        return cut != null && cut.place() != null;
    }

    private static boolean clears(MatchResult match, double confidence) {
        return match.isFound() && match.confidence() >= confidence;
    }

    /**
     * Each picture's best match in one batch: within {@code margin} of its place when {@code near} holds for its index
     * and it has one, else anywhere; not found when it has no file.
     */
    private static List<MatchResult> batch(Function<String, Path> files, Map<String, FrameCut> cuts,
                                           List<String> pictures, BufferedImage frame, IntPredicate near, int margin) {
        List<ImageTemplate> templates = new ArrayList<>();
        try {
            for (int i = 0; i < pictures.size(); i++) {
                String picture = pictures.get(i);
                FrameCut cut = cuts.get(picture);
                ImageTemplate file = new ImageTemplate(files.apply(picture).toString());
                if (near.test(i) && cut != null && cut.place() != null) file = file.at(cut.place());
                if (cut != null) file = file.frames(cut.frames());
                templates.add(cut == null || cut.frame() == null ? file : file.in(cut.frame()));
            }
            StillSource still = new StillSource(frame);
            SEARCHED.add(templates.size());
            BATCHES.increment();
            // One with no place is looked for everywhere.
            return ToolTiming.timed(ToolTiming.Phase.MATCH, () -> ImageFinder.bestMatchesNear(templates, margin, still));
        } finally {
            // Released after the match: an unreleased template is native memory.
            templates.forEach(ImageTemplate::close);
        }
    }

    /**
     * A picture to look for on a screen's shot: whether it is a marker, one the screen never shows, and whether the
     * screen always shows it, and the list or column its input is anywhere in (null: none).
     */
    private record Check(String picture, boolean marker, boolean absent, boolean sure, Rect area) {
    }

    /**
     * The content picture, under the bot's resources, of the surveyed area each button of {@code screen} (the screen
     * {@code constant}) is placed in, by its pictures' file names: its element's shot and its looks.
     */
    private static Map<String, String> contents(Path resources, MapScreen screen) {
        Map<String, String> contents = new HashMap<>();
        for (Input input : screen.inputs().values()) {
            if (!(input instanceof Button button)) continue;
            Optional<Scrolling> area = screen.areaOf(button).filter(Scrolling::isMapped);
            if (area.isEmpty()) continue;
            List<ImageTemplate> pictures = new ArrayList<>();
            if (button.picture() != null) pictures.add(button.picture());
            button.allLooks().forEach(look -> pictures.add(look.picture()));
            for (ImageTemplate picture : pictures) {
                if (picture == null) continue;
                contents.put(Frames.picture(resources, picture.id()).orElse(picture.id()), area.get().content());
            }
        }
        return contents;
    }

    /**
     * {@code template} as it can be looked for in {@code whole}: itself when it fits, else its centre cut to {@code
     * whole}'s size and kept in the cache. An element's shot is its bounds on the frame, a row as wide as the screen,
     * while a surveyed content is the area's box only, narrower: a picture wider than the one searched never matches.
     */
    static Path within(Path template, BufferedImage whole) {
        BufferedImage picture = readImage(template);
        if (picture == null || picture.getWidth() <= whole.getWidth() && picture.getHeight() <= whole.getHeight()) {
            return template;
        }
        int width = Math.min(picture.getWidth(), whole.getWidth());
        int height = Math.min(picture.getHeight(), whole.getHeight());
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest((template + "@" + modified(template) + "@"
                    + width + "x" + height).getBytes(StandardCharsets.UTF_8));
            Path cut = CacheDirs.cacheRoot().resolve("audit-fits").resolve(HexFormat.of().formatHex(hash, 0, 16)
                    + ".png");
            if (!Files.isRegularFile(cut)) {
                Files.createDirectories(cut.getParent());
                ImageIO.write(picture.getSubimage((picture.getWidth() - width) / 2,
                        (picture.getHeight() - height) / 2, width, height), "png", cut.toFile());
            }
            return cut;
        } catch (IOException | NoSuchAlgorithmException | RuntimeException unwritable) {
            return template;
        }
    }

    private static BufferedImage readImage(Path file) {
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /**
     * Each picture {@code screen} names that has a file, by its file's name: its markers and absent pictures, its
     * inputs' and its way back's, then its looks' markers and inputs. A picture named twice is sure when either is.
     */
    private static Map<String, Check> checks(Path resources, MapScreen screen) {
        Map<String, Check> checks = new LinkedHashMap<>();
        for (ImageTemplate marker : screen.markers()) add(checks, resources, marker, true, true);
        for (ImageTemplate absent : screen.absent()) {
            Frames.picture(resources, absent.id()).filter(f -> !checks.containsKey(f))
                    .ifPresent(f -> checks.put(f, new Check(f, false, true, false, null)));
        }
        // The inputs only a look shows are no sure part of the shot.
        Set<Input> looksOnly = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ScreenVariant look : screen.variants()) {
            for (ImageTemplate marker : look.markers()) add(checks, resources, marker, false, false, null);
            for (Input named : look.inputs()) {
                Optional<String> field = Optional.ofNullable(BotConstants.inputName(named)).map(n -> n.field())
                        .or(() -> screen.fieldOf(named));
                field.flatMap(screen::input).ifPresent(looksOnly::add);
            }
        }
        List<Input> named = new ArrayList<>(screen.inputs().values());
        if (screen.back() != null && BotConstants.inputName(screen.back()) == null
                && screen.fieldOf(screen.back()).isEmpty()) {
            named.add(screen.back());
        }
        for (Input input : named) {
            // One in a strip may be scrolled out of the shot, and is anywhere along it.
            Rect band = Reach.band(screen.stripOf(input).orElse(null));
            // A node of a tree that scrolls may be anywhere off the shot.
            boolean scrolled = screen.treeOf(input).filter(Tree::scrolls).isPresent();
            Input its = screen.effective(input);
            boolean sure = !looksOnly.contains(input) && !its.isOccasional() && its.locked() == null && band == null
                    && !scrolled;
            if (input instanceof Button button && button.isElement() && button.picture() != null) {
                // Found by the tree on a run; on the map its shot, cut from the page, is matched on the screen's shot
                // so the card boxes it where it sits.
                String shot = button.picture().id();
                if (!checks.containsKey(shot) && Files.isRegularFile(fileOf(resources, shot))) {
                    Check was = checks.get(shot);
                    checks.put(shot, new Check(shot, false, false, sure || (was != null && was.sure()), band));
                }
                continue;
            }
            if (input instanceof Button button) {
                for (Look look : button.allLooks()) {
                    add(checks, resources, look.picture(), false, sure && button.looks().isEmpty(), band);
                }
            }
            if (input instanceof Strip strip && strip.members().size() == 1) {
                // A panel that scrolls: the picture it is scrolled over.
                add(checks, resources, strip.members().getFirst(), false, sure, null);
            }
            if (input instanceof Scrolling area && area.members().size() == 1
                    && !screen.pressed(area.members().getFirst())) {
                // The same, held by an area: a picture that is no button of the screen.
                add(checks, resources, area.members().getFirst(), false, sure, null);
            }
            if (its.locked() != null) add(checks, resources, its.locked(), false, false, null);
        }
        return checks;
    }

    /**
     * The element shots of {@code screen}'s inputs whose element is not the page's first of its kind, by the index it
     * takes ({@code Element.index(1)}: a footer's "home" link below the bar's).
     */
    private static Map<String, Integer> nths(MapScreen screen) {
        Map<String, Integer> nths = new HashMap<>();
        for (Input input : screen.inputs().values()) {
            if (input instanceof Button button && button.isElement() && button.picture() != null
                    && button.element() != null && button.element().index() != null
                    && button.element().index() > 0) {
                nths.put(button.picture().id(), button.element().index());
            }
        }
        return nths;
    }

    /**
     * {@code fits}, each element shot of {@code nths} boxed at its own match in reading order rather than its best: a
     * link shown twice alike, as a site's bar and its footer, was boxed twice on the bar (2026-11-21). Missing when the
     * shot shows fewer.
     */
    private static List<Fit> nth(Path resources, double confidence, Map<String, Integer> nths, List<Fit> fits,
                                 BufferedImage shot) {
        if (nths.isEmpty()) return fits;
        List<Fit> placed = new ArrayList<>();
        for (Fit fit : fits) {
            Integer n = nths.get(fit.picture());
            if (n == null) {
                placed.add(fit);
                continue;
            }
            List<Rect> all;
            try (ImageTemplate file = new ImageTemplate(fileOf(resources, fit.picture()).toString())) {
                all = ImageFinder.allMatches(file, new StillSource(shot), confidence).stream()
                        .map(MatchResult::rect)
                        .sorted(Comparator.comparingInt(Rect::y).thenComparingInt(Rect::x)).toList();
            } catch (RuntimeException unmatched) {
                all = List.of();
            }
            placed.add(all.size() > n ? new Fit(fit.picture(), Where.AT_PLACE, all.get(n))
                    : new Fit(fit.picture(), Where.MISSING, null));
        }
        return placed;
    }

    /**
     * The file a check's {@code name} is read from: the bot's picture of that name, else an element's shot of it, which
     * the element picker saves as {@code elements/<name>.png} below the resources.
     */
    static Path fileOf(Path resources, String name) {
        Path picture = TemplateLibrary.fileForName(resources, name);
        return Files.isRegularFile(picture) ? picture : resources.resolve(ElementSaves.FOLDER).resolve(name + ".png");
    }

    private static void add(Map<String, Check> checks, Path resources, ImageTemplate picture, boolean marker,
                            boolean sure) {
        add(checks, resources, picture, marker, sure, null);
    }

    private static void add(Map<String, Check> checks, Path resources, ImageTemplate picture, boolean marker,
                            boolean sure, Rect area) {
        Optional<String> file = Frames.picture(resources, picture.id());
        if (file.isEmpty()) return;
        Check was = checks.get(file.get());
        checks.put(file.get(), was == null ? new Check(file.get(), marker, false, sure, area)
                : new Check(file.get(), was.marker() || marker, was.absent(), was.sure() || sure,
                was.area() == null ? area : was.area()));
    }

    /** {@code cut}'s place on a shot of {@code live}, scaled from the frame it was cut on; null when it has none. */
    private static Rect placeOn(FrameCut cut, Size live) {
        if (cut == null || cut.place() == null) return null;
        return onShot(cut.place(), cut.frame(), live);
    }

    /** {@code rect} of a frame of {@code frame} on a shot of {@code live}; as it is when {@code frame} is null. */
    private static Rect onShot(Rect rect, Size frame, Size live) {
        if (frame == null) return rect;
        return Places.scaled(rect, frame, live);
    }

    /**
     * {@code file}'s time and size, empty when it is gone: a file copied with its time kept (an unzip, {@code cp -p})
     * but other pixels mostly has another size, and the kept matches outlive Studio's start.
     */
    private static String modified(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() + "/" + Files.size(file) : "";
        } catch (IOException gone) {
            return "";
        }
    }

    /**
     * Each screen ({@code only}, or every one) with a part found by a query of the UI tree, one line each
     * (2026-11-30, the user's rule): a screen is mapped by pictures, words and spots; the tree may only inform.
     */
    public static List<String> treeFinders(MapShape map, String only) {
        List<String> said = new ArrayList<>();
        map.screens().forEach((constant, screen) -> {
            if (only != null && !only.equals(constant)) return;
            List<String> parts = new ArrayList<>();
            // Inputs first, then readouts, then marks, as a screen lists them.
            for (Class<?> kind : List.of(Input.class, Readout.class, Mark.class)) {
                screen.own().forEach((field, part) -> {
                    if (part.is(kind) && byTree(part)) {
                        parts.add(field + " (" + (kind == Input.class ? part.is(Scrolling.class) ? "area" : "button"
                                : kind == Readout.class ? "readout" : "mark") + ")");
                    }
                });
            }
            if (!parts.isEmpty()) {
                said.add(map.shown(constant) + " is mapped by the UI tree (" + String.join(", ", parts)
                        + "): replace each with a picture, words or a spot.");
            }
        });
        return said;
    }

    /** Whether {@code part} is found by a query of the UI tree, as its calls write it. */
    private static boolean byTree(Expr<?> part) {
        if (part.is(Scrolling.class)) return part.has(SCROLLING_ELEMENT);
        if (part.is(Readout.class)) return part.has(READOUT_CHECKED) || part.has(READOUT_ELEMENT);
        return PartLooks.finder(part).orElse(null) instanceof Finder.Query;
    }

    private static final Ref.Of1<Element, Readout> READOUT_CHECKED = Readout::checked;
    private static final Ref.Of1<Element, Readout> READOUT_ELEMENT = Readout::element;
    private static final Ref.Of2<Scrolling, Element, Scrolling> SCROLLING_ELEMENT = Scrolling::element;

    /**
     * Each screen of an app with a tree ({@code only}, or every one) told by pictures alone, one line each
     * (2026-11-27): the app lays itself out by density, and a density change moves and resizes every picture, so the
     * run loses the screen. Words, an element or a route tell it too and are left alone.
     */
    public static List<String> picturesOnly(MapRules rules, String only) {
        List<String> said = new ArrayList<>();
        for (String constant : rules.map().screens().keySet()) {
            if (only != null && !only.equals(constant)) continue;
            Markers set = rules.markers(constant);
            boolean pictures = !set.shown().isEmpty() || !set.either().isEmpty();
            boolean other = !set.texts().isEmpty() || !set.elements().isEmpty() || !set.picked().isEmpty()
                    || set.route() != null;
            if (pictures && !other) {
                said.add(rules.map().shown(constant) + " is marked by pictures only: a density change loses it; mark it by "
                        + "an element.");
            }
        }
        return said;
    }

    /** {@link #planWarnings(Map, Map, ScreenGraph)} over the bot's {@code Plans} and {@code Goals}; none without them. */
    public static List<String> planWarnings(StudioServices services, ScreenGraph map) {
        PluginValues values = services.pluginValues();
        if (values == null) return List.of();
        Map<String, Plan> plans = new LinkedHashMap<>();
        for (Member member : values.members(SdkValues.PLANS)) {
            values.open(SdkValues.PLANS, member).flatMap(ctx -> ctx.value(Plan.class))
                    .ifPresent(plan -> plans.put(member.name(), plan));
        }
        Map<String, Goal> goals = new LinkedHashMap<>();
        for (Member member : values.members(SdkValues.GOALS)) {
            values.open(SdkValues.GOALS, member).flatMap(ctx -> ctx.value(Goal.class))
                    .ifPresent(goal -> goals.put(member.name(), goal));
        }
        return plans.isEmpty() && goals.isEmpty() ? List.of() : planWarnings(plans, goals, map);
    }

    /**
     * What the bot's goals and plans ask that a run cannot do, one line each (2026-11-08): a goal no action serves, a
     * goal no plan names and no action needs, actions whose {@code .over} go round in a circle, sub-goals nested
     * deeper than {@link Planner#DEEPEST}. An action on an input marked never is no warning: a plan presses it, never
     * holding back only a run exploring alone (2026-12-09). {@code plans} and {@code goals} are the
     * bot's constants as Studio reads them, by reference; {@link StudioPlan} ties them to {@code map} as a run does.
     */
    public static List<String> planWarnings(Map<String, Plan> plans, Map<String, Goal> goals, ScreenGraph map) {
        StudioPlan whole = StudioPlan.of(PlanModel.NO_PLAN, goals, map);
        Set<String> out = new LinkedHashSet<>();
        Set<String> served = new LinkedHashSet<>();
        Set<String> needed = new LinkedHashSet<>();
        whole.map().screens().forEach((screen, held) -> held.actions().forEach((field, action) -> {
            action.serves().forEach(goal -> whole.name(goal).ifPresent(served::add));
            action.goalNeeds().forEach(goal -> whole.name(goal).ifPresent(needed::add));
        }));
        Set<String> planned = new LinkedHashSet<>();
        plans.values().forEach(plan -> plan.tiers().forEach(tier -> tier.goals()
                .forEach(goal -> BotConstants.goalName(goal).ifPresent(planned::add))));
        for (String goal : goals.keySet()) {
            if (!served.contains(goal)) {
                out.add("Goals." + goal + ": no action serves it, so a run cannot meet it: give the action that "
                        + "does it .serves(Goals." + goal + ").");
            }
            if (!planned.contains(goal) && !needed.contains(goal)) {
                out.add("Goals." + goal + ": no plan names it and no action needs it, so no run looks at it.");
            }
        }
        PlanModel.overCycle(whole.map()).ifPresent(out::add);
        for (Plan plan : plans.values()) {
            // Each read resolves its own done-goals: its actions are the ones its goals are served by.
            StudioPlan read = StudioPlan.of(plan, goals, map);
            List<Do> actions = read.map().screens().values().stream().flatMap(s -> s.actions().values().stream())
                    .toList();
            for (Plan.Tier tier : read.plan().tiers()) {
                Map<Goal, Integer> shallow = new IdentityHashMap<>();
                for (Goal goal : tier.goals()) {
                    tooDeep(goal, List.of(goal), actions, shallow).ifPresent(chain -> out.add(String.join(" → ",
                            chain.stream().map(each -> read.name(each).map(n -> "Goals." + n).orElse("a goal"))
                                    .toList()) + ": sub-goals nest deeper than " + Planner.DEEPEST
                            + ", so a run stops there."));
                }
            }
        }
        return List.copyOf(out);
    }

    /**
     * The first chain of goals from {@code path}'s last, each needed by an action that serves the one before, longer
     * than a run follows; {@code actions} resolved as the goals are. {@code shallow} keeps, for each goal searched in
     * vain, the deepest place it was searched from: from there or nearer the top it finds nothing either, so the search
     * goes through each goal at each depth once.
     */
    private static Optional<List<Goal>> tooDeep(Goal goal, List<Goal> path, List<Do> actions,
                                                Map<Goal, Integer> shallow) {
        Integer searched = shallow.get(goal);
        if (searched != null && searched >= path.size()) return Optional.empty();
        for (Do action : actions) {
            if (!action.serves().contains(goal)) continue;
            for (Goal need : action.goalNeeds()) {
                List<Goal> longer = new ArrayList<>(path);
                longer.add(need);
                if (path.size() > Planner.DEEPEST) return Optional.of(longer);
                Optional<List<Goal>> deeper = tooDeep(need, longer, actions, shallow);
                if (deeper.isPresent()) return deeper;
            }
        }
        shallow.merge(goal, path.size(), Math::max);
        return Optional.empty();
    }
}
