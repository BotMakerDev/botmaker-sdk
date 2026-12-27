// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.input.Hands;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.internal.vision.FrameChange;
import com.botmaker.sdk.internal.vision.FrameChange.Clock;
import com.botmaker.sdk.internal.vision.FrameChange.Motion;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Back;
import com.botmaker.sdk.plugin.assist.PlayKeeps.ByKeys;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Ending;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Keep;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Kept;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Leaves;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Led;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Mapped;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Nowhere;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Pressed;
import com.botmaker.sdk.plugin.assist.PlayKeeps.ToCut;
import com.botmaker.sdk.plugin.assist.PlayKeeps.ToKnown;
import com.botmaker.sdk.plugin.assist.PlayKeeps.ToNew;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Unpressed;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.map.PlayAct.BackKey;
import com.botmaker.sdk.plugin.map.PlayAct.Click;
import com.botmaker.sdk.plugin.map.PlayAct.Drag;
import com.botmaker.sdk.plugin.map.PlayAct.Hold;
import com.botmaker.sdk.plugin.map.PlayAct.Pressing;
import com.botmaker.sdk.plugin.map.PlayAct.Sliding;
import com.botmaker.sdk.plugin.map.PlayAct.Stroke;
import com.botmaker.sdk.plugin.map.PlayAct.Text;
import com.botmaker.sdk.plugin.map.PlayAct.Typed;
import com.botmaker.sdk.plugin.map.PlayAct.Wheel;
import com.botmaker.sdk.plugin.map.PlayGame.Place;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.screen.ScreenCapture;
import com.botmaker.shared.Diag;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static java.time.Duration.ofMillis;

/**
 * The game played on the board (2026-12-26): its live picture, what is done on it sent to the game, and what that did
 * written on the map. A new screen asks two questions, filled in with what was read; the next press is a yes to them.
 *
 * <p>One thread reads the game and presses it, a {@link Session}'s; everything else is on the FX thread, the writes too,
 * so one press kept is one step of the history.
 */
final class PlayBoard {

    /** Between two pictures while nothing is pressed. */
    private static final long LOOK_MS = 50;
    /** How long the game may show nothing before playing stops. */
    private static final long GONE_MS = 1_500;
    /** How long a press is waited for. */
    private static final int LONGEST_MS = 10_000;
    /** From this long, a press of the mouse is a long press of the game, sent and noted as long as it was held. */
    static final long HOLD_MS = 500;
    /** A hold is noted to the nearest so many. */
    private static final long HOLD_STEP_MS = 100;
    private static final long LONGEST_HOLD_MS = 10_000;
    /** From so many pixels of the board moved, a press is a drag. */
    static final double DRAG_PX = 8;
    /** A drag is sent as fast as it was made, within these. */
    private static final long QUICKEST_DRAG_MS = 150;
    private static final long LONGEST_DRAG_MS = 5_000;
    /** Notches of the wheel this close together are one scroll. */
    static final long WHEEL_MS = 150;
    /** Between two looks for a screen that changed with no press. */
    private static final long OWN_CHANGE_MS = 400;
    /** After so many presses in a row that changed nothing, the user's own mouse is offered. */
    static final int DEAD_PRESSES = 3;
    static final String SPENDS = "spends gems or money";
    static final String DRAW_MARKER = "Draw a box around something only this screen shows, such as its title.";
    static final String LOST = "This screen is not on your map, and BotMaker did not see which button opened it. Play on "
            + "to a screen of your map: noting goes on from there.";
    static final String SCROLLED_AWAY = "None of your screens is recognised now: what tells this one may have moved out "
            + "of sight. Move it back, or play on to a screen of your map.";
    /** Java's windows and others drop a key sent to them behind another window; a bot's keys come the same way. */
    private static final String KEYS_IN_FRONT = "Some games take no key while another window is in front, neither from "
            + "here nor from your bot: click the way back in the picture instead.";
    static final String WAITING = "Waiting for the game…";
    static final String COVERED = "The game's picture is black. Move this window off your game.";

    /** What a card asks for. */
    private enum Question {
        /** A screen the map has not, and the button that opened it. */
        SCREEN,
        /** The button only: where it leads is known. */
        BUTTON,
        /** Whether a large change over a screen still recognised is a new screen. */
        SAME_SCREEN,
        /** The name of a button marked, never pressed. */
        MARK
    }

    /** A question open, and its answers so far. */
    private static final class Asked {
        private final Question question;
        private final PressRecord record;
        private String screen = "";
        private String button = "";
        /** Whether the new screen is a window over the one before. */
        private boolean over;
        private Rect box;
        private Rect marker;
        private String note;

        private Asked(Question question, PressRecord record) {
            this.question = question;
            this.record = record;
        }
    }

    /** One press kept: its step's label, what it answered, and the screen it made, null for none. */
    private record Done(String label, Asked asked, String made) {}

    /** What is done with a click of the user on the picture. */
    private enum Sort {
        /** Sent to the game, and what it does is noted. */
        PLAYED,
        /** Sent to the game only: the press before it has not settled. */
        CROWDED,
        /** Sent to the game only, at any time: what is typed. */
        TYPED,
        /** Not sent: the button there is marked. */
        MARKED
    }

    /**
     * What the user did on the picture, {@code known} the boxes of the buttons on top of {@code at} as they were cut,
     * and {@code moved} whether they may be elsewhere since, the screen having been scrolled.
     */
    private record Press(PlayAct act, Sort sort, Shown at, List<Place> known, boolean moved, boolean mouse) {

        /** The screen or the window on top; null for none of the map. */
        String from() {
            return at.top().orElse(null);
        }
    }

    /** A button of the mouse held down on the picture. */
    private record Down(double x, double y, long atMs) {}

    /** What a press came to, or a change with none; {@code shared} when playing writes nothing of its button. */
    private record Came(PressRecord record, boolean byPress, boolean shared) {}

    private final GameView board;
    private final Supplier<PlayGame> games;
    private final Consumer<String> done;
    private final Consumer<String> lit;
    /** Told when playing starts and stops. */
    private final Consumer<Boolean> playing;
    /** Told the screen whose area the user says is a list that scrolls, once playing stopped. */
    private final Consumer<String> scrolls;

    private final ImageView view = new ImageView();
    private final Pane boxes = new Pane();
    private final StackPane picture = new StackPane(view, boxes);
    private final ImageView still = new ImageView();
    private final CutLayer cutter = new CutLayer(still, this::boxDrawn);
    private final PlayShots shots;
    private final PlayQuestions questions;
    private final Label where = new Label();
    private final ToggleButton marking = new ToggleButton("Mark without pressing");
    private final ToggleButton typing = new ToggleButton("Type into the game");
    private final PauseTransition wheelRest = new PauseTransition(Duration.millis(WHEEL_MS));

    // On the FX thread from here.
    private Session session;
    private PlayGame game;
    /** What the game shows of the map, and what is on top of it: null for none. */
    private Shown live = Shown.NONE;
    private String here;
    /** The buttons of {@link #here}: as they were cut, and those shown, where they are now. */
    private List<Place> cut = List.of();
    private List<Place> places = List.of();
    /** The screens scrolled or dragged since playing started: a button of theirs is looked for, not taken as cut. */
    private final Set<String> scrolled = new HashSet<>();
    private Down down;
    /** The wheel's notches not sent yet, and where. */
    private double wheeled;
    private Point wheelAt;
    private Asked asked;
    /** A question put off while an earlier one, taken back, is answered again. */
    private Asked later;
    private final Deque<Done> kept = new ArrayDeque<>();
    /** What takes the box being drawn; null while none is. */
    private Consumer<Rect> drawing;
    /** Whether a press is under way, and whether another came before it settled. */
    private boolean pressing;
    private boolean crowded;
    private int dead;
    /** Whether the game answered a press yet: until then, a press that changes nothing says nothing of its button. */
    private boolean answers;
    private boolean mouse;
    private boolean leaving;

    /**
     * @param games   the game to play, asked for at each start
     * @param done    what a write answered, the map read again
     * @param lit     the screen the game shows, null for none
     * @param playing told when playing starts and stops
     * @param scrolls told the screen the user says holds a list that scrolls, playing stopped
     * @param shots   the pictures kept around each press, when asked for
     */
    PlayBoard(GameView board, Supplier<PlayGame> games, Consumer<String> done, Consumer<String> lit,
              Consumer<Boolean> playing, Consumer<String> scrolls, PlayShots shots) {
        this.board = board;
        this.games = games;
        this.done = done;
        this.lit = lit;
        this.playing = playing;
        this.scrolls = scrolls;
        this.shots = shots;
        questions = new PlayQuestions(this::keep, this::allCut, shots.node());
        view.setPreserveRatio(true);
        still.setPreserveRatio(true);
        boxes.setMouseTransparent(true);
        picture.setAlignment(Pos.TOP_LEFT);
        picture.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        picture.addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressedDown);
        picture.addEventHandler(MouseEvent.MOUSE_RELEASED, this::letGo);
        picture.addEventHandler(ScrollEvent.SCROLL, this::wheeled);
        picture.addEventHandler(KeyEvent.KEY_PRESSED, this::stroked);
        picture.addEventHandler(KeyEvent.KEY_TYPED, this::typed);
        wheelRest.setOnFinished(e -> wheelSent());
        marking.setTooltip(new Tooltip(MapGuide.PLAY_MARK));
        typing.setTooltip(new Tooltip(MapGuide.PLAY_TYPE));
        typing.setOnAction(e -> {
            if (typing.isSelected()) picture.requestFocus();
        });
    }

    boolean isPlaying() {
        return session != null;
    }

    /** The screen of the map the game is at or was last; empty when not playing, or with none yet. */
    Optional<String> on() {
        if (!isPlaying()) return Optional.empty();
        return Optional.ofNullable(here != null || asked == null ? here : asked.record.from());
    }

    // --- starting and stopping ---

    void start() {
        if (isPlaying()) return;
        game = games.get();
        live = Shown.NONE;
        here = null;
        cut = List.of();
        places = List.of();
        scrolled.clear();
        forgetHands();
        asked = null;
        later = null;
        kept.clear();
        drawing = null;
        pressing = false;
        crowded = false;
        dead = 0;
        answers = false;
        mouse = false;
        leaving = false;
        marking.setSelected(false);
        typing.setSelected(false);
        view.setImage(null);
        Session started = new Session(game);
        session = started;
        playing.accept(true);
        board.say("", null);
        board.line(new Label("Looking for the game…"));
        board.cover(this::draw, true);
        started.thread.start();
    }

    /** Stops playing, {@code why} said (null: nothing). A question left open is not kept, and that is said. */
    void stop(String why) {
        if (!isPlaying()) return;
        session.stop();
        session = null;
        String left = asked == null && later == null ? null : "The last press was not kept.";
        asked = null;
        later = null;
        drawing = null;
        forgetHands();
        typing.setSelected(false);
        board.holdStill(false);
        board.cover(null, false);
        board.side(null);
        board.line();
        lit.accept(null);
        playing.accept(false);
        String said = why == null ? left : left == null ? why : why + " " + left;
        if (said != null) board.say(said);
    }

    /** The user's *Stop playing*: an open question that could be kept is pointed at once first. */
    private void leave() {
        if (asked != null && !leaving) {
            leaving = true;
            asked.note = "This is not kept yet. Keep it, or press Stop playing again to leave it.";
            remember();
            ask();
            return;
        }
        stop(null);
    }

    // --- the picture ---

    private Node draw(double width) {
        if (drawing != null) {
            still.setFitWidth(width);
            cutter.redraw();
            return cutter.node();
        }
        view.setFitWidth(width);
        drawBoxes();
        return picture;
    }

    private double scale() {
        Image image = view.getImage();
        return image == null ? 0 : view.getFitWidth() / image.getWidth();
    }

    private void drawBoxes() {
        double scale = scale();
        boxes.getChildren().setAll(places.stream().map(place -> {
            Rect at = place.box();
            Rectangle box = new Rectangle(at.x() * scale, at.y() * scale, at.width() * scale, at.height() * scale);
            box.getStyleClass().addAll("screen-shot-box", "screen-shot-box-tried");
            return box;
        }).toList());
    }

    private void show(BufferedImage frame) {
        Image was = view.getImage();
        view.setImage(ScreenCapture.toFxImage(frame));
        if (was == null || was.getWidth() != frame.getWidth() || was.getHeight() != frame.getHeight()) cover();
    }

    private void cover() {
        board.holdStill(drawing != null);
        board.cover(this::draw, drawing == null);
    }

    private void line() {
        if (drawing != null) return;
        where.setText("● Live: " + (here == null ? asked != null && asked.question == Question.SCREEN
                ? "a new screen" : "not on your map" : ScreenCards.where(game.map(), live)));
        Button undo = button("Undo", MapGuide.PLAY_UNDO, this::undo);
        undo.setDisable(kept.isEmpty());
        board.line(where, marking, button("◁ Back key", MapGuide.PLAY_BACK, () -> act(new BackKey())), typing, undo,
                button("Stop playing", MapGuide.PLAY_STOP, this::leave));
    }

    /** The game shows {@code now}; what is on top of it no longer on the map, it is at none of it. */
    private void at(Shown now) {
        ScreenGraph map = game.map();
        Set<String> screens = map.screens().keySet();
        live = now.top().filter(screens::contains).isEmpty() ? Shown.NONE
                : new Shown(screens.contains(now.base()) ? now.base() : null,
                now.over().stream().filter(screens::contains).toList());
        here = live.top().orElse(null);
        cut = here == null ? List.of() : game.places(map, here);
        boolean moved = here != null && scrolled.contains(here);
        places = moved ? List.of() : cut;
        lit.accept(here);
        drawBoxes();
        questions.found(map.screens().keySet().stream().map(map::shown).toList(),
                here == null ? null : map.shown(here));
        session.follow(live, asked == null, map.root().isEmpty());
        session.placing = moved ? cut : null;
        line();
    }

    // --- pressing ---

    private void pressedDown(MouseEvent e) {
        down = null;
        // A scroll still gathering goes first, as it was made.
        if (wheelAt != null) wheelSent();
        if (e.getButton() != MouseButton.PRIMARY || drawing != null) return;
        down = new Down(e.getX(), e.getY(), Clock.REAL.nowMs());
        if (typing.isSelected()) picture.requestFocus();
    }

    /** What the button of the mouse did is known only here: a click, a hold or a drag. */
    private void letGo(MouseEvent e) {
        Down from = down;
        if (from == null || e.getButton() != MouseButton.PRIMARY || scale() <= 0) return;
        down = null;
        long took = Clock.REAL.nowMs() - from.atMs();
        Point at = inGame(from.x(), from.y());
        if (Math.hypot(e.getX() - from.x(), e.getY() - from.y()) > DRAG_PX) {
            act(new Drag(at, inGame(e.getX(), e.getY()),
                    ofMillis(Math.clamp(took, QUICKEST_DRAG_MS, LONGEST_DRAG_MS))));
        } else if (took >= HOLD_MS) {
            long held = Math.round((double) took / HOLD_STEP_MS) * HOLD_STEP_MS;
            act(new Hold(at, ofMillis(Math.min(held, LONGEST_HOLD_MS))));
        } else act(new Click(at));
    }

    /** A point of the board's picture as one of the game's, the nearest when it lies outside. */
    private Point inGame(double x, double y) {
        double scale = scale();
        Image image = view.getImage();
        return new Point((int) Math.clamp(x / scale, 0, image.getWidth() - 1),
                (int) Math.clamp(y / scale, 0, image.getHeight() - 1));
    }

    /** The wheel's notches are gathered until it rests, so one scroll is sent of them. */
    private void wheeled(ScrollEvent e) {
        if (!isPlaying() || drawing != null || scale() <= 0) return;
        e.consume();
        if (e.getDeltaY() == 0 || e.isInertia()) return;
        if (wheelAt == null) wheelAt = inGame(e.getX(), e.getY());
        wheeled += e.getDeltaY() / (e.getMultiplierY() == 0 ? 40 : e.getMultiplierY());
        wheelRest.playFromStart();
    }

    private void wheelSent() {
        wheelRest.stop();
        Point at = wheelAt;
        // A touchpad moves by parts of a notch: the least it asks for is one.
        int notches = (int) (Math.signum(wheeled) * Math.max(1, Math.round(Math.abs(wheeled))));
        wheelAt = null;
        wheeled = 0;
        if (at != null && notches != 0) act(new Wheel(at, notches));
    }

    private void forgetHands() {
        down = null;
        wheelRest.stop();
        wheelAt = null;
        wheeled = 0;
    }

    private void typed(KeyEvent e) {
        if (!typing.isSelected() || !isPlaying()) return;
        e.consume();
        String text = e.getCharacter();
        // Enter and its like come as strokes, and a shortcut types nothing.
        if (text.isEmpty() || text.equals(KeyEvent.CHAR_UNDEFINED) || Character.isISOControl(text.codePointAt(0))
                || e.isMetaDown() || e.isControlDown() != e.isAltDown()) return;
        act(new Text(text));
    }

    private void stroked(KeyEvent e) {
        if (!typing.isSelected() || !isPlaying()) return;
        Key key = switch (e.getCode()) {
            case ENTER -> Key.ENTER;
            case BACK_SPACE -> Key.BACKSPACE;
            case DELETE -> Key.DELETE;
            case TAB -> Key.TAB;
            case ESCAPE -> Key.ESCAPE;
            case LEFT -> Key.LEFT;
            case RIGHT -> Key.RIGHT;
            case UP -> Key.UP;
            case DOWN -> Key.DOWN;
            default -> null;
        };
        if (key == null) return;
        e.consume();
        act(new Stroke(key));
    }

    /**
     * The user did {@code act} on the game's picture: a yes to an open question, then it is sent to the game. What is
     * typed answers nothing.
     */
    void act(PlayAct act) {
        if (!isPlaying() || drawing != null) return;
        if (game.botRuns()) {
            stop("The bot is running: two hands on one game would write a wrong map.");
            return;
        }
        if (act instanceof Typed) {
            shots.typed(here, game.map(), pressing);
            send(act, Sort.TYPED);
            return;
        }
        if (marking.isSelected() && !(act instanceof Pressing)) {
            board.say("Click the button to mark, or switch Mark without pressing off.");
            return;
        }
        if (pressing) {
            if (marking.isSelected()) {
                board.say("Wait until the screen settles, then click the button to mark.");
                return;
            }
            crowded = true;
            send(act, Sort.CROWDED);
            return;
        }
        if (asked != null && !keepAsked(true)) return;
        Sort sort = marking.isSelected() ? Sort.MARKED : Sort.PLAYED;
        marking.setSelected(false);
        if (sort == Sort.MARKED && here == null) {
            board.say("Only a button of a screen on your map can be marked.");
            return;
        }
        board.say(sort == Sort.PLAYED ? WAITING : null);
        pressing = true;
        send(act, sort);
    }

    private void send(PlayAct act, Sort sort) {
        session.presses.add(new Press(act, sort, live, cut, here != null && scrolled.contains(here), mouse));
    }

    /** The game's list was moved, or was asked to: nothing of it is noted, {@code now} what is seen after. */
    private void slid(Shown at, Shown now, boolean moved) {
        String from = at.top().orElse(null);
        String shows = now.top().orElse(null);
        boolean others = pressed();
        if (moved && from != null) scrolled.add(from);
        if (others) {
            idleAt(now, "You pressed again before the screen settled: that press is not noted.");
            return;
        }
        if (!moved || from == null || shows != null && !shows.equals(from)) {
            idleAt(now, moved ? null : "Nothing moved there.");
            return;
        }
        at(now);
        questions.idle(shows == null ? SCROLLED_AWAY : "It moved. Scrolling is not noted by itself: say so if this is a "
                + "list, and your bot can look through it.",
                button("This is a list that scrolls…", MapGuide.PLAY_LIST, () -> {
                    stop(null);
                    scrolls.accept(from);
                }));
    }

    /** The press under way is over; whether another came before it was. */
    private boolean pressed() {
        boolean others = crowded;
        pressing = false;
        crowded = false;
        board.say(null);
        return others;
    }

    /** What a press came to. */
    private void came(Came came) {
        PressRecord record = came.record();
        ScreenGraph map = game.map();
        if (came.byPress() && record.changed() >= FrameChange.ANSWER_SHARE) {
            answers = true;
            dead = 0;
        }
        if (came.byPress()) shots.settled(record, map, crowded || typing.isSelected());
        if (came.byPress() && pressed()) {
            idleAt(record.now(), "You pressed again before the screen settled. Both presses went to the game, and "
                    + "neither is noted: BotMaker cannot tell which opened what.");
            return;
        }
        if (came.shared()) {
            idleAt(record.now(), record.shows() == null ? LOST : null);
            return;
        }
        // The map's first screen is asked; any other needs the screen it was reached from.
        if (record.from() == null) {
            if (record.shows() != null || map.root().isPresent()) {
                idleAt(record.now(), record.shows() == null ? LOST : null);
            } else askScreen(record, map);
            return;
        }
        if (pressedOtherwise(record, map)) {
            // Noting it would change how the bot presses a button that works for it.
            idleAt(record.shows() == null && record.changed() < FrameChange.ANSWER_SHARE ? record.was()
                    : record.now(), "Your map " + (record.held() == null ? "holds " : "clicks ") + record.input()
                    + (record.held() == null ? ", and you clicked it" : ", and you held it")
                    + ": nothing is noted. Its ⋯ menu changes how it is pressed.");
            return;
        }
        switch (record.meaning(map)) {
            case NEW_SCREEN -> askScreen(record, map);
            case UNCLEAR -> {
                asked = new Asked(Question.SAME_SCREEN, record);
                fillButton(asked);
                at(record.was());
                ask();
            }
            case ON_THE_MAP -> idleAt(record.shows() == null ? record.was() : record.now(), null);
            case NOTHING -> nothing(record, map);
            case KNOWN_SCREEN, WAY_BACK -> {
                if (record.byKey()) keyLed(record, map);
                else if (record.pressed() == null) {
                    idleAt(record.now(), "The game went to " + map.shown(record.shows())
                            + " with no press here: nothing is noted.");
                } else noteButton(record);
            }
        }
    }

    /** Whether {@code record} holds a button the map clicks, or clicks one it holds or drags. */
    private static boolean pressedOtherwise(PressRecord record, ScreenGraph map) {
        if (record.input() == null) return false;
        return map.input(record.from(), record.input()).map(Input::buttonOf)
                .filter(button -> button.gesture() != (record.held() == null ? Gesture.CLICK : Gesture.HOLD))
                .isPresent();
    }

    /** The Back key led to a screen of the map: written when that is the way back and the screen has none. */
    private void keyLed(PressRecord record, ScreenGraph map) {
        String to = map.shown(record.shows());
        if (record.meaning(map) != PressRecord.Meaning.WAY_BACK) {
            idleAt(record.now(), "The Back key went to " + to + ", not to the screen this one was opened from: "
                    + "nothing is noted.");
        } else if (map.screen(record.from()).map(MapScreen::back).isPresent()) {
            idleAt(record.now(), "The Back key opens " + to + " too. Your map has a way back already.");
        } else noteButton(record);
    }

    private void nothing(PressRecord record, ScreenGraph map) {
        if (record.byKey()) {
            // A change too small to be asked about, or a list let go of, may have been what it closed.
            idleAt(record.was(), record.changed() >= FrameChange.ANSWER_SHARE
                    ? "The Back key changed something and opened no other screen: nothing is noted."
                    : "The Back key opened nothing here: nothing is noted."
                    + (game.mouseMayHelp() ? " " + KEYS_IN_FRONT : ""));
            return;
        }
        boolean still = record.changed() < FrameChange.ANSWER_SHARE;
        if (still) dead++;
        if (still && dead >= DEAD_PRESSES && !mouse && game.mouseMayHelp()) {
            at(record.was());
            questions.idle(dead + " presses in a row changed nothing. Some games only answer the real mouse. BotMaker "
                    + "can use yours: your pointer then jumps to the game at each press.",
                    button("Use my mouse", MapGuide.PLAY_MOUSE, this::useMouse));
            return;
        }
        boolean tried = record.input() != null && map.input(record.from(), record.input()).filter(Input::isTried)
                .isPresent();
        if (tried) {
            idleAt(record.was(), "Nothing opened, as your map says already.");
        } else if (record.input() == null && record.pressed().by() == PressBox.By.SQUARE) {
            idleAt(record.was(), "Nothing opened, and no button was seen there: nothing is noted.");
        } else if (!answers) {
            idleAt(record.was(), "Nothing changed. It is not noted, since the game answered no press yet.");
        } else noteButton(record);
    }

    private void useMouse() {
        mouse = true;
        answers = false;
        dead = 0;
        questions.idle("Presses use your mouse now. " + PlayQuestions.IDLE);
    }

    /** Nothing to ask: the game shows {@code now}, {@code said} told (null: nothing). */
    private void idleAt(Shown now, String said) {
        at(now);
        questions.idle(PlayQuestions.IDLE);
        if (said != null) board.say(said);
    }

    // --- asking ---

    private void askScreen(PressRecord record, ScreenGraph map) {
        asked = new Asked(Question.SCREEN, record);
        fillScreen(asked, map);
        fillButton(asked);
        at(Shown.NONE);
        ask();
    }

    private static void fillScreen(Asked asked, ScreenGraph map) {
        PressRecord record = asked.record;
        asked.over = record.stillBehind();
        // The title read may be that of the screen behind the window: then nothing was read of the window.
        if (record.title() == null || asked.over && record.nameTaken(map)) return;
        asked.marker = record.title().box();
        if (record.nameTaken(map)) {
            asked.note = "Your map has a screen called " + record.title().name() + " already. Give this one another name.";
        } else asked.screen = record.title().name();
    }

    private void fillButton(Asked asked) {
        PressBox pressed = asked.record.pressed();
        if (pressed == null || asked.record.input() != null) return;
        asked.box = pressed.box();
        if (pressed.told()) {
            asked.button = CutNames.unique(CutNames.fromWords(pressed.words()), game.taken());
        }
    }

    /** The button of {@code record} led somewhere known: written at once when it has a name, else asked. */
    private void noteButton(PressRecord record) {
        asked = new Asked(Question.BUTTON, record);
        fillButton(asked);
        if (asked.button.isEmpty() && leadsBack(record)) {
            String screen = CutNames.fromWords(game.map().shown(record.from()));
            asked.button = CutNames.unique(screen.isEmpty() ? "back" : screen + "_back", game.taken());
        }
        at(record.shows() == null ? record.was() : record.now());
        if (needsButton(asked) && asked.button.isEmpty()) ask();
        else keepAsked(false);
    }

    /**
     * Whether {@code record} pressed a button seen whole that closed its screen: most are an ✕ or an arrow, which has
     * no words to read, and what it does names it.
     */
    private boolean leadsBack(PressRecord record) {
        return record.pressed() != null && record.pressed().by() == PressBox.By.EDGES
                && record.meaning(game.map()) == PressRecord.Meaning.WAY_BACK;
    }

    private static boolean needsButton(Asked asked) {
        return asked.box != null;
    }

    private void ask() {
        Asked now = asked;
        PressRecord record = now.record;
        List<Button> actions = new ArrayList<>();
        String heading = switch (now.question) {
            case SCREEN -> record.from() == null ? "This is the first screen"
                    : record.byKey() ? "The Back key opened a new screen"
                    : record.pressed() == null ? "The screen changed with no press" : "A new screen opened";
            case BUTTON -> record.shows() == null || record.shows().equals(record.from()) ? "Nothing opened"
                    : "It opened " + game.map().shown(record.shows());
            case SAME_SCREEN -> "Much of " + game.map().shown(record.from()) + " changed. Is this a new screen, such as "
                    + "a window over it?";
            case MARK -> "Marked as never pressed";
        };
        if (now.question == Question.SAME_SCREEN) {
            actions.add(button("Yes, a new screen", MapGuide.PLAY_NEW, () -> {
                Asked screen = new Asked(Question.SCREEN, record);
                fillScreen(screen, game.map());
                screen.box = now.box;
                screen.button = now.button;
                asked = screen;
                at(Shown.NONE);
                ask();
            }));
            actions.add(button("No, the same screen", MapGuide.PLAY_SAME, () -> drop(record.was(), null)));
            questions.ask(new PlayQuestions.Card(heading, null, null, null, null, null, now.note, actions));
            line();
            return;
        }
        Button keep = button("Keep", MapGuide.PLAY_KEEP, this::keep);
        keep.getStyleClass().add("screen-panel-primary");
        actions.add(keep);
        if (needsButton(now)) actions.add(button("Fix the box", MapGuide.PLAY_BOX, this::fixBox));
        actions.add(now.question == Question.SCREEN
                ? button("Not a screen", MapGuide.PLAY_NOT, () -> drop(Shown.NONE, "Nothing is noted. Play on to a "
                        + "screen of your map."))
                : button("Leave it", MapGuide.PLAY_LEAVE, () -> drop(live, "Nothing is noted.")));
        questions.ask(new PlayQuestions.Card(heading, now.question == Question.SCREEN ? now.screen : null,
                asksOver(now) ? new PlayQuestions.Over(game.map().shown(record.from()), now.over) : null,
                needsButton(now) ? now.button : null,
                needsButton(now) ? ScreenCapture.toFxImage(record.before()) : null,
                needsButton(now) ? viewport(now.box) : null, now.note, actions));
        // What is being typed into the game, a password perhaps, must not go on into the card's field.
        if (typing.isSelected()) picture.requestFocus();
        line();
    }

    /** Whether the new screen {@code asked} may be a window over the one before: the map's first is over none. */
    private static boolean asksOver(Asked asked) {
        return asked.question == Question.SCREEN && asked.record.from() != null;
    }

    private static Rectangle2D viewport(Rect box) {
        return new Rectangle2D(box.x(), box.y(), box.width(), box.height());
    }

    /** The open question answered with nothing: the game shows {@code now}. */
    private void drop(Shown now, String said) {
        asked = null;
        later = null;
        // The screen may be known after all: the session looks at it again.
        idleAt(now, said);
    }

    /** What the fields hold, kept while the card is drawn again. */
    private void remember() {
        if (asked == null) return;
        if (asked.question == Question.SCREEN) asked.screen = questions.screen();
        if (asksOver(asked)) asked.over = questions.over();
        if (asked.question != Question.SAME_SCREEN && needsButton(asked)) asked.button = questions.button();
    }

    // --- drawing a box ---

    private void fixBox() {
        remember();
        Asked now = asked;
        drawBox(now.record.before(), "Drag a box around the button you pressed.", box -> {
            now.box = box;
            ask();
        });
    }

    private void drawMarker(String why) {
        Asked now = asked;
        drawBox(now.record.after(), why, box -> {
            now.marker = box;
            ask();
            keepAsked(false);
        });
    }

    private void drawBox(BufferedImage on, String said, Consumer<Rect> took) {
        still.setImage(ScreenCapture.toFxImage(on));
        cutter.reset(on.getWidth(), on.getHeight());
        drawing = took;
        cover();
        cutter.setOn(true);
        board.line(new Label("❄ " + said), button("✕", "Back to the game, no box drawn", () -> {
            endDrawing();
            ask();
        }));
    }

    private void endDrawing() {
        drawing = null;
        cutter.reset(0, 0);
        still.setImage(null);
        cover();
    }

    private void boxDrawn() {
        if (drawing == null || cutter.cuts().isEmpty()) return;
        Rect box = cutter.cuts().getFirst().box();
        Consumer<Rect> took = drawing;
        // After the layer's own handler, which still holds the cut.
        Platform.runLater(() -> {
            if (drawing != took) return;
            endDrawing();
            took.accept(box);
        });
    }

    // --- keeping ---

    private void keep() {
        if (asked != null && drawing == null) keepAsked(true);
    }

    /** Writes the open question's answers, {@code typed} those in the fields; false when it stays open, and why said. */
    private boolean keepAsked(boolean typed) {
        Asked now = asked;
        if (typed) remember();
        now.note = missing(now);
        if (now.note != null) {
            ask();
            return false;
        }
        if (now.question == Question.SCREEN && now.marker == null) {
            drawMarker(DRAW_MARKER);
            return false;
        }
        PressRecord record = now.record;
        Pressed pressed = record.input() != null ? new Mapped(record.input())
                : needsButton(now) ? new ToCut(now.button, now.box, record.held())
                : record.byKey() ? new ByKeys(BackKey.KEY) : null;
        String button = record.input() != null ? record.input() : record.byKey() ? "the Back key" : now.button;
        ScreenGraph map = game.map();
        String label = switch (now.question) {
            case SCREEN -> "Add " + now.screen + " by playing";
            case MARK -> "Mark " + button + " as never pressed";
            default -> "Note what " + button + " opens";
        };
        long start = System.nanoTime();
        Kept answer = game.keep(label, new Keep(record.from(), pressed, led(now, map), record.before(),
                record.after()));
        Diag.log("play board: " + label + ", " + (System.nanoTime() - start) / 1_000_000 + " ms");
        if (answer.ending() == Ending.MARKER_ELSEWHERE) {
            now.marker = null;
            drawMarker("Another screen shows the same title. " + DRAW_MARKER);
            return false;
        }
        if (answer.refused()) {
            now.note = answer.said();
            ask();
            return false;
        }
        kept.push(new Done(label, now, answer.screen()));
        leaving = false;
        asked = null;
        noted(switch (now.question) {
            case SCREEN -> now.screen + " is on your map" + (!now.over ? "."
                    : pressed == null ? ", a window that opens by itself."
                    : ", a window over " + map.shown(record.from()) + ".");
            case MARK -> button + " is on your map, never to be pressed.";
            default -> record.shows() == null || record.shows().equals(record.from())
                    ? button + " is noted: it opens nothing."
                    : button + " is noted: it opens " + map.shown(record.shows()) + ".";
        } + (pressed instanceof ToCut && scrolled.contains(record.from())
                ? " This screen was scrolled: your bot sees that button only where it stands now." : ""));
        Shown made = answer.screen() == null ? live : standing(now, answer.screen());
        if (later != null) {
            asked = later;
            later = null;
            if (answer.screen() != null) asked = moved(asked, made);
            at(asked.question == Question.SCREEN ? Shown.NONE : asked.record.now());
            ask();
            return false;
        }
        at(made);
        questions.idle(PlayQuestions.IDLE);
        return true;
    }

    /** What the game shows once {@code asked}'s screen is on the map as {@code made}: over what it opened over. */
    private static Shown standing(Asked asked, String made) {
        if (!asked.over) return new Shown(made, List.of());
        Shown was = asked.record.was();
        return new Shown(was.base(), Stream.concat(was.over().stream(), Stream.of(made)).toList());
    }

    /** {@code asked} as pressed on {@code from}, what the game showed then by the names of now. */
    private static Asked moved(Asked asked, Shown from) {
        Asked moved = new Asked(asked.question, asked.record.on(from));
        moved.screen = asked.screen;
        moved.button = asked.button;
        moved.over = asked.over;
        moved.box = asked.box;
        moved.marker = asked.marker;
        moved.note = asked.note;
        return moved;
    }

    /** What the user must still give; null for nothing. */
    private String missing(Asked now) {
        if (now.question == Question.SAME_SCREEN) return "Answer this first: is it a new screen?";
        if (now.question == Question.SCREEN) {
            if (now.screen.isBlank()) return "Give the screen a name first, as the game shows it.";
            if (ScreenDesk.find(game.map(), now.screen).isPresent()) {
                return "Your map has a screen called " + now.screen + " already. Give this one another name.";
            }
        }
        if (!needsButton(now)) return null;
        if (now.button.isBlank()) return "Give the button a name first.";
        return game.taken().contains(TemplateLibrary.sanitizeName(now.button))
                ? "The bot has a picture called " + now.button + " already. Give this button another name." : null;
    }

    /** Has the map read again, then says {@code said} itself rather than what changed on it. */
    private void noted(String said) {
        done.accept(said);
        board.say(said);
    }

    private static Led led(Asked now, ScreenGraph map) {
        PressRecord record = now.record;
        return switch (now.question) {
            case SCREEN -> new ToNew(now.screen, now.marker, now.over);
            case MARK -> new Unpressed(SPENDS);
            case BUTTON, SAME_SCREEN -> switch (record.meaning(map)) {
                // One way back a screen: a second button there is one more way, and takes nothing from the first.
                // On a window it leads to no one screen, only off it.
                case WAY_BACK -> map.screen(record.from()).map(MapScreen::back).isEmpty() ? new Back()
                        : map.screens().get(record.from()).isOverlay() ? new Leaves() : new ToKnown(record.shows());
                case KNOWN_SCREEN -> new ToKnown(record.shows());
                default -> new Nowhere();
            };
        };
    }

    /** Takes the last press kept back, and asks it again: it was kept wrong, or it would stand. */
    private void undo() {
        if (kept.isEmpty() || drawing != null) return;
        Done last = kept.peek();
        Optional<String> refused = game.undo(last.label());
        if (refused.isPresent()) {
            board.say(refused.get());
            return;
        }
        kept.pop();
        shots.undone(game.map());
        done.accept("Taken back: " + last.label() + ".");
        remember();
        // A question open now was asked of the screen just taken back: it waits for that screen's new name.
        Asked waiting = asked != null && last.made() != null && last.made().equals(asked.record.from()) ? asked : null;
        if (asked != null && waiting == null) {
            at(asked.question == Question.SCREEN ? Shown.NONE : live);
            ask();
            return;
        }
        boolean stillThere = waiting != null || Objects.equals(here, last.made()) || last.made() == null
                && Objects.equals(here, Optional.ofNullable(last.asked().record.shows())
                .orElse(last.asked().record.from()));
        if (!stillThere) {
            idleAt(live, null);
            return;
        }
        later = waiting;
        asked = last.asked();
        asked.note = null;
        at(asked.question == Question.SCREEN ? Shown.NONE : live);
        ask();
    }

    private void allCut() {
        if (here == null) return;
        done.accept(game.allCut(here));
        at(live);
    }

    private static Button button(String text, String tip, Runnable act) {
        Button button = new Button(text);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> act.run());
        return button;
    }

    // --- the game's own thread ---

    /** One start to its stop: reads the game's picture, sends the presses, and says on the FX thread what they did. */
    private final class Session {

        private final PlayGame game;
        /** The presses waiting for the thread. */
        private final BlockingQueue<Press> presses = new LinkedBlockingQueue<>();
        private final Thread thread = new Thread(this::run, "play-board");
        private final AtomicReference<BufferedImage> shown = new AtomicReference<>();
        private volatile boolean stopped;
        private volatile Follow follow = new Follow(Shown.NONE, false, false);
        /** The buttons of a screen scrolled, to be found again on the next picture; null for none. */
        private volatile List<Place> placing;

        // On the thread only from here.
        private BufferedImage last;
        /** The picture the screen was last recognised on. */
        private BufferedImage seen;
        /** The picture before the last change with no press that left the same screen on top; null for none. */
        private BufferedImage apart;
        private final Deque<BufferedImage> recent = new ArrayDeque<>();
        private long recentAt;
        private long lookedAt;
        private long goneSince = -1;
        private int looks;
        private long lookedNs;
        private boolean dark;

        /**
         * What the game shows of the map; {@code free} when a change on its own is looked for, not
         * while a question is open; {@code empty} when the map has no first screen yet.
         */
        private record Follow(Shown live, boolean free, boolean empty) {}

        private Session(PlayGame game) {
            this.game = game;
            thread.setDaemon(true);
        }

        void follow(Shown live, boolean free, boolean empty) {
            follow = new Follow(live, free, empty);
        }

        void stop() {
            stopped = true;
            thread.interrupt();
        }

        private void run() {
            try {
                Optional<String> refusal = game.refusal();
                if (refusal.isPresent()) {
                    end(refusal.get());
                    return;
                }
                if (read().isEmpty()) {
                    end("The game shows no picture. Open it, then press ▶ Play again.");
                    return;
                }
                first();
                watch();
            } catch (InterruptedException over) {
                // Stopped: nothing of it is said.
            } catch (RuntimeException | LinkageError failed) {
                Diag.log("play board: " + failed);
                end("Playing stopped: " + (failed.getMessage() == null ? failed : failed.getMessage()));
            }
        }

        private void watch() throws InterruptedException {
            long start = System.nanoTime();
            looks = 0;
            lookedNs = 0;
            try {
                while (!stopped) turn();
            } finally {
                if (looks > 0) {
                    Diag.log("play board: " + looks + " pictures in " + (System.nanoTime() - start) / 1_000_000
                            + " ms, each read in " + lookedNs / looks / 1_000 + " µs");
                }
            }
        }

        private void first() {
            seen = last;
            BufferedImage frame = last;
            Shown shows = game.shown(frame);
            FrameTitle.Title title = shows.top().isEmpty() ? game.title(frame).orElse(null) : null;
            tell(() -> {
                board.side(questions.node());
                came(new Came(new PressRecord(Shown.NONE, null, null, null, shows, title, 1, frame, frame), false,
                        false));
            });
        }

        private void turn() throws InterruptedException {
            Press next = presses.poll(LOOK_MS, TimeUnit.MILLISECONDS);
            if (next != null) {
                switch (next.sort()) {
                    case PLAYED -> {
                        if (next.act() instanceof Sliding) slide(next);
                        else press(next);
                    }
                    case CROWDED, TYPED -> sendOnly(next);
                    case MARKED -> mark(next);
                }
                return;
            }
            Optional<BufferedImage> now = read();
            long at = Clock.REAL.nowMs();
            if (now.isEmpty()) {
                if (goneSince < 0) goneSince = at;
                else if (at - goneSince >= GONE_MS) end("The game's window is gone. Open it, then press ▶ Play again.");
                return;
            }
            goneSince = -1;
            place(now.get());
            if (at - recentAt >= FrameChange.POLL_MS) {
                recentAt = at;
                recent.addLast(now.get());
                if (recent.size() > 1 + FrameChange.AMBIENT_READS) recent.removeFirst();
            }
            if (at - lookedAt >= OWN_CHANGE_MS) {
                lookedAt = at;
                if (game.botRuns()) end("The bot is running: two hands on one game would write a wrong map.");
                else changedAlone(now.get());
            }
        }

        /** The game's picture, shown on the board; empty when it has none. */
        private Optional<BufferedImage> read() {
            long start = System.nanoTime();
            Optional<BufferedImage> now = LiveBoard.grabOne(game::look);
            looks++;
            lookedNs += System.nanoTime() - start;
            now.ifPresent(frame -> {
                last = frame;
                if (shown.getAndSet(frame) == null) tell(() -> show(shown.getAndSet(null)));
                boolean black = black(frame);
                if (black && !dark) tell(() -> board.say(COVERED));
                dark = black;
            });
            return now;
        }

        /** A screen that changed with no press, once it stands still. */
        private void changedAlone(BufferedImage now) {
            Follow at = follow;
            if (!at.free() || recent.size() < 2) return;
            Motion motion = motion();
            String here = at.live().top().orElse(null);
            boolean lost = here == null && !at.empty();
            double changed = FrameChange.share(seen, now, motion);
            if (changed < FrameChange.ANSWER_SHARE) return;
            // Moving all over: it is looked at once it stands still.
            if (motion.moving().isEmpty() && FrameChange.box(recent.getFirst(), now, motion).isPresent()) return;
            BufferedImage was = seen;
            Shown shown = game.shown(now);
            String shows = shown.top().orElse(null);
            boolean same = shows != null && shows.equals(here);
            // What the user said is no new screen went away again: the picture is as it was before it came.
            boolean again = apart != null && FrameChange.share(apart, now, motion) < FrameChange.ANSWER_SHARE;
            seen = now;
            apart = same && !again && changed >= PressRecord.LARGE ? was : null;
            // A window that opened by itself leaves the screen under it recognised.
            if (same && apart == null) return;
            // A small change may only cover what tells the screen: asking then would ask of every tooltip.
            if (shows == null && (lost || !at.empty() && changed < PressRecord.LARGE)) return;
            FrameTitle.Title title = shows == null || same ? game.title(now).orElse(null) : null;
            tell(() -> {
                // A press or an answer since moved on.
                if (follow != at) return;
                if (lost) idleAt(shown, null);
                else came(new Came(new PressRecord(at.live(), null, null, null, shown, title, changed, was, now), false,
                        false));
            });
        }

        private Motion motion() {
            return Motion.of(List.copyOf(recent));
        }

        /** Shows where the buttons of a screen scrolled are on {@code now}. */
        private void place(BufferedImage now) {
            List<Place> sought = placing;
            if (sought == null) return;
            placing = null;
            List<Place> found = game.placed(sought, now);
            tell(() -> {
                if (cut != sought) return;
                places = found;
                drawBoxes();
            });
        }

        /** A drag or the wheel: sent, then waited for, and nothing asked of it. */
        private void slide(Press press) throws InterruptedException {
            BufferedImage before = last;
            Motion motion = motion();
            if (!sent(press)) return;
            Waited waited = new Waited(before, motion, true);
            BufferedImage after = FrameChange.answered(before, motion, waited::look, LONGEST_MS,
                    FrameChange.ANSWER_SHARE, FrameChange.QUIET_MS, waited).orElse(before);
            boolean moved = FrameChange.share(before, after, motion) >= FrameChange.ANSWER_SHARE;
            Shown shows = moved ? game.shown(after) : press.at();
            seen = after;
            recent.clear();
            Press next = waited.next;
            tell(() -> {
                if (next != null) crowded = false;
                slid(press.at(), shows, moved);
                if (next != null) act(next.act());
            });
        }

        private void press(Press press) throws InterruptedException {
            BufferedImage before = last;
            Motion motion = motion();
            if (!sent(press)) return;
            Waited waited = new Waited(before, motion, false);
            BufferedImage after = FrameChange.answered(before, motion, waited::look, LONGEST_MS,
                    FrameChange.ANSWER_SHARE, FrameChange.QUIET_MS, waited).orElse(before);
            double changed = FrameChange.share(before, after, motion);
            // The game may have moved on its own just before: then the button is of the screen it moved to.
            Shown at = FrameChange.share(seen, before, motion) < FrameChange.ANSWER_SHARE ? press.at()
                    : game.shown(before);
            String from = at.top().orElse(null);
            List<Place> known = Objects.equals(from, press.from()) ? known(press, before) : List.of();
            PressBox box = from == null || !(press.act() instanceof Pressing point) ? null
                    : box(point, known, before);
            Place place = box == null || box.by() != PressBox.By.MAP ? null
                    : known.stream().filter(p -> p.box().equals(box.box())).findFirst().orElse(null);
            Shown shows = game.shown(after);
            FrameTitle.Title title = shows.top().isEmpty() || changed >= PressRecord.LARGE
                    ? game.title(after).orElse(null) : null;
            seen = after;
            recent.clear();
            PressRecord record = new PressRecord(at, press.act(), box, place == null ? null : place.field(), shows,
                    title, changed, before, after);
            Press next = waited.next;
            tell(() -> {
                if (next != null) crowded = false;
                came(new Came(record, true, place != null && place.field() == null));
                if (next != null) act(next.act());
            });
        }

        /**
         * The wait for what a press does. A press made meanwhile goes to the game at once; but after
         * {@link FrameChange#QUIET_MS} with nothing opened, a button only lit, the user has moved on: the time is up,
         * and theirs is a press of its own. After a drag or the wheel, theirs is as soon as the picture stands still.
         */
        private final class Waited implements Clock {

            private final BufferedImage before;
            private final Motion motion;
            private final boolean slide;
            private final long start = Clock.REAL.nowMs();
            private BufferedImage previous;
            /** The press the user moved on with; null while there is none. */
            private Press next;

            private Waited(BufferedImage before, Motion motion, boolean slide) {
                this.slide = slide;
                this.before = before;
                this.motion = motion;
            }

            Optional<BufferedImage> look() {
                Optional<BufferedImage> now = read();
                if (slide) {
                    BufferedImage was = previous;
                    previous = now.orElse(was);
                    slid(was != null && now.isPresent()
                            && FrameChange.share(was, now.get(), motion) < FrameChange.ANSWER_SHARE);
                    return now;
                }
                Press more = presses.poll();
                while (more != null && more.sort() == Sort.TYPED) {
                    sendOnly(more);
                    more = presses.poll();
                }
                if (more != null && presses.isEmpty() && Clock.REAL.nowMs() - start >= FrameChange.QUIET_MS
                        && now.isPresent()
                        && FrameChange.share(before, now.get(), motion) < FrameChange.ANSWER_SHARE) {
                    next = more;
                    return now;
                }
                // Those made before this one settled go to the game too, at once.
                for (; more != null; more = presses.poll()) sendOnly(more);
                return now;
            }

            /** More of the same goes to the game at once; anything else waits until it is {@code still}. */
            private void slid(boolean still) {
                while (next == null && presses.peek() != null) {
                    boolean same = presses.peek().sort() == Sort.TYPED || presses.peek().act() instanceof Sliding;
                    if (!same && !still) return;
                    Press more = presses.remove();
                    if (same || !presses.isEmpty()) sendOnly(more);
                    else next = more;
                }
            }

            @Override
            public long nowMs() {
                return Clock.REAL.nowMs() + (next == null ? 0 : LONGEST_MS);
            }

            @Override
            public void sleep(long millis) throws InterruptedException {
                Clock.REAL.sleep(millis);
            }
        }

        /** Sends {@code press}, one that is waited for; false when that failed: it is over then, and why is said. */
        private boolean sent(Press press) {
            Optional<String> failed = send(press);
            failed.ifPresent(why -> tell(() -> {
                pressed();
                board.say(why);
            }));
            return failed.isEmpty();
        }

        private void sendOnly(Press press) {
            send(press).ifPresent(why -> tell(() -> board.say(why)));
        }

        /** Sends {@code press} to the game; what kept it from going, empty for nothing. */
        private Optional<String> send(Press press) {
            try {
                game.send(press.act(), press.mouse());
                return Optional.empty();
            } catch (Hands.Covered covered) {
                return Optional.of(covered.getMessage());
            } catch (RuntimeException failed) {
                return Optional.of("The press failed: " + failed.getMessage());
            }
        }

        /** The buttons of the screen {@code press} was made on, where they are on {@code before}. */
        private List<Place> known(Press press, BufferedImage before) {
            return press.moved() ? game.placed(press.known(), before) : press.known();
        }

        private PressBox box(Pressing press, List<Place> known, BufferedImage before) {
            return PressBox.of(known.stream().map(Place::box).toList(), before, press.at(), game::words);
        }

        /** The button at the point, to mark: nothing is sent to the game. */
        private void mark(Press press) {
            if (!(press.act() instanceof Pressing at)) return;
            BufferedImage before = last;
            PressBox box = box(at, known(press, before), before);
            tell(() -> {
                pressed();
                if (box.by() == PressBox.By.MAP) {
                    board.say("That button is on your map already. Its ⋯ menu marks it as never clicked.");
                    return;
                }
                asked = new Asked(Question.MARK, new PressRecord(press.at(), null, box, null, press.at(), null, 0,
                        before, before));
                fillButton(asked);
                at(press.at());
                ask();
            });
        }

        private void end(String why) {
            stopped = true;
            tell(() -> PlayBoard.this.stop(why));
        }

        /** {@code act} on the FX thread, unless this session is over by then. */
        private void tell(Runnable act) {
            Platform.runLater(() -> {
                if (session == this) act.run();
            });
        }
    }

    /** Whether {@code frame} is black all over, as a covered window's picture may be. */
    static boolean black(BufferedImage frame) {
        int step = Math.max(1, Math.min(frame.getWidth(), frame.getHeight()) / 40);
        for (int y = 0; y < frame.getHeight(); y += step) {
            for (int x = 0; x < frame.getWidth(); x += step) {
                if ((frame.getRGB(x, y) & 0xF8F8F8) != 0) return false;
            }
        }
        return true;
    }
}
