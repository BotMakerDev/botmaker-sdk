// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.screens.MapForm.Kind;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.assist.BotStates;
import com.botmaker.sdk.plugin.assist.FxCall;
import com.botmaker.sdk.plugin.assist.Interactions;
import com.botmaker.sdk.plugin.assist.MapAudit;
import com.botmaker.sdk.plugin.assist.MapAudit.Audit;
import com.botmaker.sdk.plugin.assist.MapAudit.Spot;
import com.botmaker.sdk.plugin.assist.MapAudit.Where;
import com.botmaker.sdk.plugin.assist.RelitProposals;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.assist.ServesProposal;
import com.botmaker.sdk.plugin.assist.Versions;
import com.botmaker.sdk.plugin.map.MapGuide.Part;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.map.ShotLayers.Layer;
import com.botmaker.sdk.plugin.pictures.CaptureTemplates;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.TemplateUses;
import com.botmaker.sdk.plugin.screen.CaptureValue;
import com.botmaker.sdk.plugin.source.GamePick;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import com.botmaker.shared.Diag;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The side of 🗺 Screens: the selected screen's way from the first screen, its inputs and what each did, what the
 * notes say of it, and the actions on it, each by the assistant's own code ({@link ScreenDesk}): ▶ Try an input,
 * ✂ Cut its marker or more inputs, Go here. With no screen selected it says how to start or read the map.
 *
 * <p>Trying and going act on the game, and on the user's own desktop when the game is there: they pressed it.
 */
final class ScreenPanel {

    /** A hotkey of a key, as ＋ Hotkey… writes it. */
    private static final Ref.Of1<Key, Hotkey> HOTKEY_OF = Hotkey::of;
    private static final double ROW_THUMB = 48;
    private static final double HEAD_THUMB = 60;
    /**
     * What the picked input's editors draw (a strip's members, a grid) is the panel's width less its padding, and
     * never narrower than this.
     */
    private static final double LEAST_DRAWING = 200;
    private static final double PADDING = 14;
    /** The widest an unknown screen's small picture is drawn: three times its own width. */
    private static final double UNKNOWN_WIDTH = 216;
    private static final DateTimeFormatter MET = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final StudioServices services;
    private final ScreenCanvas canvas;
    private final Supplier<Window> owner;
    private final Runnable changed;
    private final VBox content = new VBox(12);
    private final ScrollPane root = new ScrollPane(content);
    private final Label status = new Label();
    /** The one window a picture or a screen's shot is shown in, each show replacing the last. */
    private final PictureView viewer;
    /** The ⋯ menus that edit the map by hand. */
    private final ScreenHands hands;

    private ScreenGraph graph = ScreenGraph.of(Map.of());
    /** Whether {@link #show} gave the map yet: before, the empty graph is unread, not a bot without a map. */
    private boolean read;
    private String selected;
    /** The screen shown before {@link #selected}: a way back clicked closes back to it when it opens this one. */
    private String before;
    /** What the panel last drew, so a poll that changed nothing redraws nothing. */
    private Object drawn;
    private boolean busy;
    /** The notes boxes, kept over redraws and other screens: what is being typed is not lost to a poll or a pick. */
    private final NotesEdit notesEdits = new NotesEdit();
    /** Each screen's shot as last checked ({@link MapAudit}), by constant: made off the FX thread, kept on it. */
    private final Map<String, Audit> audits = new HashMap<>();
    /** The selected screen big, in the window's Screen tab; the panel draws it as it draws itself. */
    private final ScreenBoard board = new ScreenBoard();
    /** The layers and names the board's legend was built of: a poll that changed neither keeps its ticks as they are. */
    private Object legendOf;
    /** The game live on the board, and frames frozen off it. */
    private final LiveBoard live;
    private final Runnable showBoard;
    /** What an empty map asks on the board. */
    private final GamePick which;
    /** The selected screen's part picked on the board or in the panel, its own or a group's; null for none. */
    private PartKey picked;
    /** The way between the two screens picked, shown in place of the selected one; null for one or none. */
    private WayBetween between;
    /** The screen the map lacks whose "?" card is picked, shown while no screen is; null for none. */
    private UnknownScreen unknown;
    /** What Ignore does to it; null while the host has no place to keep what is ignored. */
    private Consumer<UnknownScreen> ignore;
    /** What ⇄ and Clear do to the two screens picked. */
    private Runnable turn = () -> {};
    private Runnable clear = () -> {};
    /** Told when a run starts and stops: no walk while one plays the game. */
    private final AutoCloseable runState;
    /** The input drawn picked: a pick restyles the board's boxes and swaps the picked input's part, nothing else. */
    private PartKey pickedDrawn;
    /** Where the picked input's row and editors go in the panel drawn. */
    private final VBox pickedPart = new VBox(12);
    /** The picked input's part as built, by field, while the panel drawn stands: picking one again builds nothing. */
    private final Map<PartKey, List<Node>> pickedBuilt = new HashMap<>();
    /** When the selected screen's shot and its pictures were written, as last stated: a retake or a recut draws. */
    private Written written;
    /** Counts the shows that stated {@link #written}, and the count a poll's check was asked at. */
    private long stated;
    private long checkedAt;
    /** History steps seen: a step may move a cut in {@code Pictures.java} with no screen changed. */
    private long steps;
    /** What the reads below are of: another map, or a history step, drops them. */
    private ScreenGraph readOf;
    private long readAt;
    /** Each screen's rows read, by constant and the look picked: {@code HOME@Halloween}. */
    private final Map<String, List<Row>> rowsRead = new HashMap<>();
    /** The look picked for each screen, by constant; none: its plain look. Kept over redraws and other maps. */
    private final Map<String, String> looksPicked = new HashMap<>();
    private final Map<String, Cuts> cutsRead = new HashMap<>();
    private Map<String, String> stagesRead;
    /** What each screen's audit was made from: a draw that changed none of it matches nothing again. */
    private final Map<String, Object> audited = new HashMap<>();

    /** When {@code constant}'s shot ({@code shot}) and each picture it uses ({@code pictures}) were written; 0: none. */
    record Written(String constant, long shot, List<Long> pictures) {}

    /** The button that says a screen's inputs are all cut. */
    static final String ALL_CUT = "✓ Every input is cut";

    /**
     * A try under way: the map when it began ({@code map}), the screens it had then, and whether the user typed the
     * name of the screen it opens.
     */
    private record TryWatch(ScreenGraph map, Set<String> had, boolean named) {}

    /** The try watched for a screen it opens; null when none is. */
    private TryWatch watching;
    /** What {@link #cutOpened} has to say beside the try's own answer, said with it; null for nothing. */
    private String kept;

    /** Where a screen's pictures were cut, read when they were written at {@code times}. */
    private record Cuts(List<Long> times, Map<String, FrameCut> cuts) {}

    /**
     * @param changed     run once an action wrote the map, so the window reads it at once rather than at its next poll
     * @param showBoard   brings the Screen tab to the front
     * @param liveOn      the screen the live board sees the game on, to light; null for none
     */
    ScreenPanel(StudioServices services, ScreenCanvas canvas, Supplier<Window> owner, Runnable changed,
                Runnable showBoard, Consumer<String> liveOn) {
        this.services = services;
        this.canvas = canvas;
        this.owner = owner;
        this.changed = changed;
        this.showBoard = showBoard;
        viewer = new PictureView(services, owner);
        hands = new ScreenHands(services, () -> graph, this::wrote);
        live = new LiveBoard(services, board, hands, () -> graph, this::wrote, canvas::select, liveOn,
                (doing, screen, work) -> {
                    if (busy) return false;
                    canvas.forgetPictures();
                    run(doing, screen, work);
                    return true;
                }, this::askSurvey);
        live.playWhen(() -> !busy);
        which = new GamePick(services, live::play);
        content.getStyleClass().add("screen-panel");
        content.setPadding(new Insets(PADDING));
        content.setFillWidth(true);
        root.setFitToWidth(true);
        root.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        // Always there: a scrollbar coming and going with a drawing's height would change the width it is drawn at,
        // and so its height, again and again.
        root.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
        root.getStyleClass().addAll("screen-map", "screen-panel-scroller");
        root.getStylesheets().add(ScreenCanvas.SHEET);
        root.setPrefWidth(440);
        root.setMinWidth(260);
        status.setWrapText(true);
        status.getStyleClass().add("screen-panel-status");
        // The panel made wider or narrower: what it draws is drawn again at the new width.
        root.viewportBoundsProperty().addListener((o, was, is) -> {
            if (was == null || Math.abs(was.getWidth() - is.getWidth()) >= 8) draw();
        });
        runState = services.runs().onStateChanged(running -> Platform.runLater(this::draw));
        pickedPart.managedProperty().bind(pickedPart.visibleProperty());
        pickedPart.visibleProperty().bind(Bindings.isNotEmpty(pickedPart.getChildren()));
        draw();
    }

    /** The project this panel was of is closed: nothing on it acts any more. */
    void closed() {
        root.setDisable(true);
        live.close();
    }

    /** The frames the latest run saved when a wait timed out, for the map's ⋯ menu; empty when none did. */
    List<Path> missedFrames() {
        return live.missedFrames();
    }

    /** {@code file} opened frozen on the board, {@code shows} told first the screen it shows (null: none). */
    void openMissed(Path file, Consumer<String> shows) {
        live.openMissed(file, shows);
    }

    /** {@code playing} told when the game starts and stops being played on the board. */
    void onPlaying(Consumer<Boolean> playing) {
        live.onPlaying(playing);
    }

    /** The screen of the map the game played is at or was last; empty when it is not played. */
    Optional<String> playedOn() {
        return live.playedOn();
    }

    /** The Screen tab was left: the live board stops reading the game. */
    void boardHidden() {
        live.pause();
    }

    /** The window closed or is hidden: the live board stops reading the game and lets its input thread go. */
    void stopLive() {
        live.close();
    }

    Node node() {
        return root;
    }

    /** The Screen tab's board, which the panel keeps showing the selected screen. */
    Node board() {
        return board.node();
    }

    /** Shows {@code constant} of {@code graph}; null for none. Draws again only when something it shows changed. */
    void show(ScreenGraph graph, String constant) {
        this.graph = graph;
        read = true;
        Map<String, String> notes = new HashMap<>();
        graph.screens().forEach((c, screen) -> notes.put(c, Objects.requireNonNullElse(screen.notes(), "")));
        notesEdits.screens(notes);
        String now = constant != null && graph.screens().containsKey(constant) ? constant : null;
        // A part another screen shows too, a group's, stays picked there; any other input gone is picked no more.
        if (now == null || picked != null && (graph.input(now, picked).isEmpty()
                || !now.equals(selected) && picked instanceof PartKey.Own)) {
            picked = null;
        }
        if (now != null && selected != null && !now.equals(selected)) before = selected;
        this.selected = now;
        live.picked(now);
        written = now == null ? null : written(graph, now, canvas.shotTime(now));
        stated++;
        draw();
        cutOpened();
    }

    /** What ⇄ Other way round ({@code turn}) and Clear do to the two screens picked on the map. */
    void onPair(Runnable turn, Runnable clear) {
        this.turn = turn;
        this.clear = clear;
    }

    /** What <i>Ignore</i> does to an unknown screen; without it none is offered. */
    void onIgnore(Consumer<UnknownScreen> ignore) {
        this.ignore = ignore;
    }

    /**
     * The screen the map lacks whose card is picked, null for none; whether that is news. Drawn by the {@link #show}
     * after.
     */
    boolean unknown(UnknownScreen picked) {
        if (Objects.equals(picked, unknown)) return false;
        unknown = picked;
        return true;
    }

    /** The way between the two screens picked on the map; null when not two are. Drawn by the {@link #show} after. */
    void between(WayBetween way) {
        between = way;
    }

    /**
     * Picks the selected screen's part {@code key} (null: none), its own field or a group's, as a box right-clicked on
     * the board does.
     */
    void pickInput(PartKey key) {
        if (Objects.equals(key, picked)) return;
        picked = selected == null || key == null || graph.input(selected, key).isEmpty() ? null : key;
        draw();
    }

    /** The name the board finds {@code key}'s boxes by: its row's field ({@code NAV_BAR.home}); null for none. */
    private static String boxesOf(PartKey key) {
        return key == null ? null : key.toString();
    }

    /** A step of the bot's history was made, undone or redone: what was read of its code is read again. */
    void historyChanged() {
        steps++;
    }

    /**
     * The selected screen's files, stated on any thread: asked on the FX thread, as the map shown has them; its answer
     * goes to {@link #filesSeen}. Null for no screen.
     */
    Supplier<Written> filesCheck() {
        ScreenGraph of = graph;
        String constant = selected;
        checkedAt = stated;
        if (constant == null) return () -> null;
        LongSupplier shot = canvas.shotCheck(constant);
        return () -> written(of, constant, shot.getAsLong());
    }

    /**
     * What {@link #filesCheck} found, at the 1.5 s poll: drawn again when the selected screen's shot or a picture of
     * it was rewritten, or a history step may have moved a cut.
     */
    void filesSeen(Written seen) {
        boolean stepped = readAt != steps;
        // Stated before a show stated them again: older than what is drawn.
        boolean fresh = checkedAt == stated;
        if (fresh && seen != null && seen.constant().equals(selected) && !seen.equals(written)) written = seen;
        else if (!stepped) return;
        draw();
    }

    /** {@code constant}'s files' times, its shot written at {@code shot}, on any thread: a handful of stats. */
    private Written written(ScreenGraph of, String constant, long shot) {
        return new Written(constant, shot, of.shownPictures(constant).stream()
                .map(canvas::pictureTime).toList());
    }

    /** A box or a panel row right-clicked: its input picked, here and on the board. */
    private void picked(Row row) {
        pickInput(row.key());
    }

    /**
     * An input clicked, on the shot or in the panel: the screen it opens picked and shown (the user's call, 2026-11-02:
     * a click goes, a right-click picks); one it opens none of yet is picked instead. A group's part goes where a walk
     * pressing it lands, as the screen's own does.
     */
    private void go(String constant, Row row) {
        goesTo(constant, row).ifPresentOrElse(this::showScreen, () -> picked(row));
    }

    /** Where a click on {@code row} of {@code constant} goes: a way back to the screen come from, when it opened it. */
    private Optional<String> goesTo(String constant, Row row) {
        return graph.goesTo(constant, row.key(), Optional.ofNullable(before));
    }

    /** Whether {@code e} was a click on a button inside {@code line}, which acts on its own. */
    private static boolean onAControl(MouseEvent e, Node line) {
        for (Node at = e.getPickResult().getIntersectedNode(); at != null && at != line; at = at.getParent()) {
            if (at instanceof ButtonBase) return true;
        }
        return false;
    }

    /**
     * Draws what changed: the board and the panel when the screen, its files or its audit did, else only the input
     * picked, its boxes restyled and its part swapped (2026-10-22: a click rebuilt the whole panel and both shots).
     */
    private void draw() {
        long start = System.nanoTime();
        reads();
        MapScreen at = selected == null ? null : graph.screens().get(selected);
        String notes = at == null || at.notes() == null ? "" : at.notes();
        Map<String, FrameCut> cuts = selected == null ? Map.of() : cutsOf(selected);
        long cut = System.nanoTime();
        double width = drawingWidth();
        // Everything the board shows but the input picked: the screen, its rows, where its inputs were cut and are
        // found on its shot, and when the shot and its pictures were written.
        List<Object> shown = selected == null ? List.of() : List.of(at, rows(selected), cuts,
                Optional.ofNullable(written), Optional.ofNullable(audits.get(selected)),
                looksPicked.getOrDefault(selected, ""));
        drawBoard(shown, cuts);
        long boarded = System.nanoTime();
        // Everything the panel shows: that, its card, its way from the first screen, its ways in, how wide it is
        // drawn, and whether a try runs.
        Neighbours around = selected == null ? null : Neighbours.of(graph, selected);
        Object now = between != null && selected != null
                ? List.of(between, shownNames(between), width, busy, services.runs().isRunning())
                : selected == null && unknown != null
                ? List.of(unknown, opener(unknown), names(unknown), width, busy, services.runs().isRunning())
                : selected == null
                ? List.of(read, graph.screens().values().stream().allMatch(MapScreen::isOverlay), busy)
                : List.of(shown, card(selected), ScreenCards.path(graph, selected), ways(selected), width, busy, around);
        if (now.equals(drawn)) {
            if (Objects.equals(picked, pickedDrawn)) return;
            repick();
            Diag.log("map panel: " + selected + " picked " + picked + " in " + ms(System.nanoTime() - start));
            return;
        }
        drawn = now;
        pickedBuilt.clear();
        pickedDrawn = picked;
        content.getChildren().setAll(selected == null ? unknown == null ? none() : unknown()
                : between != null ? way(between) : screen(notes, around));
        content.getChildren().add(status);
        if (at != null) audit(selected, at, cuts);
        Diag.log("map panel: " + selected + " drawn in " + ms(System.nanoTime() - start) + " (cuts "
                + ms(cut - start) + ", board " + ms(boarded - cut) + ", panel " + ms(System.nanoTime() - boarded)
                + ")");
    }

    /** The input picked, drawn so on the board and in its part of the panel, nothing else drawn again. */
    private void repick() {
        pickedDrawn = picked;
        board.repick(boxesOf(picked));
        pickedPart.getChildren().setAll(pickedNodes(selected));
    }

    private static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.1f ms", nanos / 1e6);
    }

    /** The board, drawn again only when {@code shown} changed; the input picked restyled on it. */
    private void drawBoard(Object shown, Map<String, FrameCut> cuts) {
        if (selected == null) {
            if (read && ScreenCards.noScreenYet(graph)) {
                board.none("No map yet", which.node());
            } else {
                board.none("No screen picked", "Pick a screen on the graph to see it big here, or ❄ Freeze to see "
                        + "the game now; the Run tab beside shows it live.");
            }
            board.legend(null);
            legendOf = null;
            return;
        }
        String constant = selected;
        List<Row> rows = rows(constant);
        List<ScreenCards.Strip> strips = ScreenCards.strips(graph, constant, rows);
        Audit audit = audits.get(constant);
        List<String> markers = markerIds(constant);
        // A website's shot is its whole page: read down it, never shrunk to show it whole.
        board.wholePage(graph.screen(constant).map(s -> s.setup().route() != null).orElse(false));
        // The input picked when it is drawn: a pick since restyles the drawing, and a zoom draws it picked.
        board.show(constant, graph.shown(constant), shown, width -> canvas.shotWithInputs(constant,
                graph, width, rows,
                markers, strips, cuts, audit, boxesOf(picked), row -> go(constant, row), row -> picked(row), null));
        board.repick(boxesOf(picked));
        List<Layer> layers = ShotLayers.of(graph, constant, !markers.isEmpty());
        List<String> labels = layers.stream().map(layer -> ShotLayers.label(graph, constant, layer)).toList();
        // Its swatches too: a group declared before another moves that one's colour.
        List<String> styles = layers.stream().map(layer -> ShotLayers.style(graph, layer)).toList();
        if (!List.of(layers, labels, styles).equals(legendOf)) {
            legendOf = List.of(layers, labels, styles);
            Set<Layer> hidden = canvas.hidden();
            board.legend(ShotLegend.of(layers, layer -> ShotLayers.label(graph, constant, layer),
                    layer -> ShotLayers.style(graph, layer), hidden, () -> board.layers(hidden)));
        }
    }

    /** The pictures that tell {@code constant}: its markers, by id. */
    private List<String> markerIds(String constant) {
        MapScreen screen = graph.screens().get(constant);
        return screen == null ? List.of() : Markers.of(screen).shown().stream().map(ImageTemplate::id).toList();
    }

    /** {@code constant}'s ways in, each as the panel says it: the screen it leaves, by its name now. */
    private List<String> ways(String constant) {
        return graph.screens().get(constant).ways().stream().map(this::wayText).toList();
    }

    /** A way in, said: from the screen it leaves by its input, and the method it is open only while. */
    private String wayText(Way way) {
        String when = ScreenTypes.sourceOf(way.when());
        String how = way.isOnItsOwn() ? "after " + graph.onScreen(way).map(graph::shown).orElse("a screen not in "
                + "the map") + ", on its own"
                : graph.groupKey(way.via()).map(k -> "by " + graph.groupShown(k.constant()) + "'s " + k.field())
                .or(() -> graph.nameOf(way.via()).map(n -> "from " + graph.shown(n.screen()) + " by " + n.field()))
                .orElse("by " + way.via().label());
        return how + (when.isEmpty() ? "" : " · while " + when);
    }

    /**
     * Checks {@code constant}'s shot off the FX thread, and draws again once it differs from the one drawn: a shot
     * matched against every picture the screen names takes a second, too long to hold the window for.
     */
    private void audit(String constant, MapScreen screen, Map<String, FrameCut> cuts) {
        Path resources = services.resourcesDir();
        double confidence = MapAudit.confidence(services);
        // Again only for another screen, cut, file or confidence: a pick, a try's busy or a wider panel changes no
        // match.
        Object from = List.of(screen, cuts, Optional.ofNullable(written), confidence);
        if (from.equals(audited.put(constant, from))) return;
        Thread.ofVirtual().name("screen-audit").start(() -> {
            Optional<Audit> made;
            boolean failed = false;
            try {
                made = MapAudit.of(resources, confidence, cuts, constant, screen);
            } catch (RuntimeException unmatched) {
                made = Optional.empty();
                failed = true;
            }
            Optional<Audit> checked = made;
            boolean again = failed;
            Platform.runLater(() -> {
                // A shot read while it was written: the next draw checks it again.
                if (again) audited.remove(constant, from);
                if (checked.equals(Optional.ofNullable(audits.get(constant)))) return;
                if (checked.isPresent()) audits.put(constant, checked.get());
                else audits.remove(constant);
                if (constant.equals(selected)) draw();
            });
        });
    }

    /** {@code constant}'s card, the stage its notes say it reached on it. */
    private Card card(String constant) {
        reads();
        if (stagesRead == null) stagesRead = ScreenDesk.stages(graph);
        return ScreenCards.card(graph, constant, stagesRead.getOrDefault(constant, ""));
    }

    /** {@code constant}'s rows on the look picked for it ({@link ScreenCards#rows(ScreenGraph, String, String)}). */
    private List<Row> rows(String constant) {
        reads();
        String look = looksPicked.getOrDefault(constant, "");
        return rowsRead.computeIfAbsent(constant + "@" + look, c -> ScreenCards.rows(graph, constant, look));
    }

    /**
     * Which of {@code constant}'s looks its shots and rows show: its plain one, or a look by name, each with its own shot
     * once ❄ Freeze or a cut took one while the game showed it.
     */
    private Node lookPick(String constant) {
        ComboBox<String> pick = new ComboBox<>(FXCollections.observableArrayList(ScreenCards.looks(graph, constant)));
        pick.setConverter(new StringConverter<>() {
            @Override
            public String toString(String look) {
                return look == null || look.isEmpty() ? "Usual look" : look;
            }

            @Override
            public String fromString(String shown) {
                return shown;
            }
        });
        pick.setValue(looksPicked.getOrDefault(constant, ""));
        pick.setTooltip(new Tooltip(MapGuide.LOOK_PICK));
        pick.setOnAction(e -> {
            String look = pick.getValue() == null ? "" : pick.getValue();
            if (look.isEmpty()) looksPicked.remove(constant);
            else looksPicked.put(constant, look);
            canvas.look(constant, look);
            draw();
        });
        HBox row = new HBox(8, new Label("Look"), pick);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** The reads kept for the map shown: dropped for another map or after a history step. */
    private void reads() {
        if (readOf == graph && readAt == steps) return;
        readOf = graph;
        readAt = steps;
        rowsRead.clear();
        cutsRead.clear();
        stagesRead = null;
    }

    /**
     * Where each picture {@code constant} uses was cut: what its shot's boxes are drawn from. Only its own pictures
     * are opened, never all of the bot's, and again only for another map, a history step or a picture rewritten.
     */
    private Map<String, FrameCut> cutsOf(String constant) {
        if (services.pluginValues() == null || !graph.screens().containsKey(constant)) return Map.of();
        reads();
        List<Long> times = written != null && written.constant().equals(constant) ? written.pictures() : List.of();
        Cuts kept = cutsRead.get(constant);
        if (kept != null && kept.times().equals(times)) return kept.cuts();
        Map<String, FrameCut> cuts = TemplateUses.cuts(services.pluginValues(), graph.shownPictures(constant));
        cutsRead.put(constant, new Cuts(times, cuts));
        return cuts;
    }

    /** How wide the panel draws: its width less its padding. */
    private double drawingWidth() {
        double seen = root.getViewportBounds() == null ? 0 : root.getViewportBounds().getWidth();
        return Math.max(LEAST_DRAWING, Math.floor((seen > 0 ? seen : root.getPrefWidth()) - 2 * PADDING));
    }

    private List<Node> none() {
        // Read off the FX thread: a bot of 49 screens said "No map yet" with a name field for a second (2026-10-30).
        if (!read) return List.of(heading("Screens"), text("Reading the map…"));
        if (!ScreenCards.noScreenYet(graph)) {
            Button play = action("▶ Play the game", MapGuide.PLAY, () -> {
                // The graph has no board: the start screen's tab has one, which then follows the game.
                graph.screens().entrySet().stream().sorted(Comparator.comparing(e -> !e.getValue().setup().isStart()))
                        .findFirst().ifPresent(e -> canvas.select(e.getKey()));
                showBoard.run();
                live.play();
            });
            play.getStyleClass().add("screen-panel-primary");
            // No Shades section (2026-11-09, the user's call): what which_screen learns of them stays in the bot.
            return List.of(heading("Screens"), text("Pick a screen to see it big, its inputs, try them, cut more and "
                    + "go there, and to see on the map what it opens and what opens it. Shift-click a second "
                    + "screen for the way between the two. A screen's right-click folds what is below it. "
                    + "▶▶ Next untried picks the "
                    + "next input to try. ▶ Play goes on with the map from where the game is."), play);
        }
        Button first = action("❄ Freeze its first screen", MapGuide.FREEZE, () -> {
            showBoard.run();
            live.freeze();
        });
        return List.of(heading("No map yet"), text("The map is every screen of the game and what leads to each. Open "
                + "the game on its first screen and click its picture: each screen you open is put on the map, and "
                + "you are asked its name."), text("A phone, an emulator or a screen that cannot be played: freeze "
                + "its picture and cut it by hand. Name it, draw a box round a part only that screen shows, its "
                + "marker, then cut its buttons and ▶ Try each. The assistant's Discovery can fill in the rest."),
                first);
    }

    /** The unknown screen picked: its picture, how a run got there, how often, and what can be done with it. */
    private List<Node> unknown() {
        UnknownScreen shown = unknown;
        boolean runs = services.runs().isRunning();
        List<Node> said = new ArrayList<>();
        Label name = new Label("Not on the map yet");
        name.getStyleClass().add("screen-panel-name");
        said.add(name);
        ScreenCanvas.picture(shown).ifPresent(image -> {
            ImageView view = new ImageView(image);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            view.setFitWidth(Math.min(drawingWidth(), UNKNOWN_WIDTH));
            said.add(view);
            said.add(text("The picture is kept this small, and what could tell of you is painted over."));
        });
        boolean from = shown.from() != null && graph.screens().containsKey(shown.from());
        String opened = !from ? "" : graph.shown(shown.from());
        said.add(text(!from ? "How a run got here is not known." : "Reached from " + opened
                + (shown.by() == null ? "." : " by " + shown.by() + ".")));
        said.add(text(met(shown.times(), shown.firstAt(), shown.page().atMillis(), ZoneId.systemDefault())));

        FlowPane actions = new FlowPane(8, 8);
        Optional<Row> opener = opener(shown);
        boolean free = opener.flatMap(row -> graph.input(shown.from(), row.key()))
                .filter(input -> input.verdict() instanceof Verdict.Free).isPresent();
        Button freeze = action("❄ Freeze the game", MapGuide.FREEZE, () -> freezeUnknown(shown));
        if (free) {
            Button map = action("＋ Map this screen", MapGuide.MAP_UNKNOWN, () -> tryRow(shown.from(), opener.get()));
            map.getStyleClass().add("screen-panel-primary");
            map.setDisable(busy || runs);
            actions.getChildren().add(map);
        } else {
            said.add(text((opener.isPresent() ? shown.by() + " is not marked free to press, so it is never pressed for "
                    + "you. Go to " + opened + ", press it in the game" : "Open this screen in the game")
                    + ", then freeze the game: New screen… names it, and its marker cut starts."));
            if (from) {
                Button go = action("🧭 Go to " + opened, MapGuide.GO_HERE, () -> goHere(shown.from()));
                go.setDisable(busy || runs || card(shown.from()).byItself());
                actions.getChildren().add(go);
            }
            freeze.getStyleClass().add("screen-panel-primary");
            freeze.setDisable(busy || ScreenCards.noScreenYet(graph));
            actions.getChildren().add(freeze);
        }
        if (ignore != null) {
            actions.getChildren().add(action("Ignore", MapGuide.IGNORE_UNKNOWN, () -> ignore.accept(shown)));
        }
        said.add(actions);
        return said;
    }

    /** How often a screen was met and when, {@code times} from {@code first} to {@code last}, epoch milliseconds. */
    static String met(int times, long first, long last, ZoneId zone) {
        String at = MET.format(Instant.ofEpochMilli(last).atZone(zone));
        return times == 1 ? "Met once, on " + at + "."
                : "Met " + times + " times, from " + MET.format(Instant.ofEpochMilli(first).atZone(zone)) + " to " + at
                + ".";
    }

    /** The row of the button a run pressed to reach {@code unknown}; empty when it is not known or no longer there. */
    private Optional<Row> opener(UnknownScreen unknown) {
        if (unknown.from() == null || unknown.by() == null || !graph.screens().containsKey(unknown.from())) {
            return Optional.empty();
        }
        return rows(unknown.from()).stream().filter(row -> PartKey.own(unknown.by()).equals(row.key())).findFirst();
    }

    /** What the screen {@code unknown} was reached from is called now. */
    private List<String> names(UnknownScreen unknown) {
        return unknown.from() != null && graph.screens().containsKey(unknown.from())
                ? List.of(graph.shown(unknown.from())) : List.of();
    }

    /** The game frozen on a board: that of the screen {@code unknown} was reached from, else of the start screen. */
    private void freezeUnknown(UnknownScreen unknown) {
        // The graph has no board, and an unknown screen no tab.
        Optional.ofNullable(unknown.from()).filter(graph.screens()::containsKey)
                .or(() -> graph.screens().entrySet().stream()
                        .min(Comparator.comparing(e -> !e.getValue().setup().isStart())).map(Map.Entry::getKey))
                .ifPresent(canvas::select);
        showBoard.run();
        live.freeze();
    }

    /**
     * Whether all that is left of {@code screen} is to say that all its inputs are cut: it is told, it has inputs and
     * none is left to try. A card says so as "not all cut".
     */
    static boolean owesAllCut(MapScreen screen, List<Row> rows) {
        return screen.hasMarker() && !rows.isEmpty() && !screen.setup().isAllCut()
                && rows.stream().noneMatch(r -> r.state() == ScreenCards.RowState.UNTRIED);
    }

    private List<String> shownNames(WayBetween way) {
        return Stream.concat(Stream.of(way.from()), way.steps().stream().map(ScreenGraph.Edge::to)).map(graph::shown)
                .toList();
    }

    /** The way between the two screens picked: its steps numbered, and what can be done with it. */
    private List<Node> way(WayBetween way) {
        String from = graph.shown(way.from());
        String to = graph.shown(way.to());
        Label name = new Label("From " + from + " to " + to);
        name.getStyleClass().add("screen-panel-name");
        name.setWrapText(true);
        Button go = action("🧭 Go there now", MapGuide.GO_THERE, () -> goHere(way.to()));
        go.setDisable(busy || services.runs().isRunning() || !way.known());
        go.getStyleClass().add("screen-panel-primary");
        FlowPane actions = new FlowPane(8, 8, go,
                action("⇄ Other way round", "The way from " + to + " to " + from, turn),
                action("Clear", "Picks no screen: the whole map again", clear));
        if (!way.known()) {
            return List.of(name, text("No way is known: from " + from + ", no button found so far leads to " + to
                    + "."), actions);
        }
        VBox steps = new VBox(6);
        for (int i = 0; i < way.steps().size(); i++) {
            ScreenGraph.Edge step = way.steps().get(i);
            Label number = new Label(String.valueOf(i + 1));
            number.getStyleClass().add("screen-card-step");
            steps.getChildren().add(buttonRow(step, step.label() + (step.back() ? " (way back)" : ""), step.to(),
                    number));
        }
        long presses = way.presses();
        return List.of(name, text(presses + (presses == 1 ? " press" : " presses")), actions, steps);
    }

    /** The screens at the other end of a screen's ways, {@code none} said when there is none. */
    private Node neighbours(Part part, List<Neighbours.Neighbour> all, String none) {
        VBox rows = new VBox(6);
        if (all.isEmpty()) rows.getChildren().add(text(none));
        for (Neighbours.Neighbour one : all) {
            int more = one.buttons().size() - 1;
            rows.getChildren().add(buttonRow(one.first(),
                    one.first().label() + (more == 0 ? "" : " and " + more + " more"), one.screen()));
        }
        TitledPane pane = PanelParts.of(part, null, rows);
        if (!all.isEmpty()) pane.setText(part.title() + " " + all.size());
        return pane;
    }

    /**
     * {@code edge}'s button, its picture and {@code word}, with the screen {@code other} at its end, when it is open
     * and why it failed; a click picks that screen on the map. {@code before} comes first in the row.
     */
    private Node buttonRow(ScreenGraph.Edge edge, String word, String other, Node... before) {
        Label screen = new Label(graph.shown(other));
        screen.getStyleClass().add("screen-row-label");
        screen.setWrapText(true);
        VBox said = new VBox(2, screen, rowText(word, "screen-row-kind"));
        String when = edge.when() == null ? "" : ScreenTypes.sourceOf(edge.when());
        if (edge.when() != null) {
            said.getChildren().add(rowText(when.isEmpty() ? "open only at times" : "only while " + when,
                    "screen-row-kind"));
        }
        if (edge.state() != null) {
            said.getChildren().add(rowText("only when it looks "
                    + edge.state().displayName().toLowerCase(Locale.ROOT), "screen-row-kind"));
        }
        if (Neighbours.hasFailed(edge)) {
            said.getChildren().add(rowText("did not take: " + edge.via().failed(), "screen-row-failed"));
        }
        said.setMinWidth(0);
        HBox.setHgrow(said, Priority.ALWAYS);
        HBox row = new HBox(8, before);
        ScreenCards.Via via = ScreenCards.Via.of(edge.via());
        if (via != null && via.picture() != null) {
            row.getChildren().add(canvas.thumb(via.picture(), ROW_THUMB, "screen-row-thumb"));
        }
        row.getChildren().add(said);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("screen-row", "screen-row-open");
        row.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) canvas.select(other);
        });
        return row;
    }

    private static Label rowText(String text, String style) {
        Label label = text(text);
        label.getStyleClass().add(style);
        return label;
    }

    private List<Node> screen(String notes, Neighbours around) {
        Card card = card(selected);
        MapScreen screen = graph.screens().get(selected);
        String shown = selected;

        Label name = new Label(card.name());
        name.getStyleClass().add("screen-panel-name");
        name.setWrapText(true);
        Label path = new Label(card.byItself() ? "a window, opened by the game itself"
                : card.start() ? "the start screen: the game opens on it"
                : (card.over() == null ? "" : "a window over " + card.over() + ": ")
                        + String.join(" › ", ScreenCards.path(graph, selected)));
        path.getStyleClass().add("screen-panel-path");
        path.setWrapText(true);
        Label constant = new Label("Screens." + selected);
        constant.getStyleClass().add("screen-panel-path");
        VBox titles = new VBox(3, name, path, constant);
        titles.setMinWidth(0);
        HBox.setHgrow(titles, Priority.ALWAYS);
        HBox head = new HBox(12, canvas.screenThumb(card, HEAD_THUMB, "screen-card-thumb"), titles);
        head.setAlignment(Pos.CENTER_LEFT);

        FlowPane pills = ScreenCanvas.pills(card);

        List<Row> rows = rows(shown);
        Optional<Row> next = rows.stream().filter(r -> r.state() == ScreenCards.RowState.UNTRIED).findFirst();
        Button tryNext = action("▶ Try next", next.map(r -> "Try " + r.label() + " as the assistant's try_input does")
                .orElse("Nothing on it is left to try"), () -> next.ifPresent(r -> tryRow(shown, r)));
        tryNext.setDisable(busy || next.isEmpty());
        tryNext.getStyleClass().add("screen-panel-primary");
        Node cutInputs = cutButton("✂ Cut inputs", MapGuide.CUT_INPUTS, () -> shown, false);
        Node cutMarker = cutButton(screen.hasMarker() ? "✂ Add marker" : "✂ Cut marker",
                MapGuide.CUT_MARKER, () -> shown, true);
        Button go = action("🧭 Go here", MapGuide.GO_HERE, () -> goHere(shown));
        go.setDisable(busy || card.byItself());
        cutInputs.setDisable(busy);
        cutMarker.setDisable(busy);
        // No hand edit while a try or a walk writes the map: the two would race for Screens.java. The inputs added
        // less often than cut are in its ⋯, not beside the cuts.
        MenuButton screenMenu = hands.screenMenu(shown, this::retake);
        screenMenu.getItems().addAll(new SeparatorMenuItem(),
                menuItem("＋ Hotkey…", () -> addHotkey(shown)),
                menuItem("＋ Strip…", () -> inspector().askNewStrip(shown)),
                menuItem("＋ Tree…", () -> inspector().askNewTree(shown)),
                menuItem("Survey a scrolling area…", () -> askSurvey(shown)));
        screenMenu.setDisable(busy);
        FlowPane actions = new FlowPane(8, 8, tryNext, go, cutInputs, cutMarker, screenMenu);
        if (owesAllCut(screen, rows)) {
            Button allCut = action(ALL_CUT, MapGuide.ALL_CUT, () -> wrote(ScreenEdits.setAllCut(services, shown)));
            allCut.setDisable(busy);
            allCut.getStyleClass().add("screen-panel-primary");
            actions.getChildren().add(1, allCut);
        }

        VBox inputs = new VBox(6);
        if (rows.isEmpty()) inputs.getChildren().add(text("No input cut yet."));
        for (Row row : rows) inputs.getChildren().add(row(shown, row));

        VBox markers = new VBox(6);
        if (!screen.hasMarker()) markers.getChildren().add(text("None yet: ✂ Cut marker."));
        screen.markers().forEach(m -> markers.getChildren().add(markerRow(shown, m.id(), "shows", busy)));
        screen.absent().forEach(m -> markers.getChildren().add(markerRow(shown, m.id(), "never shows", busy)));
        screen.texts().forEach(t -> markers.getChildren().add(textRow(shown, t, busy)));
        // Off the FX thread, as ✕: the new set is matched over every other screen's shot.
        Button addMarker = action("＋ Marker from a picture…", MapGuide.ADD_MARKER, () -> hands.askMarker(shown,
                (picture, absent) -> {
                    ImageTemplate template = ScreenEdits.picture(services, picture);
                    run("Adding " + picture + "…", shown, () -> ScreenEdits.addMarker(services, shown, template,
                            absent));
                }));
        addMarker.setDisable(busy);
        markers.getChildren().add(addMarker);

        pickedPart.getChildren().setAll(pickedNodes(shown));
        // The shot is the Screen tab's, big, where a click on a screen shows it (the user's call, 2026-10-22): the
        // panel beside it keeps to what the screen is and does.
        VBox all = new VBox(12, head, pills, actions, pickedPart);
        if (!screen.variants().isEmpty()) all.getChildren().add(2, lookPick(shown));
        all.getChildren().addAll(neighbours(Part.GOES_TO, around.out(), "No way out is known."),
                neighbours(Part.COMES_FROM, around.in(), around.byItself()
                        ? "No button opens it: the game shows it by itself."
                        : card.start() ? "No button opens it: the game opens on it." : "No way in is known."),
                PanelParts.of(Part.MARKERS, null, markers), PanelParts.of(Part.INPUTS, null, inputs),
                PanelParts.of(Part.WAYS_IN, null, waysIn(shown, screen, card.byItself())));
        if (!screen.variants().isEmpty()) {
            VBox looks = new VBox(6);
            for (ScreenVariant look : screen.variants()) looks.getChildren().add(lookRow(shown, look));
            all.getChildren().add(PanelParts.of(Part.SCREEN_LOOKS, null, looks));
        }
        all.getChildren().add(PanelParts.of(Part.WAY_BACK, null, backRow(shown, screen)));
        if (!screen.owes().isEmpty()) {
            all.getChildren().add(PanelParts.of(Part.OWES, null, text("• " + String.join("\n• ", screen.owes()))));
        }
        // The notes live on the screen's constant: edited here, written as the assistant's write_notes writes them.
        NotesEdit.Box edit = notesEdits.of(shown, notes);
        Button save = action("Save notes", "Keep these notes on " + graph.shown(shown) + ", in the bot's Screens",
                () -> {
                    say(ScreenEdits.setNotes(services, shown, edit.area().getText()));
                    changed.run();
                });
        all.getChildren().add(PanelParts.of(Part.NOTES, null, edit.area(), edit.changed(), save));
        all.getChildren().add(PanelParts.of(Part.ANSWERS, null, answers(shown).toArray(Node[]::new)));
        return List.of(all);
    }

    /**
     * *How buttons answer the bot* (2026-11-02, mockup C of three, the user's pick): Try on this screen hovers, holds
     * and Tabs two of its buttons on the game, the hand path of {@code edit_map learn_interactions}; each cause's
     * answer with Keep when two buttons changed alike ({@code learn_shade}); the shades kept, each with ✕.
     */
    private List<Node> answers(String constant) {
        List<Node> all = new ArrayList<>();
        Button tryOn = action("Try on this screen", "Hover, half-press and Tab two of " + graph.shown(constant)
                + "'s buttons on the game, which must show this screen; nothing is written until Keep", () -> {
            PanelContext context = new PanelContext(services, CaptureValue.current(services));
            // Acting on the user's own desktop is allowed: they pressed it, as ▶ Try.
            run("Trying how buttons answer…", constant, () -> {
                Interactions.Tried tried = Interactions.tryOn(context, constant, true);
                return tried.answers().isEmpty() ? tried.stopped()
                        : "Tried: keep what two buttons showed alike, below.";
            });
        });
        tryOn.setDisable(busy);
        all.add(tryOn);
        Optional<Interactions.Tried> last = Interactions.last(services.resourcesDir())
                .filter(t -> t.screen().equals(constant));
        last.ifPresent(tried -> {
            for (Interactions.Answer answer : tried.answers()) {
                Label what = new Label(Interactions.label(answer.cause()) + " · " + answer.said());
                what.setWrapText(true);
                if (!answer.keeps()) {
                    all.add(line(what));
                    continue;
                }
                Button keep = action("Keep", "A button under the bot's " + Interactions.label(answer.cause())
                        .toLowerCase(Locale.ROOT) + " shown like this is Normal, for the whole bot", () -> run(
                        "Keeping…", constant, () -> FxCall.call(() -> Versions.learn(services, answer.id(), null))));
                keep.setDisable(busy);
                all.add(line(swatches(answer.shade()), what, keep));
            }
            if (tried.stopped() != null) all.add(text(tried.stopped()));
        });
        for (Shade shade : Interactions.learned(services)) {
            Button forget = action("✕", "Forget this shade: a run takes it for a version again", () -> run(
                    "Forgetting…", constant, () -> FxCall.call(() -> Versions.unlearn(services, shade))));
            forget.setDisable(busy);
            all.add(line(swatches(shade), new Label(Interactions.label(shade.cause()) + " · "
                    + shade.kind().displayName() + " · kept, Normal"), forget));
        }
        // A shade the game shows, kept with a meaning (edit_map learn_shade): a wrong meaning is forgotten here.
        for (Shade shade : Versions.gameShades(services)) {
            Button forget = action("✕", "Forget this shade: a button shown so is a version of it again", () -> run(
                    "Forgetting…", constant, () -> FxCall.call(() -> Versions.unlearn(services, shade))));
            forget.setDisable(busy);
            all.add(line(swatches(shade), new Label("The game · " + shade.kind().displayName() + " · kept, "
                    + BotStates.label(shade.state())), forget));
        }
        // A relit shade is no button's answer, but where a run asks the picture model: the user may forget it here.
        for (Shade shade : RelitProposals.kept(services)) {
            Button forget = action("✕", "Forget this shade: a run finds these screens' pictures by colour only",
                    () -> run("Forgetting…", constant, () -> FxCall.call(() -> Versions.unlearn(services, shade))));
            forget.setDisable(busy);
            Label what = new Label("The game · " + RelitProposals.label(shade, graph::shown) + " · kept");
            what.setWrapText(true);
            what.setTooltip(new Tooltip("On these screens a picture its colour misses is looked for by the picture "
                    + "model (DINOv2), by what it shows: the game re-lights them, as Home at night."));
            all.add(line(new Label("☾"), what, forget));
        }
        return all;
    }

    private Node row(String constant, Row row) {
        Label label = new Label(row.label());
        label.getStyleClass().add("screen-row-label");
        label.setMinWidth(0);
        VBox words = new VBox(1, label);
        String about = String.join(" · ", Stream.of(row.kind(), row.traits(),
                row.look().isEmpty() ? "" : "look " + row.look(), row.when().isEmpty() ? "" : "while " + row.when())
                .filter(s -> !s.isEmpty()).toList());
        if (!about.isEmpty()) {
            Label kind = new Label(about);
            kind.getStyleClass().add("screen-row-kind");
            words.getChildren().add(kind);
        }
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        Label result = pill(row.result(), "screen-pill-" + switch (row.state()) {
            case TRIED -> "finished";
            case UNTRIED, UNSEEN -> "untried";
            case NEVER, LOCKED -> "plain";
        });
        result.setMaxWidth(130);
        // What the shot says of its picture: not on it, or away from its place.
        Optional<Spot> spot = Optional.ofNullable(audits.get(constant)).flatMap(a -> a.of(row.picture()));
        Optional<Label> onShot = spot.filter(s -> s.where() != Where.AT_PLACE).map(s -> {
            boolean gone = s.where() == Where.MISSING;
            Label said = pill(gone ? "not on shot" : "off its place", gone && s.sure() ? "screen-pill-owes"
                    : "screen-pill-untried");
            Tooltip.install(said, new Tooltip(gone ? "Its picture is not on " + graph.shown(constant) + "'s shot"
                    + (s.sure() ? "." : "; it comes and goes, or is another look.")
                    : "Its picture sits elsewhere on the shot than its place: placed again while the game shows "
                    + graph.shown(constant) + ", it gets a copy of its own there."));
            return said;
        });
        // A button with several looks steps through them; any look's thumb shows the input's picture.
        Node thumb = LookToggle.of(row.looks(), picture -> {
            Node one = canvas.thumb(picture, ROW_THUMB, "screen-row-thumb");
            if (picture != null) {
                Tooltip.install(one, new Tooltip("Show " + picture + " at its own size"));
                one.setOnMouseClicked(e -> {
                    if (e.getButton() != MouseButton.PRIMARY) return;
                    showPicture(constant, row);
                    e.consume();
                });
            }
            return one;
        }, result, row.result());
        boolean untried = row.state() == ScreenCards.RowState.UNTRIED || row.state() == ScreenCards.RowState.UNSEEN;
        HBox line = new HBox(8, thumb, words, result);
        onShot.ifPresent(said -> line.getChildren().add(said));
        // Discovery saw a goal turn yes when this was pressed: proposed, written only by the author. A group's part
        // is pressed and tried on the group, so neither is said on its line here.
        boolean own = row.key() instanceof PartKey.Own;
        MapScreen on = own ? graph.screens().get(constant) : null;
        Do action = on == null ? null : on.actions().values().stream()
                .filter(a -> ServesProposal.presses(a, constant, on, row.field())).findFirst().orElse(null);
        List<String> proposed = own ? ServesProposal.proposed(services.projectDir(), constant, row.field(), action)
                : List.of();
        if (!proposed.isEmpty()) {
            Label serves = pill("🎯 " + String.join(", ", proposed) + "?", "screen-pill-untried");
            Tooltip.install(serves, new Tooltip("Pressing it turned " + String.join(", ", proposed.stream()
                    .map(g -> "Goals." + g).toList()) + " from no to yes: it may serve " + (proposed.size() == 1
                    ? "it" : "them") + ". Nothing was written: add .serves(…) to its action if it does."));
            line.getChildren().add(serves);
        }
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().addAll("screen-row", "screen-row-open");
        Tooltip.install(words, new Tooltip(goesTo(constant, row).map(to -> "Click: go to "
                + graph.shown(to) + ". ").orElse("") + "Right-click: pick it, with its editors."));
        line.setOnMouseClicked(e -> {
            if (onAControl(e, line)) return;
            if (e.getButton() == MouseButton.SECONDARY) picked(row);
            else if (e.getButton() == MouseButton.PRIMARY) go(constant, row);
            e.consume();
        });
        if (untried && own) {
            Button play = action("▶", "Try " + row.label(), () -> tryRow(constant, row));
            play.setDisable(busy);
            line.getChildren().add(play);
        }
        if (row.what() == Kind.TREE) {
            line.getChildren().add(action("🌳", "Draw " + row.field() + "'s nodes where their offsets place them",
                    () -> showTree(constant, row.field())));
        }
        Node menu = hands.rowMenu(constant, row);
        menu.setDisable(busy);
        line.getChildren().add(menu);
        return line;
    }

    /**
     * One picture of what tells {@code constant} apart: a marker it {@code shows}, or one it never shows; ✕ takes it
     * off, refused for its last marker or when another screen's shot then shows the rest.
     */
    private Node markerRow(String constant, String picture, String shows, boolean busy) {
        Node thumb = canvas.thumb(picture, ROW_THUMB, "screen-row-thumb");
        Label label = new Label(picture);
        label.getStyleClass().add("screen-row-label");
        label.setMinWidth(0);
        HBox.setHgrow(label, Priority.ALWAYS);
        Label kind = pill(shows, "screen-pill-plain");
        // Off the FX thread: what is left is matched over every other screen's shot.
        Button off = action("✕", "Remove " + picture + " from what tells " + graph.shown(constant) + " apart",
                () -> run("Taking " + picture + " off…", constant,
                        () -> ScreenEdits.removeMarker(services, constant, picture)));
        off.setDisable(busy);
        HBox line = new HBox(8, thumb, label, kind, off);
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("screen-row");
        return line;
    }

    /** Words that tell the screen, read in their area, with ✕ to take them off. */
    private Node textRow(String constant, Caption words, boolean busy) {
        Label label = new Label(words.said());
        label.getStyleClass().add("screen-row-label");
        label.setMinWidth(0);
        HBox.setHgrow(label, Priority.ALWAYS);
        Label kind = pill("reads", "screen-pill-plain");
        kind.setTooltip(new Tooltip(MapGuide.TEXT_MARKER));
        // Off the FX thread, as a picture's; this row, not every one of the same words.
        Button off = action("✕", "Remove " + words.said() + " from what tells " + graph.shown(constant) + " apart",
                () -> run("Taking " + words.said() + " off…", constant,
                        () -> ScreenEdits.removeText(services, constant, words)));
        off.setDisable(busy);
        HBox line = new HBox(8, label, kind, off);
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("screen-row");
        return line;
    }

    /** The picked input's part of the panel, built once while the panel drawn stands; none for no input picked. */
    private List<Node> pickedNodes(String constant) {
        if (picked == null || constant == null) return List.of();
        return pickedBuilt.computeIfAbsent(picked, key -> Stream.concat(rows(constant).stream(),
                        ScreenCards.groupRows(graph, constant).stream())
                .filter(r -> r.key().equals(key)).findFirst().map(r -> pickedInput(constant, r))
                .orElse(List.of()));
    }

    /**
     * The input picked on the board, first in the panel: its row, the screens it leads to (each picked by a press),
     * Leads to… for one more, and ✕ to pick none.
     */
    private List<Node> pickedInput(String constant, Row row) {
        FlowPane acts = new FlowPane(8, 8);
        for (ScreenGraph.Lead lead : graph.leads(constant, row.key())) {
            acts.getChildren().add(action("→ " + graph.shown(lead.to()), "Pick " + graph.shown(lead.to()),
                    () -> canvas.select(lead.to())));
        }
        Button unpick = action("✕", "Pick no input", () -> pickInput(null));
        if (row.key() instanceof PartKey.OfGroup part) {
            // A group's part is the group's, the same on every screen showing it: said once, edited on the group.
            acts.getChildren().add(unpick);
            Label whose = new Label(graph.groupShown(part.constant()) + "'s part, on " + String.join(", ",
                    graph.screens().entrySet().stream().filter(s -> s.getValue().groupConstants()
                            .contains(part.constant())).map(s -> graph.shown(s.getKey())).toList()));
            whose.getStyleClass().add("screen-part-whose");
            whose.setWrapText(true);
            List<Node> all = new ArrayList<>(List.of(heading("Picked part"), whose, row(constant, row), acts));
            all.addAll(inspector().of(constant, row));
            return all;
        }
        Button leadsTo = action("Leads to…", MapGuide.LEADS_TO, () -> hands.addWay(constant, row.field()));
        leadsTo.setDisable(busy);
        acts.getChildren().addAll(leadsTo, unpick);
        List<Node> all = new ArrayList<>(List.of(heading("Picked input"), row(constant, row), acts));
        all.addAll(inspector().of(constant, row));
        return all;
    }

    /** The input editors over the map shown. */
    private InputInspector inspector() {
        return new InputInspector(services, graph, hands, busy, inspected());
    }

    /** What the picked input's editors act through: the panel's writes, its runs and its thumbs. */
    private InputInspector.Panel inspected() {
        return new InputInspector.Panel() {
            @Override
            public void wrote(String said) {
                ScreenPanel.this.wrote(said);
            }

            @Override
            public void run(String doing, String constant, Supplier<String> work) {
                ScreenPanel.this.run(doing, constant, work);
            }

            @Override
            public void tryIt(String doing, String constant, Supplier<String> work) {
                ScreenPanel.this.tryIt(doing, constant, work, false);
            }

            @Override
            public Node thumb(String picture) {
                return canvas.thumb(picture, ROW_THUMB, "screen-row-thumb");
            }

            @Override
            public Node thumb(String picture, double side) {
                return canvas.thumb(picture, side, "screen-row-thumb");
            }

            @Override
            public Size pictureSize(String picture) {
                return canvas.pictureSize(picture);
            }

            @Override
            public double width() {
                return drawingWidth();
            }

            @Override
            public void pick(String constant, Row row) {
                picked(row);
            }

            @Override
            public AgentContext tryContext() {
                return new PanelContext(services, CaptureValue.current(services));
            }
        };
    }

    /** Asks for a key {@code constant} answers, and notes it as an untried hotkey of it. */
    private void addHotkey(String constant) {
        ComboBox<Key> key = InputInspector.keyPick(null);
        Modals.form(services, "A hotkey of " + graph.shown(constant), new VBox(8, new Label("The key it answers"), key),
                () -> {
                    MapScreen screen = graph.screens().get(constant);
                    Key picked = key.getValue();
                    if (screen == null || picked == null) {
                        say("Pick a key: type it (Q, Escape, F5) or pick it from the list.");
                        return;
                    }
                    Optional<String> taken = InputInspector.keyTaken(screen, null, Combo.of(picked));
                    if (taken.isPresent()) {
                        say(ScreenEdits.NOT_WRITTEN + taken.get() + " is pressed by " + picked.label() + " already.");
                        return;
                    }
                    wrote(ScreenEdits.addInput(services, constant, screen.fieldFor("key " + picked.label()),
                            Expr.call(HOTKEY_OF, Expr.of(picked))));
                });
    }

    /** {@code constant}'s ways in, each with its ⋯: when it is open, and taking it off. */
    private Node waysIn(String constant, MapScreen screen, boolean byItself) {
        VBox ways = new VBox(6);
        if (screen.ways().isEmpty()) {
            ways.getChildren().add(text(byItself ? "None: the game opens it on its own."
                    : screen.isStart() ? "None: the game opens on it." : "None: the first screen."));
        }
        for (Way way : screen.ways()) {
            Label said = new Label(wayText(way));
            said.getStyleClass().add("screen-row-label");
            said.setMinWidth(0);
            said.setWrapText(true);
            HBox.setHgrow(said, Priority.ALWAYS);
            HBox line = new HBox(8, said);
            if (way == screen.from()) line.getChildren().add(pill("how it was found", "screen-pill-plain"));
            // A way on its own is named by the screen it follows, with no field.
            (way.isOnItsOwn() ? graph.onScreen(way).map(after -> new InputName(after, null))
                    : graph.nameOf(way.via())).ifPresent(n -> {
                Node menu = hands.wayMenu(constant, n.screen(), n.field(), ScreenTypes.sourceOf(way.when()));
                menu.setDisable(busy);
                line.getChildren().add(menu);
            });
            line.setAlignment(Pos.CENTER_LEFT);
            line.getStyleClass().add("screen-row");
            ways.getChildren().add(line);
        }
        if (!screen.isOverlay() && !screen.isStart()) {
            Button after = action("＋ After a screen, on its own…", MapGuide.ON_ITS_OWN,
                    () -> hands.addWayOnItsOwn(constant));
            after.setDisable(busy);
            ways.getChildren().add(after);
        }
        return ways;
    }

    /** One look of {@code constant}: its name, the method it shows only while, and its ⋯. */
    private Node lookRow(String constant, ScreenVariant look) {
        String when = ScreenTypes.sourceOf(look.when());
        Label said = new Label(look.name() + (when.isEmpty() ? "" : " · while " + when));
        said.getStyleClass().add("screen-row-label");
        said.setMinWidth(0);
        HBox.setHgrow(said, Priority.ALWAYS);
        Node menu = hands.lookMenu(constant, look.name(), when);
        menu.setDisable(busy);
        HBox line = new HBox(8, said, menu);
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("screen-row");
        return line;
    }

    /** {@code constant}'s way back, and ✕ taking its own off. */
    private Node backRow(String constant, MapScreen screen) {
        Label said = text(screen.back() == null ? "The default one: the usual close button, never a key."
                : screen.back().label());
        HBox.setHgrow(said, Priority.ALWAYS);
        HBox line = new HBox(8, said);
        if (screen.back() != null) {
            Button off = action("✕", MapGuide.REMOVE_BACK, () -> wrote(ScreenEdits.removeBack(services, constant)));
            off.setDisable(busy);
            line.getChildren().add(off);
        }
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    // --- actions ---

    /** What an edit answered: said, and the map read again. */
    private void wrote(String said) {
        drawn = null;
        ScreenGraph was = graph;
        changed.run();
        answered(was, selected, said);
    }

    /** Says what an action on {@code constant} answered, plainly, the map read again since {@code was}. */
    private void answered(ScreenGraph was, String constant, String said) {
        String plain = PlainAnswer.of(was, graph, constant, said);
        String more = kept == null ? "" : "\n" + kept;
        kept = null;
        status.setText((plain + more).strip());
        // Also on the board: the panel's status sits under all of the screen, often scrolled out of view.
        board.say(plain + more, said == null ? null : said + more);
    }

    private void showPicture(String constant, ScreenCards.Row row) {
        // A group's part is tried on the group, never from one screen showing it.
        boolean untried = (row.state() == ScreenCards.RowState.UNTRIED || row.state() == ScreenCards.RowState.UNSEEN)
                && row.key() instanceof PartKey.Own;
        PictureView.Back back = new PictureView.Back(graph.shown(constant), () -> {
            showScreen(constant);
            return true;
        });
        viewer.showPicture(row, back, untried && !busy ? () -> tryRow(constant, row) : null, () -> {
            drawn = null;
            canvas.forgetPictures();
            changed.run();
        });
    }

    /**
     * The right-click menu of {@code constant}'s card: its shot shown big, folding what is below it (a click shows the
     * screen big, so a double-click no longer reaches the card), then the ⋯ Screen menu's edits.
     */
    ContextMenu menuFor(String constant) {
        ContextMenu menu = new ContextMenu(hands.screenItems(constant, this::retake).toArray(MenuItem[]::new));
        // No hand edit while a try or a walk writes the map.
        menu.getItems().forEach(item -> item.setDisable(busy));
        MenuItem big = new MenuItem("🔍 Show it on the Screen tab");
        big.setOnAction(e -> showScreen(constant));
        MenuItem fold = new MenuItem(canvas.isFolded(constant) ? "⊕ Unfold what is below it"
                : "⊖ Fold what is below it");
        fold.setDisable(!canvas.canFold(constant));
        fold.setOnAction(e -> canvas.fold(constant));
        menu.getItems().addAll(0, List.of(big, fold, new SeparatorMenuItem()));
        return menu;
    }

    /** The right-click menu of {@code link}: its picture, which {@code shown} shows, and when its way is open. */
    ContextMenu linkMenu(ScreenCards.Link link, Runnable shown) {
        ContextMenu menu = hands.linkMenu(link, shown);
        menu.getItems().stream().skip(1).forEach(item -> item.setDisable(busy));
        return menu;
    }

    /** A link clicked on the map: the screen it leaves picked, and the picture clicked on it shown. */
    void showLink(ScreenCards.Link link) {
        canvas.select(link.from());
        Optional<Row> row = link.field() == null ? Optional.empty() : ScreenCards.rows(graph, link.from()).stream()
                .filter(r -> r.field().equals(link.field())).findFirst();
        row.ifPresentOrElse(r -> showPicture(link.from(), r), () -> say(!link.back() && link.via() == null
                ? graph.shown(link.to()) + " shows by itself once " + graph.shown(link.from()) + " is done: nothing "
                + "is pressed, and a walk waits up to " + graph.loadMs(link.from()) / 1000 + " s for it."
                : link.via() == null ? graph.shown(link.from()) + " has no way back of its own: a walk closes it by the usual close button, "
                + "never a key."
                : link.label() + " is " + graph.shown(link.from()) + "'s way back, not one of its inputs: its "
                + "picture shows in the rail's 🧩 Elements."));
    }

    /** {@code constant} picked and shown big, in the Screen tab: the wheel zooms it. */
    void showScreen(String constant) {
        canvas.select(constant);
        showBoard.run();
    }

    /**
     * {@code constant}'s tree {@code field} drawn big in the picture window ({@link TreeView}): a node clicked is
     * picked as a boxed input of the shot is. False when the screen has no such tree.
     */
    private boolean showTree(String constant, String field) {
        MapScreen screen = graph.screens().get(constant);
        Tree tree = screen == null ? null : screen.trees().get(field);
        if (tree == null) return false;
        return viewer.showDrawing(graph.shown(constant) + " · " + field, width -> Optional.of(TreeView.drawing(tree,
                canvas::pictureSize, width, (id, side) -> canvas.thumb(id, side, "screen-row-thumb"),
                id -> ScreenCards.rows(graph, constant).stream()
                        .filter(r -> r.what() == Kind.BUTTON && id.equals(r.picture()))
                        .findFirst().ifPresentOrElse(r -> picked(r), () -> say(id + " is in "
                                + field + " but is no button of " + graph.shown(constant) + ": crop_pictures it with "
                                + "screen " + graph.shown(constant) + ".")))));
    }

    /** Takes {@code constant}'s shot again from the game, off the FX thread. */
    private void retake(String constant) {
        run("Taking the shot of " + graph.shown(constant) + "…", constant, () -> ScreenEdits.retakeShot(
                new PanelContext(services, CaptureValue.current(services)), constant));
    }

    /** Closes the picture window; what the map's window does when it closes. */
    void close() {
        viewer.close();
        try {
            runState.close();
        } catch (Exception ignored) {
            // The host's own handle: nothing is left to do for one it no longer knows.
        }
    }

    private void tryRow(String constant, Row row) {
        Input input = graph.input(constant, row.key()).orElse(null);
        if (input == null) return;
        if (!ScreenDesk.asksWhatItOpens(graph, constant, input)) {
            tryInput(row.label(), constant, input, null);
            return;
        }
        // A hotkey, or a picture whose name names no new screen: the name the screen it opens shows, asked first.
        TextField opens = new TextField();
        Modals.form(services, "Try " + row.label(), new VBox(8, new Label("The name the screen it opens shows, if "
                + "it opens one; blank when it opens none"), opens), () -> tryInput(row.label(), constant,
                input, opens.getText().isBlank() ? null : opens.getText().strip()));
    }

    private void tryInput(String label, String constant, Input input, String opens) {
        PanelContext context = new PanelContext(services, CaptureValue.current(services));
        tryIt("Trying " + label + "…", constant, () -> ScreenDesk.tryInput(context, constant, input, opens),
                opens != null);
    }

    /** A try run as {@link #run}, the map watched for a screen it opens: that one's marker cut starts at once. */
    private void tryIt(String doing, String constant, Supplier<String> work, boolean named) {
        ScreenGraph before = graph;
        run(doing, constant, work);
        if (busy) watching = new TryWatch(before, Set.copyOf(before.screens().keySet()), named);
    }

    /**
     * Once a try ended and the map was read again: the screen it added, which owes its marker, picked and shown big
     * on the board, its name asked and its marker cut started, on the shot the try took (2026-10-22: by hand, a new screen was
     * a freeze, New screen… and a cut away). A frame holding cuts or ticked rows stays, and the panel says so.
     */
    private void cutOpened() {
        if (watching == null || busy || graph == watching.map()) return;
        TryWatch was = watching;
        watching = null;
        graph.screens().entrySet().stream()
                .filter(e -> !was.had().contains(e.getKey()) && !e.getValue().hasMarker())
                .map(Map.Entry::getKey).findFirst().ifPresent(opened -> {
                    canvas.select(opened);
                    showBoard.run();
                    live.cutOpened(opened, was.named()).ifPresent(note -> kept = note);
                });
    }

    /**
     * Asks the field of the area to survey on {@code constant}, the game on it at the area's start, then surveys it as
     * survey_area does: scrolled to its end and back, its content stitched and the field written.
     */
    private void askSurvey(String constant) {
        TextField field = new TextField("list");
        Modals.form(services, "Survey a scrolling area", new VBox(8, new Label("With the game on "
                + graph.shown(constant) + " at the area's start: the area's field"), field), () -> {
            PanelContext context = new PanelContext(services, CaptureValue.current(services));
            String named = field.getText().isBlank() ? null : field.getText().strip();
            run("Surveying " + (named == null ? "list" : named) + "…", constant,
                    () -> ScreenDesk.survey(context, constant, named));
        });
    }

    private void goHere(String constant) {
        PanelContext context = new PanelContext(services, CaptureValue.current(services));
        run("Going to " + graph.shown(constant) + "…", constant, () -> ScreenDesk.walk(context, constant).said());
    }

    /** Runs {@code work} off the FX thread, the card pulsing, and says what it answered. */
    private void run(String doing, String constant, Supplier<String> work) {
        if (busy) return;
        // Only a try watches for the screen it opens: any other action ends the watch.
        watching = null;
        ScreenGraph was = graph;
        setBusy(true, doing);
        canvas.setTrying(constant);
        Thread.ofVirtual().name("screen-map-action").start(() -> {
            String[] said = {"It stopped without an answer."};
            try {
                said[0] = work.get();
            } catch (RuntimeException failed) {
                said[0] = "It failed: " + Objects.requireNonNullElse(failed.getMessage(), failed.toString());
            } finally {
                // Whatever ended it, an Error too, the panel is free again.
                Platform.runLater(() -> {
                    canvas.setTrying(null);
                    setBusy(false, "");
                    changed.run();
                    answered(was, constant, said[0]);
                });
            }
        });
    }

    /**
     * A ✂ button: on the board, on the frame frozen there, the game frozen now or the screen's shot ({@link
     * LiveBoard#cut}); its ▾ cuts over the game window instead, the way it was cut before the board.
     */
    private Node cutButton(String text, String tip, Supplier<String> screen, boolean marker) {
        SplitMenuButton button = new SplitMenuButton();
        button.setText(text);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> {
            String on = screen.get();
            if (on == null || on.isBlank()) {
                say("Name the screen first.");
                return;
            }
            showBoard.run();
            live.cut(on, marker);
        });
        MenuItem over = new MenuItem("Over the game window instead…");
        over.setOnAction(e -> cut(screen.get(), marker));
        button.getItems().add(over);
        button.setDisable(busy);
        return button;
    }

    /** Cuts pictures over the game with 🎯's tool, each then noted on {@code screen}: its marker, or inputs. */
    private void cut(String screen, boolean marker) {
        if (screen == null || screen.isBlank()) {
            say("Name the screen first.");
            return;
        }
        Window window = owner.get();
        Consumer<List<String>> saved = names -> {
            if (window != null) window.requestFocus();
            if (names.isEmpty()) return;
            // With the marker asked for, the last picture cut is it, noted first (it may start the map), and any
            // before it are inputs, never orphans.
            List<String> order = new ArrayList<>(names);
            if (marker) order.addFirst(order.removeLast());
            canvas.forgetPictures();
            // Off the FX thread: a marker's set is matched over every other screen's shot.
            run("Noting " + String.join(", ", order) + "…", screen, () -> String.join("\n", order.stream()
                    .map(n -> n + ": " + ScreenDesk.noteCut(services, screen, n, marker && n.equals(order.getFirst())))
                    .toList()));
        };
        CaptureTemplates.open(services, window, null, null, saved);
    }

    /** Whether a try or a walk runs now: the map is not edited, by hand or by ↶/↷, until it ends. */
    boolean busy() {
        return busy;
    }

    private void setBusy(boolean busy, String said) {
        this.busy = busy;
        if (busy) live.stopPlaying("Playing stopped: a try takes the game.");
        drawn = null;
        draw();
        say(said);
    }

    private static HBox line(Node... nodes) {
        HBox line = new HBox(6, nodes);
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    /** A sample colour before and as {@code shade} shows it: what the shade does, at a glance. */
    private static Node swatches(Shade shade) {
        // A glow, a scale or a shift changes the button's shape, not its colours: no swatch says it.
        if (!shade.geometry().equals(Shade.Geometry.NONE)) return new Label("◌");
        double[] before = {0.42, 0.67, 0.53};
        double[] after = new double[3];
        double light = 0.299 * before[0] + 0.587 * before[1] + 0.114 * before[2];
        for (int c = 0; c < 3; c++) {
            double from = shade.kind() == Shade.Kind.GREY ? light : before[c];
            after[c] = Math.clamp(shade.gain().get(c) * from + shade.offset().get(c), 0, 1);
        }
        return new HBox(4, swatch(before), new Label("→"), swatch(after));
    }

    private static Region swatch(double[] rgb) {
        Region swatch = new Region();
        swatch.setMinSize(18, 18);
        swatch.setStyle(String.format(Locale.ROOT, "-fx-background-color: rgb(%d,%d,%d); -fx-background-radius: 3;",
                Math.round(rgb[0] * 255), Math.round(rgb[1] * 255), Math.round(rgb[2] * 255)));
        return swatch;
    }

    /** The last action's answer put away: the screen shown next is not the one it is about. */
    void quiet() {
        say(null);
    }

    private void say(String said) {
        status.setText(said == null ? "" : said);
        // Also on the board: the panel's status sits under all of the screen, often scrolled out of view.
        board.say(said);
    }

    // --- pieces ---

    private static Label heading(String text) {
        Label heading = new Label(text);
        heading.getStyleClass().add("screen-panel-heading");
        return heading;
    }

    private static Label text(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    private static Label pill(String text, String style) {
        Label pill = new Label(text);
        pill.getStyleClass().addAll("screen-pill", style);
        return pill;
    }

    private static MenuItem menuItem(String text, Runnable onPress) {
        MenuItem item = new MenuItem(text);
        item.setOnAction(e -> onPress.run());
        return item;
    }

    private static Button action(String text, String tip, Runnable onPress) {
        Button button = new Button(text);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> onPress.run());
        return button;
    }
}
