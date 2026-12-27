// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.bot.calls.Ending;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.params.RecordPartTest;
import com.botmaker.sdk.internal.params.fixture.Shapes;
import com.botmaker.runlog.api.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.with;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A walk over a fake game: a state machine of screens, each showing its marker and the pictures of its inputs, an
 * input moving it to another screen. Time is counted, not waited.
 */
class ScreenWalkTest {

    private static final long STEP_MS = 2_000;

    @AfterEach
    void forgetTheRun() {
        ScreenMaps.use(null);
        UnknownPages.use(System::currentTimeMillis, Optional::empty, Optional::empty, frame -> List.of());
    }

    /** A setup and the pictures that tell it, which {@link #screen(Told, Input...)} makes marks of. */
    private record Told(Setup setup, List<ImageTemplate> shown, List<ImageTemplate> absent) {
        Told absent(List<ImageTemplate> pictures) {
            return new Told(setup, shown, pictures);
        }

        Told alsoFrom(List<Way> ways) {
            return new Told(setup.alsoFrom(ways), shown, absent);
        }

        Told overlay() {
            return new Told(setup.overlay(), shown, absent);
        }

        Told examples(List<String> paths) {
            return new Told(setup.examples(paths), shown, absent);
        }
    }

    private static Told named(String name, String marker, String fromScreen, String fromField) {
        Setup setup = Setup.named(name);
        List<ImageTemplate> shown = marker == null ? List.of() : marks(marker);
        return new Told(fromScreen == null ? setup : setup.from(ref(fromScreen, fromField)).back(click("back")), shown,
                List.of());
    }

    // This class's own screen(...) hides MapFixtures', so the shapes it uses are forwarded.
    private static MapScreen screen(List<ImageTemplate> shown, Setup setup, Input... inputs) {
        return MapFixtures.screen(shown, setup, inputs);
    }

    private static MapScreen screen(Setup setup, Input... inputs) {
        return MapFixtures.screen(setup, inputs);
    }

    private static MapScreen screen(Told told, Input... inputs) {
        MapScreen made = screen(told.shown(), told.setup(), inputs);
        for (ImageTemplate gone : told.absent()) made = made.withMark("absent_" + gone.id(), Mark.of(gone).absent());
        return made;
    }

    private static Map<String, MapScreen> screens() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(named("Home", "home", null, null), click("campaign"), click("engineer"),
                click("mail"), click("event").occasional(), click("arena").locked(picture("padlock")), click("lobby")));
        screens.put("CAMPAIGN", screen(named("Campaign", "campaign_title", "HOME", "campaign")
                        .alsoFrom(List.of(Way.of(ref("MAIL", "mail_campaign")))),
                click("map"), click("bonus").occasional()));
        screens.put("BONUS", screen(named("Bonus", "bonus_title", "CAMPAIGN", "bonus")));
        screens.put("LOBBY", screen(named("Lobby", null, "HOME", "lobby")));
        screens.put("MAP", screen(named("Map", "map_title", "CAMPAIGN", "map")));
        screens.put("ENGINEER", screen(named("Engineer", "engineer_title", "HOME", "engineer")));
        screens.put("MAIL", screen(named("Mail", "mail_title", "HOME", "mail"), click("mail_campaign")));
        screens.put("EVENT", screen(named("Event", "event_title", "HOME", "event")));
        screens.put("ARENA", screen(named("Arena", "arena_title", "HOME", "arena")));
        screens.put("OFFER", screen(marks("offer"), Setup.named("Offer").back(click("close_x")).popup()));
        screens.put("NEWS", screen(marks("news"), Setup.named("News").popup()));
        return screens;
    }

    private static ScreenGraph map() {
        return ScreenGraph.of(screens());
    }

    /** What the game shows while an overlay the map lacks covers it. */
    private static final String OVERLAY = "OVERLAY";

    /** The game: which screen shows, a popup over it, and what each input on each screen leads to. */
    private static class Game implements Reach {
        final ScreenGraph map;
        /** What the game shows on its own from a time on: Home once loading is done. */
        final TreeMap<Long, String> timeline = new TreeMap<>();
        /** How long a look takes, ms: none unless a test says, as a capture over ADB takes about a second. */
        long lookMs;
        final Map<String, Set<String>> shows = new HashMap<>();
        final Map<String, String> leads = new HashMap<>();
        /** What an input brings into view on the screen it is done on: a list scrolled. */
        final Map<String, String> reveals = new HashMap<>();
        final List<String> done = new ArrayList<>();
        final List<String> places = new ArrayList<>();
        String screen;
        String popup;
        /** The popup under {@link #popup}, shown again once that one closes; null for none. */
        String under;
        /** How many looks a popup closed still shows for: a window fading out. */
        int lingers;
        private int fading;
        /** Whether the popup closes by a click on its close_x; false: it stays whatever is pressed. */
        boolean closes = true;
        /** An overlay the map lacks, over the screen: it shows {@link #OVERLAY}'s pictures and closes by them. */
        boolean overlay;
        /** When {@link #overlay} goes on its own: a loading picture. */
        long overlayUntil = Long.MAX_VALUE;
        long now;
        /** A picture that runs out: after {@link #left} clicks it is gone, {@link #greyed} shown in its place. */
        String runsOut;
        int left;
        String greyed;
        /** How many clicks in a row the game misses: lag. */
        int deaf;
        /**
         * Whether an Android popup has the focus over the page, which Android's Back closes ({@code "<SCREEN> back"} in
         * {@link #leads}).
         */
        boolean windowOverPage;
        /** Whether a key closes the popup shown. */
        boolean keyCloses;
        /** Whether the platform has its own Back, Android's. */
        boolean hasBack;
        /** The app in front, as Android names it. */
        String front = "";
        /** What Android's Back does while an overlay the map lacks shows; null: nothing. */
        Runnable backOverUnmapped;
        /** When the game was last sent an input. */
        long pressedAt = -600_000;
        /** Whether every look differs from the one before: a picture that moves. */
        boolean moving;
        private boolean lit;
        /** What was kept with the run, picture by picture. */
        final List<String> kept = new ArrayList<>();
        /** A picture drawn only from a time on, after its screen's marker: a menu fading in. */
        final Map<String, Long> drawnAt = new HashMap<>();

        Game(String screen) {
            this(screen, map());
        }

        Game(String screen, ScreenGraph map) {
            this.map = map;
            this.screen = screen;
            map.screens().forEach((c, s) -> {
                Set<String> on = new HashSet<>();
                s.markers().forEach(m -> on.add(m.id()));
                s.inputs().values().stream().filter(i -> Input.buttonOf(i) != null && !i.isOccasional())
                        .filter(i -> !Input.buttonOf(i).isWords())
                        .forEach(i -> on.add(Input.buttonOf(i).picture().id()));
                if (s.back() instanceof Button back && BotConstants.inputName(back) == null) {
                    on.add(back.picture().id());
                }
                shows.put(c, on);
            });
            shows.put(OVERLAY, new HashSet<>(Set.of("close_x")));
            leads.put("HOME click campaign", "CAMPAIGN");
            leads.put("HOME click engineer", "ENGINEER");
            leads.put("HOME click mail", "MAIL");
            leads.put("HOME click event", "EVENT");
            leads.put("HOME click lobby", "LOBBY");
            leads.put("CAMPAIGN click map", "MAP");
            leads.put("MAIL click mail_campaign", "CAMPAIGN");
            leads.put("MAP click back", "CAMPAIGN");
            leads.put("CAMPAIGN click back", "HOME");
            leads.put("ENGINEER click back", "HOME");
            leads.put("MAIL click back", "HOME");
        }

        private String showing() {
            while (!timeline.isEmpty() && timeline.firstKey() <= now) screen = timeline.pollFirstEntry().getValue();
            if (now >= overlayUntil) overlay = false;
            return overlay ? OVERLAY : popup != null ? popup : screen;
        }

        private void did(String what) {
            done.add(what);
            pressedAt = now;
            if (what.startsWith("click ") && deaf > 0) {
                deaf--;
                return;
            }
            String key = showing() + " " + what;
            if (overlay) {
                if (what.equals("click close_x")) overlay = false;
                if (what.equals("back") && backOverUnmapped != null) backOverUnmapped.run();
                return;
            }
            if (popup != null) {
                if (what.equals("click close_x") && closes || what.equals("back")
                        || keyCloses && what.startsWith("key ")) {
                    if (lingers > 0) fading = lingers;
                    else closed();
                } else if (leads.containsKey(key)) {
                    popup = null;
                    screen = leads.get(key);
                }
                return;
            }
            String shown = reveals.get(key);
            if (shown != null) shows.get(screen).add(shown);
            if (what.equals("click " + runsOut) && --left == 0) {
                shows.get(screen).remove(runsOut);
                if (greyed != null) shows.get(screen).add(greyed);
            }
            String next = leads.get(key);
            if (next != null && next.startsWith("popup:")) popup = next.substring("popup:".length());
            else if (next != null) screen = next;
        }

        private void closed() {
            popup = under;
            under = null;
        }

        @Override
        public Optional<BufferedImage> look() {
            now += lookMs;
            if (fading > 0 && --fading == 0) closed();
            BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            lit = moving && !lit;
            if (lit) frame.setRGB(0, 0, 0xFFFFFF);
            return Optional.of(frame);
        }

        @Override
        public boolean backClosesWindow() {
            return windowOverPage;
        }

        @Override
        public boolean systemBack() {
            did("back");
            windowOverPage = false;
            return true;
        }

        @Override
        public boolean hasSystemBack() {
            return hasBack;
        }

        @Override
        public String inFront() {
            return front;
        }

        @Override
        public boolean gameInFront() {
            return front.equals("game");
        }

        @Override
        public Instant lastPress() {
            return Instant.ofEpochMilli(pressedAt);
        }

        @Override
        public void keep(String what, BufferedImage frame) {
            kept.add(what);
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            if (!shows.getOrDefault(showing(), Set.of()).contains(picture.id())) return Optional.empty();
            if (now < drawnAt.getOrDefault(picture.id(), 0L)) return Optional.empty();
            if (!places.contains(picture.id())) places.add(picture.id());
            return Optional.of(new Rect(places.indexOf(picture.id()) * 20, 0, 10, 10));
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            did("click " + places.get(at.x() / 20));
        }

        @Override
        public void keys(Combo combo) {
            did("key " + combo.keys().getLast().name());
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
            did("type " + text);
        }

        @Override
        public void scroll(Point at, int notches) {
            did("scroll " + places.get(at.x() / 20) + " " + notches);
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            did("drag " + places.get(from.x() / 20));
        }

        @Override
        public long nowMs() {
            return now;
        }

        @Override
        public void pause(long ms) {
            now += ms;
        }
    }

    private static ScreenWalk.Result go(Game game, String target, List<String> reached) {
        return new ScreenWalk(game.map, game, STEP_MS, reached::add).go(target, null);
    }

    /** A walk past its deadline ends stuck at once, saying so; no wait of it outlasts the deadline (audit #14). */
    @Test
    void aWalkPastItsDeadlineEndsStuck() {
        Game game = new Game("HOME");
        ScreenWalk.Result result = new ScreenWalk(game.map, game, STEP_MS, null).by(1).go("MAP", "HOME");
        assertEquals(ScreenWalk.Outcome.STUCK, result.outcome());
        assertTrue(result.why().contains("walk's time"), result.why());
        assertTrue(game.now < STEP_MS, "its step's wait ended at the deadline: " + game.now);
    }

    /** Every click lost to lag: the walk gives up within the time its ways take, not a step's time per try. */
    @Test
    void aWalkWhoseClicksAreLostEndsWithinItsTime() {
        Game game = new Game("HOME");
        game.deaf = 1_000;
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
        long given = walk.walkMs("MAP", "HOME");
        ScreenWalk.Result result = walk.go("MAP", "HOME");
        assertEquals(ScreenWalk.Outcome.STUCK, result.outcome());
        assertTrue(game.now <= given + Wait.POLL_MS, "took " + game.now + " of " + given);
    }

    /** Back on Hades II's title, its logo shows before the menu fades in: the walk waits for Options to draw. */
    @Test
    void aButtonDrawnAfterItsScreensMarkerIsWaitedFor() {
        Game game = new Game("CAMPAIGN");
        game.drawnAt.put("engineer", STEP_MS / 2);
        List<String> reached = new ArrayList<>();

        ScreenWalk.Result result = go(game, "ENGINEER", reached);

        assertEquals(ScreenWalk.Outcome.ARRIVED, result.outcome(), result.why());
        assertEquals(List.of("click back", "click engineer"), game.done);
    }

    /** A way the walk avoids is never pressed: a target only it reaches is not reached. */
    @Test
    void aWalkAvoidingAWayNeverPressesIt() {
        Game game = new Game("CAMPAIGN");

        ScreenWalk.Result result = new ScreenWalk(game.map, game, STEP_MS, null)
                .avoiding(edge -> edge.label().equals("engineer")).go("ENGINEER", "CAMPAIGN");

        assertNotEquals(ScreenWalk.Outcome.ARRIVED, result.outcome(), result.why());
        assertFalse(game.done.contains("click engineer"), game.done.toString());
    }

    /** Home with a Claim the game shows, greyed as claim_off once it runs out. */
    private static ScreenGraph withClaim() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"),
                click("claim").looks(List.of(Look.of(picture("claim_off"), State.DISABLED)))));
        return ScreenGraph.of(screens);
    }

    private static Game claiming(int left) {
        Game game = new Game("HOME");
        game.shows.get("HOME").add("claim");
        game.runsOut = "claim";
        game.left = left;
        game.greyed = "claim_off";
        return game;
    }

    @Test
    void aPressClicksItsButtonAndWaitsForWhereTheMapSaysItLeads() {
        Game game = new Game("HOME");

        ScreenWalk.Press press = new ScreenWalk(game.map, game, STEP_MS, null).press("HOME", "campaign", null);

        assertEquals(Pressed.Result.DONE, press.result(), press.toString());
        assertEquals("CAMPAIGN", press.at());
        assertEquals(List.of("click campaign"), game.done);
    }

    /**
     * GoogleSignIn, run 20261202-211742: the game showed Sign-in stopped, a page of no screen of the map, and a step of
     * Enter password clicked its Try again, which looked like Enter password's Next. A press confirms its screen first.
     */
    @Test
    void aStepOnAFrameOfNoScreenPressesNothing() {
        Game game = new Game("STOPPED");
        game.shows.put("STOPPED", new HashSet<>(Set.of("campaign")));

        ScreenWalk.Press press = new ScreenWalk(game.map, game, STEP_MS, null).press("HOME", "campaign", null);

        assertEquals(Pressed.Result.NOT_NOW, press.result(), press.toString());
        assertEquals(List.of(), game.done, "nothing of Home is pressed on a page that is not Home");
        assertTrue(press.why().contains("Home"), press.why());
    }

    @Test
    void aChoreThatStaysOnItsScreenIsDone() {
        Game game = claiming(5);

        ScreenWalk.Press press = new ScreenWalk(withClaim(), game, STEP_MS, null).press("HOME", "claim", null);

        assertEquals(new ScreenWalk.Press(Pressed.Result.DONE, "HOME", 1, press.why()), press);
        assertEquals(List.of("click claim"), game.done);
    }

    /** Buy until the money runs out: pressed while it shows lit, stopped by its disabled look. */
    @Test
    void untilNonePressesUntilTheButtonLooksDisabled() {
        Game game = claiming(3);

        ScreenWalk.Press press = new ScreenWalk(withClaim(), game, STEP_MS, null)
                .press("HOME", "claim", Pick.untilNone());

        assertEquals(Pressed.Result.DONE, press.result(), press.toString());
        assertEquals(3, press.times());
        assertEquals(List.of("click claim", "click claim", "click claim"), game.done);

        ScreenWalk.Press again = new ScreenWalk(withClaim(), game, STEP_MS, null)
                .press("HOME", "claim", Pick.untilNone());
        assertEquals(new ScreenWalk.Press(Pressed.Result.DISABLED, "HOME", 0, again.why(), State.DISABLED), again);
        assertEquals(3, game.done.size(), "a disabled button is never clicked");
    }

    /** A button that never runs out: pressed no more than the most of one press, and there may be more to claim. */
    @Test
    void untilNoneIsNotDoneWhenItPressedItsMost() {
        Game game = claiming(1_000);

        ScreenWalk.Press press = new ScreenWalk(withClaim(), game, STEP_MS, null)
                .press("HOME", "claim", Pick.untilNone());

        assertEquals(new ScreenWalk.Press(Pressed.Result.NOT_NOW, "HOME", ScreenWalk.MOST_PRESSES, press.why()), press);
    }

    @Test
    void untilNoneIsNotDoneWhenItsTimeRanOut() {
        Game game = claiming(1_000);
        game.lookMs = 100;

        ScreenWalk.Press press = new ScreenWalk(withClaim(), game, STEP_MS, null).by(STEP_MS)
                .press("HOME", "claim", Pick.untilNone());

        assertEquals(Pressed.Result.NOT_NOW, press.result(), press.toString());
        assertTrue(press.times() > 0 && press.times() < ScreenWalk.MOST_PRESSES, press.toString());
    }

    @Test
    void untilNoneIsNotDoneWhenTheRunIsStopped() {
        Game game = new Game("HOME") {
            @Override
            public void press(Point at, Gesture gesture, Duration hold) {
                super.press(at, gesture, hold);
                if (done.size() == 2) Thread.currentThread().interrupt();
            }
        };
        game.shows.get("HOME").add("claim");

        ScreenWalk.Press press = new ScreenWalk(withClaim(), game, STEP_MS, null)
                .press("HOME", "claim", Pick.untilNone());

        assertTrue(Thread.interrupted(), "the stop is left for the run to see");
        assertEquals(new ScreenWalk.Press(Pressed.Result.NOT_NOW, "HOME", 2, press.why()), press);
    }

    /** The bot's own code has no look to tell it is over: run once, whatever is asked of it, and done. */
    @Test
    void untilNoneOfWhatIsNoButtonIsDoneOnce() {
        AtomicInteger runs = new AtomicInteger();
        ScreenGraph map = ScreenGraph.of(Map.of("HOME",
                screen(named("Home", "home_title", null, null), Custom.of(runs::incrementAndGet))));

        ScreenWalk.Press press = new ScreenWalk(map, new Game("HOME", map), STEP_MS, null)
                .press("HOME", "custom", Pick.untilNone());

        assertEquals(Pressed.Result.DONE, press.result(), press.toString());
        assertEquals(1, runs.get());
    }

    /** The bot's own states, as its {@code States} class names them. */
    enum Blocks implements ButtonState { LOCKED, MAXED, BUSY }

    /** A node showing a state of the bot's {@code Blocks} is never clicked, and says which; pressing until none stops on it. */
    @Test
    void aButtonShowingABotStateThatBlocksIsNotPressed() {
        List<ButtonState> blocking = List.of(Blocks.LOCKED, Blocks.MAXED, BotConstants.state(ButtonState.BLOCKS, "BUSY"));
        for (ButtonState look : blocking) {
            String shown = "claim_" + look.displayName().toLowerCase(Locale.ROOT);
            Map<String, MapScreen> screens = screens();
            screens.put("HOME", with(screens.get("HOME"),
                    click("claim").looks(List.of(Look.of(picture(shown), look)))));
            ScreenGraph map = ScreenGraph.of(screens);
            Game game = new Game("HOME");
            game.shows.get("HOME").add(shown);

            ScreenWalk.Press press = new ScreenWalk(map, game, STEP_MS, null).press("HOME", "claim", null);

            assertEquals(new ScreenWalk.Press(Pressed.Result.BLOCKED, "HOME", 0, press.why(), look), press);
            assertTrue(press.why().contains(look.id()), press.why());
            assertTrue(game.done.isEmpty(), look + " is never clicked");
        }

        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"),
                click("claim").looks(List.of(Look.of(picture("claim_busy"), Blocks.BUSY)))));
        Game game = claiming(1);
        game.greyed = "claim_busy";
        ScreenWalk.Press press = new ScreenWalk(ScreenGraph.of(screens), game, STEP_MS, null)
                .press("HOME", "claim", Pick.untilNone());
        assertEquals(new ScreenWalk.Press(Pressed.Result.DONE, "HOME", 1, press.why()), press);
        assertEquals(List.of("click claim"), game.done, "stopped by its busy look");
    }

    @Test
    void aNodeOfATreeIsPressedInViewAndWalkedToOutOfIt() {
        ImageTemplate root = picture("root").at(new Rect(0, 0, 10, 10));
        ImageTemplate fist = picture("fist").at(new Rect(0, 0, 10, 10));
        Tree tree = Tree.of(List.of(Node.of(root), Node.of(fist).beside(List.of(Beside.of(root, 40, 0)))));
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), Button.of(root), Button.of(fist), tree));

        Game shown = new Game("HOME");
        shown.shows.get("HOME").addAll(List.of("root", "fist"));
        ScreenWalk.Press pressed = new ScreenWalk(ScreenGraph.of(screens), shown, STEP_MS, null)
                .press("HOME", "fist", null);
        assertEquals(Pressed.Result.DONE, pressed.result(), pressed.why());
        assertEquals(List.of("click fist"), shown.done);

        // Out of view, 40 of the root's widths east, and the tree does not scroll: missed, saying why.
        Game hidden = new Game("HOME");
        hidden.shows.get("HOME").add("root");
        ScreenWalk.Press missed = new ScreenWalk(ScreenGraph.of(screens), hidden, STEP_MS, null)
                .press("HOME", "fist", null);
        assertEquals(Pressed.Result.ABSENT, missed.result());
        assertTrue(missed.why().contains("does not scroll"), missed.why());
        assertTrue(hidden.done.isEmpty());
    }

    /** A page saved after a button was looked for and not found is not said to be reached by it. */
    @Test
    void aPageMetIsReachedByAButtonOnlyWhenItWasPressed(@TempDir Path run) {
        UnknownPages.use(() -> 0, () -> Optional.of(run), () -> Optional.of(new UnknownPages.Look(
                new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB), false, Optional.empty())), frame -> List.of());
        new ScreenWalk(withClaim(), new Game("HOME"), STEP_MS, null).press("HOME", "claim", null);
        UnknownPages.now();
        PageUnknown unpressed = PageUnknown.readFrom(run).getLast();
        assertEquals("HOME", unpressed.from());
        assertNull(unpressed.by());

        UnknownPages.seen(true);
        Game game = claiming(5);
        game.leads.put("HOME click claim", "ENGINEER");
        new ScreenWalk(withClaim(), game, STEP_MS, null).press("HOME", "claim", null);
        UnknownPages.now();
        assertEquals("claim", PageUnknown.readFrom(run).getLast().by());
    }

    @Test
    void aButtonNotShownIsAbsentAndOneThatLeadsElsewhereLeft() {
        Game gone = new Game("HOME");
        ScreenWalk.Press absent = new ScreenWalk(withClaim(), gone, STEP_MS, null).press("HOME", "claim", null);
        assertEquals(Pressed.Result.ABSENT, absent.result(), absent.toString());
        assertTrue(gone.done.isEmpty());

        Game game = claiming(5);
        game.leads.put("HOME click claim", "ENGINEER");
        ScreenWalk.Press left = new ScreenWalk(withClaim(), game, STEP_MS, null).press("HOME", "claim", null);
        assertEquals(new ScreenWalk.Press(Pressed.Result.LEFT, "ENGINEER", 1, left.why()), left);
    }

    /** A leaving input goes to a screen mapped already that it is no way into: landing on one is what the map says. */
    @Test
    void aLeavingInputThatLandsOnAMappedScreenIsDone() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("claim").leaving()));
        Game game = claiming(5);
        game.leads.put("HOME click claim", "ENGINEER");

        ScreenWalk.Press press = new ScreenWalk(ScreenGraph.of(screens), game, STEP_MS, null).press("HOME", "claim", null);

        assertEquals(new ScreenWalk.Press(Pressed.Result.DONE, "ENGINEER", 1, press.why()), press);
    }

    /** A Claim that opens a popup the map leads to: seen before the run's popup closing would shut it. */
    @Test
    void aLeadThatIsAPopupIsSeenBeforeItIsClosed() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(withClaim().screens());
        screens.put("OFFER", screen(marks("offer"), Setup.named("Offer").back(click("close_x")).popup()
                .from(ref("HOME", "claim"))));
        Game game = claiming(5);
        game.leads.put("HOME click claim", "popup:OFFER");

        ScreenWalk.Press press = new ScreenWalk(ScreenGraph.of(screens), game, STEP_MS, null).press("HOME", "claim", null);

        assertEquals(new ScreenWalk.Press(Pressed.Result.DONE, "OFFER", 1, press.why()), press);
        assertEquals("OFFER", game.popup, "left open for the body");
    }

    /** A click lost to lag, the game still on its screen though the map says it leads away: pressed once more. */
    @Test
    void aPressTheGameMissedIsPressedOnceMore() {
        Game game = new Game("HOME");
        game.deaf = 1;

        ScreenWalk.Press press = new ScreenWalk(game.map, game, STEP_MS, null).press("HOME", "campaign", null);

        assertEquals(Pressed.Result.DONE, press.result(), press.toString());
        assertEquals("CAMPAIGN", press.at());
        assertEquals(List.of("click campaign", "click campaign"), game.done);
    }

    /** The bot's own code, though the game stays where the map says it leads away from, is run once: pressed or walked. */
    @Test
    void theBotsOwnCodeIsNeverRunTwice() {
        AtomicInteger runs = new AtomicInteger();
        Map<String, MapScreen> screens = new HashMap<>();
        screens.put("HOME", screen(named("Home", "home_title", null, null), Custom.of(runs::incrementAndGet)));
        screens.put("PUZZLE", screen(named("Puzzle", "puzzle_title", "HOME", "custom")));
        ScreenGraph map = ScreenGraph.of(screens);

        Game pressed = new Game("HOME", map);
        ScreenWalk.Press press = new ScreenWalk(map, pressed, STEP_MS, null).press("HOME", "custom", null);
        assertEquals(Pressed.Result.LEFT, press.result(), press.toString());
        assertEquals(1, runs.get(), "a press is not done again");

        runs.set(0);
        ScreenWalk.Result walked = go(new Game("HOME", map), "PUZZLE", new ArrayList<>());
        assertNotEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(1, runs.get(), "nor a step of a walk");

        // Studio runs none of the bot: no way for a walk there, and the method is not run.
        runs.set(0);
        Game studio = new Game("HOME", map) {
            @Override
            public boolean runsBotCode() {
                return false;
            }
        };
        assertNotEquals(ScreenWalk.Outcome.ARRIVED, go(studio, "PUZZLE", new ArrayList<>()).outcome());
        assertEquals(0, runs.get());
    }

    /** Still on its screen after the second press, though the map says it leads away: not what the map says. */
    @Test
    void aPressThatStaysTwiceLeftTheMap() {
        Game game = new Game("HOME");
        game.deaf = 2;

        ScreenWalk.Press press = new ScreenWalk(game.map, game, STEP_MS, null).press("HOME", "campaign", null);

        assertEquals(Pressed.Result.LEFT, press.result(), press.toString());
        assertEquals("HOME", press.at());
        assertEquals(List.of("click campaign", "click campaign"), game.done, "pressed twice, never a third time");
    }

    /** A screen's way back leads to the screen it is opened from: landing there is what the map says. */
    @Test
    void aWayBackPressedLandsWhereTheScreenIsOpenedFrom() {
        Map<String, MapScreen> screens = screens();
        screens.put("ENGINEER", screen(screens.get("ENGINEER").setup().back(ref("ENGINEER", "close")),
                click("close")));
        Game game = new Game("ENGINEER");
        game.shows.get("ENGINEER").add("close");
        game.leads.put("ENGINEER click close", "HOME");

        ScreenWalk.Press press = new ScreenWalk(ScreenGraph.of(screens), game, STEP_MS, null)
                .press("ENGINEER", "close", null);

        assertEquals(Pressed.Result.DONE, press.result(), press.toString());
        assertEquals("HOME", press.at());
    }

    /** A way through a copy is the copy pressed by its place along its order, whatever the pick's mode. */
    @Test
    void aWaysCopyIsTheOnePressedByPlaceAndOrder() {
        assertTrue(ScreenWalk.sameCopy(null, Pick.untilNone()));
        assertTrue(ScreenWalk.sameCopy(Pick.first(), Pick.nth(1, Order.NORTH)));
        assertFalse(ScreenWalk.sameCopy(Pick.first(), Pick.first(Order.SOUTH)));
        assertFalse(ScreenWalk.sameCopy(Pick.nth(2, Order.NORTH), Pick.first()));
        assertFalse(ScreenWalk.sameCopy(null, Pick.each(Order.NORTH)));
    }

    @Test
    void aLockedInputIsNotPressed() {
        Game game = new Game("HOME");
        game.shows.get("HOME").add("arena");

        ScreenWalk.Press press = new ScreenWalk(game.map, game, STEP_MS, null).press("HOME", "arena", null);

        assertEquals(Pressed.Result.NOT_NOW, press.result());
        assertTrue(game.done.isEmpty());
    }

    @Test
    void aWalkDoesEachInputOnTheWayAndWaitsForEachScreen() {
        Game game = new Game("HOME");
        List<String> reached = new ArrayList<>();

        ScreenWalk.Result walked = go(game, "MAP", reached);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome());
        assertEquals(List.of("click campaign", "click map"), game.done);
        assertEquals(List.of("CAMPAIGN", "MAP"), walked.walked());
        assertEquals(List.of("HOME", "CAMPAIGN", "MAP"), reached, "the screen it starts on is told, then each reached");
    }

    /** A way in that is a list member out of view: the list is scrolled over a member that shows, then it is clicked. */
    @Test
    void aWayInThatIsAListMemberOutOfViewIsScrolledToFirst() {
        Game game = new Game("HOME");
        game.shows.get("HOME").remove("engineer");
        game.reveals.put("HOME scroll campaign -1", "engineer");
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), Strip.of(Scroll.wheel(-1), marks("campaign", "engineer"))));

        ScreenWalk.Result walked = new ScreenWalk(ScreenGraph.of(screens), game, STEP_MS, s -> {}).go("ENGINEER", null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.toString());
        assertEquals(List.of("scroll campaign -1", "click engineer"), game.done);

        // A member with another look is taken too: out of view, it is open, and the click scrolls first.
        Game badged = new Game("HOME");
        badged.shows.get("HOME").remove("engineer");
        badged.reveals.put("HOME scroll campaign -1", "engineer");
        screens.put("HOME", with(screens.get("HOME"),
                click("engineer").looks(List.of(Look.of(picture("engineer_badge"), BotConstants.state(ButtonState.PRESSES, "BADGE"))))));
        ScreenWalk.Result badgedWalk = new ScreenWalk(ScreenGraph.of(screens), badged, STEP_MS, s -> {})
                .go("ENGINEER", null);
        assertEquals(ScreenWalk.Outcome.ARRIVED, badgedWalk.outcome(), badgedWalk.toString());
        assertEquals(List.of("scroll campaign -1", "click engineer"), badged.done);
    }

    /** A list member that comes and goes, out of view, is searched for only when no other way is open. */
    @Test
    void anotherWayIsTakenBeforeSearchingAListForWhatComesAndGoes() {
        Game game = new Game("HOME");
        game.shows.get("HOME").remove("campaign");
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("campaign").occasional(),
                Strip.of(Scroll.wheel(-1), marks("engineer", "campaign"))));

        ScreenWalk.Result walked = new ScreenWalk(ScreenGraph.of(screens), game, STEP_MS, s -> {}).go("CAMPAIGN", null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.toString());
        assertEquals(List.of("click mail", "click mail_campaign"), game.done, "Mail's way, the column never scrolled");
    }

    /**
     * An input marked never is walked round when a way goes round it, and through when none does (2026-12-09: never
     * holds back only a run exploring alone, so a plan's walk may take it, but not by preference).
     */
    @Test
    void aWalkGoesRoundAnInputMarkedNeverWhenAWayDoes() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("campaign").never("leaves the guest account")));
        Game round = new Game("HOME");
        ScreenWalk.Result walked = new ScreenWalk(ScreenGraph.of(screens), round, STEP_MS, s -> {}).go("CAMPAIGN", null);
        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.toString());
        assertEquals(List.of("click mail", "click mail_campaign"), round.done, "round by Mail");

        Game through = new Game("HOME");
        ScreenWalk.Result direct = new ScreenWalk(ScreenGraph.of(screens), through, STEP_MS, s -> {}).go("MAP", null);
        assertEquals(ScreenWalk.Outcome.ARRIVED, direct.outcome(), direct.toString());
        assertTrue(through.done.contains("click map"), through.done.toString());
    }

    /** A screen opened through an alsoFrom hides the screen it was opened from too, not only its tree parent. */
    @Test
    void aScreenOverTheOneAnotherWayOpenedItFromIsTheScreenShown() {
        Game game = new Game("CAMPAIGN");
        game.shows.get("CAMPAIGN").add("mail_title");

        assertEquals(Optional.of("CAMPAIGN"), new ScreenWalk(game.map, game, STEP_MS, null).where("MAIL"),
                "Mail's marker under Campaign, Mail looked for first: still Campaign");
    }

    /**
     * A screen opened from another than its tree parent closes back to that one: the way back arrives once the
     * screen left is gone, and the walk goes on from where the game is, without waiting out the step (2026-10-15).
     */
    @Test
    void aWayBackThatLandsOnAnotherScreenGoesOnFromThere() {
        Game game = new Game("CAMPAIGN");
        game.leads.put("CAMPAIGN click back", "MAIL");
        List<String> reached = new ArrayList<>();

        ScreenWalk.Result walked = go(game, "ENGINEER", reached);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click back", "click back", "click engineer"), game.done);
        assertEquals(List.of("CAMPAIGN", "MAIL", "HOME", "ENGINEER"), reached);
        assertTrue(game.now < STEP_MS, "no step waited out its time: " + game.now);
    }

    @Test
    void aWayBackIsItsButton() {
        Game game = new Game("MAP");

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome());
        assertEquals(List.of("click back", "click back", "click engineer"), game.done);
    }

    /** Campaign with no way back of its own: its parent is reached only by the game's usual close button. */
    private static ScreenGraph campaignWithNoBack() {
        Map<String, MapScreen> screens = screens();
        screens.put("CAMPAIGN", screen(marks("campaign_title"), Setup.named("Campaign")
                        .from(ref("HOME", "campaign")).alsoFrom(List.of(Way.of(ref("MAIL", "mail_campaign")))),
                click("map"), click("bonus").occasional()));
        return ScreenGraph.of(screens);
    }

    /** The game's usual close button, given, is clicked for a way back with no input (2026-10-14). */
    @Test
    void aWayBackWithNoInputClicksTheUsualCloseButton() {
        Game game = new Game("MAP", campaignWithNoBack());
        game.shows.get("CAMPAIGN").add("close_x");
        game.leads.put("CAMPAIGN click close_x", "HOME");

        ScreenWalk.Result walked = new ScreenWalk(game.map.withClose(click("close_x")), game, STEP_MS, null)
                .go("ENGINEER", null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click back", "click close_x", "click engineer"), game.done);
    }

    /** Escape asked to quit the game or closed the wrong screen: a walk presses no key (2026-11-03). */
    @Test
    void aWayBackWithNoInputAndNoCloseButtonIsMissingAndNothingIsPressed() {
        Game game = new Game("CAMPAIGN", campaignWithNoBack());

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.MISSING, walked.outcome(), walked.why());
        assertTrue(walked.why().contains("the game has no Back key: map the button that does it"), walked.why());
        assertEquals(List.of(), game.done);
    }

    /**
     * A popup that has the focus over the page is closed by Android's own Back, the way back with no input: a run left
     * on a search page under its open menu walked nowhere (2026-11-25).
     */
    @Test
    void aWayBackWithNoInputUnderAPopupPressesAndroidsBack() {
        Game game = new Game("CAMPAIGN", campaignWithNoBack());
        game.windowOverPage = true;
        game.leads.put("CAMPAIGN back", "HOME");

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("back", "click engineer"), game.done);
    }

    /** Where the platform has no Back (a desktop game), a page's way back with none is pressed by nothing. */
    @Test
    void aWayBackWithNoInputWithoutABackKeyPressesNothing() {
        Game game = new Game("CAMPAIGN", campaignWithNoBack());
        game.leads.put("CAMPAIGN back", "HOME");

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.MISSING, walked.outcome(), walked.why());
        assertEquals(List.of(), game.done);
    }

    /** On a page with no other way back, Android's Back is pressed, last (2026-11-28, the user's call). */
    @Test
    void aWayBackWithNoInputOnAPagePressesAndroidsBackWhenNothingElseLeads() {
        Game game = new Game("CAMPAIGN", campaignWithNoBack());
        game.hasBack = true;
        game.leads.put("CAMPAIGN back", "HOME");

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("back", "click engineer"), game.done);
    }

    /** A way without a key wins over Android's Back, which is the walk's last choice. */
    @Test
    void theCloseButtonIsPreferredToAndroidsBack() {
        Game game = new Game("MAP", campaignWithNoBack());
        game.hasBack = true;
        game.leads.put("CAMPAIGN back", "HOME");
        game.shows.get("CAMPAIGN").add("close_x");
        game.leads.put("CAMPAIGN click close_x", "HOME");

        ScreenWalk.Result walked = new ScreenWalk(game.map.withClose(click("close_x")), game, STEP_MS, null)
                .go("ENGINEER", null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click back", "click close_x", "click engineer"), game.done);
    }

    /** A key way is taken when no way without a key leads there: Escape out of a menu (2026-11-28). */
    @Test
    void aWayThatIsAKeyIsTakenWhenNoOtherLeads() {
        Game game = new Game("MAP", mapBackByEscape());
        game.leads.put("MAP key ESCAPE", "CAMPAIGN");

        ScreenWalk.Result walked = go(game, "HOME", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("key ESCAPE", "click back"), game.done);
    }

    /** A key that lands off the map ends the walk MISSING, saying what is in front: the map's gap, not a stuck game. */
    @Test
    void aKeyThatLandsOffTheMapIsMissingWithWhatIsInFront() {
        Game game = new Game("MAP", mapBackByEscape());
        game.leads.put("MAP key ESCAPE", "LAUNCHER");
        game.front = "com.android.launcher3";

        ScreenWalk.Result walked = go(game, "HOME", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.MISSING, walked.outcome(), walked.why());
        assertTrue(walked.why().contains("key Esc on Map left the bot's map: com.android.launcher3 is in front"),
                walked.why());
    }

    /** Back is Esc on Android: a screen whose Esc opens another (a quit prompt) has no way back by Back. */
    @Test
    void anEscapeMappedToAnotherScreenIsNoWayBack() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("TITLE", screen(Setup.named("Title"), MapFixtures.key(Key.ESCAPE)));
        screens.put("QUIT", screen(Setup.named("Quit confirm").from(ref("TITLE", "key_escape"))));
        screens.put("OTHER", screen(Setup.named("Other")));
        ScreenGraph map = ScreenGraph.of(screens);

        assertTrue(ScreenWalk.escapeOpens(map, "TITLE"));
        assertFalse(ScreenWalk.escapeOpens(map, "QUIT"));
        assertFalse(ScreenWalk.escapeOpens(map, "OTHER"));
    }

    private static ScreenGraph mapBackByEscape() {
        Map<String, MapScreen> screens = screens();
        screens.put("MAP", screen(marks("map_title"), Setup.named("Map").from(ref("CAMPAIGN", "map"))
                .back(MapFixtures.key(Key.ESCAPE))));
        return ScreenGraph.of(screens);
    }

    /**
     * A step after which the game draws nothing of the map for a while (Sword x Staff's Consent, black for 20 s on a
     * slow renderer, 2026-12-07) is waited for, up to the time the screen it left loads in, before anything is pressed.
     */
    @Test
    void aStepFollowedByABlankGameWaitsForTheScreenToDraw() {
        Game game = new Game("HOME");
        game.leads.put("HOME click campaign", "BLANK");
        game.timeline.put(20_000L, "CAMPAIGN");

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click campaign"), game.done, "nothing pressed while the game drew");
    }

    @Test
    void aStepThatLandsElsewhereIsReadAgainAndPlannedFromThere() {
        Game game = new Game("HOME");
        game.leads.put("HOME click campaign", "MAIL");

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome());
        assertEquals(List.of("click campaign", "click mail_campaign"), game.done);
        assertTrue(game.now >= STEP_MS, "the first step waited its time for Campaign");
    }

    /** A screen measured to take 3 s is given 6 s a step, not a step's fixed time; a quick one at least 2 s. */
    @Test
    void aMeasuredStepWaitsTwiceItsTime() {
        Map<String, MapScreen> screens = screens();
        screens.put("CAMPAIGN", screens.get("CAMPAIGN").setup(s -> s.takes(Duration.ofSeconds(3))));
        screens.put("MAIL", screens.get("MAIL").setup(s -> s.takes(Duration.ofMillis(200))));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.leads.put("HOME click campaign", "MAIL");

        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
        ScreenWalk.Result walked = walk.go("CAMPAIGN", null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertTrue(game.now >= 6_000 && game.now < 6_000 + STEP_MS, "Campaign waited for twice 3 s: " + game.now);
        ScreenGraph.Edge intoMail = game.map.pathTo("HOME", "MAIL", edge -> true).orElseThrow().getFirst();
        assertEquals(ScreenWalk.LEAST_STEP_MS, walk.waitMs(intoMail), "0.4 s is below the least a step is given");
    }

    @Test
    void aPopupIsClosedBeforeTheWalk() {
        Game game = new Game("HOME");
        game.popup = "OFFER";

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome());
        assertEquals(List.of("click close_x", "click campaign"), game.done);
    }

    /** A popup whose only way out is a key is closed by it: the key is the last thing tried (2026-11-28). */
    @Test
    void aPopupWhoseOnlyWayOutIsAKeyIsClosedByIt() {
        Map<String, MapScreen> screens = screens();
        screens.put("NEWS", screen(marks("news"), Setup.named("News").back(MapFixtures.key(Key.ESCAPE))
                .popup()));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.popup = "NEWS";
        game.keyCloses = true;

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("key ESCAPE", "click campaign"), game.done);
    }

    @Test
    void aPopupWithNoWayOutIsClosedByTheUsualCloseButton() {
        Game game = new Game("HOME");
        game.popup = "NEWS";
        game.shows.get("NEWS").add("close_x");

        ScreenWalk.Result walked = new ScreenWalk(game.map.withClose(click("close_x")), game, STEP_MS, null)
                .go("CAMPAIGN", null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click close_x", "click campaign"), game.done);
    }

    @Test
    void aPopupWithNoWayOutAndNoCloseButtonIsStuckAndNothingIsPressed() {
        Game game = new Game("HOME");
        game.popup = "NEWS";

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome());
        assertTrue(walked.why().contains("map its close button"), walked.why());
        assertEquals(List.of(), game.done);
    }

    @Test
    void aPopupThatStaysAfterItsWayOutIsStuck() {
        Game game = new Game("HOME");
        game.popup = "OFFER";
        game.closes = false;

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome());
        assertTrue(walked.why().startsWith("Offer stayed after"), walked.why());
        assertFalse(game.done.stream().anyMatch(d -> d.startsWith("key ")), "no key pressed: " + game.done);
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
        assertThrows(ScreenWalk.Stayed.class, () -> walk.closeOverlays(game.look(), Set.of()),
                "the guard's own call throws");
    }

    /** A popup that stays two screens on: the walk ended where it was then, with the screens it reached. */
    @Test
    void aWalkAPopupEndsSaysWhereItGotTo() {
        Game game = new Game("HOME");
        game.leads.put("CAMPAIGN click map", "popup:OFFER");
        game.closes = false;

        ScreenWalk.Result walked = go(game, "MAP", new ArrayList<>());

        assertEquals(new ScreenWalk.Result(ScreenWalk.Outcome.STUCK, "CAMPAIGN", List.of("CAMPAIGN"), walked.why()),
                walked);
        assertTrue(walked.why().startsWith("Offer stayed after"), walked.why());
    }

    /** An explore run's gate: refuses the inputs it names, and keeps what it was asked and the popups left. */
    private static class Refusing implements PressGate {
        private final Set<String> refused;
        final List<String> asked = new ArrayList<>();
        final List<String> left = new ArrayList<>();

        Refusing(String... labels) {
            this.refused = Set.of(labels);
        }

        @Override
        public boolean opens(Asked press) {
            String label = press.input() == null ? "Back" : press.input().label();
            asked.add(press.screen() + " " + label);
            return !refused.contains(label);
        }

        @Override
        public void left(String popup) {
            left.add(popup);
        }
    }

    private static ScreenWalk.Result go(Game game, ScreenGraph map, PressGate gate, String target) {
        return new ScreenWalk(map, game, STEP_MS, null).through(gate).go(target, null);
    }

    @Test
    void aPopupWhoseWayOutIsRefusedIsLeftAndNothingIsPressed() {
        Game game = new Game("HOME");
        game.popup = "OFFER";
        Refusing gate = new Refusing(click("close_x").label());

        ScreenWalk.Result walked = go(game, game.map, gate, "CAMPAIGN");

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome());
        assertEquals(List.of(), game.done);
        assertEquals(List.of("OFFER"), gate.left);
        assertTrue(walked.why().contains("left to you"), walked.why());
    }

    /** The usual close button is the same picture as the refused way out: pressing it would be the same press. */
    @Test
    void aRefusedWayOutIsNotPressedAsTheUsualCloseButton() {
        Game game = new Game("HOME");
        game.popup = "OFFER";
        Refusing gate = new Refusing() {
            @Override
            public boolean opens(Asked press) {
                return press.edge() == null;
            }
        };

        go(game, game.map.withClose(click("close_x")), gate, "CAMPAIGN");

        assertEquals(List.of(), game.done);
        assertEquals(List.of("OFFER"), gate.left);
    }

    @Test
    void aPopupWhoseWayOutIsRefusedClosesByTheUsualCloseButton() {
        Map<String, MapScreen> screens = screens();
        screens.put("OFFER", screen(marks("offer"), Setup.named("Offer").back(click("claim")).popup()));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.popup = "OFFER";
        game.shows.get("OFFER").add("close_x");
        Refusing gate = new Refusing(click("claim").label());

        ScreenWalk.Result walked = go(game, game.map.withClose(click("close_x")), gate, "CAMPAIGN");

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click close_x", "click campaign"), game.done);
        assertEquals(List.of(), gate.left);
    }

    @Test
    void aPopupWhoseWayOutIsRefusedClosesByAndroidsBack() {
        Game game = new Game("HOME");
        game.popup = "OFFER";
        game.windowOverPage = true;

        ScreenWalk.Result walked = go(game, game.map, new Refusing(click("close_x").label()), "CAMPAIGN");

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("back", "click campaign"), game.done);
    }

    /** A popup under Android's Back, gone at the third look after it, or never. */
    private static final class Closing extends Game {
        private final boolean goes;
        private int looksSinceBack = -1;

        Closing(boolean goes) {
            super("HOME");
            this.goes = goes;
            popup = "NEWS";
            windowOverPage = true;
        }

        @Override
        public boolean systemBack() {
            done.add("back");
            looksSinceBack = 0;
            windowOverPage = !goes;    // one that closes gives up the focus at once, still drawn
            return true;
        }

        @Override
        public Optional<BufferedImage> look() {
            if (looksSinceBack >= 0 && ++looksSinceBack == 3 && goes) popup = null;
            return super.look();
        }
    }

    @Test
    void aPopupThatAndroidsBackClosesIsWaitedFor() {
        Game game = new Closing(true);

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("back", "click campaign"), game.done);
    }

    @Test
    void aPopupThatStaysAfterAndroidsBackIsStuck() {
        Game game = new Closing(false);

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome(), walked.why());
        assertEquals("News stayed after Back.", walked.why());
        assertEquals(List.of("back", "back"), game.done, "pressed twice, never more");
    }

    /** A popup with a keyboard open: Android's first Back closes only the keyboard, the second the popup. */
    @Test
    void aPopupWithAKeyboardOpenTakesASecondBack() {
        Game game = new Game("HOME") {
            private boolean keyboard = true;

            @Override
            public boolean systemBack() {
                if (!keyboard) return super.systemBack();
                done.add("back");
                keyboard = false;
                return true;
            }
        };
        game.popup = "NEWS";
        game.windowOverPage = true;

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("back", "back", "click campaign"), game.done);
        assertTrue(game.now >= STEP_MS, "the second only after the whole wait: " + game.now);
    }

    /** A popup gone on the look after the whole wait takes no second Back, which would leave the screen. */
    @Test
    void aPopupGoneAsTheWaitEndsTakesNoSecondBack() {
        Game game = new Game("HOME") {
            private long backAt = -1;

            @Override
            public boolean systemBack() {
                done.add("back");
                backAt = now;
                return true;
            }

            @Override
            public Optional<BufferedImage> look() {
                // Polls stop at STEP_MS after Back; the look after them is the one that no longer shows it.
                if (backAt >= 0 && now - backAt >= STEP_MS && seenAtTheEnd++ > 0) popup = null;
                return super.look();
            }

            private int seenAtTheEnd;
        };
        game.popup = "NEWS";
        game.windowOverPage = true;

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("back", "click campaign"), game.done);
    }

    /** A second Back that is refused leaves the popup to the user, as a first one refused does. */
    @Test
    void aSecondBackRefusedLeavesThePopup() {
        Game game = new Closing(false);
        Refusing gate = new Refusing() {
            @Override
            public boolean opens(Asked press) {
                return super.opens(press) && asked.size() < 2;
            }
        };

        ScreenWalk.Result walked = go(game, game.map, gate, "CAMPAIGN");

        assertTrue(walked.why().contains("left to you"), walked.why());
        assertEquals(List.of("back"), game.done);
        assertEquals(List.of("NEWS"), gate.left);
    }

    /** One still drawn whose window gave up the focus takes no second Back either: it would go to the page. */
    @Test
    void aPopupThatNoLongerHasTheFocusTakesNoSecondBack() {
        Game game = new Game("HOME") {
            @Override
            public boolean systemBack() {
                done.add("back");
                windowOverPage = false;
                return true;
            }
        };
        game.popup = "NEWS";
        game.windowOverPage = true;

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals("News stayed after Back.", walked.why());
        assertEquals(List.of("back"), game.done);
    }

    @Test
    void aPopupsKeyIsAskedToo() {
        Map<String, MapScreen> screens = screens();
        Input escape = MapFixtures.key(Key.ESCAPE);
        screens.put("NEWS", screen(marks("news"), Setup.named("News").back(escape).popup()));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.popup = "NEWS";
        game.keyCloses = true;
        Refusing gate = new Refusing(escape.label());

        go(game, game.map, gate, "CAMPAIGN");

        assertEquals(List.of(), game.done);
        assertEquals(List.of("NEWS"), gate.left);
    }

    @Test
    void aRefusedStepIsWalkedRound() {
        Game game = new Game("HOME");

        ScreenWalk.Result walked = go(game, game.map, new Refusing(click("campaign").label()), "CAMPAIGN");

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click mail", "click mail_campaign"), game.done);
    }

    @Test
    void aScreenOnlyARefusedStepReachesIsNotReached() {
        Game game = new Game("HOME");

        ScreenWalk.Result walked = go(game, game.map, new Refusing(click("engineer").label()), "ENGINEER");

        assertFalse(walked.arrived());
        assertEquals(List.of(), game.done);
    }

    /** A way back with no button of its own presses the usual close button: that is what the gate is asked of. */
    @Test
    void aWayBackIsAskedAsTheUsualCloseButton() {
        Map<String, MapScreen> screens = screens();
        screens.put("LOBBY", screen(marks("lobby_title"), Setup.named("Lobby").from(ref("HOME", "lobby"))));
        Game game = new Game("LOBBY", ScreenGraph.of(screens).withClose(click("close_x")));
        game.shows.get("LOBBY").add("close_x");
        game.leads.put("LOBBY click close_x", "HOME");
        Refusing gate = new Refusing(click("close_x").label());

        assertFalse(go(game, game.map, gate, "HOME").arrived());

        assertEquals(List.of(), game.done);
        assertTrue(gate.asked.contains("LOBBY " + click("close_x").label()), gate.asked.toString());
    }

    /** Words not on the frame are pressed by nothing: asked with no place, any price on the screen would refuse them. */
    @Test
    void wordsNotOnTheScreenAreNotAskedOf() {
        Button shop = Button.of(Caption.of(Words.of("Shop"), Area.ofFrame(0, 0, 1, 1))).free();
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", MapFixtures.with(screens.get("HOME"), shop));
        screens.put("SHOP", screen(named("Shop", "shop_title", "HOME", "text_shop")));
        Game game = new Game("HOME", ScreenGraph.of(screens)) {
            @Override
            public List<TextResult> read(BufferedImage image) {
                return List.of();
            }
        };
        Refusing gate = new Refusing();

        assertFalse(go(game, game.map, gate, "SHOP").arrived());

        assertEquals(List.of(), gate.asked);
    }

    /** A gate that keeps each press it was asked of, and what the game had been done by then. */
    private static final class Watching extends Refusing {
        private final Game game;
        final List<Asked> presses = new ArrayList<>();
        final List<List<String>> before = new ArrayList<>();

        Watching(Game game, String... labels) {
            super(labels);
            this.game = game;
        }

        @Override
        public boolean opens(Asked press) {
            presses.add(press);
            before.add(List.copyOf(game.done));
            return super.opens(press);
        }
    }

    /** Home, its engineer in a list that shows it only once scrolled, and each frame looked at. */
    private static final class Listed extends Game {
        final List<BufferedImage> looks = new ArrayList<>();

        Listed() {
            super("HOME", ScreenGraph.of(listed()));
            shows.get("HOME").remove("engineer");
            reveals.put("HOME scroll campaign -1", "engineer");
        }

        private static Map<String, MapScreen> listed() {
            Map<String, MapScreen> screens = screens();
            screens.put("HOME", with(screens.get("HOME"), Strip.of(Scroll.wheel(-1), marks("campaign", "engineer"))));
            return screens;
        }

        @Override
        public Optional<BufferedImage> look() {
            Optional<BufferedImage> look = super.look();
            looks.add(look.orElseThrow());
            return look;
        }
    }

    /** The one press {@code gate} was asked of: where the member shows, on the frame looked at once scrolled. */
    private static void askedOnceScrolledTo(Watching gate, Listed game, int looksBefore) {
        assertEquals(1, gate.presses.size(), gate.asked.toString());
        PressGate.Asked asked = gate.presses.getFirst();
        assertEquals("HOME", asked.screen());
        assertEquals(new Rect(game.places.indexOf("engineer") * 20, 0, 10, 10), asked.place());
        assertEquals(List.of("scroll campaign -1"), gate.before.getFirst(), "asked once the list scrolled");
        assertTrue(game.looks.indexOf(asked.frame()) > looksBefore, "judged on a frame taken after the scroll");
    }

    /** A list member out of view has nothing beside it to judge: it is asked of once scrolled to, where it shows. */
    @Test
    void aListMemberOutOfViewIsAskedOfOnceScrolledTo() {
        Listed game = new Listed();
        Watching gate = new Watching(game);

        assertTrue(go(game, game.map, gate, "ENGINEER").arrived());

        assertEquals(List.of("scroll campaign -1", "click engineer"), game.done);
        askedOnceScrolledTo(gate, game, 0);
    }

    @Test
    void aListMemberRefusedOnceScrolledToIsNotPressed() {
        Listed game = new Listed();
        Watching gate = new Watching(game, click("engineer").label());

        assertFalse(go(game, game.map, gate, "ENGINEER").arrived());

        assertFalse(game.done.contains("click engineer"), game.done.toString());
        assertEquals(new Rect(game.places.indexOf("engineer") * 20, 0, 10, 10), gate.presses.getFirst().place());
    }

    /** The press a run was told to make was judged before the list showed it: it is asked of again there. */
    @Test
    void aPressToldOfAListMemberOutOfViewIsAskedOfOnceScrolledTo() {
        Listed game = new Listed();
        Watching gate = new Watching(game, click("engineer").label());

        ScreenWalk.Press refused = new ScreenWalk(game.map, game, STEP_MS, null).through(gate)
                .press("HOME", "engineer", null);

        assertEquals(Pressed.Result.NOT_NOW, refused.result(), refused.why());
        assertEquals(List.of("scroll campaign -1"), game.done);
        askedOnceScrolledTo(gate, game, 0);

        Listed open = new Listed();
        ScreenWalk.Press pressed = new ScreenWalk(open.map, open, STEP_MS, null).through(new Watching(open))
                .press("HOME", "engineer", null);
        assertEquals(Pressed.Result.DONE, pressed.result(), pressed.why());
        assertEquals(List.of("scroll campaign -1", "click engineer"), open.done);
    }

    /** Its click lost to lag, it is pressed once more: what shows beside it by then is judged too. */
    @Test
    void aPressToldOfScrolledToIsAskedOfAtEachPress() {
        Listed game = new Listed();
        game.deaf = 1;
        Watching gate = new Watching(game);

        ScreenWalk.Press pressed = new ScreenWalk(game.map, game, STEP_MS, null).through(gate)
                .press("HOME", "engineer", null);

        assertEquals(Pressed.Result.DONE, pressed.result(), pressed.why());
        assertEquals(List.of("scroll campaign -1", "click engineer", "click engineer"), game.done);
        assertEquals(2, gate.presses.size(), gate.asked.toString());
    }

    /** In view the press a run was told to make was judged already: it is not asked of again. */
    @Test
    void aPressToldOfWhatShowsIsNotAskedOf() {
        Game game = new Game("HOME");
        Watching gate = new Watching(game, click("engineer").label());

        ScreenWalk.Press pressed = new ScreenWalk(game.map, game, STEP_MS, null).through(gate)
                .press("HOME", "engineer", null);

        assertEquals(Pressed.Result.DONE, pressed.result(), pressed.why());
        assertEquals(List.of(), gate.asked);
    }

    /** A normal walk takes no look more for a list member than it did: only a gated one judges it. */
    @Test
    void anOpenWalkLooksNoMoreForAListMember() {
        Listed open = new Listed();
        Listed gated = new Listed();

        assertTrue(go(open, open.map, PressGate.OPEN, "ENGINEER").arrived());
        assertTrue(go(gated, gated.map, new Refusing(), "ENGINEER").arrived());

        assertEquals(gated.done, open.done);
        assertEquals(gated.looks.size() - 1, open.looks.size());
    }

    @Test
    void anOverlayWhoseCloseButtonIsRefusedIsLeft() {
        Game game = new Game("HOME");
        game.overlay = true;
        Refusing gate = new Refusing(click("close_x").label());

        ScreenWalk.Result walked = new ScreenWalk(game.map, game, STEP_MS, null).through(gate).uncovering()
                .go("CAMPAIGN", null);

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome());
        assertEquals(List.of(), game.done);
    }

    /** A popup left is no crash of the look that met it, nor waited on: the game shows no screen, and why is said. */
    @Test
    void whereTheGameIsUnderAPopupLeftIsNoScreen() {
        Game game = new Game("HOME");
        game.popup = "OFFER";
        LiveMoves moves = new LiveMoves(game.map, game, () -> {}, new Refusing(click("close_x").label()));

        assertEquals(Optional.empty(), moves.where());

        assertTrue(moves.lost().contains("left to you"), moves.lost());
        assertEquals(List.of(), game.done);
        assertTrue(game.now < STEP_MS, "not waited on: " + game.now);
    }

    @Test
    void anOverlayTheMapLacksIsClearedByAMapsCloseButtonAndSaid() {
        Game game = new Game("HOME");
        game.overlay = true;

        ScreenWalk.Result walked = new ScreenWalk(game.map, game, STEP_MS, null).uncovering().go("CAMPAIGN", null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click close_x", "click campaign"), game.done, "Offer's way out, the map's close button");
        assertTrue(walked.why().contains("An unmapped window covered the game; close_x closed it: map it."),
                walked.why());
    }

    /** The assistant's walks touch nothing the map lacks: the screen being explored may be one. */
    @Test
    void aWalkNotUncoveringEndsStuckOnAnOverlayAndPressesNothing() {
        Game game = new Game("HOME");
        game.overlay = true;

        ScreenWalk.Result walked = go(game, "CAMPAIGN", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome());
        assertEquals(List.of(), game.done);
    }

    @Test
    void anOverlayWithNoCloseButtonOfTheMapIsLeftAndNothingIsPressed() {
        Game game = new Game("HOME");
        game.overlay = true;
        game.shows.get(OVERLAY).clear();
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);

        Cover left = walk.uncover(game.look().orElseThrow(), "HOME", game.lastPress());

        assertEquals(new Cover.Left("An unmapped window covers Home. No close button of the map closes it. "
                + "Map this window in Screens."), left);
        assertEquals(List.of(), game.done, "no key, no guess");
    }

    /** An Android game on Home, a window the map lacks over it that no close button of the map closes. */
    private static Game covered() {
        Map<String, MapScreen> screens = screens();
        screens.put("QUIT", screen(marks("quit"), Setup.named("Quit confirm").back(click("cancel")).overlay()));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.overlay = true;
        game.shows.get(OVERLAY).clear();
        game.hasBack = true;
        game.front = "game";
        game.leads.put("QUIT click cancel", "HOME");
        ScreenMaps.use(game.map);
        return game;
    }

    private static ScreenWalk uncovering(Game game) {
        return new ScreenWalk(game.map, game, STEP_MS, null).uncovering();
    }

    private static Cover uncover(Game game) {
        return uncovering(game).uncover(game.look().orElseThrow(), "HOME", game.lastPress());
    }

    private static String left(Cover cover) {
        return assertInstanceOf(Cover.Left.class, cover).why();
    }

    @Test
    void backClosesAWindowTheMapLacksAndTheWalkGoesOn() {
        Game game = covered();
        game.backOverUnmapped = () -> game.overlay = false;

        ScreenWalk.Result walked = uncovering(game).go("CAMPAIGN", "HOME");

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("back", "click campaign"), game.done);
        assertTrue(walked.why().contains("An unmapped window covered Home; Back closed it: map it."), walked.why());
    }

    /** The map's own close picture is tried first, once, and Back only when the window stays. */
    @Test
    void backComesAfterTheMapsCloseButton() {
        Game game = covered();
        game.shows.get(OVERLAY).add("close_x");
        game.deaf = 1;
        game.backOverUnmapped = () -> game.overlay = false;

        assertEquals(new Cover.Uncovered("HOME", "Back"), uncover(game));
        assertEquals(List.of("click close_x", "back"), game.done);
        assertTrue(game.now >= 60_000, "Home's load passed since the click: " + game.now);
    }

    /** A mapped question Back brings up is answered by its own way out, and by nothing else. */
    @Test
    void theQuitQuestionBackBringsUpIsCancelled() {
        Game game = covered();
        game.backOverUnmapped = () -> {
            game.overlay = false;
            game.popup = "QUIT";
        };

        assertEquals(new Cover.Uncovered("HOME", "Back, then cancel,"), uncover(game));
        assertEquals(List.of("back", "click cancel"), game.done);
    }

    @Test
    void theWindowStillThereAfterTheQuitQuestionEndsTheRun() {
        Game game = covered();
        game.backOverUnmapped = () -> {
            game.overlay = false;
            game.popup = "QUIT";
        };
        game.leads.put("QUIT click cancel", OVERLAY);

        String why = left(uncover(game));

        assertTrue(why.contains("Home") && why.contains("Back, then cancel, was pressed"), why);
        assertEquals(List.of("back", "click cancel"), game.done);
    }

    /** Its Cancel not on the screen, the usual close button and a second Back are not pressed in its place. */
    @Test
    void aQuitQuestionWithoutItsWayOutIsLeftAlone() {
        Game game = covered();
        game.shows.get("QUIT").remove("cancel");
        game.shows.get("QUIT").add("close_x");
        game.backOverUnmapped = () -> {
            game.overlay = false;
            game.popup = "QUIT";
        };

        String why = left(uncover(game));

        assertTrue(why.contains("Quit confirm"), why);
        assertEquals(List.of("back"), game.done);
    }

    /** The same window, or a question the map lacks: nothing more is pressed, and the run ends with what to do. */
    @Test
    void aWindowThatStaysAfterBackEndsTheRun() {
        Game game = covered();

        Ending.Failed end = assertThrows(Ending.Failed.class, () -> uncovering(game).go("CAMPAIGN", "HOME"));

        assertEquals("An unmapped window covers Home. Back was pressed and it stayed. Map this window in Screens.",
                end.why());
        assertEquals(List.of("back"), game.done);
        assertEquals(List.of("an unmapped window over Home"), game.kept);
    }

    @Test
    void backThatLeavesTheGameEndsTheRun() {
        Game game = covered();
        game.backOverUnmapped = () -> game.front = "com.android.launcher3";

        String why = left(uncover(game));

        assertTrue(why.contains("Back left the game: com.android.launcher3 is in front."), why);
        assertEquals(List.of("back"), game.done);
    }

    /** A desktop game or a website has no Back of Android's: no key, the run ends. */
    @Test
    void withNoBackOfAndroidsNoKeyIsPressed() {
        Game game = covered();
        game.hasBack = false;

        assertTrue(left(uncover(game)).contains("No close button of the map closes it."));
        assertEquals(List.of(), game.done);
    }

    @Test
    void backWaitsForTheLastScreensLoadSinceTheLastPress() {
        Game game = covered();
        game.now = 1_000_000;
        game.pressedAt = game.now;
        long[] at = new long[1];
        game.backOverUnmapped = () -> {
            at[0] = game.now;
            game.overlay = false;
        };

        assertEquals(new Cover.Uncovered("HOME", "Back"), uncover(game));
        assertTrue(at[0] >= 1_060_000, "pressed at " + at[0]);
    }

    /** Black for 20 s after a press, then the screen: the game was loading, nothing is pressed. */
    @Test
    void aLoadingPictureIsWaitedOutWithNoBack() {
        Game game = covered();
        game.now = 0;
        game.pressedAt = 0;
        game.overlayUntil = 20_000;

        assertEquals(new Cover.Clear(), uncover(game));
        assertEquals(List.of(), game.done);
        assertTrue(game.now >= 20_000 && game.now < 21_000, "until its screen shows: " + game.now);
    }

    /** A walk whose own time ends before the load does presses nothing: its recovery comes back to it. */
    @Test
    void aWalkOutOfTimeBeforeTheLoadPressesNoBack() {
        Game game = covered();
        game.pressedAt = 0;

        assertEquals(new Cover.Clear(), uncovering(game).by(5_000)
                .uncover(game.look().orElseThrow(), "HOME", game.lastPress()));
        assertEquals(List.of(), game.done);
    }

    @Test
    void aScreenFollowedByAnotherOnItsOwnGetsNoBack() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("LOADING", screen(marks("loading"), Setup.named("Loading").start()));
        screens.put("HOME", screen(marks("home"), Setup.named("Home")
                .fromWay(Way.onItsOwn(BotConstants.screen("LOADING")))));
        Game game = new Game(OVERLAY, ScreenGraph.of(screens));
        game.shows.get(OVERLAY).clear();
        game.hasBack = true;
        game.front = "game";

        assertEquals(new Cover.Clear(), uncovering(game).uncover(game.look().orElseThrow(), "LOADING",
                game.lastPress()));
        assertEquals(List.of(), game.done);
    }

    @Test
    void aMovingPictureGetsNoBack() {
        Game game = covered();
        game.moving = true;

        assertEquals(new Cover.Clear(), uncover(game));
        assertEquals(List.of(), game.done);
    }

    /** Another app in front, or none that reads, is the recovery's to bring back. */
    @Test
    void anotherAppInFrontGetsNoBack() {
        for (String front : List.of("com.android.launcher3", "")) {
            Game game = covered();
            game.front = front;

            assertEquals(new Cover.Clear(), uncover(game));
            assertEquals(List.of(), game.done);
        }
    }

    @Test
    void aBackTheGateRefusesIsNotPressed() {
        Game game = covered();
        ScreenWalk walk = uncovering(game).through(asked -> asked.input() != null);

        assertEquals(new Cover.Clear(), walk.uncover(game.look().orElseThrow(), "HOME", game.lastPress()));
        assertEquals(List.of(), game.done);
    }

    /** One Back until a screen of the map is seen, a recovery between the two aside; then one again. */
    @Test
    void backIsPressedOnceUntilAScreenOfTheMapIsSeen() {
        Game game = covered();
        left(uncover(game));
        ScreenMaps.lost();

        assertTrue(left(uncover(game)).contains("Back was pressed once already"));
        assertEquals(List.of("back"), game.done);

        ScreenMaps.seen("OFFER");
        left(uncover(game));
        assertEquals(List.of("back"), game.done, "a popup that opens by itself is no screen the run is on");

        ScreenMaps.seen("HOME");
        left(uncover(game));
        assertEquals(List.of("back", "back"), game.done);
    }

    /** What a key brought up may ask to quit: neither that walk nor the next presses Back on it. */
    @Test
    void whatAKeyBroughtUpGetsNoBack() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(mapBackByEscape().screens());
        screens.put("MAP", screens.get("MAP").setup(s -> s.loads(Duration.ofMillis(100))));
        Game game = new Game("MAP", ScreenGraph.of(screens));
        game.leads.put("MAP key ESCAPE", OVERLAY);
        game.shows.get(OVERLAY).clear();
        game.hasBack = true;
        game.front = "game";
        ScreenMaps.use(game.map);

        assertEquals(ScreenWalk.Outcome.MISSING, uncovering(game).go("HOME", "MAP").outcome());
        assertEquals(List.of("key ESCAPE"), game.done);

        assertTrue(left(uncovering(game).uncover(game.look().orElseThrow(), "MAP", game.lastPress()))
                .contains("Back was pressed once already"));
        assertEquals(List.of("key ESCAPE"), game.done);
    }

    /** Never on a screen of the map in this run: nothing says a window covers it. */
    @Test
    void withNoScreenSeenYetNothingEndsTheRun() {
        Game game = covered();

        assertEquals(new Cover.Clear(), uncovering(game).uncover(game.look().orElseThrow(), null, game.lastPress()));
        assertEquals(List.of(), game.done);
    }

    /** A mapping walk goes on by its own recovery: the end of a plain run is only a move that failed there. */
    @Test
    void aMappingWalkIsToldOfTheWindowAndGoesOn() {
        Game game = covered();
        ScreenMaps.seen("HOME");
        LiveMoves moves = new LiveMoves(game.map, game, () -> { });

        assertFalse(moves.goTo("CAMPAIGN"));

        assertTrue(moves.lost().contains("An unmapped window covers Home."), moves.lost());
        assertEquals(List.of("back"), game.done);
    }

    /** A panel over its parent leaves the parent's marker in view: the panel is where the game is (2026-10-15). */
    @Test
    void aScreenOverTheOneItWasOpenedFromIsTheScreenShown() {
        Game game = new Game("ENGINEER");
        game.shows.get("ENGINEER").add("home");
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);

        assertEquals(Optional.of("ENGINEER"), walk.where("HOME"));

        ScreenWalk.Result walked = walk.go("MAIL", "HOME");
        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome());
        assertEquals(List.of("click back", "click mail"), game.done, "the panel closed before Home's input");
    }

    /** Where the game was, its neighbours are looked for first: a far screen's marker only when none of them shows. */
    @Test
    void theScreensNearWhereTheGameWasAreLookedForFirst() {
        Game game = new Game("MAP");
        List<String> looked = new ArrayList<>();
        Reach counting = new Reach() {
            @Override public Optional<BufferedImage> look() { return game.look(); }
            @Override public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
                looked.add(picture.id());
                return game.find(picture, frame);
            }
            @Override public void press(Point at, Gesture gesture, Duration hold) { game.press(at, gesture, hold); }
            @Override public void keys(Combo combo) { game.keys(combo); }
            @Override public void type(String text, boolean clears, boolean submits) {
                game.type(text, clears, submits);
            }
            @Override public void scroll(Point at, int notches) { game.scroll(at, notches); }
            @Override public void drag(Point from, Point to, Duration time) { game.drag(from, to, time); }
            @Override public long nowMs() { return game.nowMs(); }
            @Override public void pause(long ms) { game.pause(ms); }
        };
        ScreenWalk walk = new ScreenWalk(game.map, counting, STEP_MS, null);
        BufferedImage frame = game.look().orElseThrow();

        assertEquals(Optional.of("MAP"), walk.whereOn(frame, "CAMPAIGN"));
        assertFalse(looked.contains("engineer_title"), "Engineer is two steps from Campaign: " + looked);

        looked.clear();
        game.screen = "ENGINEER";
        assertEquals(Optional.of("ENGINEER"), walk.whereOn(frame, "MAP"), "none near shows: every screen next");
        assertTrue(looked.contains("engineer_title"), looked.toString());
    }

    /** A way back that left the panel open has not arrived, though the parent's marker shows under it. */
    @Test
    void aWayBackArrivesOnlyOnceTheScreenLeftIsGone() {
        Game game = new Game("ENGINEER");
        game.shows.get("ENGINEER").add("home");
        game.leads.remove("ENGINEER click back");

        ScreenWalk.Result walked = go(game, "MAIL", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome(), walked.why());
        assertFalse(game.done.contains("click mail"), "Home's input never clicked under the panel");
    }

    @Test
    void aPopupShowingIsSaidApartFromTheScreen() {
        Game game = new Game("HOME");
        BufferedImage frame = game.look().orElseThrow();
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
        assertEquals(Optional.empty(), walk.popupOn(frame));

        game.popup = "OFFER";

        assertEquals(Optional.of("OFFER"), walk.popupOn(frame));
        assertEquals(Optional.empty(), walk.whereOn(frame, null), "a popup is no place on the map");
    }

    /** A popup opened over another, both their markers shown: the one on top is said (Sword x Staff, 2026-12-07). */
    @Test
    void aPopupOpenedOverAnotherIsTheOneShown() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(screens());
        screens.put("OFFER", screen(marks("offer"), Setup.named("Offer").back(click("close_x")).popup(), click("next")));
        screens.put("REPLY", screen(marks("reply"), Setup.named("Reply").from(ref("OFFER", "next"))
                .back(click("reply")).popup()));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.popup = "OFFER";
        game.shows.get("OFFER").add("reply");
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);

        assertEquals(Optional.of("REPLY"), walk.popupOn(game.look().orElseThrow()));
    }

    @Test
    void aWayThroughWhatComesAndGoesIsTakenOnlyWhileItShows() {
        Game game = new Game("HOME");

        ScreenWalk.Result notNow = go(game, "EVENT", new ArrayList<>());
        assertEquals(ScreenWalk.Outcome.NOT_NOW, notNow.outcome());
        assertEquals(List.of(), game.done);

        game.shows.get("HOME").add("event");
        assertEquals(ScreenWalk.Outcome.ARRIVED, go(game, "EVENT", new ArrayList<>()).outcome());
    }

    @Test
    void aWayOrAnInputWhoseMethodSaysNoIsNotTakenAndANameIsUnknown() {
        Game game = new Game("HOME");
        boolean[] open = {false};
        Map<String, MapScreen> screens = screens();
        screens.put("ENGINEER", screens.get("ENGINEER").setup(s -> s.fromWhen(() -> open[0])));
        // An input's condition is on the screen's field, which the way names (2026-10-15).
        screens.put("HOME", with(screens.get("HOME"), click("mail").when(() -> open[0])));
        ScreenGraph conditioned = ScreenGraph.of(screens);

        ScreenWalk walk = new ScreenWalk(conditioned, game, STEP_MS, reached -> {});
        assertEquals(ScreenWalk.Outcome.NOT_NOW, walk.go("ENGINEER", null).outcome());
        assertEquals(ScreenWalk.Outcome.NOT_NOW, walk.go("MAIL", null).outcome());
        assertEquals(List.of(), game.done);

        open[0] = true;
        assertEquals(ScreenWalk.Outcome.ARRIVED, walk.go("ENGINEER", null).outcome());
        assertTrue(Conditions.holds(() -> { throw new UnsupportedOperationException("a name"); }),
                "a condition that cannot answer never closes a way");
    }

    @Test
    void aLockedWayIsNeverTaken() {
        Game game = new Game("HOME");
        game.shows.get("HOME").add("arena");

        ScreenWalk.Result walked = go(game, "ARENA", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.LOCKED, walked.outcome());
        assertEquals(List.of(), game.done);
    }

    /**
     * A screen whose only way in is a field whose text the body gives is never walked to: the walk ends NOT_NOW,
     * naming the field, and types nothing. The body's text gets there, and the field pressed without one is not.
     */
    @Test
    void aScreenOnlyBehindAFieldEndsNotNow() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("search").typed().submitting()));
        screens.put("RESULTS", screen(named("Results", "results_title", "HOME", "search")));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.leads.put("HOME type Dragons", "RESULTS");

        ScreenWalk.Result walked = go(game, "RESULTS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.NOT_NOW, walked.outcome(), walked.why());
        assertTrue(walked.why().contains("opens only by typing in Home's search"), walked.why());
        assertEquals(List.of(), game.done);

        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
        assertEquals(Pressed.Result.NOT_NOW, walk.press("HOME", "search", null).result(), "no text, no press");
        assertEquals(Pressed.Result.NOT_NOW, walk.press("HOME", "campaign", null, Words.of("x")).result(),
                "a button that is no field types nothing");
        assertEquals(List.of(), game.done);
        ScreenWalk.Press typed = walk.press("HOME", "search", null, Words.of("Dragons"));
        assertEquals(Pressed.Result.DONE, typed.result(), typed.toString());
        assertEquals("RESULTS", typed.at());
        assertEquals(List.of("click search", "type Dragons"), game.done);
    }

    /**
     * A field typing a parameter types the value this run was dealt, walked through like a field of its own text; with
     * none it is not pressed, NOT_NOW, and Discovery leaves its way untried (2026-11-17).
     */
    @Test
    void parameterFieldWithoutValueStaysUntried() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"),
                click("email").typesParameter(RecordPartTest.Login::email).submitting()));
        screens.put("NEXT", screen(named("Next", "next_title", "HOME", "email")));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.leads.put("HOME type farm@example.com", "NEXT");
        ParamsMemory.groups(List.of(RecordPartTest.SignInParams.class));
        try {
            ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
            ScreenWalk.Press none = walk.press("HOME", "email", null);
            assertEquals(Pressed.Result.NOT_NOW, none.result(), none.toString());
            assertTrue(none.why().contains(ParamTyping.NO_VALUE), none.why());
            ScreenGraph.Edge typing = game.map.edges().stream().filter(e -> PartKey.own("email").equals(e.input()))
                    .findFirst().orElseThrow();
            assertFalse(new LiveMoves(game.map, game, () -> {}).open(typing), "untried, never failed");
            assertEquals(List.of(), game.done);

            RecordPartTest.SignInParams.dealt = new RecordPartTest.Login("farm@example.com", Secret.of("p"), Secret.of(""));
            assertTrue(new LiveMoves(game.map, game, () -> {}).open(typing));
            ScreenWalk.Press typed = walk.press("HOME", "email", null);
            assertEquals(Pressed.Result.DONE, typed.result(), typed.toString());
            assertEquals("NEXT", typed.at());
            assertEquals(List.of("click email", "type farm@example.com"), game.done);
        } finally {
            RecordPartTest.SignInParams.dealt = null;
            ParamsMemory.groups(List.of());
        }
    }

    /**
     * A tool's walk through a field typing a parameter ends there, saying only a run types it: the tool reads the
     * parameter's name off the bot's Java and hands the walk to a run. Nothing is pressed, no picture is "not found".
     */
    @Test
    void aToolsWalkThroughAParameterFieldIsARunsToWalk() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"),
                click("email").typesParameter((Object login) -> "").submitting()));
        screens.put("NEXT", screen(named("Next", "next_title", "HOME", "email")));
        Game game = new Game("HOME", ScreenGraph.of(screens)) {
            @Override
            public Optional<String> onlyARunTypes(String screen, PartKey input) {
                return screen.equals("HOME") && PartKey.own("email").equals(input)
                        ? Optional.of("Login::email") : Optional.empty();
            }
        };
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);

        ScreenWalk.Result walked = walk.go("NEXT", null);
        assertEquals(ScreenWalk.Outcome.RUN_TYPES, walked.outcome(), walked.toString());
        assertEquals("HOME", walked.at());
        assertTrue(walked.why().contains("email types Login::email, which only a run of the bot is dealt"),
                walked.why());
        assertTrue(WalkWords.said(game.map, walked).startsWith(WalkWords.NOT_THERE + " (run types): "));
        assertEquals(List.of(), game.done);

        ScreenGraph.Edge typing = game.map.edges().stream().filter(e -> PartKey.own("email").equals(e.input())).findFirst()
                .orElseThrow();
        assertEquals(ScreenWalk.Outcome.RUN_TYPES, walk.take(typing).outcome());
        ScreenWalk.Press pressed = walk.press("HOME", "email", null);
        assertTrue(pressed.why().contains("Login::email is dealt only to a run of the bot"), pressed.why());
    }

    /** A field with a text of its own is walked through like a button, typing its text on the way. */
    @Test
    void aFieldWithItsOwnTextIsWalkedThrough() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("search").types(Words.of("Dragons")).submitting()));
        screens.put("RESULTS", screen(named("Results", "results_title", "HOME", "search")));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.leads.put("HOME type Dragons", "RESULTS");

        ScreenWalk.Result walked = go(game, "RESULTS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click search", "type Dragons"), game.done);

        // Left where it was, a field that keeps what it holds is not typed again as a lost click is pressed again.
        Game stays = new Game("HOME", ScreenGraph.of(screens));
        ScreenWalk.Press press = new ScreenWalk(stays.map, stays, STEP_MS, null).press("HOME", "search", null);
        assertEquals(Pressed.Result.LEFT, press.result(), press.toString());
        assertEquals(List.of("click search", "type Dragons"), stays.done);
    }

    /** The map with a field on Home that keeps what it holds, and the screen it leads to. */
    private static Map<String, MapScreen> searching() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("search").types(Words.of("Dragons")).submitting()));
        screens.put("RESULTS", screen(named("Results", "results_title", "HOME", "search")));
        return screens;
    }

    /** A screen that shows after its step's time is waited for once more, its field not typed again. */
    @Test
    void aSlowStepAfterATypedFieldTypesOnce() {
        Game game = new Game("HOME", ScreenGraph.of(searching()));
        game.timeline.put(STEP_MS + STEP_MS / 2, "RESULTS");

        ScreenWalk.Result walked = go(game, "RESULTS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click search", "type Dragons"), game.done);
    }

    /** One that never shows ends the walk, the field typed once though a second way goes through it too. */
    @Test
    void aStepThatNeverShowsAfterATypedFieldTypesOnce() {
        Map<String, MapScreen> screens = searching();
        screens.put("NOTHING", screen(named("Nothing", "nothing_title", "HOME", "search"), click("retry")));
        screens.put("RESULTS", screen(named("Results", "results_title", "HOME", "search")
                .alsoFrom(List.of(Way.of(ref("NOTHING", "retry"))))));
        Game game = new Game("HOME", ScreenGraph.of(screens));

        ScreenWalk.Result walked = go(game, "RESULTS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome(), walked.why());
        assertTrue(walked.why().contains("landed elsewhere"), walked.why());
        assertEquals(List.of("click search", "type Dragons"), game.done);
    }

    /** Another screen that shows in the second wait ends it, and the walk goes on from there. */
    @Test
    void aSlowStepAfterATypedFieldThatLandsElsewhereGoesOnFromThere() {
        Map<String, MapScreen> screens = searching();
        screens.put("RESULTS", screen(named("Results", "results_title", "HOME", "search")
                .alsoFrom(List.of(Way.of(ref("MAIL", "mail_campaign"))))));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.timeline.put(STEP_MS + STEP_MS / 2, "MAIL");
        game.leads.put("MAIL click mail_campaign", "RESULTS");

        ScreenWalk.Result walked = go(game, "RESULTS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click search", "type Dragons", "click mail_campaign"), game.done);
        assertTrue(game.now < 2 * STEP_MS, "the second wait ended with the screen shown: " + game.now);
    }

    /** A step that was only slow landed where the map says: a picture missing later is what ends the walk. */
    @Test
    void aSlowStepThatArrivedIsNotSaidToLandElsewhere() {
        Map<String, MapScreen> screens = searching();
        screens.put("RESULTS", with(screens.get("RESULTS"), click("first")));
        screens.put("DRAGON", screen(named("Dragon", "dragon_title", "RESULTS", "first")));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.shows.get("RESULTS").remove("first");
        game.timeline.put(STEP_MS + STEP_MS / 2, "RESULTS");

        ScreenWalk.Result walked = go(game, "DRAGON", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.MISSING, walked.outcome(), walked.why());
        assertFalse(walked.why().contains("landed elsewhere"), walked.why());
    }

    /** On a screen with no marker, the one drawn under it is no sign that the game left. */
    @Test
    void aSlowStepFromAScreenWithNoMarkerIsWaitedForToo() {
        Map<String, MapScreen> screens = screens();
        screens.put("LOBBY", with(screens.get("LOBBY"), click("search").types(Words.of("Dragons")).submitting()));
        screens.put("RESULTS", screen(named("Results", "results_title", "LOBBY", "search")));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.shows.get("LOBBY").add("home");
        game.leads.put("LOBBY type Dragons", "SLOW");
        game.shows.put("SLOW", Set.of("home"));
        game.timeline.put(2 * STEP_MS, "RESULTS");

        ScreenWalk.Result walked = go(game, "RESULTS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click lobby", "click search", "type Dragons"), game.done);
    }

    @Test
    void aSlowStepAfterADragDragsOnce() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("card").dragsOnto(picture("slot"))));
        screens.put("DECK", screen(named("Deck", "deck_title", "HOME", "card")));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.shows.get("HOME").addAll(List.of("card", "slot"));
        game.timeline.put(STEP_MS + STEP_MS / 2, "DECK");

        ScreenWalk.Result walked = go(game, "DECK", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("drag card"), game.done);
    }

    @Test
    void whatMayBeDoneTwice() {
        assertTrue(ScreenWalk.mayRepeat(null), "the way back by default");
        assertTrue(ScreenWalk.mayRepeat(click("campaign")));
        assertTrue(ScreenWalk.mayRepeat(click("search").types(Words.of("Dragons")).clearing()));
        assertTrue(ScreenWalk.mayRepeat(click("email").typesParameter(RecordPartTest.Login::email).clearing()));

        assertFalse(ScreenWalk.mayRepeat(Custom.of(() -> {})));
        assertFalse(ScreenWalk.mayRepeat(click("card").dragsOnto(picture("slot"))));
        assertFalse(ScreenWalk.mayRepeat(click("search").types(Words.of("Dragons"))));
        assertFalse(ScreenWalk.mayRepeat(click("email").typesParameter(RecordPartTest.Login::email)));
        assertFalse(ScreenWalk.mayRepeat(click("password").typesSecret(RecordPartTest.Login::password).clearing()),
                "a secret is typed once in a run");
    }

    /** A drag is pressed only once its drop shows too: absent, saying so, while the slot it goes onto is not there. */
    @Test
    void aDragWaitsForItsDrop() {
        Map<String, MapScreen> screens = screens();
        screens.put("HOME", with(screens.get("HOME"), click("card").dragsOnto(picture("slot"))));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.shows.get("HOME").add("card");

        ScreenWalk.Press press = new ScreenWalk(game.map, game, STEP_MS, null).press("HOME", "card", null);
        assertEquals(Pressed.Result.ABSENT, press.result(), press.toString());
        assertTrue(press.why().contains("drags onto slot"), press.why());
        assertEquals(List.of(), game.done);

        game.shows.get("HOME").add("slot");
        press = new ScreenWalk(game.map, game, STEP_MS, null).press("HOME", "card", null);
        assertEquals(Pressed.Result.DONE, press.result(), press.toString());
        assertEquals(List.of("drag card"), game.done);

        // Left where it was though the map says it leads away, a drag is not done again as a lost click is.
        screens.put("DECK", screen(named("Deck", "deck_title", "HOME", "card")));
        Game stays = new Game("HOME", ScreenGraph.of(screens));
        stays.shows.get("HOME").addAll(List.of("card", "slot"));
        press = new ScreenWalk(stays.map, stays, STEP_MS, null).press("HOME", "card", null);
        assertEquals(Pressed.Result.LEFT, press.result(), press.toString());
        assertEquals(List.of("drag card"), stays.done);
    }

    @Test
    void aWayTheGameNoLongerShowsIsMissing() {
        Game game = new Game("HOME");
        game.shows.get("HOME").remove("engineer");

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.MISSING, walked.outcome());
        assertTrue(walked.why().contains("engineer not found"), walked.why());
    }

    @Test
    void aWayThatComesAndGoesFurtherOnIsLookedForWhenTheWalkGetsThere() {
        Game game = new Game("HOME");

        ScreenWalk.Result walked = go(game, "BONUS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.NOT_NOW, walked.outcome());
        assertEquals(List.of("click campaign"), game.done, "Campaign was reached to look for the bonus");
    }

    @Test
    void aScreenWithNoMarkerIsTakenAsReached() {
        Game game = new Game("HOME");

        ScreenWalk.Result walked = go(game, "LOBBY", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome());
        assertEquals(List.of("click lobby"), game.done);
    }

    /** A panel with no marker over the screen it was opened from is where the game is, not that screen again. */
    @Test
    void aScreenWithNoMarkerOverItsParentIsReachedNotClickedAgain() {
        Game game = new Game("HOME");
        game.shows.get("LOBBY").add("home");

        ScreenWalk.Result walked = go(game, "LOBBY", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click lobby"), game.done);
    }

    @Test
    void aPopupNoButtonOpensIsNoDestination() {
        Game game = new Game("HOME");

        assertEquals(ScreenWalk.Outcome.NOT_NOW, go(game, "OFFER", new ArrayList<>()).outcome());
        assertEquals(List.of(), game.done);
    }

    /** Home, whose item opens Item info and whose cart opens Cart; Item info, an overlay, shows over Cart too. */
    private static Game shop(String screen, String popup, String... underIt) {
        Map<String, MapScreen> screens = new LinkedHashMap<>(screens());
        screens.put("HOME", screen(named("Home", "home", null, null), click("item"), click("cart"), click("engineer")));
        screens.put("CART", screen(named("Cart", "cart_title", "HOME", "cart")));
        screens.put("ITEM_INFO", screen(marks("item_info"), Setup.named("Item info").from(ref("HOME", "item"))
                .back(click("close_x")).overlay(), click("smith")));
        screens.put("SMITH", screen(named("Smith", "smith_title", "ITEM_INFO", "smith")));
        Game game = new Game(screen, ScreenGraph.of(screens));
        game.popup = popup;
        game.shows.get("ITEM_INFO").addAll(List.of(underIt));
        game.leads.put("HOME click item", "popup:ITEM_INFO");
        game.leads.put("HOME click cart", "CART");
        game.leads.put("CART click back", "HOME");
        game.leads.put("ITEM_INFO click smith", "SMITH");
        return game;
    }

    private static ScreenWalk.Result go(Game game, String target, String near) {
        return new ScreenWalk(game.map, game, STEP_MS, null).go(target, near);
    }

    @Test
    void aWalkToAnOverlayAButtonOpensArrivesAndLeavesItOpen() {
        Game game = shop("HOME", null);

        ScreenWalk.Result walked = go(game, "ITEM_INFO", (String) null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals("ITEM_INFO", walked.at());
        assertEquals(List.of("click item"), game.done);
        assertEquals("ITEM_INFO", game.popup);
    }

    /** What an overlay's own input opens is a place on the way: Item info's smith. */
    @Test
    void aWalkGoesThroughAnOverlay() {
        Game game = shop("HOME", null, "home");

        ScreenWalk.Result walked = go(game, "SMITH", (String) null);

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click item", "click smith"), game.done);
    }

    /** Item info opens from Home only and shows over Cart: closed, it shows Cart, not Home. */
    @Test
    void anOverlayIsLeftToWhatIsUnderIt() {
        Game toCart = shop("CART", "ITEM_INFO", "cart_title");
        ScreenWalk.Result cart = go(toCart, "CART", "ITEM_INFO");
        assertEquals(ScreenWalk.Outcome.ARRIVED, cart.outcome(), cart.why());
        assertEquals(List.of("click close_x"), toCart.done);

        Game toHome = shop("CART", "ITEM_INFO", "cart_title");
        ScreenWalk.Result home = go(toHome, "HOME", "ITEM_INFO");
        assertEquals(ScreenWalk.Outcome.ARRIVED, home.outcome(), home.why());
        assertEquals(List.of("click close_x", "click back"), toHome.done);
        assertEquals(List.of("CART", "HOME"), home.walked(), "through Cart, never straight to Home");
    }

    /**
     * A window that blurs what is behind it: the way is planned from the page last seen, and what shows is
     * believed.
     */
    @Test
    void anOverlayOverNothingRecognisedIsLeftToThePageLastSeen() {
        Game cart = shop("CART", "ITEM_INFO");
        ScreenWalk.Result walked = go(cart, "HOME", "CART");
        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click close_x", "click back"), cart.done);

        Game home = shop("HOME", "ITEM_INFO");
        ScreenWalk.Result other = go(home, "ENGINEER", "CART");
        assertEquals(ScreenWalk.Outcome.ARRIVED, other.outcome(), other.why());
        assertEquals(List.of("click close_x", "click engineer"), home.done, "from Home, which showed instead of Cart");
    }

    @Test
    void anOverlayFadingOutIsClosedOnce() {
        Game game = shop("CART", "ITEM_INFO", "cart_title");
        game.lingers = 3;

        ScreenWalk.Result walked = go(game, "CART", "ITEM_INFO");

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click close_x"), game.done);
    }

    /** An offer the game opens by itself is closed, the overlay the walk goes to under it stays. */
    @Test
    void anOfferOverTheOverlayWalkedToIsClosedAlone() {
        Game game = shop("HOME", "OFFER", "home");
        game.under = "ITEM_INFO";
        game.shows.get("OFFER").addAll(List.of("item_info", "home"));

        ScreenWalk.Result walked = go(game, "ITEM_INFO", "ITEM_INFO");

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click close_x"), game.done);
        assertEquals("ITEM_INFO", game.popup);
    }

    /** Neither is where the run is, and nothing orders them: the one the game opened by itself lies on top. */
    @Test
    void ofTwoOverlaysTheOneThatOpensByItselfIsClosedFirst() {
        Map<String, MapScreen> screens = new LinkedHashMap<>(shop("HOME", null).map.screens());
        screens.put("ITEM_INFO", screen(marks("item_info"), Setup.named("Item info").from(ref("HOME", "item"))
                .back(click("info_x")).overlay()));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.popup = "OFFER";
        game.under = "ITEM_INFO";
        game.shows.get("OFFER").addAll(List.of("item_info", "info_x"));
        game.leads.put("ITEM_INFO click info_x", "HOME");

        ScreenWalk.Result walked = go(game, "ENGINEER", "HOME");

        assertEquals(ScreenWalk.Outcome.ARRIVED, walked.outcome(), walked.why());
        assertEquals(List.of("click close_x", "click info_x", "click engineer"), game.done);
    }

    /** An overlay with no way out on the screen is gone round by its own inputs, and said when none leads on. */
    @Test
    void anOverlayWithNoWayOutIsLeftByItsInputs() {
        Game game = shop("HOME", "ITEM_INFO");
        game.shows.get("ITEM_INFO").remove("close_x");
        assertEquals(ScreenWalk.Outcome.ARRIVED, go(game, "SMITH", "ITEM_INFO").outcome());
        assertEquals(List.of("click smith"), game.done);

        Game stuck = shop("HOME", "ITEM_INFO");
        stuck.shows.get("ITEM_INFO").remove("close_x");
        ScreenWalk.Result walked = go(stuck, "ENGINEER", "ITEM_INFO");
        assertEquals(ScreenWalk.Outcome.MISSING, walked.outcome(), walked.why());
        assertEquals("ITEM_INFO", walked.at());
        assertEquals(List.of(), stuck.done);
    }

    /**
     * Sword x Staff's Character: its way back as the map had it (Escape then) asks "Quit the game?", whose Cancel shows
     * Character again; each step left its screen, so each counted as arrived, and the walk went round 309 s.
     */
    @Test
    void aWalkThatComesRoundToAScreenItLeftStopsGoingRound() {
        Map<String, MapScreen> screens = screens();
        screens.put("MAIL", screen(screens.get("MAIL").setup(), click("mail_campaign"), click("quit")));
        screens.put("QUIT", screen(named("Quit", "quit_title", "MAIL", "quit")));
        Game game = new Game("CAMPAIGN", ScreenGraph.of(screens));
        game.leads.put("CAMPAIGN click back", "QUIT");
        game.leads.put("QUIT click back", "CAMPAIGN");

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome(), walked.why());
        assertTrue(game.done.size() <= 6, "went round: " + game.done);
        assertTrue(walked.why().contains("Campaign"), walked.why());
    }

    @Test
    void stepsThatKeepLandingElsewhereAreStuckNotMissing() {
        Game game = new Game("HOME");
        game.leads.put("HOME click engineer", "MAIL");

        ScreenWalk.Result walked = go(game, "ENGINEER", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.STUCK, walked.outcome());
        assertTrue(walked.why().contains("landed elsewhere"), walked.why());
    }

    @Test
    void aGameOnNoScreenOfTheMapIsStuck() {
        Game game = new Game("LOADING");

        assertEquals(ScreenWalk.Outcome.STUCK, go(game, "MAP", new ArrayList<>()).outcome());
        assertEquals(ScreenWalk.Outcome.MISSING, go(game, "GONE", new ArrayList<>()).outcome());
    }

    @Test
    void whereLooksAtTheLastScreensNeighboursFirst() {
        Game game = new Game("MAP");

        assertEquals(Optional.of("MAP"), new ScreenWalk(game.map, game, STEP_MS, null).where("CAMPAIGN"));
        assertEquals(Optional.empty(), new ScreenWalk(game.map, new Game("LOADING"), STEP_MS, null).where(null));
    }

    /** A frame that shows {@code pictures} and nothing else; it does nothing. */
    private static class Shows implements Reach {
        private final Set<String> pictures;

        Shows(String... pictures) {
            this.pictures = Set.of(pictures);
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return pictures.contains(picture.id()) ? Optional.of(new Rect(0, 0, 10, 10)) : Optional.empty();
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {}

        @Override
        public void keys(Combo combo) {}

        @Override
        public void type(String text, boolean clears, boolean submits) {}

        @Override
        public void scroll(Point at, int notches) {}

        @Override
        public void drag(Point from, Point to, Duration time) {}

        @Override
        public long nowMs() {
            return 0;
        }

        @Override
        public void pause(long ms) {}
    }

    /**
     * A window and its tab, each opened from Home, so neither hides the other by the tree: the tab is told by the
     * window's title and its own tab, lit. Two dialogs share a title; one shows no close button.
     */
    private static ScreenGraph tabs() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(named("Home", "home", null, null), click("window"), click("tab_b"),
                click("dialog"), click("shop")));
        screens.put("WINDOW", screen(named("Window", "window_title", "HOME", "window")));
        screens.put("TAB_B", screen(marks("window_title", "tab_b_lit"), Setup.named("Tab B")
                .from(ref("HOME", "tab_b"))));
        screens.put("DIALOG", screen(named("Dialog", "dialog_title", "HOME", "dialog").absent(marks("close_x"))));
        screens.put("SHOP", screen(named("Shop", "dialog_title", "HOME", "shop")));
        return ScreenGraph.of(screens);
    }

    @Test
    void aScreenToldBySeveralMarkersShowsOnlyWhenAllShow() {
        ScreenGraph map = tabs();
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        assertEquals(Optional.of("WINDOW"),
                new ScreenWalk(map, new Shows("window_title", "tab_b"), STEP_MS, null).whereOn(frame, null),
                "the window's title alone is the window, not its tab");
        assertEquals(Optional.of("TAB_B"),
                new ScreenWalk(map, new Shows("window_title", "tab_b_lit"), STEP_MS, null).whereOn(frame, null),
                "the title and the lit tab are the tab: the larger set wins, though the window, first in the map, "
                        + "shows too");
    }

    /** An overlay hides the screen under it, its markers still in view, though its way in is on another screen. */
    @Test
    void anOverlayHidesTheScreenUnderIt() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(named("Home", "home", null, null), click("upgrade")));
        screens.put("MARKET", screen(named("Market", "market", null, null), click("deal")));
        screens.put("UPGRADE", screen(named("Upgrade", "upgrade_title", "MARKET", "deal")
                .overlay()));
        ScreenGraph map = ScreenGraph.of(screens);
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        ScreenWalk walk = new ScreenWalk(map, new Shows("home", "upgrade_title"), STEP_MS, null);
        for (String near : Arrays.asList(null, "HOME", "MARKET")) {
            Shown shown = walk.shown(frame, near);
            assertEquals(new Shown("HOME", List.of("UPGRADE")), shown);
            assertEquals(Optional.of("UPGRADE"), walk.place(shown), "last seen: " + near);
        }
    }

    /** A map as Sword x Staff's and Firestone's: overlays over a page, over each other, and over one opened page. */
    private static ScreenGraph overlays() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(named("Home", "home", null, null), click("mailbox")));
        screens.put("MAILBOX", screen(named("Mailbox", "mailbox_title", "HOME", "mailbox"), click("claim")));
        screens.put("MAIL_CLAIM", screen(marks("reward"), Setup.named("Mail claim")
                .from(ref("MAILBOX", "claim")).popup()));
        screens.put("DIALOGUE_CHOICE", screen(marks("choice"), Setup.named("Dialogue choice")
                .from(ref("TUTORIAL_DIALOGUE", "line")).popup()));
        screens.put("TUTORIAL_DIALOGUE", screen(marks("line_bar"), Setup.named("Tutorial dialogue").popup(),
                click("line")));
        screens.put("OFFER", screen(marks("offer"), Setup.named("Offer").popup()));
        return ScreenGraph.of(screens);
    }

    private static Shown shown(String near, String... pictures) {
        return new ScreenWalk(overlays(), new Shows(pictures), STEP_MS, null)
                .shown(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), near);
    }

    @Test
    void aLookSaysTheScreenAndTheOverlaysOverIt() {
        assertEquals(new Shown("HOME", List.of()), shown(null, "home"));
        assertEquals(new Shown("HOME", List.of("OFFER")), shown("HOME", "home", "offer"));
        assertEquals(new Shown("HOME", List.of("TUTORIAL_DIALOGUE", "DIALOGUE_CHOICE")),
                shown("HOME", "home", "line_bar", "choice"), "the choice is opened from the line it answers");
        assertEquals(new Shown("MAILBOX", List.of("MAIL_CLAIM")), shown("HOME", "home", "mailbox_title", "reward"),
                "Home still in view under the mailbox");
        assertEquals(Shown.NONE, shown("HOME"));
    }

    @Test
    void anOverlayOverAScreenNotRecognisedHasNoScreen() {
        assertEquals(new Shown(null, List.of("OFFER")), shown("HOME", "offer"));
    }

    /**
     * Screens whose parents lead back to each other (two tabs of a bar, each opened by its own) end the climb that
     * asks whether one stands above another: the setup walk spun on it for minutes (2026-12-08).
     */
    @Test
    void parentsThatLeadBackToEachOtherEndTheClimb() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(named("Home", "home", null, null)));
        screens.put("WORLD", screen(named("World", "world_title", "HERO", "world"), click("hero"), click("bag")));
        screens.put("HERO", screen(named("Hero", "hero_title", "WORLD", "hero"), click("world")));
        screens.put("BAG", screen(named("Bag", "bag_title", "WORLD", "bag")));
        ScreenGraph map = ScreenGraph.of(screens);
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        Optional<String> where = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> new ScreenWalk(map, new Shows("home"), STEP_MS, null).whereOn(frame, "HOME"));
        assertEquals(Optional.of("HOME"), where);
    }

    /**
     * A shaped readout that finds no row on a frame it could read keeps an empty list, so a row test says "not
     * listed"; one whose tree could not be read keeps nothing (2026-11-29).
     */
    @Test
    void noRowShownIsKeptOnlyWhenTheFrameWasRead() {
        ImageTemplate card = picture("card");
        Readout copies = Readout.each(card).fields(ShapeField.of(Shapes.Visit::app,
                Readout.text(Area.of(card, 0, 1, 1, 0.5))));
        Readout tree = Readout.element(Element.byId("title")).fields(ShapeField.of(Shapes.Visit::app,
                Readout.element(Element.byId("title"))));
        ScreenGraph map = ScreenGraph.of(Map.of("HOME", screen(named("Home", "home", null, null))
                .withReadout("copies", copies).withReadout("tree", tree)));
        Reach noRows = new Shows("home") {
            @Override public List<Object> rows(Readout readout, BufferedImage frame) {
                return List.of();
            }

            @Override public boolean readsTrees() {
                return true;
            }
        };

        assertEquals(Optional.of(Map.of("copies", List.of())),
                new ScreenWalk(map, noRows, STEP_MS, null).readAll("HOME", List.of("copies", "tree")),
                "no copy of the card is no row; a tree not read is nothing read");
    }

    /** Under a panel, the screen it is in is not read, its markers in view: its facts wait until the panel is gone. */
    @Test
    void aScreenUnderAnOverlayIsNotRead() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(named("Home", "home", null, null), click("mail")));
        screens.put("MAIL", screen(named("Mail", "mail_title", "HOME", "mail")
                .overlay()));
        ScreenGraph map = ScreenGraph.of(screens);
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        ScreenWalk covered = new ScreenWalk(map, new Shows("home", "mail_title"), STEP_MS, null);
        assertEquals(Optional.of("MAIL"), covered.overlayOver("HOME", frame));
        assertEquals(Optional.empty(), covered.readAll("HOME", List.of()), "nothing read under the panel");
        assertEquals(Optional.empty(), covered.overlayOver("MAIL", frame), "nothing is over the panel");

        ScreenWalk gone = new ScreenWalk(map, new Shows("home"), STEP_MS, null);
        assertEquals(Optional.empty(), gone.overlayOver("HOME", frame));
        assertEquals(Optional.of(Map.of()), gone.readAll("HOME", List.of()), "read once the panel is gone");

        // A panel of the panel, open over both: the one nothing hides, though the first panel comes first in the map.
        screens.put("MAIL", screen(named("Mail", "mail_title", "HOME", "mail")
                .overlay(), click("letter")));
        screens.put("LETTER", screen(named("Letter", "letter_title", "MAIL", "letter")
                .overlay()));
        ScreenWalk both = new ScreenWalk(ScreenGraph.of(screens), new Shows("home", "mail_title", "letter_title"),
                STEP_MS, null);
        assertEquals(Optional.of("LETTER"), both.overlayOver("HOME", frame));
    }

    @Test
    void anAbsentPictureTellsTwoScreensWithOneTitleApart() {
        ScreenGraph map = tabs();
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        assertEquals(Optional.of("SHOP"),
                new ScreenWalk(map, new Shows("dialog_title", "close_x"), STEP_MS, null).whereOn(frame, null),
                "a close button shown rules the dialog out");
        assertEquals(Optional.of("DIALOG"),
                new ScreenWalk(map, new Shows("dialog_title"), STEP_MS, null).whereOn(frame, "DIALOG"),
                "no close button: both match, and the screen it was last on is looked at first");
    }

    /**
     * A website's page told by its route alone is still at it under a dialog: the dialog, met first over another page,
     * is where the game is, not the page under it (nunu.ai's Book a Demo over Case Studies, 2026-11-21).
     */
    @Test
    void aDialogMetOverOnePageStandsAboveAnotherPageToldByItsRoute() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("Home").route("/"), click("cases"), click("talk")));
        screens.put("CASES", screen(Setup.named("Cases").route("/case-studies").from(ref("HOME", "cases")),
                click("talk")));
        screens.put("DEMO", screen(named("Demo", "demo_title", "HOME", "talk")));
        Reach onCases = new Shows("demo_title") {
            @Override
            public Optional<String> path() {
                return Optional.of("/case-studies");
            }
        };
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        assertEquals(Optional.of("DEMO"), new ScreenWalk(ScreenGraph.of(screens), onCases, STEP_MS, null)
                .whereOn(frame, "CASES"));
        assertEquals(Optional.of("CASES"), new ScreenWalk(ScreenGraph.of(screens), new Shows() {
            @Override
            public Optional<String> path() {
                return Optional.of("/case-studies");
            }
        }, STEP_MS, null).whereOn(frame, "CASES"), "no dialog: the page");
    }

    /** A website: Home, Plans one press away, Pricing two, and a Demo dialog over Plans; each page at its route. */
    private static class Site extends Game {
        final Map<String, String> routes = new HashMap<>(Map.of("HOME", "/", "PLANS", "/plans", "PRICING",
                "/pricing", "DEMO", "/plans"));
        final List<String> addresses = new ArrayList<>();

        Site(Map<String, MapScreen> screens) {
            super("HOME", ScreenGraph.of(screens));
            leads.put("HOME click plans", "PLANS");
            leads.put("PLANS click pricing", "PRICING");
            leads.put("PLANS click talk", "DEMO");
        }

        @Override
        public Optional<String> path() {
            return Optional.ofNullable(routes.get(screen));
        }

        @Override
        public boolean openPath(String path) {
            addresses.add(path);
            routes.entrySet().stream().filter(e -> e.getValue().equals(path) && !e.getKey().equals("DEMO"))
                    .findFirst().ifPresent(e -> screen = e.getKey());
            return true;
        }

        @Override
        public boolean isWeb() {
            return true;
        }
    }

    private static Map<String, MapScreen> siteScreens(List<String> demoExamples) {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("Home").route("/"), click("plans")));
        screens.put("PLANS", screen(Setup.named("Plans").route("/plans").examples(List.of("/plans"))
                .from(ref("HOME", "plans")), click("pricing"), click("talk")));
        screens.put("PRICING", screen(Setup.named("Pricing").route("/pricing").examples(List.of("/pricing"))
                .from(ref("PLANS", "pricing"))));
        screens.put("DEMO", screen(named("Demo", "demo_title", "PLANS", "talk").examples(demoExamples)));
        return screens;
    }

    /** A page two presses away is opened by its address: one load, nothing pressed. */
    @Test
    void aWebPageTwoPressesAwayIsOpenedByItsAddress() {
        Site site = new Site(siteScreens(List.of()));
        ScreenWalk.Result result = go(site, "PRICING", new ArrayList<>());
        assertEquals(ScreenWalk.Outcome.ARRIVED, result.outcome(), result.why());
        assertEquals(List.of("/pricing"), site.addresses);
        assertEquals(List.of(), site.done, "nothing pressed");
    }

    /** An address that shows another page (a redirect home) is opened once: the walk presses on from there. */
    @Test
    void anAddressThatLandsElsewhereIsOpenedOnceThenPressed() {
        Site site = new Site(siteScreens(List.of())) {
            @Override
            public boolean openPath(String path) {
                addresses.add(path);
                screen = "HOME";
                return true;
            }
        };
        ScreenWalk.Result result = go(site, "PRICING", new ArrayList<>());
        assertEquals(ScreenWalk.Outcome.ARRIVED, result.outcome(), result.why());
        assertEquals(List.of("/pricing"), site.addresses);
        assertEquals(List.of("click plans", "click pricing"), site.done);
    }

    /** One press away is pressed: no slower than a load. */
    @Test
    void aWebPageOnePressAwayIsPressed() {
        Site site = new Site(siteScreens(List.of()));
        assertEquals(ScreenWalk.Outcome.ARRIVED, go(site, "PLANS", new ArrayList<>()).outcome());
        assertEquals(List.of(), site.addresses);
        assertEquals(List.of("click plans"), site.done);
    }

    /** A dialog over a page has no address of its own: its presses are taken, whatever example it carries. */
    @Test
    void aDialogOverAPageIsStillReachedByItsPress() {
        Site site = new Site(siteScreens(List.of("/plans")));
        ScreenWalk.Result result = go(site, "DEMO", new ArrayList<>());
        assertEquals(ScreenWalk.Outcome.ARRIVED, result.outcome(), result.why());
        assertEquals(List.of(), site.addresses);
        assertEquals(List.of("click plans", "click talk"), site.done);
    }

    /**
     * A window of another shape shows its titles away from where they were cut: none shows near, so the screens one
     * step from where the game was are looked for over the whole frame; with nothing known, no screen is.
     */
    @Test
    void noScreenShownNearLooksForTheNearbyOnesOverTheWholeFrame() {
        List<String> wide = new ArrayList<>();
        Reach moved = new Shows("window_title") {
            @Override
            public List<Optional<Rect>> findEachNear(List<ImageTemplate> pictures, BufferedImage frame) {
                return pictures.stream().map(p -> Optional.<Rect>empty()).toList();
            }

            @Override
            public List<Optional<Rect>> findEach(List<ImageTemplate> pictures, BufferedImage frame) {
                pictures.forEach(p -> wide.add(p.id()));
                return super.findEach(pictures, frame);
            }
        };
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        ScreenWalk walk = new ScreenWalk(tabs(), moved, STEP_MS, null);

        assertEquals(Optional.of("WINDOW"), walk.whereOn(frame, "HOME"));
        assertTrue(wide.contains("window_title"), "looked for over the whole frame: " + wide);
        wide.clear();
        assertEquals(Optional.empty(), walk.whereOn(frame, null));
        assertEquals(List.of(), wide, "with no screen known, nothing is looked for over the whole frame: no marker, "
                + "nor an absent picture of a screen whose markers did not show (2026-12-15)");
    }

    @Test
    void markersLookForEachPictureOnceAndNeedOneToTellAnything() {
        List<String> looked = new ArrayList<>();
        Reach counting = new Shows("a", "b") {
            @Override
            public List<Optional<Rect>> findEach(List<ImageTemplate> pictures, BufferedImage frame) {
                pictures.forEach(p -> looked.add(p.id()));
                return super.findEach(pictures, frame);
            }
        };
        BufferedImage frame = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

        List<Boolean> on = Markers.onEach(counting, List.of(new Markers(marks("a", "b"), List.of()),
                new Markers(marks("a"), marks("b")), new Markers(List.of(), List.of())), frame);

        assertEquals(List.of(true, false, false), on);
        // Each marker once near its place, then each absent picture once anywhere.
        assertEquals(List.of("a", "b", "b"), looked);
    }

    /** The game over {@link ScreenGraphTest#loading}: Loading, Home on its own, Home's fight to a transition. */
    private static Game loading(String on) {
        Game game = new Game(on, ScreenGraph.of(ScreenGraphTest.loading()));
        game.leads.put("HOME click fight", "ENTERING");
        return game;
    }

    @Test
    void aWalkWaitsOnTheStartScreenForTheScreenAfterItPressingNothing() {
        Game game = loading("LOADING");
        game.timeline.put(20_000L, "HOME");
        List<String> reached = new ArrayList<>();
        ScreenWalk.Result result = go(game, "HOME", reached);
        assertTrue(result.arrived(), result.why());
        assertEquals(List.of(), game.done, "nothing pressed");
        assertEquals(List.of("LOADING", "HOME"), reached);
        assertTrue(game.now >= 20_000 && game.now < 60_000, "waited past a step's time: " + game.now);
    }

    @Test
    void aStartScreenStillShownOnceItsTimeIsUpIsStuckLoading() {
        Game game = loading("LOADING");
        ScreenWalk.Result result = go(game, "HOME", new ArrayList<>());
        assertEquals(ScreenWalk.Outcome.STUCK, result.outcome());
        assertEquals("Stuck loading on Loading: Home did not show in 60 s.", result.why());
        assertEquals(List.of(), game.done);
    }

    /**
     * A wait for the screen after a loading one ends once the game shows another screen of the map: Sword x Staff's
     * restart lands on Consent while the walk waited for Title (2026-12-07), and the walk goes on from there.
     */
    @Test
    void aWaitOnItsOwnEndsWhenTheGameShowsAnotherScreen() {
        Game game = loading("ENTERING");
        game.timeline.put(5_000L, "HOME");

        go(game, "BATTLE", new ArrayList<>());

        assertEquals(List.of("click fight"), game.done, "pressed from Home once it showed");
        assertTrue(game.now < 50_000, "Home was not waited past Entering's 30 s: " + game.now);
    }

    /**
     * A screen that showed and went ends the wait, and the game back on the loading screen is waited for again, not
     * stuck: Sword x Staff's Consent after its download, then its restart onto the loading screen (2026-12-07).
     */
    @Test
    void aLoadingScreenBackBeforeItsTimeIsWaitedForAgain() {
        Game game = loading("LOADING");
        game.lookMs = 1_000;
        game.timeline.put(5_000L, "ENTERING");
        game.timeline.put(6_500L, "LOADING");
        game.timeline.put(20_000L, "HOME");

        ScreenWalk.Result result = go(game, "HOME", new ArrayList<>());

        assertTrue(result.arrived(), result.why());
        assertEquals(List.of(), game.done, "nothing pressed");
    }

    /**
     * A loading screen a press leads to, past the start, is given its whole load though where the walk began is not
     * known: Sword x Staff's Startup loading (600 s) was cut at about 100 s by the walk's own deadline (2026-12-08).
     */
    @Test
    void aLoadingScreenPastTheStartIsGivenItsWholeLoad() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("CONSENT", screen(marks("consent"), Setup.named("Consent").start(), click("ok")));
        screens.put("LOADING", screen(marks("loading"), Setup.named("Startup loading").from(ref("CONSENT", "ok"))
                .loads(Duration.ofSeconds(600))));
        screens.put("TITLE", screen(marks("title"), Setup.named("Title").after(BotConstants.screen("LOADING"))));
        Game game = new Game("CONSENT", ScreenGraph.of(screens));
        game.leads.put("CONSENT click ok", "LOADING");
        game.timeline.put(300_000L, "TITLE");

        ScreenWalk.Result result = go(game, "TITLE", new ArrayList<>());

        assertTrue(result.arrived(), result.why());
    }

    /**
     * A press planned to reach the target at once may show a loading screen first, its whole load given: Sword x
     * Staff's Title is also reached by Consent's confirm, and the walk planned that one step (2026-12-08).
     */
    @Test
    void aLoadingScreenOffThePlannedWayIsGivenItsWholeLoad() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("CONSENT", screen(marks("consent"), Setup.named("Consent").start(), click("ok")));
        screens.put("LOADING", screen(marks("loading"), Setup.named("Startup loading").from(ref("CONSENT", "ok"))
                .loads(Duration.ofSeconds(600))));
        screens.put("TITLE", screen(marks("title"), Setup.named("Title").after(BotConstants.screen("LOADING"))
                .alsoFrom(List.of(Way.of(ref("CONSENT", "ok"))))));
        Game game = new Game("CONSENT", ScreenGraph.of(screens));
        game.leads.put("CONSENT click ok", "LOADING");
        game.timeline.put(300_000L, "TITLE");

        ScreenWalk.Result result = new ScreenWalk(game.map, game, STEP_MS, s -> { }).go("TITLE", "CONSENT");

        assertTrue(result.arrived(), result.why());
    }

    /** A walk through a screen only the user answers ends on it, so whoever walks can ask them. */
    @Test
    void aWalkHandsBackOnAScreenThatNeedsTheUser() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home"), Setup.named("Home"), click("sign_in")));
        screens.put("PHONE", screen(marks("phone"), Setup.named("Check your phone")
                .from(ref("HOME", "sign_in")).needsYou(NeedsYou.ELSEWHERE)));
        screens.put("TERMS", screen(marks("terms"), Setup.named("Terms")
                .after(BotConstants.screen("PHONE"))));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.leads.put("HOME click sign_in", "PHONE");

        ScreenWalk.Result result = go(game, "TERMS", new ArrayList<>());

        assertEquals(ScreenWalk.Outcome.NEEDS_YOU, result.outcome(), result.why());
        assertEquals("PHONE", result.at());
        assertEquals("Check your phone needs you before Terms can show.", result.why());
        assertEquals(List.of("click sign_in"), game.done);
        assertTrue(game.now < STEP_MS * 2, "the user's answer is not waited for here: " + game.now);

        // Walked to, it is an arrival like any other.
        Game there = new Game("HOME", ScreenGraph.of(screens));
        there.leads.put("HOME click sign_in", "PHONE");
        assertTrue(go(there, "PHONE", new ArrayList<>()).arrived());
    }

    @Test
    void aTransitionTheGameShowedTooBrieflyToSeeIsPassed() {
        Game game = loading("HOME");
        game.leads.put("HOME click fight", "BATTLE");    // Entering battle came and went between two looks
        ScreenWalk.Result result = go(game, "BATTLE", new ArrayList<>());
        assertTrue(result.arrived(), result.why());
        assertEquals(List.of("click fight"), game.done);
    }

    @Test
    void aTransitionIsWaitedForAsLongAsItSays() {
        Game game = loading("HOME");
        game.timeline.put(25_000L, "BATTLE");
        ScreenWalk.Result result = go(game, "BATTLE", new ArrayList<>());
        assertTrue(result.arrived(), result.why());
        Game slow = loading("ENTERING");
        ScreenWalk.Result stuck = go(slow, "BATTLE", new ArrayList<>());
        assertEquals("Stuck loading on Entering battle: Battle did not show in 30 s.", stuck.why());
    }

    @Test
    void aWayOnItsOwnWhoseMethodSaysNoIsNotTaken() {
        Map<String, MapScreen> screens = ScreenGraphTest.loading();
        screens.put("HOME", screens.get("HOME").setup(s -> s.fromWay(Way.onItsOwn(BotConstants.screen("LOADING"))
                .when(() -> false))));
        Game game = new Game("LOADING", ScreenGraph.of(screens));
        game.timeline.put(1_000L, "HOME");
        ScreenWalk.Result result = go(game, "HOME", new ArrayList<>());
        assertFalse(result.arrived(), result.why());
        assertTrue(game.now < 1_000, "nothing waited for: " + game.now);
    }

    /** The game over {@link ScreenGraphTest#fight}: a fight that ends on Victory or Defeat, each after it. */
    private static Game fight(String on) {
        return new Game(on, ScreenGraph.of(ScreenGraphTest.fight()));
    }

    @Test
    void nextReturnsTheScreenThatFollowsOnItsOwn() {
        Game game = fight("BATTLE");
        game.popup = "OFFER";
        game.timeline.put(12_000L, "DEFEAT");
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
        assertEquals(Optional.of("DEFEAT"), walk.next("BATTLE"));
        assertTrue(game.now >= 12_000 && game.now < 30_000, "waited past a step's time: " + game.now);
        assertEquals(List.of("click close_x"), game.done, "a popup over it is closed");
        assertEquals(Optional.empty(), walk.next("DEFEAT"), "nothing follows a result");
    }

    @Test
    void nextIsEmptyAfterItsLoads() {
        Game game = fight("BATTLE");
        assertEquals(Optional.empty(), new ScreenWalk(game.map, game, STEP_MS, null).next("BATTLE"));
        assertTrue(game.now >= 30_000 && game.now < 31_000, "looked for as long as it loads: " + game.now);
    }

    @Test
    void aReadoutIsReadOnlyWhileItsScreenShows() {
        Game game = new Game("HOME", ScreenGraph.of(ScreenGraphTest.fight())) {
            @Override
            public Optional<String> readout(Readout readout, BufferedImage frame) {
                return Optional.of("1,250");
            }
        };
        ScreenWalk walk = new ScreenWalk(game.map, game, STEP_MS, null);
        assertEquals(Optional.of("1,250"), walk.read("HOME", "gold"));
        assertEquals(Optional.empty(), walk.read("HOME", "silver"), "no such readout");
        game.screen = "BATTLE";
        assertEquals(Optional.empty(), walk.read("HOME", "gold"), "its screen is not shown");
        assertEquals(List.of(), game.done, "nothing walked to");
    }

    /**
     * A tab is walked to by pressing its button where the game is, a sibling tab's included, never by a way back; the
     * screen it is in is reached once one of its tabs shows.
     */
    @Test
    void aTabIsWalkedByPressingIt() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home_title"), Setup.named("Home"), click("hero")));
        screens.put("HERO", screen(marks("hero_title"), Setup.named("Hero").from(ref("HOME", "hero"))
                        .back(click("back")),
                click("gear_tab").looks(List.of(Look.of(picture("gear_tab_on"), State.SELECTED))),
                click("skills_tab").looks(List.of(Look.of(picture("skills_tab_on"), State.SELECTED)))));
        screens.put("GEAR", screen(Setup.named("Gear").from(ref("HERO", "gear_tab")).tab()));
        screens.put("SKILLS", screen(Setup.named("Skills").from(ref("HERO", "skills_tab")).tab()));
        Game game = new Game("HOME", ScreenGraph.of(screens));
        game.shows.put("GEAR", new HashSet<>(Set.of("hero_title", "gear_tab_on", "skills_tab", "back")));
        game.shows.put("SKILLS", new HashSet<>(Set.of("hero_title", "gear_tab", "skills_tab_on", "back")));
        game.leads.put("HOME click hero", "GEAR");
        game.leads.put("GEAR click skills_tab", "SKILLS");
        game.leads.put("SKILLS click gear_tab", "GEAR");
        game.leads.put("GEAR click back", "HOME");
        game.leads.put("SKILLS click back", "HOME");

        ScreenWalk.Result result = go(game, "SKILLS", new ArrayList<>());
        assertTrue(result.arrived(), result.why());
        assertEquals(List.of("click hero", "click skills_tab"), game.done, "the hero opens on Gear, then its sibling");

        game.done.clear();
        result = go(game, "GEAR", new ArrayList<>());
        assertTrue(result.arrived(), result.why());
        assertEquals(List.of("click gear_tab"), game.done, "pressed from the tab shown, no way back");

        game.done.clear();
        result = go(game, "HERO", new ArrayList<>());
        assertTrue(result.arrived(), result.why());
        assertEquals("GEAR", result.at(), "a tab of it shows");
        assertEquals(List.of(), game.done);

        result = go(game, "HOME", new ArrayList<>());
        assertTrue(result.arrived(), result.why());
        assertEquals(List.of("click back"), game.done, "left as the screen it is in is");
    }

    /**
     * ExploreMap takes a tab's copied way, its sibling's button, by pressing it on the screen holding it: the parent's
     * field, never the tab's, which has none.
     */
    @Test
    void exploringPressesACopiedWayOnTheScreenHoldingIt() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home_title"), Setup.named("Home"), click("hero")));
        screens.put("HERO", screen(marks("hero_title"), Setup.named("Hero").from(ref("HOME", "hero"))
                        .back(click("back")),
                click("gear_tab").looks(List.of(Look.of(picture("gear_tab_on"), State.SELECTED))),
                click("skills_tab").looks(List.of(Look.of(picture("skills_tab_on"), State.SELECTED)))));
        screens.put("GEAR", screen(Setup.named("Gear").from(ref("HERO", "gear_tab")).tab()));
        screens.put("SKILLS", screen(Setup.named("Skills").from(ref("HERO", "skills_tab")).tab()));
        ScreenGraph graph = ScreenGraph.of(screens);
        Game game = new Game("GEAR", graph);
        game.shows.put("GEAR", new HashSet<>(Set.of("hero_title", "gear_tab_on", "skills_tab", "back")));
        game.shows.put("SKILLS", new HashSet<>(Set.of("hero_title", "gear_tab", "skills_tab_on", "back")));
        game.leads.put("GEAR click skills_tab", "SKILLS");
        ScreenGraph.Edge copied = graph.edges().stream()
                .filter(e -> e.from().equals("GEAR") && e.to().equals("SKILLS")).findFirst().orElseThrow();

        MapWalk.Took took = new LiveMoves(graph, game, () -> {}).take(copied, ScreenWalk.STEP_MS);

        assertEquals(MapWalk.Arrival.AT_TARGET, took.arrival(), took.toString());
        assertEquals(List.of("click skills_tab"), game.done);
    }

    /**
     * A way back with no input of its own is taken by the map's close button, a run's walk as the assistant's: with
     * none, no walk takes it.
     */
    @Test
    void aWayBackWithNoInputIsTakenByTheMapsCloseButton() {
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(marks("home_title"), Setup.named("Home"), click("info")));
        screens.put("INFO", screen(marks("info_title"), Setup.named("Info").from(ref("HOME", "info"))));
        Game game = new Game("INFO", ScreenGraph.of(screens));
        game.shows.get("INFO").add("close_x");
        game.leads.put("INFO click close_x", "HOME");

        assertFalse(go(game, "HOME", new ArrayList<>()).arrived(), "no close button: no way back");
        assertEquals(List.of(), game.done);

        ScreenGraph closing = ScreenGraph.of(screens).withClose(click(ScreenGraph.CLOSE));
        ScreenWalk.Result result = new ScreenWalk(closing, game, STEP_MS, s -> {}).go("HOME", null);
        assertTrue(result.arrived(), result.why());
        assertEquals(List.of("click close_x"), game.done);
        ScreenGraph.Edge back = closing.edges().stream().filter(e -> e.from().equals("INFO") && e.back())
                .findFirst().orElseThrow();
        assertTrue(new LiveMoves(closing, game, () -> {}).open(back), "ExploreMap takes it too");
        assertFalse(new LiveMoves(ScreenGraph.of(screens), game, () -> {}).open(back));
    }

    @Test
    void aGameJustOpenedIsWaitedForUntilItsStartScreenShows() {
        Game game = loading("NOTHING");    // drawing nothing of the map yet
        game.timeline.put(5_000L, "LOADING");
        game.timeline.put(15_000L, "HOME");
        ScreenWalk.Result result = go(game, "HOME", new ArrayList<>());
        assertTrue(result.arrived(), result.why());
        assertEquals(List.of(), game.done);
    }

    /** By who handles it: the bot's code a closed way, the recovery a stuck walk, nobody but Upkeep a missing picture. */
    @Test
    void eachOutcomeIsSaidAtItsLevel() {
        assertEquals(Level.DEBUG, ScreenWalk.Outcome.ARRIVED.level());
        assertEquals(Level.DEBUG, ScreenWalk.Outcome.STOPPED.level());
        assertEquals(Level.INFO, ScreenWalk.Outcome.NOT_NOW.level());
        assertEquals(Level.INFO, ScreenWalk.Outcome.LOCKED.level());
        assertEquals(Level.WARN, ScreenWalk.Outcome.STUCK.level());
        assertEquals(Level.ERROR, ScreenWalk.Outcome.MISSING.level());
    }
}
