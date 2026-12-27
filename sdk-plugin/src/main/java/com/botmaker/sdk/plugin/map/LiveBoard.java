// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.Async;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.sdk.internal.vision.FrameChange;
import com.botmaker.sdk.plugin.assist.BoardCuts;
import com.botmaker.sdk.plugin.assist.ElementRows;
import com.botmaker.sdk.plugin.assist.ElementRows.Row;
import com.botmaker.sdk.plugin.assist.ElementSaves;
import com.botmaker.sdk.plugin.assist.ElementSaves.Pick;
import com.botmaker.sdk.plugin.assist.FxCall;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.launch.QuickLaunch;
import com.botmaker.sdk.plugin.pictures.FrameWatch;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.screen.CaptureValue;
import com.botmaker.sdk.plugin.screen.CutShape;
import com.botmaker.sdk.plugin.screen.ScreenCapture;
import com.botmaker.shared.emulator.tree.UiTree;
import javafx.application.Platform;
import javafx.event.EventTarget;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The Screen tab's frozen frame. ❄ Freeze grabs one frame of the game, lossless, as the look tools read it, and
 * keeps it on the board, the tab's wide picture: its screen's shot taken from it, or a new screen made of it. ▶ Play
 * shows the game live there ({@link PlayBoard}). Another screen picked puts a frame that holds cuts aside, and nothing
 * of it is lost: {@link #back} shows it again (2026-12-27). A frame a run saved when a wait timed out opens frozen the
 * same way. ▶ Launch starts the game when it is not up.
 *
 * <p>✂ Cut draws pictures on the frozen frame itself ({@link CutLayer}), each then said what it is ({@link CutForm})
 * and saved as the tools save it ({@link BoardCuts}); a screen's shot is cut on the same way.
 *
 * <p>On an app's target, ❄ Freeze reads its tree with the frame, again while the screen moves between them, and lists
 * what it holds beside the frame ({@link ElementList}, layout B, 2026-10-31): a row or a node clicked on the frame
 * ({@link ElementLayer}) is picked in both, and the rows ticked are saved together ({@link ElementSaves}).
 */
final class LiveBoard {

    private final StudioServices services;
    private final GameView board;
    private final ScreenHands hands;
    private final Supplier<ScreenGraph> graph;
    private final BoardReads game;
    private final Consumer<String> done;
    private final Consumer<String> select;
    private final Consumer<String> lit;

    private final Button freeze = new Button("❄ Freeze");
    private final Button play = new Button("▶ Play");
    private final List<Node> controls;
    /** The game played on the board; ❄ Freeze's frame and it are never there together. */
    private final PlayBoard played;
    private final ImageView frozenView = new ImageView();
    /** Cuts drawn on the frozen frame. */
    private final CutLayer cutter = new CutLayer(frozenView, this::showLine);
    /** The frozen frame's elements, outlined on it; the list beside it picks them too. */
    private final ElementLayer elementLayer = new ElementLayer(frozenView, this::pickedOnFrame);
    private final ElementList elementList;
    /** The frozen frame as the board draws it: its cuts, and its elements over them. */
    private final StackPane frozenStack = new StackPane(cutter.node(), elementLayer.node());
    private final Work work;

    // On the FX thread from here.
    /** Whether nothing else has the game: no try, no walk. */
    private BooleanSupplier free = () -> true;
    /** Told when playing starts and stops. */
    private Consumer<Boolean> playing = is -> {};
    private PanelContext context;
    /** Counts each ❄ Freeze: a grab that ends after a later one, or after a frame opened otherwise, is dropped. */
    private long grabs;
    private BufferedImage frozen;
    /** The app's tree ❄ Freeze read with the frozen frame; null when the target gives none, or it is not read yet. */
    private UiTree frozenTree;
    /** The frame {@link #frozenTree} was read with: its elements' shots are cut off it, the frame shown or not. */
    private BufferedImage frozenTreeFrame;
    /** The screen the frozen frame shows, by its markers, or as the user said it is; null for none of the map. */
    private String frozenOn;
    /** The screen the frozen frame shows and the windows over it, as they were read off it. */
    private Shown frozenShown = Shown.NONE;
    /** The screen picked in the window; null for none. */
    private String pickedScreen;
    /** The screen picked when the frame was frozen: whose it is while nothing tells its screen; null for none. */
    private String frozenBeside;
    /** Whether the board waits for the frame that follows the game played, so it does not close in between. */
    private boolean waiting;
    /** The name asked for the frame's screen; null when none is. */
    private Naming naming;
    /** Whether {@link #frozenOn} was read off the frozen frame itself yet: until then nothing is offered on it. */
    private boolean frozenRead;
    /** Whether the game still shows the frozen frame, frozen off it just now: a cut on it is then watched still. */
    private boolean frozenWatched;
    private long frozenAtMs;
    /** The screen cuts are noted on, first offered; null: the frame's. */
    private String cutScreen;
    /** What the first cut is, first offered. */
    private CutForm.Kind cutFirst = CutForm.Kind.BUTTON;
    /** The picture the first cut is a new image of; null for none. */
    private String recut;
    /** The images the pictures cut again here had, put back by ↶. */
    private final PictureSwaps swaps;
    /** The cut ◉ Watch watched and the frames it kept, shown in the form until the cuts are saved or dropped. */
    private CutLayer.Drawn watchedCut;
    private FrameWatch.Watched watchedFrames;
    /** What the watch under way says on the line; null while none runs. */
    private String watching;
    /** Moved on by each start and end of cutting: a watch that ends in another cutting session asks nothing. */
    private int cutting;

    /**
     * The question on the line: what the game calls the screen {@code constant} a try opened, named so far for the
     * button that opened it; null for the map's first screen, not on the map yet. {@code name} keeps what is typed
     * while the line is drawn again.
     */
    private record Naming(String constant, TextField name) {}

    /**
     * Runs {@code work}, said as {@code doing}, off the FX thread, the map read again once it wrote it; false when it
     * did not start, a try or a walk running.
     */
    @FunctionalInterface
    interface Work {
        boolean run(String doing, String screen, Supplier<String> work);
    }

    /** How long after ❄ Freeze the game is taken to show the frame still: a cut is watched still only until then. */
    private static final long WATCHED_MS = 60_000;
    /** How many times ❄ Freeze reads the tree and a frame again while the screen moves between them. */
    private static final int TREE_READS = 3;

    /**
     * @param done   what an action answered, said on the panel
     * @param select picks a screen on the map
     * @param lit    the screen the game shows, lit on the graph and in the outline; null for none
     * @param work   runs a save of the cuts
     * @param scrolls told the screen the user, playing, says holds a list that scrolls
     */
    LiveBoard(StudioServices services, GameView board, ScreenHands hands, Supplier<ScreenGraph> graph,
              Consumer<String> done, Consumer<String> select, Consumer<String> lit, Work work,
              Consumer<String> scrolls) {
        this(services, board, hands, graph, BoardReads.of(services), done, select, lit, work, scrolls);
    }

    /** As the other, {@code game} reading what the board shows. */
    LiveBoard(StudioServices services, GameView board, ScreenHands hands, Supplier<ScreenGraph> graph,
              BoardReads game, Consumer<String> done, Consumer<String> select, Consumer<String> lit, Work work,
              Consumer<String> scrolls) {
        this.game = game;
        this.work = work;
        this.services = services;
        this.board = board;
        this.hands = hands;
        this.graph = graph;
        this.done = done;
        this.select = select;
        this.lit = lit;
        swaps = PictureSwaps.of(services);
        elementList = new ElementList(services, graph, elementLayer::outline, this::saveElements);
        frozenStack.setAlignment(Pos.TOP_LEFT);
        frozenStack.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        freeze.setTooltip(new Tooltip(MapGuide.FREEZE));
        freeze.setOnAction(e -> freeze());
        Button launch = QuickLaunch.button(services, (ok, message) -> done.accept(message));
        // Missed frames moved to the map's ⋯ menu (2026-11-09): the panel's bar keeps what the game is seen by.
        played = new PlayBoard(board, () -> PlayGame.of(services), done, lit, is -> {
            play.setDisable(is);
            board.offersSmaller(!is);
            playing.accept(is);
        }, scrolls, new PlayShots(PlayShots.defaultFolder(), services.projectDir() == null ? ""
                : services.projectDir().getFileName().toString()));
        play.setTooltip(new Tooltip(MapGuide.PLAY));
        play.setOnAction(e -> play());
        for (Button each : List.of(play, freeze, launch)) each.setMinWidth(Region.USE_PREF_SIZE);
        controls = List.of(play, freeze, launch);
        board.onSmaller(this::putAside);
        frozenView.setPreserveRatio(true);
    }

    /** ▶ Play, ❄ Freeze and ▶ Launch, for the panel's bar: they are there whatever it shows. */
    List<Node> controls() {
        return controls;
    }

    /** Whether the game is played now, or looked for to be played. */
    boolean isPlaying() {
        return played.isPlaying();
    }

    /** Plays the game on the board, unless a frame being cut would be lost. */
    void play() {
        if (services.projectDir() == null) {
            done.accept("No project is open.");
            return;
        }
        if (refusesNew("▶ Play")) return;
        if (!free.getAsBoolean()) {
            done.accept("A try or a walk is running: ▶ Play once it ends.");
            return;
        }
        if (frozen != null) unfreeze();
        dropGrab();
        played.start();
    }

    /** {@code free} says whether nothing else has the game, asked at each ▶ Play. */
    void playWhen(BooleanSupplier free) {
        this.free = free;
    }

    /** {@code playing} told when playing starts and stops. */
    void onPlaying(Consumer<Boolean> playing) {
        this.playing = playing;
    }

    /** The screen of the map the game played is at or was last; empty when it is not played. */
    Optional<String> playedOn() {
        return played.on();
    }

    /** Stops playing, {@code why} said: something else takes the game. */
    void stopPlaying(String why) {
        played.stop(why);
    }

    /** The Screen tab was left: nothing is lit, and the game is played no more. A frozen frame stays. */
    void pause() {
        played.stop(null);
        dropGrab();
        lit.accept(null);
    }

    /** The window or the project closed: a grab under way is dropped. */
    void close() {
        pause();
    }

    /** A ❄ Freeze grab under way, and its screen read, are dropped when they end: the board moved on. */
    private void dropGrab() {
        grabs++;
        freeze.setDisable(false);
        if (!waiting) return;
        waiting = false;
        board.cover(null, false);
    }

    /**
     * One frame of {@code look}, the game as the look tools read it; empty when none came or the read failed. One
     * grab only: ❄ Freeze reads the game once, where ● Live read it sixty times a second.
     */
    static Optional<BufferedImage> grabOne(Supplier<Optional<BufferedImage>> look) {
        try {
            return look.get();
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    private Node drawFrozen(double width) {
        frozenView.setFitWidth(width);
        cutter.redraw();
        elementLayer.redraw();
        return frozenStack;
    }

    /**
     * {@code constant} is the screen picked now (null: none). A frame of another screen is put away, so a screen never
     * shows another's picture; one holding cuts or ticked rows is kept aside, and shown again with its own screen.
     */
    void picked(String constant) {
        if (Objects.equals(constant, pickedScreen)) return;
        pickedScreen = constant;
        if (frozen == null || constant == null) return;
        boolean its = !frozenRead || constant.equals(owner()) || frozenOn == null && owesMarker(constant);
        if (its || holdsWork()) {
            showLine();
            board.aside(!its);
            return;
        }
        if (cutter.isOn()) endCut();
        unfreeze();
    }

    /** The screen the frame is of: the one its cuts are for, else the one it shows, else the one it was frozen at. */
    private String owner() {
        if (cutter.isOn() && cutScreen != null) return cutScreen;
        return frozenOn != null ? frozenOn : frozenBeside;
    }

    /** The frame makes room for the screen picked, kept as it is; ✂ with nothing drawn yet ends. */
    void putAside() {
        if (frozen == null) {
            dropGrab();
            return;
        }
        if (cutter.isOn() && !holdsWork()) endCut();
        board.aside(true);
    }

    /** The frame kept aside shown again, its own screen picked with it. */
    void back() {
        if (!board.isAside()) return;
        String its = owner();
        board.aside(false);
        if (its != null && !its.equals(pickedScreen) && graph.get().screens().containsKey(its)) select.accept(its);
    }

    /** Whether Esc, pressed on {@code target}, is the cut's own: it lets go of a shape begun or a cut picked. */
    boolean takesEsc(EventTarget target) {
        if (!cutter.isOn() || cutter.corners() == 0 && !cutter.hasPicked()) return false;
        for (Node at = target instanceof Node node ? node : null; at != null; at = at.getParent()) {
            if (at == cutter.node()) return true;
        }
        return false;
    }

    /** What is kept aside, in words; empty while nothing is. */
    Optional<String> kept() {
        if (!board.isAside()) return Optional.empty();
        String its = owner();
        ScreenGraph map = graph.get();
        String of = its != null && map.screens().containsKey(its) ? " of " + map.shown(its) : "";
        return Optional.of(isCutting() ? "The picture" + of + " you were cutting is kept, with what you drew."
                : elementList.hasUnsaved() ? "The picture" + of + " is kept, with the rows you ticked."
                : "The frozen picture" + of + " is kept.");
    }

    /** A screen took another constant: the frame is still that screen's. */
    void renamed(Renamed renamed) {
        pickedScreen = renamed.now(pickedScreen);
        frozenOn = renamed.now(frozenOn);
        frozenBeside = renamed.now(frozenBeside);
        cutScreen = renamed.now(cutScreen);
    }

    /** Whether the frame holds what the user made on it and has not saved: cuts, a shape begun, a watch, ticked rows. */
    private boolean holdsWork() {
        return !cutter.cuts().isEmpty() || cutter.corners() > 0 || watching != null || elementList.hasUnsaved();
    }

    /** Whether {@code constant} is a screen of the map that nothing tells yet, so no frame can be read as it. */
    private boolean owesMarker(String constant) {
        MapScreen screen = constant == null ? null : graph.get().screens().get(constant);
        return screen != null && !screen.hasMarker();
    }

    /** The frozen frame's screen by name, with the windows over it, unless the user said since that it is another. */
    private String on(ScreenGraph map) {
        return frozenShown.top().filter(frozenOn::equals).isPresent() ? ScreenCards.where(map, frozenShown)
                : map.shown(frozenOn);
    }

    /** What the line over the frame says: the frozen frame's screen and what may be done with it. */
    private void showLine() {
        ScreenGraph map = graph.get();
        List<Node> said = new ArrayList<>();
        if (frozen != null) {
            if (naming != null && !cutter.isOn()) {
                board.line(nameLine());
                return;
            }
            // The picked screen owing its marker is told by nothing yet: the frame is likely it, and no other screen.
            boolean likely = frozenRead && frozenOn == null && owesMarker(pickedScreen);
            String shows = !frozenRead ? "reading which screen it is…" : frozenOn != null ? on(map)
                    : likely ? "a screen with no marker yet" : "no screen of the map";
            said.add(new Label("❄ Frozen, " + frozen.getWidth() + "×" + frozen.getHeight() + ": " + shows));
            if (cutter.isOn()) {
                said.addAll(cutTools());
                board.line(said.toArray(Node[]::new));
                return;
            }
            // A frame of no screen is named first: its cuts then go to the screen just made.
            if (frozenRead && frozenOn == null) {
                String owing = pickedScreen;
                Button first = likely ? button("This is " + map.shown(owing) + ": cut its marker", MapGuide.CUT_MARKER,
                        () -> cut(owing, true)) : button("New screen…", MapGuide.NEW_FROM_FROZEN, this::newScreen);
                first.getStyleClass().add("screen-panel-primary");
                said.add(first);
                if (likely) said.add(button("Another, new screen…", MapGuide.NEW_FROM_FROZEN, this::newScreen));
                else said.add(hint("name it first, then cut its marker"));
            }
            said.add(button("✂ Cut", MapGuide.CUT_FROZEN, () -> beginCut(frozenOn, CutForm.Kind.BUTTON)));
            if (frozenRead && frozenOn != null) {
                said.add(button("Retake " + map.shown(frozenOn) + "'s shot", MapGuide.RETAKE_FROZEN, this::retake));
                said.add(button("New screen from here…", MapGuide.NEW_FROM_FROZEN, this::newScreen));
            }
            said.add(button("❄ Again", "Grab the game's frame now in place of this one", this::freeze));
            said.add(button("✕", "Close the frame: back to the screen's own page", this::unfreeze));
        }
        board.line(said.toArray(Node[]::new));
    }

    // --- naming ---

    /** Asks the name of the frame's screen, {@code constant} (null: the map's first), {@code offered} until its title is read. */
    private void askName(String constant, String offered) {
        TextField name = new TextField(offered);
        name.setPromptText("its name, as the game shows it");
        name.setPrefColumnCount(18);
        name.setOnAction(e -> named());
        Naming asked = new Naming(constant, name);
        naming = asked;
        BufferedImage image = frozen;
        CutForm.WORDS.execute(() -> {
            Optional<String> title;
            try {
                title = game.title(image);
            } catch (RuntimeException | LinkageError unread) {
                return;    // no title to offer: the name offered stays, the user's to change
            }
            title.ifPresent(read -> Platform.runLater(() -> {
                if (naming != asked || !name.getText().equals(offered)) return;
                name.setText(read);
                name.selectAll();
            }));
        });
        showLine();
        name.requestFocus();
        name.selectAll();
    }

    private Node[] nameLine() {
        Button ok = button("✓ Name it, then cut its marker", MapGuide.NAME_SCREEN, this::named);
        ok.getStyleClass().add("screen-panel-primary");
        return new Node[] {new Label(naming.constant() == null ? "❄ The map's first screen: what does the game call it?"
                : "A new screen opened: what does the game call it?"), naming.name(), ok,
                button("❄ Again", "Grab the game's frame now in place of this one", this::freeze),
                button("✕", "Close the frame: back to the screen's own page", this::unfreeze)};
    }

    /** The name typed given to the frame's screen, put on the map when it is its first; then its marker's cut. */
    private void named() {
        Naming asked = naming;
        BufferedImage image = frozen;
        if (asked == null || image == null) return;
        String typed = asked.name().getText().strip();
        String was = asked.constant();
        if (typed.isEmpty()) {
            done.accept("Give it a name, as the game shows it.");
            return;
        }
        if (was != null && typed.equals(graph.get().shown(was))) {
            beginCut(was, CutForm.Kind.MARKER);
            return;
        }
        String answer = was == null ? ScreenEdits.newStartScreen(services, typed)
                : ScreenEdits.rename(services, was, typed);
        String now = AnswerLine.refused(answer) ? null
                : ScreenDesk.find(ScreenDesk.read(services), typed).orElse(null);
        // Before the map is read again: the frame is of the screen by its new name, so it stays.
        if (now != null) frozenOn = now;
        done.accept(answer);
        if (now == null || frozen != image) return;
        if (was == null) cutNew(now, image);
        else beginCut(now, CutForm.Kind.MARKER);
    }

    // --- frozen ---

    /** Whether a new frame would drop the cuts drawn on this one, the watch and the form with them. */
    private boolean isCutting() {
        return cutter.isOn() || watching != null;
    }

    /** Whether the game's picture kept, shown or aside, holds what a new one would drop: said, {@code then} next. */
    private boolean refusesNew(String then) {
        if (board.isAside() && holdsWork()) {
            done.accept(kept().orElseThrow() + " Go back to it, save or close it first, then " + then + ".");
            return true;
        }
        if (!isCutting()) return false;
        done.accept("Cutting on this frame: ✓ Save or ✕ Stop cutting first, then " + then + ".");
        return true;
    }

    /** ❄ Freeze: one frame of the game grabbed off the FX thread, then frozen on the board. */
    void freeze() {
        if (services.projectDir() == null) {
            done.accept("No project is open.");
            return;
        }
        if (refusesNew("❄ Freeze again")) return;
        boolean wasPlayed = played.isPlaying();
        played.stop(null);
        if (wasPlayed) {
            waiting = true;
            board.cover(width -> new Label("Taking a picture of the game…"), false);
        }
        // Read where the project's capture is now: the device may have changed since the last grab.
        context = new PanelContext(services, CaptureValue.current(services));
        PanelContext reads = context;
        long mine = ++grabs;
        // What an action on the frame before answered, a refusal in red, says nothing of this one.
        board.say("", null);
        freeze.setDisable(true);
        Async.load("board-freeze", () -> grabOne(() -> game.look(reads)), got -> {
            if (mine != grabs) return;
            if (got.isEmpty()) {
                dropGrab();
                done.accept("Nothing to freeze: no frame came from the game. ▶ Launch starts it.");
                return;
            }
            frozeNow(got.get(), reads);
        }, why -> {
            if (mine != grabs) return;
            dropGrab();
            done.accept(failed(why));
        });
    }

    /** {@code image}, just grabbed off {@code reads}, frozen; its screen and the app's tree read with it. */
    private void frozeNow(BufferedImage image, PanelContext reads) {
        frozen(image, null, false, true);
        elementList.reading();
        board.side(elementList.node());
        Async.load("board-frozen", () -> readFrame(reads, image), read -> frameRead(image, read),
                why -> frameRead(image, new FrameRead(new Settled(image, null, true, null), List.of(), Shown.NONE,
                        false, failed(why))));
    }

    /** What was read of a frozen frame; {@code failure} says what of it could not be, null when all was. */
    private record FrameRead(Settled settled, List<Row> rows, Shown shown, boolean treeless, String failure) {

        /** The screen in front, whose cuts the frame's are: the uppermost window, else the page; null for none. */
        String shows() {
            return shown.top().orElse(null);
        }
    }

    /** {@code image}'s tree and its screen. Off the FX thread. */
    private FrameRead readFrame(PanelContext reads, BufferedImage image) {
        Settled settled = settle(reads, image);
        List<Row> rows = settled.tree() == null ? List.of() : rowsOf(settled.tree());
        boolean treeless = settled.tree() == null && !game.readsTree(reads);
        try {
            return new FrameRead(settled, rows, game.shown(reads, settled.image()), treeless,
                    settled.failure());
        } catch (RuntimeException unread) {
            return new FrameRead(settled, rows, Shown.NONE, treeless, unreadScreen(unread));
        }
    }

    /** {@code read} of {@code image} shown, unless the board moved on from it. */
    private void frameRead(BufferedImage image, FrameRead read) {
        if (frozen != image) return;
        Settled settled = read.settled();
        // The frame the tree was read with, unless a cut is drawn on the one shown: the list then says so.
        boolean moved = !settled.sure();
        if (settled.image() != image) {
            if (cutter.cuts().isEmpty() && !cutter.isOn()) {
                frozen = settled.image();
                frozenView.setImage(ScreenCapture.toFxImage(frozen));
                cutter.reset(frozen.getWidth(), frozen.getHeight());
            } else {
                moved = true;
            }
        }
        // A screen the user said it is meanwhile, one no marker tells yet, stands.
        if (read.shows() != null) frozenOn = read.shows();
        frozenShown = read.shown();
        frozenRead = true;
        frozenTree = settled.tree();
        frozenTreeFrame = settled.image();
        if (frozenTree == null) {
            // A game window gives no tree, ever: no list beside the board, which has its whole width.
            if (read.treeless()) board.side(null);
            else elementList.none(ElementRows.UNREAD);
            elementLayer.clear();
        } else {
            elementList.show(read.rows(), read.shows(), moved);
            elementLayer.show(frozenTree, read.rows(), frozen.getWidth());
            elementLayer.setOn(!cutter.isOn());
        }
        lit.accept(read.shows());
        showLine();
        if (read.shows() == null && !cutter.isOn() && ScreenCards.noScreenYet(graph.get())) askName(null, "");
        // The screen picked is the one the frame shows: what is cut on it goes there.
        String its = owner();
        if (read.shows() != null && !board.isAside() && !its.equals(pickedScreen)) select.accept(its);
        if (read.failure() != null) done.accept(read.failure());
    }

    private static String failed(String why) {
        return "It failed: " + why;
    }

    private static String unreadScreen(RuntimeException unread) {
        return failed("which screen the frame shows could not be read, " + why(unread));
    }

    private static String why(RuntimeException failure) {
        return Objects.requireNonNullElse(failure.getMessage(), failure.toString());
    }

    /**
     * A frame and the tree read with it; {@code sure} when the screen did not move while it was read. {@code failure}
     * says why the game could not be looked at again after the tree; null when it was.
     */
    private record Settled(BufferedImage image, UiTree tree, boolean sure, String failure) {}

    /**
     * The tree read after {@code shown}, and a frame read after it: the same frame again, the tree is {@code shown}'s;
     * else read again off the later frame, {@link #TREE_READS} times at most, then not sure. A null tree when the
     * target gives none. Off the FX thread.
     */
    private Settled settle(PanelContext reads, BufferedImage shown) {
        BufferedImage frame = shown;
        // The last tree read and the frame before it: a later read that fails keeps them, not sure.
        Settled last = null;
        for (int i = 0; i < TREE_READS; i++) {
            UiTree tree;
            try {
                tree = game.tree(reads).orElse(null);
            } catch (RuntimeException unread) {
                tree = null;
            }
            if (tree == null) return last != null ? last : new Settled(frame, null, true, null);
            Optional<BufferedImage> after;
            try {
                after = game.look(reads);
            } catch (RuntimeException unread) {
                return new Settled(frame, tree, false, failed("the game could not be read again, " + why(unread)));
            }
            if (after.isEmpty() || !FrameChange.changed(frame, after.get())) {
                return new Settled(frame, tree, true, null);
            }
            last = new Settled(frame, tree, false, null);
            frame = after.get();
        }
        return last;
    }

    /** {@code tree}'s rows; none when naming them failed. Off the FX thread: it names every node. */
    private static List<Row> rowsOf(UiTree tree) {
        try {
            return ElementRows.of(tree);
        } catch (RuntimeException unnamed) {
            return List.of();
        }
    }

    /** A row clicked on the frame: picked in the list. */
    private void pickedOnFrame(Row row) {
        elementList.pick(row);
    }

    /** The frozen frame's elements dropped: a new frame, or none. */
    private void forgetElements() {
        frozenTree = null;
        frozenTreeFrame = null;
        elementLayer.clear();
        elementList.clear();
        board.side(null);
    }

    /** The rows ticked saved on {@code screen} (null: none) as {@code picks} say, off the FX thread. */
    private void saveElements(String screen, List<Pick> picks) {
        UiTree tree = frozenTree;
        BufferedImage image = frozenTreeFrame;
        if (tree == null || image == null || picks.isEmpty()) return;
        PanelContext reads = context();
        ScreenGraph map = graph.get();
        String where = screen == null ? "" : " on " + (map.screens().containsKey(screen) ? map.shown(screen) : screen);
        boolean started = work.run("Saving " + (picks.size() == 1 ? "an element" : picks.size() + " elements") + where
                + "…", screen, () -> {
            String said = ElementSaves.save(reads, screen, tree, image, picks);
            if (!AnswerLine.refused(said)) {
                Platform.runLater(() -> elementList.saved(picks.stream().map(Pick::row).toList()));
            }
            return said;
        });
        if (!started) done.accept("A try or a walk is running: the ticks are kept; ✓ Save again once it ends.");
    }

    /**
     * Shows {@code image} frozen, as showing {@code shows} once {@code read}, {@code watched} when the game still shows
     * it; a ❄ Freeze grab still under way is dropped.
     */
    private void frozen(BufferedImage image, String shows, boolean read, boolean watched) {
        waiting = false;
        dropGrab();
        frozen = image;
        naming = null;
        frozenOn = shows;
        frozenBeside = pickedScreen;
        frozenShown = Shown.NONE;
        frozenRead = read;
        frozenWatched = watched;
        frozenAtMs = System.currentTimeMillis();
        frozenView.setImage(ScreenCapture.toFxImage(image));
        cutter.reset(image.getWidth(), image.getHeight());
        forgetElements();
        board.holdStill(false);
        lit.accept(shows);
        board.cover(this::drawFrozen, false);
        showLine();
    }

    /** Closes the frozen frame: the screen picked is shown again. */
    private void unfreeze() {
        dropGrab();
        frozen = null;
        naming = null;
        frozenOn = null;
        frozenView.setImage(null);
        cutter.reset(0, 0);
        forgetElements();
        board.holdStill(false);
        lit.accept(null);
        board.cover(null, false);
        showLine();
    }

    private void retake() {
        String constant = frozenOn;
        BufferedImage image = frozen;
        PanelContext reads = context();
        Async.load("live-retake", () -> ScreenEdits.retakeShot(reads, constant, image), done,
                why -> done.accept(failed(why)));
    }

    /**
     * A new screen of the frozen frame: under the screen it shows (a panel opened over it), else on its own; its shot
     * is this frame, and cutting starts on it, its marker first.
     */
    private void newScreen() {
        // The same freeze, by its time: ❄ Freeze may swap the frame for the one its tree was read with meanwhile.
        long at = frozenAtMs;
        hands.newScreen(frozenOn, null, false, name -> ScreenDesk.find(ScreenDesk.read(services), name)
                .ifPresent(made -> {
                    if (frozen != null && frozenAtMs == at) cutNew(made, frozen);
                    else keepShot(made, frozen);
                }));
    }

    /** Starts the marker cut of {@code made}, just put on the map, on the frame that shows it, {@code image}: its shot. */
    private void cutNew(String made, BufferedImage image) {
        frozenOn = made;
        frozenRead = true;
        elementList.named(made);
        lit.accept(made);
        beginCut(made, CutForm.Kind.MARKER);
        keepShot(made, image);
    }

    private void keepShot(String made, BufferedImage image) {
        Async.load("live-shot", () -> {
            ScreenDesk.keepShot(services, made, image);
            return made;
        }, select, why -> {
            select.accept(made);
            done.accept(failed("its shot was not kept, " + why));
        });
    }

    /** The frames the latest run saved when a wait timed out; empty when none did. */
    List<Path> missedFrames() {
        Path project = services.projectDir();
        return project == null ? List.of() : MissFrames.latest(project);
    }

    /**
     * {@code file}, a missed frame, opened frozen on the board; {@code shows} is told first the screen it shows (null:
     * none of the map's), so the window picks it and brings the Screen tab to the front.
     */
    void openMissed(Path file, Consumer<String> shows) {
        if (refusesMissed(shows)) return;
        PanelContext reads = context();
        Async.load("live-missed", () -> readMissed(reads, file), missed -> {
            // Cutting may have begun while it was read.
            if (refusesMissed(shows)) return;
            shows.accept(missed.shows());
            if (missed.image() != null) played.stop(null);
            if (missed.image() != null) frozen(missed.image(), missed.shows(), true, false);
            if (missed.failure() != null) done.accept(missed.failure());
        }, why -> {
            shows.accept(null);
            done.accept(failed(why));
        });
    }

    /** Whether a cut under way keeps the frame there is: the Screen tab is brought to the front and says so. */
    private boolean refusesMissed(Consumer<String> shows) {
        if (!refusesNew("open the missed frame again")) return false;
        shows.accept(null);
        return true;
    }

    /** A missed frame ({@code image}, null: not readable), its screen, and what could not be read (null: all was). */
    private record Missed(BufferedImage image, String shows, String failure) {}

    /** {@code file} and the screen it shows. Off the FX thread. */
    private Missed readMissed(PanelContext reads, Path file) {
        BufferedImage image;
        try {
            image = ImageIO.read(file.toFile());
        } catch (IOException unreadable) {
            image = null;
        }
        if (image == null) return new Missed(null, null, file.getFileName() + " could not be read.");
        try {
            return new Missed(image, game.shown(reads, image).top().orElse(null), null);
        } catch (RuntimeException unread) {
            return new Missed(image, null, unreadScreen(unread));
        }
    }

    // --- cutting on the frozen frame ---

    /**
     * ✂ from the panel, for {@code screen}: cuts on the frame frozen of it, else on the screen's shot; {@code marker}
     * when the first cut is its marker. Another screen's frame is put away, unless it holds cuts or ticked rows; the
     * one kept aside of {@code screen} itself is shown again.
     */
    void cut(String screen, boolean marker) {
        if (onAFrameOf(screen)) beginCut(screen, marker ? CutForm.Kind.MARKER : CutForm.Kind.BUTTON);
    }

    /** Cuts the bot's picture {@code picture} again, on a frame of {@code screen} as {@link #cut} finds one. */
    void cutAgain(String screen, String picture) {
        if (holdsWork()) {
            done.accept("What is drawn or ticked on the picture kept comes first: ✓ Save it or ✕ Stop cutting, then "
                    + "cut " + picture + " again.");
            return;
        }
        if (!onAFrameOf(screen)) return;
        beginCut(screen, CutForm.Kind.RECUT);
        recut = picture;
        showLine();
    }

    /** Whether the board now holds a frame of {@code screen} to cut on: the one frozen, else its kept picture. */
    private boolean onAFrameOf(String screen) {
        String its = holdsWork() ? owner() : frozenOn;
        if (frozen != null && its != null && !its.equals(screen)) {
            if (holdsWork()) {
                done.accept("What is drawn or ticked on the picture kept is " + graph.get().shown(its)
                        + "'s: ✓ Save it or ✕ Stop cutting first, then cut " + graph.get().shown(screen) + ".");
                return false;
            }
            if (cutter.isOn()) endCut();
            unfreeze();
        }
        // The user says which screen it is: nothing else can, its marker not cut yet.
        if (frozen != null && frozenOn == null && owesMarker(screen)) {
            frozenOn = screen;
            lit.accept(screen);
        }
        if (frozen == null) {
            Optional<BufferedImage> shot = shot(screen);
            if (shot.isEmpty()) {
                String then = "❄ Freeze while the game shows " + graph.get().shown(screen) + ", then ✂ Cut.";
                done.accept(game.shot(screen).isPresent()
                        ? "The picture kept of " + graph.get().shown(screen) + " is its whole page, taller than what "
                        + "the bot sees at once: a cut on it would be in the wrong place. " + then
                        : "Nothing to cut on yet: " + then + " Or cut over the game window (▾).");
                return false;
            }
            frozen(shot.get(), screen, true, false);
        }
        return true;
    }

    /**
     * Starts the marker cut of {@code opened}, a screen a try opened, on the shot the try took: a frame frozen before
     * shows the screen the try began on. Its name is asked first unless {@code named}, the user having typed it for
     * the try: it is called as the button that opened it. Answers why it did not start, the frame left as it is: it holds cuts or ticked
     * rows, or the try took no shot; empty when it did.
     */
    Optional<String> cutOpened(String opened, boolean named) {
        String name = graph.get().shown(opened);
        String then = " first, then ✕ close the frame and ✂ Cut the marker of " + name + ".";
        if (isCutting()) {
            return Optional.of(name + " is open, and the cuts drawn before are kept: ✓ Save or ✕ Stop cutting" + then);
        }
        if (elementList.hasUnsaved()) {
            return Optional.of(name + " is open, and the rows ticked before are kept: ✓ Save them" + then);
        }
        Optional<BufferedImage> shot = shot(opened);
        if (shot.isEmpty()) {
            return Optional.of(name + " has no shot to cut its marker on: ❄ Freeze while the game shows it, then ✂ Cut.");
        }
        frozen(shot.get(), opened, true, false);
        if (named) beginCut(opened, CutForm.Kind.MARKER);
        else askName(opened, name);
        return Optional.empty();
    }

    /** {@code constant}'s shot to cut on, lossless; empty when it has none, or a website's whole page. */
    private Optional<BufferedImage> shot(String constant) {
        return constant == null || !graph.get().screens().containsKey(constant) ? Optional.empty()
                : game.shot(constant).filter(shot -> !isWholePage(constant, shot));
    }

    /** Whether {@code shot} is more of a website's page than the bot sees at once: a place on it is none on screen. */
    private boolean isWholePage(String constant, BufferedImage shot) {
        return graph.get().screens().get(constant).setup().route() != null
                && ScreenSize.read(services).filter(size -> shot.getHeight() <= size.height()).isEmpty();
    }

    /** A step of the bot's history was made, undone or redone: a picture cut again gets back the image its cut had. */
    boolean historyChanged() {
        return swaps.follow(done);
    }

    private void beginCut(String screen, CutForm.Kind first) {
        cutting++;
        naming = null;
        cutScreen = screen;
        cutFirst = first;
        recut = null;
        cutter.setOn(true);
        board.aside(false);
        elementLayer.setOn(false);
        board.holdStill(true);
        showLine();
    }

    private void endCut() {
        cutting++;
        watchedCut = null;
        watchedFrames = null;
        cutter.clear();
        cutter.setOn(false);
        elementLayer.setOn(true);
        board.holdStill(false);
        showLine();
    }

    /** The line while cutting: the shape, ▨ the part skipped, undo, save and stop. */
    private List<Node> cutTools() {
        ToggleGroup shapes = new ToggleGroup();
        List<Node> tools = new ArrayList<>();
        for (CutShape shape : CutShape.values()) {
            ToggleButton one = new ToggleButton(switch (shape) {
                case RECT -> "▢";
                case ELLIPSE -> "⬭";
                case POLYGON -> "✎";
            });
            one.setTooltip(new Tooltip(switch (shape) {
                case RECT -> "A box: drag it";
                case ELLIPSE -> "An oval, transparent outside: drag its box (Shift: a circle)";
                case POLYGON -> "A free shape, transparent outside: click each corner; a click on the first corner, a "
                        + "double-click, Enter or ✓ Close shape closes it, Backspace drops a corner";
            }));
            one.setToggleGroup(shapes);
            one.setSelected(cutter.shape() == shape);
            one.setOnAction(e -> {
                one.setSelected(true);
                cutter.setShape(shape);
            });
            tools.add(one);
        }
        ToggleButton ignore = new ToggleButton("▨ Skip a part");
        ignore.setTooltip(new Tooltip(MapGuide.CUT_IGNORE));
        ignore.setSelected(cutter.ignoring());
        ignore.setOnAction(e -> cutter.setIgnoring(ignore.isSelected()));
        tools.add(ignore);
        if (cutter.corners() > 0) {
            Button close = button("✓ Close shape", "Ends the free shape at its last corner (Enter)",
                    cutter::closeShape);
            close.setDisable(cutter.corners() < 3);
            tools.add(close);
            tools.add(hint(cutter.corners() < 3 ? "click its corners: at least 3"
                    : "click the first corner, or double-click, to close it"));
        } else if (cutter.hasPicked()) {
            tools.add(button("✕ Take it off", "Takes the picked cut off (Delete)", cutter::removePicked));
            tools.add(hint("drag it to move it, its corners to resize it"));
        } else if (!cutter.cuts().isEmpty()) {
            tools.add(hint(cutter.shape() == CutShape.POLYGON ? "click a cut's number to pick it"
                    : "click a cut to pick it"));
        } else if (cutter.shape() != CutShape.POLYGON) {
            tools.add(hint(recut != null ? "drag a box round " + recut + ", then ✓ Save"
                    : cutFirst == CutForm.Kind.MARKER ? "drag a box round something only this screen shows, its title "
                    + "for one" : "drag a box round each button, then ✓ Save"));
        }
        int drawn = cutter.cuts().size();
        Button watch = button(watching != null ? watching : "◉ Watch", MapGuide.CUT_WATCH, this::watchCut);
        watch.setDisable(watchTarget() == null || watching != null);
        Button undo = button("↶", "Take back the last cut", cutter::undo);
        undo.setDisable(drawn == 0 || watching != null);
        Button save = button(drawn <= 1 ? "✓ Save it…" : "✓ Save " + drawn + "…", MapGuide.CUT_SAVE, this::askCuts);
        save.setDisable(drawn == 0 || watching != null);
        save.setDefaultButton(false);
        tools.add(watch);
        tools.add(undo);
        tools.add(save);
        tools.add(button("✕ Stop cutting", "The cuts not saved are dropped", this::endCut));
        return tools;
    }

    /** The cut ◉ Watch watches: the one picked, else the only one drawn; null when neither. */
    private CutLayer.Drawn watchTarget() {
        if (cutter.picked() != null) return cutter.picked();
        List<CutLayer.Drawn> drawn = cutter.cuts();
        return drawn.size() == 1 ? drawn.getFirst() : null;
    }

    /**
     * ◉ Watch: the cut watched on the live game until its loop repeats, off the FX thread, the line saying how far it
     * is; then the form, its frames shown to tick.
     */
    private void watchCut() {
        CutLayer.Drawn target = watchTarget();
        BufferedImage image = frozen;
        if (target == null || image == null || watching != null) return;
        PanelContext reads = context();
        int session = cutting;
        watching = "Watching…";
        showLine();
        long[] saidAt = {0};
        Async.load("cut-watch", () -> game.watch(reads, target, image, List.of(), progress -> {
            // The line said five times a second, not at each grab.
            long now = System.nanoTime();
            if (now - saidAt[0] < 200_000_000L) return;
            saidAt[0] = now;
            String line = String.format(Locale.ROOT, "Watching… %.1f s, %d grabs, %d frames",
                    progress.watched().toMillis() / 1000.0, progress.grabs(), progress.frames());
            Platform.runLater(() -> {
                if (watching == null) return;
                watching = line;
                showLine();
            });
        }), watch -> watched(session, target, image, watch),
                why -> watched(session, target, image, new BoardCuts.Watch(null, failed(why))));
    }

    /** ◉ Watch of {@code target} on {@code image} ended in {@code watch}: the form, unless {@code session} ended too. */
    private void watched(int session, CutLayer.Drawn target, BufferedImage image, BoardCuts.Watch watch) {
        watching = null;
        showLine();
        // Stopped cutting, or the frame closed, while it watched: nothing to ask.
        if (session != cutting || !cutter.isOn() || frozen != image) return;
        if (watch.refusal() != null) {
            done.accept(watch.refusal());
            return;
        }
        watchedCut = target;
        watchedFrames = watch.watched();
        askCuts();
    }

    /** Asks what the cuts are, then saves them as the tools do, off the FX thread. */
    private void askCuts() {
        List<CutLayer.Drawn> drawn = cutter.cuts();
        BufferedImage image = frozen;
        if (drawn.isEmpty() || image == null) return;
        String shows = cutScreen != null ? cutScreen : frozenOn;
        int at = watchedCut == null ? -1 : drawn.indexOf(watchedCut);
        if (watchedCut != null && at < 0) {
            // Its frames are of the box as it was watched: moved, resized or taken off, they are no longer its.
            watchedCut = null;
            watchedFrames = null;
            done.accept("The cut watched was moved or taken off: its frames are dropped; ◉ Watch it again.");
        }
        CutLayer.Drawn target = watchedCut;
        PanelContext watches = context();
        CutForm.Watching form = at < 0 ? null : new CutForm.Watching(at, watchedFrames,
                kept -> game.watch(watches, target, image, kept, progress -> {}),
                grown -> {
                    if (target.equals(watchedCut)) watchedFrames = grown;
                });
        CutForm.ask(services, graph.get(), image, drawn, shows, cutFirst, recut, form, answer -> {
            PanelContext reads = context();
            List<String> again = answer.cuts().stream().map(BoardCuts.Cut::as)
                    .flatMap(as -> as instanceof BoardCuts.Recut one ? Stream.of(one.picture()) : Stream.empty())
                    .distinct().toList();
            // Frozen a while ago, the game may show something else by now: the frame is then not watched.
            boolean watched = frozenWatched && System.currentTimeMillis() - frozenAtMs < WATCHED_MS;
            ScreenGraph map = graph.get();
            String where = answer.screen() == null ? "" : " on " + (map.screens().containsKey(answer.screen())
                    ? map.shown(answer.screen()) : answer.screen());
            boolean started = work.run("Saving " + answer.cuts().size() + (answer.cuts().size() == 1 ? " cut" : " cuts")
                    + where + "…", answer.screen(), () -> {
                FxCall.call(() -> {
                    again.forEach(swaps::before);
                    return null;
                });
                BoardCuts.Saved saved = BoardCuts.save(reads, answer.screen(), answer.tags(), answer.cuts(), image,
                        watched);
                List<String> stays = FxCall.call(() -> again.stream().filter(name -> !swaps.after(name)).toList());
                // A refused cut is kept on the board, to fix and ✓ Save again; a saved one is done with.
                Platform.runLater(() -> {
                    if (saved.anyRefused()) cutter.keepOnly(drawn, saved.refused());
                    else endCut();
                });
                return saved.said() + (stays.isEmpty() ? "" : "\n" + String.join(", ", stays) + ": cut at the same "
                        + "place, so ↶ does not bring the image before back.") + (saved.anyRefused() ? "\n" + (saved.refused().size() == 1 ? "The cut refused is"
                        : "The " + saved.refused().size() + " cuts refused are") + " " + PlainAnswer.KEPT : "");
            });
            if (!started) done.accept("A try or a walk is running: the cuts are kept; ✓ Save again once it ends.");
        }, done);
    }

    private PanelContext context() {
        if (context == null) context = new PanelContext(services, CaptureValue.current(services));
        return context;
    }

    private static Label hint(String text) {
        Label hint = new Label(text);
        hint.getStyleClass().add("screen-panel-path");
        return hint;
    }

    private static Button button(String text, String tip, Runnable action) {
        Button button = new Button(text);
        if (tip != null) button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> action.run());
        return button;
    }
}
