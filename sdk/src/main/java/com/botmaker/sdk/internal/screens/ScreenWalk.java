// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.signin.Typed;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.sdk.internal.plan.Ranks;
import com.botmaker.sdk.internal.plan.Readiness;
import com.botmaker.sdk.internal.plan.SpentWays;
import com.botmaker.sdk.internal.plan.ThenCall;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.sdk.internal.vision.FrameChange;
import com.botmaker.bot.calls.Ending;
import com.botmaker.runlog.api.Level;

import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Walks the bot's screen map on the game: which screen it is on ({@link #where}), and the way to another
 * ({@link #go}), one edge at a time. Each step does the edge's input, then waits for the next screen's marker. An
 * overlay an input opens is a place as a page is: walked to, walked through, and left to what the game shows under it,
 * whatever screen it was made known from. Any other overlay that shows is closed first ({@link #closeOverlays}, which
 * the run's {@code PopupGuard} calls too): one the game opens by itself, and one the walk is neither on nor going to.
 * An overlay the map lacks is cleared once ({@link #uncover}); a step that lands elsewhere is read again and the way
 * planned anew from there.
 * A way back with no input is the game's usual close button when the walk is given one, else, on Android while a popup
 * or a dialog has the focus, the system's own Back, which closes it (2026-11-25). A key comes last (2026-11-28): a way
 * that is a key, and Android's Back on a page, are taken only when no way without one leads on, since Escape asked to
 * quit the game or closed the wrong screen too often (2026-11-03), and Back on an app's first page sent it behind the
 * launcher (2026-11-25). A key that lands off the map ends the walk {@link Outcome#MISSING}.
 *
 * <p>A way on its own presses nothing: the walk waits for the screen after a loading screen or a transition, up to the
 * time that one {@link ScreenGraph#loadMs loads in}, and ends {@link Outcome#STUCK} "stuck loading" when it is still
 * shown then. A game just opened, showing no screen yet, is waited for as long as its start screen loads.
 * A screen only the user answers ({@code Setup.needsYou}) ends the walk there {@link Outcome#NEEDS_YOU}, unless it is
 * the target: nothing is pressed or waited for on it, so whoever walks can ask them.
 *
 * <p>What is not always there decides the answer when no way is open now: one only through an input that comes and
 * goes is {@link Outcome#NOT_NOW}, one only through a locked input {@link Outcome#LOCKED}, and none at all — the map
 * names a picture the game no longer shows — {@link Outcome#MISSING}, the sign the bot needs its Upkeep. Steps that
 * keep landing elsewhere are {@link Outcome#STUCK}: the map may be right and the game slow or in another state.
 *
 * <p>A walk of the assistant's tools, whose map holds a parameter by its name, ends {@link Outcome#RUN_TYPES} at a way
 * through a field typing one ({@link Reach#onlyARunTypes}): only a run of the bot is dealt it, so the tool hands
 * the walk to one (spec {@code 2026-12-06-tool-walks-and-rests-design.md}).
 */
public final class ScreenWalk {

    /** How a walk ended. */
    public enum Outcome {
        ARRIVED, NOT_NOW, LOCKED, NEEDS_YOU, RUN_TYPES, MISSING, STUCK, STOPPED;

        /**
         * The level a run says it at, by who handles it (spec {@code 2026-11-03-run-reports-design.md} §1): the bot's
         * code acts on a closed way ({@code NOT_NOW}, {@code LOCKED}) and on a screen only the user answers
         * ({@code NEEDS_YOU}); the run's recovery rescues a stuck walk; nobody fixes a map that names a picture the
         * game no longer shows ({@code MISSING}) but its Upkeep.
         */
        public Level level() {
            return switch (this) {
                case ARRIVED, STOPPED -> Level.DEBUG;
                case NOT_NOW, LOCKED, NEEDS_YOU, RUN_TYPES -> Level.INFO;
                case STUCK -> Level.WARN;
                case MISSING -> Level.ERROR;
            };
        }
    }

    /** A walk's end: how, the screen it ended on (null when none was known), the screens reached, and why. */
    public record Result(Outcome outcome, String at, List<String> walked, String why) {
        public boolean arrived() {
            return outcome == Outcome.ARRIVED;
        }
    }

    /**
     * How long one step is given for the next screen's marker to show, by a run and by the assistant's walks alike,
     * when that screen says nothing of how long it {@link ScreenGraph#takes takes}: fixed, not the bot's timeouts,
     * since a screen slow to draw is the game's pace, not the bot's.
     */
    public static final long STEP_MS = 10_000;
    /** The least a step into a measured screen is given, however quick it showed when measured. */
    static final long LEAST_STEP_MS = 2_000;
    /** How many popups in a row are closed before a step; more is a loop. */
    static final int MOST_POPUPS = 3;
    /** How many steps may land elsewhere before the walk gives up. */
    static final int MOST_REPLANS = 3;
    /**
     * How many times a walk may come onto one screen: more is a round it goes on for ever. A way back that opens
     * another screen whose way out shows the first again counts each step as arrived (Sword x Staff's Character,
     * Escape asking "Quit the game?", 309 s, 2026-11-03).
     */
    static final int MOST_VISITS = 2;

    private final ScreenGraph graph;
    private final Reach reach;
    private final long stepMs;
    private final Consumer<String> reached;
    private final Button close;
    /** Whether {@link #go} clears an overlay the map lacks: a run's walks do, the assistant's leave it to the user. */
    private final boolean uncovers;
    /** Where what {@link #go} does on sight is kept; null when it does none. */
    private final DoneRecords records;
    /** When every wait of this walk ends, on {@link Reach#nowMs}: {@link Long#MAX_VALUE} for none ({@link #by}). */
    private final long deadline;
    /** The ways {@link #go} may take: every way but those {@link #avoiding} refuses. */
    private final Predicate<ScreenGraph.Edge> allowed;
    /** Asked before each press the walk chose itself: {@link PressGate#OPEN} but for an explore run ({@link #through}). */
    private final PressGate gate;

    /**
     * The overlay the run was on before this walk, left open until the walk leaves it; null for none ({@link
     * #holding}).
     */
    private final String held;
    /** The overlays that stay open as the walk looks: the one it is on and those it goes to ({@link #stay}). */
    private Set<String> keep;

    /** How long a screen of the map is given to show once an overlay's close was pressed: short, a wait timed out. */
    static final long UNCOVER_MS = 2_000;

    /**
     * A walk over {@code graph} by {@code reach}, giving each step {@code stepMs} to show the next screen's marker,
     * and telling {@code reached} each screen it is on by constant, the one it starts on first. A way back with no
     * input clicks the map's own close button ({@link ScreenGraph#close}), while it shows.
     */
    public ScreenWalk(ScreenGraph graph, Reach reach, long stepMs, Consumer<String> reached) {
        this(graph, reach, stepMs, reached, graph.close(), false, null, Long.MAX_VALUE, edge -> true, PressGate.OPEN,
                null);
    }

    private ScreenWalk(ScreenGraph graph, Reach reach, long stepMs, Consumer<String> reached, Button close,
                       boolean uncovers, DoneRecords records, long deadline, Predicate<ScreenGraph.Edge> allowed,
                       PressGate gate, String held) {
        this.graph = graph;
        this.reach = reach;
        this.stepMs = stepMs;
        this.reached = reached == null ? name -> {} : reached;
        this.close = close;
        this.uncovers = uncovers;
        this.records = records;
        this.deadline = deadline;
        this.allowed = allowed;
        this.gate = gate;
        this.held = held != null && opened(held) ? held : null;
        this.keep = this.held == null ? Set.of() : Set.of(this.held);
    }

    /** This walk, {@code overlay} the one the run is on ({@link ScreenMaps#held}), not closed for being in the way. */
    public ScreenWalk holding(Optional<String> overlay) {
        return new ScreenWalk(graph, reach, stepMs, reached, close, uncovers, records, deadline, allowed, gate,
                overlay.orElse(null));
    }

    /** Whether {@code constant} is an overlay an input opens: a place of the map, never closed for only showing. */
    private boolean opened(String constant) {
        return graph.screen(constant).filter(MapScreen::isOverlay).isPresent() && !graph.onlyByItself(constant);
    }

    /** From now on {@code places} stay open while the walk looks (null: none), and every other overlay is closed. */
    private void stay(String... places) {
        keep = Arrays.stream(places).filter(Objects::nonNull).filter(this::opened).collect(Collectors.toSet());
    }

    /** This walk, asking {@code gate} before each press it chose itself, a popup's closing too: an explore run's. */
    public ScreenWalk through(PressGate gate) {
        return new ScreenWalk(graph, reach, stepMs, reached, close, uncovers, records, deadline, allowed, gate, held);
    }

    /**
     * This walk, doing on each screen it comes to what is done {@link Do#onSight on sight} and ready, kept in
     * {@code records}: a run's {@code Navigate}. The assistant's walks and ExploreMap do none.
     */
    public ScreenWalk doing(DoneRecords records) {
        return new ScreenWalk(graph, reach, stepMs, reached, close, uncovers, records, deadline, allowed, gate, held);
    }

    /**
     * This walk, never taking a way {@code refused} names: an unattended explore run's walk keeps off a press nobody
     * watching may make (sign out, buy), as its own presses do. A target only such ways reach is not reached.
     */
    public ScreenWalk avoiding(Predicate<ScreenGraph.Edge> refused) {
        return new ScreenWalk(graph, reach, stepMs, reached, close, uncovers, records, deadline,
                allowed.and(refused.negate()), gate, held);
    }

    /**
     * This walk, clearing once an overlay the map lacks when {@link #go} finds no screen of the map ({@link #uncover},
     * by close buttons only): a run's {@code Navigate}. Without it, such a walk ends {@link Outcome#STUCK}, as the
     * assistant's do while the screen it explores is not mapped yet.
     */
    public ScreenWalk uncovering() {
        return new ScreenWalk(graph, reach, stepMs, reached, close, true, records, deadline, allowed, gate, held);
    }

    /**
     * This walk, every wait of it over by {@code deadlineMs} on {@link Reach#nowMs}, or by its own deadline when that
     * is sooner: ExploreMap's time for one way bounds the way while it runs ({@link MapWalk.Moves#take}). A
     * {@link #go} past it ends {@link Outcome#STUCK}.
     */
    public ScreenWalk by(long deadlineMs) {
        return new ScreenWalk(graph, reach, stepMs, reached, close, uncovers, records, Math.min(deadline, deadlineMs),
                allowed, gate, held);
    }

    /** When a wait of {@code ms} from now ends: then, or at this walk's deadline when that is sooner. */
    private long within(long ms) {
        return Math.min(deadline, reach.nowMs() + ms);
    }

    /**
     * How long {@link #go} is given to {@code target} from {@code near}: twice the time the map's shortest way from it
     * gives its steps ({@link #waitMs}) and the settle of each press done on sight on the way, then a step for each
     * replan and for each popup closed, and the longest load of the map ({@link #longestLoadMs}), on top. Where the game
     * is is not known ({@code near} null or not in the map), or no way leads there: a step for each screen of the map.
     */
    long walkMs(String target, String near) {
        Optional<List<ScreenGraph.Edge>> path = near != null && graph.screens().containsKey(near)
                ? graph.pathTo(near, target, e -> true) : Optional.empty();
        long steps = path.map(edges -> edges.stream()
                        .mapToLong(edge -> waitMs(edge) + onSightOn(edge.to()) * Wait.SETTLE_MS).sum())
                .orElse(stepMs * graph.screens().size());
        return 2 * steps + stepMs * (MOST_REPLANS + MOST_POPUPS) + longestLoadMs();
    }

    /**
     * The longest load of a screen another follows on its own, the start's included. A walk may meet any loading
     * screen, on its way or off it: Sword x Staff's Consent confirm is planned straight to Title, and the game shows
     * Startup loading (600 s) first.
     */
    private long longestLoadMs() {
        return graph.screens().keySet().stream()
                .filter(screen -> graph.start().filter(screen::equals).isPresent() || !graph.followers(screen).isEmpty())
                .mapToLong(graph::loadMs).max().orElse(0L);
    }

    /** How many of {@code constant}'s actions are done on sight: each may be pressed, and settled, as a walk passes. */
    private long onSightOn(String constant) {
        MapScreen screen = graph.screens().get(constant);
        return screen == null || records == null ? 0
                : screen.actions().values().stream().filter(Do::isOnSight).count();
    }

    /** The {@link #place} the game shows now, {@code near}'s neighbours looked for first. */
    public Optional<String> where(String near) {
        return reach.look().flatMap(frame -> placeOn(frame, near));
    }

    /**
     * The first {@link #place} the game shows within {@code ms}, a loader the map lacks waited out: every overlay but
     * the one held is closed.
     */
    public Optional<String> whereWithin(long ms) {
        return shows(ms).flatMap(frame -> placeOn(frame, null));
    }

    /**
     * Where the game is in {@code shown}: on the top overlay an input opens, else on its screen. An overlay that opens
     * {@link ScreenGraph#onlyByItself by itself} is no place: whoever meets it closes it.
     */
    public Optional<String> place(Shown shown) {
        return shown.over().reversed().stream().filter(this::opened).findFirst()
                .or(() -> Optional.ofNullable(shown.base()));
    }

    /** {@link #place} on {@code frame}, its screen looked for only when no overlay is the answer. */
    public Optional<String> placeOn(BufferedImage frame, String near) {
        return place(new Shown(null, over(frame))).or(() -> whereOn(frame, near));
    }

    /**
     * What the game shows now of {@code constant}'s markers, each with its match's score or "—" when not found:
     * {@code "title 0.93, gold —"}; what a stuck walk's warning names of the screen it was last on. Empty when the
     * screen has no picture marker or nothing can be seen.
     */
    public String markersSeen(String constant) {
        if (constant == null) return "";
        try {
            List<ImageTemplate> pictures = graph.markers(constant).pictures();
            if (pictures.isEmpty()) return "";
            Optional<BufferedImage> frame = reach.look();
            if (frame.isEmpty()) return "";
            List<Double> scores = reach.bestScores(pictures, frame.get());
            List<String> each = new ArrayList<>();
            for (int i = 0; i < pictures.size(); i++) {
                each.add(pictures.get(i).id() + " " + (i < scores.size()
                        ? String.format(Locale.ROOT, "%.2f", scores.get(i)) : "—"));
            }
            return String.join(", ", each);
        } catch (RuntimeException e) {
            // The window a walk got stuck on may be gone: the warning goes without its markers, never instead of it.
            return "";
        }
    }

    /**
     * What {@code frame} shows: the screen {@link #whereOn} answers, {@code near} the one last seen or null, and every
     * overlay of the map over it.
     */
    public Shown shown(BufferedImage frame, String near) {
        return new Shown(whereOn(frame, near).orElse(null), over(frame));
    }

    /**
     * The same, on {@code frame}: a look taken already. A screen opened over another (a panel, a dialog) leaves the
     * one under it in view, so of the screens whose markers show, one another shown screen was opened from is not
     * the answer: Info luck over Tavern is Info luck (2026-10-15). That is every screen a way into it is on, and the
     * screens above those in the tree; when ways loop so that every screen shown is under another, the nearest
     * shown is the answer. Of shown screens that neither hides, the one told by more markers wins: its set holds the
     * other's and more (a tab of a window, the window's title and its own), the nearest first between equal sets.
     */
    public Optional<String> whereOn(BufferedImage frame, String near) {
        Set<String> order = new LinkedHashSet<>();
        Set<String> close = new HashSet<>();
        if (near != null && graph.screens().containsKey(near)) {
            order.add(near);
            close.add(near);
            for (ScreenGraph.Edge edge : graph.edges()) {
                if (edge.from().equals(near)) order.add(edge.to());
                if (edge.from().equals(near) || edge.to().equals(near)) {
                    close.add(edge.from());
                    close.add(edge.to());
                }
            }
            for (Optional<String> up = graph.parent(near); up.isPresent() && close.add(up.get()); ) {
                up = graph.parent(up.get());
            }
        }
        order.addAll(graph.screens().keySet());
        List<String> told = order.stream().filter(c -> !graph.screens().get(c).isOverlay()
                && graph.screens().get(c).hasMarker()).toList();
        // The screens one step from where the game was looked for first: every marker of the map is looked for only
        // when none of them shows (the user's call, 2026-10-16: a walk knows where its last input led).
        if (!close.isEmpty()) {
            List<String> nearShown = shown(told.stream().filter(close::contains).toList(), frame);
            Optional<String> nearby = shownTop(nearShown);
            if (nearby.isPresent()) {
                // A screen further off may stand above it, its markers still in view: looked for too.
                List<String> above = told.stream()
                        .filter(c -> !close.contains(c) && standsAbove(c, nearby.get())).toList();
                if (above.isEmpty()) return nearby;
                List<String> both = new ArrayList<>(nearShown);
                both.addAll(shown(above, frame));
                return shownTop(both);
            }
        }
        Optional<String> anywhere = shownTop(shown(told, frame));
        if (anywhere.isPresent()) return anywhere;
        // None shows where its markers were cut: a window of another shape moves the UI pinned to its edges. The
        // screens one step away are looked for over the whole frame, never every screen: that took 11 s a poll.
        Optional<String> moved = close.isEmpty() ? Optional.empty()
                : shownTop(shown(told.stream().filter(close::contains).toList(), frame, false));
        return moved;
    }

    /**
     * Whether {@code over}, shown, would be the answer in place of {@code under}: it is opened over it (from it or a
     * screen opened from it), or its markers hold all of {@code under}'s and more (a tab of a window).
     */
    private boolean standsAbove(String over, String under) {
        Set<String> marks = graph.markers(under).keys();
        Set<String> its = graph.markers(over).keys();
        if (its.size() > marks.size() && its.containsAll(marks)) return true;
        if (overPage(over, under)) return true;
        for (String from : graph.opensFrom(over)) {
            if (from.equals(over)) continue;
            // Parents may lead back to each other (two tabs of a bar, each opened by its own): each climbed once.
            Set<String> climbed = new HashSet<>();
            for (Optional<String> up = Optional.of(from); up.isPresent() && climbed.add(up.get());
                    up = graph.parent(up.get())) {
                if (up.get().equals(under)) return true;
                if (up.get().equals(over)) break;
            }
        }
        return false;
    }

    /**
     * Whether {@code over} is opened over {@code under}, a website's page that its route tells and that is still at it
     * under a dialog: {@code over} is at no route and its markers hold the page's others and more. It is so over
     * whichever page it was met first: nunu.ai's Book a Demo, met over Home, was written again as a new screen over
     * Case Studies (2026-11-21).
     */
    private boolean overPage(String over, String under) {
        String route = graph.markers(under).route();
        if (route == null || graph.markers(over).route() != null) return false;
        Set<String> rest = new HashSet<>(graph.markers(under).keys());
        rest.remove("route " + route);
        Set<String> its = graph.markers(over).keys();
        return its.size() > rest.size() && its.containsAll(rest);
    }

    /** Of {@code shown}, the screen nothing else shown hides, as {@link #whereOn} picks it. */
    private Optional<String> shownTop(List<String> shown) {
        Set<String> under = new HashSet<>();
        for (String c : shown) {
            for (String page : shown) if (overPage(c, page)) under.add(page);
            for (String from : graph.opensFrom(c)) {
                if (from.equals(c)) continue;
                for (Optional<String> up = Optional.of(from); up.isPresent() && under.add(up.get()); ) {
                    up = graph.parent(up.get());
                }
            }
        }
        // Ranked by markers only among the screens nothing shown hides; the loop's fallback keeps the nearest first.
        return shown.stream().filter(c -> !under.contains(c))
                .min(Comparator.comparingInt((String c) -> -graph.markers(c).size()))
                .or(() -> shown.stream().findFirst());
    }

    /**
     * Walks to {@code target} from where the game is, {@code near} the screen it was last seen on, or null. An overlay
     * in the way that will not close ends it {@link Outcome#STUCK}; an overlay the map lacks is cleared once
     * ({@link #uncover}), and the walk's answer says so. The walk has one deadline, {@link #walkMs}: past it, or past
     * this walk's own ({@link #by}), it ends {@link Outcome#STUCK}, and no wait of it outlasts it.
     */
    public Result go(String target, String near) {
        return by(reach.nowMs() + walkMs(target, near)).walk(target, near);
    }

    /**
     * Takes {@code edge} itself, the game on its {@code from}, and no other way: closes the other overlays shown,
     * does its
     * input (a way back with none, the usual close button; one on its own, nothing) and waits a step for it to arrive.
     * {@link Outcome#ARRIVED} when it did, at {@code to}; else {@link Outcome#MISSING} for an input not on the screen
     * and {@link Outcome#STUCK} for one that led nowhere in time, each at the screen the game shows after (null: none).
     */
    public Result take(ScreenGraph.Edge edge) {
        stay(edge.from(), edge.to());
        try {
            Optional<Result> runTypes = runTypes(edge, edge.from(), List.of());
            if (runTypes.isPresent()) return runTypes.get();
            // A field typing a parameter with no value, or a secret no door would type, is a closed way, not a map
            // naming a picture the game no longer shows; told before anything is looked at or closed.
            if (Input.buttonOf(edge.via()) instanceof Button field && ParamTyping.typesParameter(field)
                    && !ParamTyping.typeable(field)) {
                return new Result(Outcome.NOT_NOW, edge.from(), List.of(), edge.label() + " types nothing now: "
                        + ParamTyping.unready(field).orElse("no door types its secret") + ".");
            }
            Optional<BufferedImage> frame = closeOthers(reach.look());
            if (frame.isEmpty()) return new Result(Outcome.STUCK, null, List.of(), "The game shows no frame.");
            UnknownPages.pressing(edge.from(), null);
            if (!perform(edge, frame.get())) {
                return new Result(Outcome.MISSING, edge.from(), List.of(), edge.label() + " is not on "
                        + graph.shown(edge.from()) + (edge.via() == null && close == null && !reach.hasSystemBack()
                        ? ": no close button is "
                        + "mapped for a way back with none." : "."));
            }
            UnknownPages.pressing(edge.from(), edge.field().orElse(null));
            if (arrives(edge, frame.get())) {
                reached.accept(edge.to());
                return new Result(Outcome.ARRIVED, edge.to(), List.of(edge.to()), "On " + graph.shown(edge.to()) + ".");
            }
            return new Result(Outcome.STUCK, where(edge.from()).orElse(null), List.of(), reach.frozen().orElse(null));
        } catch (Stayed stayed) {
            return new Result(Outcome.STUCK, edge.from(), List.of(), stayed.getMessage());
        }
    }

    private Result walk(String target, String near) {
        Optional<MapScreen> goal = graph.screen(target);
        if (goal.isEmpty()) {
            return new Result(Outcome.MISSING, near, List.of(), target + " is not in the bot's screen map.");
        }
        if (graph.onlyByItself(target)) {
            return new Result(Outcome.NOT_NOW, near, List.of(), graph.shown(target) + " opens by itself: no input "
                    + "of the map opens it, so no walk leads to it.");
        }
        Trail trail = new Trail(near);
        if (held != null) trail.at = held;
        try {
            return walk(target, trail);
        } catch (Stayed stayed) {
            return new Result(Outcome.STUCK, trail.at, trail.walked, stayed.getMessage());
        }
    }

    /**
     * Where a walk is: the place it was last known on (null: none), the page last seen, under the overlay it may be on,
     * and the places it reached.
     */
    private final class Trail {
        private String at;
        private String page;
        private final List<String> walked = new ArrayList<>();

        Trail(String at) {
            on(at);
        }

        void on(String place) {
            at = place;
            if (place != null && !opened(place)) page = place;
        }

        /** The screen a look starts from. */
        String near() {
            return page == null ? at : page;
        }
    }

    private Result walk(String target, Trail trail) {
        List<String> walked = trail.walked;
        Set<ScreenGraph.Edge> missed = new HashSet<>();     // its picture was not on the screen
        Set<ScreenGraph.Edge> strayed = new HashSet<>();    // done, and the game showed another screen
        Set<ScreenGraph.Edge> retried = new HashSet<>();    // done once already, its screen not shown
        Set<ScreenGraph.Edge> spent = new HashSet<>();      // through an input done once, that may not be done twice
        Map<String, Integer> visits = new HashMap<>();      // times the walk came onto each screen
        Set<String> opened = new HashSet<>();               // website screens whose example was opened
        String told = null;        // the screen the walk last said it is on
        String unmarked = null;    // a screen reached that has no marker to tell it by
        String left = null;        // the screen the step to it was done on
        String uncovered = null;   // what cleared an overlay the map lacks, said once arrived
        String keyedFrom = null;   // the key the last step pressed, and on what screen; null for a press
        boolean lookedAgain = false;
        boolean waited = false;    // for a game still opening, once
        String lead = null;        // where the last step's input leads
        String drawing = null;     // the screen a press left whose way did not arrive in its time, its load not waited
        // Each step that misses may be tried once more before it counts as landing elsewhere.
        int most = graph.screens().size() * 2 + MOST_REPLANS * 2 + 1;
        for (int step = 0; step < most; step++) {
            if (Thread.currentThread().isInterrupted()) return new Result(Outcome.STOPPED, trail.at, walked, "Stopped.");
            stay(target, trail.at, lead);
            Optional<BufferedImage> frame = closeOthers(reach.look());
            if (frame.isEmpty()) return new Result(Outcome.STUCK, trail.at, walked, "The screen could not be captured.");
            Optional<String> frozen = reach.frozen();
            if (frozen.isPresent()) return new Result(Outcome.STUCK, trail.at, walked, frozen.get());
            Optional<String> here = placeOn(frame.get(), trail.near());
            // A screen with no marker, just reached, is where the game is while the one it was opened from shows
            // under it, or none shows.
            if (unmarked != null && (here.isEmpty() || here.get().equals(left))) here = Optional.of(unmarked);
            unmarked = null;
            if (here.isEmpty() && drawing != null) {
                // A press whose screen did not show in a step's time, and nothing of the map shows: the game may still
                // be drawing (black for 20 s after Sword x Staff's Consent on a slow renderer, 2026-12-07). Waited
                // for, up to the time the screen it left loads in, before anything is pressed to uncover it.
                Optional<BufferedImage> loaded = shows(graph.loadMs(drawing));
                if (loaded.isPresent()) {
                    frame = loaded;
                    here = placeOn(loaded.get(), trail.near());
                }
            }
            drawing = null;     // said of the look right after the press only
            if (here.isEmpty() && uncovers && uncovered == null) {
                if (!lookedAgain) {
                    // A frame caught mid-transition shows no screen either: one more look before pressing anything.
                    lookedAgain = true;
                    reach.pause(Wait.POLL_MS);    // the loop's top ends it on a stop or a frozen game
                    continue;
                }
                switch (keyedFrom == null ? uncover(frame.get(), trail.at, reach.lastPress())
                        : tappedAway(frame.get(), trail.at)) {
                    case Cover.Uncovered cleared -> {
                        uncovered = covered(trail.at, cleared);
                        continue;    // planned from a fresh look: this one is the covered frame
                    }
                    case Cover.Left(String why) -> throw Ending.fail(why);
                    case Cover.Clear() -> {
                        // Asked of a fresh look: it may have waited for the game to load.
                        Optional<BufferedImage> now = closeOthers(reach.look());
                        if (now.isPresent()) {
                            frame = now;
                            here = placeOn(now.get(), trail.near());
                        }
                    }
                }
            }
            if (here.isEmpty() && trail.at == null && !waited && graph.start().isPresent()) {
                // A game just opened shows nothing of the map until it draws, nothing to clear: waited for, up to its
                // start screen's load, once nothing else brought a screen of the map back.
                waited = true;
                Optional<BufferedImage> loaded = shows(graph.loadMs(graph.start().get()));
                if (loaded.isPresent()) {
                    frame = loaded;
                    here = placeOn(loaded.get(), null);
                }
            }
            if (here.isEmpty() && keyedFrom != null) {
                // A key is the walk's last resort: one that lands off the map is the map's gap, said where it landed.
                // What it brought up may ask to quit: the run's next walk presses no Back on it.
                if (uncovers) ScreenMaps.spendBack();
                String front = reach.inFront();
                return new Result(Outcome.MISSING, trail.at, walked, keyedFrom + " left the bot's map"
                        + (front.isEmpty() ? "" : ": " + front + " is in front") + ". Map where it lands, or map "
                        + "a button for that way.");
            }
            if (here.isEmpty()) {
                return new Result(Outcome.STUCK, trail.at, walked, reach.frozen().orElse("The game shows no screen of the "
                        + "bot's map" + (trail.at == null ? "." : "; it was last on " + graph.shown(trail.at) + ".")));
            }
            trail.on(here.get());
            if (!trail.at.equals(told)) {
                if (visits.merge(trail.at, 1, Integer::sum) > MOST_VISITS) {
                    return new Result(Outcome.STUCK, trail.at, walked, "Going round: " + walked.stream()
                            .map(graph::shown).collect(Collectors.joining(", ")) + "; a way here leads elsewhere "
                            + "than the map says.");
                }
                // The screen it starts on is told too, so whoever shows where the run is knows from the first step.
                if (told != null) walked.add(trail.at);
                reached.accept(trail.at);
                told = trail.at;
                if (onSight(trail.at)) {
                    // Read again from a fresh look, as it may have left the screen; one with no marker stays known.
                    if (!graph.markers(trail.at).any()) unmarked = trail.at;
                    continue;
                }
            }
            // A tab of the target is the target too: the game shows it, one of its tabs picked.
            if (trail.at.equals(target) || graph.tabOf(trail.at, target)) {
                return new Result(Outcome.ARRIVED, trail.at, walked, "On " + graph.shown(trail.at) + "."
                        + (uncovered == null ? "" : " " + uncovered));
            }
            // Only the user answers it (2026-11-30: waited past as a loading screen, they were never asked).
            if (graph.screen(trail.at).map(screen -> screen.setup().needsYou()).isPresent()) {
                return new Result(Outcome.NEEDS_YOU, trail.at, walked, graph.shown(trail.at) + " needs you before "
                        + graph.shown(target) + " can show.");
            }
            // Read after the arrival: a last step that got there just past the deadline still arrived.
            if (reach.nowMs() >= deadline) {
                return new Result(Outcome.STUCK, trail.at, walked, "Not on " + graph.shown(target) + " in the walk's time; "
                        + "last on " + graph.shown(trail.at) + ". Its ways took longer than the map says they take.");
            }
            String from = trail.at;
            BufferedImage seen = frame.get();
            String below = opened(from) ? below(from, seen, trail.page) : null;
            Predicate<ScreenGraph.Edge> tried = edge -> !missed.contains(edge) && !strayed.contains(edge)
                    && !spent.contains(edge) && allowed.test(edge);
            Predicate<ScreenGraph.Edge> known = tried.and(this::keyless);
            // A key, or the platform's Back on a page, only when no way without one leads there (2026-11-28, the
            // user's call: the old no-key rule came from a game whose Escape quit it).
            Predicate<ScreenGraph.Edge> keyed = tried.and(this::pressable);
            // Round an input marked never first, as the planner does: it is walked only when no way goes round it
            // (2026-12-09, never holds back only a run exploring alone).
            Predicate<ScreenGraph.Edge> round = edge -> edge.via() == null
                    || !(graph.verdict(edge.via()) instanceof Verdict.Never);
            Optional<List<ScreenGraph.Edge>> path = graph.pathTo(from, target, below,
                            known.and(round).and(edge -> open(edge, from, seen, false)))
                    .or(() -> graph.pathTo(from, target, below, known.and(edge -> open(edge, from, seen, false))))
                    .or(() -> graph.pathTo(from, target, below, known.and(edge -> open(edge, from, seen, true))))
                    .or(() -> graph.pathTo(from, target, below, keyed.and(edge -> open(edge, from, seen, true))));
            // A website's page two presses away or more is opened by its address: one load, no slower than one press.
            // A dialog has no route, so it is pressed to; once only, so a page that shows another screen is pressed to.
            // Presses only: what the site does on its own between them (a page loading) costs no press.
            if (reach.isWeb() && path.map(p -> p.stream().filter(edge -> !edge.onItsOwn()).count() >= 2).orElse(true)
                    && graph.markers(target).route() != null
                    && !opened.contains(target)) {
                Optional<String> own = graph.screen(target).map(s -> s.setup().examples())
                        .filter(e -> !e.isEmpty()).map(List::getFirst);
                if (own.isPresent()) {
                    opened.add(target);
                    if (reach.openPath(own.get())) {
                        Say.info("Opened " + graph.shown(target) + " by its address " + own.get() + ".",
                                Map.of("screen", target, "path", own.get()));
                        continue;
                    }
                }
            }
            if (path.isEmpty()) {
                // On a website a page is opened by its address: the target's example, else one of a screen it is
                // reached from, then the rest walked. Each once, so a page that shows another screen is not looped.
                Optional<String> page = examplePage(target, known, opened);
                if (page.isPresent() && reach.openPath(page.get())) {
                    Say.info("Opened " + page.get() + " by its address, on the way to " + graph.shown(target) + ".",
                            Map.of("screen", target, "path", page.get()));
                    continue;
                }
                return blocked(from, target, below, missed, strayed, spent, walked);
            }
            ScreenGraph.Edge next = path.get().getFirst();
            // Closed, an overlay shows what it covers, not always the screen it was made known from.
            boolean closing = next.back() && opened(from);
            ScreenGraph.Edge taken = closing && below != null && graph.backLandsOn(from).isEmpty()
                    ? next.landing(below) : next;
            lead = taken.to();
            stay(target, from, lead);
            Optional<Result> runTypes = runTypes(next, from, walked);
            if (runTypes.isPresent()) return runTypes.get();
            keyedFrom = byKey(next) ? (next.via() == null ? "Back" : next.label()) + " on " + graph.shown(from) : null;
            if (!(closing ? leave(next, seen) : perform(next, seen))) {
                keyedFrom = null;
                missed.add(next);    // another way, or why none
                continue;
            }
            long waitEnds = within(waitMs(taken));
            if (arrives(taken, seen)) {
                // The key landed on the map: a blank look after it is the screen drawing, not the key leaving.
                keyedFrom = null;
                // Read again from the next look: a way back may land on another screen than the map's parent.
                trail.on(taken.to());
                // A tab whose button has no Selected look yet is as unmarked: nothing tells it either.
                if (!graph.markers(trail.at).any()) {
                    unmarked = trail.at;
                    left = from;
                }
                continue;
            }
            // Nothing followed a loading screen or a transition in its time: the server or the connection, not the map.
            // A loading screen with no marker is where the game still is while no screen of the map shows.
            boolean marked = graph.markers(from).any();
            boolean stillLoading = next.onItsOwn() && reach.look().map(f -> placeOn(f, from))
                    .filter(on -> on.isEmpty() && !marked || on.filter(from::equals).isPresent()).isPresent();
            // Back on the loading screen before its time ran out: a screen that showed meanwhile ended the wait (Sword
            // x Staff's Consent after its download, then its restart onto the loading screen, 2026-12-07). Waited for
            // again from there; stuck only once a whole wait went by.
            if (stillLoading && reach.nowMs() < waitEnds) {
                Say.info("Back on " + graph.shown(from) + " before " + graph.shown(taken.to())
                        + " showed: waiting again.", Map.of("screen", from));
                continue;
            }
            if (stillLoading) {
                return new Result(Outcome.STUCK, from, walked, "Stuck loading on " + graph.shown(from) + ": "
                        + graph.shown(taken.to()) + " did not show in " + graph.loadMs(from) / 1000 + " s.");
            }
            // Planned once more from a fresh look before it counts as landing elsewhere: a click lost to lag, or one
            // the game took to pan its view (Firestone's Town, its first Tavern click after a start, 2026-10-17).
            if (mayRepeat(next.via())) {
                if (retried.add(next)) {
                    if (keyedFrom == null) drawing = from;    // a key that lands off the map is said at once
                    continue;
                }
            } else {
                // Waited for once more instead, and no other way through the same input does it again.
                graph.edges().stream().filter(edge -> edge.from().equals(next.from())
                        && Objects.equals(edge.via(), next.via()) && Objects.equals(edge.pick(), next.pick()))
                        .forEach(spent::add);
                // From a screen with no marker, the one under it shows all along: only the step's own screen tells.
                if (marked ? leaves(from, waitMs(taken)) : arrives(taken, seen)) continue;
                drawing = from;
            }
            strayed.add(next);
            if (strayed.size() > MOST_REPLANS) {
                return new Result(Outcome.STUCK, trail.at, walked, graph.shown(taken.to()) + " did not show after "
                        + next.label() + " on " + graph.shown(from) + "; " + strayed.size() + " steps landed elsewhere.");
            }
        }
        return new Result(Outcome.STUCK, trail.at, walked, "No way to " + graph.shown(target) + " in " + most + " steps.");
    }

    /**
     * Does what {@code at}, the screen the game shows, does on sight and is ready, as {@link #go} does on each screen it
     * comes to: a plan's idle looking at the game. Nothing without {@link #doing} records. True when any was done.
     */
    public boolean doOnSight(String at) {
        stay(at);
        return onSight(at);
    }

    /**
     * {@link #doOnSight}, once the game held still, at most {@link Wait#SETTLE_MS}: a screen just come draws its buttons
     * after its markers (Google services after a sign-in, looked at as it came, had nothing to press: the run ended
     * with the page unanswered, 2026-12-16).
     */
    public boolean doOnSightSettled(String at) {
        stay(at);
        Wait.settled(reach, null, 0, reach.nowMs() + Wait.SETTLE_MS);
        return onSight(at);
    }

    /**
     * Does what {@code at} does on sight and is ready, in the order declared, each on a fresh look with other
     * overlays closed:
     * only what shows now is pressed, its strip not scrolled and nothing waited for, and once one has left the screen
     * the rest are not looked for. An input another screen holds, or one only a body can type in, is not done. True
     * when any was done, so the walk looks again.
     */
    private boolean onSight(String at) {
        MapScreen screen = graph.screens().get(at);
        if (records == null || screen == null) return false;
        boolean marked = graph.markers(at).any();
        boolean any = false;
        for (Map.Entry<String, Do> field : screen.actions().entrySet()) {
            Do action = field.getValue();
            if (!action.isOnSight()) continue;
            // As a press takes it: what its strip or tree says of it counts.
            Optional<Do.Way> way = action.ranked() == null ? Optional.empty()
                    : reach.look().flatMap(f -> rankedShown(screen, action, f));
            Optional<Input> chosen = action.ranked() == null ? Optional.of(action.input()) : way.map(Do.Way::input);
            Optional<Input> held = chosen.flatMap(c -> graph.keyOn(at, c)).flatMap(screen::effective);
            if (held.isEmpty() || Input.buttonOf(held.get()) instanceof Button typed && typed.isTyped()) continue;
            Input input = held.get();
            String key = DoneRecords.key(at, field.getKey());
            if (!Readiness.ready(action, input, records.last(key), records.clock())) continue;
            if (Thread.currentThread().isInterrupted()) break;
            Optional<BufferedImage> frame = closeOthers(reach.look());
            // A screen with no marker cannot be told again: what was done is taken to have left it there.
            if (frame.isEmpty() || any && marked && placeOn(frame.get(), at).filter(at::equals).isEmpty()) break;
            Strip strip = screen.stripOf(input).orElse(null);
            if (Input.buttonOf(input) instanceof Button button
                    && reach.seen(button, strip, null, frame.get()).isEmpty()) continue;
            // Its own method may walk here again, and a flow pressing it walked here to: it is not done twice.
            if (!records.start(action)) continue;
            try {
                // A press by text ranks its rows, and may ask, as a plan's press of it does.
                boolean pressed = action.saying() != null
                        ? pressFirstSaying(at, action).result() == Pressed.Result.DONE
                        : reach.perform(input, strip, areaOf(screen, input), null, frame.get());
                if (!pressed) continue;
                any = true;
                way.ifPresent(w -> SpentWays.pressed(w.constant()));
                // Kept before the wait where nothing is to be asked after it (no check, no call): a stop then loses no
                // press. One with a call is kept after it, as its end says.
                boolean asked = action.checks() != null || action.then() != null || action.answers()
                        || action.answersUnmet() || action.spends();
                if (!asked) records.done(key, true);
                Wait.settled(reach, frame.get(), Reach.CLICK_SETTLE_MS, within(Wait.SETTLE_MS));
                // Its words answered, the input is pressed once more where it was, on a fresh look: only when the
                // game shows this screen and the button still, since the answering bot used the game meanwhile.
                ThenCall.Answering answering = ThenCall.Answering.of(reach::look, () -> reach.look()
                        .filter(again -> !marked || placeOn(again, at).filter(at::equals).isPresent())
                        .filter(again -> !(Input.buttonOf(input) instanceof Button button)
                                || reach.seen(button, strip, null, again).isPresent())
                        .map(again -> reach.perform(input, strip, areaOf(screen, input), null, again))
                        .orElse(false), at);
                Optional<ThenCall.Failure> failed = ThenCall.failed(action, answering);
                if (failed.isEmpty()) {
                    if (asked) records.pressed(key, action, true);
                } else if (!failed.get().waySpent()) {
                    records.done(key, false);
                }
                Debug.log("Done on sight: " + graph.shown(at) + "'s " + field.getKey() + ".");
            } finally {
                records.finish(action);
            }
        }
        return any;
    }

    /** The most presses of one {@link Pick#untilNone}: a button that never runs out is no loop to run for ever. */
    static final int MOST_PRESSES = 50;

    /**
     * A press's end: what came of it, the screen the game showed after (null when none), the presses, why, and
     * {@code state} the look its button showed, the one that kept it from being pressed or the last it was pressed in;
     * {@link State#NORMAL} when it had no other, or when the press read none (a pick of each copy, a list's member).
     */
    public record Press(Pressed.Result result, String at, int times, String why, ButtonState state) {

        public Press {
            state = state == null ? State.NORMAL : state;
        }

        public Press(Pressed.Result result, String at, int times, String why) {
            this(result, at, times, why, State.NORMAL);
        }
    }

    /**
     * Presses the field {@code field} of {@code constant}, the screen the game is on ({@code Navigate.press} walks
     * there first): a key pressed, a strip scrolled once, a button scrolled to along its strip and clicked on the copy
     * {@code pick} names (null: the first), every overlay but {@code constant} closed before each look. Then it
     * waits for where the map says the
     * input leads, its copy and its look matching (an overlay it leads to stays open); with
     * nowhere to go, it waits for the game to settle ({@link Wait#settled}), and reads where the game is. A press that
     * leaves the game on its screen though the map says it leads away is pressed once more: a click lost to lag.
     *
     * <p>{@link Pick#untilNone} presses again while the game stays on {@code constant}, until the button is gone or
     * looks disabled, at most {@link #MOST_PRESSES} times, and is {@link Pressed.Result#NOT_NOW} when that, the walk's
     * time or a stop ended it first; {@link Pick#until} presses until the button shows the look asked, at most once
     * round its looks. A button not in view yet is waited for a step's time before its first
     * press, one the last press brings up late. Nothing is pressed of an input that is locked, never done,
     * or whose method says it is not there now.
     */
    public Press press(String constant, String field, Pick pick) {
        return press(constant, field, pick, null);
    }

    /**
     * {@link #press(String, String, Pick)}, a text field typing {@code typed} in place of its own text: the body's
     * ({@code Navigate.type}). A field whose text only a body gives is not pressed without it, nor is anything but a
     * field given one.
     */
    public Press press(String constant, String field, Pick pick, Words typed) {
        return press(constant, PartKey.own(field), pick, typed);
    }

    /** {@link #press(String, String, Pick, Words)} of the part {@code field}: its own field, or one of its groups'. */
    public Press press(String constant, PartKey field, Pick pick) {
        return press(constant, field, pick, null);
    }

    /** {@link #press(String, String, Pick, Words)} of the part {@code field}: its own field, or one of its groups'. */
    public Press press(String constant, PartKey field, Pick pick, Words typed) {
        return press(constant, field, pick, typed, false);
    }

    /**
     * {@link #press(String, String, Pick)} of an action a plan chose for a goal it serves: an input marked never is
     * pressed too, since never holds back only a run exploring alone and the plan is its user's choice (2026-12-09,
     * the user's call).
     */
    public Press pressChosen(String constant, String field) {
        return press(constant, PartKey.own(field), null, null, true);
    }

    /**
     * {@link #pressChosen} of a {@link Do#pressFirst ranked} action on {@code constant}, the game showing it: the first
     * of its ways, in the order its parameter gives now, whose input the screen shows. {@code ABSENT} when none shows.
     */
    public Press pressFirst(String constant, Do action) {
        MapScreen screen = graph.screens().get(constant);
        String name = graph.shown(constant);
        if (screen == null) return new Press(Pressed.Result.ABSENT, constant, 0, name + " is not in the map.");
        stay(constant);
        Optional<BufferedImage> frame = closeOthers(reach.look());
        if (frame.isEmpty()) return new Press(Pressed.Result.ABSENT, constant, 0, "The screen could not be captured.");
        Optional<Do.Way> way = rankedShown(screen, action, frame.get());
        if (way.isEmpty()) {
            return new Press(Pressed.Result.ABSENT, constant, 0, name + " shows none of the ways its order ranks: "
                    + Ranks.before(SpentWays.unspent(reach.valueOf(action.ranked().order())), action.ranked()).stream()
                    .map(w -> w.constant().name()).toList() + ".");
        }
        String field = screen.fieldOf(way.get().input()).orElseThrow();
        Debug.log(name + " shows " + way.get().constant().name() + " first of the ways its order ranks: " + field
                + " pressed.");
        Press press = pressChosen(constant, field);
        // One that led elsewhere than the map says was pressed too: the words it brings are of this way.
        if (press.result() == Pressed.Result.DONE || press.result() == Pressed.Result.LEFT) {
            SpentWays.pressed(way.get().constant());
        }
        return press;
    }

    /**
     * {@link #pressChosen} of a {@link Do#pressFirstSaying ranked press by text} on {@code constant}, the game showing
     * it: the row whose words come first in its parameter's list. None matching, or the list empty, its user ranks the
     * rows read, the answer is kept in the parameter and its first pressed. {@code ABSENT} when no row shows.
     *
     * @throws java.util.concurrent.CancellationException when its user cancels the question: the run ends
     */
    public Press pressFirstSaying(String constant, Do action) {
        MapScreen screen = graph.screens().get(constant);
        String name = graph.shown(constant);
        if (screen == null) return new Press(Pressed.Result.ABSENT, constant, 0, name + " is not in the map.");
        Optional<String> field = screen.fieldOf(action.input());
        Optional<Input> rows = field.flatMap(f -> screen.effective(PartKey.own(f)));
        if (rows.isEmpty()) return new Press(Pressed.Result.ABSENT, constant, 0, name + " has no such rows.");
        String named = name + "'s " + field.get();
        if (!(Input.buttonOf(rows.get()) instanceof Button button) || !button.repeats()
                || screen.stripOf(rows.get()).isPresent()) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, named + " is no repeated button off a strip: its rows"
                    + " cannot be read.");
        }
        stay(constant);
        Optional<BufferedImage> frame = closeOthers(reach.look());
        if (frame.isEmpty()) return new Press(Pressed.Result.ABSENT, constant, 0, "The screen could not be captured.");
        List<String> words;
        try {
            words = reach.rowWords(button, frame.get());
        } catch (Reach.TextUnread unread) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, named + "'s words could not be read.");
        }
        List<String> choices = RowWords.choices(words);
        if (choices.isEmpty()) {
            return new Press(Pressed.Result.ABSENT, constant, 0, named + " shows no row with words.");
        }
        reach.learnRows(action.saying().order(), choices);
        Object order = reach.valueOf(action.saying().order());
        OptionalInt row = RowWords.first(order instanceof List<?> list ? list : List.of(), words);
        if (row.isEmpty()) {
            // Asked once: the answer is the parameter's from now on, so the next run finds its first row itself.
            List<String> ranked;
            try {
                ranked = reach.askOrder(name + ": which of these first?", choices);
            } catch (CancellationException cancelled) {
                // Cancel is the user's no: the run ends, never recovers into the same question.
                reach.stop(named + ": the question which row first was cancelled.");
                return new Press(Pressed.Result.NOT_NOW, constant, 0, named + ": the question was cancelled.");
            }
            try {
                reach.keepOrder(action.saying().order(), ranked);
            } catch (IllegalArgumentException notDuringRun) {
                Say.warn(named + ": the answer is used now only, and asked again next run: "
                        + notDuringRun.getMessage());
            }
            row = RowWords.first(ranked, words);
            if (row.isEmpty()) {
                return new Press(Pressed.Result.NOT_NOW, constant, 0, named + ": none of the rows was ranked.");
            }
        }
        Debug.log(name + " shows \"" + words.get(row.getAsInt()) + "\" first of the rows its list ranks: row "
                + (row.getAsInt() + 1) + " pressed.");
        return press(constant, PartKey.own(field.get()), Pick.nth(row.getAsInt() + 1, Order.NORTH), null, true);
    }

    /** {@code action}'s first way, in its parameter's order, whose input {@code screen} shows on {@code frame}. */
    private Optional<Do.Way> rankedShown(MapScreen screen, Do action, BufferedImage frame) {
        // A way that is the screen itself, ranked above the rest, leaves it to its user: nothing ranked after it. A way
        // the game said it cannot use now is spent for the run, a stay too: the next one is taken.
        List<String> passed = new ArrayList<>();
        for (Do.Way way : Ranks.before(SpentWays.unspent(reach.valueOf(action.ranked().order())), action.ranked())) {
            Optional<Input> input = screen.fieldOf(way.input()).flatMap(f -> screen.effective(PartKey.own(f)));
            if (input.isEmpty()) {
                passed.add(way.constant().name() + " not in the map");
                continue;
            }
            if (!(Input.buttonOf(input.get()) instanceof Button button)) return Optional.of(way);
            // Shown greyed (Google's "Unavailable because of too many attempts" row), it is no way now.
            Optional<Boolean> blocked = reach.seen(button, screen.stripOf(input.get()).orElse(null), null, frame)
                    .map(seen -> seen.state().blocks());
            if (blocked.isPresent() && !blocked.get()) return Optional.of(way);
            passed.add(way.constant().name() + (blocked.isPresent() ? " shown blocked" : " not seen"));
        }
        // Said only when a way was passed over: an order that ranks none now, or a stay first, is no surprise.
        if (!passed.isEmpty()) {
            Debug.log(screen.setup().name() + ": no ranked way to press: " + String.join(", ", passed) + ".");
        }
        return Optional.empty();
    }

    /** The way of the map that {@code pick} of {@code field} on {@code constant} takes; null when it is no way. */
    private ScreenGraph.Edge wayOf(String constant, PartKey field, Pick pick) {
        return graph.edges().stream().filter(edge -> edge.from().equals(constant) && field.equals(edge.input())
                && Objects.equals(edge.pick(), pick)).findFirst().orElse(null);
    }

    private Press press(String constant, PartKey field, Pick pick, Words typed, boolean chosen) {
        MapScreen screen = graph.screens().get(constant);
        Optional<Input> found = screen == null ? Optional.empty() : screen.effective(field);
        String name = graph.shown(constant) + "'s " + field;
        if (found.isEmpty()) return new Press(Pressed.Result.ABSENT, constant, 0, name + " is not in the map.");
        Input input = found.get();
        if (typed != null && !(Input.buttonOf(input) instanceof Button b && b.isField())) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, name + " is no text field: nothing is typed in it.");
        }
        if (typed == null && Input.buttonOf(input) instanceof Button b && b.isTyped()) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, name + " types the text its body gives: "
                    + "Navigate.type it.");
        }
        Optional<String> unready = typed == null && Input.buttonOf(input) instanceof Button b
                && ParamTyping.typesParameter(b)
                ? reach.onlyARunTypes(constant, field).map(parameter -> parameter + " is dealt only to a run of the bot")
                .or(() -> ParamTyping.unready(b)) : Optional.empty();
        if (unready.isPresent()) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, name + " types a parameter: " + unready.get() + ".");
        }
        Input acted = typed == null ? input : Input.buttonOf(input).types(typed);
        if (input.locked() != null) return new Press(Pressed.Result.NOT_NOW, constant, 0, name + " is locked.");
        if (graph.verdict(input) instanceof Verdict.Never(String why) && !chosen) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, name + " is never pressed: " + why);
        }
        if (!Conditions.holds(input.when())) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, name + " is not there now: its method says no.");
        }
        Strip strip = screen.stripOf(input).orElse(null);
        Tree tree = screen.treeOf(input).orElse(null);
        Pick p = pick == null ? Pick.first() : pick;
        Optional<Readout> rows = p.mode() == Pick.Mode.WHERE ? rowsOf(screen, input, p) : Optional.empty();
        if (p.mode() == Pick.Mode.WHERE && rows.isEmpty()) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, name + " is picked by a field's value, but "
                    + graph.shown(constant) + " reads no rows of that shape on its copies.");
        }
        int most = !(Input.buttonOf(input) instanceof Button button) ? 1 : switch (p.mode()) {
            case UNTIL_NONE -> MOST_PRESSES;
            // Once round its cycle, and one look more for the last press's.
            case UNTIL -> button.allLooks().size();
            default -> 1;
        };
        int times = 0;
        boolean retried = false;
        boolean unjudged = false;
        boolean shows = false;
        boolean another = false;    // the last look ended in a press, so another one was due
        Pressed.Result missed = Pressed.Result.ABSENT;
        ButtonState blocking = null;
        ButtonState pressedIn = null;
        String walked = null;
        try {
            // A press again only while the walk's time lasts: a bounded take presses nothing past it.
            for (int i = 0; i < most && !Thread.currentThread().isInterrupted() && (i == 0 || reach.nowMs() < deadline);
                 i++) {
                another = false;
                stay(constant);
                Optional<BufferedImage> frame = closeOthers(reach.look());
                if (times == 0 && Input.buttonOf(input) instanceof Button button && strip == null) {
                    // A node out of view is walked to: what is waited for is a tree that has drawn a node.
                    frame = tree == null ? awaited(f -> copyOn(p, rows, f)
                                    .flatMap(at -> reach.seen(button, null, at, f)).isPresent(), frame)
                            : awaited(f -> tree.members().stream().anyMatch(m -> reach.find(m, f).isPresent()), frame);
                }
                if (frame.isEmpty()) {
                    // Nothing says the button is gone: a run stopped as it looked is answered so too.
                    Pressed.Result unseen = p.mode() == Pick.Mode.UNTIL_NONE ? Pressed.Result.NOT_NOW : Pressed.Result.DONE;
                    return new Press(times > 0 ? unseen : Pressed.Result.ABSENT, constant, times,
                            "The screen could not be captured.");
                }
                // Nothing of a screen the game has left is pressed: a page the map lacks may show a look-alike of its
                // button (GoogleSignIn's Sign-in stopped, its Try again where Enter password's Next is, 2026-12-02).
                // A later press follows one the landing found still here. A key or the bot's own code matches no
                // picture, so no look-alike takes it.
                if (times == 0 && Input.buttonOf(input) != null && !showsOn(constant, frame.get())) {
                    return new Press(Pressed.Result.NOT_NOW, null, 0, name + " is not pressed: the game shows no "
                            + graph.shown(constant) + " now, nor any screen of the map.");
                }
                if (times == 0) UnknownPages.pressing(constant, null);
                // A row named by a value is the copy that holds it on this frame; none holds it: not shown.
                Optional<Pick> copy = copyOn(p, rows, frame.get());
                if (copy.isEmpty()) {
                    walked = "shows no row holding the value its parameter names.";
                    break;
                }
                Pick q = copy.get();
                ButtonState look = null;
                if (Input.buttonOf(input) instanceof Button button && p.mode() != Pick.Mode.EACH) {
                    Optional<InView> shown;
                    if (tree != null) {
                        // A node out of view is walked to along its tree's offsets.
                        TreeWalk.Walked walk = TreeWalk.reach(reach, button, tree, screen.nodeButtons(tree),
                                frame.get());
                        boolean moved = gate != PressGate.OPEN && walk.moves() > 0;
                        // Moved to the node, the game no longer shows the frame it was looked for on.
                        Optional<BufferedImage> after = moved ? reach.look() : frame;
                        shown = walk.found().flatMap(at -> after.map(on -> new InView(at, on, moved)));
                        walked = walk.why();
                    } else {
                        shown = shown(button, strip, null, q, frame.get());
                    }
                    Optional<Reach.Seen> seen = shown.map(InView::seen);
                    if (seen.isEmpty()) break;
                    if (p.mode() == Pick.Mode.UNTIL && p.look() != null && seen.get().picture() != null
                            && seen.get().picture().id().equals(p.look().id())) {
                        shows = true;
                        break;
                    }
                    if (seen.get().state().blocks()) {
                        missed = Pressed.blockedBy(seen.get().state());
                        blocking = seen.get().state();
                        break;
                    }
                    // Whoever asked for the press judged it before it showed: it is judged again where it shows, and so
                    // is each press after it.
                    unjudged |= shown.get().scrolled();
                    if (unjudged && !gate.opens(PressGate.Asked.told(constant,
                            wayOf(constant, field, pick), input, q, seen.get().place(), shown.get().frame()))) {
                        return new Press(Pressed.Result.NOT_NOW, constant, times, name
                                + " is not pressed: it was refused once scrolled to.");
                    }
                    if (Input.buttonOf(acted) instanceof Button typesIn && ParamTyping.typesParameter(typesIn)) {
                        Typed typedIn = ParamTyping.press(reach, typesIn, seen.get().place(), ParamTyping.door());
                        if (!typedIn.isTyped()) {
                            return new Press(Pressed.Result.NOT_NOW, constant, times, name + " typed nothing: "
                                    + typedIn.why() + ".");
                        }
                    } else if (!reach.press(Input.buttonOf(acted), seen.get().place(), shown.get().frame())) {
                        walked = noDrop(button, constant);
                        break;
                    }
                    look = seen.get().state();
                    pressedIn = look;
                } else if (!reach.perform(acted, strip, areaOf(screen, input), q, frame.get())) {
                    // Every copy greyed out, locked, done or busy is a button showing that look; none at all, an
                    // absent one; one that shows pressable, a drag whose drop is not there.
                    Optional<Reach.Seen> seen = Input.buttonOf(input) instanceof Button button
                            ? reach.seen(button, strip, q, frame.get()) : Optional.empty();
                    // A field typing a parameter that shows pressable but was refused (no value, no door, a secret
                    // the door would not type) is not a greyed-out button: it is not now, saying so.
                    if (seen.isPresent() && !seen.get().state().blocks() && Input.buttonOf(acted) instanceof Button refused
                            && ParamTyping.typesParameter(refused)) {
                        return new Press(Pressed.Result.NOT_NOW, constant, times, name + " typed nothing: "
                                + ParamTyping.unready(refused).orElse("its field or its secret was refused") + ".");
                    }
                    if (seen.isPresent() && !seen.get().state().blocks() && Input.buttonOf(input) instanceof Button dragged
                            && dragged.isDrag() && reach.dropOn(dragged, frame.get()).isEmpty()) {
                        walked = noDrop(dragged, constant);
                    } else if (seen.isPresent()) {
                        blocking = seen.get().state().blocks() ? seen.get().state() : State.DISABLED;
                        missed = Pressed.blockedBy(blocking);
                    }
                    break;
                }
                times++;
                UnknownPages.pressing(constant, field instanceof PartKey.Own(String own) ? own : null);
                another = true;
                List<String> leads = leads(constant, field, input, p, look);
                stay(Stream.concat(Stream.of(constant), leads.stream()).toArray(String[]::new));
                boolean closes = opened(constant) && graph.isBack(constant, field);
                Optional<String> landed = landing(constant, leads, closes, frame.get());
                // An overlay the press brings up is closed by the next look: each Claim's rewards (Firestone's Map,
                // 2026-10-17).
                if (most > 1 && landed.flatMap(graph::screen).filter(MapScreen::isOverlay).isPresent()) continue;
                if (landed.isEmpty() || !landed.get().equals(constant)) {
                    // A leaving input goes to a screen mapped already that it is no way into: any of them is what
                    // the map says (Remove account's confirm lands on Accounts, the screen the game opens on).
                    boolean led = landed.isPresent() && (leads.contains(landed.get()) || leads.isEmpty() && input.isLeaving());
                    return new Press(led ? Pressed.Result.DONE : Pressed.Result.LEFT, landed.orElse(null), times,
                            name + " led to " + landed.map(graph::shown).orElse("no screen of the map") + ".",
                            pressedIn);
                }
                // Still here though the map says it leads away: a click lost to lag is pressed once more, and a second
                // stay is not what the map says (Firestone's mission pin opened a view the map lacked, 2026-10-17).
                // A frozen game ended the wait for the lead: no second press into it.
                Optional<String> frozen = reach.frozen();
                if (frozen.isPresent()) return new Press(Pressed.Result.LEFT, constant, times, frozen.get(), pressedIn);
                if (most == 1 && !leads.isEmpty() && !leads.contains(constant)) {
                    if (retried || !mayRepeat(acted)) {
                        return new Press(Pressed.Result.LEFT, constant, times, name + " left the game on "
                                + graph.shown(constant) + (retried ? " twice" : "")
                                + ", though the map says it leads to "
                                + String.join(", ", leads.stream().map(graph::shown).toList()) + ".");
                    }
                    retried = true;
                    i--;
                }
            }
        } catch (Stayed stayed) {
            return new Press(times > 0 ? Pressed.Result.LEFT : Pressed.Result.ABSENT, null, times,
                    stayed.getMessage());
        }
        if (times == 0 && Thread.currentThread().isInterrupted()) {
            return new Press(Pressed.Result.NOT_NOW, constant, 0, "Stopped.");
        }
        if (p.mode() == Pick.Mode.UNTIL && (shows || times > 0)) {
            if (shows) {
                return new Press(Pressed.Result.DONE, constant, times, name + " shows " + p.look().id() + ".",
                        pressedIn);
            }
            // Greyed out or gone before it showed the look asked: never a success.
            return new Press(missed, constant, times, name + " never showed "
                    + (p.look() == null ? "the look asked" : p.look().id()) + " after " + times + " presses.",
                    blocking);
        }
        boolean stopped = Thread.currentThread().isInterrupted();
        if (p.mode() == Pick.Mode.UNTIL_NONE && most > 1 && times > 0 && (another || stopped)) {
            // It never came to a look without the button, or with it greyed out: more may be left to press.
            return new Press(Pressed.Result.NOT_NOW, constant, times, name + " pressed " + times + "×, and may be there "
                    + "still: " + (stopped ? "the run was stopped." : times >= most ? "that is the most of one press."
                    : "its time ran out."), pressedIn);
        }
        if (times > 0) {
            return new Press(Pressed.Result.DONE, constant, times, name + " pressed " + times + "×.", pressedIn);
        }
        return new Press(missed, constant, 0, name + (blocking != null ? " looks " + blocking.id() + "."
                : walked != null ? " " + walked : " is not on " + graph.shown(constant) + "."), blocking);
    }

    /**
     * The readout of {@code screen} that reads the rows {@code pick} ({@link Pick#where}) compares: shaped, of the
     * shape its component names, on the element of {@code input}. Empty for an input of no element, or no such readout.
     */
    private Optional<Readout> rowsOf(MapScreen screen, Input input, Pick pick) {
        // A row is a copy only of a repeated element or picture pressed on itself: a spot beside it or a place would count
        // copies the rows do not. A picture's other looks are copies too, which its rows do not count either.
        // A strip's member counts only the copies along its band, which the rows, read on the whole frame, do not.
        if (screen == null || !(Input.buttonOf(input) instanceof Button button) || !button.repeats() || button.isBeside()
                || button.place() != null || !button.isElement() && button.allLooks().size() != 1
                || screen.stripOf(input).isPresent()) {
            return Optional.empty();
        }
        RowShapes.Component compared;
        try {
            compared = reach.component(pick.component());
        } catch (IllegalArgumentException notAnAccessor) {
            return Optional.empty();
        }
        return screen.readouts().values().stream()
                .filter(readout -> readout.isShaped() && (button.isElement()
                        ? button.element().equals(readout.element())
                        : readout.picture() != null && readout.picture().id().equals(button.picture().id())))
                .filter(readout -> readout.fields().stream().anyMatch(field -> !field.readout().isShaped()
                        && sameComponent(field, compared)))
                .findFirst();
    }

    /** Whether {@code field} reads {@code component}; a field naming no component reads none. */
    private boolean sameComponent(ShapeField field, RowShapes.Component component) {
        try {
            return reach.component(field.component()).equals(component);
        } catch (IllegalArgumentException notAComponent) {
            return false;
        }
    }

    /** The copy {@code pick} presses on {@code frame}: itself, or for a row named by a value the nth that holds it. */
    private Optional<Pick> copyOn(Pick pick, Optional<Readout> rows, BufferedImage frame) {
        return rows.isEmpty() ? Optional.of(pick) : reach.where(pick, rows.get(), frame);
    }

    /**
     * The copy a way through {@code edge} presses on {@code frame}: its pick (null: the first), or for a row named by a
     * value the nth that holds it; empty when no row holds it, or its screen reads no such rows.
     */
    Optional<Pick> copyOf(ScreenGraph.Edge edge, BufferedImage frame) {
        Pick pick = edge.pick() == null ? Pick.first() : edge.pick();
        if (pick.mode() != Pick.Mode.WHERE) return Optional.of(pick);
        Optional<Readout> rows = rowsOf(graph.screen(graph.holder(edge)).orElse(null), edge.via(), pick);
        return rows.isEmpty() ? Optional.empty() : reach.where(pick, rows.get(), frame);
    }

    /** Why {@code dragged}, on {@code constant}, was not pressed: its drop is not on the screen. */
    private String noDrop(Button dragged, String constant) {
        return "drags onto " + dragged.drag().target() + ", which is not on " + graph.shown(constant) + ".";
    }

    /**
     * {@code frame}, or a later look once it {@code shows} what is pressed, other overlays closed, within a step's
     * time: a
     * button the last press brings up late is waited for, Play's cards (Firestone's Tavern, 2026-10-17). A member of a
     * strip is not: the press scrolls to it instead.
     */
    private Optional<BufferedImage> awaited(Predicate<BufferedImage> shows, Optional<BufferedImage> frame) {
        if (frame.isEmpty() || shows.test(frame.get()) || Wait.stopped(reach)) return frame;
        long until = within(stepMs);
        if (reach.nowMs() >= until) return frame;
        AtomicReference<Optional<BufferedImage>> last = new AtomicReference<>(frame);
        // A look that could not be taken ends the wait, as one that shows it does: the caller says no frame.
        return Wait.until(reach, until, () -> {
            Optional<BufferedImage> now = closeOthers(reach.look());
            last.set(now);
            return now.isEmpty() || shows.test(now.get()) ? Optional.of(now) : Optional.empty();
        }).orElseGet(last::get);
    }

    /**
     * The screens the field {@code field} of {@code constant}, {@code input}, leads to in {@code look}: of a repeated
     * button, only the ways through the copy {@code pick} pressed. Its way back leads to every screen it is opened from.
     */
    private List<String> leads(String constant, PartKey field, Input input, Pick pick, ButtonState look) {
        boolean copies = Input.buttonOf(input) instanceof Button button && button.repeats();
        List<String> ahead = graph.leads(constant, field).stream()
                .filter(lead -> !copies || sameCopy(lead.pick(), pick))
                .filter(lead -> lead.state() == null || lead.state().equals(look))
                .filter(lead -> Conditions.holds(lead.when()))
                .map(ScreenGraph.Lead::to).distinct().toList();
        if (!graph.isBack(constant, field)) return ahead;
        Set<String> all = new LinkedHashSet<>(ahead);
        all.addAll(graph.opensFrom(constant));
        all.remove(constant);
        return List.copyOf(all);
    }

    /**
     * Whether a way through the copy {@code way} names (null: the first) is the copy {@code pressed} clicked: the same
     * place along the same order. {@link Pick#untilNone} clicks the first; {@link Pick#each}, every one, none a way's.
     */
    static boolean sameCopy(Pick way, Pick pressed) {
        Pick a = way == null ? Pick.first() : way;
        if (a.mode() == Pick.Mode.EACH || pressed.mode() == Pick.Mode.EACH) return false;
        // A row picked by its data is any row: rows of one shape lead where a way through the first, or through a row
        // picked by its data, leads; never where a way through another copy alone does.
        if (a.mode() == Pick.Mode.WHERE || pressed.mode() == Pick.Mode.WHERE) {
            Set<Pick.Mode> any = Set.of(Pick.Mode.WHERE, Pick.Mode.FIRST);
            return any.contains(a.mode()) && any.contains(pressed.mode());
        }
        // A copy at a place or a grid's cell is that place or that cell, never a copy along an order.
        boolean placed = a.mode() == Pick.Mode.AT || a.mode() == Pick.Mode.CELL;
        if (placed || pressed.mode() == Pick.Mode.AT || pressed.mode() == Pick.Mode.CELL) {
            return a.mode() == pressed.mode() && a.nth() == pressed.nth() && a.column() == pressed.column()
                    && Objects.equals(a.place(), pressed.place());
        }
        return Math.max(1, a.nth()) == Math.max(1, pressed.nth()) && a.order() == pressed.order();
    }

    /**
     * Where the game is once a press made on {@code before} settled: the first of {@code leads} whose markers show
     * within a step into the slowest of them (one with no markers is taken as reached once the game holds still),
     * else the place the game shows once it settled ({@link Wait#settled}), other overlays closed; empty when it shows
     * none. A press that {@code closes} {@code from}, an overlay, lands on whatever shows once it is gone: the page
     * under
     * it shows all along, and need not be one the map says it opens from.
     */
    private Optional<String> landing(String from, List<String> leads, boolean closes, BufferedImage before) {
        Optional<String> unmarked = leads.stream().filter(to -> !graph.markers(to).any()).findFirst();
        if (unmarked.isPresent()) {
            // Nothing tells it: the game is taken to be there once the press's answer holds still.
            Wait.settled(reach, before, Reach.CLICK_SETTLE_MS, within(Wait.SETTLE_MS));
            return unmarked;
        }
        Markers left = graph.markers(from);
        if (closes && left.any()) {
            Optional<String> uncovered = Wait.until(reach, within(stepMs), () -> closeOthers(reach.look())
                    .filter(frame -> !left.on(reach, frame)).flatMap(frame -> placeOn(frame, from)));
            return uncovered.isPresent() ? uncovered
                    : closeOthers(reach.look()).flatMap(frame -> placeOn(frame, from));
        }
        if (leads.isEmpty()) {
            Optional<BufferedImage> settled = Wait.settled(reach, before, Reach.CLICK_SETTLE_MS,
                    within(Wait.SETTLE_MS));
            return closeOthers(settled.isPresent() ? settled : reach.look()).flatMap(frame -> placeOn(frame, from));
        }
        long until = within(leads.stream().mapToLong(this::stepInto).max().orElse(stepMs));
        Optional<String> shown = Wait.until(reach, until, () -> {
            // Looked for before overlays are closed, since a lead may open by itself too (a confirm), then once they
            // are.
            Optional<BufferedImage> raw = reach.look();
            return raw.flatMap(frame -> shownLead(from, leads, frame))
                    .or(() -> closeOthers(raw).flatMap(frame -> shownLead(from, leads, frame)));
        });
        return shown.isPresent() ? shown : closeOthers(reach.look()).flatMap(frame -> placeOn(frame, from));
    }

    /** The first of {@code leads} whose markers {@code frame} shows, and that is not only under {@code from}. */
    private Optional<String> shownLead(String from, List<String> leads, BufferedImage frame) {
        return leads.stream().filter(to -> graph.markers(to).on(reach, frame) && !stillUnder(from, to, frame))
                .findFirst();
    }

    /** Whether {@code from} is an overlay {@code frame} still shows, so a page {@code to} shows only under it. */
    private boolean stillUnder(String from, String to, BufferedImage frame) {
        if (!opened(from) || graph.screen(to).filter(MapScreen::isOverlay).isPresent()) return false;
        Markers over = graph.markers(from);
        return over.any() && over.on(reach, frame);
    }

    /**
     * Whether {@code edge} can be taken: never through a lock. On the screen the game is on, what comes and goes only
     * while it shows, a button with looks only while it is not greyed out, and a way needing one look only while the
     * button has it. Anywhere, a way or an input whose condition answers false; the rest is looked for when the walk
     * gets there. Without {@code search}, nothing that comes and goes but what shows now: a search of a list both
     * ways that finds nothing took 35 s, so another way is planned first (Firestone's Tavern, 2026-10-16).
     */
    private boolean open(ScreenGraph.Edge edge, String at, BufferedImage frame, boolean search) {
        Input via = edge.via();
        if (via == null) return Conditions.holds(edge.when());    // a way on its own may be open only while
        if (!walkable(via) || via instanceof Custom && !reach.runsBotCode()) return false;
        if (!Conditions.holds(edge.when()) || !Conditions.holds(via.when())) return false;
        // Further on, what comes and goes is planned with only when nothing else is open: planned first, Home's
        // Tavern icon pulled a walk on Town back to Home, which found it gone and went to Town again.
        if (!edge.from().equals(at)) return search || !via.isOccasional();
        if (!(Input.buttonOf(via) instanceof Button button)) return true;
        Optional<Strip> strip = stripOf(edge);
        // A node of a tree out of view is walked to by the click, as a strip's member is scrolled to.
        boolean searched = (strip.isPresent() || treeOf(edge).isPresent()) && (search || !via.isOccasional());
        if (edge.state() == null && button.looks().isEmpty()) {
            // One a strip scrolls to is looked for by the click, which scrolls first.
            return !via.isOccasional() || searched
                    || copyOf(edge, frame).flatMap(copy -> reach.seen(button, null, copy, frame)).isPresent();
        }
        Optional<Reach.Seen> seen = copyOf(edge, frame)
                .flatMap(copy -> reach.seen(button, strip.orElse(null), copy, frame));
        // A member out of view is looked at once the click scrolls to it.
        if (seen.isEmpty()) return searched || strip.isEmpty() && !via.isOccasional() && edge.state() == null;
        if (seen.get().state().blocks()) return false;
        return edge.state() == null || edge.state() == seen.get().state();
    }

    /**
     * Whether a walk could ever go through {@code via}, whatever the game shows: never a lock, nor a text field whose text
     * only a body gives. A reach that runs none of the bot takes no {@link Custom} either ({@link #open}).
     */
    public static boolean walkable(Input via) {
        if (via.locked() != null) return false;
        return !(Input.buttonOf(via) instanceof Button button && button.isTyped());
    }

    /**
     * Whether {@code edge} is taken without a key: no key way, and a way back with no input only by the close
     * button, or by Android's Back while a popup or a dialog has the focus. An overlay whose way back is a key closes
     * by those first too ({@link #leave}).
     */
    private boolean keyless(ScreenGraph.Edge edge) {
        if (edge.onItsOwn()) return true;
        boolean key = edge.via() instanceof Hotkey;
        return edge.via() == null || key && edge.back() && opened(edge.from())
                ? close != null || reach.backClosesWindow() : !key;
    }

    /**
     * Whether {@code edge} can be taken at all, a key or the platform's Back included: a way back with no input needs
     * the close button or a Back to press. Taken only when no {@link #keyless} way leads on.
     */
    private boolean pressable(ScreenGraph.Edge edge) {
        return keyless(edge) || edge.via() != null || reach.hasSystemBack() && !escapeOpens(graph, edge.from());
    }

    /**
     * Whether {@code screen}'s Esc is mapped to open another screen: the platform's Back is that key on Android, so it
     * is no way back there. Sword x Staff's Title asks to quit on Back; a walk pressed it, then Cancel, again and again
     * (2026-12-11).
     */
    static boolean escapeOpens(ScreenGraph graph, String screen) {
        return graph.edges().stream().anyMatch(e -> e.from().equals(screen) && !e.back()
                && e.via() instanceof Hotkey key && key.key() == Key.ESCAPE);
    }

    /** Whether {@code edge} is pressed by a key: a key way, or a way back with none taken by the platform's Back. */
    private boolean byKey(ScreenGraph.Edge edge) {
        return !edge.onItsOwn() && (edge.via() instanceof Hotkey || edge.via() == null && close == null);
    }

    /**
     * A way back with no input: the usual close button, else the platform's own Back (Android's). A walk takes it on a
     * page only when nothing without a key leads on ({@link #keyless}): Back on an app's first page can send the whole
     * app behind the launcher, which the next look tells as off the map.
     */
    private boolean backWithNone(BufferedImage frame) {
        return close != null ? reach.perform(close, frame) : reach.systemBack();
    }

    /**
     * The walk's end at {@code edge}, from {@code at}, when it goes through a field only a run types
     * ({@link Outcome#RUN_TYPES}): said before anything is pressed, never a picture "not found".
     */
    private Optional<Result> runTypes(ScreenGraph.Edge edge, String at, List<String> walked) {
        // An edge whose input is no part of the screen names none.
        if (edge.input() == null || !(Input.buttonOf(edge.via()) instanceof Button button && button.isField())) {
            return Optional.empty();
        }
        return reach.onlyARunTypes(graph.holder(edge), edge.input()).map(parameter -> new Result(Outcome.RUN_TYPES,
                at, walked, graph.shown(edge.from()) + "'s " + edge.input() + " types " + parameter
                        + ", which only a run of the bot is dealt."));
    }

    /** Whether {@code edge} goes through a text field whose text only a body gives: no walk types it. */
    private static boolean typedByBody(ScreenGraph.Edge edge) {
        return Input.buttonOf(edge.via()) instanceof Button button && button.isTyped();
    }

    /**
     * The example page to open to reach {@code target} on a website: its own first example, else the first of a screen
     * the map leads from to {@code target} by {@code known} ways; each screen's once, kept in {@code opened}. Empty
     * when none is left, or no screen of the map has one.
     */
    private Optional<String> examplePage(String target, Predicate<ScreenGraph.Edge> known, Set<String> opened) {
        List<String> order = new ArrayList<>();
        order.add(target);
        for (String screen : graph.screens().keySet()) if (!screen.equals(target)) order.add(screen);
        for (String screen : order) {
            List<String> examples = graph.screen(screen).map(s -> s.setup().examples()).orElse(List.of());
            if (examples.isEmpty() || opened.contains(screen)) continue;
            if (!screen.equals(target) && graph.pathTo(screen, target, known).isEmpty()) continue;
            opened.add(screen);
            return Optional.of(examples.getFirst());
        }
        return Optional.empty();
    }

    /** Why no way is open from {@code at} to {@code target}: what the ways there would take. */
    private Result blocked(String at, String target, String below, Set<ScreenGraph.Edge> missed,
                           Set<ScreenGraph.Edge> strayed,
                           Set<ScreenGraph.Edge> spent, List<String> walked) {
        Predicate<ScreenGraph.Edge> tried = edge -> !missed.contains(edge) && !strayed.contains(edge)
                && !spent.contains(edge) && allowed.test(edge);
        Predicate<ScreenGraph.Edge> known = tried.and(this::pressable);
        String to = graph.shown(target);
        if (graph.pathTo(at, target, below, known).isEmpty() && graph.pathTo(at, target, below, tried).isPresent()) {
            return new Result(Outcome.MISSING, at, walked, "The way to " + to + " takes a way back with no button, "
                    + "and the game has no Back key: map the button that does it, or use_as_back a key.");
        }
        Predicate<ScreenGraph.Edge> unlocked = edge -> edge.via() == null || edge.via().locked() == null;
        Optional<List<ScreenGraph.Edge>> typing = graph.pathTo(at, target, below, known.and(unlocked))
                .filter(path -> path.stream().anyMatch(ScreenWalk::typedByBody))
                .filter(path -> graph.pathTo(at, target, below, known.and(unlocked)
                        .and(edge -> !typedByBody(edge))).isEmpty());
        if (typing.isPresent()) {
            ScreenGraph.Edge field = typing.get().stream().filter(ScreenWalk::typedByBody).findFirst().orElseThrow();
            return new Result(Outcome.NOT_NOW, at, walked, to + " opens only by typing in " + graph.shown(field.from())
                    + "'s " + field.input() + ", whose text the body gives: Navigate.type it first.");
        }
        if (graph.pathTo(at, target, below, known.and(unlocked)).isPresent()) {
            return new Result(Outcome.NOT_NOW, at, walked, "The way to " + to + " is not on the screen now: it comes "
                    + "and goes.");
        }
        if (graph.pathTo(at, target, below, known).isPresent()) {
            return new Result(Outcome.LOCKED, at, walked, "The way to " + to + " is locked.");
        }
        if (!strayed.isEmpty()) {
            return new Result(Outcome.STUCK, at, walked, "No way to " + to + " is left: " + labels(strayed)
                    + " landed elsewhere" + (missed.isEmpty() ? "." : ", and " + labels(missed) + " was not found."));
        }
        return new Result(Outcome.MISSING, at, walked, "No way from " + graph.shown(at) + " to " + to + " is on the "
                + "game as the map has it" + (missed.isEmpty() ? "." : ": " + labels(missed) + " not found."));
    }

    /**
     * What {@code overlay} is left to: what {@code frame} shows under it, else {@code page}, the last seen, or
     * null.
     */
    private String below(String overlay, BufferedImage frame, String page) {
        return new Shown(null, over(frame)).below(overlay).or(() -> whereOn(frame, page)).orElse(page);
    }

    /**
     * Leaves the overlay {@code edge} is the way back of: by its own input, else as any overlay is
     * {@link #close closed},
     * where a key comes last. False when nothing of it is on {@code frame}, or it stayed: the walk plans round it.
     */
    private boolean leave(ScreenGraph.Edge edge, BufferedImage frame) {
        if (!(edge.via() instanceof Hotkey) && perform(edge, frame)) return true;
        try {
            return close(edge.from(), frame).isPresent();
        } catch (Stayed stayed) {
            if (stayed.left()) throw stayed;
            return false;
        }
    }

    /**
     * Does {@code edge}'s input; a way back with none is the usual close button while it shows. False when its
     * picture is not on {@code frame}, or when {@link #gate} refuses it: either way the walk plans round it.
     */
    private boolean perform(ScreenGraph.Edge edge, BufferedImage frame) {
        if (edge.onItsOwn()) return true;    // nothing to press: arrives waits for it
        if (edge.via() == null) {
            // Pressed as the usual close button when the game has one: that is what the gate is asked of.
            return !(close != null && absent(close, null, frame))
                    && gate.opens(new PressGate.Asked(edge.from(), edge, close, null, null, frame, false))
                    && backWithNone(frame);
        }
        Optional<Tree> tree = treeOf(edge);
        if (Input.buttonOf(edge.via()) instanceof Button button && tree.isPresent()) {
            Map<String, Button> buttons = graph.screen(graph.holder(edge)).map(from -> from.nodeButtons(tree.get()))
                    .orElse(Map.of());
            TreeWalk.Walked walked = TreeWalk.reach(reach, button, tree.get(), buttons, frame);
            Optional<Reach.Seen> seen = walked.found();
            if (seen.isEmpty() || seen.get().state().blocks()) return false;
            if (edge.state() != null && edge.state() != seen.get().state()) return false;
            // Moved to the node, the game no longer shows the frame the walk planned from.
            Optional<BufferedImage> shown = gate == PressGate.OPEN || walked.moves() == 0 ? Optional.of(frame)
                    : reach.look();
            return shown.isPresent() && gate.opens(PressGate.Asked.step(edge, null, seen.get().place(), shown.get()))
                    && reach.press(button, seen.get().place(), frame);
        }
        Optional<Strip> strip = stripOf(edge);
        // A screen told by its marker may draw its buttons after it: back on Hades II's title, its logo shows before
        // its menu fades in, and Options was missed on the frame the walk planned from (2026-10-30).
        BufferedImage now = Input.buttonOf(edge.via()) instanceof Button button && strip.isEmpty()
                ? awaited(f -> copyOf(edge, f).flatMap(copy -> reach.seen(button, null, copy, f)).isPresent(),
                        Optional.of(frame)).orElse(frame)
                : frame;
        Scrolling area = graph.screen(graph.holder(edge)).map(from -> areaOf(from, edge.via())).orElse(null);
        Optional<Pick> copy = copyOf(edge, now);
        if (copy.isEmpty()) return false;
        // Every copy is pressed where it is found: the gate judges them all at once.
        if (gate != PressGate.OPEN && copy.get().mode() != Pick.Mode.EACH
                && Input.buttonOf(edge.via()) instanceof Button button) {
            return pressAsked(edge, button, strip.orElse(null), area, copy.get(), now);
        }
        if (strip.isEmpty() && area == null && absent(edge.via(), copy.get(), now)
                || !gate.opens(PressGate.Asked.step(edge, copy.get(), null, now))) return false;
        return reach.perform(edge.via(), strip.orElse(null), area, copy.get(), now);
    }

    /**
     * {@link Reach#perform} of {@code edge}'s {@code button} by a gated walk: the gate is asked of the place pressed,
     * on the frame that shows it, once a list or an area out of view was scrolled to it.
     */
    private boolean pressAsked(ScreenGraph.Edge edge, Button button, Strip strip, Scrolling area, Pick pick,
                               BufferedImage frame) {
        if (button.isWords()) {
            Optional<Rect> at = reach.textOrNone(button.caption(), frame);
            if (at.isEmpty() || !gate.opens(PressGate.Asked.step(edge, pick, at.get(), frame))) return false;
            reach.press(reach.pointOn(at.get()), button.gesture(), button.holdTime());
            return true;
        }
        Optional<InView> shown = shown(button, strip, area, pick, frame);
        if (shown.isEmpty() || shown.get().seen().state().blocks()) return false;
        Rect place = shown.get().seen().place();
        return gate.opens(PressGate.Asked.step(edge, pick, place, shown.get().frame()))
                && reach.press(button, place, shown.get().frame());
    }

    /** A button in view: how it looks, on which frame, and whether a scroll brought it there. */
    private record InView(Reach.Seen seen, BufferedImage frame, boolean scrolled) {}

    /**
     * {@code button} on {@code frame}, or once {@code strip} or {@code area} (null: none) is scrolled to it. A gated
     * walk finds it again on a frame taken after the scroll, the one it is judged and pressed on; empty when it is not
     * there any more.
     */
    private Optional<InView> shown(Button button, Strip strip, Scrolling area, Pick pick, BufferedImage frame) {
        boolean scrolls = gate != PressGate.OPEN && (strip != null || area != null)
                && reach.seen(button, strip, pick, frame).isEmpty();
        BufferedImage on = reach.inArea(button, area, strip, pick, frame);
        Optional<Reach.Seen> seen = reach.inView(button, strip, pick, on);
        if (!scrolls || seen.isEmpty()) return seen.map(at -> new InView(at, on, false));
        return reach.look().flatMap(after -> reach.seen(button, strip, pick, after)
                .map(at -> new InView(at, after, true)));
    }

    /**
     * Whether a gated walk finds nothing {@code pick} (null: the first copy) of {@code input} would press on
     * {@code frame}, as {@link Reach#perform} looks for it: the gate is not asked of what nothing would press, as a
     * press with no place is judged by everything on the frame.
     */
    private boolean absent(Input input, Pick pick, BufferedImage frame) {
        if (gate == PressGate.OPEN || !(Input.buttonOf(input) instanceof Button button)) return false;
        return button.isWords() ? reach.textOrNone(button.caption(), frame).isEmpty()
                : reach.seen(button, null, pick, frame).isEmpty();
    }

    /** The area of {@code screen} that places {@code input} in its content; null for one no area places. */
    private static Scrolling areaOf(MapScreen screen, Input input) {
        return input instanceof ScreenPart part ? screen.areaOf(part).orElse(null) : null;
    }

    /** The strip of the screen holding {@code edge}'s input that its input is a member of; empty for one at its place. */
    private Optional<Strip> stripOf(ScreenGraph.Edge edge) {
        return graph.screen(graph.holder(edge)).flatMap(from -> from.stripOf(edge.via()));
    }

    /** The tree of the screen holding {@code edge}'s input that its input is a node of; empty for one in none. */
    private Optional<Tree> treeOf(ScreenGraph.Edge edge) {
        return graph.screen(graph.holder(edge)).flatMap(from -> from.treeOf(edge.via()));
    }

    /**
     * Whether {@code edge} got somewhere within a step's time, an overlay it does not lead to closed meanwhile. A
     * way in
     * arrives once its screen's markers show, and an overlay left for a page is gone: the page may show under it
     * all along. A way back arrives once the screen left is gone and another of the map shows: a screen opened from
     * another than its parent in the tree (an
     * {@code alsoFrom}) closes back to that one, which the walk reads from the next look (2026-10-15). A way on its
     * own is given the time the screen it leaves {@link ScreenGraph#loadMs loads in}, any other {@link #waitMs}. A way into a
     * transition arrives too once a screen after it shows: the game may have shown the transition too briefly to see.
     */
    private boolean arrives(ScreenGraph.Edge edge, BufferedImage before) {
        MapScreen screen = graph.screens().get(edge.to());
        Markers left = graph.markers(edge.from());
        Markers shows = edge.back() ? left : graph.markers(edge.to());
        if (!shows.any()) {
            // A screen with no marker cannot be told: the walk takes it as reached, or left, once the game holds still.
            Wait.settled(reach, before, Reach.CLICK_SETTLE_MS, within(Wait.SETTLE_MS));
            return true;
        }
        List<Markers> after = edge.back() ? List.of() : graph.followers(edge.to()).stream()
                .map(graph::markers).filter(Markers::any).toList();
        Predicate<BufferedImage> arrived = frame -> edge.back() ? !left.on(reach, frame) && (!screen.hasMarker()
                || placeOn(frame, edge.to()).filter(c -> !c.equals(edge.from())).isPresent())
                : !stillUnder(edge.from(), edge.to(), frame) && (shows.on(reach, frame)
                        || after.stream().anyMatch(m -> m.on(reach, frame)));
        // A way on its own is waited for long (a download): another screen of the map showing meanwhile ends the
        // wait, the game moved on elsewhere (Sword x Staff's restart onto Consent, 2026-12-07), and the walk plans
        // from there. Only a screen with a marker can be seen gone: one without may show over the screen before it.
        Predicate<BufferedImage> elsewhere = frame -> edge.onItsOwn() && left.any() && !left.on(reach, frame)
                && placeOn(frame, edge.from()).filter(c -> !c.equals(edge.from()) && !c.equals(edge.to()))
                .isPresent();
        return Wait.until(reach, within(waitMs(edge)), () -> closeOthers(reach.look())
                .filter(frame -> arrived.test(frame) || elsewhere.test(frame))).filter(arrived).isPresent();
    }

    /**
     * How long {@code edge} is given to arrive: twice the time its screen {@link ScreenGraph#takes takes}, at least
     * {@link #LEAST_STEP_MS}; a step's time for a screen not measured, and for a way on its own the time the screen
     * it leaves loads in.
     */
    long waitMs(ScreenGraph.Edge edge) {
        return edge.onItsOwn() ? graph.loadMs(edge.from()) : stepInto(edge.to());
    }

    /** How long a step into {@code constant} is given: twice what it takes, at least {@link #LEAST_STEP_MS}. */
    private long stepInto(String constant) {
        return graph.takes(constant).map(t -> Math.max(2 * t.toMillis(), LEAST_STEP_MS)).orElse(stepMs);
    }

    /**
     * Whether {@code input}, done once with nothing seen to follow, may be done again: a click or a key lost to lag. A
     * field that keeps what it holds would hold its text twice, and a secret is typed once in a run. What a drag moved
     * is gone from where it was, and another may sit there now. No one knows what a second run of the bot's own code
     * spends. Null, the way back by default, may.
     */
    static boolean mayRepeat(Input input) {
        if (input instanceof Custom) return false;
        if (!(Input.buttonOf(input) instanceof Button button)) return true;
        boolean types = button.types() != null || button.typedParameter() != null;
        return !button.isDrag() && !button.isSecret() && (!types || button.isClearing());
    }

    /** Whether the game shows another screen of the map than {@code from} within {@code ms}, other overlays closed. */
    private boolean leaves(String from, long ms) {
        return Wait.until(reach, within(ms), () -> closeOthers(reach.look())
                .filter(frame -> placeOn(frame, from).filter(on -> !on.equals(from)).isPresent())).isPresent();
    }

    /** The first look within {@code ms} that shows a place of the map, other overlays closed; empty when none did. */
    private Optional<BufferedImage> shows(long ms) {
        return Wait.until(reach, within(ms),
                () -> closeOthers(reach.look()).filter(frame -> placeOn(frame, null).isPresent()));
    }

    /**
     * What {@code constant}'s readouts {@code fields} show, all read off one look, by field: a readout's one reading,
     * or one per copy of its row ({@link #reads}); a field read as nothing is left out. Empty when that look does
     * not show the screen, a screen with no marker included, or shows an overlay
     * an input opens over it ({@link #overlayOver}): what it covers is read once it is gone. Nothing is walked to.
     *
     * @throws Reach.TextUnread when a readout's words could not be read: what the look shows is not known, so none of
     *                          it is kept, never a flag read as "not shown"
     */
    public Optional<Map<String, List<Object>>> readAll(String constant, List<String> fields) {
        Markers markers = graph.markers(constant);
        if (!markers.any()) return Optional.empty();
        Optional<BufferedImage> frame = reach.look()
                .filter(f -> markers.on(reach, f) && overlayOver(constant, f).isEmpty());
        if (frame.isEmpty()) return Optional.empty();
        Map<String, List<Object>> read = new LinkedHashMap<>();
        for (String field : fields) {
            Optional<Readout> readout = graph.screen(constant).flatMap(screen -> screen.readout(field));
            if (readout.isEmpty()) continue;
            List<Object> readings = reach.readings(readout.get(), frame.get());
            if (!readings.isEmpty() || noRowShown(readout.get(), frame.get())) read.put(field, readings);
        }
        return Optional.of(read);
    }

    /**
     * Whether {@code readout}, shaped, found no row on a frame it could read (2026-11-29): its list is kept empty, so
     * a row test says "not listed". A tree that could not be read is nothing read, never an empty list.
     */
    private boolean noRowShown(Readout readout, BufferedImage frame) {
        if (!readout.isShaped()) return false;
        return readout.picture() != null || reach.readsTrees() && reach.treeOn(frame).isPresent();
    }

    /**
     * Each row {@code constant}'s shaped readout {@code field} finds, read off one look into its shape, the rows from
     * the top; a readout of no shape gives its one reading. None when {@link #read} would read nothing.
     */
    public List<Object> reads(String constant, String field) {
        Optional<Readout> readout = graph.screen(constant).flatMap(screen -> screen.readout(field));
        Markers markers = graph.markers(constant);
        if (readout.isEmpty() || !markers.any()) return List.of();
        try {
            return reach.look().filter(frame -> markers.on(reach, frame) && overlayOver(constant, frame).isEmpty())
                    .map(frame -> reach.readings(readout.get(), frame)).orElse(List.of());
        } catch (Reach.TextUnread unread) {
            return List.of();
        }
    }

    /**
     * What {@code constant}'s readout {@code field} shows, read off one look; empty when that look does not show the
     * screen, a screen with no marker included, the look shows an overlay an input opens over it, nothing is read
     * there, or its words
     * could not be read. Nothing is walked to or closed.
     */
    public Optional<String> read(String constant, String field) {
        Optional<Readout> readout = graph.screen(constant).flatMap(screen -> screen.readout(field));
        if (readout.isEmpty()) return Optional.empty();
        Markers markers = graph.markers(constant);
        if (!markers.any()) return Optional.empty();
        return reach.look().filter(frame -> markers.on(reach, frame) && overlayOver(constant, frame).isEmpty())
                .flatMap(frame -> reach.readoutOrNone(readout.get(), frame));
    }

    /**
     * The top overlay an input opens that {@code frame} shows over {@code constant}: {@code constant}'s markers may
     * be in
     * view, though the game is on that overlay. Empty when none shows, or only ones that open
     * {@link ScreenGraph#onlyByItself by themselves}.
     */
    public Optional<String> overlayOver(String constant, BufferedImage frame) {
        List<String> over = over(frame);
        return over.subList(over.indexOf(constant) + 1, over.size()).reversed().stream().filter(this::opened)
                .findFirst();
    }

    /**
     * The screen that follows {@code from} on its own ({@link ScreenGraph#results}) once one shows, other overlays
     * closed on
     * the way: Victory or Defeat once a fight is done. Looked for up to {@code from}'s {@link ScreenGraph#loadMs};
     * empty when none showed by then, an overlay stayed, or {@code from} has no result with a marker.
     */
    public Optional<String> next(String from) {
        Map<String, Markers> results = new LinkedHashMap<>();
        for (String result : graph.results(from)) {
            Markers markers = graph.markers(result);
            if (markers.any()) results.put(result, markers);
        }
        if (results.isEmpty()) return Optional.empty();
        stay(from);
        try {
            return Wait.until(reach, within(graph.loadMs(from)), () -> closeOthers(reach.look())
                    .flatMap(frame -> results.entrySet().stream().filter(result -> result.getValue().on(reach, frame))
                            .map(Map.Entry::getKey).findFirst()));
        } catch (Stayed stayed) {
            return Optional.empty();
        }
    }

    /** The top overlay {@code frame} shows, if any: what {@link #whereOn} leaves out. */
    public Optional<String> popupOn(BufferedImage frame) {
        List<String> over = over(frame);
        return over.isEmpty() ? Optional.empty() : Optional.of(over.getLast());
    }

    /**
     * The overlays {@code frame} shows, the lowest first. One opened from another that shows too lies over it: a reply
     * bar over the dialogue it answers (2026-12-07). Where nothing orders two, one that opens
     * {@link ScreenGraph#onlyByItself by itself} is the upper one, then the map's first.
     */
    private List<String> over(BufferedImage frame) {
        List<String> popups = popups();
        if (popups.isEmpty()) return List.of();
        List<String> left = new ArrayList<>(shown(popups, frame));
        if (left.size() < 2) return left;
        Set<List<String>> ways = graph.edges().stream().filter(e -> !e.back())
                .map(e -> List.of(e.from(), e.to())).collect(Collectors.toSet());
        List<String> over = new ArrayList<>();
        while (!left.isEmpty()) {
            String top = left.stream().filter(under -> left.stream().noneMatch(upper -> !upper.equals(under)
                    && ways.contains(List.of(under, upper))))
                    .min(Comparator.comparing(this::opened)).orElse(left.getFirst());
            left.remove(top);
            over.addFirst(top);
        }
        return over;
    }

    /** Whether the map has an overlay it can tell: one with markers. Without one, closing overlays looks at nothing. */
    public boolean hasPopups() {
        return !popups().isEmpty();
    }

    /** An overlay of the map that its way out left on the screen, or that shows no way out. */
    public static final class Stayed extends RuntimeException {
        private final boolean left;

        Stayed(String why) {
            this(why, false);
        }

        Stayed(String why, boolean left) {
            super(why);
            this.left = left;
        }

        /** Whether it stays because the walk's {@link PressGate} refused what closes it. */
        boolean left() {
            return left;
        }
    }

    /**
     * {@code frame}, or the look after closing each overlay of the map it shows from the top, up to
     * {@link #MOST_POPUPS}, down to the first of {@code keep}, where whoever looks is or is going. An overlay closes
     * by its {@code back} (Offline progress: its Claim, the choice that closes it), else the game's usual close
     * button; with no such button in the map, or one refused, Android's Back while the overlay has the focus; last, the
     * key its {@code back} is (2026-11-28). It is closed once its markers are gone.
     *
     * @throws Stayed when an overlay has no way out on the screen, or is still shown a step after it
     */
    public Optional<BufferedImage> closeOverlays(Optional<BufferedImage> frame, Set<String> keep) {
        for (int i = 0; i < MOST_POPUPS && frame.isPresent(); i++) {
            Optional<String> popup = popupOn(frame.get());
            if (popup.isEmpty() || keep.contains(popup.get())) return frame;
            frame = close(popup.get(), frame.get());
        }
        return frame;
    }

    /** {@link #closeOverlays}, those the walk is on or going to left open ({@link #stay}). */
    private Optional<BufferedImage> closeOthers(Optional<BufferedImage> frame) {
        return closeOverlays(frame, keep);
    }

    /**
     * The look once {@code popup} is closed by its way out, else the usual close button. What {@link #gate} refuses is
     * not pressed: the next way out is tried, Android's Back too, and with none left the popup stays as it is.
     */
    private Optional<BufferedImage> close(String popup, BufferedImage frame) {
        Markers shows = graph.markers(popup);
        // Never the bot's own code either: closing a popup may happen inside any wait, in another input's press.
        ScreenGraph.Edge back = graph.backOf(popup).orElse(null);
        Input mapped = back == null ? null : back.via();
        Input way = mapped instanceof Hotkey || mapped instanceof Custom ? null : mapped;
        String pressed = null;
        boolean refused = false;
        if (way != null && !absent(way, null, frame)) {
            refused = !gate.opens(PressGate.Asked.close(popup, back, way, null, frame));
            if (!refused && reach.perform(way, frame)) pressed = way.label();
        }
        // Refused, the usual close button is another way out only when it is not the same press.
        if (pressed == null && close != null && !(refused && samePress(way, close, frame))
                && !absent(close, null, frame)) {
            boolean opens = gate.opens(PressGate.Asked.close(popup, null, close, null, frame));
            refused |= !opens;
            if (opens && reach.perform(close, frame)) pressed = close.label();
        }
        // Android's own Back closes a popup or a dialog that has the focus: pressed when the map has nothing for it.
        boolean backed = false;
        if (pressed == null && (close == null || refused) && reach.backClosesWindow()) {
            boolean opens = gate.opens(PressGate.Asked.close(popup, null, null, null, frame));
            backed = opens && reach.systemBack();
            if (backed) pressed = "Back";
            refused |= !opens;
        }
        // Its key way back last, when nothing without a key closes it (2026-11-28).
        if (pressed == null && mapped instanceof Hotkey key) {
            boolean opens = gate.opens(PressGate.Asked.close(popup, back, key, null, frame));
            refused |= !opens;
            if (opens && reach.perform(key, frame)) pressed = key.label();
        }
        if (pressed != null) {
            Optional<BufferedImage> after = gone(shows);
            if (after.isEmpty() && backed) after = backAgain(popup, shows);
            if (after.isPresent()) return after;
        }
        if (refused) throw leftToYou(popup, pressed);
        if (pressed == null) {
            throw new Stayed(graph.shown(popup) + " shows no way out of the map (" + (way == null ? "none mapped"
                    : way.label() + " not found") + "): map its close button.");
        }
        throw new Stayed(graph.shown(popup) + " stayed after " + pressed + ".");
    }

    /**
     * The look once a second Back closed {@code popup}, still shown a whole step after the first: with a keyboard open,
     * Android's first Back closes only the keyboard. Pressed only on a look that still shows the popup while it has
     * the focus: on the page under it, Back would leave the screen. Empty when the popup stays.
     */
    private Optional<BufferedImage> backAgain(String popup, Markers shows) {
        if (reach.nowMs() >= deadline || Wait.stopped(reach)) return Optional.empty();
        Optional<BufferedImage> now = reach.look();
        if (now.isEmpty() || !shows.on(reach, now.get())) return now;
        if (!reach.backClosesWindow()) return Optional.empty();
        if (!gate.opens(PressGate.Asked.close(popup, null, null, null, now.get()))) throw leftToYou(popup, "Back");
        return reach.systemBack() ? gone(shows) : Optional.empty();
    }

    /** {@code popup} left as it is, {@link #gate} told: it refused what closes it, {@code pressed} (or null) aside. */
    private Stayed leftToYou(String popup, String pressed) {
        gate.left(popup);
        return new Stayed(graph.shown(popup) + " is left to you: what closes it is not the run's to press"
                + (pressed == null ? "." : ", and it stayed after " + pressed + "."), true);
    }

    /** Whether {@code one} and {@code other} are pressed at one place of {@code frame}: a picture mapped twice. */
    private boolean samePress(Input one, Button other, BufferedImage frame) {
        if (!(Input.buttonOf(one) instanceof Button button)) return false;
        if (button.picture() != null && other.picture() != null
                && button.picture().id().equals(other.picture().id())) return true;
        try {
            Optional<Rect> at = placeOf(button, frame);
            return at.isPresent() && placeOf(other, frame).filter(at.get()::overlaps).isPresent();
        } catch (Reach.TextUnread unread) {
            return true;    // where a refused button is cannot be told: nothing says the other is another press
        }
    }

    /** Where {@code button} is on {@code frame}: its words, the area its lines are in, else its picture or element. */
    private Optional<Rect> placeOf(Button button, BufferedImage frame) {
        if (button.isWords()) return reach.findText(button.caption(), frame);
        if (button.linesIn() != null) return reach.onFrame(button.linesIn(), frame);
        return reach.seen(button, frame).map(Reach.Seen::place);
    }

    /** The first look within a step's time that no longer shows {@code shows}; empty when it stays. */
    private Optional<BufferedImage> gone(Markers shows) {
        return Wait.until(reach, within(stepMs), () -> reach.look().filter(frame -> !shows.on(reach, frame)));
    }

    /**
     * Clears what covers the game when {@code frame} shows no screen and no overlay of the map: a window the map lacks,
     * over {@code near}, the screen last seen. The map's close buttons first ({@link #tapped}). Then Android's Back,
     * which can quit a game or leave it, so it is pressed only when all of these hold:
     * <ul>
     * <li>nothing may be loading: {@code near} is followed by no screen on its own, its load and a step's time have
     *     passed since {@code lastPress} (on {@link Reach#nowMs}), and the picture holds still;</li>
     * <li>the game's own app is in front ({@link Reach#gameInFront}) and {@link #gate} lets it;</li>
     * <li>it was not pressed since a screen of the map was last seen ({@link ScreenMaps#backSpent}).</li>
     * </ul>
     * A quit question of the map it brings up is answered by its own way out; nothing else is pressed after it.
     * A window that stays, or a platform with no Back, is {@link Cover.Left}, its picture kept with the run.
     * {@link Cover.Clear} while the map tells no screen, or none was seen yet.
     */
    public Cover uncover(BufferedImage frame, String near, Instant lastPress) {
        if (!uncoverable(frame, near)) return new Cover.Clear();
        Tap tap = tapped(frame, near);
        if (tap.at() != null) return new Cover.Uncovered(tap.at(), tap.pressed());
        if (near == null || !graph.followers(near).isEmpty()) return new Cover.Clear();
        long pressedAt = tap.pressed() == null ? lastPress.toEpochMilli() : reach.nowMs();
        Optional<BufferedImage> still = stillCovered(near, pressedAt + Math.max(graph.loadMs(near), stepMs));
        if (still.isEmpty()) return new Cover.Clear();
        BufferedImage window = still.get();
        if (!reach.hasSystemBack()) {
            return left(near, window, tap.pressed() == null ? "No close button of the map closes it."
                    : tap.pressed() + " was pressed and it stayed.");
        }
        if (!reach.gameInFront()) return new Cover.Clear();
        if (ScreenMaps.backSpent()) return left(near, window, "Back was pressed once already and it stayed.");
        if (!gate.opens(PressGate.Asked.close(null, null, null, null, window))) return new Cover.Clear();
        ScreenMaps.spendBack();
        if (!reach.systemBack()) return left(near, window, "Back could not be pressed.");
        return afterBack(near, window);
    }

    /** {@link #uncover} by the map's close buttons alone: a key's landing may be a question a Back answers with yes. */
    private Cover tappedAway(BufferedImage frame, String near) {
        if (!uncoverable(frame, near)) return new Cover.Clear();
        Tap tap = tapped(frame, near);
        return tap.at() == null ? new Cover.Clear() : new Cover.Uncovered(tap.at(), tap.pressed());
    }

    /** Whether {@code frame} shows no screen and no overlay of a map that tells its screens. */
    private boolean uncoverable(BufferedImage frame, String near) {
        return graph.screens().values().stream().anyMatch(s -> !s.isOverlay() && s.hasMarker())
                && !Thread.currentThread().isInterrupted() && !known(frame, near);
    }

    /** Whether {@code frame} shows a screen or an overlay of the map. */
    private boolean known(BufferedImage frame, String near) {
        return whereOn(frame, near).isPresent() || popupOn(frame).isPresent();
    }

    /** What a press of the map's close buttons came to: the one {@code pressed}, the place it uncovered, or nulls. */
    private record Tap(String pressed, String at) {}

    /** The first of the map's close buttons {@code frame} shows, the usual one first, clicked once. */
    private Tap tapped(BufferedImage frame, String near) {
        List<Button> closes = closeButtons();
        // A close button of an app is found in the tree, the others all at once by their pictures.
        List<Optional<Rect>> pictured = reach.findEach(closes.stream().filter(b -> !b.isElement())
                .map(Button::picture).toList(), frame);
        List<Optional<Rect>> found = new ArrayList<>();
        int next = 0;
        for (Button b : closes) {
            found.add(b.isElement() ? reach.seen(b, frame).map(Reach.Seen::place) : pictured.get(next++));
        }
        for (int i = 0; i < closes.size(); i++) {
            Button button = closes.get(i);
            if (found.get(i).isEmpty() || !gate.opens(
                    PressGate.Asked.close(null, null, button, found.get(i).get(), frame))) continue;
            reach.press(button, found.get(i).get(), frame);
            return new Tap(button.isElement() ? button.label() : button.picture().id(),
                    screenWithin(near).orElse(null));
        }
        return new Tap(null, null);
    }

    /**
     * The game's picture once it held still at {@code readyMs} or later and still shows nothing of the map; empty when
     * something of it shows by then, when it keeps moving, or when the walk's time or a stop ends the wait.
     */
    private Optional<BufferedImage> stillCovered(String near, long readyMs) {
        long most = Math.max(0, readyMs - reach.nowMs()) + Wait.SETTLE_MS;
        AtomicReference<BufferedImage> last = new AtomicReference<>();
        return Wait.until(reach, within(most), () -> reach.look().flatMap(now -> {
            if (known(now, near)) return Optional.of(Optional.<BufferedImage>empty());
            BufferedImage was = last.getAndSet(now);
            boolean still = was != null
                    && FrameChange.share(was, now, FrameChange.Motion.NONE) < FrameChange.ANSWER_SHARE;
            return still && reach.nowMs() >= readyMs ? Optional.of(Optional.of(now)) : Optional.empty();
        })).flatMap(covered -> covered);
    }

    /**
     * What Android's Back came to on {@code window}, over {@code near}, given a step's time whatever the walk has
     * left.
     */
    private Cover afterBack(String near, BufferedImage window) {
        Optional<BufferedImage> shown = knownWithin(near);
        String how = "Back";
        Optional<String> asked = shown.flatMap(this::popupOn).filter(graph::onlyByItself);
        if (asked.isPresent()) {
            Input out = graph.backOf(asked.get()).map(ScreenGraph.Edge::via).orElse(null);
            if (!answered(asked.get(), out, shown.get())) {
                return left(near, window, "Back was pressed and brought up " + graph.shown(asked.get())
                        + ", whose own way out was not pressed.");
            }
            how = "Back, then " + out.label() + ",";
            shown = knownWithin(near).filter(frame -> popupOn(frame).filter(graph::onlyByItself).isEmpty());
        }
        Optional<String> at = shown.flatMap(frame -> placeOn(frame, near));
        if (at.isPresent()) return new Cover.Uncovered(at.get(), how);
        String front = reach.inFront();
        if (!front.isEmpty() && !reach.gameInFront()) {
            return left(near, window, "Back left the game: " + front + " is in front.");
        }
        return left(near, window, how + " was pressed and it stayed.");
    }

    /** The first look within a step's time that shows something of the map; empty when none does. */
    private Optional<BufferedImage> knownWithin(String near) {
        return Wait.until(reach, reach.nowMs() + stepMs, () -> reach.look().filter(frame -> known(frame, near)));
    }

    /** Whether {@code question}, on {@code frame}, went by its own way {@code out}: never a key or the bot's code. */
    private boolean answered(String question, Input out, BufferedImage frame) {
        if (out == null || out instanceof Hotkey || out instanceof Custom || absent(out, null, frame)) return false;
        ScreenGraph.Edge back = graph.backOf(question).orElseThrow();
        Markers shows = graph.markers(question);
        return gate.opens(PressGate.Asked.close(question, back, out, null, frame)) && reach.perform(out, frame)
                && Wait.until(reach, reach.nowMs() + stepMs,
                        () -> reach.look().filter(now -> !shows.on(reach, now))).isPresent();
    }

    /** The run's end over {@code window}, still there after {@code what}: said with what to do, its picture kept. */
    private Cover left(String near, BufferedImage window, String what) {
        reach.keep("an unmapped window over " + graph.shown(near), window);
        return new Cover.Left("An unmapped window covers " + graph.shown(near) + ". " + what
                + " Map this window in Screens.");
    }

    /** The note for a window the map lacks, over {@code near} (the screen last seen, or null), cleared as said. */
    public String covered(String near, Cover.Uncovered cleared) {
        return "An unmapped window covered " + (near == null ? "the game" : graph.shown(near)) + "; " + cleared.how()
                + " closed it: map it.";
    }

    /** The map's close buttons: the usual one, then every way back that clicks a picture, each picture once. */
    private List<Button> closeButtons() {
        List<Button> closes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<Input> backs = new ArrayList<>();
        if (close != null) backs.add(close);
        for (String constant : graph.screens().keySet()) {
            graph.backOf(constant).map(ScreenGraph.Edge::via).ifPresent(backs::add);
        }
        for (Input back : backs) {
            if (Input.buttonOf(back) instanceof Button button && button.picture() != null
                    && seen.add(button.picture().id())) {
                closes.add(button);
            }
        }
        return closes;
    }

    /**
     * The screen of the map the game shows within {@link #UNCOVER_MS}, other overlays closed; empty when none
     * shows.
     */
    private Optional<String> screenWithin(String near) {
        return Wait.until(reach, within(Math.min(stepMs, UNCOVER_MS)),
                () -> closeOthers(reach.look()).flatMap(f -> placeOn(f, near)));
    }

    /** Which look of {@code constant} {@code frame} shows: the first whose markers show; empty for none. */
    public Optional<ScreenVariant> lookOn(String constant, BufferedImage frame) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return Optional.empty();
        List<ScreenVariant> told = screen.variants().stream().filter(ScreenVariant::hasMarker).toList();
        List<Boolean> on = Markers.onEach(reach, told.stream().map(Markers::of).toList(), frame);
        for (int i = 0; i < told.size(); i++) if (on.get(i)) return Optional.of(told.get(i));
        return Optional.empty();
    }

    private List<String> popups() {
        return graph.screens().entrySet().stream()
                .filter(e -> e.getValue().isOverlay() && e.getValue().hasMarker()).map(e -> e.getKey()).toList();
    }

    /** Those of {@code constants} whose markers are on {@code frame}, in their order, all looked for on that frame. */
    private List<String> shown(List<String> constants, BufferedImage frame) {
        return shown(constants, frame, true);
    }

    /**
     * Whether {@code frame} may hold {@code constant}'s inputs: it shows its markers, near where they were cut or, a
     * window of another shape having moved them, anywhere; or it shows another screen of the map, as a tab or a way back
     * pressed by a field of the screen holding it. Only a frame of no screen of the map holds none. A screen told by no
     * marker shows wherever it is pressed.
     */
    private boolean showsOn(String constant, BufferedImage frame) {
        if (!graph.markers(constant).any()) return true;
        // whereOn looks for it first, and over the whole frame last: the near look alone is the quick answer.
        return !shown(List.of(constant), frame).isEmpty() || whereOn(frame, constant).isPresent();
    }

    /** The same, each marker looked for over the whole frame unless {@code near}. */
    private List<String> shown(List<String> constants, BufferedImage frame, boolean near) {
        List<Boolean> on = Markers.onEach(reach,
                constants.stream().map(graph::markers).toList(), frame, near);
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < constants.size(); i++) if (on.get(i)) shown.add(constants.get(i));
        return shown;
    }

    private static String labels(Set<ScreenGraph.Edge> edges) {
        return String.join(", ", edges.stream().map(ScreenGraph.Edge::label).toList());
    }
}
