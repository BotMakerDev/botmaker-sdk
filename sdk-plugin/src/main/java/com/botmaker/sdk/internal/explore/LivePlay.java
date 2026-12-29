// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.internal.emulator.ReadableSource;
import com.botmaker.sdk.internal.explore.tree.Effect;
import com.botmaker.sdk.internal.explore.tree.Locator;
import com.botmaker.sdk.internal.explore.tree.TreeAnswer;
import com.botmaker.sdk.internal.explore.tree.TreeTells;
import com.botmaker.sdk.internal.launch.LaunchTarget;
import com.botmaker.sdk.internal.launch.Target;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.sdk.internal.web.WebSource;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.shared.web.FormProbe;
import com.botmaker.shared.web.Guard;
import com.botmaker.sdk.internal.params.RunFacts;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.HeldList;
import com.botmaker.sdk.internal.screens.LiveMoves;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.MapWalk.Took;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.PressGate;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.RunReach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Edge;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.sdk.internal.screens.ShadeFit;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.sdk.internal.trace.Say;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * {@link ExploreLoop}'s play on the running bot's game: the map's walk and presses by {@link LiveMoves}, the frame read
 * by the run's {@link Reach}, the readouts into the facts, a round of the plan. A reload hands it the new map and plan
 * ({@link #use}).
 */
public final class LivePlay implements ExploreLoop.Play {

    /** The run property giving <em>Keep exploring</em> a budget in hours; unset, it runs until stopped. */
    public static final String HOURS = "botmaker.explore.hours";

    /**
     * Explores the game with the bot's classes as {@code first} loads them, the game already up, until stopped or
     * past {@code budget}, whose minutes win over {@link #HOURS}: each resume compiles the bot in {@code project} as
     * the next generation and plays it.
     */
    public static ExploreLoop.End explore(Generation first, Path project, Runnable restart, ExploreBudget budget) {
        return explore(first, project, restart, budget, null, List.of(), pending(project));
    }

    /**
     * Explores as {@link #explore(Generation, Path, Runnable, ExploreBudget)} does, {@code settled} handed on with the
     * first stop the run settles: what its start settled already. It goes on from {@code pending} ({@link #pending}),
     * and keeps {@code budget} and {@code discover} (null: a <em>Keep exploring</em> run) in the memory a held fault
     * writes, for a restart started with no arguments to take.
     */
    public static ExploreLoop.End explore(Generation first, Path project, Runnable restart, ExploreBudget budget,
                                          DiscoverArgs discover, List<TreeAnswer> settled,
                                          Optional<ResumeFile> pending) {
        Plan plan = first.plan();
        // A restart goes on in the journal of the run it restarts; any other run begins its own.
        Journal journal = pending.flatMap(file -> Journal.latest(project))
                .orElseGet(() -> Journal.begin(project, System.currentTimeMillis()));
        journal.forgetPage();
        LivePlay play = new LivePlay(walked(budget.onTestAccount()), plan, restart, journal);
        AtomicReference<Generation> current = new AtomicReference<>(first);
        return new ExploreLoop(ScreenMaps.installed(), play, reloading(play, current, project,
                budget.onTestAccount()), guards(first), journal,
                ExploreLoop.Settings.DEFAULT.within(budget.time() != null ? budget.time() : hours())
                        .upTo(budget.screens()).spending(budget.presses(), budget.calls()),
                System::currentTimeMillis).handOn(settled)
                .startedWith(budget, discover).resuming(pending)
                .toward(discover == null ? ExploreGoal.NONE : discover.explores()).run();
    }

    /**
     * The reload of a run {@code play} plays: the bot in {@code project} compiled as the generation after
     * {@code current}, which it becomes. A bot that does not compile, or whose classes throw as they load, is answered
     * as errors, and the generation before serves on. On a {@code testAccount} each map is walked as
     * {@link ScreenGraph#onTestAccount} says.
     */
    static ExploreLoop.Reload reloading(LivePlay play, AtomicReference<Generation> current, Path project,
                                        boolean testAccount) {
        return () -> switch (current.get().next(project, current.get().number() + 1)) {
            case Generation.Ok(Generation next) -> installed(play, current, next, testAccount);
            // No source changed: the generation serving goes on, nothing compiled.
            case Generation.Unchanged() -> new ExploreLoop.Reload.Reloaded(current.get().number(),
                    ScreenMaps.installed(), guards(current.get()), List.of());
            case Generation.Refused(List<String> errors) -> refused(current.get(), errors);
        };
    }

    /** The installed map; on a {@code testAccount}, installed again as {@link ScreenGraph#onTestAccount} says. */
    private static ScreenGraph walked(boolean testAccount) {
        if (testAccount) ScreenMaps.use(ScreenMaps.installed().onTestAccount());
        return ScreenMaps.installed();
    }

    /** {@code next} installed and serving, or why its classes do not load, the one before installed again. */
    private static ExploreLoop.Reload.Reloaded installed(LivePlay play, AtomicReference<Generation> current,
                                                         Generation next, boolean testAccount) {
        Plan plan;
        Guards guards;
        try {
            next.installWhole();
            plan = next.plan();
            guards = guards(next);
        } catch (Throwable e) {
            // Any error of the bot's own initialisers, an AssertionError too: the bot's to fix, never the run's end.
            next.close();
            current.get().install();
            walked(testAccount);
            if (e instanceof RuntimeException stop) ExploreLoop.rethrowStop(stop);
            return refused(current.get(), List.of("The bot compiled, but its classes do not load: " + said(e)));
        }
        // Nothing of a reloaded generation runs now: its loader is let go, not kept for the run's length. The first
        // stays open: the run's entry still holds its holders until the run ends.
        Generation old = current.getAndSet(next);
        if (old.number() > 0) old.close();
        play.use(walked(testAccount), plan);
        return new ExploreLoop.Reload.Reloaded(next.number(), ScreenMaps.installed(), guards, List.of());
    }

    private static ExploreLoop.Reload.Reloaded refused(Generation serving, List<String> errors) {
        return new ExploreLoop.Reload.Reloaded(serving.number(), ScreenMaps.installed(), null, errors);
    }

    /** {@code thrown}'s first cause and the line it was thrown at: {@code IllegalStateException: why (Screens.java:7)}. */
    private static String said(Throwable thrown) {
        Throwable first = thrown;
        while (first.getCause() != null && first.getCause() != first) first = first.getCause();
        StackTraceElement[] trace = first.getStackTrace();
        return first.getClass().getSimpleName() + (first.getMessage() == null ? "" : ": " + first.getMessage())
                + (trace.length == 0 ? "" : " (" + trace[0].getFileName() + ":" + trace[0].getLineNumber() + ")");
    }

    /**
     * The resume file the run in {@code project} starting now goes on from ({@link ResumeFile#pending}), read before
     * the entry takes its arguments, so a restart started with none takes those it kept.
     */
    public static Optional<ResumeFile> pending(Path project) {
        return Journal.latest(project).flatMap(journal -> ResumeFile.pending(journal, why -> Say.warn(why, Map.of())));
    }

    /** A play of {@code map} with no plan, {@code restart} restarting the game: a test's, on a source it set. */
    public static LivePlay over(ScreenGraph map, Runnable restart) {
        return new LivePlay(map, null, restart, null);
    }

    /** The guards with the author's words of {@code generation}'s bot. */
    private static Guards guards(Generation generation) {
        return Guards.with(SdkRun.channel().marks(generation.holders()).guardWords() instanceof List<?> words
                ? words.stream().map(String::valueOf).toList() : List.of());
    }

    /** {@link #HOURS} as a time; null when unset, not a number, or not above zero. */
    static Duration hours() {
        try {
            double hours = Double.parseDouble(System.getProperty(HOURS, "").strip());
            return hours > 0 ? Duration.ofMillis(Math.round(hours * 3_600_000)) : null;
        } catch (NumberFormatException unset) {
            return null;
        }
    }

    /** How many of the tree's nodes a stop carries: a long list's rows would cost more than a look at the frame. */
    static final int ELEMENTS = 40;
    /** How many times a button not shown is looked for before a press of it is judged by the whole frame. */
    private static final int LOOKS = 7;
    private static final long BETWEEN_LOOKS_MS = 500;

    private final Reach reach = new RunReach();
    /** How long the game is left once brought in front in place of a restart. */
    private static final Duration BACK_IN_FRONT = Duration.ofSeconds(3);

    private final Runnable restart;
    /** Where a website's page is written as it is looked at; null: nowhere. */
    private final Journal journal;
    /** When the page was last written to {@link #journal}. */
    private volatile long pageAt;
    private volatile ScreenGraph map;
    private volatile LiveMoves moves;
    /** Asked before each press a walk chose itself; a reload keeps it. */
    private volatile PressGate gate = PressGate.OPEN;
    private volatile Plan plan = Plan.NONE;
    /** The last look's screen, pixels and answer: a screen that did not change is not read by OCR again. */
    private String lookedScreen;
    private int[] lookedPixels;
    private ExploreLoop.Look looked;

    /**
     * Plays {@code map} with {@code plan} (null: none); {@code restart} restarts the game; a website's page goes to
     * {@code journal} (null: nowhere).
     */
    private LivePlay(ScreenGraph map, Plan plan, Runnable restart, Journal journal) {
        this.restart = restart;
        this.journal = journal;
        use(map, plan);
    }

    /** Plays {@code map} with {@code plan}'s goals from now on: a new generation's. Exploring plays no round of it. */
    public void use(ScreenGraph map, Plan plan) {
        this.map = map;
        this.moves = new LiveMoves(map, reach, restart, gate);
        this.plan = plan == null ? Plan.NONE : plan;
    }

    @Override
    public void gated(PressGate gate) {
        this.gate = gate;
        this.moves = new LiveMoves(map, reach, restart, gate);
    }

    @Override
    public Plan plan() {
        return plan;
    }

    @Override
    public ExploreLoop.Look look(String screen) {
        if (screen != null) RunFacts.seen(screen);
        Optional<BufferedImage> frame = reach.look();
        if (frame.isEmpty()) return ExploreLoop.Look.NOTHING;
        showPage(frame.get());
        BufferedImage image = frame.get();
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        synchronized (this) {
            if (looked != null && Objects.equals(screen, lookedScreen) && Arrays.equals(pixels, lookedPixels)) {
                return looked;
            }
        }
        List<Stop.Text> texts = read(reach, image).stream()
                .map(text -> new Stop.Text(text.text(), text.bounds())).toList();
        ExploreLoop.Look read = new ExploreLoop.Look(texts);
        synchronized (this) {
            lookedScreen = screen;
            lookedPixels = pixels;
            looked = read;
        }
        return read;
    }

    @Override
    public ExploreLoop.Shown shown(String screen) {
        Optional<BufferedImage> frame = reach.look();
        return frame.isEmpty() ? ExploreLoop.Shown.NOTHING : shown(reach, mapped(screen), frame.get());
    }

    @Override
    public Map<String, Double> markerLight(String screen, Input pressed) {
        return reach.look().map(frame -> markerLight(reach, map.markers(screen), pressed, frame)).orElse(Map.of());
    }

    /**
     * How light {@code frame} shows what was white in the cut, for each picture of {@code markers} near its place: a
     * dark layer over the screen lowers it, a fade to white does not. {@code pressed}'s own pictures are left out.
     */
    static Map<String, Double> markerLight(Reach reach, Markers markers, Input pressed, BufferedImage frame) {
        Map<String, ImageTemplate> pictures = new LinkedHashMap<>();
        Stream.concat(Stream.of(markers), markers.looks().stream())
                .flatMap(set -> Stream.concat(set.shown().stream(), set.either().stream().flatMap(List::stream)))
                .forEach(picture -> pictures.putIfAbsent(picture.id(), picture));
        if (Input.buttonOf(pressed) instanceof Button button) {
            if (button.picture() != null) pictures.remove(button.picture().id());
            button.looks().forEach(look -> pictures.remove(look.picture().id()));
        }
        List<ImageTemplate> looked = List.copyOf(pictures.values());
        if (looked.isEmpty()) return Map.of();
        List<Optional<Rect>> places = reach.findEachNear(looked, frame);
        Map<String, Double> light = new LinkedHashMap<>();
        for (int i = 0; i < looked.size(); i++) {
            ImageTemplate picture = looked.get(i);
            places.get(i).flatMap(place -> ShadeFit.fit(picture, place, frame))
                    .ifPresent(fit -> light.put(picture.id(), white(fit)));
        }
        return light;
    }

    /** What {@code fit} makes of white, over the channels: 1 for a picture shown as cut. */
    private static double white(ShadeFit.Fit fit) {
        return (fit.gain().red() + fit.gain().green() + fit.gain().blue()
                + fit.offset().red() + fit.offset().green() + fit.offset().blue()) / 3;
    }

    private Optional<MapScreen> mapped(String screen) {
        return screen == null ? Optional.empty() : map.screen(screen);
    }

    /**
     * What {@code frame} shows for a stop: the tree's nodes that read, as {@link #line} says them, at most
     * {@link #ELEMENTS}, none of a tree that says nothing of the screen ({@link TreeTells}); and what {@code mapped}'s
     * readouts show, by the fact each feeds. A readout the bot's own error keeps from reading (an element on a target
     * with no tree, or one the tree finds twice) is left out: it is no stop's to raise, and a throw here would lose the
     * stop being built.
     */
    static ExploreLoop.Shown shown(Reach reach, Optional<MapScreen> mapped, BufferedImage frame) {
        List<String> elements = List.of();
        if (reach.readsTrees()) {
            try {
                elements = reach.treeOn(frame).filter(tree -> TreeTells.tells(tree.nodes()))
                        .map(tree -> tree.nodes().stream().map(LivePlay::line)
                                .filter(line -> !line.isEmpty()).distinct().limit(ELEMENTS).toList()).orElse(List.of());
            } catch (RuntimeException unread) {
                elements = List.of();
            }
            // The tree is then only that window's: the page under it is not in it, and Android's Back closes it.
            String over = reach.windowOverPage();
            if (!over.isEmpty()) {
                List<String> said = new ArrayList<>();
                said.add(over + " has focus over the page: the tree holds only it; Android's Back closes it");
                said.addAll(elements);
                elements = List.copyOf(said);
            }
        }
        Map<String, String> facts = new LinkedHashMap<>();
        mapped.map(MapScreen::readouts).orElse(Map.of()).forEach((field, readout) -> {
            if (readout.element() != null && !reach.readsTrees()) return;
            try {
                reach.readoutOrNone(readout, frame).ifPresent(value -> facts.put(factName(field, readout), value));
            } catch (RuntimeException unread) {
                // Left out, as said above.
            }
        });
        return new ExploreLoop.Shown(elements, facts);
    }

    /** {@code node} as a stop says it, {@code "Settings" tappable (20,900 40x16)}; blank for a node that reads nothing. */
    static String line(UiNode node) {
        String words = !node.text().isBlank() ? node.text().strip() : node.label().strip();
        if (words.isEmpty()) return "";
        Rectangle box = node.bounds();
        return "\"" + words + "\"" + (node.has(Trait.CLICKABLE) ? " tappable" : "")
                + " (" + box.x + "," + box.y + " " + box.width + "x" + box.height + ")";
    }

    /** The fact {@code readout} feeds, {@code Progress.gold}; {@code field}, its own name, when it feeds none it can name. */
    private static String factName(String field, Readout readout) {
        if (readout.fact() == null) return field;
        try {
            Method parameter = ParamsMemory.parameterOf(readout.fact());
            return parameter.getDeclaringClass().getSimpleName() + "." + parameter.getName();
        } catch (RuntimeException | LinkageError unnamed) {
            return field;
        }
    }

    /**
     * {@code frame} as a website's page for the Explore window: the run's browser is its own, headless or not, so the
     * window sees the page only through the journal, which it reads once a second, so no more often than that.
     */
    private void showPage(BufferedImage frame) {
        long now = System.currentTimeMillis();
        if (journal != null && now - pageAt >= 1_000 && WebSource.of(Source.current()).isPresent()) {
            pageAt = now;
            journal.page(frame);
        }
    }

    private static List<TextResult> read(Reach reach, BufferedImage frame) {
        try {
            return reach.read(frame);
        } catch (Reach.TextUnread unread) {
            return List.of();
        }
    }

    @Override
    public Guards.Around around(Input input, Pick pick) {
        return around(reach, input, pick, listOf(input), Foreground::now);
    }

    /** The list of its screen {@code input} is a member of; null for one at its place. */
    private HeldList listOf(Input input) {
        return map.nameOf(input).flatMap(name -> map.screen(name.screen())).flatMap(on -> on.listOf(input))
                .orElse(null);
    }

    /**
     * The text near the places a press of {@code input} lands on, and the tree's nodes it is found at for the field
     * guards. An input with no place found (a key, a button not shown) is judged by all the frame's text, so a price
     * anywhere refuses it; text that could not be read is told as such. A button drawn late is looked for again, as its
     * press would, a member of {@code list} (null: none) along it alone. {@code front} is read last, once the slow
     * reads are over.
     */
    static Guards.Around around(Reach reach, Input input, Pick pick, HeldList list, Supplier<Foreground> front) {
        if (input == null) return new Guards.Around(List.of(), front.get(), List.of());
        Button button = Input.buttonOf(input);
        List<UiNode> at = List.of();
        try {
            BufferedImage frame = null;
            List<Rect> places = List.of();
            for (int looks = 0; looks < LOOKS && (frame == null || button != null && places.isEmpty()); looks++) {
                if (looks > 0) reach.pause(BETWEEN_LOOKS_MS);
                frame = reach.look().orElse(null);
                if (frame == null || button == null) continue;
                at = nodes(reach, button, frame);
                places = places(reach, button, pick, list, frame, at);
            }
            if (frame == null) return Guards.Around.unread(front.get(), List.of());
            return beside(reach, frame, places, at, front);
        } catch (Reach.TextUnread unread) {
            return Guards.Around.unread(front.get(), at);
        }
    }

    @Override
    public Guards.Around around(PressGate.Asked asked) {
        return around(reach, asked, listOf(asked.input()), Foreground::now);
    }

    /**
     * As {@link #around(Reach, Input, Pick, HeldList, Supplier)}, of a press a walk is about to make: read on the
     * frame it is made on and at the place the walk found, never on a later look.
     */
    static Guards.Around around(Reach reach, PressGate.Asked asked, HeldList list, Supplier<Foreground> front) {
        if (asked.input() == null) return new Guards.Around(List.of(), front.get(), List.of());
        if (asked.frame() == null) return Guards.Around.unread(front.get(), List.of());
        Button button = Input.buttonOf(asked.input());
        List<UiNode> at = button == null ? List.of() : nodes(reach, button, asked.frame());
        try {
            return beside(reach, asked.frame(), places(reach, asked, button, list, at), at, front);
        } catch (Reach.TextUnread unread) {
            return Guards.Around.unread(front.get(), at);
        }
    }

    /** Where {@code asked} lands: the place the walk found, else where {@code button} is on the walk's own frame. */
    private static List<Rect> places(Reach reach, PressGate.Asked asked, Button button, HeldList list,
                                     List<UiNode> nodes) {
        if (asked.place() != null) return List.of(asked.place());
        return button == null ? List.of() : places(reach, button, asked.pick(), list, asked.frame(), nodes);
    }

    @Override
    public Optional<Beside> beside(PressGate.Asked asked) {
        return beside(reach, asked, listOf(asked.input()));
    }

    /** The picture {@link #around(Reach, PressGate.Asked, HeldList, Supplier)} would read {@code asked}'s text in. */
    static Optional<Beside> beside(Reach reach, PressGate.Asked asked, HeldList list) {
        Button button = Input.buttonOf(asked.input());
        // Finding words is a read of the text by itself.
        if (asked.frame() == null || button == null || asked.place() == null && button.isWords()) {
            return Optional.empty();
        }
        return Beside.of(asked.frame(), places(reach, asked, button, list, nodes(reach, button, asked.frame())));
    }

    /**
     * The text of {@code frame} near {@code places}, all of it with none. Each place is read closer too: a read of the
     * whole frame misses most labels and prices on coloured buttons ({@link Reach#readClose}).
     *
     * @throws Reach.TextUnread when it could not be read
     */
    private static Guards.Around beside(Reach reach, BufferedImage frame, List<Rect> places, List<UiNode> at,
                                        Supplier<Foreground> front) {
        List<TextResult> text = reach.read(frame);
        List<TextResult> near = places.isEmpty() ? text : places.stream()
                .flatMap(place -> Guards.near(place, text).stream()).distinct().toList();
        List<TextResult> closer = places.stream()
                .flatMap(place -> Guards.near(place, reach.readClose(frame, place)).stream()).distinct().toList();
        return new Guards.Around(near, closer, front.get(), at, Beside.of(frame, places));
    }

    @Override
    public boolean shows(Button button) {
        // A list's member may be out of view: its press scrolls to it.
        return listOf(button) != null || shows(reach, button);
    }

    /** Whether {@code button} is on the frame shown now; true when its text could not be read, for the guards to say. */
    static boolean shows(Reach reach, Button button) {
        try {
            return reach.look().filter(frame -> !places(reach, button, null, frame).isEmpty()).isPresent();
        } catch (Reach.TextUnread unread) {
            return true;
        }
    }

    /** The tree's nodes {@code button}, a tree element, is found at on {@code frame}; none for a picture's button. */
    private static List<UiNode> nodes(Reach reach, Button button, BufferedImage frame) {
        return button.isElement() && reach.readsTrees() ? reach.elements(button.element(), frame) : List.of();
    }

    /** The places {@code pick} (null: the first copy) of {@code button} presses on {@code frame}; none when not found. */
    static List<Rect> places(Reach reach, Button button, Pick pick, BufferedImage frame) {
        return places(reach, button, pick, null, frame, nodes(reach, button, frame));
    }

    /**
     * Where {@code pick} of {@code button} is pressed on {@code frame}: its words, the area its lines are in, or the
     * copy pressed, every one for a pick that presses them all. A tree element is the place of {@code nodes}' first,
     * the nodes found for it, and a member of {@code list} (null: none) is looked for along it, as its press looks:
     * without it, a page's footer link was judged by every price on the page (2026-11-20).
     *
     * @throws Reach.TextUnread when its words could not be read
     */
    private static List<Rect> places(Reach reach, Button button, Pick pick, HeldList list, BufferedImage frame,
                                     List<UiNode> nodes) {
        Pick p = pick == null ? Pick.first() : pick;
        List<Rect> found;
        if (button.isElement() && nodes.isEmpty()) {
            found = List.of();
        } else if (button.isElement() && !button.repeats() && button.place() == null && p.place() == null) {
            found = List.of(ElementMatch.place(nodes.getFirst()));
        } else if (button.isWords()) {
            found = reach.findText(button.caption(), frame).stream().toList();
        } else if (button.linesIn() != null) {
            found = reach.onFrame(button.linesIn(), frame).stream().toList();
        } else if (p.mode() == Pick.Mode.EACH || p.mode() == Pick.Mode.UNTIL_NONE && button.repeats()) {
            found = reach.copies(button, list, p.order(), frame).stream().map(Reach.Seen::place).toList();
        } else {
            found = reach.seen(button, list, p, frame).map(Reach.Seen::place).stream().toList();
        }
        // A place of no size has nothing beside it: not a place at all.
        return found.stream().filter(place -> place.width() > 0 && place.height() > 0).toList();
    }

    @Override
    public Optional<Boolean> scrollOn(String screen, Rect box, boolean across) {
        return scrollOn(reach, mapped(screen), box, across ? Axes.HORIZONTAL : Axes.VERTICAL);
    }

    /**
     * The list in {@code box} scrolled on by one part, its drag starting on no words of the frame and on no input
     * {@code mapped} holds, refused or not. Empty, with nothing done, with no frame, no text read or no such place.
     */
    static Optional<Boolean> scrollOn(Reach reach, Optional<MapScreen> mapped, Rect box, Axes axes) {
        BufferedImage frame = reach.look().orElse(null);
        if (frame == null) return Optional.empty();
        Rect on = clipped(box, frame);
        if (Math.min(on.width(), on.height()) < LIST_PX) return Optional.empty();
        List<Rect> off = new ArrayList<>();
        try {
            reach.read(frame).stream().map(TextResult::bounds).filter(Objects::nonNull).forEach(off::add);
            for (Input input : mapped.map(s -> s.inputs().values()).orElse(List.of())) {
                if (Input.buttonOf(input) instanceof Button button) off.addAll(places(reach, button, null, frame));
            }
        } catch (Reach.TextUnread unread) {
            // What a drag may land on is not known: a price is told by its words.
            return Optional.empty();
        }
        return AreaSurvey.step(reach, frame, on, axes, off).map(AreaSurvey.Step::moved);
    }

    /** The least a list's box measures each way, in pixels: a drag over less may read as a press. */
    private static final int LIST_PX = 80;

    /** {@code box} as far as it lies on {@code frame}. */
    private static Rect clipped(Rect box, BufferedImage frame) {
        int x = Math.max(0, box.x());
        int y = Math.max(0, box.y());
        return new Rect(x, y, Math.max(0, Math.min(frame.getWidth(), box.x() + box.width()) - x),
                Math.max(0, Math.min(frame.getHeight(), box.y() + box.height()) - y));
    }

    @Override
    public Foreground front() {
        return Foreground.now();
    }

    @Override
    public boolean bringBack() {
        return toFront();
    }

    /** Brings the launch target's app in front; false where there is none, or Android started nothing. */
    private static boolean toFront() {
        String target = Foreground.now().target();
        CaptureSource source = Source.current();
        String page = Target.current() instanceof LaunchTarget.EmulatorApp app ? app.page() : null;
        return !target.isEmpty() && source != null && source.base() instanceof EmulatorSource emulator
                && emulator.bringToFront(target, page);
    }

    /** What a run does in place of a restart when the game is never closed: brings it in front, then leaves it a moment. */
    public static void backInFront() {
        toFront();
        Wait.time(BACK_IN_FRONT);
    }

    @Override
    public String keep(String name) {
        Optional<Path> folder = MissFrames.folder();
        Optional<BufferedImage> frame = reach.look();
        // A website's stop on a page no screen matches looks at nothing else: its kept frame is the page shown.
        frame.ifPresent(this::showPage);
        if (folder.isEmpty() || frame.isEmpty()) return "";
        try {
            Path file = Files.createDirectories(folder.get()).resolve(name + ".png");
            ImageIO.write(frame.get(), "png", file.toFile());
            return file.toString();
        } catch (IOException | RuntimeException unsaved) {
            return "";
        }
    }

    @Override
    public String keepWhole(String name) {
        Optional<Path> folder = MissFrames.folder();
        Optional<BufferedImage> page = folder.isEmpty() ? Optional.empty()
                : WebSource.of(Source.current()).flatMap(WebSource::whole);
        if (page.isEmpty()) return keep(name);
        try {
            Path file = Files.createDirectories(folder.get()).resolve(name + ".png");
            ImageIO.write(page.get(), "png", file.toFile());
            return file.toString();
        } catch (IOException | RuntimeException unsaved) {
            return keep(name);
        }
    }

    @Override
    public void idle(Duration time) {
        Wait.time(time);
    }

    @Override
    public void say(ExploreEvent event) {
        switch (event) {
            case ExploreEvent.Stopped(Stop stop, boolean again, long ignored) ->
                    Say.warn((again ? "Stopped again (" : "Stopped (") + stop.kind().displayName() + "): " + stop.missing(),
                            Map.of());
            case ExploreEvent.Refused(String screen, String by, Guards.Kind guard, String why, long ignored) ->
                    Say.info("Refused " + by + " on " + screen + ": " + why, Map.of());
            case ExploreEvent.NewScreen(String screen, String from, String by, long ignored) ->
                    Say.info("New screen: " + screen + (from == null ? "" : ", from " + from + " by " + by), Map.of());
            case ExploreEvent.Reloaded reloaded -> Say.info(reloaded.refused()
                    ? "Resume refused: " + String.join("; ", reloaded.errors())
                    : "Reloaded as generation " + reloaded.generation(), Map.of());
            case ExploreEvent.Parked(String stopId, long ignored) -> Say.info("Parked " + stopId, Map.of());
            case ExploreEvent.Faulted faulted -> Say.warn("Held " + faulted.stopId() + " as a Discover fault: "
                    + faulted.why(), Map.of());
            case ExploreEvent.Fixed(String stopId, String why, long ignored) -> Say.info("Fixed " + stopId + ": " + why, Map.of());
            case ExploreEvent.ReplayLost(String faultId, String why, long ignored) ->
                    Say.warn("Not replayed " + faultId + ": " + why, Map.of());
            case ExploreEvent.Restarted(String faultId, boolean dev, boolean testAccount, long ignored) ->
                    Say.info("Restarted on the rebuilt SDK, replaying " + faultId, Map.of());
            default -> {}
        }
    }

    @Override
    public Optional<String> where() {
        return moves.where();
    }

    @Override
    public String lost() {
        return moves.lost();
    }

    @Override
    public boolean goTo(String screen) {
        return moves.goTo(screen);
    }

    @Override
    public boolean goTo(String screen, Predicate<Edge> refused) {
        return moves.goTo(screen, refused);
    }

    @Override
    public boolean open(Edge edge) {
        return moves.open(edge);
    }

    @Override
    public Took take(Edge edge, long withinMs) {
        return moves.take(edge, withinMs);
    }

    @Override
    public boolean recover() {
        return moves.recover();
    }

    @Override
    public boolean recover(Predicate<Edge> refused) {
        return moves.recover(refused);
    }

    @Override
    public void restart() {
        moves.restart();
    }

    /**
     * The capture's tree, a website's with its path and console errors; an app's with no place, its activity unread.
     * Empty for a game window, which has no tree.
     */
    @Override
    public Optional<Effect.State> state() {
        CaptureSource source = Source.current();
        if (source == null || !(source.base() instanceof ReadableSource readable)) return Optional.empty();
        Optional<WebSource> web = WebSource.of(source);
        // A website's read leaves the tree its last look took for the walk's own next read.
        Optional<UiTree> tree = web.isPresent() ? Optional.of(web.get().treeNow()) : readable.tree();
        if (tree.isEmpty()) return Optional.empty();
        String place = web.flatMap(WebSource::path).orElse("");
        List<String> errors = web.map(WebSource::consoleErrors).orElse(List.of());
        int status = web.map(WebSource::status).orElse(0);
        return Optional.of(new Effect.State(tree.get(), place, List.of(), errors, status));
    }

    @Override
    public List<Guard.Stopped> stopped() {
        return WebSource.of(Source.current()).map(WebSource::stopped).orElse(List.of());
    }

    /** A website's guard, asked of the input's centre; an app's inputs are all free. */
    @Override
    public Optional<String> refusal(Locator.Located input) {
        Rectangle box = input.node().bounds();
        Point centre = new Point(box.x + box.width / 2, box.y + box.height / 2);
        return WebSource.of(Source.current()).flatMap(web -> web.refusal(centre));
    }

    @Override
    public ScreenWalk.Press press(String screen, String field, long withinMs) {
        return moves.press(screen, field, withinMs);
    }

    /** A website loads the address it is at again; an app has none. */
    @Override
    public boolean reopen() {
        return WebSource.of(Source.current()).map(web -> {
            web.path().ifPresent(web::openPath);
            return web.path().isPresent();
        }).orElse(false);
    }

    /** A website's forms, tried through its guard; an app's none. */
    @Override
    public List<FormProbe.Result> forms() {
        return WebSource.of(Source.current()).map(WebSource::forms).orElse(List.of());
    }

    @Override
    public Optional<String> picture(String name, Rectangle box) {
        Optional<Path> folder = MissFrames.folder();
        Optional<BufferedImage> rendered = folder.isEmpty() ? Optional.empty()
                : WebSource.of(Source.current()).flatMap(web -> web.picture(box));
        if (rendered.isEmpty()) return Optional.empty();
        try {
            Path file = Files.createDirectories(folder.get().resolve("inputs")).resolve(name + ".png");
            ImageIO.write(rendered.get(), "png", file.toFile());
            return Optional.of(file.toString());
        } catch (IOException | RuntimeException unsaved) {
            return Optional.empty();
        }
    }
}
