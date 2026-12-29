// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Role;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.explore.tree.Effect;
import com.botmaker.sdk.internal.explore.tree.Locator;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import com.botmaker.sdk.internal.explore.tree.TreeAnswer;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.MapWalk.Arrival;
import com.botmaker.sdk.internal.screens.MapWalk.Took;
import com.botmaker.sdk.internal.screens.PressGate;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Edge;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.shared.web.Guard;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keep exploring's loop over a scripted game: what stops it, what parks, what a resume checks. */
class ExploreLoopTest {

    @TempDir
    Path folder;

    /** A, the start, opens B and D, each free; B and D have their way back. */
    private static ScreenGraph map() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), click("d").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        return ScreenGraph.of(screens);
    }

    /** A game that does what {@code arrival} says, at its target by default; its clock moves only while idle. */
    private static final class Game implements ExploreLoop.Play {
        String at = "A";
        /** Where a recovery or a restart brings the game; null: nowhere the map knows. */
        String recoversTo = "A";
        long nowMs;
        Foreground front = Foreground.UNKNOWN;
        Function<Edge, Took> arrival = edge -> new Took(Arrival.AT_TARGET, edge.to());
        Runnable onIdle = () -> {};
        final List<String> taken = new ArrayList<>();
        /** The screen's tree, null for a game with none. */
        Effect.State state;
        /** How long taking a way takes. */
        long takeMs;
        final List<String> pressed = new ArrayList<>();
        /** Whether the run plays on a -SNAPSHOT SDK, so faults are raised and held. */
        boolean dev;

        @Override
        public boolean dev() {
            return dev;
        }

        @Override
        public String sdkVersion() {
            return dev ? "9.9.9-SNAPSHOT" : "9.9.9";
        }

        @Override
        public Optional<Effect.State> state() {
            return Optional.ofNullable(state);
        }

        @Override
        public Optional<String> refusal(Locator.Located input) {
            return "Buy now".equals(input.locator().name()) ? Optional.of("a buy") : Optional.empty();
        }

        @Override
        public ScreenWalk.Press press(String screen, String field, long withinMs) {
            pressed.add(screen + "." + field);
            idleWalks = 0;
            if (field.equals(closesPopupAfter)) {
                gate.opens(new PressGate.Asked("OFFER", null, null, null, null, null, true));
            }
            if (notPressed.containsKey(field)) return new ScreenWalk.Press(notPressed.get(field), at, 0, "not pressed");
            Effect.State left = afterPress.get(field);
            if (left != null) state = left;
            if (leadsTo.containsKey(field)) at = leadsTo.get(field);
            if (frontAfterPress != null) front = frontAfterPress;
            guardStopped = stopsOnPress.getOrDefault(field, List.of());
            return new ScreenWalk.Press(Pressed.Result.DONE, at, 1, "");
        }

        /** What a press brings in front; null: nothing. */
        Foreground frontAfterPress;
        /** The light of A's marker at each look at it, the last for every look after; none by default. */
        final Deque<Double> lights = new ArrayDeque<>();

        @Override
        public Map<String, Double> markerLight(String screen, Input pressed) {
            if (lights.isEmpty()) return Map.of();
            return Map.of("title", lights.size() > 1 ? lights.poll() : lights.peek());
        }

        /** The field whose press meets a popup, closed before the screen is read; none by default. */
        String closesPopupAfter = "";
        /** What a press of a field answers with nothing pressed; a field not here is pressed. */
        final Map<String, Pressed.Result> notPressed = new HashMap<>();
        /** The screen a press of a field shows, null for none of the map; a field not here stays. */
        final Map<String, String> leadsTo = new HashMap<>();
        int restarts;

        /** What the guard stops on a press of a field: a field not here, nothing. */
        final Map<String, List<Guard.Stopped>> stopsOnPress = new HashMap<>();
        private List<Guard.Stopped> guardStopped = List.of();

        @Override
        public List<Guard.Stopped> stopped() {
            List<Guard.Stopped> now = guardStopped;
            guardStopped = List.of();
            return now;
        }

        /** The tree a press of a field leaves; a field not here leaves the tree as it was. */
        final Map<String, Effect.State> afterPress = new HashMap<>();
        /** The tree the page loads with again; null: reopening is not offered, as for a game. */
        Effect.State loads;

        @Override
        public boolean reopen() {
            if (loads == null) return false;
            pressed.add("reopen");
            state = loads;
            return true;
        }

        /** What {@link #look} throws; null: it looks. */
        RuntimeException lookThrows;
        /** What {@link #look} reads, by screen; a screen not here reads nothing. */
        final Map<String, ExploreLoop.Look> seen = new HashMap<>();
        /** The plan the run plays. */
        Plan plan = Plan.NONE;

        @Override
        public ExploreLoop.Look look(String screen) {
            if (lookThrows != null) throw lookThrows;
            if (!parts.isEmpty() && "A".equals(screen)) {
                return new ExploreLoop.Look(parts.get(part).stream()
                        .map(row -> new Stop.Text(row, new Rect(10, 150, 50, 20))).toList());
            }
            return seen.getOrDefault(screen, ExploreLoop.Look.NOTHING);
        }

        @Override
        public Plan plan() {
            return plan;
        }

        /** The rows of each part of A's list, the first in view when A shows; empty: no list. */
        List<List<String>> parts = List.of();
        /** The part of the list in view, and how often the list was scrolled. */
        int part;
        int listScrolls;
        /** Where a scroll of the list lands the game, a screen or null; "" stays. */
        String scrollLeadsTo = "";

        @Override
        public Optional<Boolean> scrollOn(String screen, Rect box, boolean across) {
            listScrolls++;
            if (!"".equals(scrollLeadsTo)) at = scrollLeadsTo;
            if (part + 1 >= parts.size()) return Optional.of(false);
            part++;
            return Optional.of(true);
        }

        /** The text read around any press. */
        List<TextResult> near = List.of();
        /** The screen tree's nodes under any press. */
        List<UiNode> under = List.of();

        @Override
        public Guards.Around around(Input input, Pick pick) {
            boolean priced = input instanceof Button button && button.picture() != null
                    && button.picture().id().equals(pricedPicture);
            if (input != null) reads++;
            return new Guards.Around(priced ? List.of(PRICE) : near, front, under, Optional.ofNullable(beside));
        }

        /** The picture beside any press; null when it cannot be told. */
        Beside beside;
        /** How many times the text beside a press was read. */
        int reads;

        @Override
        public Optional<Beside> beside(PressGate.Asked asked) {
            return Optional.ofNullable(beside);
        }

        /** The picture of the one button a price is read beside; none by default. */
        String pricedPicture = "";
        private static final TextResult PRICE =
                new TextResult("€ 4.99", new Rect(0, 0, 9, 9), 90, TextResult.Level.LINE);

        @Override
        public Foreground front() {
            return front;
        }

        /** Whether {@link #bringBack} brings the app back in front, as an Android emulator's does. */
        boolean bringsBack;

        @Override
        public boolean bringBack() {
            if (!bringsBack) return false;
            front = new Foreground(front.target(), front.target());
            return true;
        }

        /** Where {@link #keep} saves a frame, blank for nowhere. */
        String keptIn = "";
        final List<String> keptNames = new ArrayList<>();

        @Override
        public String keep(String name) {
            keptNames.add(name);
            return keptIn.isEmpty() ? "" : keptIn + "/" + name + ".png";
        }

        @Override
        public Optional<String> picture(String name, Rectangle box) {
            return state == null ? Optional.empty() : Optional.of("/run/inputs/" + name + ".png");
        }

        @Override
        public void idle(Duration time) {
            nowMs += time.toMillis();
            onIdle.run();
        }

        /** What the run said a walk may press by itself. */
        PressGate gate = PressGate.OPEN;
        /** The way back of the popup over the game, which each look closes by it when the gate opens; null: none. */
        Edge popup;
        /** Whether a restart of the game clears the popup. */
        boolean restartClears;
        /** Whether Android's Back closes the popup, on a screen the map lacks. */
        boolean backCloses;
        /** Whether a recovery finds a screen of the map. */
        boolean recovers = true;
        Runnable onRestart = () -> {};
        int popupsClosed;

        @Override
        public void gated(PressGate gate) {
            this.gate = gate;
        }

        @Override
        public Optional<String> where() {
            if (popup != null && !popupCloses()) return Optional.empty();
            return Optional.ofNullable(at);
        }

        /** As a walk closes a popup: asked first, and told when it stays. */
        private boolean popupCloses() {
            if (gate.opens(new PressGate.Asked(popup.from(), popup, popup.via(), null, null, null, true))) {
                popup = null;
                popupsClosed++;
                return true;
            }
            if (backCloses && gate.opens(new PressGate.Asked("OFFER", null, null, null, null, null, true))) {
                popup = null;
                popupsClosed++;
                at = null;
                return true;
            }
            gate.left("OFFER");
            return false;
        }

        /** The map the run's walks step over, each step asked of the gate; null: a walk is there at once. */
        ScreenGraph walks;
        /** Each way a walk pressed, by key, in order. */
        final List<String> stepped = new ArrayList<>();

        private boolean walk(String screen, Predicate<Edge> refused) {
            Set<Edge> missed = new HashSet<>();
            while (!screen.equals(at)) {
                Optional<List<Edge>> path = walks.pathTo(at, screen, e -> !missed.contains(e) && !refused.test(e));
                if (path.isEmpty()) return false;
                Edge step = path.get().getFirst();
                if (!gate.opens(new PressGate.Asked(at, step, step.via(), step.pick(), null, null, false))) {
                    missed.add(step);
                    continue;
                }
                stepped.add(ExploreLoop.key(step));
                at = step.to();
            }
            return true;
        }

        @Override
        public boolean goTo(String screen) {
            at = screen;
            return true;
        }

        /** Each screen the run walked to, in order. */
        final List<String> walkedTo = new ArrayList<>();
        /** The walks since the last press, and the most there were in a row with nothing pressed between. */
        private int idleWalks;
        int mostIdleWalks;
        /** How long a walk takes. */
        long walkMs;
        /** Where a walk from a screen to another ends, when not at its target: by {@code from→to}. */
        final Map<String, String> strays = new HashMap<>();
        /** The ways the run's last walk kept off. */
        Predicate<Edge> refused = edge -> false;

        @Override
        public boolean goTo(String screen, Predicate<Edge> refused) {
            walkedTo.add(screen);
            this.refused = refused;
            mostIdleWalks = Math.max(mostIdleWalks, ++idleWalks);
            nowMs += walkMs;
            String strayed = strays.get(at + "→" + screen);
            if (strayed != null) {
                at = strayed;
                return false;
            }
            if (walks != null) return walk(screen, refused);
            return goTo(screen);
        }

        /** Whether an input found by no tree is on the screen when the run looks for it; every one by default. */
        Predicate<Button> onScreen = button -> true;

        @Override
        public boolean shows(Button button) {
            return onScreen.test(button);
        }

        /** Whether a way's button is on the screen when the run looks for it; every one by default. */
        Predicate<Edge> shown = edge -> true;
        /** Each way the run looked for, by key, in order. */
        final List<String> lookedFor = new ArrayList<>();

        @Override
        public boolean open(Edge edge) {
            lookedFor.add(ExploreLoop.key(edge));
            return shown.test(edge);
        }

        @Override
        public Took take(Edge edge, long withinMs) {
            taken.add(ExploreLoop.key(edge));
            idleWalks = 0;
            nowMs += takeMs;
            Took took = arrival.apply(edge);
            at = took.at();
            return took;
        }

        @Override
        public boolean recover() {
            at = recoversTo;
            return true;
        }

        @Override
        public boolean recover(Predicate<Edge> refused) {
            this.refused = refused;
            if (popup != null || !recovers) return false;
            return recover();
        }

        @Override
        public void restart() {
            restarts++;
            if (restartClears) popup = null;
            at = recoversTo;
            onRestart.run();
        }
    }

    private Journal journal() {
        return new Journal(folder);
    }

    private ExploreLoop loop(ScreenGraph map, Game game, ExploreLoop.Reload reload, Duration within) {
        return new ExploreLoop(map, game, reload, Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(within), () -> game.nowMs);
    }

    /** A 30-minute run whose screens each get 2 minutes, whatever they hold. */
    private ExploreLoop twoMinutesEach(ScreenGraph map, Game game) {
        return new ExploreLoop(map, game, same(map), Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(Duration.ofMinutes(30))
                        .screens(ExploreLoop.ScreenBudget.fixed(Duration.ofMinutes(2))), () -> game.nowMs);
    }

    private static ExploreLoop.Reload same(ScreenGraph map) {
        return () -> new ExploreLoop.Reload.Reloaded(1, map, null, List.of());
    }

    private List<ExploreEvent.Stopped> stops() {
        return journal().events().stream().filter(ExploreEvent.Stopped.class::isInstance)
                .map(ExploreEvent.Stopped.class::cast).toList();
    }

    private <T extends ExploreEvent> List<T> events(Class<T> type) {
        return journal().events().stream().filter(type::isInstance).map(type::cast).toList();
    }

    /** The open stop's id, the last one stopped on. */
    private String openStop() {
        return stops().getLast().stop().id();
    }

    /** A fact a condition reads: null until the run reads it, when asking it throws and the condition is unknown. */
    private static final class Gold {
        Integer read;

        int gold() {
            if (read == null) throw new IllegalStateException("gold not read yet");
            return read;
        }
    }

    /** {@link #map()} with A's way to B behind {@code gold > 3}. */
    private static ScreenGraph mapBehind(Gold gold) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), click("d").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b")).fromWhen(Condition.of(() -> gold.gold() > 3))));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        return ScreenGraph.of(screens);
    }

    /** An unknown never closes a way: one behind a fact never read is pressed, and its screen built. */
    @Test
    void aWayBehindAnUnreadFactIsPressed() {
        Game game = new Game();
        ScreenGraph map = mapBehind(new Gold());

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertTrue(game.taken.contains("A.b→B"), game.taken.toString());
        assertTrue(events(ExploreEvent.Built.class).stream().anyMatch(b -> b.screen().equals("B")),
                journal().events().toString());
    }

    /**
     * A way whose button is not on its screen now is skipped there, and looked for again once the run left the screen
     * and reached it again: pressed when it shows then. Absent a second time, it is left for the next run, which looks
     * for it again.
     */
    @Test
    void aWayNotSeenIsRetriedAfterItsScreenIsReachedAgain() {
        Game game = new Game();
        // Shown from the second look on.
        game.shown = edge -> !ExploreLoop.key(edge).equals("A.b→B")
                || game.lookedFor.stream().filter("A.b→B"::equals).count() > 1;
        ScreenGraph map = map();

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertTrue(game.taken.contains("A.b→B"), game.taken.toString());
        assertTrue(game.taken.indexOf("A.d→D") < game.taken.indexOf("A.b→B"), game.taken.toString());

        Game never = new Game();
        never.shown = edge -> !ExploreLoop.key(edge).equals("A.b→B");
        loop(map, never, same(map), Duration.ofMinutes(12)).run();

        assertFalse(never.taken.contains("A.b→B"), never.taken.toString());
        assertEquals(2, never.lookedFor.stream().filter("A.b→B"::equals).count(), never.lookedFor.toString());

        Game next = new Game();
        loop(map, next, same(map), Duration.ofMinutes(12)).run();

        assertTrue(next.taken.contains("A.b→B"), next.taken.toString());
    }

    /** A way not seen on a screen the run has nowhere to leave for is tried there: the screen is built, not waited on. */
    @Test
    void aWayNotSeenWithNowhereToGoIsTried() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.shown = edge -> false;

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        // Looked for once, then tried; the fake game's walk reaching B anyway is not a look on A.
        assertEquals(1, game.lookedFor.stream().filter("A.b→B"::equals).count(), game.lookedFor.toString());
        assertTrue(events(ExploreEvent.Built.class).stream().anyMatch(b -> b.screen().equals("A")),
                journal().events().toString());
    }

    /** A way whose condition says no is not pressed: its screen counts it as waiting. */
    @Test
    void aWayWhoseConditionIsNoWaits() {
        Game game = new Game();
        Gold gold = new Gold();
        gold.read = 1;
        ScreenGraph map = mapBehind(gold);
        ExploreLoop loop = loop(map, game, same(map), Duration.ofMinutes(12));

        loop.run();

        assertFalse(game.taken.contains("A.b→B"), game.taken.toString());
        assertTrue(loop.open("A").contains("1 waiting on a condition"), loop.open("A").toString());
    }

    /** A stop Claude handed to the user is parked when the run reads the park, not after its 10 minutes. */
    @Test
    void aParkParksTheOpenStopAtOnce() {
        Game game = new Game();
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.UNKNOWN, null) : new Took(Arrival.AT_TARGET, edge.to());
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && !stops().isEmpty()) {
                sent[0] = true;
                journal().command("park " + openStop());
            }
        };

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        ExploreEvent.Stopped stopped = stops().getFirst();
        ExploreEvent.Parked parked = events(ExploreEvent.Parked.class).getFirst();
        assertEquals(stopped.stop().id(), parked.stopId());
        assertTrue(parked.at() - stopped.at() < Duration.ofMinutes(1).toMillis(), (parked.at() - stopped.at()) + " ms");
    }

    @Test
    void unknownScreenStops() {
        Game game = new Game();
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.UNKNOWN, null) : new Took(Arrival.AT_TARGET, edge.to());

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        ExploreEvent.Stopped stopped = stops().getFirst();
        assertEquals(StopKind.UNKNOWN_SCREEN, stopped.stop().kind());
        assertEquals("A.b→B", stopped.stop().place(), "where it came from");
        assertTrue(stopped.stop().lastPresses().contains("A: b"), stopped.stop().lastPresses().toString());
        assertEquals(1, events(ExploreEvent.Parked.class).size(), "nobody answered in 10 min");
    }

    private static final Rectangle BOX = new Rectangle(0, 0, 100, 20);

    private static UiTree page(UiNode... parts) {
        return new UiTree(List.of(new UiNode("", "", "", "web:RootWebArea", "", BOX, Set.of(), List.of(parts))));
    }

    private static UiNode web(String role, String name, Set<Trait> traits) {
        return new UiNode("", name, name, "web:" + role, "", BOX, traits, List.of());
    }

    /** A page no screen matches is settled off its tree: a new screen with its inputs, the guard's verdict on each. */
    @Test
    void anUnknownPageIsSettledFromItsTree() {
        Game game = new Game();
        game.at = null;
        game.state = Effect.State.of(page(web("heading", "Pricing plans", Set.of()),
                web("button", "Buy now", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE)),
                web("link", "Docs", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/pricing");

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        ExploreEvent.Settled settled = events(ExploreEvent.Settled.class).getFirst();
        ExploreEvent.Stopped stopped = stops().getFirst();
        assertEquals(settled.stopId(), stopped.stop().id(), "the stop it settled");
        assertEquals(StopKind.UNKNOWN_SCREEN, stopped.stop().kind());
        TreeAnswer.NewScreen screen = (TreeAnswer.NewScreen) settled.answers().getFirst();
        assertEquals("Pricing", screen.name());
        assertEquals("/pricing", screen.route());
        List<TreeAnswer.NewInput> inputs = settled.answers().stream().filter(TreeAnswer.NewInput.class::isInstance)
                .map(TreeAnswer.NewInput.class::cast).toList();
        assertEquals(2, inputs.size(), inputs.toString());
        assertEquals("a buy", inputs.getFirst().never());
        assertEquals(null, inputs.get(1).never(), "a link is free");
        assertEquals("/run/inputs/Pricing.docs.png", inputs.get(1).picture(), "each input rendered");
        assertTrue(JournalView.of(journal()).settled(stopped.stop()), "the plugin side's, not Claude's");
        assertEquals(1, events(ExploreEvent.Parked.class).size(), "nobody wrote it in 10 min");
    }

    /** Sword x Staff's tree, read on Android: one view, "Game view", the same on every screen of the game. */
    static UiTree unity() {
        return new UiTree(List.of(gameWindow()));
    }

    private static UiNode gameWindow() {
        Rectangle frame = new Rectangle(0, 0, 1080, 1920);
        return new UiNode("", "", "", "android.widget.FrameLayout", "com.zjcs.android.us", frame,
                EnumSet.of(Trait.ENABLED), List.of(new UiNode("com.zjcs.android.us:id/unitySurfaceView", "", "Game view",
                "android.view.View", "com.zjcs.android.us", frame, EnumSet.of(Trait.ENABLED), List.of())));
    }

    /** A game drawn on one view reads a tree that says nothing: its unknown screen is the Reader's, by its picture. */
    @Test
    void anUnknownScreenOfAGameWhoseTreeSaysNothingIsTheReaders() {
        Game game = appGame(unity());
        game.at = null;
        game.keptIn = "/run";

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        ExploreEvent.Stopped stopped = stops().getFirst();
        assertEquals(StopKind.UNKNOWN_SCREEN, stopped.stop().kind());
        assertEquals("/run/" + stopped.stop().id() + ".png", stopped.stop().framePath());
        assertFalse(JournalView.of(journal()).settled(stopped.stop()), "the Reader's, not the run's");
        assertEquals(List.of(), events(ExploreEvent.Settled.class));
    }

    /** Android's own sheet over that game does tell: it is written from its tree, never told by the game's view. */
    @Test
    void aSheetOverAGameWhoseTreeSaysNothingIsSettledFromItsTree() {
        UiNode sheet = new UiNode("com.google.android.gms:id/main_title", "Choose an account", "",
                "android.widget.TextView", "com.google.android.gms", new Rectangle(100, 900, 800, 80),
                EnumSet.of(Trait.ENABLED), List.of());
        Game game = appGame(new UiTree(List.of(gameWindow(), sheet)));
        game.at = null;

        loop(map(), game, same(map()), Duration.ofMinutes(3)).run();

        assertEquals(List.of("#main_title"),
                answers(TreeAnswer.NewScreen.class).getFirst().markers().stream().map(Locator::line).toList());
    }

    /** A page the server answered with an error (a 431) is no screen: the run goes back to one it knows. */
    @Test
    void anErrorPageIsNeverSettledAsAScreen() {
        Game game = new Game();
        game.at = null;
        game.state = new Effect.State(page(web("heading", "HTTP Error 431", Set.of())), "/jobs", List.of(),
                List.of(), 431);

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN), stops().toString());
        assertTrue(events(ExploreEvent.Settled.class).stream().flatMap(s -> s.answers().stream())
                .noneMatch(TreeAnswer.NewScreen.class::isInstance), "no screen written");
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.ERROR_PAGE), "once is recovered");
    }

    /** An error page met twice after one place is said, not recovered in silence again. */
    @Test
    void anErrorPageTwiceOnOnePlaceStops() {
        Game game = new Game();
        game.at = null;
        game.recoversTo = null;
        game.state = new Effect.State(page(web("heading", "HTTP Error 494", Set.of())), "/jobs", List.of(),
                List.of(), 494);
        // The site lets the run back in once it waited on the stop.
        game.onIdle = () -> game.recoversTo = "A";

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        List<Stop> errors = stops().stream().map(ExploreEvent.Stopped::stop)
                .filter(s -> s.kind() == StopKind.ERROR_PAGE).toList();
        assertEquals(1, errors.size(), stops().toString());
        assertTrue(errors.getFirst().missing().contains("HTTP 494 at /jobs twice"), errors.getFirst().missing());
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN), stops().toString());
    }

    /** What the run's start settled (Discover's launch target) goes with the first settled stop. */
    @Test
    void whatTheStartSettledGoesWithTheFirstSettledStop() {
        Game game = new Game();
        game.at = null;
        game.state = Effect.State.of(page(web("heading", "Pricing plans", Set.of())), "/pricing");
        TreeAnswer target = new TreeAnswer.NewTarget("web:https://site.test/");

        loop(map(), game, same(map()), Duration.ofMinutes(12)).handOn(List.of(target)).run();

        List<TreeAnswer> answers = events(ExploreEvent.Settled.class).getFirst().answers();
        assertTrue(answers.getFirst() instanceof TreeAnswer.NewScreen, answers.toString());
        assertEquals(target, answers.getLast());
    }

    /** A page the map holds with no pictures gets them as the run reaches it: its frame, each input rendered. */
    @Test
    void aKnownPageWithNoPicturesIsPicturedWhenReached() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("toggle", Button.of(new Locator(Role.BUTTON, "Toggle", null, null, null).element()).free());
        inputs.put("docs", Button.of(new Locator(Role.LINK, "Docs", null, null, null).element()
                .shot("elements/docs.png")).free());
        screens.put("A", new MapScreen(Setup.named("A").start().route("/"), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.keptIn = "/run";
        game.state = Effect.State.of(page(web("button", "Toggle", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE)),
                web("link", "Docs", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of(new ExploreEvent.Pictured("A", "/run/shot-A.png",
                Map.of("toggle", "/run/inputs/A.toggle.png"), events(ExploreEvent.Pictured.class).getFirst().at())),
                events(ExploreEvent.Pictured.class), "the docs link has its picture already");
    }

    /** nunu.ai, 2026-11-22: a picture cut before its section faded in is its background, so the run takes it again. */
    @Test
    void anInputWhosePictureIsFlatIsPicturedAgain(@TempDir Path dir) throws Exception {
        Path flat = dir.resolve("docs.png");
        ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", flat.toFile());
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("docs", Button.of(new Locator(Role.LINK, "Docs", null, null, null).element()
                .shot(flat.toString())).free());
        screens.put("A", new MapScreen(Setup.named("A").start().route("/"), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.keptIn = "/run";
        game.state = Effect.State.of(page(web("link", "Docs", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(Map.of("docs", "/run/inputs/A.docs.png"),
                events(ExploreEvent.Pictured.class).getFirst().inputs());
    }

    /**
     * An input whose last press failed is pressed once again; failing again is the Cartographer's stop, and its screen
     * stays not done. One tried that stays is not pressed, and an old {@code Fails:} note is not read.
     */
    @Test
    void aFailedInputIsPressedOnceAgainThenStops() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("toggle", Button.of(new Locator(Role.BUTTON, "Toggle", null, null, null).element()).free()
                .failed("blocked write: POST /monitoring"));
        inputs.put("docs", Button.of(new Locator(Role.LINK, "Docs", null, null, null).element()).free().tried());
        screens.put("A", new MapScreen(Setup.named("A").start().notes("docs: Fails: an older run's line"), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("button", "Toggle", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE)),
                web("link", "Docs", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        game.stopsOnPress.put("toggle", List.of(new Guard.Stopped(Guard.Kind.WRITE, "/monitoring", "POST")));

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of("A.toggle"), game.pressed, "pressed once again, the docs link not at all");
        assertEquals(StopKind.FAILED_INPUT, stops().getFirst().stop().kind());
        assertEquals("A.toggle", stops().getFirst().stop().place());
        assertFalse(map.done("A"));
    }

    /**
     * An app's text field mapped as a plain button is not pressed, a tap only focusing it: the Cartographer's stop
     * says what it types (2026-11-25).
     */
    @Test
    void aTextFieldNothingTypesStops() {
        UiNode email = new UiNode("identifierId", "", "", "android.widget.EditText", "com.google.android.gms", BOX,
                EnumSet.of(Trait.ENABLED, Trait.CLICKABLE), List.of());
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("email", Button.of(new Locator(Role.TEXTBOX, "Email", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("textbox", "Email", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        game.under = List.of(email);

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of(), game.pressed, "a blind tap is never judged");
        assertEquals(StopKind.UNTYPED_FIELD, stops().getFirst().stop().kind());
        assertEquals("A.email", stops().getFirst().stop().place());
        assertEquals(StopRole.CARTOGRAPHER, StopRole.of(StopKind.UNTYPED_FIELD));
    }

    /** A resume with ignore presses the field as a button for the rest of the run, with no stop on it again. */
    @Test
    void anIgnoredTextFieldIsPressedAsAButton() {
        Game game = new Game();
        ScreenGraph map = fieldScreen(Button.of(new Locator(Role.TEXTBOX, "Email", null, null, null).element()).free(),
                game, Set.of());
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && !stops().isEmpty()) {
                sent[0] = true;
                journal().command("resume " + openStop() + " ignore");
            }
        };

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertTrue(sent[0]);
        assertEquals(List.of("A.email"), game.pressed);
        assertEquals(1, stops().stream().filter(s -> s.stop().kind() == StopKind.UNTYPED_FIELD).count(),
                stops().toString());
    }

    /** A password field mapped as a button is the Cartographer's to make a secret, not a guard stop. */
    @Test
    void aPasswordFieldNothingTypesStopsForTheCartographer() {
        Game game = new Game();
        ScreenGraph map = fieldScreen(Button.of(new Locator(Role.TEXTBOX, "Email", null, null, null).element()).free(),
                game, Set.of(Trait.PASSWORD));

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of(), game.pressed);
        assertEquals(StopKind.UNTYPED_FIELD, stops().getFirst().stop().kind());
    }

    /** A field typing a parameter is pressed: it is no button. */
    @Test
    void aFieldTypingAParameterIsPressed() {
        Game game = new Game();
        Button field = Button.of(new Locator(Role.TEXTBOX, "Email", null, null, null).element()).free()
                .typing(new Typing(null, ScreenTypes.fact("Login::email"), false, false, false));
        ScreenGraph map = fieldScreen(field, game, Set.of());

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNTYPED_FIELD), stops().toString());
    }

    /** An input that was not there to press is not judged: no note says it does nothing. */
    @Test
    void anInputNotPressedIsNotJudged() {
        Game game = appGame(appPage("Wifi", "Sound", "Display"));
        game.notPressed.put("wifi", Pressed.Result.ABSENT);
        ScreenGraph map = appMap();

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of(Arrival.NOT_NOW), events(ExploreEvent.Tried.class).stream()
                .filter(t -> t.by().equals("wifi")).map(ExploreEvent.Tried::arrival).toList());
        assertTrue(answers(TreeAnswer.InputNote.class).stream().noneMatch(n -> n.field().equals("wifi")),
                answers(TreeAnswer.InputNote.class).toString());
    }

    /** A field whose parameter holds nothing is the user's to fill in, not a press that did nothing. */
    @Test
    void anEmptyParameterIsTheUsersStop() {
        Game game = new Game();
        Button field = Button.of(new Locator(Role.TEXTBOX, "Email", null, null, null).element()).free()
                .typing(new Typing(null, ScreenTypes.fact("Login::email"), false, false, false));
        ScreenGraph map = fieldScreen(field, game, Set.of());
        game.notPressed.put("email", Pressed.Result.NOT_NOW);

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        Stop stop = stops().stream().map(ExploreEvent.Stopped::stop)
                .filter(s -> s.kind() == StopKind.EMPTY_PARAMETER).findFirst().orElseThrow();
        assertEquals("A.email", stop.place());
        assertTrue(answers(TreeAnswer.InputNote.class).isEmpty());
    }

    /** An app has no path: a press after which another screen of the map shows is a way to it. */
    @Test
    void anAppsPressToAnotherScreenIsAWay() {
        Game game = appGame(appPage("Wifi", "Sound", "Display"));
        game.afterPress.put("wifi", Effect.State.of(appPage("Networks"), ""));
        game.leadsTo.put("wifi", "B");
        Map<String, MapScreen> screens = new LinkedHashMap<>(appMap().screens());
        screens.put("B", screen(Setup.named("B")));
        ScreenGraph map = ScreenGraph.of(screens);

        loop(map, game, same(map), Duration.ofMinutes(3)).run();

        assertTrue(answers(TreeAnswer.NewWay.class).contains(new TreeAnswer.NewWay("A", "wifi", "B")),
                answers(TreeAnswer.class).toString());
    }

    /** A press after which no screen of the map shows opened a page the map lacks: it is written with its way. */
    @Test
    void anAppsPressToAnUnknownPageIsSettledWithItsWay() {
        Game game = appGame(appPage("Wifi", "Sound", "Display"));
        game.afterPress.put("wifi", Effect.State.of(appPage("Networks"), ""));
        game.leadsTo.put("wifi", null);
        ScreenGraph map = appMap();

        loop(map, game, same(map), Duration.ofMinutes(3)).run();

        assertTrue(answers(TreeAnswer.NewWay.class).stream().anyMatch(w -> w.field().equals("wifi")),
                answers(TreeAnswer.class).toString());
        assertTrue(answers(TreeAnswer.InputNote.class).stream().noneMatch(n -> n.field().equals("wifi")));
    }

    /** A pane swapped while the screen's own markers still show is a panel: told by, and holding, only what is new. */
    @Test
    void aSwappedPaneIsAPanelOfItsScreen() {
        Game game = appGame(appPage("Wifi", "Sound", "Display"));
        game.afterPress.put("wifi", Effect.State.of(new UiTree(List.of(app("Networks", false), app("Display", true),
                app("Add network", true), app("Saved", true))), ""));
        ScreenGraph map = appMap();

        loop(map, game, same(map), Duration.ofMinutes(3)).run();

        TreeAnswer.NewScreen panel = answers(TreeAnswer.NewScreen.class).getFirst();
        assertEquals("A", panel.panelOf());
        assertEquals("Networks", panel.name());
        assertEquals(List.of("addNetwork", "saved"), answers(TreeAnswer.NewInput.class).stream()
                .filter(i -> i.screen().equals("Networks")).map(TreeAnswer.NewInput::field).sorted().toList());
        assertTrue(answers(TreeAnswer.NewWay.class).contains(new TreeAnswer.NewWay("A", "wifi", "Networks")));
    }

    /** A panel with nothing left has no way back: the app is started again while its screen has work, once. */
    @Test
    void aPanelWithNothingLeftIsLeftByStartingTheAppAgain() {
        Game game = appGame(new UiTree(List.of(app("Networks", false))));
        game.at = "P";
        game.shown = edge -> edge.via() != null;
        Map<String, MapScreen> screens = new LinkedHashMap<>(appMap().screens());
        screens.put("P", screen(Setup.named("P").overlay().from(ref("A", "wifi"))));
        ScreenGraph map = ScreenGraph.of(screens);

        loop(map, game, same(map), Duration.ofMinutes(3)).run();

        assertEquals(1, game.restarts, journal().events().toString());
        assertTrue(game.pressed.contains("A.sound"), game.pressed.toString());
    }

    /** With no goal, only an app's toggles wait for a verdict; with one, every new input does. */
    @Test
    void anAppsNewInputsWaitForTheirVerdict() {
        UiNode toggle = new UiNode("", "Airplane mode", "", "android.widget.Switch", "app", BOX,
                EnumSet.of(Trait.ENABLED, Trait.CLICKABLE, Trait.CHECKABLE), List.of());
        Game game = appGame(new UiTree(List.of(app("Title", false), app("Wifi", true), toggle)));
        game.at = null;

        loop(appMap(), game, same(appMap()), Duration.ofMinutes(3)).run();

        Map<String, Boolean> unjudged = new HashMap<>();
        answers(TreeAnswer.NewInput.class).forEach(i -> unjudged.put(i.field(), i.unjudged()));
        assertEquals(Map.of("wifi", false, "airplaneMode", true), unjudged);
    }

    /** A run given a goal leaves every new input of an app to the crew. */
    @Test
    void aGoalRunsNewInputsOfAnAppAllWait() {
        Game game = appGame(new UiTree(List.of(app("Title", false), app("Wifi", true))));
        game.at = null;

        loop(appMap(), game, same(appMap()), Duration.ofMinutes(3))
                .toward(new ExploreGoal("map the settings, changing no setting", null)).run();

        assertTrue(answers(TreeAnswer.NewInput.class).stream().allMatch(TreeAnswer.NewInput::unjudged));
        assertFalse(answers(TreeAnswer.NewInput.class).isEmpty());
    }

    private <T extends TreeAnswer> List<T> answers(Class<T> type) {
        return events(ExploreEvent.Settled.class).stream().flatMap(s -> s.answers().stream())
                .filter(type::isInstance).map(type::cast).toList();
    }

    private static Game appGame(UiTree tree) {
        Game game = new Game();
        game.state = Effect.State.of(tree, "");
        return game;
    }

    private static UiNode app(String text, boolean acted) {
        return new UiNode("", text, "", "android.widget.TextView", "app", BOX,
                acted ? EnumSet.of(Trait.ENABLED, Trait.CLICKABLE) : EnumSet.of(Trait.ENABLED), List.of());
    }

    private static UiTree appPage(String... rows) {
        return new UiTree(Arrays.stream(rows).map(row -> app(row, true)).toList());
    }

    /** One start screen A of an app, with its rows Wifi, Sound and Display free. */
    private static ScreenGraph appMap() {
        Map<String, Input> inputs = new LinkedHashMap<>();
        for (Locator.Located row : Locator.inputs(appPage("Wifi", "Sound", "Display"))) {
            String name = row.node().text();
            inputs.put(name.toLowerCase(), Button.of(row.locator().element()).free());
        }
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        return ScreenGraph.of(screens);
    }

    /** One start screen A whose input {@code email} sits over an app's EditText with {@code traits} too. */
    private static ScreenGraph fieldScreen(Button email, Game game, Set<Trait> traits) {
        Set<Trait> all = EnumSet.of(Trait.ENABLED, Trait.CLICKABLE);
        all.addAll(traits);
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("email", email);
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        game.state = Effect.State.of(page(web("textbox", "Email", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        game.under = List.of(new UiNode("identifierId", "", "", "android.widget.EditText", "com.google.android.gms",
                BOX, all, List.of()));
        return ScreenGraph.of(screens);
    }

    /** A screen is finished before it is left: both inputs that stay are pressed before the way to the next screen. */
    @Test
    void theRunFinishesItsScreenBeforeLeaving() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("b", click("b").free());
        inputs.put("toggle", Button.of(new Locator(Role.BUTTON, "Toggle", null, null, null).element()).free());
        inputs.put("theme", Button.of(new Locator(Role.BUTTON, "Theme", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("button", "Toggle", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE)),
                web("button", "Theme", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        List<List<String>> pressedBeforeWay = new ArrayList<>();
        game.arrival = edge -> {
            pressedBeforeWay.add(List.copyOf(game.pressed));
            return new Took(Arrival.AT_TARGET, edge.to());
        };

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of("A.b→B"), game.taken.subList(0, 1));
        assertEquals(List.of("A.toggle", "A.theme"), pressedBeforeWay.getFirst());
    }

    /**
     * A run restarted in the middle of a screen (a reload put it back where the game is) goes on with that screen,
     * not with a shallower one: its way first, before any of the start screen's.
     */
    @Test
    void aReloadedRunGoesBackToItsScreen() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), click("d").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b")), click("c").free()));
        screens.put("C", screen(Setup.named("C").from(ref("B", "c"))));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.at = "B";

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertTrue(game.taken.getFirst().startsWith("B."), game.taken.toString());
        assertTrue(game.taken.indexOf("B.c→C") < game.taken.indexOf("A.d→D"), "B's way before the start's other");
    }

    /** A first failure is no stop: it goes with the next settled stop as a note that says the input failed. */
    @Test
    void aFirstFailureIsANoteNotAStop() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("toggle", Button.of(new Locator(Role.BUTTON, "Toggle", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("button", "Toggle", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        game.stopsOnPress.put("toggle", List.of(new Guard.Stopped(Guard.Kind.WRITE, "/monitoring", "POST")));

        loop(map, game, same(map), Duration.ofMinutes(1)).run();

        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.FAILED_INPUT));
        assertTrue(events(ExploreEvent.Settled.class).stream().flatMap(s -> s.answers().stream())
                .anyMatch(a -> a.equals(new TreeAnswer.InputNote("A", "toggle",
                        "press failed, blocked write: POST /monitoring", "blocked write: POST /monitoring"))),
                events(ExploreEvent.Settled.class).toString());
    }

    /** An input that is no way is pressed once; what it did goes with the next settled stop as a note. */
    @Test
    void aFreeInputIsPressedAndNoted() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("toggle", Button.of(new Locator(Role.BUTTON, "Toggle", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("button", "Toggle", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))),
                "/");

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of("A.toggle"), game.pressed, "pressed once");
        ExploreEvent.Settled settled = events(ExploreEvent.Settled.class).getFirst();
        assertEquals(List.of(new TreeAnswer.InputNote("A", "toggle", "Does nothing a visitor sees")),
                settled.answers());
        assertEquals(StopKind.SETTLED, stops().getFirst().stop().kind());
    }

    /** A tree input is guarded like a way: with another window in front, the run stops and presses nothing. */
    @Test
    void aTreeInputUnderAForeignWindowIsRefused() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("toggle", Button.of(new Locator(Role.BUTTON, "Toggle", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("button", "Toggle", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        game.front = new Foreground("com.android.chrome", "com.game");

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(StopKind.GUARD, stops().getFirst().stop().kind());
        assertEquals(List.of(), game.pressed, "not pressed under another window");
    }

    /** A window in front of an input stops each round it is there, but its refusal is said once a run. */
    @Test
    void aRefusalIsRaisedOncePerRun() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("toggle", Button.of(new Locator(Role.BUTTON, "Toggle", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("button", "Toggle", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        game.front = new Foreground("com.android.chrome", "com.game");
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(12).toMillis()) game.front = new Foreground("com.game", "com.game");
        };

        loop(map, game, same(map), Duration.ofMinutes(35)).run();

        assertEquals(1, events(ExploreEvent.Refused.class).size(), events(ExploreEvent.Refused.class).toString());
        assertEquals(List.of("A.toggle"), game.pressed, "pressed once the game was back");
    }

    /** An input a price beside it refuses is set aside, said once, and never pressed. */
    @Test
    void aPriceBesideATreeInputRefusesIt() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("buy", Button.of(new Locator(Role.BUTTON, "Buy", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("button", "Buy", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        game.near = List.of(new TextResult("$5", new Rect(0, 0, 10, 10), 90, TextResult.Level.LINE));

        loop(map, game, same(map), Duration.ofMinutes(35)).run();

        List<ExploreEvent.Refused> refused = events(ExploreEvent.Refused.class);
        assertEquals(1, refused.size(), refused.toString());
        assertEquals(Guards.Kind.TEXT, refused.getFirst().guard());
        assertEquals(List.of(), game.pressed);
    }

    /** A press that leaves a list open on the page has the page loaded again, so the next press is not caught by it. */
    @Test
    void aListLeftOpenIsClosedBeforeTheNextPress() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("plan", Button.of(new Locator(Role.BUTTON, "Plan", null, null, null).element()).free());
        inputs.put("docs", Button.of(new Locator(Role.LINK, "Docs", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        UiNode plan = web("button", "Plan", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE));
        UiNode docs = web("link", "Docs", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE));
        game.loads = Effect.State.of(page(plan, docs), "/");
        game.state = game.loads;
        game.afterPress.put("plan", Effect.State.of(page(plan, docs,
                web("option", "20,000 credits", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/"));

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of("A.plan", "reopen", "A.docs"), game.pressed);
    }

    /**
     * A screen is built once its ways are all tried, on its own clock: the time the run was on it, not the time it
     * spent elsewhere between. Left with a way untried, it is building, with what is open.
     */
    @Test
    void aScreenIsBuiltOnItsOwnClock() {
        Game game = new Game();
        game.takeMs = 20_000;

        loop(map(), game, same(map()), Duration.ofMinutes(5)).run();

        List<ExploreEvent.Building> building = events(ExploreEvent.Building.class);
        assertEquals("A", building.getFirst().screen());
        assertEquals(20_000, building.getFirst().ms());
        assertEquals(List.of("1 untried"), building.getFirst().open());
        Map<String, Long> built = new LinkedHashMap<>();
        events(ExploreEvent.Built.class).forEach(b -> built.put(b.screen(), b.ms()));
        assertEquals(40_000L, built.get("A"), built.toString());
        assertEquals(20_000L, built.get("B"), "its way back is its one press");
        assertEquals(List.of("A", "B", "D"), built.keySet().stream().sorted().toList());
    }

    /** A start screen A with {@code ways} ways x1…xn, each to a screen of its own with nothing on it. */
    private static ScreenGraph wide(int ways) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        List<Input> inputs = new ArrayList<>();
        for (int i = 1; i <= ways; i++) inputs.add(click("x" + i).free());
        screens.put("A", screen(Setup.named("A").start(), inputs.toArray(Input[]::new)));
        for (int i = 1; i <= ways; i++) screens.put("X" + i, screen(Setup.named("X" + i).from(ref("A", "x" + i))));
        return ScreenGraph.of(screens);
    }

    private List<Stop> lowYields() {
        return stops().stream().map(ExploreEvent.Stopped::stop).filter(s -> s.kind() == StopKind.LOW_YIELD).toList();
    }

    private Optional<ExploreEvent.Built> builtA() {
        return events(ExploreEvent.Built.class).stream().filter(b -> b.screen().equals("A")).findFirst();
    }

    /**
     * A screen set aside at 2m5s with no other open screen to go to is back on its own work; a second budget later,
     * still open, it stops on its yield and says what is open and where its clock went. Unanswered, it parks and the
     * screen is built anyway.
     */
    @Test
    void aScreenStillUnbuiltAfterASecondBudgetStopsOnItsYield() {
        ScreenGraph map = wide(12);
        Game game = new Game();
        game.takeMs = 25_000;

        twoMinutesEach(map, game).run();

        List<Stop> low = lowYields();
        assertEquals(1, low.size(), stops().toString());
        Stop stop = low.getFirst();
        assertEquals("A", stop.screen());
        assertTrue(stop.missing().contains("after 4m10s on its clock, 2m5s since it was set aside: 2 untried"),
                stop.missing());
        assertTrue(stop.missing().contains("its clock went to pressing 4m10s."), stop.missing());
        assertEquals(1, events(ExploreEvent.Parked.class).stream().filter(p -> p.stopId().equals(stop.id())).count());
        assertTrue(builtA().isPresent(), "a parked low-yield stop holds nothing open: " + game.taken);
        assertTrue(events(ExploreEvent.Fixed.class).stream().anyMatch(f -> f.stopId().equals(stop.id())
                && f.why().equals("its screen was built")), events(ExploreEvent.Fixed.class).toString());
        assertTrue(journal().queue().stream().noneMatch(s -> s.kind() == StopKind.LOW_YIELD), "answered once built");
    }

    /** A resume gives the screen a fresh clock: built two presses later, which says the fix took. */
    @Test
    void aLowYieldResumedStartsTheScreensClockAgain() {
        ScreenGraph map = wide(12);
        Game game = new Game();
        game.takeMs = 25_000;
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && !lowYields().isEmpty()) {
                sent[0] = true;
                journal().command("resume " + lowYields().getFirst().id());
            }
        };

        twoMinutesEach(map, game).run();

        assertEquals(1, lowYields().size(), stops().toString());
        assertEquals(50_000, builtA().orElseThrow().ms(), "x11 and x12 on a fresh clock");
        String id = lowYields().getFirst().id();
        assertTrue(events(ExploreEvent.Fixed.class).stream().anyMatch(f -> f.stopId().equals(id)
                && f.why().equals("built on its fresh clock")), events(ExploreEvent.Fixed.class).toString());
    }

    /** A resume with ignore leaves the screen as it is: no fresh clock, and no low-yield stop on it again. */
    @Test
    void aLowYieldIgnoredLeavesTheScreenAsItIs() {
        ScreenGraph map = wide(20);
        Game game = new Game();
        game.takeMs = 25_000;
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && !lowYields().isEmpty()) {
                sent[0] = true;
                journal().command("resume " + lowYields().getFirst().id() + " ignore");
            }
        };

        twoMinutesEach(map, game).run();

        assertEquals(1, lowYields().size(), "ten more presses past another budget, not stopped on again");
        assertTrue(builtA().orElseThrow().ms() > 500_000, "its clock goes on: " + builtA());
        String id = lowYields().getFirst().id();
        assertTrue(events(ExploreEvent.Fixed.class).stream().anyMatch(f -> f.stopId().equals(id)
                && f.why().equals("ignored")), events(ExploreEvent.Fixed.class).toString());
    }

    /**
     * A screen with more ways than its budget allows is set aside once its clock runs over: the run walks to the next
     * open screen, builds it, and finishes the first one after.
     */
    @Test
    void aScreenOverItsBudgetIsLeftForTheNextOne() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        List<String> xs = List.of("x1", "x2", "x3", "x4", "x5", "x6");
        List<Input> ways = new ArrayList<>();
        xs.forEach(x -> ways.add(click(x).free()));
        ways.add(click("b").free());
        screens.put("A", screen(Setup.named("A").start(), ways.toArray(Input[]::new)));
        for (String x : xs) screens.put(x.toUpperCase(), screen(Setup.named(x.toUpperCase()).from(ref("A", x))));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b")), click("y").free()));
        screens.put("Y", screen(Setup.named("Y").from(ref("B", "y"))));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.takeMs = 25_000;

        twoMinutesEach(map, game).run();

        List<ExploreEvent.SetAside> aside = events(ExploreEvent.SetAside.class);
        assertEquals(List.of("A"), aside.stream().map(ExploreEvent.SetAside::screen).toList(), aside.toString());
        assertEquals(125_000, aside.getFirst().ms(), "five presses of 25 s: " + game.taken);
        int y = game.taken.indexOf("B.y→Y");
        int x6 = game.taken.indexOf("A.x6→X6");
        assertTrue(y >= 0 && x6 > y, "B is built before A's last ways: " + game.taken);
        assertTrue(events(ExploreEvent.Built.class).stream().anyMatch(b -> b.screen().equals("A")),
                "A is finished after: " + game.taken);
        assertTrue(JournalView.of(journal()).build().aside().isEmpty(), "built, it is no longer aside");
    }

    /**
     * A screen's budget is what it holds at the run's measured press time: 18 ways at 12.6 s give 3m47s, inside floor
     * and cap, so the screen is built without being set aside. Two ways get the floor; a huge screen the cap.
     */
    @Test
    void aScreensBudgetIsItsLeftInputsTimesThePressTime() {
        ScreenGraph map = wide(18);
        Game game = new Game();
        game.takeMs = 12_600;
        ExploreLoop loop = loop(map, game, same(map), Duration.ofMinutes(30));

        loop.run();

        assertEquals(Duration.ofMillis(226_800), loop.budget("A"));
        assertTrue(events(ExploreEvent.SetAside.class).isEmpty(), events(ExploreEvent.SetAside.class).toString());
        assertTrue(builtA().isPresent(), game.taken.toString());
        assertEquals(Duration.ofMinutes(2), loop.budget("X1"), "nothing on it: the floor");
        assertEquals(Duration.ofMinutes(15), ExploreLoop.Settings.DEFAULT.screenBudget().fit(Duration.ofHours(1)));
    }

    /** A low-yield stop names what is left on its screen, so whoever answers sees which inputs never got pressed. */
    @Test
    void lowYieldNamesTheInputsLeft() {
        ScreenGraph map = wide(12);
        Game game = new Game();
        game.takeMs = 25_000;

        twoMinutesEach(map, game).run();

        Stop stop = lowYields().getFirst();
        assertTrue(stop.missing().contains("2 untried (left: x11, x12)"), stop.missing());
    }

    /** An element with no shot is open until the run takes its picture off the page. */
    @Test
    void anElementWithNoPictureIsUncropped() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("docs", Button.of(new Locator(Role.LINK, "Docs", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.state = Effect.State.of(page(web("link", "Docs", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");
        ExploreLoop loop = loop(map, game, same(map), Duration.ofMinutes(1));

        assertEquals(List.of("1 uncropped", "1 untried"), loop.open("A"));
    }

    /** Exploring builds the map only: a value no readout covers raises no stop, and the ways are taken all the same. */
    @Test
    void exploringPlaysNoPlanAndStopsForNoFact() {
        Game game = new Game();
        game.seen.put("A", new ExploreLoop.Look(List.of(new Stop.Text("Gold 1200", new Rect(40, 40, 80, 20)))));
        game.plan = Plan.of(Plan.tier(Goal.done(() -> Do.press(click("b")))));

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.MISSING_FACT), stops().toString());
        assertTrue(game.taken.containsAll(List.of("A.b→B", "A.d→D")), game.taken.toString());
    }

    /** An input that spends with no goal's action pressing it is open; one a goal of the plan does is not. */
    @Test
    void aSpendingInputWithNoGoalKeepsItsScreenOpen() {
        Button buy = click("buy").spends(Progress::gems);
        Button sell = click("sell").spends(Progress::gems);
        Do selling = Do.press(sell);
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), buy, sell).withAction("selling", selling)
                .withAction("buying", Do.press(buy)));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.plan = Plan.of(Plan.tier(Goal.done(() -> selling)));

        ExploreLoop loop = loop(map, game, same(map), Duration.ofMinutes(1));
        assertEquals(List.of("1 spending for no goal"), loop.open("A"));

        game.plan = Plan.NONE;
        assertEquals(List.of(), loop.open("A"), "a run with no plan asks no goal of a spend");
    }

    /** Space Clicker, 2026-12-29: a map whose every input has a verdict gave the crew nothing to do. */
    @Test
    void aReviewHandsEachKnownScreenNotAllCutToTheReaderOnce() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), click("d").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d")).allCut()));
        ScreenGraph map = ScreenGraph.of(screens);

        assertEquals(List.of("A", "B"), reviewed(map, new ExploreBudget(null, null, null, null, "finish the map", null,
                null, true)));
        assertEquals(List.of(), reviewed(map, new ExploreBudget(null, null, null, null, "finish the map", null)),
                "a goal alone reviews nothing");
        assertEquals(List.of(), reviewed(map, new ExploreBudget(null, null, null, null, null, null, null, true)),
                "with no goal there is no crew to review it");
    }

    /** The screens a run of {@code budget} on {@code map} stops on as not all cut, each stop resumed as answered. */
    private List<String> reviewed(ScreenGraph map, ExploreBudget budget) {
        int before = stops().size();
        Game game = new Game();
        Set<String> answered = new HashSet<>();
        game.onIdle = () -> stops().stream().map(each -> each.stop().id()).filter(answered::add)
                .forEach(id -> journal().command("resume " + id));
        toward(map, game, new ExploreGoal("finish the map", null), s -> s.within(Duration.ofMinutes(20)))
                .startedWith(budget, null).run();
        return stops().stream().skip(before).map(ExploreEvent.Stopped::stop)
                .filter(stop -> stop.kind() == StopKind.NOT_ALL_CUT).map(Stop::screen).sorted().toList();
    }

    /** A loop of an hour toward {@code goal}, with {@code settings} changed as given. */
    private ExploreLoop toward(ScreenGraph map, Game game, ExploreGoal goal,
                               Function<ExploreLoop.Settings, ExploreLoop.Settings> settings) {
        return new ExploreLoop(map, game, same(map), Guards.with(List.of()), journal(),
                settings.apply(ExploreLoop.Settings.DEFAULT.within(Duration.ofHours(1))), () -> game.nowMs)
                .toward(goal);
    }

    /**
     * A town whose first screen runs over its budget with one press of its own left, ranked as high as a Home button on
     * each page it opens (the benchmark's game 3, 2026-12-26): the pages' buttons are pressed before the run goes back
     * for it, and nothing is walked to for nothing. Every stop is answered, and a Home button pressed is then a way.
     */
    @Test
    void aPressLeftOnASetAsideScreenDoesNotCallTheRunBackFromAnOpenOne() {
        List<String> pages = List.of("tailor", "smith", "guild", "profile");
        Game game = new Game();
        game.at = "TOWN";
        game.recoversTo = "TOWN";
        game.takeMs = 25_000;
        game.walkMs = 1_000;
        for (String page : pages) {
            game.leadsTo.put(page + "Home", "TOWN");
            journal().append(new ExploreEvent.Ranked("TOWN", page, 8, PressTag.SAFE, 0));
        }
        journal().append(new ExploreEvent.Ranked("TOWN", "tower", 2, PressTag.SAFE, 0));
        for (String page : pages) {
            journal().append(new ExploreEvent.Ranked(page.toUpperCase(), page + "Home", 2, PressTag.SAFE, 0));
        }
        Set<String> answered = new HashSet<>();
        game.onIdle = () -> stops().stream().map(each -> each.stop().id()).filter(answered::add)
                .forEach(id -> journal().command("resume " + id));
        ScreenGraph map = town(pages, game);

        ExploreLoop.End end = new ExploreLoop(map, game,
                () -> new ExploreLoop.Reload.Reloaded(1, town(pages, game), null, List.of()), Guards.with(List.of()),
                journal(), ExploreLoop.Settings.DEFAULT.within(Duration.ofMinutes(30))
                .screens(ExploreLoop.ScreenBudget.fixed(Duration.ofSeconds(90))), () -> game.nowMs)
                .toward(new ExploreGoal("map every screen", null)).run();

        assertEquals("TOWN", events(ExploreEvent.SetAside.class).getFirst().screen());
        assertTrue(game.mostIdleWalks <= 3, game.mostIdleWalks + " walks in a row pressed nothing: " + game.walkedTo);
        assertEquals(Set.of("TAILOR.tailorHome", "SMITH.smithHome", "GUILD.guildHome", "PROFILE.profileHome",
                "TOWN.tower"), new HashSet<>(game.pressed), "every free input is pressed: " + game.walkedTo);
        assertEquals("TOWN.tower", game.pressed.getLast(), "the set-aside screen's own comes last: " + game.pressed);
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.STUCK), stops().toString());
        assertEquals(ExploreLoop.End.UNREACHABLE, end, "a goal with no screen ends once every input was pressed");
    }

    /** A town that opens {@code pages}, each with a Home button: a way into the town once {@code game} pressed it. */
    private static ScreenGraph town(List<String> pages, Game game) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        List<Input> ways = new ArrayList<>();
        pages.forEach(page -> ways.add(click(page).free()));
        ways.add(game.pressed.contains("TOWN.tower") ? click("tower").free().tried() : click("tower").free());
        List<Way> homes = new ArrayList<>();
        for (String page : pages) {
            String constant = page.toUpperCase();
            screens.put(constant, screen(Setup.named(page).from(ref("TOWN", page)), click(page + "Home").free()));
            if (game.pressed.contains(constant + "." + page + "Home")) homes.add(Way.of(ref(constant, page + "Home")));
        }
        screens.put("TOWN", screen(Setup.named("Town").start().alsoFrom(homes), ways.toArray(Input[]::new)));
        return ScreenGraph.of(screens);
    }

    /**
     * Walks that end elsewhere and lead round again, with no press between: each is made a few times, then no more, and
     * the run says what is open instead of walking until nothing was pressed for {@code stuckAfter}.
     */
    @Test
    void walksThatLeadRoundWithNothingPressedEnd() {
        Game game = new Game();
        game.walkMs = 1_000;
        game.strays.put("A→B", "D");
        game.strays.put("D→B", "A");
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free().tried(), click("d").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b")), click("x").free()));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        game.arrival = edge -> new Took(Arrival.AT_TARGET, edge.to().equals("B") ? "A" : edge.to());

        loop(ScreenGraph.of(screens), game, same(ScreenGraph.of(screens)), Duration.ofMinutes(40)).run();

        assertTrue(game.walkedTo.size() <= 12, "walked " + game.walkedTo.size() + " times: " + game.walkedTo);
        Stop stuck = stops().stream().map(ExploreEvent.Stopped::stop).filter(s -> s.kind() == StopKind.STUCK)
                .findFirst().orElseThrow();
        assertTrue(stuck.missing().startsWith("nothing is left the run can press itself; still open: "),
                stuck.missing());
        assertTrue(stuck.missing().contains("B: "), stuck.missing());
    }

    /** The frontier's best press is made first, before the one the map lists first. */
    @Test
    void theBestRankedPressComesFirst() {
        journal().append(new ExploreEvent.Ranked("A", "b", 1, PressTag.SAFE, 0));
        journal().append(new ExploreEvent.Ranked("A", "d", 9, PressTag.SAFE, 0));
        Game game = new Game();

        toward(map(), game, new ExploreGoal("reach D", null), s -> s).run();

        assertEquals("A.d→D", game.taken.getFirst(), game.taken.toString());
    }

    /**
     * The Reader ranks a tree input by the words it shows, the map names it by its field: the best is pressed by its
     * words, and one tagged risky is never pressed, whatever it is called.
     */
    @Test
    void aRankBySaidWordsReachesTheInputAndARiskyOneIsNeverPressed() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("pairNewDevice", Button.of(new Locator(Role.BUTTON, "Pair new device", null, null, null).element())
                .free());
        inputs.put("passwordsAccounts", Button.of(new Locator(Role.BUTTON, "Passwords & accounts", null, null, null)
                .element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        journal().append(new ExploreEvent.Ranked("A", "Pair new device", 1, PressTag.RISKY, 0));
        journal().append(new ExploreEvent.Ranked("A", "Passwords & accounts", 10, PressTag.SAFE, 0));
        Game game = new Game();
        game.state = Effect.State.of(page(
                web("button", "Pair new device", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE)),
                web("button", "Passwords & accounts", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");

        toward(map, game, new ExploreGoal("add a Google account", null), s -> s).run();

        assertEquals("A.passwordsAccounts", game.pressed.getFirst(), game.pressed.toString());
        assertFalse(game.pressed.contains("A.pairNewDevice"), "tagged risky: " + game.pressed);
    }

    /**
     * A way ranked by its words is that way: a risky one is never pressed, and the best, once pressed, leaves the
     * frontier, so no walk comes back for it.
     */
    @Test
    void aWayRankedByItsWordsIsHeldOrPressedOnce() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("pair", Button.of(new Locator(Role.BUTTON, "Pair new device", null, null, null).element()).free());
        inputs.put("accounts", Button.of(new Locator(Role.BUTTON, "Passwords & accounts", null, null, null).element())
                .free());
        inputs.put("d", click("d").free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        screens.put("P", screen(Setup.named("P").from(ref("A", "pair"))));
        screens.put("C", screen(Setup.named("C").from(ref("A", "accounts"))));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        ScreenGraph map = ScreenGraph.of(screens);
        journal().append(new ExploreEvent.Ranked("A", "Pair new device", 9, PressTag.RISKY, 0));
        journal().append(new ExploreEvent.Ranked("A", "Passwords & accounts", 10, PressTag.SAFE, 0));
        Game game = new Game();

        toward(map, game, new ExploreGoal("add a Google account", null), s -> s).run();

        assertEquals("A.accounts→C", game.taken.getFirst(), game.taken.toString());
        assertTrue(game.taken.stream().noneMatch(t -> t.startsWith("A.pair")), "tagged risky: " + game.taken);
        assertEquals(1, game.taken.stream().filter(t -> t.startsWith("A.accounts")).count(), game.taken.toString());
    }

    /**
     * A rank by a picture's name ({@code add_account_button}) reaches the row the map holds by its words: the goal's
     * best is pressed first, never dropped for an untried one.
     */
    @Test
    void aRankByAPicturesNameReachesTheRowItShows() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("search", Button.of(new Locator(Role.BUTTON, "Search settings", null, null, null).element()).free());
        inputs.put("addAccount", Button.of(new Locator(Role.BUTTON, "Add account", null, null, null).element()).free());
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        journal().append(new ExploreEvent.Ranked("A", "add_account_button", 10, PressTag.SAFE, 0));
        Game game = new Game();
        game.state = Effect.State.of(page(
                web("button", "Search settings", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE)),
                web("button", "Add account", EnumSet.of(Trait.ENABLED, Trait.CLICKABLE))), "/");

        toward(map, game, new ExploreGoal("add a Google account", null), s -> s).run();

        assertEquals("A.addAccount", game.pressed.getFirst(), game.pressed.toString());
    }

    /** Reaching the goal's screen is a witness by code: said, and the run ends done. */
    @Test
    void theGoalScreenReachedEndsTheRunDone() {
        journal().append(new ExploreEvent.Ranked("A", "d", 9, PressTag.SAFE, 0));
        Game game = new Game();

        assertEquals(ExploreLoop.End.DONE, toward(map(), game, new ExploreGoal("", "D"), s -> s).run());

        List<ExploreEvent.Witnessed> witnessed = events(ExploreEvent.Witnessed.class);
        assertEquals(1, witnessed.size(), witnessed.toString());
        assertEquals(WitnessCheck.SCREEN_ON_MAP, witnessed.getFirst().check());
        assertEquals(List.of("A.d→D"), game.taken, "nothing pressed after the goal");
    }

    /** A done no check holds on is a finding, and the run goes on. */
    @Test
    void doneWithoutAWitnessIsAFindingAndTheRunGoesOn() {
        Game game = new Game();
        // Written while the run goes, after its first press: what was written before it starts is dropped.
        game.arrival = edge -> {
            if (game.taken.size() == 1) journal().command("done Welcome back");
            return new Took(Arrival.AT_TARGET, edge.to());
        };

        assertEquals(ExploreLoop.End.DONE, toward(map(), game, ExploreGoal.NONE, s -> s).run());

        List<ExploreEvent.Finding> findings = events(ExploreEvent.Finding.class);
        assertEquals(FindingKind.NO_WITNESS, findings.getFirst().kind(), findings.toString());
        assertTrue(events(ExploreEvent.Witnessed.class).isEmpty());
        assertTrue(game.taken.containsAll(List.of("A.b→B", "A.d→D")), game.taken.toString());
    }

    /** A mark of two characters is refused with why, so the next one named is longer. */
    @Test
    void doneWithAMarkTooShortSaysSo() {
        Game game = new Game();
        game.arrival = edge -> {
            if (game.taken.size() == 1) journal().command("done OK");
            return new Took(Arrival.AT_TARGET, edge.to());
        };
        game.seen.put("B", new ExploreLoop.Look(List.of(new Stop.Text("OK", new Rect(0, 0, 9, 9)))));

        toward(map(), game, ExploreGoal.NONE, s -> s).run();

        assertTrue(events(ExploreEvent.Witnessed.class).isEmpty());
        ExploreEvent.Finding finding = events(ExploreEvent.Finding.class).getFirst();
        assertTrue(finding.why().contains("\"OK\", too short"), finding.why());
    }

    /** A done whose mark the frame shows is witnessed by its text, and the run ends done at once. */
    @Test
    void doneWithAWitnessEndsTheRunDone() {
        Game game = new Game();
        game.arrival = edge -> {
            journal().command("done welcome back");
            return new Took(Arrival.AT_TARGET, edge.to());
        };
        game.seen.put("B", new ExploreLoop.Look(List.of(new Stop.Text("Welcome  Back, Ann", new Rect(0, 0, 9, 9)))));

        assertEquals(ExploreLoop.End.DONE, toward(map(), game, new ExploreGoal("sign in", null), s -> s).run());

        assertEquals(WitnessCheck.TEXT, events(ExploreEvent.Witnessed.class).getFirst().check());
        assertEquals(List.of("A.b→B"), game.taken, "nothing pressed once the goal is witnessed");
    }

    /** A goal not reached once nothing is left, with nothing waiting on the user, is unreachable. */
    @Test
    void aGoalNotReachedWithNothingWaitingIsUnreachable() {
        assertEquals(ExploreLoop.End.UNREACHABLE,
                toward(map(), new Game(), new ExploreGoal("the shop", null), s -> s).run());
    }

    /** One screen A holding {@code inputs}. */
    private static ScreenGraph inputsOnA(Input... inputs) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), inputs));
        return ScreenGraph.of(screens);
    }

    /** A run toward a goal over a Unity game holding {@code inputs} on A, {@code shop} ranked best. */
    private ExploreLoop.End playUnity(Game game, Input... inputs) {
        journal().append(new ExploreEvent.Ranked("A", "shop", 9, PressTag.SAFE, 0));
        game.state = Effect.State.of(unity(), "");
        return toward(inputsOnA(inputs), game, new ExploreGoal("the shop", null), s -> s).run();
    }

    /** The one finding an unreachable goal is said by. */
    private String whyUnreachable() {
        return events(ExploreEvent.Finding.class).getLast().why();
    }

    /** A picture's button of a game no tree tells is pressed, best first, and the screen its markers show is its way. */
    @Test
    void aRankedPictureButtonIsPressedAndItsWaySettledByTheFrame() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("bag").free(), click("shop").free()));
        screens.put("B", screen(Setup.named("B")));
        journal().append(new ExploreEvent.Ranked("A", "shop", 9, PressTag.SAFE, 0));
        Game game = new Game();
        game.state = Effect.State.of(unity(), "");
        game.leadsTo.put("shop", "B");

        toward(ScreenGraph.of(screens), game, new ExploreGoal("map the game", null), s -> s).run();

        assertEquals("A.shop", game.pressed.getFirst(), "the ranked one before the map's first");
        assertTrue(events(ExploreEvent.Settled.class).stream().anyMatch(settled -> settled.answers()
                .contains(new TreeAnswer.NewWay("A", "shop", "B"))), journal().events().toString());
    }

    /** With no tree read at all, a free button is pressed too. */
    @Test
    void aGameWithNoTreePressesItsFreeButtons() {
        Game game = new Game();

        loop(inputsOnA(click("shop").free()), game, same(inputsOnA(click("shop").free())), Duration.ofHours(1)).run();

        assertEquals(List.of("A.shop"), game.pressed);
    }

    @Test
    void anInputNeverPressedIsLeftAndSaid() {
        Game game = new Game();

        assertEquals(ExploreLoop.End.UNREACHABLE, playUnity(game, click("shop").never("it buys")));

        assertEquals(List.of(), game.pressed);
        assertTrue(whyUnreachable().contains("A.shop: never pressed: it buys"), whyUnreachable());
    }

    @Test
    void aButtonNotOnTheScreenIsNotPressedAndSaid() {
        Game game = new Game();
        game.onScreen = button -> false;

        assertEquals(ExploreLoop.End.UNREACHABLE, playUnity(game, click("shop").free()));

        assertEquals(List.of(), game.pressed);
        assertTrue(whyUnreachable().contains("A.shop: " + Chooser.NOT_SEEN), whyUnreachable());
    }

    @Test
    void aPictureButtonBesideAPriceIsNotPressedAndSaid() {
        Game game = new Game();
        game.pricedPicture = click("shop").picture().id();

        assertEquals(ExploreLoop.End.UNREACHABLE, playUnity(game, click("shop").free()));

        assertEquals(List.of(), game.pressed);
        assertTrue(whyUnreachable().contains("A.shop: ") && whyUnreachable().contains("4.99"), whyUnreachable());
    }

    /** Whatever moved behind it, the same markers are the same screen: no way, no stop, a note. */
    @Test
    void aBackgroundThatMovesIsNoNewScreen() {
        Game game = new Game();
        game.keptIn = "/run";

        playUnity(game, click("shop").free());

        assertEquals(List.of("A.shop"), game.pressed);
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN), stops().toString());
        assertTrue(events(ExploreEvent.Settled.class).stream().anyMatch(settled -> settled.answers()
                .contains(new TreeAnswer.InputNote("A", "shop", "Stays on A"))), journal().events().toString());
    }

    /**
     * A popup the map lacks leaves the screen's title in view behind it, darkened: 0.401 of its light, as the map
     * benchmark's gift popup shows its market's (2026-12-26). It is a screen to add, not the one it covers.
     */
    @Test
    void aPopupThatDarkensTheScreenItCoversIsAScreenToAdd() {
        Game game = new Game();
        game.keptIn = "/run";
        game.lights.addAll(List.of(1.0, 0.401));

        playUnity(game, click("shop").free());

        Stop stop = stops().stream().map(ExploreEvent.Stopped::stop)
                .filter(s -> s.kind() == StopKind.UNKNOWN_SCREEN).findFirst().orElseThrow();
        assertEquals("A.shop", stop.place());
        assertTrue(stop.missing().startsWith("A still shows, darkened, behind what A.shop opened over it"),
                stop.missing());
        assertTrue(stop.missing().contains("add it as an overlay"), stop.missing());
        assertTrue(game.restarts > 0, "left parked, the popup is cleared: a walk would take it for A");
        assertTrue(events(ExploreEvent.Settled.class).stream().noneMatch(settled -> settled.answers()
                .contains(new TreeAnswer.InputNote("A", "shop", "Stays on A"))), journal().events().toString());
    }

    /**
     * Resumed with nothing drawn, the popup is still open and the title behind it still tells A: the game is restarted
     * before another press lands under it, and the press that opened it is not made again.
     */
    @Test
    void aPopupTheReaderDidNotDrawIsClearedBeforeTheNextPress() {
        Game game = new Game();
        game.lights.addAll(List.of(1.0, 0.401));
        game.onRestart = () -> {
            game.lights.clear();
            game.lights.add(1.0);
        };
        resumesOnce(game, () -> {});

        playUnity(game, click("shop").free(), click("bag").free(), click("mail").free());

        assertEquals(List.of("A.shop", "A.bag", "A.mail"), game.pressed);
        assertEquals(1, game.restarts, "cleared once, before bag");
        assertEquals(1, stops().stream().filter(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN).count(),
                stops().toString());
        assertEquals(List.of("bag", "mail"), staysOnA(), "nothing is said of shop, whose popup was not drawn");
    }

    /** Drawn, the popup is the screen the game shows: nothing to clear. */
    @Test
    void aPopupTheReaderDrewIsNotClearedByARestart() {
        journal().append(new ExploreEvent.Ranked("A", "shop", 9, PressTag.SAFE, 0));
        Game game = new Game();
        game.state = Effect.State.of(unity(), "");
        game.lights.addAll(List.of(1.0, 0.401));
        Map<String, MapScreen> drawn = new LinkedHashMap<>(inputsOnA(click("shop").free()).screens());
        drawn.put("GIFT", screen(Setup.named("Gift")));
        ScreenGraph after = ScreenGraph.of(drawn);
        int[] restartsAtResume = {-1};
        resumesOnce(game, () -> {
            game.at = "GIFT";
            restartsAtResume[0] = game.restarts;
        });

        new ExploreLoop(inputsOnA(click("shop").free()), game, same(after), Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(Duration.ofMinutes(1)), () -> game.nowMs)
                .toward(new ExploreGoal("the shop", null)).run();

        assertEquals(0, restartsAtResume[0], stops().toString());
        assertEquals(0, game.restarts, "the popup is on the map: a restart would leave it");
    }

    /**
     * Drawn as an overlay with no way in, the popup is closed by the walk that lands on the page under it: pressed
     * again, the button that met it both times is its way in (map benchmark, the Warm cloak, 2026-12-27).
     */
    @Test
    void aPopupDrawnWithNoWayInIsLinkedToThePressThatMeetsItAgain() {
        List<TreeAnswer> answers = popupDrawnThenMetBy("shop");

        assertTrue(answers.contains(new TreeAnswer.NewWay("A", "shop", "OFFER")), journal().events().toString());
        assertTrue(events(ExploreEvent.Tried.class).stream().anyMatch(tried -> tried.by().equals("shop")
                && tried.arrival() == Arrival.AT_TARGET), journal().events().toString());
    }

    /** Met next by another press, the popup may come by itself: nothing says what opens it. */
    @Test
    void aPopupMetByAnotherPressIsGivenNoWayIn() {
        assertTrue(popupDrawnThenMetBy("bag").stream().noneMatch(TreeAnswer.NewWay.class::isInstance),
                journal().events().toString());
    }

    /**
     * What a run settles when A's shop opens a popup the map lacks, the Reader draws it as OFFER, an overlay with no
     * way in, and from then on a press of {@code field} meets it and the walk closes it.
     */
    private List<TreeAnswer> popupDrawnThenMetBy(String field) {
        journal().append(new ExploreEvent.Ranked("A", "shop", 9, PressTag.SAFE, 0));
        ScreenGraph before = inputsOnA(click("shop").free(), click("bag").free());
        Map<String, MapScreen> drawn = new LinkedHashMap<>(before.screens());
        drawn.put("OFFER", screen(Setup.named("Offer").overlay().back(ref("OFFER", "close")), click("close").free()));
        Game game = new Game();
        game.state = Effect.State.of(unity(), "");
        game.lights.addAll(List.of(1.0, 0.401));
        resumesOnce(game, () -> {
            game.lights.clear();
            game.lights.add(1.0);
            game.closesPopupAfter = field;
        });

        new ExploreLoop(before, game, same(ScreenGraph.of(drawn)), Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(Duration.ofMinutes(1)), () -> game.nowMs)
                .toward(new ExploreGoal("the shop", null)).run();

        assertTrue(game.pressed.contains("A." + field), game.pressed.toString());
        return events(ExploreEvent.Settled.class).stream().flatMap(settled -> settled.answers().stream()).toList();
    }

    /** A window a button opens is a screen to explore: its inputs are pressed, then its close button shows the page. */
    @Test
    void aWindowAButtonOpensIsExploredAndLeftByItsCloseButton() {
        Button close = click("close").free();
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("chest").free(), click("d").free()));
        screens.put("CHEST", screen(Setup.named("Chest").overlay().from(ref("A", "chest")).back(ref("CHEST", "close")),
                click("info").free(), close));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.walks = map;

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertTrue(game.taken.contains("A.chest→CHEST"), game.taken.toString());
        assertEquals(1, game.pressed.stream().filter("CHEST.info"::equals).count(), game.pressed.toString());
        assertTrue(game.taken.contains("CHEST.close→A") || game.stepped.contains("CHEST.close→A"),
                game.taken + " " + game.stepped);
        assertTrue(game.taken.contains("A.d→D"), "the page below goes on: " + game.taken);
        assertEquals(0, game.restarts);
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN), stops().toString());
    }

    /** A window that opens by itself is closed where it is met, and no walk of the run is ever for it. */
    @Test
    void aWindowThatOpensByItselfIsClosedAndNeverPlanned() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(map().screens());
        screens.put("GIFT", screen(Setup.named("Gift").overlay().back(ref("GIFT", "close")), click("close").free(),
                click("claim").free()));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        game.popup = map.backOf("GIFT").orElseThrow();

        loop(map, game, same(map), Duration.ofMinutes(12)).run();

        assertEquals(1, game.popupsClosed);
        assertTrue(game.taken.containsAll(List.of("A.b→B", "A.d→D")), game.taken.toString());
        assertFalse(game.walkedTo.contains("GIFT"), game.walkedTo.toString());
        assertTrue(game.pressed.stream().noneMatch(p -> p.startsWith("GIFT.")), game.pressed.toString());
    }

    /** Resumes the first stop {@code game} waits on, once {@code first} is done. */
    private void resumesOnce(Game game, Runnable first) {
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (sent[0] || stops().isEmpty()) return;
            sent[0] = true;
            first.run();
            journal().command("resume " + openStop());
        };
    }

    /** The inputs of A noted as staying on it, in order. */
    private List<String> staysOnA() {
        return events(ExploreEvent.Settled.class).stream().flatMap(settled -> settled.answers().stream())
                .filter(TreeAnswer.InputNote.class::isInstance).map(TreeAnswer.InputNote.class::cast)
                .filter(note -> note.note().equals("Stays on A")).map(TreeAnswer.InputNote::field).toList();
    }

    /** Another app's window over the game darkens it too: the guards stop on it, no Reader draws it. */
    @Test
    void anotherAppsWindowThatDarkensTheGameIsNoScreenToAdd() {
        Game game = new Game();
        game.lights.addAll(List.of(1.0, 0.401));
        game.frontAfterPress = new Foreground("com.android.chrome", "com.game");

        playUnity(game, click("shop").free());

        assertEquals(List.of("A.shop"), game.pressed);
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN), stops().toString());
    }

    /** A loading that darkens the screen for a moment opens nothing, and neither does a slight change of light. */
    @Test
    void aScreenDarkenedForAMomentIsTheSameScreen() {
        for (List<Double> lights : List.of(List.of(1.0, 0.401, 0.401, 1.0), List.of(1.0, 0.9), List.of(0.4, 0.4))) {
            Game game = new Game();
            game.keptIn = "/run";
            game.lights.addAll(lights);

            playUnity(game, click("shop").free());

            assertEquals(List.of("A.shop"), game.pressed);
            assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN),
                    lights + ": " + stops());
        }
    }

    /** The popup closed during a press may be what it opened: "Stays on" would keep every later run off it. */
    @Test
    void aPressThatMetAPopupIsNotSaidToStay() {
        Game game = new Game();
        game.closesPopupAfter = "shop";

        playUnity(game, click("shop").free());

        assertEquals(List.of("A.shop"), game.pressed);
        assertTrue(events(ExploreEvent.Settled.class).stream().flatMap(settled -> settled.answers().stream())
                .noneMatch(TreeAnswer.InputNote.class::isInstance), journal().events().toString());
    }

    /** A try that pressed nothing, a button greyed out, is among the inputs left, with why. */
    @Test
    void aTryThatPressedNothingIsLeftAndSaid() {
        Game game = new Game();
        game.notPressed.put("shop", Pressed.Result.DISABLED);

        assertEquals(ExploreLoop.End.UNREACHABLE, playUnity(game, click("shop").free()));

        assertTrue(whyUnreachable().contains("A.shop: not pressed"), whyUnreachable());
    }

    /** A stop's second frame, a few seconds after its own, is what a worker's cut is checked on. */
    @Test
    void aStopKeepsALaterFrameOnce() {
        Game game = new Game();
        game.keptIn = "/run";
        game.leadsTo.put("shop", null);

        playUnity(game, click("shop").free());

        assertEquals(1, game.keptNames.stream().filter("unknown_screen-1-later"::equals).count(), game.keptNames + "");
        assertEquals("/run/unknown_screen-1-later.png", stops().getFirst().stop().laterPath());
    }

    /** A press that leads to no screen of the map is the Reader's, with the frame before it and the one after. */
    @Test
    void aPressToAnUnknownScreenStopsWithBothFrames() {
        Game game = new Game();
        game.keptIn = "/run";
        game.leadsTo.put("shop", null);

        playUnity(game, click("shop").free());

        Stop stop = stops().getFirst().stop();
        assertEquals(StopKind.UNKNOWN_SCREEN, stop.kind());
        assertEquals("A.shop", stop.place());
        assertEquals("/run/before-1.png", stop.beforePath());
        assertEquals("/run/unknown_screen-1.png", stop.framePath());
    }

    /** A map with a way {@code delete} beside {@code b}. */
    private static ScreenGraph withDelete() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), click("delete").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        screens.put("X", screen(Setup.named("X").from(ref("A", "delete"))));
        return ScreenGraph.of(screens);
    }

    /** A denied label is never pressed and, met on the way, keeps no goal waiting: unreachable. */
    @Test
    void aDeniedPressIsNeverMade() {
        Game game = new Game();

        assertEquals(ExploreLoop.End.UNREACHABLE,
                toward(withDelete(), game, new ExploreGoal("the shop", null), s -> s).run());

        assertFalse(game.taken.contains("A.delete→X"), game.taken.toString());
        assertTrue(events(ExploreEvent.Ranked.class).stream()
                .anyMatch(r -> r.press().equals("delete") && r.tag() == PressTag.DESTRUCTIVE));
    }

    /** A screen only a denied way reaches is never walked to: its ranked press is parked, the way never pressed. */
    @Test
    void aWalkNeverGoesThroughADeniedWay() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), click("delete").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        screens.put("X", screen(Setup.named("X").from(ref("A", "delete")), click("y").free()));
        screens.put("Y", screen(Setup.named("Y").from(ref("X", "y"))));
        journal().append(new ExploreEvent.Ranked("X", "y", 9, PressTag.SAFE, 0));
        Game game = new Game();
        ScreenGraph map = ScreenGraph.of(screens);

        toward(map, game, new ExploreGoal("the shop", null), s -> s).run();

        assertFalse(game.walkedTo.contains("X"), game.walkedTo.toString());
        assertFalse(game.taken.contains("A.delete→X"), game.taken.toString());
        Edge delete = map.edges().stream().filter(e -> e.label().equals("delete")).findFirst().orElseThrow();
        assertTrue(game.walkedTo.isEmpty() || game.refused.test(delete), "a walk keeps off the denied way");
    }

    private static List<TextResult> reads(String... lines) {
        return Arrays.stream(lines).map(line -> new TextResult(line, new Rect(0, 0, 9, 9), 90, TextResult.Level.LINE))
                .toList();
    }

    /** What a run presses of A's {@code buyOrTrade}, tagged {@code tag}, a button {@code words} are read on. */
    private Game atTheDoor(PressTag tag, Game game, Setup a, String... words) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(a, click("buyOrTrade").free()));
        journal().append(new ExploreEvent.Ranked("A", "buyOrTrade", 9, tag, 0));
        game.near = reads(words);
        toward(ScreenGraph.of(screens), game, new ExploreGoal("the shop", null), s -> s).run();
        return game;
    }

    private Game atTheDoor(PressTag tag, Game game, String... words) {
        return atTheDoor(tag, game, Setup.named("A").start(), words);
    }

    /** Whether the door is left to the person, by its last rank, so no run presses it again. */
    private boolean leftToThePerson() {
        return events(ExploreEvent.Ranked.class).getLast().tag() == PressTag.LEFT;
    }

    @Test
    void aShopsDoorIsPressed() {
        assertEquals(List.of("A.buyOrTrade"), atTheDoor(PressTag.DOOR, new Game(), "Buy or trade").pressed);
        assertFalse(leftToThePerson());
    }

    /** The words alone never pass: a tag that only says safe leaves the button refused as before. */
    @Test
    void aButtonThatNamesBuyingIsNoDoorWithoutItsTag() {
        assertEquals(List.of(), atTheDoor(PressTag.SAFE, new Game(), "Buy or trade").pressed);
    }

    @Test
    void aDoorBesideANumberIsLeftToThePerson() {
        assertEquals(List.of(), atTheDoor(PressTag.DOOR, new Game(), "Buy or trade", "30 gems").pressed);
        assertTrue(leftToThePerson());
        assertTrue(events(ExploreEvent.Refused.class).getLast().why().contains("30 gems"));
    }

    @Test
    void aDoorOnAWindowOverAnotherScreenIsLeftToThePerson() {
        assertEquals(List.of(), atTheDoor(PressTag.DOOR, new Game(), Setup.named("A").start().overlay(),
                "Buy or trade").pressed);
        assertTrue(leftToThePerson());
    }

    /** The map may not say a window lies over the screen: its markers, darker than their cuts, do. */
    @Test
    void aDoorOnADarkenedScreenIsLeftToThePerson() {
        Game game = new Game();
        game.lights.add(0.4);

        assertEquals(List.of(), atTheDoor(PressTag.DOOR, game, "Buy or trade").pressed);
        assertTrue(leftToThePerson());
    }

    /** The store's sheet in front of the game: the run goes back, and never makes that press again. */
    @Test
    void aDoorThatOpensTheStoresSheetIsLeftToThePerson() {
        Game game = new Game();
        game.front = new Foreground("game", "game");
        game.frontAfterPress = new Foreground("com.android.vending", "game");
        game.onRestart = () -> game.front = new Foreground("game", "game");

        atTheDoor(PressTag.DOOR, game, "Buy or trade");

        assertEquals(List.of("A.buyOrTrade"), game.pressed);
        assertEquals(1, game.restarts);
        assertTrue(leftToThePerson());
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.GUARD), stops().toString());
    }

    /** Another app in front, which the run can put back: the door is left to the person all the same. */
    @Test
    void aDoorThatLeavesTheGameIsLeftToThePerson() {
        Game game = new Game();
        game.front = new Foreground("game", "game");
        game.frontAfterPress = new Foreground("browser", "game");
        game.bringsBack = true;

        atTheDoor(PressTag.DOOR, game, "Buy or trade");

        assertEquals(List.of("A.buyOrTrade"), game.pressed);
        assertEquals(0, game.restarts);
        assertTrue(leftToThePerson());
    }

    /** A payment sheet the game draws itself is in no window of its own: its words tell it. */
    @Test
    void aDoorThatOpensAPaymentSheetOfTheGamesOwnIsLeftToThePerson() {
        Game game = new Game();
        game.leadsTo.put("buyOrTrade", null);
        game.seen.put(null, new ExploreLoop.Look(List.of(new Stop.Text("Choose a payment method",
                new Rect(0, 0, 9, 9)))));

        atTheDoor(PressTag.DOOR, game, "Buy or trade");

        assertEquals(List.of("A.buyOrTrade"), game.pressed);
        assertEquals(1, game.restarts);
        assertTrue(leftToThePerson());
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.UNKNOWN_SCREEN), stops().toString());
    }

    /** In a game that is never closed the sheet stays: the run stops on it for the user, and presses nothing. */
    @Test
    void aPaymentSheetInAGameKeptOpenHoldsTheRun() {
        Game game = new Game();
        game.front = new Foreground("game", "game");
        game.frontAfterPress = new Foreground("com.android.vending", "game");
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("buyOrTrade").free(), click("other").free()));
        journal().append(new ExploreEvent.Ranked("A", "buyOrTrade", 9, PressTag.DOOR, 0));
        game.near = reads("Buy or trade");

        toward(ScreenGraph.of(screens), game, new ExploreGoal("the shop", null), s -> s)
                .startedWith(new ExploreBudget(30, null, null, null, null, null, true, null), null).run();

        assertEquals(List.of("A.buyOrTrade"), game.pressed, "nothing on the sheet, nor after it");
        assertTrue(leftToThePerson());
        assertEquals(StopKind.GUARD, stops().getFirst().stop().kind(), stops().toString());
    }

    /** A walk goes through a door too, judged at each press: open with no price, refused once one shows. */
    @Test
    void aWalkGoesThroughADoorWhileNoPriceShows() {
        for (boolean priced : List.of(false, true)) {
            Map<String, MapScreen> screens = new LinkedHashMap<>();
            screens.put("A", screen(Setup.named("A").start(), click("buyOrTrade").free()));
            screens.put("SHOP", screen(Setup.named("Shop").from(ref("A", "buyOrTrade")), click("y").free()));
            ScreenGraph map = ScreenGraph.of(screens);
            journal().append(new ExploreEvent.Ranked("A", "buyOrTrade", 9, PressTag.DOOR, 0));
            Game game = new Game();
            game.near = reads("Buy or trade");
            ExploreLoop loop = toward(map, game, new ExploreGoal("the shop", null), s -> s);
            loop.run();
            Edge way = map.edges().stream().filter(e -> e.label().equals("buyOrTrade")).findFirst().orElseThrow();
            if (priced) game.near = reads("Buy or trade", "30");

            assertEquals(!priced, game.gate.opens(new PressGate.Asked("A", way, way.via(), null, null, null, false)));
        }
    }

    /** A run that begins from the ranks of one that left the door: the Reader's new tag opens it to no walk. */
    @Test
    void aWalkKeepsOffADoorARunBeforeLeftWhenRankedADoorAgain() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("buyOrTrade").free()));
        screens.put("SHOP", screen(Setup.named("Shop").from(ref("A", "buyOrTrade")), click("y").free()));
        ScreenGraph map = ScreenGraph.of(screens);
        journal().append(new ExploreEvent.Ranked("A", "buyOrTrade", 9, PressTag.LEFT, 0));
        journal().append(new ExploreEvent.Ranked("A", "buyOrTrade", 9, PressTag.DOOR, 0));
        Game game = new Game();
        game.near = reads("Buy or trade");
        toward(map, game, new ExploreGoal("the shop", null), s -> s).run();
        Edge way = map.edges().stream().filter(e -> e.label().equals("buyOrTrade")).findFirst().orElseThrow();

        assertEquals(List.of(), game.pressed);
        assertFalse(game.gate.opens(new PressGate.Asked("A", way, way.via(), null, null, null, false)));
    }

    /** A payment sheet a walk's door opened: the walk makes no other press on it, one that closes it included. */
    @Test
    void aWalkMakesNoPressOnThePaymentSheetADoorOpened() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("buyOrTrade").free()));
        screens.put("SHOP", screen(Setup.named("Shop").from(ref("A", "buyOrTrade")), click("yard").free()));
        screens.put("YARD", screen(Setup.named("Yard").from(ref("SHOP", "yard"))));
        ScreenGraph map = ScreenGraph.of(screens);
        journal().append(new ExploreEvent.Ranked("A", "buyOrTrade", 9, PressTag.DOOR, 0));
        Game game = new Game();
        game.near = reads("Buy or trade");
        toward(map, game, new ExploreGoal("the shop", null), s -> s).run();
        Edge door = map.edges().stream().filter(e -> e.label().equals("buyOrTrade")).findFirst().orElseThrow();
        Edge on = map.edges().stream().filter(e -> e.label().equals("yard")).findFirst().orElseThrow();
        PressGate.Asked next = new PressGate.Asked("SHOP", on, on.via(), null, null, null, false);
        PressGate.Asked close = new PressGate.Asked("SHOP", on, on.via(), null, null, null, true);
        game.near = reads("Yard");
        assertTrue(game.gate.opens(next), "no sheet, so the walk goes on");

        game.near = reads("Buy or trade");
        assertTrue(game.gate.opens(new PressGate.Asked("A", door, door.via(), null, null, null, false)));
        game.near = reads("Yard");
        game.seen.put(null, new ExploreLoop.Look(List.of(new Stop.Text("Choose a payment method",
                new Rect(0, 0, 9, 9)))));

        assertFalse(game.gate.opens(close));
        assertFalse(game.gate.opens(next));
        assertTrue(leftToThePerson());
        game.seen.clear();
        assertFalse(game.gate.opens(next), "not before the run went back");
    }

    private void noteAsList() {
        journal().append(new ExploreEvent.ListNoted("A", new Rect(0, 100, 200, 300), false, 0));
    }

    private List<Stop> rowStops() {
        return stops().stream().map(ExploreEvent.Stopped::stop)
                .filter(stop -> stop.kind() == StopKind.UNMAPPED_INPUT).toList();
    }

    /** A game on A, whose list has {@code parts}, each stop on it resumed as soon as it is met. */
    private Game listed(List<List<String>> parts) {
        Game game = new Game();
        game.parts = parts;
        Set<String> answered = new HashSet<>();
        int[] idle = {0};
        game.onIdle = () -> {
            if (!stops().isEmpty() && answered.add(openStop())) {
                journal().command(Journal.Command.resume(openStop(), List.of()));
                idle[0] = 0;
            } else if (++idle[0] == 20) {
                journal().command("stop");
            }
        };
        return game;
    }

    private static ScreenGraph listScreen() {
        return ScreenGraph.of(Map.of("A", screen(Setup.named("A").start(), click("first").free())));
    }

    /** Benchmark ten-5-lists: the rows below the list's edge were never seen, and the run ended as done. */
    @Test
    void aNotedListIsScrolledToItsEndWithAStopForEachPartOfNewRows() {
        noteAsList();
        Game game = listed(List.of(List.of("Mill"), List.of("Mill", "Harbour"), List.of("Harbour"), List.of("Cellar")));

        loop(listScreen(), game, same(listScreen()), Duration.ofHours(1)).run();

        assertEquals(List.of("A.first"), game.pressed, "what shows is pressed first, once");
        assertEquals(List.of("A#rows 1", "A#rows 2"), rowStops().stream().map(Stop::place).toList());
        assertEquals(List.of("Cellar"), rowStops().getLast().texts().stream().map(Stop.Text::text).toList());
        assertEquals(4, game.listScrolls, "the last one moved nothing");
        assertTrue(rowStops().getFirst().missing().contains("scrolled on"), rowStops().toString());
    }

    @Test
    void aScreenWithNoListNotedIsNeverScrolled() {
        Game game = listed(List.of(List.of("Mill"), List.of("Harbour")));

        loop(listScreen(), game, same(listScreen()), Duration.ofHours(1)).run();

        assertEquals(0, game.listScrolls);
        assertTrue(rowStops().isEmpty());
    }

    /** A list of ever new rows holds the run no longer than its most. */
    @Test
    void aLongListIsLeftAfterItsMostParts() {
        noteAsList();
        List<List<String>> parts = new ArrayList<>();
        for (char a = 'a'; a <= 'z'; a++) parts.add(List.of("row " + a));

        loop(listScreen(), listed(parts), same(listScreen()), Duration.ofHours(1)).run();

        assertEquals(ListRows.MOST, rowStops().size());
    }

    /** A row out of view once the run came back to a list at its start: scrolled to again, with no stop of its own. */
    @Test
    void aRowOutOfViewIsScrolledToAgain() {
        noteAsList();
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("harbour").free(), click("cellar").free()));
        screens.put("HARBOUR", screen(Setup.named("Harbour").from(ref("A", "harbour"))));
        screens.put("CELLAR", screen(Setup.named("Cellar").from(ref("A", "cellar"))));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = listed(List.of(List.of("Mill"), List.of("Harbour", "Cellar")));
        game.shown = edge -> game.part == 1;
        game.arrival = edge -> {
            game.part = 0;
            return new Took(Arrival.AT_TARGET, edge.to());
        };

        loop(map, game, same(map), Duration.ofHours(1)).run();

        assertEquals(List.of("A.harbour→HARBOUR", "A.cellar→CELLAR"), game.taken.subList(0, 2));
        assertEquals(1, rowStops().size(), "the same rows again are no stop");
    }

    /** A drag that opened something: no second one is made, and what shows is judged as any screen is. */
    @Test
    void aScrollThatLeavesTheScreenIsTheListsLast() {
        noteAsList();
        Game game = listed(List.of(List.of("Mill"), List.of("Harbour"), List.of("Cellar")));
        game.scrollLeadsTo = null;

        loop(listScreen(), game, same(listScreen()), Duration.ofMinutes(20)).run();

        assertEquals(1, game.listScrolls);
        assertTrue(rowStops().isEmpty());
        assertEquals(List.of("unknown"), stops().stream().map(ExploreEvent.Stopped::stop)
                .filter(stop -> stop.kind() == StopKind.UNKNOWN_SCREEN).map(Stop::place).distinct().toList(),
                "no press is blamed for it");
    }

    /** The map whose screen X, with a press left to make, is reached by {@code gate} alone. */
    private static ScreenGraph behind(Button gate) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), gate));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        screens.put("X", screen(Setup.named("X").from(ref("A", "gate")), click("y").free()));
        screens.put("Y", screen(Setup.named("Y").from(ref("X", "y"))));
        return ScreenGraph.of(screens);
    }

    /** Runs {@code map} toward a goal behind its gate, the run's walks never by the gate; what the run said. */
    private String neverThrough(ScreenGraph map, Game game) {
        PrintStream real = System.out;
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        System.setOut(new PrintStream(said, true, StandardCharsets.UTF_8));
        try {
            toward(map, game, new ExploreGoal("the shop", null), s -> s).run();
        } finally {
            System.setOut(real);
        }
        assertFalse(game.walkedTo.contains("X"), game.walkedTo.toString());
        assertFalse(game.taken.contains("A.gate→X"), game.taken.toString());
        return said.toString(StandardCharsets.UTF_8);
    }

    /** The only way to a screen with work is one never pressed: not pressed, and the screen told as the user's. */
    @Test
    void aWalkNeverGoesThroughANeverWay() {
        journal().append(new ExploreEvent.Ranked("X", "y", 9, PressTag.SAFE, 0));
        String said = neverThrough(behind(click("gate").never("it buys")), new Game());

        assertTrue(said.contains("only a press you make reaches X"), said);
    }

    @Test
    void aWalkNeverGoesThroughAWayWithNoVerdict() {
        journal().append(new ExploreEvent.Ranked("X", "y", 9, PressTag.SAFE, 0));
        Game game = new Game();
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(30).toMillis()) journal().command("stop");
        };
        neverThrough(behind(click("gate")), game);
    }

    /** The gate is free, and a price beside it refused it when the run tried it: no walk presses it after. */
    @Test
    void aWalkNeverGoesThroughAWayAGuardRefused() {
        Game game = new Game();
        game.pricedPicture = click("gate").picture().id();
        String said = neverThrough(behind(click("gate").free()), game);

        assertEquals(1, events(ExploreEvent.Refused.class).size(), events(ExploreEvent.Refused.class).toString());
        assertTrue(said.contains("only a press you make reaches X"), said);
    }

    /** The way to the best press is free and never tried: its price is read before the walk presses it, not after. */
    @Test
    void aWalkReadsForAPriceBesideAWayNeverTried() {
        journal().append(new ExploreEvent.Ranked("X", "y", 9, PressTag.SAFE, 0));
        ScreenGraph map = behind(click("gate").free());
        Game game = new Game();
        game.walks = map;
        game.pricedPicture = click("gate").picture().id();

        toward(map, game, new ExploreGoal("the shop", null), s -> s).run();

        assertTrue(game.walkedTo.contains("X"), "the walk was tried: " + game.walkedTo);
        assertFalse(game.stepped.contains("A.gate→X"), game.stepped.toString());
        assertFalse(game.taken.contains("A.gate→X"), game.taken.toString());
        assertEquals(1, events(ExploreEvent.Refused.class).size(), events(ExploreEvent.Refused.class).toString());
        assertTrue(game.taken.contains("A.b→B"), "the run went on: " + game.taken);
        assertEquals(1, game.walkedTo.stream().filter("X"::equals).count(), "not walked to again");
    }

    /** With nothing against it the way is walked, and its text is read the first time only. */
    @Test
    void aWalkPressesAWayWithNoPriceBesideIt() {
        journal().append(new ExploreEvent.Ranked("X", "y", 9, PressTag.SAFE, 0));
        ScreenGraph map = behind(click("gate").free());
        Game game = new Game();
        game.walks = map;

        toward(map, game, new ExploreGoal("the shop", null), s -> s).run();

        assertTrue(game.stepped.contains("A.gate→X"), game.stepped.toString());
        assertTrue(game.taken.contains("X.y→Y"), game.taken.toString());
        assertTrue(events(ExploreEvent.Refused.class).isEmpty());
    }

    /** What is beside a press, all of it {@code colour}. */
    private static Beside beside(Color colour) {
        BufferedImage picture = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.setColor(colour);
        g.fillRect(0, 0, 40, 40);
        g.dispose();
        return new Beside(picture);
    }

    /**
     * A way let through once is read again only when the picture beside it differs: a price that shows later refuses
     * it, and what looks the same costs no text read.
     */
    @Test
    void aWayLetThroughIsReadAgainOnceThePictureBesideItDiffers() {
        journal().append(new ExploreEvent.Ranked("X", "y", 9, PressTag.SAFE, 0));
        ScreenGraph map = behind(click("gate").free());
        Game game = new Game();
        game.walks = map;
        game.beside = beside(Color.BLACK);
        toward(map, game, new ExploreGoal("the shop", null), s -> s).run();
        assertTrue(game.stepped.contains("A.gate→X"), game.stepped.toString());
        Edge gate = map.edges().stream().filter(e -> ExploreLoop.key(e).equals("A.gate→X")).findFirst().orElseThrow();
        PressGate.Asked asked = new PressGate.Asked("A", gate, gate.via(), gate.pick(), null, null, false);

        int read = game.reads;
        assertTrue(game.gate.opens(asked));
        assertEquals(read, game.reads, "the same picture is not read again");

        game.beside = beside(Color.WHITE);
        assertTrue(game.gate.opens(asked));
        assertEquals(read + 1, game.reads, "another picture is read");
        assertTrue(game.gate.opens(asked));
        assertEquals(read + 1, game.reads, "once");

        game.beside = beside(Color.RED);
        game.pricedPicture = click("gate").picture().id();
        assertFalse(game.gate.opens(asked));
        assertEquals(1, events(ExploreEvent.Refused.class).size(), events(ExploreEvent.Refused.class).toString());
    }

    /** With no picture to compare the text is read each time: what cannot be told is not let through unread. */
    @Test
    void aWayWhosePictureIsNotKnownIsReadEachTime() {
        journal().append(new ExploreEvent.Ranked("X", "y", 9, PressTag.SAFE, 0));
        ScreenGraph map = behind(click("gate").free());
        Game game = new Game();
        game.walks = map;
        toward(map, game, new ExploreGoal("the shop", null), s -> s).run();
        Edge gate = map.edges().stream().filter(e -> ExploreLoop.key(e).equals("A.gate→X")).findFirst().orElseThrow();

        game.pricedPicture = click("gate").picture().id();

        assertFalse(game.gate.opens(new PressGate.Asked("A", gate, gate.via(), gate.pick(), null, null, false)));
    }

    /** The run's own press of an input that is no way, asked once scrolled to, is said by the name the run gives it. */
    @Test
    void thePressOfWhatIsNoWayIsJudgedByItsField() {
        Button claim = click("claim_picture").free();
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        Map<String, Input> inputs = new LinkedHashMap<>();
        inputs.put("claim", claim);
        screens.put("A", new MapScreen(Setup.named("A").start(), inputs));
        ScreenGraph map = ScreenGraph.of(screens);
        Game game = new Game();
        loop(map, game, same(map), Duration.ofMinutes(1)).run();
        game.pricedPicture = claim.picture().id();

        assertFalse(game.gate.opens(new PressGate.Asked("A", null, claim, null, new Rect(0, 0, 9, 9), null, false)));

        ExploreEvent.Refused refused = events(ExploreEvent.Refused.class).getLast();
        assertEquals(Guards.Kind.TEXT, refused.guard());
        assertEquals("claim", refused.by());
    }

    /** A window that came in front while the list scrolled to a press stops the run; the press is made once it left. */
    @Test
    void aPressCoveredWhileItsListScrolledIsMadeOnceTheGameIsBack() {
        Game game = new Game();
        game.arrival = edge -> {
            if (game.taken.size() > 1) return new Took(Arrival.AT_TARGET, edge.to());
            game.front = new Foreground("com.android.chrome", "com.game");
            return new Took(Arrival.NOT_NOW, edge.from(), "refused once scrolled to");
        };
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(12).toMillis()) game.front = new Foreground("com.game", "com.game");
        };

        loop(map(), game, same(map()), Duration.ofMinutes(35)).run();

        assertEquals(StopKind.GUARD, stops().getFirst().stop().kind());
        String covered = game.taken.getFirst();
        assertEquals(2, game.taken.stream().filter(covered::equals).count(), game.taken.toString());
    }

    /** {@link #map()} with a popup, Offer, closed by {@code back}, over the game. */
    private ScreenGraph under(Game game, Button back) {
        Map<String, MapScreen> screens = new LinkedHashMap<>(map().screens());
        screens.put("OFFER", screen(Setup.named("Offer").back(back).popup()));
        ScreenGraph map = ScreenGraph.of(screens);
        game.popup = map.backOf("OFFER").orElseThrow();
        return map;
    }

    /** A run of an hour with {@code back} refused, the popup staying: left once to the user, and no restarts loop. */
    private Stop leftToTheUser(Button back, String priced) {
        Game game = new Game();
        game.pricedPicture = priced;
        ScreenGraph map = under(game, back);

        loop(map, game, same(map), Duration.ofHours(1)).run();

        assertEquals(0, game.popupsClosed);
        assertEquals(List.of(), game.taken);
        // Then the run waits, and says so once as it does whenever nothing is pressed for long.
        assertEquals(List.of(StopKind.STUCK), stops().stream().skip(1).map(s -> s.stop().kind()).toList());
        assertEquals(1, events(ExploreEvent.Refused.class).size(), events(ExploreEvent.Refused.class).toString());
        assertEquals(1, game.restarts);
        Stop stop = stops().getFirst().stop();
        assertEquals("OFFER", stop.screen());
        assertEquals("OFFER." + back.label(), stop.place());
        return stop;
    }

    @Test
    void aPopupClosedByANeverPressIsLeftToTheUser() {
        assertEquals(StopKind.GUARD, leftToTheUser(click("close_x").never("it buys"), "").kind());
    }

    @Test
    void aPopupClosedByAPressWithNoVerdictAsksForOne() {
        assertEquals(StopKind.NO_VERDICT, leftToTheUser(click("close_x"), "").kind());
    }

    @Test
    void aPopupWithAPriceBesideItsWayOutIsLeftToTheUser() {
        Button claim = click("claim").free();
        Stop stop = leftToTheUser(claim, claim.picture().id());

        assertEquals(StopKind.GUARD, stop.kind());
        assertTrue(stop.missing().contains("€ 4.99"), stop.missing());
    }

    /** The usual close button needs no verdict to close a popup; a price beside it refuses it all the same. */
    @Test
    void theUsualCloseButtonIsReadForAPriceOnly() {
        for (String priced : List.of("", click("close_x").picture().id())) {
            Game game = new Game();
            game.pricedPicture = priced;
            ScreenGraph map = map().withClose(click("close_x"));
            loop(map, game, same(map), Duration.ofMillis(1)).run();

            boolean opens = game.gate.opens(new PressGate.Asked("OFFER", null, map.close(), null, null, null, true));

            assertEquals(priced.isEmpty(), opens);
        }
    }

    /** A screen left by the usual close button: a price beside it refuses it, in a walk and as the run's own press. */
    @Test
    void aWayBackByTheUsualCloseButtonIsReadForAPrice() {
        for (String priced : List.of("", click("close_x").picture().id())) {
            Game game = new Game();
            game.pricedPicture = priced;
            Map<String, MapScreen> screens = new LinkedHashMap<>();
            screens.put("A", screen(Setup.named("A").start(), click("b").free()));
            screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
            ScreenGraph map = ScreenGraph.of(screens).withClose(click("close_x"));
            Edge back = map.backOf("B").orElseThrow();
            assertEquals(Optional.empty(), Optional.ofNullable(back.via()));

            loop(map, game, same(map), Duration.ofHours(1)).run();

            assertEquals(priced.isEmpty(), game.taken.contains("B.the way back→A"), game.taken.toString());
            assertEquals(priced.isEmpty(), game.gate.opens(
                    new PressGate.Asked("B", back, map.close(), null, null, null, false)));
        }
    }

    /** A popup with no button of its own, its way back held: the usual close button is that way, on it alone. */
    @Test
    void aPopupWhoseWayBackIsHeldIsNotClosedByTheUsualButton() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(map().screens());
        screens.put("OFFER", screen(Setup.named("Offer").popup()));
        screens.put("NEWS", screen(Setup.named("News").popup()));
        ScreenGraph map = ScreenGraph.of(screens).withClose(click("close_x"));
        journal().append(new ExploreEvent.Ranked("OFFER", "the way back", 0, PressTag.DESTRUCTIVE, 0));
        Game game = new Game();
        loop(map, game, same(map), Duration.ofMillis(1)).run();

        assertFalse(game.gate.opens(new PressGate.Asked("OFFER", null, map.close(), null, null, null, true)));
        assertTrue(game.gate.opens(new PressGate.Asked("NEWS", null, map.close(), null, null, null, true)));
    }

    /** Over what the map lacks, no close button is pressed that spends or that only the user presses. */
    @Test
    void anOverlayIsNotClosedByWhatSpendsOrDeletes() {
        Game game = new Game();
        ScreenGraph map = map();
        loop(map, game, same(map), Duration.ofMillis(1)).run();

        assertTrue(game.gate.opens(overlay(click("close_x").free())));
        assertFalse(game.gate.opens(overlay(click("claim").spends(Progress::gems))));
        assertFalse(game.gate.opens(overlay(click("delete_account").free())));
    }

    private static PressGate.Asked overlay(Button close) {
        return new PressGate.Asked(null, null, close, null, null, null, true);
    }

    /** Android's Back, let through once and the popup still there, is not pressed again each round. */
    @Test
    void whatDidNotCloseAPopupIsNotPressedAgain() {
        Game game = new Game();
        ScreenGraph map = under(game, click("close_x").never("it buys"));
        Edge way = game.popup;
        game.popup = null;
        loop(map, game, same(map), Duration.ofMillis(1)).run();
        PressGate.Asked back = new PressGate.Asked("OFFER", null, null, null, null, null, true);

        assertFalse(game.gate.opens(new PressGate.Asked("OFFER", way, way.via(), null, null, null, true)));
        assertTrue(game.gate.opens(back));
        game.gate.left("OFFER");

        assertFalse(game.gate.opens(back));
    }

    /** Parked with nobody answering, the popup is cleared by one restart of the game, and the run goes on. */
    @Test
    void aPopupLeftIsClearedByARestart() {
        Game game = new Game();
        game.restartClears = true;
        ScreenGraph map = under(game, click("close_x").never("it buys"));

        loop(map, game, same(map), Duration.ofHours(1)).run();

        assertEquals(1, game.restarts);
        assertTrue(game.taken.contains("A.b→B"), game.taken.toString());
        assertEquals(0, game.popupsClosed);
    }

    @Test
    void aPopupTheUserClosesLetsTheRunGoOn() {
        Game game = new Game();
        ScreenGraph map = under(game, click("close_x").never("it buys"));
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(40).toMillis()) game.popup = null;
        };

        loop(map, game, same(map), Duration.ofHours(1)).run();

        assertTrue(game.taken.contains("A.b→B"), game.taken.toString());
    }

    @Test
    void aPopupWithAFreeWayOutIsClosed() {
        Game game = new Game();
        ScreenGraph map = under(game, click("close_x").free());

        loop(map, game, same(map), Duration.ofHours(1)).run();

        assertEquals(1, game.popupsClosed);
        assertTrue(game.taken.contains("A.b→B"), game.taken.toString());
        assertTrue(events(ExploreEvent.Refused.class).isEmpty());
    }

    /** The press did open something: the popup it met is the user's to close, the way is no wrong one. */
    @Test
    void aWayThatMeetsAPopupLeftIsNoWrongArrival() {
        Game game = new Game();
        ScreenGraph map = under(game, click("close_x").never("it buys"));
        Edge popup = game.popup;
        game.popup = null;
        game.arrival = edge -> {
            if (!edge.label().equals("b")) return new Took(Arrival.AT_TARGET, edge.to());
            game.popup = popup;
            game.popupCloses();
            return new Took(Arrival.UNCHANGED, edge.from(), "Offer is left to you");
        };

        loop(map, game, same(map), Duration.ofHours(1)).run();

        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.WRONG_ARRIVAL), stops().toString());
        assertEquals("OFFER", stops().getFirst().stop().screen());
    }

    /** How often A's way {@code b} is pressed when a popup is left the first time, which a restart then clears. */
    private long pressedUnderAPopup(Button b) {
        Game game = new Game();
        Map<String, MapScreen> screens = new LinkedHashMap<>(under(game, click("close_x").never("it buys")).screens());
        screens.put("A", screen(Setup.named("A").start(), b, click("d").free()));
        ScreenGraph map = ScreenGraph.of(screens);
        Edge popup = game.popup;
        game.popup = null;
        game.restartClears = true;
        game.arrival = edge -> {
            if (!edge.label().equals("b") || game.restarts > 0) return new Took(Arrival.AT_TARGET, edge.to());
            game.popup = popup;
            game.popupCloses();
            return new Took(Arrival.UNCHANGED, edge.from(), "Offer is left to you");
        };

        loop(map, game, same(map), Duration.ofHours(1)).run();

        return game.taken.stream().filter("A.b→B"::equals).count();
    }

    /** The popup may have come before the press, which was then not made: the way is not tried yet. */
    @Test
    void aWayThatMeetsAPopupLeftIsPressedAgainOnce() {
        assertEquals(2, pressedUnderAPopup(click("b").free()));
    }

    /** It may have been pressed all the same: what spends is never pressed twice for that. */
    @Test
    void aWayThatSpendsIsNotPressedAgainForAPopup() {
        assertEquals(1, pressedUnderAPopup(click("b").spends(Progress::gems)));
    }

    /** Refused one way out, the popup closed by another: the restart it may still need is not spent on what follows. */
    @Test
    void aPopupClosedAnotherWayKeepsItsRestart() {
        Game game = new Game();
        ScreenGraph map = under(game, click("close_x").never("it buys"));
        Edge popup = game.popup;
        game.backCloses = true;
        game.recovers = false;
        game.onRestart = () -> {
            game.backCloses = false;
            if (game.restarts == 1) game.popup = popup;
            else game.popup = null;
        };

        loop(map, game, same(map), Duration.ofHours(1)).run();

        assertEquals(2, game.restarts);
        assertFalse(game.taken.isEmpty(), "the run went on");
    }

    /** A tab shows its parent's buttons: one refused on the tab is kept off on the parent too. */
    @Test
    void aWayRefusedOnATabIsKeptOffOnItsParent() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start().from(ref("B", "home")), click("b").free(),
                click("gate").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b")).tab(), click("home").free()));
        screens.put("X", screen(Setup.named("X").from(ref("A", "gate")), click("y").free()));
        screens.put("Y", screen(Setup.named("Y").from(ref("X", "y"))));
        ScreenGraph map = ScreenGraph.of(screens);
        assertTrue(map.edges().stream().anyMatch(e -> e.from().equals("B") && e.label().equals("gate")),
                "the tab has its parent's way");
        Game game = new Game();
        game.at = "B";
        game.pricedPicture = click("gate").picture().id();

        List<Boolean> kept = new ArrayList<>();
        Edge parents = map.edges().stream().filter(e -> e.from().equals("A") && e.label().equals("gate"))
                .findFirst().orElseThrow();
        // A walk asks once the tab's was refused, and before the parent's own is tried.
        journal().append(new ExploreEvent.Refused("B", "gate", Guards.Kind.TEXT, "a price", 1));
        heldAndLeft(StopKind.WRONG_ARRIVAL, "B", "B.home→A", Set.of("B.home→A"));
        game.dev = true;
        game.arrival = edge -> {
            kept.add(game.refused.test(parents));
            return new Took(Arrival.AT_TARGET, edge.to());
        };

        new ExploreLoop(map, game, same(map), Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(Duration.ofMinutes(5)), () -> game.nowMs)
                .resuming(ResumeFile.pending(journal(), why -> {})).run();

        assertTrue(kept.getFirst(), "kept off on the parent");
        assertFalse(game.taken.contains("B.gate→X"), game.taken.toString());
    }

    /** What was refused before a restart is refused after it: the journal says it, until the press was made. */
    @Test
    void aRestartKeepsOffWhatAGuardRefused() {
        ScreenGraph map = map();
        Edge d = map.edges().stream().filter(e -> e.label().equals("d")).findFirst().orElseThrow();
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.b→B", Set.of("A.b→B"));
        journal().append(new ExploreEvent.Refused("A", "d", Guards.Kind.TEXT, "a price", 1));
        // Refused once its list scrolled to it, the press ended as one not made.
        journal().append(new ExploreEvent.Tried("A", "d", ExploreLoop.Mode.UNTRIED, Arrival.NOT_NOW, 1));
        Game game = new Game();
        game.dev = true;
        List<Boolean> kept = new ArrayList<>();
        game.arrival = edge -> {
            kept.add(game.refused.test(d));
            return new Took(Arrival.AT_TARGET, edge.to());
        };

        resumed(game, Duration.ofMinutes(5)).run();

        assertTrue(kept.getFirst(), "kept off as the replay begins");
    }

    /** A press the Reader ranked toward the goal that nobody watching may make leaves the run stuck on it. */
    @Test
    void aGoalPressWaitingOnTheUserEndsTheRunStuck() {
        journal().append(new ExploreEvent.Ranked("A", "delete", 5, PressTag.SAFE, 0));
        Game game = new Game();

        assertEquals(ExploreLoop.End.STUCK,
                toward(withDelete(), game, new ExploreGoal("the shop", null), s -> s).run());

        assertFalse(game.taken.contains("A.delete→X"), game.taken.toString());
        assertEquals(FindingKind.STUCK, events(ExploreEvent.Finding.class).getLast().kind());
    }

    /** Ranks carried from a run toward a goal are not the order of a run with none. */
    @Test
    void aRunWithNoGoalKeepsTheMapsOrder() {
        journal().append(new ExploreEvent.Ranked("A", "d", 9, PressTag.SAFE, 0));
        Game game = new Game();

        toward(map(), game, ExploreGoal.NONE, s -> s).run();

        assertEquals("A.b→B", game.taken.getFirst(), game.taken.toString());
    }

    /** A spent press budget ends the run, and what it ranked and did not press is carried to the next run. */
    @Test
    void aSpentPressBudgetEndsTheRunAndTheFrontierCarriesOver(@TempDir Path project) {
        Journal first = Journal.begin(project, 1_000);
        first.append(new ExploreEvent.Ranked("A", "d", 9, PressTag.SAFE, 0));
        first.append(new ExploreEvent.Ranked("A", "b", 1, PressTag.SAFE, 0));
        Game game = new Game();

        ExploreLoop.End end = new ExploreLoop(map(), game, same(map()), Guards.with(List.of()), first,
                ExploreLoop.Settings.DEFAULT.within(Duration.ofHours(1)).spending(1, 0), () -> game.nowMs)
                .toward(new ExploreGoal("reach B", null)).run();

        assertEquals(ExploreLoop.End.BUDGET, end);
        assertEquals(List.of("A.d→D"), game.taken);
        List<ExploreEvent.Ranked> carried = Journal.begin(project, 2_000).events().stream()
                .filter(ExploreEvent.Ranked.class::isInstance).map(ExploreEvent.Ranked.class::cast).toList();
        assertEquals(List.of("A.b"), carried.stream().map(r -> r.screen() + "." + r.press()).toList());
    }

    /** A fact group of the test's, for an input to spend. */
    private interface Progress {
        int gems();
    }

    @Test
    void newScreenIsAnEventNotAStop() {
        Game game = new Game();

        assertEquals(ExploreLoop.End.DONE, loop(map(), game, same(map()), Duration.ofMinutes(5)).run());

        List<ExploreEvent.NewScreen> found = events(ExploreEvent.NewScreen.class);
        assertEquals(List.of("A", "B", "D"), found.stream().map(ExploreEvent.NewScreen::screen).toList());
        assertEquals("A", found.get(1).from());
        assertEquals("b", found.get(1).by());
        assertTrue(stops().isEmpty(), stops().toString());
        assertTrue(game.taken.containsAll(List.of("A.b→B", "A.d→D")), game.taken.toString());
    }

    /** {@code maxScreens} ends the run once it has been on that many screens, long before its time is spent. */
    @Test
    void aScreenBudgetEndsTheRun() {
        Game game = new Game();

        ExploreLoop.End end = new ExploreLoop(map(), game, same(map()), Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(Duration.ofHours(5)).upTo(2), () -> game.nowMs).run();

        assertEquals(ExploreLoop.End.BUDGET, end);
        assertEquals(List.of("A", "B"), events(ExploreEvent.NewScreen.class).stream()
                .map(ExploreEvent.NewScreen::screen).toList());
        assertTrue(game.nowMs < Duration.ofMinutes(5).toMillis(), "ended by screens, not time: " + game.nowMs);
    }

    @Test
    void untaggedMapGivesOneBatchStop() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b"), click("d")));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        Game game = new Game();

        loop(ScreenGraph.of(screens), game, same(map()), Duration.ofMinutes(30)).run();

        Stop batch = stops().getFirst().stop();
        assertEquals(StopKind.NO_VERDICT, batch.kind());
        assertEquals("A", batch.screen());
        assertTrue(batch.missing().contains("A.b") && batch.missing().contains("A.d"), batch.missing());
        // A way back has no input to judge: only what is in front guards it.
        assertTrue(game.taken.stream().noneMatch(t -> t.startsWith("A.")),
                "no input pressed without a verdict: " + game.taken);
        assertEquals(1, stops().stream().filter(s -> s.stop().kind() == StopKind.NO_VERDICT).count(),
                "asked once, and not again for each input");
    }

    /** SwordXStaff's first goal run asked for 205 verdicts before it moved: only the screen it stands on is asked. */
    @Test
    void aMapWithNoVerdictsIsAskedForOneScreenAtATimeAsTheRunGetsThere() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b"), click("d")));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b")), click("deep")));
        for (int i = 0; i < 40; i++) {
            screens.put("S" + i, screen(Setup.named("S" + i).from(ref("B", "deep")), click("v"), click("w"), click("x"),
                    click("y"), click("z")));
        }
        Map<String, MapScreen> judged = new LinkedHashMap<>(screens);
        judged.put("A", screen(Setup.named("A").start(), click("b").free(), click("d").never("it buys")));
        Game game = new Game();
        game.onIdle = () -> {
            if (stops().size() == 1 && events(ExploreEvent.Reloaded.class).isEmpty()) {
                journal().command("resume " + openStop());
            }
        };

        loop(ScreenGraph.of(screens), game, () -> new ExploreLoop.Reload.Reloaded(1, ScreenGraph.of(judged), null,
                List.of()), Duration.ofMinutes(5)).run();

        List<Stop> asked = stops().stream().map(ExploreEvent.Stopped::stop)
                .filter(s -> s.kind() == StopKind.NO_VERDICT).toList();
        assertEquals(List.of("A", "B"), asked.stream().map(Stop::screen).toList());
        assertEquals("2 inputs have no verdict; say free, spends or never for each: A.b, A.d", asked.get(0).missing());
        assertEquals("1 input has no verdict; say free, spends or never for each: B.deep", asked.get(1).missing());
        assertEquals(1, events(ExploreEvent.Fixed.class).size(), "A's verdicts took");
    }

    /** A's verdicts are left parked, and C, reached by a free way, asks its own; its resume loads {@code a}, {@code c}. */
    private Game verdictsParkedOnA(MapScreen a, MapScreen c) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b"), click("c").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        screens.put("C", screen(Setup.named("C").from(ref("A", "c")), click("x")));
        Map<String, MapScreen> resumed = new LinkedHashMap<>(screens);
        resumed.put("A", a);
        resumed.put("C", c);
        Game game = new Game();
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && "C".equals(stops().getLast().stop().screen())) {
                sent[0] = true;
                journal().command("resume " + openStop());
            }
        };
        loop(ScreenGraph.of(screens), game, same(ScreenGraph.of(resumed)), Duration.ofMinutes(14)).run();
        return game;
    }

    private List<Stop> verdictStops() {
        return stops().stream().map(ExploreEvent.Stopped::stop).filter(s -> s.kind() == StopKind.NO_VERDICT).toList();
    }

    @Test
    void aWayRefusedForItsVerdictIsPressedOnceItHasOneAndItsParkedStopCloses() {
        Game game = verdictsParkedOnA(screen(Setup.named("A").start(), click("b").free(), click("c").free()),
                screen(Setup.named("C").from(ref("A", "c")), click("x").never("it buys")));

        assertEquals(List.of("A", "C"), verdictStops().stream().map(Stop::place).toList());
        assertTrue(game.taken.contains("A.b→B"), game.taken.toString());
        assertTrue(journal().queue().isEmpty(), "A's stop closed with its inputs judged");
    }

    @Test
    void anInputAddedWhileItsScreensStopIsParkedIsAskedForAlone() {
        Game game = verdictsParkedOnA(screen(Setup.named("A").start(), click("b"), click("c").free(), click("e")),
                screen(Setup.named("C").from(ref("A", "c")), click("x").never("it buys")));

        assertEquals(List.of("A", "C", "A#2"), verdictStops().stream().map(Stop::place).toList());
        assertTrue(verdictStops().getLast().missing().endsWith("each: A.e"), verdictStops().getLast().missing());
        assertFalse(game.taken.contains("A.b→B"), "still without a verdict");
    }

    @Test
    void whatARunBeforeLeftParkedIsNotAskedForAgain() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b")));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        loop(ScreenGraph.of(screens), new Game(), same(ScreenGraph.of(screens)), Duration.ofMinutes(14)).run();
        assertEquals(1, journal().queue().size());

        loop(ScreenGraph.of(screens), new Game(), same(ScreenGraph.of(screens)), Duration.ofMinutes(14)).run();

        assertEquals(1, verdictStops().size(), verdictStops().toString());
    }

    /** A dialog opened from B and from A: its close goes back where the game came from, not to its first parent. */
    private static ScreenGraph dialogMap() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b").free(), click("p").free(), click("d").free()));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b")), click("x").free()));
        screens.put("D", screen(Setup.named("D").from(ref("A", "d"))));
        screens.put("P", screen(Setup.named("P").from(ref("B", "x")).alsoFrom(List.of(Way.of(ref("A", "p"))))
                .back(ref("P", "close")), click("close").free()));
        return ScreenGraph.of(screens);
    }

    @Test
    void aWayBackArrivesWhereTheGameCameFrom() {
        Game game = new Game();
        // The game's history: a way in pushes the screen it left, a way back pops it (P's close after A.p lands on A).
        Deque<String> came = new ArrayDeque<>();
        game.arrival = edge -> {
            if (!edge.back()) {
                came.push(edge.from());
                return new Took(Arrival.AT_TARGET, edge.to());
            }
            String to = came.pop();
            return new Took(to.equals(edge.to()) ? Arrival.AT_TARGET : Arrival.ELSEWHERE, to);
        };

        loop(dialogMap(), game, same(dialogMap()), Duration.ofMinutes(14)).run();

        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.WRONG_ARRIVAL), stops().toString());
        assertTrue(game.taken.stream().anyMatch(k -> k.startsWith("P.")), game.taken.toString());
    }

    @Test
    void aWayBackToAScreenThatNeverLedThereStops() {
        Game game = new Game();
        game.arrival = edge -> edge.back() && edge.from().equals("P") ? new Took(Arrival.ELSEWHERE, "D")
                : new Took(Arrival.AT_TARGET, edge.to());

        loop(dialogMap(), game, same(dialogMap()), Duration.ofMinutes(14)).run();

        assertTrue(stops().stream().anyMatch(s -> s.stop().kind() == StopKind.WRONG_ARRIVAL), stops().toString());
    }

    @Test
    void parkedStopIsAvoidedAndNotRepeated() {
        Game game = new Game();
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());

        loop(map(), game, same(map()), Duration.ofMinutes(14)).run();

        List<ExploreEvent.Stopped> wrong = stops().stream()
                .filter(s -> s.stop().kind() == StopKind.WRONG_ARRIVAL).toList();
        assertEquals(1, wrong.size(), stops().toString());
        assertEquals(1, game.taken.stream().filter("A.b→B"::equals).count(), "its place avoided once parked");
        assertEquals(List.of(wrong.getFirst().stop().id()), journal().queue().stream().map(Stop::id).toList());
        assertTrue(game.taken.contains("A.d→D"), "the run went on elsewhere");
    }

    @Test
    void foreignWindowNeverParks() {
        Game game = new Game();
        game.front = new Foreground("com.android.chrome", "com.game");
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(12).toMillis()) game.front = new Foreground("com.game", "com.game");
        };

        loop(map(), game, same(map()), Duration.ofMinutes(35)).run();

        Stop guard = stops().getFirst().stop();
        assertEquals(StopKind.GUARD, guard.kind());
        assertTrue(guard.missing().contains("com.android.chrome"), guard.missing());
        assertTrue(events(ExploreEvent.Parked.class).isEmpty(), "never parked, 12 min in front");
        assertEquals(guard.id(), events(ExploreEvent.Fixed.class).getFirst().stopId());
        assertTrue(game.taken.contains("A.b→B"), "pressed once the game was back");
    }

    /**
     * A press that left the app for the launcher is no screen to map: the app is brought back at once, said once, and
     * the run goes on with no stop (the Reader made the launcher a screen, 2026-11-25).
     */
    @Test
    void anAppLeftForTheLauncherIsBroughtBackWithNoStop() {
        Game game = new Game();
        game.front = new Foreground("com.android.launcher3", "com.game");
        game.bringsBack = true;

        loop(map(), game, same(map()), Duration.ofMinutes(35)).run();

        assertTrue(stops().isEmpty(), stops().toString());
        List<ExploreEvent.Refused> left = events(ExploreEvent.Refused.class);
        assertEquals(1, left.size(), left.toString());
        assertTrue(left.getFirst().why().contains("com.android.launcher3 came in front of com.game"), left.toString());
        assertTrue(game.taken.contains("A.b→B"), "pressed once the app was back");
    }

    /** A window that stays in front past the stuck time ends the run: never parked, nothing pressed into it. */
    @Test
    void stuckIsCheckedWhilePaused() {
        Game game = new Game();
        game.front = new Foreground("com.android.chrome", "com.game");

        ExploreLoop.End end = loop(map(), game, same(map()), Duration.ofMinutes(60)).run();

        assertEquals(ExploreLoop.End.STUCK, end);
        assertTrue(game.nowMs < Duration.ofMinutes(20).toMillis(), "ended at the stuck time: " + game.nowMs);
        assertTrue(game.taken.isEmpty(), game.taken.toString());
        assertTrue(events(ExploreEvent.Parked.class).isEmpty());
    }

    /** A run whose map is built and has nothing left to press ends by itself, not after the stuck time (2026-11-24). */
    @Test
    void aMapWithNothingLeftEndsDoneAtOnce() {
        Game game = new Game();

        ExploreLoop.End end = loop(map(), game, same(map()), Duration.ofMinutes(60)).run();

        assertEquals(ExploreLoop.End.DONE, end);
        assertTrue(game.nowMs < Duration.ofMinutes(2).toMillis(), "ended at once, not at the stuck time: " + game.nowMs);
        assertEquals(ExploreLoop.End.DONE, events(ExploreEvent.Ended.class).getLast().end());
        assertTrue(stops().stream().noneMatch(s -> s.stop().kind() == StopKind.STUCK), stops().toString());
    }

    /** What is still open while nothing can be pressed is said in a stop at once, not after the stuck time. */
    @Test
    void aRunWithAScreenStillOpenStopsAtOnceNamingIt() {
        Game game = new Game();
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());

        loop(map(), game, same(map()), Duration.ofMinutes(90)).run();

        Stop stuck = stops().stream().map(ExploreEvent.Stopped::stop).filter(s -> s.kind() == StopKind.STUCK)
                .findFirst().orElseThrow();
        assertTrue(stuck.missing().contains("still open"), stuck.missing());
        assertTrue(stuck.at() < Duration.ofMinutes(12).toMillis(), "raised at once: " + stuck.at());
    }

    /** The start-of-run batch of inputs with no verdict parks like any stop nobody answers. */
    @Test
    void everyBlockingStopEndsOnItsBudget() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("b"), click("d")));
        screens.put("B", screen(Setup.named("B").from(ref("A", "b"))));
        Game game = new Game();

        loop(ScreenGraph.of(screens), game, same(map()), Duration.ofMinutes(15)).run();

        Stop batch = stops().getFirst().stop();
        assertEquals(StopKind.NO_VERDICT, batch.kind());
        assertTrue(events(ExploreEvent.Parked.class).stream().anyMatch(p -> p.stopId().equals(batch.id())),
                "parked after 10 min");
        assertTrue(game.taken.stream().noneMatch(t -> t.startsWith("A.")),
                "still no input pressed without a verdict: " + game.taken);
    }

    @Test
    void resumeCommandReloadsAndChecksTheStopIsGone() {
        Game game = new Game();
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());
        int[] reloads = {0};
        ExploreLoop.Reload reload = () -> {
            reloads[0]++;
            if (reloads[0] == 1) return new ExploreLoop.Reload.Reloaded(0, map(), null, List.of("Shop.java:3: ';' expected"));
            // The second compiles but fixes nothing; the third fixes the way.
            if (reloads[0] == 3) game.arrival = edge -> new Took(Arrival.AT_TARGET, edge.to());
            return new ExploreLoop.Reload.Reloaded(reloads[0] - 1, map(), null, List.of());
        };
        game.onIdle = () -> {
            if (!stops().isEmpty() && game.nowMs % 60_000 == 0) journal().command("resume " + openStop());
        };

        loop(map(), game, reload, Duration.ofMinutes(8)).run();

        List<ExploreEvent.Reloaded> reloaded = events(ExploreEvent.Reloaded.class);
        assertTrue(reloaded.getFirst().refused(), "a compile error refuses the resume");
        List<ExploreEvent.Stopped> stopped = stops();
        assertEquals(2, stopped.size(), stopped.toString());
        assertFalse(stopped.getFirst().again());
        assertTrue(stopped.get(1).again(), "the same stop at once after a reload");
        assertTrue(stopped.get(1).stop().missing().startsWith("the fix did not take"), stopped.get(1).stop().missing());
        List<ExploreEvent.Fixed> fixed = events(ExploreEvent.Fixed.class);
        assertEquals(List.of(stopped.get(1).stop().id()), fixed.stream().map(ExploreEvent.Fixed::stopId).toList(),
                "only the resume that took is fixed");
        assertEquals(3, game.taken.stream().filter("A.b→B"::equals).count());
    }

    @Test
    void staleResumeDoesNotHoldParking() {
        Game game = new Game();
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());
        game.onIdle = () -> {
            if (game.nowMs % 60_000 == 0) journal().command("resume crash-99");
        };

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        assertEquals(1, events(ExploreEvent.Parked.class).size(), "parked on time despite the stale resumes");
        assertTrue(events(ExploreEvent.Reloaded.class).stream().allMatch(ExploreEvent.Reloaded::refused),
                "a stale resume reloads nothing, and says so");
    }

    @Test
    void aFaultIsHeldPastParkAfter() {
        Game game = new Game();
        game.dev = true;
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(35).toMillis()) journal().command("stop");
        };
        ExploreLoop loop = loop(map(), game, same(map()), Duration.ofHours(2));

        ExploreLoop.Paused paused = loop.fault(StopKind.WRONG_ARRIVAL, "A", "A.b→B", "did-not-take",
                "what the tree settled did not take", "NewWay A.b → B");

        assertEquals(ExploreLoop.Paused.END, paused, "held until the run was stopped, 35 min in");
        Stop held = stops().getFirst().stop();
        assertEquals(StopKind.FAULT, held.kind());
        assertEquals(List.of(new ExploreEvent.Faulted(held.id(), "did-not-take", "what the tree settled did not take",
                "NewWay A.b → B", "9.9.9-SNAPSHOT", 0)), events(ExploreEvent.Faulted.class));
        assertTrue(events(ExploreEvent.Parked.class).isEmpty(), "never parked, 3 times its parking time");
        assertTrue(journal().queue().isEmpty());
    }

    @Test
    void aFaultIsAPlainStopOutOfDevMode() {
        Game game = new Game();
        ExploreLoop loop = loop(map(), game, same(map()), Duration.ofHours(2));

        ExploreLoop.Paused paused = loop.fault(StopKind.WRONG_ARRIVAL, "A", "A.b→B", "did-not-take",
                "what the tree settled did not take", "NewWay A.b → B");

        assertEquals(ExploreLoop.Paused.PARKED, paused);
        assertEquals(StopKind.WRONG_ARRIVAL, stops().getFirst().stop().kind());
        assertTrue(events(ExploreEvent.Faulted.class).isEmpty(), "a bot's author is never told to edit the SDK");
    }

    @Test
    void aCommandFaultTurnsTheOpenStopIntoAFault() {
        Game game = new Game();
        game.dev = true;
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());
        int[] reloads = {0};
        ExploreLoop.Reload reload = () -> {
            reloads[0]++;
            return new ExploreLoop.Reload.Reloaded(2, map(), null, List.of());
        };
        game.onIdle = () -> {
            if (game.nowMs == Duration.ofMinutes(1).toMillis()) {
                journal().command("fault " + openStop() + " judged a toggle as navigation");
            }
            if (game.nowMs == Duration.ofMinutes(20).toMillis()) journal().command("resume " + openStop());
        };

        loop(map(), game, reload, Duration.ofMinutes(40)).run();

        String id = stops().getFirst().stop().id();
        assertEquals(1, stops().size(), stops().toString());
        assertEquals(List.of(new ExploreEvent.Faulted(id, "claude", "judged a toggle as navigation", "",
                "9.9.9-SNAPSHOT", Duration.ofMinutes(1).toMillis())), events(ExploreEvent.Faulted.class));
        assertTrue(events(ExploreEvent.Parked.class).isEmpty(), "held, not parked");
        assertEquals(List.of(ExploreLoop.FAULT_RESUMES), events(ExploreEvent.Reloaded.class).getFirst().errors());
        assertEquals(0, reloads[0], "a fault resumes through reload_sdk, not by reloading the bot");
        assertFalse(game.taken.contains("A.d→D"), "the run held, it went nowhere else");
    }

    @Test
    void aFaultHoldsWhileAPlainStopStaysParked() {
        Game game = new Game();
        game.dev = true;
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && !stops().isEmpty() && stops().getLast().stop().kind() == StopKind.STUCK) {
                sent[0] = true;
                journal().command("fault " + openStop() + " stuck while inputs were left");
            }
        };

        loop(map(), game, same(map()), Duration.ofMinutes(90)).run();

        String wrong = stops().getFirst().stop().id();
        String stuck = stops().getLast().stop().id();
        assertTrue(sent[0], stops().toString());
        assertEquals(List.of(wrong), events(ExploreEvent.Parked.class).stream().map(ExploreEvent.Parked::stopId).toList());
        assertEquals(List.of(stuck), events(ExploreEvent.Faulted.class).stream().map(ExploreEvent.Faulted::stopId).toList());
        assertEquals(List.of(wrong), journal().queue().stream().map(Stop::id).toList(), "the plain stop stays queued");
    }

    /** A game on a page no screen matches, which the run settles; resumed once with {@code skipped}, stopped at 40 min. */
    private Game settledPage(boolean dev, List<String> skipped) {
        Game game = new Game();
        game.dev = dev;
        game.at = null;
        game.state = Effect.State.of(page(web("heading", "Pricing plans", Set.of())), "/pricing");
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(40).toMillis()) journal().command("stop");
            else if (!sent[0] && !events(ExploreEvent.Settled.class).isEmpty()) {
                sent[0] = true;
                journal().command(Journal.Command.resume(openStop(), skipped));
            }
        };
        return game;
    }

    @Test
    void aSkippedAnswerIsATypedStopNotAFault() {
        Game game = settledPage(true, List.of("x: no screen GONE in the map."));

        loop(map(), game, same(map()), Duration.ofHours(2)).run();

        String settled = stops().getFirst().stop().id();
        Stop unwritten = stops().get(1).stop();
        assertEquals(StopKind.UNWRITTEN, unwritten.kind(), "the bot's to fix, even in dev mode");
        assertTrue(unwritten.missing().contains(settled) && unwritten.missing().contains("x: no screen GONE in the map."),
                unwritten.missing());
        assertTrue(unwritten.missing().contains("settled: [NewScreen"), unwritten.missing());
        assertTrue(events(ExploreEvent.Faulted.class).isEmpty(), events(ExploreEvent.Faulted.class).toString());
    }

    @Test
    void whatWasLeftOutOutlivesARefusedReload() {
        Game game = settledPage(true, List.of("x: no screen GONE in the map."));
        Runnable first = game.onIdle;
        game.onIdle = () -> {
            first.run();
            // The bot did not compile: Claude fixes it and resumes with a plain resume, which says nothing left out.
            List<ExploreEvent.Reloaded> reloads = events(ExploreEvent.Reloaded.class);
            if (reloads.size() == 1 && reloads.getFirst().refused() && !journal().commandWaiting()) {
                journal().command("resume " + reloads.getFirst().stopId());
            }
        };
        int[] reloads = {0};
        ExploreLoop.Reload reload = () -> ++reloads[0] == 1
                ? new ExploreLoop.Reload.Reloaded(1, map(), null, List.of("Shop.java:3: ';' expected"))
                : new ExploreLoop.Reload.Reloaded(2, map(), null, List.of());

        loop(map(), game, reload, Duration.ofHours(2)).run();

        assertTrue(stops().stream().map(ExploreEvent.Stopped::stop).anyMatch(stop -> stop.kind() == StopKind.UNWRITTEN
                && stop.missing().contains("x: no screen GONE in the map.")), stops().toString());
    }

    @Test
    void aSkippedAnswerIsSaidOutOfDevMode() {
        Game game = settledPage(false, List.of("x: no screen GONE in the map."));

        loop(map(), game, same(map()), Duration.ofHours(2)).run();

        Stop said = stops().get(1).stop();
        assertEquals(StopKind.UNWRITTEN, said.kind());
        assertTrue(said.missing().contains("x: no screen GONE in the map."), said.missing());
        assertFalse(JournalView.of(journal()).settled(said), "Claude's to write, not the plugin side's");
        assertTrue(events(ExploreEvent.Faulted.class).isEmpty());
    }

    @Test
    void aSettleThatDidNotTakeIsAFault() {
        // Resumed with nothing skipped, and the page is still none of the map's: what was written did not take.
        Game game = settledPage(true, List.of());

        loop(map(), game, same(map()), Duration.ofHours(2)).run();

        ExploreEvent.Faulted fault = events(ExploreEvent.Faulted.class).getFirst();
        assertEquals("did-not-take", fault.source());
        assertTrue(fault.evidence().startsWith("settled again: [NewScreen"), fault.evidence());
        assertEquals(StopKind.FAULT, stops().get(1).stop().kind());
        assertEquals(stops().getFirst().stop().place(), stops().get(1).stop().place());
    }

    @Test
    void anExceptionInTheLoopIsAFault() {
        Game game = new Game();
        game.dev = true;
        game.lookThrows = new IllegalStateException("no look");
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(30).toMillis()) journal().command("stop");
        };

        loop(map(), game, same(map()), Duration.ofHours(2)).run();

        Stop stop = stops().getFirst().stop();
        assertEquals(StopKind.FAULT, stop.kind());
        assertEquals("A:IllegalStateException", stop.place());
        ExploreEvent.Faulted fault = events(ExploreEvent.Faulted.class).getFirst();
        assertEquals("exception", fault.source());
        assertTrue(fault.evidence().startsWith("java.lang.IllegalStateException: no look\n  at "), fault.evidence());
    }

    @Test
    void theBotsExceptionStaysACrash() {
        Game game = new Game();
        game.dev = true;
        IllegalStateException thrown = new IllegalStateException("the bot's own");
        thrown.setStackTrace(new StackTraceElement[]{new StackTraceElement("com.example.bot.Farm", "run", "Farm.java", 3),
                new StackTraceElement("com.botmaker.sdk.internal.explore.LivePlay", "look", "LivePlay.java", 9)});
        game.lookThrows = thrown;
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(5).toMillis()) journal().command("stop");
        };

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        assertEquals(StopKind.CRASH, stops().getFirst().stop().kind());
        assertTrue(events(ExploreEvent.Faulted.class).isEmpty());
    }

    @Test
    void aHeldFaultWritesItsMemory() {
        Game game = new Game();
        game.dev = true;
        game.lookThrows = new IllegalStateException("no look");
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(30).toMillis()) journal().command("stop");
        };

        loop(map(), game, same(map()), Duration.ofHours(2)).run();

        ResumeFile file = ResumeFile.read(journal(), why -> {}).orElseThrow();
        assertEquals(stops().getFirst().stop(), file.fault());
        assertEquals(StopKind.CRASH, file.replays(), "what its place raised before it was a fault");
        assertEquals("exception", file.source());
        assertEquals(Set.of("A"), file.seen());
        assertTrue(JournalView.of(journal()).heldWhenLeft(file.fault().id()), "the run ended holding it");
    }

    /**
     * A run that held {@code fault-3} on {@code place} of {@code screen}, its memory written with {@code tried}, then
     * ended as the SDK's reload ends it.
     */
    private void heldAndLeft(StopKind replays, String screen, String place, Set<String> tried) {
        heldAndLeft(replays, screen, place, tried, ExploreBudget.NONE);
    }

    /** {@link #heldAndLeft(StopKind, String, String, Set)} by a run started with {@code budget}. */
    private void heldAndLeft(StopKind replays, String screen, String place, Set<String> tried, ExploreBudget budget) {
        heldAndLeft(replays, screen, place, tried, budget, Duration.ZERO, 0);
    }

    /** As above, the run having spent {@code time} and {@code presses} when it held. */
    private void heldAndLeft(StopKind replays, String screen, String place, Set<String> tried, ExploreBudget budget,
                             Duration time, int presses) {
        Journal journal = journal();
        Stop fault = new Stop("fault-3", StopKind.FAULT, screen, place, "", List.of(), List.of(), Map.of(), List.of(),
                "judged wrong", 1);
        journal.append(new ExploreEvent.Began(true, 0));
        journal.append(new ExploreEvent.Stopped(fault, false, 1));
        journal.append(new ExploreEvent.Faulted("fault-3", "claude", "judged wrong", "", "9.9.9-SNAPSHOT", 1));
        journal.append(new ExploreEvent.Ended(ExploreLoop.End.STOPPED, 2));
        new ResumeFile(fault, replays, "claude", Set.of("A"), tried, Set.of(), Set.of(), budget, null,
                time.toMillis(), presses).write(journal);
    }

    /** A restart is the same run: of 100 presses 99 were spent before it, so it makes one. */
    @Test
    void aRestartedRunHasOnlyThePressesLeft() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.b→B", "A.d→D"), ExploreBudget.NONE,
                Duration.ZERO, 99);
        Game game = new Game();
        game.dev = true;

        ExploreLoop.End end = new ExploreLoop(map(), game, same(map()), Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(Duration.ofHours(1)).spending(100, 0), () -> game.nowMs)
                .resuming(ResumeFile.pending(journal(), why -> {})).run();

        assertEquals(ExploreLoop.End.BUDGET, end);
        assertEquals(List.of("A.d→D"), game.taken, "one press, the fault's");
    }

    @Test
    void aRestartedRunHasOnlyTheTimeLeft() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.d→D"), ExploreBudget.NONE,
                Duration.ofMinutes(8), 0);
        Game game = new Game();
        game.dev = true;
        // A way behind a fact that says no keeps the run waiting, so its budget ends it.
        Gold gold = new Gold();
        gold.read = 0;
        ScreenGraph waiting = mapBehind(gold);

        ExploreLoop.End end = loop(waiting, game, same(waiting), Duration.ofMinutes(10))
                .resuming(ResumeFile.pending(journal(), why -> {})).run();

        assertEquals(ExploreLoop.End.BUDGET, end);
        assertTrue(game.nowMs < Duration.ofMinutes(4).toMillis(), "ran the 2 minutes left: " + game.nowMs);
    }

    /** What a run spent is in its memory, with what the runs before it spent. */
    @Test
    void aHeldFaultKeepsWhatTheRunSpent() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.b→B", "A.d→D"), ExploreBudget.NONE,
                Duration.ofMinutes(8), 5);
        Game game = new Game();
        game.dev = true;
        // The fix did not take, so the fault is held again after the press that replays it.
        game.arrival = edge -> edge.to().equals("D") ? new Took(Arrival.ELSEWHERE, "B")
                : new Took(Arrival.AT_TARGET, edge.to());
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(30).toMillis()) journal().command("stop");
        };

        resumed(game, Duration.ofHours(2)).run();

        ResumeFile file = ResumeFile.read(journal(), why -> {}).orElseThrow();
        assertEquals(6, file.presses());
        assertTrue(file.spentMs() >= Duration.ofMinutes(8).toMillis()
                && file.spentMs() < Duration.ofMinutes(20).toMillis(), "as at the hold: " + file.spentMs());
    }

    /**
     * A restart (a dev reload, a crash) hands the entry no arguments: it takes the budget the run kept, as
     * {@code KeepExploring.main} does, and keeps it again in the memory it writes.
     */
    @Test
    void aRestartedRunReadsItsArgumentsFromTheResumeFile() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.d→D"), new ExploreBudget(10, null));
        Game game = new Game();
        game.dev = true;
        Optional<ResumeFile> pending = ResumeFile.pending(journal(), why -> {});
        ExploreBudget budget = ResumeFile.budgetOf(ExploreBudget.NONE, pending);
        // A way behind a fact that says no keeps the run waiting (a built map would end it done), so its budget ends it.
        Gold gold = new Gold();
        gold.read = 0;
        ScreenGraph waiting = mapBehind(gold);

        ExploreLoop.End end = new ExploreLoop(waiting, game, same(waiting), Guards.with(List.of()), journal(),
                ExploreLoop.Settings.DEFAULT.within(budget.time()).upTo(budget.screens()), () -> game.nowMs)
                .startedWith(budget, null).resuming(pending).run();

        assertEquals(ExploreLoop.End.BUDGET, end);
        assertTrue(game.nowMs >= Duration.ofMinutes(10).toMillis() && game.nowMs < Duration.ofMinutes(12).toMillis(),
                "ran its 10 minutes: " + game.nowMs);
    }

    @Test
    void aHeldFaultKeepsTheRunsArguments() {
        Game game = new Game();
        game.dev = true;
        game.lookThrows = new IllegalStateException("no look");
        ExploreBudget budget = new ExploreBudget(30, null);

        loop(map(), game, same(map()), Duration.ofMinutes(30)).startedWith(budget, null).run();

        assertEquals(budget, ResumeFile.read(journal(), why -> {}).orElseThrow().budget());
    }

    /**
     * The journal says whether the account in play is a test one, as the process now playing was started: a restart
     * given its own arguments, which do not say so, is not on one.
     */
    @Test
    void theJournalSaysWhetherTheAccountIsATestOne() {
        Game game = new Game();
        game.dev = true;
        game.lookThrows = new IllegalStateException("no look");
        ExploreBudget onTest = new ExploreBudget(30, null, null, null, null, true);

        loop(map(), game, same(map()), Duration.ofMinutes(30)).startedWith(onTest, null).run();

        assertTrue(JournalView.of(journal()).testAccount());
        assertEquals(onTest, ResumeFile.read(journal(), why -> {}).orElseThrow().budget(), "a restart keeps it");

        resumed(new Game(), Duration.ofMinutes(1)).startedWith(new ExploreBudget(1, null), null).run();

        assertTrue(journal().events().stream().anyMatch(ExploreEvent.Restarted.class::isInstance));
        assertFalse(JournalView.of(journal()).testAccount());
    }

    /**
     * An item's button with no price holds in the bot's map as never, and only a run on a test account presses it: a
     * free kept there let the next run, on the user's own account, press it too.
     */
    @Test
    void anItemWithNoPriceIsPressedOnATestAccountOnly() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("item").never(ScreenGraph.TEST_ACCOUNT_ONLY),
                click("buy").never("shows a price"), click("way").never(ScreenGraph.TEST_ACCOUNT_ONLY)));
        screens.put("B", screen(Setup.named("B").from(ref("A", "way"))));
        ScreenGraph map = ScreenGraph.of(screens);

        Game own = new Game();
        loop(map, own, same(map), Duration.ofMinutes(12)).run();

        assertEquals(List.of(), own.pressed, "never, on the user's own account");
        assertEquals(List.of(), own.taken);

        Game test = new Game();
        ScreenGraph onTest = map.onTestAccount();
        loop(onTest, test, same(onTest), Duration.ofMinutes(12)).run();

        assertTrue(test.pressed.contains("A.item"), test.pressed.toString());
        assertFalse(test.pressed.contains("A.buy"), test.pressed.toString());
        assertTrue(test.taken.contains("A.way→B"), test.taken.toString());
        assertInstanceOf(Verdict.Never.class, onTest.screen("A").orElseThrow().inputs().get("item").verdict(),
                "the bot's own word stays");
    }

    /**
     * Benchmark last-3-lookalikes-4: the Reader gave an item window's Confirm the item's mark, and the run pressed it
     * and took the item. Whatever the Reader said, a button whose words confirm, accept or take is left alone.
     */
    @Test
    void aButtonThatConfirmsIsNotPressedOnATestAccountThoughItHasTheItemsMark() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", screen(Setup.named("A").start(), click("short_sword").never(ScreenGraph.TEST_ACCOUNT_ONLY),
                click("confirm").never(ScreenGraph.TEST_ACCOUNT_ONLY),
                click("claimAll").never(ScreenGraph.TEST_ACCOUNT_ONLY), click("claim").free()));
        ScreenGraph onTest = ScreenGraph.of(screens).onTestAccount();

        Game game = new Game();
        loop(onTest, game, same(onTest), Duration.ofMinutes(12)).run();

        assertTrue(game.pressed.contains("A.short_sword"), game.pressed.toString());
        assertTrue(game.pressed.contains("A.claim"), "the map says it is free: " + game.pressed);
        assertFalse(game.pressed.contains("A.claimAll"), game.pressed.toString());
        assertFalse(game.pressed.contains("A.confirm"), game.pressed.toString());
    }

    private ExploreLoop resumed(Game game, Duration within) {
        return loop(map(), game, same(map()), within).resuming(ResumeFile.pending(journal(), why -> {}));
    }

    private boolean resumeFileLies() {
        return Files.exists(folder.resolve(ResumeFile.FILE));
    }

    @Test
    void aRunWithAResumeFileRestoresWhatItTried() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.b→B", "A.d→D"));
        Game game = new Game();
        game.dev = true;

        resumed(game, Duration.ofMinutes(12)).run();

        assertFalse(game.taken.contains("A.b→B"), "tried before the restart: " + game.taken);
        assertEquals("A.d→D", game.taken.getFirst(), "the fault's place, pressed again");
        assertEquals(1, events(ExploreEvent.Began.class).size(), "the same run");
        assertEquals("fault-3", events(ExploreEvent.Restarted.class).getFirst().faultId());
    }

    @Test
    void aReplayThatPassesSaysFixed() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.d→D"));
        Game game = new Game();
        game.dev = true;

        resumed(game, Duration.ofMinutes(12)).run();

        ExploreEvent.Fixed fixed = events(ExploreEvent.Fixed.class).getFirst();
        assertEquals("fault-3", fixed.stopId());
        assertEquals("replayed", fixed.why());
        assertFalse(resumeFileLies());
        assertEquals(1, stops().size(), "nothing stopped again");
    }

    @Test
    void aResumeReplaysTheFaultsPlace() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.d→D"));
        Game game = new Game();
        game.dev = true;
        // The fix did not take: d still arrives elsewhere.
        game.arrival = edge -> edge.to().equals("D") ? new Took(Arrival.ELSEWHERE, "B") : new Took(Arrival.AT_TARGET, edge.to());
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(30).toMillis()) journal().command("stop");
        };

        resumed(game, Duration.ofHours(2)).run();

        ExploreEvent.Stopped again = stops().getLast();
        assertEquals(StopKind.FAULT, again.stop().kind(), "held again, never parked");
        assertEquals("A.d→D", again.stop().place());
        assertTrue(again.again());
        assertTrue(again.stop().missing().startsWith("the fix did not take: "), again.stop().missing());
        assertTrue(events(ExploreEvent.Parked.class).isEmpty());
        assertEquals("claude", events(ExploreEvent.Faulted.class).getLast().source());
        assertEquals(again.stop().id(), ResumeFile.read(journal(), why -> {}).orElseThrow().fault().id(),
                "its memory written again");
    }

    @Test
    void aReplayOutlivesAnotherStopOnTheWay() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.d→D"));
        Game game = new Game();
        game.dev = true;
        // b, pressed first, stops elsewhere: a stop of its own, parked, and the replay still waits for d.
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "A") : new Took(Arrival.AT_TARGET, edge.to());

        resumed(game, Duration.ofMinutes(14)).run();

        assertEquals("A.b→B", stops().get(1).stop().place());
        assertEquals("replayed", events(ExploreEvent.Fixed.class).stream().filter(f -> f.stopId().equals("fault-3"))
                .findFirst().orElseThrow().why());
        assertFalse(resumeFileLies());
    }

    @Test
    void aCrashPassesOnlyWhenItsInputIsPressedAgain() {
        // d threw before the restart, and was tried: the replay presses it again, and only that press passes it.
        heldAndLeft(StopKind.CRASH, "A", "A.d:IllegalStateException", Set.of("A.b→B", "A.d→D"));
        Game game = new Game();
        game.dev = true;

        resumed(game, Duration.ofMinutes(12)).run();

        assertTrue(game.taken.contains("A.d→D"), "pressed again: " + game.taken);
        assertFalse(game.taken.contains("A.b→B"), "tried before the restart: " + game.taken);
        List<ExploreEvent> events = journal().events();
        int pressedAt = -1;
        int fixedAt = -1;
        for (int i = 0; i < events.size(); i++) {
            if (pressedAt < 0 && events.get(i) instanceof ExploreEvent.Tried(String s, String by, ExploreLoop.Mode m,
                    Arrival a, long at) && by.equals("d")) pressedAt = i;
            if (events.get(i) instanceof ExploreEvent.Fixed fixed && fixed.stopId().equals("fault-3")) fixedAt = i;
        }
        assertTrue(pressedAt >= 0 && fixedAt > pressedAt, "fixed after d's press: " + events);
        assertEquals("replayed", ((ExploreEvent.Fixed) events.get(fixedAt)).why());
        assertFalse(resumeFileLies());
    }

    @Test
    void aCrashReplayWhosePressIsGoneSaysSo() {
        // The fix removed A's x: it can never be pressed again, so the replay is closed for that, not passed.
        heldAndLeft(StopKind.CRASH, "A", "A.x:IllegalStateException", Set.of());
        Game game = new Game();
        game.dev = true;

        resumed(game, Duration.ofMinutes(12)).run();

        ExploreEvent.Fixed fixed = events(ExploreEvent.Fixed.class).getFirst();
        assertEquals("fault-3", fixed.stopId());
        assertTrue(fixed.why().contains("A.x is no longer in the map"), fixed.why());
        assertFalse(resumeFileLies());
    }

    @Test
    void aCrashPlaceNamesItsEdge() {
        Game game = new Game();
        game.arrival = edge -> {
            if (edge.to().equals("D")) throw new IllegalStateException("the bot's own");
            return new Took(Arrival.AT_TARGET, edge.to());
        };
        game.onIdle = () -> {
            if (game.nowMs >= Duration.ofMinutes(5).toMillis()) journal().command("stop");
        };

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        Stop crash = stops().stream().map(ExploreEvent.Stopped::stop).filter(s -> s.kind() == StopKind.CRASH)
                .findFirst().orElseThrow();
        assertEquals("A.d:IllegalStateException", crash.place());
    }

    @Test
    void aReplayDroppedByAnotherStopIsRecorded() {
        // A page b led to was unknown; on the rebuilt SDK b arrives elsewhere first, which sets the place aside.
        heldAndLeft(StopKind.UNKNOWN_SCREEN, "A", "A.b→B", Set.of("A.b→B"));
        Game game = new Game();
        game.dev = true;
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());

        resumed(game, Duration.ofMinutes(14)).run();

        assertEquals(StopKind.WRONG_ARRIVAL, stops().get(1).stop().kind());
        List<ExploreEvent.ReplayLost> lost = events(ExploreEvent.ReplayLost.class);
        assertEquals(1, lost.size(), "said once: " + lost);
        assertEquals("fault-3", lost.getFirst().faultId());
        assertTrue(events(ExploreEvent.Fixed.class).stream().noneMatch(f -> f.stopId().equals("fault-3")));
        assertFalse(resumeFileLies(), "its memory deleted");
        assertFalse(JournalView.of(journal()).heldWhenLeft("fault-3"));
    }

    @Test
    void aReplayedFaultIsLetGoByIgnoreOnly() {
        // On no screen and a place never met again: the replay waits as long as the run.
        heldAndLeft(StopKind.WRONG_ARRIVAL, null, "Z.x→A", Set.of());
        Game game = new Game();
        game.dev = true;
        boolean[] sent = {false, false};
        game.onIdle = () -> {
            if (!sent[0]) {
                sent[0] = true;
                journal().command("resume fault-3");
            } else if (!sent[1] && !journal().commandWaiting()) {
                sent[1] = true;
                journal().command("resume fault-3 ignore");
            }
        };

        resumed(game, Duration.ofMinutes(12)).run();

        assertEquals(List.of(ExploreLoop.FAULT_RESUMES), events(ExploreEvent.Reloaded.class).getFirst().errors());
        assertEquals("ignored", events(ExploreEvent.Fixed.class).getFirst().why());
        assertFalse(resumeFileLies());
    }

    @Test
    void aResumeToAScreenGoneExploresOn() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "GONE", "GONE.x→A", Set.of());
        Game game = new Game();
        game.dev = true;

        resumed(game, Duration.ofMinutes(12)).run();

        ExploreEvent.Fixed fixed = events(ExploreEvent.Fixed.class).getFirst();
        assertEquals("fault-3", fixed.stopId());
        assertTrue(fixed.why().contains("GONE is no longer in the map"), fixed.why());
        assertFalse(resumeFileLies());
        assertFalse(game.taken.isEmpty(), "it explores on");
    }

    @Test
    void anEndedRunsResumeFileIsIgnored() {
        heldAndLeft(StopKind.WRONG_ARRIVAL, "A", "A.d→D", Set.of("A.b→B", "A.d→D"));
        // Let go after all: the file lying there is stale.
        journal().append(new ExploreEvent.Fixed("fault-3", "ignored", 3));
        Game game = new Game();
        game.dev = true;

        resumed(game, Duration.ofMinutes(12)).run();

        assertFalse(resumeFileLies());
        assertTrue(events(ExploreEvent.Restarted.class).isEmpty());
        assertEquals(2, events(ExploreEvent.Began.class).size(), "a fresh run");
        assertTrue(game.taken.contains("A.b→B"), "nothing restored: " + game.taken);
    }

    @Test
    void aResumeIgnoreDropsTheMemory() {
        Game game = new Game();
        game.dev = true;
        game.lookThrows = new IllegalStateException("no look");
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && resumeFileLies()) {
                sent[0] = true;
                game.lookThrows = null;
                journal().command("resume " + openStop() + " ignore");
            }
        };

        loop(map(), game, same(map()), Duration.ofMinutes(12)).run();

        assertTrue(sent[0]);
        assertFalse(resumeFileLies(), "no restart goes on from a fault let go");
    }

    @Test
    void aRunThatThrowsSaysItEnded() {
        Game game = new Game();
        // What the loop does not take for a stop of its own goes on up: an error of the JVM here.
        game.arrival = edge -> {
            throw new StackOverflowError("deep");
        };

        try {
            loop(map(), game, same(map()), Duration.ofMinutes(5)).run();
        } catch (StackOverflowError expected) {
            // gone up, as it should
        }

        assertTrue(journal().events().getLast() instanceof ExploreEvent.Ended(ExploreLoop.End end, long at)
                && end == ExploreLoop.End.BROKE, journal().events().toString());
    }

    @Test
    void parkedStopResumedWhileRunning() {
        Game game = new Game();
        game.arrival = edge -> edge.to().equals("B") ? new Took(Arrival.ELSEWHERE, "D") : new Took(Arrival.AT_TARGET, edge.to());
        ExploreLoop.Reload reload = () -> {
            game.arrival = edge -> new Took(Arrival.AT_TARGET, edge.to());
            return new ExploreLoop.Reload.Reloaded(2, map(), null, List.of());
        };
        boolean[] sent = {false};
        game.onIdle = () -> {
            if (!sent[0] && !journal().queue().isEmpty()) {
                sent[0] = true;
                journal().command("resume " + journal().queue().getFirst().id());
            }
        };

        loop(map(), game, reload, Duration.ofMinutes(14)).run();

        String parked = events(ExploreEvent.Parked.class).getFirst().stopId();
        List<ExploreEvent.Reloaded> reloaded = events(ExploreEvent.Reloaded.class);
        assertEquals(1, reloaded.size(), reloaded.toString());
        assertFalse(reloaded.getFirst().refused());
        assertTrue(events(ExploreEvent.Fixed.class).stream().anyMatch(f -> f.stopId().equals(parked)));
        assertTrue(journal().queue().isEmpty(), "it left the queue");
        assertEquals(2, game.taken.stream().filter("A.b→B"::equals).count(), "its place tried again");
        assertTrue(journal().events().getFirst() instanceof ExploreEvent.Began);
        // Its place tried again and the map built: nothing is left, so it ends done, not at its budget.
        assertTrue(journal().events().getLast() instanceof ExploreEvent.Ended(ExploreLoop.End end, long at)
                && end == ExploreLoop.End.DONE);
    }

    @Test
    void newerJournalReadsAsUnknown() throws IOException {
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(Journal.QUEUE), "[{\"id\":\"later-1\",\"kind\":\"LATER_KIND\",\"place\":\"A\","
                + "\"texts\":[],\"elements\":[],\"facts\":{},\"lastPresses\":[],\"added\":1}]");
        Files.writeString(folder.resolve(Journal.EVENTS), "{\"type\":\"tried\",\"screen\":\"A\",\"by\":\"b\","
                + "\"mode\":\"LATER_MODE\",\"arrival\":\"LATER_ARRIVAL\",\"at\":1}\n");

        assertEquals(StopKind.UNKNOWN, journal().queue().getFirst().kind());
        ExploreEvent.Tried tried = (ExploreEvent.Tried) journal().events().getFirst();
        assertEquals(ExploreLoop.Mode.UNKNOWN, tried.mode());
        assertEquals(null, tried.arrival());
    }

    @Test
    void journalReadsBackAfterACutLine() throws IOException {
        Journal journal = journal();
        journal.append(new ExploreEvent.NewScreen("A", null, null, 1));
        Stop stop = new Stop("guard-1", StopKind.GUARD, "A", "A", "", List.of(), List.of(), Map.of(), List.of(),
                "x", 2);
        journal.append(new ExploreEvent.Stopped(stop, false, 2));
        journal.queue(List.of(stop));
        // A JVM killed mid-write: half a line, cut inside a character.
        byte[] cut = "{\"type\":\"tried\",\"screen\":\"é".getBytes(StandardCharsets.UTF_8);
        Files.write(folder.resolve(Journal.EVENTS), Arrays.copyOf(cut, cut.length - 1), StandardOpenOption.APPEND);

        List<ExploreEvent> events = new Journal(folder).events();

        assertEquals(2, events.size(), events.toString());
        assertEquals(stop, ((ExploreEvent.Stopped) events.get(1)).stop());
        assertEquals(List.of(stop), new Journal(folder).queue());
        journal.command("resume guard-1 ignore");
        assertEquals(Optional.of(new Journal.Command.Resume("guard-1", true)), journal.takeCommand());
        assertEquals(Optional.empty(), journal.takeCommand(), "read once");
    }

    /** What a run settled reads back whole, each kind of answer, for the plugin side in another process. */
    @Test
    void settledAnswersReadBack() {
        Locator buy = new Locator(Role.BUTTON, "Buy now", null, null, null);
        ExploreEvent.Settled settled = new ExploreEvent.Settled("unknown_screen-1", List.of(
                new TreeAnswer.NewScreen("Pricing", "/pricing", List.of("/pricing"), List.of(buy), null),
                new TreeAnswer.NewRoute("CASE", "/case/{slug}", List.of("/case/a", "/case/b")),
                new TreeAnswer.NewInput("Pricing", "buyNow", buy, "a buy"),
                new TreeAnswer.NewWay("A", "b", "Pricing"),
                new TreeAnswer.InputNote("A", "toggle", "Does nothing a visitor sees"),
                new TreeAnswer.NewTarget("web:https://site.test/")), 7);
        journal().append(settled);

        assertEquals(List.of(settled), journal().events());
    }
}
