// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.toolkit.graph.GraphCanvas;
import com.botmaker.plugin.toolkit.graph.GraphCanvas.Arrow;
import com.botmaker.plugin.toolkit.graph.GraphLayout;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Placement;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Pt;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;
import com.botmaker.sdk.plugin.assist.ElementSaves;
import com.botmaker.sdk.plugin.assist.MapAudit.Audit;
import com.botmaker.sdk.plugin.assist.MapAudit.Spot;
import com.botmaker.sdk.plugin.assist.MapAudit.Where;
import com.botmaker.sdk.plugin.assist.ScreenShots;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.map.ScreenClusters.Group;
import com.botmaker.sdk.plugin.map.GroupLayout.Between;
import com.botmaker.sdk.plugin.map.GroupLayout.Laid;
import com.botmaker.sdk.plugin.map.ScreenParts.Part;
import com.botmaker.sdk.plugin.map.ShotLayers.Custom;
import com.botmaker.sdk.plugin.map.ShotLayers.Layer;
import com.botmaker.sdk.plugin.map.ShotLayers.Markers;
import com.botmaker.sdk.plugin.map.ShotLayers.Own;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.FrameViews;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/**
 * The map drawn: a small card per screen, its picture and its name, on the toolkit's {@link GraphCanvas}, in boxes of
 * screens that open each other ({@link ScreenClusters}), placed by {@link GroupLayout}. One line runs into each screen
 * from the one that opens it ({@link MainWays}), and one arrow between two boxes, with how many screens it opens; the
 * other links are counted ({@link #linksNotDrawn}). A double-click folds away the screens a screen opens, and back.
 *
 * <p>The groups stay as they are while the map grows, so a run adding screens moves none to another box; {@link
 * #regroup} works them out again.
 *
 * <p>What a run reaches is lit ({@link #setHere}) with a short trail of the screens before it; the screen being tried
 * pulses ({@link #setTrying}).
 */
final class ScreenCanvas {

    /** A card's own node: a click on it, in the full window, shows its screen big. */
    static final String CARD_VIEW = "screen-card-view";
    static final String SHEET = Objects.requireNonNull(ScreenCanvas.class.getResource("screens.css")).toExternalForm();

    private static final double THUMB = 52;
    /** How far a name may run past its card's sides, into the gaps between cards. */
    private static final double NAME_OVER = 9;
    /** A name's size in {@code screens.css}. */
    private static final double NAME_SIZE = 13.5;
    /** Two lines of a name, the second a little into the gap under the card. */
    private static final double NAME_HEIGHT = 39;
    /** How far down a tall shot a card's crop of it is taken: a game's title and top bar tell screens apart. */
    private static final double CROP_DOWN = 0.3;
    /** A shot drawn narrower than this is loaded at twice its width; a wider one whole. */
    private static final double CARD_LOAD_LIMIT = 600;
    /** How long a zoom or a pan rests before the cards it shows are read sharper, ms. */
    private static final double SHARPEN_MS = 250;
    /** The most card shots kept read sharper than a card's own: a whole frame is megabytes (8 MB at 1080 × 1920). */
    private static final int MOST_SHARP = 40;
    /** An image view's wish: the image it should show once that image is read. */
    private static final String WANTED = "screen-card-wanted";
    private static final int TRAIL = 4;
    /** How wide a letter of a box's title is, about: a title past its box's edge is cut. */
    private static final double TITLE_LETTER = 8;
    /** The window a map is laid out for before the real one is known. */
    private static final double USUAL_WIDTH = 1200;
    private static final double USUAL_HEIGHT = 760;

    private static final String SHOT_KEY = "screen:";
    private static final String PICTURE_KEY = "picture:";

    private static final PseudoClass HERE = PseudoClass.getPseudoClass("here");
    private static final PseudoClass WALKED = PseudoClass.getPseudoClass("walked");
    private static final PseudoClass TRYING = PseudoClass.getPseudoClass("trying");
    private static final PseudoClass PICKED = PseudoClass.getPseudoClass("picked");
    private static final PseudoClass OUT = PseudoClass.getPseudoClass("out");
    private static final PseudoClass IN = PseudoClass.getPseudoClass("in");
    private static final PseudoClass STEP = PseudoClass.getPseudoClass("step");
    private static final PseudoClass DIMMED = PseudoClass.getPseudoClass("dimmed");
    private static final Map<RunState, PseudoClass> RUN = Arrays.stream(RunState.values())
            .collect(Collectors.toMap(state -> state, state -> PseudoClass.getPseudoClass(state.id())));
    private static final List<PseudoClass> MARKS = List.of(PICKED, OUT, IN, STEP, DIMMED);
    /**
     * The dashed card of the screen the explore run is on that the map lacks, and how the id of each {@link
     * UnknownScreen}'s begins: no constant is spelled so.
     */
    static final String UNMAPPED = "?";
    /** How far in a "?" card's picture starts, so that the dashed edge shows around it. */
    private static final double UNKNOWN_EDGE = 4;
    /** The side of the button's picture on a card a pick marks, over the shot's lower right corner, off the name. */
    private static final double BUTTON = 28;
    /** How far outside its card a pick's outline is drawn: the shot covers all of the card's own border. */
    private static final double OUTLINE = 3;

    /** The most pictures and shots kept read: a long session's retakes and recuts drop the oldest. */
    private static final int MOST_IMAGES = 400;

    private final Path resources;
    private final ToIntFunction<String> frames;
    private final GraphCanvas<Card, Link> graph;
    private final Map<String, FadeTransition> pulses = new HashMap<>();
    /** What a pick changes on each card drawn, by its screen's constant. */
    private final Map<String, Marked> marked = new HashMap<>();
    /** Each picture and shot read, by its file's name and time: a recut or a retake is a new key. */
    private final Map<String, Image> thumbs = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > MOST_IMAGES;
        }
    };
    /**
     * The last shot the viewer read whole, by its file's name and time: one only, since a whole frame is megabytes,
     * but kept, so a zoom draws it again without reading it (a website's 1440 × 6000 page, NunuSite, 2026-11-22).
     */
    private final Map<String, Image> whole = new LinkedHashMap<>(2, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > 1;
        }
    };
    /** Each card's shot, by its screen's constant: read sharper while a zoom draws it bigger than it was read. */
    private final Map<String, CardShot> cardShots = new HashMap<>();
    /** The card shots read sharper for the zoom, by file, time and width: the cards on screen's, the oldest dropped. */
    private final Map<String, Image> sharp = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > MOST_SHARP;
        }
    };
    /** Waits for a zoom or a pan to rest before the cards it shows are read sharper. */
    private final PauseTransition sharpen = new PauseTransition(Duration.millis(SHARPEN_MS));
    /** When each card's shot and each picture drawn was written, as the cards last drew them: a newer one redraws. */
    private final Map<String, Long> drawnTimes = new HashMap<>();
    /** The look each screen is shown in, by constant, as the side panel picked it; none: its plain look. */
    private final Map<String, String> looks = new HashMap<>();
    private final Set<String> folded = new HashSet<>();
    private final Deque<String> trail = new ArrayDeque<>();
    /** The shot's layers the legend unticked, kept across redraws while the window is open; never saved. */
    private final Set<Layer> hidden = new HashSet<>();
    /** The view each area surveyed as views shows, by screen and field ({@code HOME/island}), kept across redraws. */
    private final Map<String, AreaSurvey.View> shownViews = new HashMap<>();
    private Runnable onView = () -> {};
    /** The area whose views the arrow keys step through ({@code HOME/island}), kept across redraws; null when none. */
    private String keyedArea;
    /** The map's screens and links, as {@link #show} was given them. */
    private List<Card> mapCards = List.of();
    private List<Link> mapLinks = List.of();
    /** The screens the bot's runs met that the map lacks. */
    private List<UnknownScreen> unknown = List.of();
    /** Those drawn: the map's, and the screens found that it lacks. */
    private List<Card> cards = List.of();
    private List<Link> links = List.of();
    /** What the run going makes of each screen. */
    private RunStates states = RunStates.NONE;
    private String root;
    /** The way in drawn for each screen, by the screen it opens. */
    private Map<String, Link> mainWays = Map.of();
    /** Every screen's group, in the order the boxes are packed; empty until the map is grouped, or to regroup it. */
    private List<Group> groups = List.of();
    /** The width the boxes are packed to; 0 before the first layout. */
    private double packed;
    /** Whether the groups were ordered for the real window: before it is measured, a usual one stands in. */
    private boolean measured;
    /** Whether {@link #fit} was asked before the window was measured. */
    private boolean fitLater;
    /** The screens folded away. */
    private Set<String> away = Set.of();
    /** The arrow between two boxes each link stands for: that of the first screen it opens there. */
    private Map<Link, Between> between = Map.of();
    private String trying;
    /** How a pick marks the screens it is about, by constant, and the links it draws; every other screen is dimmed. */
    private Emphasis emphasis = Emphasis.NONE;
    /** The links drawn over the map now, a pick's or the run's. */
    private Map<Link, Arrow.Look> drawnOver = Map.of();
    /** Pictures read before a card is drawn, not after: a drawing made off screen is taken at once. */
    private boolean loadNow;
    /** The map as last laid out, before any card moved by hand. */
    private Laid laid = GroupLayout.place(List.of(), Map.of(), 0);
    private Consumer<Map<String, Point>> onMoved = moved -> {};

    /**
     * What a pick brings out of the map: nothing dimmed when {@link #marks} is empty.
     *
     * @param links the links drawn over the map, each with what it is to the reader
     */
    private record Emphasis(Map<String, Mark> marks, Map<Link, Arrow.Look> links) {
        static final Emphasis NONE = new Emphasis(Map.of(), Map.of());
    }

    /** One screen in an {@link Emphasis}: its outlines, its place on the way, the button that leads there. */
    private record Mark(Set<PseudoClass> is, String step, ScreenGraph.Edge button) {}

    /**
     * What a card shows of an {@link Emphasis}, {@code rest}, what it says only while there is none, and what it shows
     * of a run: its state's sign, and that the run added it.
     */
    private record Marked(Node view, Label step, StackPane button, List<Node> rest, Label state, Label added) {}

    /**
     * A canvas drawing the pictures in {@code resources}, the project's resources folder (null for none); {@code frames}
     * says how many frames a picture's file holds, so a moving one shows its first.
     */
    ScreenCanvas(Path resources, ToIntFunction<String> frames) {
        this.resources = resources;
        this.frames = frames;
        graph = new GraphCanvas<>(Card::constant, this::view, this::arrow, this::arrange);
        graph.getStylesheets().add(SHEET);
        graph.getStyleClass().add("screen-map");
        graph.setOnOpen(card -> fold(card.constant()));
        // A card picked while folded away (by Find, a run, an input opening it): the folds above it open.
        graph.selectedProperty().addListener((o, was, is) -> {
            // Only a new pick: a redraw handing back the same screen's new card leaves a fold the user just made.
            boolean picked = is != null && (was == null || !was.constant().equals(is.constant()));
            if (picked && reveal(is.constant())) {
                Platform.runLater(() -> {
                    redraw();
                    graph.centreOn(is.constant());
                });
            }
        });
        // A window made wide or tall: the boxes are packed to another width when it shows the map clearly bigger. Not
        // while cards are moved by hand: they stay where they were put.
        // A resize only: the bounds move on every scroll too, and each scroll asked again (2026-10-22, a pan's lag).
        graph.viewportProperty().addListener((o, was, is) -> {
            if (was != null && was.getWidth() == is.getWidth() && was.getHeight() == is.getHeight()) return;
            resized();
        });
        graph.setOnMoved(moved -> onMoved.accept(corners(moved)));
        // A card's shot is read at twice its width, blurred once zoomed past that: the cards a resting view shows are
        // read again at the size they draw, up to the whole frame (2026-12-07, the user's call).
        sharpen.setOnFinished(e -> sharpenShown());
        graph.zoomProperty().addListener((o, was, is) -> sharpen.playFromStart());
        graph.viewportProperty().addListener((o, was, is) -> sharpen.playFromStart());
    }

    private void resized() {
        if (groups.isEmpty() || !viewKnown()) return;
        if (!measured) {
            regroup();
        } else if (pins().isEmpty() && width(shownGroups()) != packed) {
            redraw();
        }
        if (fitLater) fit();
    }

    /** Whether the window has a size to lay the map out for. */
    private boolean viewKnown() {
        Bounds view = graph.viewportProperty().get();
        return view != null && view.getWidth() > 0 && view.getHeight() > 0;
    }

    private double viewWidth() {
        return viewKnown() ? graph.viewportProperty().get().getWidth() : USUAL_WIDTH;
    }

    private double viewHeight() {
        return viewKnown() ? graph.viewportProperty().get().getHeight() : USUAL_HEIGHT;
    }

    /** The width to pack {@code shown} to in the window as it is, {@link #packed} while that shows it about as big. */
    private double width(List<Group> shown) {
        return GroupLayout.width(shown, mainWays, packed, viewWidth(), viewHeight());
    }

    /** Works the groups out again from the links as they are now, and lays the map out afresh. */
    void regroup() {
        groups = List.of();
        redraw();
    }

    /**
     * Zooms to the whole map, or, when its names would be too small to read, to its top at the smallest size they
     * read at: the map is no wider than the window then, and scrolls down.
     */
    void fit() {
        fitLater = !viewKnown();
        String top = null;
        double right = 0, bottom = 0, left = Double.MAX_VALUE, highest = Double.MAX_VALUE;
        Map<String, Pt> pins = pins();
        for (Map.Entry<String, Pt> each : laid.at().entrySet()) {
            Pt at = pins.getOrDefault(each.getKey(), each.getValue());
            if (top == null || at.y() < highest) {
                top = each.getKey();
                highest = at.y();
            }
            left = Math.min(left, at.x());
            right = Math.max(right, at.x() + GroupLayout.CARD_WIDTH);
            bottom = Math.max(bottom, at.y() + GroupLayout.CARD_HEIGHT);
        }
        double whole = top == null ? 1 : Math.min(viewWidth() / (right - left + GroupLayout.MARGINS),
                viewHeight() / (bottom - highest + GroupLayout.MARGINS));
        if (whole >= GroupLayout.LEAST_ZOOM) graph.fit();
        else graph.zoomTo(top, GroupLayout.LEAST_ZOOM);
    }

    /**
     * Gives each card move to {@code onMoved}, as the corners to keep: the first move pins every card shown where it
     * is, so the map comes back as it was left whatever shape the window has then; a later one the moved cards, those
     * the drop pushed off and those shown that had no corner kept yet ({@code GraphCanvas.setOnMoved}).
     */
    void setOnMoved(Consumer<Map<String, Point>> onMoved) {
        this.onMoved = onMoved;
    }

    /**
     * The corners the canvas told, on whole pixels. They are the drawn ones, which it keeps clear of each other: a
     * layout that put many cards on one corner is not kept stacked there (SwordXStaff, 2026-11-12: 48 screens were).
     */
    private static Map<String, Point> corners(Map<String, Pt> moved) {
        Map<String, Point> corners = new LinkedHashMap<>();
        moved.forEach((id, at) -> corners.put(id, new Point((int) Math.round(at.x()), (int) Math.round(at.y()))));
        // Not a screen of the map: it has no corner to keep.
        corners.keySet().removeIf(ScreenCanvas::isUnmapped);
        return corners;
    }

    /** The corners the cards were moved to, by constant. */
    private Map<String, Pt> pins() {
        Map<String, Pt> pins = new LinkedHashMap<>();
        for (Card card : cards) if (card.at() != null) pins.put(card.constant(), new Pt(card.at().x(), card.at().y()));
        return pins;
    }

    /**
     * Groups the screens shown and picks the links drawn, before the canvas asks for either. The groups are kept from
     * one drawing to the next ({@link ScreenClusters#kept}); worked out afresh, they are ordered to suit the window.
     */
    private List<Link> grouped() {
        List<String> screens = cards.stream().map(Card::constant).toList();
        mainWays = MainWays.of(links, screens, root);
        away = foldedAway(mainWays, folded);
        if (groups.isEmpty()) {
            Set<String> apart = new HashSet<>();
            for (Card card : cards) if (card.byItself()) apart.add(card.constant());
            GroupLayout.Arranged arranged = GroupLayout.arranged(
                    ScreenClusters.all(screens, links, apart, mainWays, root), mainWays, root, viewWidth(),
                    viewHeight());
            groups = arranged.groups();
            packed = arranged.width();
            measured = viewKnown();
        } else {
            groups = ScreenClusters.kept(groups, screens, mainWays, root);
        }
        List<Group> shown = shownGroups();
        Map<String, String> groupOf = GroupLayout.groupOf(shown);
        Map<List<String>, Between> pairs = new HashMap<>();
        for (Between pair : GroupLayout.between(shown, mainWays)) pairs.put(List.of(pair.from(), pair.to()), pair);
        List<Link> drawn = new ArrayList<>();
        Map<Link, Between> standing = new HashMap<>();
        mainWays.forEach((screen, way) -> {
            String from = groupOf.get(way.from());
            String to = groupOf.get(screen);
            if (from == null || to == null) return;
            Between pair = from.equals(to) ? null : pairs.remove(List.of(from, to));
            if (pair != null) standing.put(way, pair);
            if (pair != null || from.equals(to)) drawn.add(way);
        });
        between = standing;
        return drawn;
    }

    /** The groups less the screens folded away. */
    private List<Group> shownGroups() {
        if (away.isEmpty()) return groups;
        return groups.stream().map(g -> new Group(g.name(), g.screens().stream().filter(s -> !away.contains(s))
                .toList())).filter(g -> !g.screens().isEmpty()).toList();
    }

    /**
     * How many of the map's links no line shows: the ways back, and the other ways into a screen that has its line.
     * An arrow between two boxes shows each first way it stands for.
     */
    int linksNotDrawn() {
        return links.size() - mainWays.size();
    }

    /** The map laid out by {@link GroupLayout}, whose paths are the links' unless a card was moved. */
    private Placement arrange(List<GraphLayout.Card> cards, List<GraphLayout.Link> solid) {
        List<Group> shown = shownGroups();
        packed = width(shown);
        laid = GroupLayout.place(shown, mainWays, packed);
        graph.setFrames(frames(shown));
        Map<GraphLayout.Link, List<List<Pt>>> paths = new HashMap<>();
        laid.lines().forEach((screen, path) ->
                paths.put(GraphLayout.Link.of(mainWays.get(screen).from(), screen), List.of(path)));
        between.forEach((link, pair) ->
                paths.put(GraphLayout.Link.of(link.from(), link.to()), List.of(laid.between().get(pair))));
        return new Placement(laid.at(), away, 0, paths);
    }

    /** The box of each group that has one, titled by its main screen's shown name and how many screens it holds. */
    private List<GraphCanvas.Frame> frames(List<Group> shown) {
        List<GraphCanvas.Frame> frames = new ArrayList<>();
        for (Group group : shown) {
            GraphLayout.Box box = laid.boxes().get(group.name());
            if (box != null) frames.add(new GraphCanvas.Frame(title(group, box.width()), group.screens()));
        }
        return frames;
    }

    /** A box's title, its name cut to what a box {@code width} wide has room for. */
    private String title(Group group, double width) {
        String name = group.name().equals(ScreenClusters.NOT_OPENED) ? "No way in" : shown(group.name());
        String count = " · " + group.screens().size();
        int room = (int) ((width - 16) / TITLE_LETTER) - count.length();
        return (name.length() <= room ? name : name.substring(0, Math.max(1, room - 1)).strip() + "…") + count;
    }

    private String shown(String constant) {
        return card(constant).map(Card::name).orElse(constant);
    }

    /**
     * The screens folds hide: each one whose main way comes from a folded screen, and on down. Never a folded screen
     * by its own fold, nor the map's first, which has no way in drawn: main ways never loop.
     */
    static Set<String> foldedAway(Map<String, Link> mainWays, Set<String> folded) {
        Set<String> hidden = new LinkedHashSet<>();
        for (String screen : mainWays.keySet()) {
            for (Link way = mainWays.get(screen); way != null; way = mainWays.get(way.from())) {
                if (!folded.contains(way.from())) continue;
                hidden.add(screen);
                break;
            }
        }
        return hidden;
    }

    GraphCanvas<Card, Link> graph() {
        return graph;
    }

    /** Reads each picture before its card is drawn, for a drawing taken at once ({@link MapDrawing}). */
    void loadNow() {
        loadNow = true;
    }

    /** Gives each card the right-click menu {@code cardMenus} makes for its constant, each link {@code linkMenus}'. */
    void setMenus(Function<String, ContextMenu> cardMenus, Function<Link, ContextMenu> linkMenus) {
        graph.setMenus(card -> cardMenus.apply(card.constant()), linkMenus);
    }

    /** Shows {@code cards} joined by {@code links}, {@code root} the map's first screen (null: none). */
    void show(List<Card> cards, List<Link> links, String root) {
        boolean onlyMoved = !mapCards.isEmpty() && onlyMoved(mapCards, cards) && links.equals(mapLinks)
                && Objects.equals(root, this.root);
        mapCards = List.copyOf(cards);
        mapLinks = List.copyOf(links);
        this.root = root;
        withUnmapped();
        folded.retainAll(cards.stream().map(Card::constant).toList());
        // A drag read back: the canvas has the cards where they were dropped, so each card is not built again
        // (2026-10-22: every card's pictures drawn afresh after each drop).
        Map<String, Pt> pins = pins();
        if (onlyMoved && !pins.isEmpty()) graph.setPinned(pins);
        else redraw();
        // The link the run took last may be on the map only now.
        drawOver();
    }

    /**
     * Shows what the run going makes of each screen: its state's sign and colour, the screens it added, the link it
     * took last, and a dashed card beside the screen it came from for one the map lacks. {@link RunStates#NONE}: the
     * cards as without a run.
     */
    void states(RunStates now) {
        if (now.equals(states)) return;
        boolean found = !now.unmapped().map(RunStates.Unmapped::from).equals(
                states.unmapped().map(RunStates.Unmapped::from));
        states = now;
        if (found) {
            // Screens keep their group while the map grows: this one is another, found from elsewhere.
            groupAgain(Set.of(UNMAPPED));
            withUnmapped();
            redraw();
        } else {
            marked.keySet().forEach(this::mark);
            lightRun();
        }
        drawOver();
    }

    /** Shows a dashed "?" card for each of {@code now}, beside the screen it was reached from. */
    void unknown(List<UnknownScreen> now) {
        if (now.equals(unknown)) return;
        Map<String, String> was = new HashMap<>();
        unknown.forEach(each -> was.put(each.id(), each.from()));
        // One reached from another screen since joins that one's group.
        groupAgain(now.stream().filter(each -> was.containsKey(each.id())
                && !Objects.equals(was.get(each.id()), each.from())).map(UnknownScreen::id)
                .collect(Collectors.toSet()));
        unknown = List.copyOf(now);
        withUnmapped();
        redraw();
        drawOver();
    }

    /** The screen the "?" card {@code id} stands for; empty for a screen of the map, and for the explore run's own. */
    Optional<UnknownScreen> unknownOf(String id) {
        return unknown.stream().filter(each -> each.id().equals(id)).findFirst();
    }

    /** Whether {@code id} is the card of a screen the map lacks, the explore run's or an {@link UnknownScreen}'s. */
    static boolean isUnmapped(String id) {
        return id != null && id.startsWith(UNMAPPED);
    }

    /** Takes {@code screens} out of their groups: the next drawing groups them as new ones. */
    private void groupAgain(Set<String> screens) {
        groups = groups.stream().map(group -> new Group(group.name(),
                group.screens().stream().filter(screen -> !screens.contains(screen)).toList()))
                .filter(group -> !group.screens().isEmpty()).toList();
    }

    /** {@link #cards} and {@link #links} from the map's and the screens found that it lacks. */
    private void withUnmapped() {
        cards = mapCards;
        links = mapLinks;
        if (states.unmapped().isEmpty() && unknown.isEmpty() || mapCards.isEmpty()) return;
        cards = new ArrayList<>(mapCards);
        links = new ArrayList<>(mapLinks);
        states.unmapped().ifPresent(found -> withUnmapped(UNMAPPED, found.from()));
        unknown.forEach(each -> withUnmapped(each.id(), each.from()));
    }

    /** Adds the card {@code id} of a screen the map lacks, linked from {@code from} while that is on the map. */
    private void withUnmapped(String id, String from) {
        cards.add(new Card(id, "Not on the map yet", null, ScreenCards.State.OWES, "", "", false, false, null,
                Presence.ALWAYS, 0, 0, "", null, Map.of()));
        if (mapCards.stream().noneMatch(card -> card.constant().equals(from))) return;
        links.add(new Link(from, id, null, null, true, false, "not on the map yet", ""));
    }

    /** Whether {@code now} is {@code was} but for where cards were moved to. */
    static boolean onlyMoved(List<Card> was, List<Card> now) {
        if (was.size() != now.size()) return false;
        for (int i = 0; i < was.size(); i++) {
            if (!was.get(i).withAt(null).equals(now.get(i).withAt(null))) return false;
        }
        return true;
    }

    void redraw() {
        pulses.values().forEach(Animation::stop);
        pulses.clear();
        drawnTimes.clear();
        // Before the cards, so they are laid out once with their corners.
        graph.setPinned(pins());
        marked.keySet().retainAll(cards.stream().map(Card::constant).toList());
        graph.show(cards, grouped());
        lightRun();
    }

    /**
     * Folds away what {@code constant} opens first, or unfolds it: a double-click on its card, or its right-click
     * menu in the full window, where a click shows the screen big.
     */
    void fold(String constant) {
        // A screen with nothing below it has nothing to fold.
        if (!folded.remove(constant) && !below(constant).isEmpty()) folded.add(constant);
        redraw();
    }

    /** Whether {@code constant} is folded: its menu offers Unfold. */
    boolean isFolded(String constant) {
        return folded.contains(constant);
    }

    /** Whether {@code constant} is folded or has something below it to fold: its menu offers Fold or Unfold. */
    boolean canFold(String constant) {
        return folded.contains(constant) || !below(constant).isEmpty();
    }

    /** The screens {@code constant} opens first: the ends of its lines. */
    private List<String> below(String constant) {
        return mainWays.values().stream().filter(l -> l.from().equals(constant)).map(Link::to).toList();
    }

    /** Opens every fold above {@code constant}; whether one was folded. */
    private boolean reveal(String constant) {
        boolean opened = false;
        for (Link way = mainWays.get(constant); way != null; way = mainWays.get(way.from())) {
            opened |= folded.remove(way.from());
        }
        return opened;
    }

    /** Brings {@code constant}'s card into view, opening the folds above it: a run reached it. */
    void centreOn(String constant) {
        if (reveal(constant)) redraw();
        graph.centreOn(constant);
    }

    /** Lights {@code constant} as the screen a run is on, the ones before it as its trail; null clears it all. Whether it was not there. */
    boolean setHere(String constant) {
        boolean moved = !Objects.equals(constant, trail.peekFirst());
        if (constant == null) {
            trail.clear();
        } else if (!constant.equals(trail.peekFirst())) {
            trail.remove(constant);
            trail.addFirst(constant);
            while (trail.size() > TRAIL) trail.removeLast();
        }
        if (moved) lightRun();
        return moved;
    }

    /** Pulses {@code constant} while it is tried; null stops it. */
    void setTrying(String constant) {
        trying = constant;
        lightRun();
    }

    /**
     * Brings out what {@code picked} opens and what opens it: its ways out blue, its ways in orange, a screen both ways
     * in both with one line, a button that failed red, one open only at times dashed; the rest is dimmed. Null: the map
     * as it is.
     */
    void around(Neighbours picked) {
        if (picked == null) {
            emphasise(Emphasis.NONE);
            return;
        }
        Map<String, Mark> marks = new LinkedHashMap<>();
        Map<Link, Arrow.Look> drawn = new LinkedHashMap<>();
        marks.put(picked.screen(), new Mark(Set.of(PICKED), "", null));
        for (Neighbours.Neighbour out : picked.out()) {
            marks.put(out.screen(), new Mark(Set.of(OUT), "", out.first()));
            drawn.put(linkOf(out.first()), out.failed() ? Arrow.Look.FAILED : Arrow.Look.OUT);
        }
        for (Neighbours.Neighbour in : picked.in()) {
            Mark both = marks.get(in.screen());
            if (both != null) {
                marks.put(in.screen(), new Mark(Set.of(OUT, IN), "", both.button()));
                continue;
            }
            marks.put(in.screen(), new Mark(Set.of(IN), "", in.first()));
            drawn.put(linkOf(in.first()), in.failed() ? Arrow.Look.FAILED : Arrow.Look.IN);
        }
        emphasise(new Emphasis(marks, drawn));
    }

    /**
     * Brings out the way {@code steps} takes, each screen on it numbered by the step that leads there and with that
     * step's button; the rest is dimmed. Empty: the map as it is.
     */
    void way(List<ScreenGraph.Edge> steps) {
        Map<String, Mark> marks = new LinkedHashMap<>();
        Map<Link, Arrow.Look> drawn = new LinkedHashMap<>();
        if (!steps.isEmpty()) marks.put(steps.getFirst().from(), new Mark(Set.of(STEP), "start", null));
        for (int i = 0; i < steps.size(); i++) {
            ScreenGraph.Edge step = steps.get(i);
            marks.put(step.to(), new Mark(Set.of(STEP), String.valueOf(i + 1), step));
            drawn.put(linkOf(step), Arrow.Look.WAY);
        }
        emphasise(new Emphasis(marks, drawn));
    }

    /** Brings out {@code screens} alone, no link between them drawn; empty: the map as it is. */
    void light(Set<String> screens) {
        Map<String, Mark> marks = new LinkedHashMap<>();
        for (String screen : screens) marks.put(screen, new Mark(Set.of(PICKED), "", null));
        emphasise(new Emphasis(marks, Map.of()));
    }

    private void emphasise(Emphasis now) {
        if (now.equals(emphasis)) return;
        emphasis = now;
        marked.keySet().forEach(this::mark);
        graph.setLinksFaint(!now.marks().isEmpty());
        drawOver();
    }

    /** The links drawn over the map: a pick's, else the one the run took last. */
    private void drawOver() {
        Map<Link, Arrow.Look> over = emphasis.marks().isEmpty()
                ? takenLink().map(link -> Map.of(link, Arrow.Look.WAY)).orElse(Map.of()) : emphasis.links();
        if (over.equals(drawnOver)) return;
        drawnOver = over;
        graph.setOver(List.copyOf(over.keySet()), link -> {
            Arrow arrow = link.when().isEmpty() ? Arrow.solid(link.from(), link.to())
                    : Arrow.dashed(link.from(), link.to());
            return arrow.withLook(over.get(link));
        });
    }

    /** The map's link the run took last: its own button's, else another of the same two screens. */
    private Optional<Link> takenLink() {
        return states.taken().flatMap(taken -> {
            List<Link> between = mapLinks.stream().filter(link -> link.from().equals(taken.from())
                    && link.to().equals(taken.to())).toList();
            return between.stream().filter(link -> taken.by().equals(link.field())).findFirst()
                    .or(() -> between.stream().findFirst());
        });
    }

    /** The map's link of {@code edge}, so a click on it and its menu act on the same one; else one like it. */
    private Link linkOf(ScreenGraph.Edge edge) {
        Link like = ScreenCards.link(edge, false);
        return links.stream().filter(l -> like.equals(new Link(l.from(), l.to(), l.field(), l.via(), false, l.back(),
                l.when(), l.look(), l.failed()))).findFirst().orElse(like);
    }

    /** Marks {@code constant}'s card as {@link #emphasis} says. */
    private void mark(String constant) {
        Marked card = marked.get(constant);
        boolean none = emphasis.marks().isEmpty();
        Mark mark = emphasis.marks().getOrDefault(constant, new Mark(none ? Set.of() : Set.of(DIMMED), "", null));
        for (PseudoClass each : MARKS) card.view().pseudoClassStateChanged(each, mark.is().contains(each));
        card.step().setText(mark.step());
        card.step().setVisible(!mark.step().isEmpty());
        card.button().setVisible(mark.button() != null);
        if (mark.button() == null) card.button().getChildren().clear();
        else card.button().getChildren().setAll(button(mark.button()));
        card.rest().forEach(node -> node.setVisible(none));
        RunState state = isUnmapped(constant) ? RunState.UNKNOWN_YET : states.of().get(constant);
        for (Map.Entry<RunState, PseudoClass> each : RUN.entrySet()) {
            card.view().pseudoClassStateChanged(each.getValue(), each.getKey() == state);
        }
        card.state().setVisible(state != null);
        card.state().setManaged(state != null);
        if (state != null) {
            card.state().setText(state.sign());
            card.state().getTooltip().setText(unknownOf(constant).isPresent() ? MapGuide.UNKNOWN
                    : "The run: " + state.meaning());
        }
        // Its corner is a way's number while one is brought out.
        card.added().setVisible(states.added().contains(constant) && mark.step().isEmpty());
    }

    /** What {@code edge} presses, small: its picture, else a key's or a way back's sign. */
    private Node button(ScreenGraph.Edge edge) {
        ScreenCards.Via via = ScreenCards.Via.of(edge.via());
        if (via != null && via.picture() != null) return thumb(via.picture(), BUTTON, "screen-card-button");
        Label sign = new Label(edge.onItsOwn() ? "⏳" : edge.via() instanceof Hotkey ? "⌨" : edge.back() ? "↩" : "?");
        sign.getStyleClass().addAll("screen-card-button", "screen-card-button-sign");
        sized(sign, BUTTON, BUTTON);
        return sign;
    }

    private void lightRun() {
        for (Card card : cards) {
            Node view = graph.cardOf(card.constant());
            if (view != null && pulses.containsKey(card.constant())) lightRun(card.constant(), view);
        }
    }

    /** Lights one card as the run and the tries say. */
    private void lightRun(String constant, Node view) {
        // On a screen the map lacks, the run is on none of its cards.
        String here = states.unmapped().filter(RunStates.Unmapped::open).isPresent() ? UNMAPPED : trail.peekFirst();
        view.pseudoClassStateChanged(HERE, constant.equals(here));
        view.pseudoClassStateChanged(WALKED, !constant.equals(here) && trail.contains(constant));
        boolean pulsing = constant.equals(trying);
        view.pseudoClassStateChanged(TRYING, pulsing);
        FadeTransition pulse = pulses.get(constant);
        if (pulsing) {
            pulse.play();
        } else {
            pulse.stop();
            pulse.getNode().setOpacity(0);
        }
    }

    // --- one card ---

    private Node view(Card card) {
        Region bar = new Region();
        bar.getStyleClass().add("screen-card-bar");
        bar.setMinHeight(4);
        bar.setMaxHeight(4);
        // What the card draws is what a newer file is checked against: the panel's own shots leave it be.
        boolean unmapped = isUnmapped(card.constant());
        if (resources != null && !unmapped) drawnTimes.put(SHOT_KEY + card.constant(), shotTime(card.constant()));
        StackPane face = new StackPane((unmapped ? unknownShot(card.constant()) : cardShot(card.constant()))
                .orElseGet(() -> screenThumb(card, THUMB, "screen-card-thumb")), bar);
        StackPane.setAlignment(bar, Pos.BOTTOM_CENTER);
        face.getStyleClass().add("screen-card");
        face.pseudoClassStateChanged(PseudoClass.getPseudoClass(card.state().name().toLowerCase(Locale.ROOT)), true);
        face.pseudoClassStateChanged(PseudoClass.getPseudoClass("conditional"), card.conditional());
        face.pseudoClassStateChanged(PseudoClass.getPseudoClass("window"), card.byItself() || card.over() != null);
        sized(face, GroupLayout.CARD_WIDTH, GroupLayout.PICTURE_HEIGHT);

        Label name = new Label(shortened(card.name(), GroupLayout.CARD_WIDTH + 2 * NAME_OVER));
        name.getStyleClass().add("screen-card-name");
        name.setWrapText(true);
        name.setTextAlignment(TextAlignment.CENTER);
        name.setAlignment(Pos.TOP_CENTER);
        // Past the card's sides, into the gaps: a card as wide as its name would make the map a third wider.
        name.setManaged(false);
        name.resizeRelocate(-NAME_OVER, GroupLayout.PICTURE_HEIGHT + 1, GroupLayout.CARD_WIDTH + 2 * NAME_OVER,
                NAME_HEIGHT);

        Region halo = new Region();
        halo.getStyleClass().add("screen-card-halo");
        halo.setOpacity(0);
        halo.setMouseTransparent(true);
        FadeTransition pulse = new FadeTransition(Duration.millis(800), halo);
        pulse.setFromValue(0.15);
        pulse.setToValue(0.85);
        pulse.setAutoReverse(true);
        pulse.setCycleCount(Animation.INDEFINITE);

        HBox badges = new HBox(4);
        badges.setPickOnBounds(false);
        badges.setAlignment(Pos.TOP_RIGHT);
        badges.setTranslateX(8);
        badges.setTranslateY(-9);
        if (card.presence() == Presence.LOCKED) {
            badges.getChildren().add(badge("🔒", MapGuide.LOCKED));
        }
        List<Node> rest = new ArrayList<>();
        if (card.untried() > 0) {
            Label untried = badge(card.untried() + "?", MapGuide.UNTRIED);
            untried.getStyleClass().add("screen-card-untried");
            badges.getChildren().add(untried);
            rest.add(untried);
        }
        if (folded.contains(card.constant())) badges.getChildren().add(badge("⊕", MapGuide.FOLDED));

        Label state = badge("", "");
        state.getStyleClass().add("screen-card-state");
        badges.getChildren().add(state);

        halo.setManaged(false);
        halo.resizeRelocate(-5, -5, GroupLayout.CARD_WIDTH + 10, GroupLayout.PICTURE_HEIGHT + 10);
        Label step = new Label();
        step.getStyleClass().add("screen-card-step");
        step.setTranslateX(-9);
        step.setTranslateY(-9);
        Label added = badge("new", MapGuide.ADDED);
        added.getStyleClass().add("screen-card-added");
        added.setTranslateX(-9);
        added.setTranslateY(-9);
        StackPane button = new StackPane();
        button.setMaxSize(BUTTON, BUTTON);
        button.setTranslateX(GroupLayout.CARD_WIDTH - BUTTON + 7);
        button.setTranslateY(GroupLayout.PICTURE_HEIGHT - BUTTON);
        Region outline = new Region();
        outline.getStyleClass().add("screen-card-outline");
        outline.setMouseTransparent(true);
        outline.setManaged(false);
        outline.resizeRelocate(-OUTLINE, -OUTLINE, GroupLayout.CARD_WIDTH + 2 * OUTLINE,
                GroupLayout.PICTURE_HEIGHT + 2 * OUTLINE);
        StackPane view = new StackPane(halo, face, outline, name, badges, button, step, added);
        StackPane.setAlignment(added, Pos.TOP_LEFT);
        StackPane.setAlignment(step, Pos.TOP_LEFT);
        StackPane.setAlignment(button, Pos.TOP_LEFT);
        for (Node each : List.of(step, button)) each.setMouseTransparent(true);
        if (card.trap()) {
            Label trap = new Label("no way back");
            trap.getStyleClass().add("screen-card-trap");
            trap.setMouseTransparent(true);
            // A little past the card's sides when its words need it, never cut.
            trap.setMinWidth(Region.USE_PREF_SIZE);
            trap.setTranslateY(GroupLayout.PICTURE_HEIGHT - 23);
            StackPane.setAlignment(trap, Pos.TOP_CENTER);
            view.getChildren().add(trap);
            rest.add(trap);
        }
        marked.put(card.constant(), new Marked(view, step, button, rest, state, added));
        if (unmapped) view.getStyleClass().add("screen-card-unmapped");
        sized(view, GroupLayout.CARD_WIDTH, GroupLayout.CARD_HEIGHT);
        view.getStyleClass().add(CARD_VIEW);
        StackPane.setAlignment(face, Pos.TOP_CENTER);
        StackPane.setAlignment(badges, Pos.TOP_RIGHT);
        Tooltip.install(view, new Tooltip(unmapped
                ? unknownOf(card.constant()).isPresent() ? MapGuide.UNKNOWN : MapGuide.UNMAPPED
                : card.name() + " — Screens." + card.constant() + "\n"
                + String.join(" · ", ScreenCards.pills(card).stream().map(ScreenCards.Pill::text).toList()) + "\n"
                + card.tried() + " of " + card.inputs() + " inputs tried. Its right-click menu folds what is below it (in the overlay's "
                + "pane, a double-click)."));
        // The canvas builds a card again whenever it lays out (a theme switch too), so the old one's pulse is
        // stopped and the new one lit at once.
        FadeTransition was = pulses.put(card.constant(), pulse);
        if (was != null) was.stop();
        lightRun(card.constant(), view);
        mark(card.constant());
        return view;
    }

    /** {@code name} with each word too long for a line of {@code width} cut to "…": a label would break it anywhere. */
    static String shortened(String name, double width) {
        StringJoiner words = new StringJoiner(" ");
        for (String word : name.split(" ")) {
            String cut = word;
            for (int end = word.length() - 1; end > 0 && nameWidth(cut) > width; end--) cut = word.substring(0, end) + "…";
            words.add(cut);
        }
        return words.toString();
    }

    private static double nameWidth(String word) {
        Text text = new Text(word);
        text.setFont(Font.font(Font.getDefault().getFamily(), FontWeight.BOLD, NAME_SIZE));
        return text.getLayoutBounds().getWidth();
    }

    private static void sized(Region region, double width, double height) {
        region.setMinSize(width, height);
        region.setPrefSize(width, height);
        region.setMaxSize(width, height);
    }

    /** {@code card}'s pills ({@link ScreenCards#pills}), as the side panel shows them. */
    static FlowPane pills(Card card) {
        FlowPane pills = new FlowPane(4, 4);
        for (ScreenCards.Pill one : ScreenCards.pills(card)) {
            Label pill = new Label(one.text());
            pill.getStyleClass().addAll("screen-pill", one.style());
            pills.getChildren().add(pill);
        }
        return pills;
    }

    private static Label badge(String text, String tip) {
        Label badge = new Label(text);
        badge.getStyleClass().add("screen-card-badge");
        badge.setTooltip(new Tooltip(tip));
        return badge;
    }

    /** The picture {@code id} at {@code size}, or a question mark where there is none yet. */
    Node thumb(String id, double size, String style) {
        StackPane box = new StackPane();
        box.getStyleClass().add(style);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        int count = id == null ? 1 : frames.applyAsInt(id);
        Image image = id == null ? null : image(id, count);
        if (image != null) {
            ImageView view = FrameViews.firstFrame(new ImageView(image), count);
            view.setPreserveRatio(true);
            view.setFitWidth(size - 4);
            view.setFitHeight(size - 4);
            view.setSmooth(true);
            box.getChildren().add(view);
        } else {
            Label none = new Label(id == null ? "?" : "…");
            none.getStyleClass().add("screen-thumb-none");
            box.getChildren().add(none);
        }
        return box;
    }

    /**
     * The screen's own thumb: its marker, else its shot, which a screen told by its page and parts (a website's) has
     * instead of a marker; the {@link #thumb} placeholder when it has neither.
     */
    Node screenThumb(Card card, double size, String style) {
        if (card.marker() != null) return thumb(card.marker(), size, style);
        // Read on its own thread: a website's whole page is up to 1440 × 6000, and 18 of them read at once held the
        // Screens window 1.2 s (NunuSite, 2026-11-22); the box is square whatever the shot, so nothing moves when it shows.
        Optional<Image> shot = image(card.constant(), size, true);
        if (shot.isEmpty()) return thumb(null, size, style);
        StackPane box = new StackPane();
        box.getStyleClass().add(style);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        ImageView view = new ImageView(shot.get());
        view.setPreserveRatio(true);
        view.setFitWidth(size - 4);
        view.setFitHeight(size - 4);
        view.setSmooth(true);
        box.getChildren().add(view);
        return box;
    }

    private Image image(String id, int count) {
        if (resources == null) return null;
        Path file = pictureFile(id);
        long time = modified(file);
        // Kept for a picture not there yet too: cut later, it is drawn then.
        drawnTimes.put(PICTURE_KEY + id, time);
        if (time == 0) return null;
        // Keyed by the file's time: a picture recut by the assistant's crop_pictures reads afresh, not from the cache.
        return thumbs.computeIfAbsent(id + "@" + time + "#" + count, key -> FrameViews.load(file, 96, 96, count,
                !loadNow));
    }

    /**
     * The file of the picture {@code id}: a picture the bot matches, else the shot of an element of that name, which a
     * button of an element ({@code Button.of(Elements.CLOSE)}) shows.
     */
    private Path pictureFile(String id) {
        Path picture = TemplateLibrary.fileForName(resources, id);
        if (Files.exists(picture)) return picture;
        Path shot = resources.resolve(ElementSaves.FOLDER).resolve(id + ".png");
        return Files.exists(shot) ? shot : picture;
    }

    /** Draws the cards again with their pictures read afresh, after a recut here. */
    void forgetPictures() {
        thumbs.clear();
        redraw();
    }

    /** When the picture {@code id} was written, 0 for none: a recut changes it. */
    long pictureTime(String id) {
        return resources == null ? 0 : modified(pictureFile(id));
    }

    /** When {@code constant}'s shot was written, 0 for none: a retake changes it, and so does another look picked. */
    long shotTime(String constant) {
        return shotCheck(constant).getAsLong();
    }

    /** {@link #shotTime}, asked of the card and the look shown now and answered on any thread. */
    LongSupplier shotCheck(String constant) {
        Card card = card(constant).orElse(null);
        String look = looks.get(constant);
        return () -> resources == null || card == null ? 0 : modified(shotFile(card, look));
    }

    /** Shows {@code constant} in its look {@code look} on its card and the panel's shot; blank for its plain look. */
    void look(String constant, String look) {
        if (look == null || look.isBlank()) looks.remove(constant);
        else looks.put(constant, look);
    }

    /**
     * {@code constant}'s shot as drawn: that of the look picked, else its own, as its card's Java names them; null when
     * it names none.
     */
    private Path shotFile(String constant) {
        return card(constant).map(card -> shotFile(card, looks.get(constant))).orElse(null);
    }

    /** {@code card}'s shot in its look {@code look} (null: its plain one), on any thread. */
    private Path shotFile(Card card, String look) {
        return Optional.ofNullable(card.shots().get(look == null ? "" : look))
                .flatMap(shot -> ScreenShots.inResources(resources, shot)).filter(Files::isRegularFile)
                .or(() -> ScreenShots.inResources(resources, card.shot(null))).orElse(null);
    }

    private Optional<Card> card(String constant) {
        return cards.stream().filter(c -> c.constant().equals(constant)).findFirst();
    }

    /**
     * {@code constant}'s whole-screen shot ({@link ScreenShots}) at {@code width}, in a box of the shot's own shape so
     * a card measures the same before and after it loads; empty while the screen has none.
     */
    Optional<Node> shot(String constant, double width) {
        if (resources == null) return Optional.empty();
        // A frame takes ~50 ms to read: read with the window shown, not before (1.7 s for Firestone's 36, 2026-10-16),
        // the card sized meanwhile by the file's header.
        Size size = ScreenShots.size(shotFile(constant));
        return image(constant, width, !loadNow).map(image -> shot(image, width, size.width() > 0 && size.height() > 0
                ? Math.round(width * size.height() / size.width()) : heightAt(image, width)));
    }

    /** The small picture of the "?" card {@code id}, cropped as a shot is, inside the edge; empty with none. */
    private Optional<Node> unknownShot(String id) {
        return unknownOf(id).flatMap(ScreenCanvas::picture).map(image -> {
            ImageView view = new ImageView();
            view.setFitWidth(GroupLayout.CARD_WIDTH - 2 * UNKNOWN_EDGE);
            view.setFitHeight(GroupLayout.PICTURE_HEIGHT - 2 * UNKNOWN_EDGE);
            view.setSmooth(true);
            cropped(view, image);
            return clipped(view, UNKNOWN_EDGE);
        });
    }

    /** {@code unknown}'s small picture; empty when it has none. */
    static Optional<Image> picture(UnknownScreen unknown) {
        return unknown.shot().flatMap(shot -> {
            try {
                Image image = new Image(new ByteArrayInputStream(Base64.getDecoder().decode(shot.png())));
                return image.isError() ? Optional.empty() : Optional.of(image);
            } catch (IllegalArgumentException broken) {
                return Optional.empty();    // no base 64: a file edited by hand
            }
        });
    }

    /** {@code view} in a card's picture, {@code edge} in from the card's sides, its corners round. */
    private static StackPane clipped(ImageView view, double edge) {
        Rectangle round = new Rectangle(edge, edge, GroupLayout.CARD_WIDTH - 2 * edge,
                GroupLayout.PICTURE_HEIGHT - 2 * edge);
        round.setArcWidth(12);
        round.setArcHeight(12);
        StackPane box = new StackPane(view);
        box.getStyleClass().add("screen-card-shot");
        sized(box, GroupLayout.CARD_WIDTH, GroupLayout.PICTURE_HEIGHT);
        box.setClip(round);
        return box;
    }

    /** {@code constant}'s shot cropped to its card's picture, kept for {@link #sharpenShown}; empty while it has none. */
    private Optional<Node> cardShot(String constant) {
        cardShots.remove(constant);
        if (resources == null) return Optional.empty();
        Size size = ScreenShots.size(shotFile(constant));
        // A wide shot fills the card's height and is cut at its sides: it is read as wide as it would be whole.
        double whole = size.width() > 0 && size.height() > 0 ? Math.max(GroupLayout.CARD_WIDTH,
                GroupLayout.PICTURE_HEIGHT * size.width() / size.height()) : GroupLayout.PICTURE_HEIGHT * 16 / 9;
        return image(constant, whole, !loadNow).map(image -> {
            ImageView view = new ImageView();
            view.setFitWidth(GroupLayout.CARD_WIDTH);
            view.setFitHeight(GroupLayout.PICTURE_HEIGHT);
            view.setSmooth(true);
            cropped(view, image);
            StackPane box = clipped(view, 0);
            cardShots.put(constant, new CardShot(view, image, whole, size.width()));
            return box;
        });
    }

    /** Shows the part of {@code image} that fills a card's picture, once it is read. */
    private static void cropped(ImageView view, Image image) {
        view.setImage(image);
        if (image.getWidth() > 0) {
            crop(view, image);
            return;
        }
        image.progressProperty().addListener((o, was, is) -> {
            if (is.doubleValue() >= 1 && view.getImage() == image) crop(view, image);
        });
    }

    private static void crop(ImageView view, Image image) {
        Box part = crop(image.getWidth(), image.getHeight());
        view.setViewport(new Rectangle2D(part.x(), part.y(), part.width(), part.height()));
    }

    /** The biggest part of a {@code width} × {@code height} shot of a card's picture's shape: the middle, near the top. */
    static Box crop(double width, double height) {
        double shape = GroupLayout.CARD_WIDTH / GroupLayout.PICTURE_HEIGHT;
        double w = Math.min(width, height * shape);
        double h = Math.min(height, width / shape);
        return new Box((width - w) / 2, (height - h) * CROP_DOWN, w, h);
    }

    /**
     * A card's shot view, the image its card read first, how wide the whole shot would draw, and the frame's width
     * (0 while unknown).
     */
    private record CardShot(ImageView view, Image base, double whole, int frameWidth) {}

    /**
     * Reads each card shot the view shows again at the size the zoom draws it, up to the whole frame, and gives the
     * cards out of view or drawn no bigger than they were read their first image back: only the cards on screen hold
     * a big copy.
     */
    private void sharpenShown() {
        if (resources == null || graph.getScene() == null) return;
        double screen = graph.getScene().getWindow() == null ? 1 : graph.getScene().getWindow().getOutputScaleX();
        double scale = graph.zoomProperty().get() * screen;
        Bounds seen = graph.localToScene(graph.getLayoutBounds());
        cardShots.forEach((constant, shot) -> {
            ImageView view = shot.view();
            // A first image still loading has no width yet: it was asked for at twice the card's.
            double base = shot.base().getWidth() > 0 ? shot.base().getWidth() : shot.whole() * 2;
            double frame = shot.frameWidth() > 0 ? shot.frameWidth() : base;
            double wanted = readWidth(shot.whole() * scale, base, frame);
            boolean shown = view.getScene() != null && view.localToScene(view.getBoundsInLocal()).intersects(seen);
            Image image = shown && wanted > base ? sharpImage(constant, wanted, frame).orElse(shot.base()) : shot.base();
            showWhenRead(view, image);
        });
    }

    /**
     * How wide to read a shot drawn {@code drawn} pixels wide, read {@code base} wide so far, of a frame {@code frame}
     * wide: the base doubled until it covers the drawing, never past the frame. Steps, so a small zoom reads nothing.
     */
    static double readWidth(double drawn, double base, double frame) {
        if (base <= 0) return frame;
        double width = base;
        while (width < drawn && width < frame) width *= 2;
        return Math.min(width, frame);
    }

    /** {@code constant}'s shot read {@code width} wide, whole at the frame's width, on a thread of its own. */
    private Optional<Image> sharpImage(String constant, double width, double frame) {
        Path file = shotFile(constant);
        long time = modified(file);
        if (time == 0) return Optional.empty();
        double read = width >= frame ? 0 : width;
        return Optional.of(sharp.computeIfAbsent(file.getFileName() + "@" + time + ":" + read,
                key -> new Image(file.toUri().toString(), read, 0, true, true, true)));
    }

    /**
     * Shows {@code image} on {@code view} once it is read: a copy still loading would blank the card. The view's last
     * wish wins, so a copy read after the view moved on is not shown.
     */
    private static void showWhenRead(ImageView view, Image image) {
        view.getProperties().put(WANTED, image);
        if (view.getImage() == image) return;
        if (image.getProgress() >= 1) {
            if (!image.isError()) cropped(view, image);
            return;
        }
        image.progressProperty().addListener((o, was, is) -> {
            if (is.doubleValue() >= 1 && !image.isError() && view.getProperties().get(WANTED) == image) {
                cropped(view, image);
            }
        });
    }

    private static Node shot(Image image, double width, double height) {
        return shotBox(shotView(image, width, height), width, height);
    }

    private static ImageView shotView(Image image, double width, double height) {
        ImageView view = new ImageView(image);
        view.setPreserveRatio(true);
        view.setFitWidth(width);
        view.setFitHeight(height);
        view.setSmooth(true);
        return view;
    }

    private static StackPane shotBox(ImageView view, double width, double height) {
        StackPane box = new StackPane(view);
        box.getStyleClass().add("screen-card-shot");
        box.setMinSize(width, height);
        box.setPrefSize(width, height);
        box.setMaxSize(width, height);
        return box;
    }

    /**
     * {@code constant}'s shot read for drawing at {@code width}, read on a thread of its own ({@code background}) or at
     * once; empty while it has none.
     */
    private Optional<Image> image(String constant, double width, boolean background) {
        if (resources == null) return Optional.empty();
        Path file = shotFile(constant);
        long time = modified(file);
        if (time == 0) return Optional.empty();
        // A card loads the game's frame at twice its width, crisp and small; the viewer loads it whole.
        double loaded = width < CARD_LOAD_LIMIT ? width * 2 : 0;
        // A whole frame is megabytes: the viewer's last one only is kept.
        if (loaded == 0) return Optional.of(whole.computeIfAbsent(file.getFileName() + "@" + time,
                key -> new Image(file.toUri().toString(), 0, 0, true, true)));
        // Keyed by how it reads too: the panel's boxes need a shot read whole, not a card's still loading.
        return Optional.of(thumbs.computeIfAbsent(SHOT_KEY + file.getFileName() + "@" + time + ":" + loaded
                        + (background ? "~" : ""),
                key -> new Image(file.toUri().toString(), loaded, 0, true, true, background)));
    }

    /** How tall {@code image} draws at {@code width}: its own shape; a game's usual 16:9 until it has read. */
    private static double heightAt(Image image, double width) {
        boolean read = image.getWidth() > 0 && image.getHeight() > 0;
        return Math.round(width * (read ? image.getHeight() / image.getWidth() : 9.0 / 16));
    }

    /** A box on a drawn shot, in the drawing's pixels. */
    record Box(double x, double y, double width, double height) {}

    /**
     * Where {@code place}, cut on a {@code frameWidth} × {@code frameHeight} frame, is on a shot drawn
     * {@code width} × {@code height}: the frame fitted into the shot whole and centred, as a frame of another shape
     * (the game's window resized since the cut) would show on it. At least 4 pixels a side, to be clicked.
     */
    static Box boxOn(Rect place, double frameWidth, double frameHeight, double width, double height) {
        double scale = Math.min(width / frameWidth, height / frameHeight);
        double left = (width - frameWidth * scale) / 2;
        double top = (height - frameHeight * scale) / 2;
        return new Box(left + place.x() * scale, top + place.y() * scale, Math.max(4, place.width() * scale),
                Math.max(4, place.height() * scale));
    }

    /** The places {@code input} is pressed, its picture boxed at {@code at}: there, or beside it, a spot or cells. */
    static List<Box> pressed(Input input, Box at) {
        if (!(input instanceof Button button) || !button.isBeside()) return List.of(at);
        // Offsets are in the picture's own size, so they hold at any scale; a large one loses nothing to whole pixels.
        double fine = 100;
        Rect found = new Rect((int) Math.round(at.x() * fine), (int) Math.round(at.y() * fine),
                (int) Math.round(at.width() * fine), (int) Math.round(at.height() * fine));
        return button.spots(found).stream().map(spot -> new Box(spot.x() / fine, spot.y() / fine,
                spot.width() / fine, spot.height() / fine)).toList();
    }

    /** Where {@code area} is while its anchor is boxed {@code anchor}: offsets and size in the anchor's own size. */
    static Box placeOn(Area area, Box anchor) {
        return new Box(anchor.x() + area.offsetX() * anchor.width(), anchor.y() + area.offsetY() * anchor.height(),
                Math.max(4, area.sizeX() * anchor.width()), Math.max(4, area.sizeY() * anchor.height()));
    }

    /** {@code node} drawn on {@code layer}: the legend shows and hides it by it. */
    static <N extends Node> N onLayer(N node, Layer layer) {
        node.getProperties().put(Layer.class, layer);
        return node;
    }

    /**
     * Custom data boxed {@code custom}, dashed, and a dotted line from its centre to the centre of {@code anchor}, the
     * picture it is measured from; the line takes no mouse, the box its caller's tooltip.
     */
    static List<Node> customOn(Box anchor, Box custom) {
        Rectangle box = new Rectangle(custom.x(), custom.y(), custom.width(), custom.height());
        box.getStyleClass().add("screen-shot-custom");
        Line line = new Line(custom.x() + custom.width() / 2, custom.y() + custom.height() / 2,
                anchor.x() + anchor.width() / 2, anchor.y() + anchor.height() / 2);
        line.getStyleClass().add("screen-shot-anchor-line");
        line.setMouseTransparent(true);
        return List.of(onLayer(box, new Custom()), onLayer(line, new Custom()));
    }

    /**
     * A spot, pressed beside {@code anchor} at {@code place}: a dashed circle at its press point, at least 8 px across
     * however small its place, and a dotted line from there to the centre of the anchor; the line takes no mouse.
     */
    static List<Node> spotOn(Box anchor, Box place) {
        double x = place.x() + place.width() / 2;
        double y = place.y() + place.height() / 2;
        Circle spot = new Circle(x, y, Math.max(4, Math.min(place.width(), place.height()) / 2));
        spot.getStyleClass().add("screen-shot-custom");
        Line line = new Line(x, y, anchor.x() + anchor.width() / 2, anchor.y() + anchor.height() / 2);
        line.getStyleClass().add("screen-shot-anchor-line");
        line.setMouseTransparent(true);
        return List.of(onLayer(spot, new Custom()), onLayer(line, new Custom()));
    }

    /** {@link #customOn}, its box hovered for {@code tip}. */
    private static List<Node> customOn(Box anchor, Box custom, String tip) {
        List<Node> drawn = customOn(anchor, custom);
        Tooltip.install(drawn.getFirst(), new Tooltip(tip));
        return drawn;
    }

    /**
     * The ⚓ in {@code anchor}'s top right corner, inside it so an anchor on the shot's edge keeps it on the shot:
     * custom data is measured from this picture.
     */
    static Node anchorMark(Box anchor) {
        Text mark = new Text(Math.max(anchor.x(), anchor.x() + anchor.width() - 10), anchor.y() + 1, "⚓");
        mark.setTextOrigin(VPos.TOP);
        mark.getStyleClass().add("screen-shot-anchor");
        mark.setMouseTransparent(true);
        return onLayer(mark, new Custom());
    }

    /** A marker boxed {@code at}: a double line, the second 3 pixels in, never clicked. */
    static List<Node> markerOn(Box at) {
        // A small marker keeps its inner line inside its outer one.
        double in = Math.min(3, Math.min(at.width(), at.height()) / 4);
        Rectangle outer = new Rectangle(at.x(), at.y(), at.width(), at.height());
        Rectangle inner = new Rectangle(at.x() + in, at.y() + in, Math.max(1, at.width() - 2 * in),
                Math.max(1, at.height() - 2 * in));
        // The inner line is dark, the outer light: the pair reads on a bright shot and a dark one alike.
        inner.getStyleClass().add("screen-shot-marker-inner");
        return List.of(outer, inner).stream().<Node>map(box -> {
            box.getStyleClass().add("screen-shot-marker");
            box.setMouseTransparent(true);
            return onLayer(box, new Markers());
        }).toList();
    }

    /** The layers the legend unticked, which {@link #shotWithInputs} draws hidden; changed by the legend. */
    Set<Layer> hidden() {
        return hidden;
    }

    /**
     * {@link #shot} with each of {@code rows} boxed where it is pressed ({@link #pressed}), its picture found on the
     * shot ({@code audit}), else, before the audit is made or for a picture it has not checked, where it was cut
     * ({@code cuts}, by picture); each box hands its
     * row to {@code onPick} when clicked. A box away from its picture's place is
     * dashed; a picture not on the shot is
     * listed under it. {@code onShot} runs on a click elsewhere on the shot (null: none). The input
     * whose field is {@code picked} is drawn picked (null: none). Each of {@code markers} (picture ids) is boxed in
     * the markers' double line, under the inputs and not clickable.
     * <p>
     * Each box is drawn in its owner's colour ({@link ShotLayers}): the screen's own rows, then its groups' parts
     * ({@link ScreenCards#groupRows}), each clicked as the screen's own is (its row's field the part's key,
     * {@code NAV_BAR.home}). Custom data, a
     * spot or a readout, is dashed and tied by a dotted line to the picture it is measured from, which carries ⚓.
     * Every node drawn carries its layer, and a layer in {@link #hidden()} is drawn hidden: the legend over the board
     * ({@link ShotLegend}) ticks each layer on or off, and what it unticked stays hidden through a redraw while the
     * canvas lives.
     */
    Optional<Node> shotWithInputs(String constant, ScreenGraph map, double width, List<Row> rows,
                                  List<String> markers, Map<String, FrameCut> cuts, Audit audit,
                                  String picked, Consumer<Row> onPick, Runnable onShot) {
        return shotWithInputs(constant, map, width, rows, markers, cuts, audit, picked, onPick, onShot, null);
    }

    /**
     * {@code constant}'s picture as the view beside the map draws it: its {@code parts} framed, every button boxed in
     * its part's colour and handed to {@code onPick} on a click. Dashed says one thing there, a frame whose real edge
     * is not known, so no box is; and neither readouts nor the big board's legend have a place on it.
     */
    Optional<Node> shotWithParts(String constant, ScreenGraph map, double width, List<Row> rows, List<String> markers,
                                 Map<String, FrameCut> cuts, Audit audit, String picked, List<Part> parts,
                                 Consumer<Row> onPick) {
        return shotWithInputs(constant, map, width, rows, markers, cuts, audit, picked, onPick, null, parts);
    }

    /** The size of {@code constant}'s picture, in the look shown; empty without one. */
    Optional<Size> shotSize(String constant) {
        Path file = resources == null ? null : shotFile(constant);
        return Optional.ofNullable(file).map(ScreenShots::size).filter(size -> size.width() > 0 && size.height() > 0);
    }

    /**
     * Where each input of {@code constant} is on its picture, in the picture's own pixels: where it is pressed, and a
     * scrolling area's own box. One the audit did not find there, or cut on no known place, has none.
     */
    Map<PartKey, Rect> places(String constant, ScreenGraph map, Map<String, FrameCut> cuts, Audit audit) {
        MapScreen screen = map.screens().get(constant);
        Size size = screen == null ? null : shotSize(constant).orElse(null);
        if (size == null) return Map.of();
        Map<PartKey, Rect> places = new LinkedHashMap<>();
        screen.allInputs().forEach((key, input) -> {
            if (input instanceof Scrolling area) {
                AreaScroll.boxOn(area, audit, size.width(), size.height()).ifPresent(box -> places.put(key, box));
                return;
            }
            ImageTemplate picture = MapScreen.pictureOf(input);
            if (picture == null) return;
            Optional<Spot> spot = audit == null ? Optional.empty() : audit.of(picture.id());
            if (spot.isPresent() && spot.get().where() == Where.MISSING) return;
            Optional<Box> at = spot.map(Spot::at).map(box -> boxOn(box, size.width(), size.height(), size.width(),
                    size.height())).or(() -> cutBox(cuts.get(picture.id()), size.width(), size.height(), size.width(),
                    size.height()));
            at.flatMap(box -> pressed(input, box).stream().map(ScreenCanvas::rect).reduce(ScreenCards::union))
                    .ifPresent(box -> places.put(key, box));
        });
        return places;
    }

    /**
     * Where each of {@code rows}' parts in an area's views is, in the picture's own pixels: its place in its own view,
     * which the area may not be showing.
     */
    Map<PartKey, Rect> placesInViews(String constant, ScreenGraph map, List<Row> rows, Audit audit) {
        Size size = shotSize(constant).orElse(null);
        if (size == null) return Map.of();
        Map<PartKey, Rect> places = new LinkedHashMap<>();
        for (AreaScroll.Viewed area : AreaScroll.viewed(map.screens().get(constant), rows, audit, size.width(),
                size.height(), resources)) {
            area.parts().values().stream().flatMap(List::stream).forEach(part -> {
                AreaScroll.Rect2D in = part.boxIn(area.box().width(), area.box().height());
                places.put(part.row().key(), rect(new Box(area.box().x() + in.x(), area.box().y() + in.y(),
                        in.width(), in.height())));
            });
        }
        return places;
    }

    /** {@code changed} is run each time an area shows another of its views. */
    void onView(Runnable changed) {
        onView = changed;
    }

    private static Rect rect(Box box) {
        return new Rect((int) Math.round(box.x()), (int) Math.round(box.y()), (int) Math.round(box.width()),
                (int) Math.round(box.height()));
    }

    /** {@code parts} null: each box in its layer's colour. */
    private Optional<Node> shotWithInputs(String constant, ScreenGraph map, double width, List<Row> rows,
                                          List<String> markers, Map<String, FrameCut> cuts, Audit audit,
                                          String picked, Consumer<Row> onPick, Runnable onShot,
                                          List<Part> parts) {
        MapScreen screen = map.screens().get(constant);
        BiConsumer<Row, MouseEvent> clicked = (row, e) -> {
            onPick.accept(row);
            e.consume();
        };
        List<Row> groupRows = ScreenCards.groupRows(map, constant);
        int shotWidth = resources == null ? 0 : ScreenShots.size(shotFile(constant)).width();
        // One read: the shot and its boxes are of the same file, rewritten meanwhile or not.
        return image(constant, width, false).map(image -> {
            double height = heightAt(image, width);
            Node shot = shot(image, width, height);
            // The shot is the game's frame: its height is its width in the shot's own shape.
            double shotHeight = shotWidth * height / width;
            Pane boxes = new Pane();
            boxes.setPrefSize(width, height);
            boxes.setMaxSize(width, height);
            FlowPane missing = new FlowPane(6, 4);
            // A surveyed area is drawn through its whole content, its parts at their places in it (layout B).
            List<AreaScroll.Drawn> areas = AreaScroll.of(screen, rows, audit, shotWidth,
                    (int) Math.round(shotHeight), resources);
            Map<String, Box> areaBoxes = new LinkedHashMap<>();
            for (AreaScroll.Drawn area : areas) {
                Box areaBox = boxOn(area.box(), shotWidth, shotHeight, width, height);
                areaBoxes.put(area.field(), areaBox);
                boxes.getChildren().add(ScreenParts.onPart(onLayer(AreaScroll.node(area, areaBox, picked, clicked),
                        new Own()), areaPart(parts, area.field())));
            }
            AreaScroll.passWheel(boxes);
            // An area surveyed as views shows one view over its box, every view in its strip under the shot (2026-12-08).
            List<AreaScroll.Viewed> viewed = AreaScroll.viewed(screen, rows, audit, shotWidth,
                    (int) Math.round(shotHeight), resources);
            List<Node> viewStrips = new ArrayList<>();
            for (AreaScroll.Viewed area : viewed) {
                Box areaBox = boxOn(area.box(), shotWidth, shotHeight, width, height);
                areaBoxes.put(area.field(), areaBox);
                String key = constant + "/" + area.field();
                // The view last shown wins a redraw, a pick's or a click's; the pick decides only the first drawing.
                AreaScroll.Views views = AreaScroll.views(area, areaBox,
                        AreaScroll.shown(area, shownViews.containsKey(key) ? null : picked, shownViews.get(key)),
                        picked, clicked,
                        view -> {
                            shownViews.put(key, view);
                            onView.run();
                        },
                        // Nothing said yet which view to show: the one the picture itself shows.
                        shownViews.containsKey(key) || AreaScroll.holds(area, picked) ? null
                                : new AreaScroll.Seen(image, new Rectangle2D(
                                        area.box().x() * image.getWidth() / shotWidth,
                                        area.box().y() * image.getHeight() / shotHeight,
                                        area.box().width() * image.getWidth() / shotWidth,
                                        area.box().height() * image.getHeight() / shotHeight)), key.equals(keyedArea),
                        keyed -> keyedArea = keyed ? key : key.equals(keyedArea) ? null : keyedArea);
                boxes.getChildren().add(ScreenParts.onPart(onLayer(views.over(), new Own()),
                        areaPart(parts, area.field())));
                viewStrips.add(views.strip());
            }
            // A part seen inside a surveyed area but not placed in it (saved before the survey): listed, never boxed
            // still over content that scrolls under it.
            Map<String, FlowPane> unplaced = new LinkedHashMap<>();
            // Where a picture is on the shot: found there by the audit, else where it was cut; nowhere when the audit
            // found it missing.
            Function<String, Optional<Box>> found = picture -> {
                Optional<Spot> spot = audit == null ? Optional.empty() : audit.of(picture);
                if (spot.isPresent() && spot.get().where() == Where.MISSING) return Optional.empty();
                return spot.isPresent() && spot.get().at() != null && shotWidth > 0 && shotHeight > 0
                        ? Optional.of(boxOn(spot.get().at(), shotWidth, shotHeight, width, height))
                        : cutBox(cuts.get(picture), shotWidth, shotHeight, width, height);
            };
            // Over an area's own content, under every box.
            for (Part part : parts == null ? List.<Part>of() : parts) {
                part.frame().ifPresent(frame -> boxes.getChildren().add(frame(part, frame, boxOn(frame.box(),
                        shotWidth, shotHeight, width, height))));
            }
            // The markers go here, under the inputs, once the inputs boxed say which markers their boxes already show:
            // each such marker by the layer of the input boxed on it.
            int markersAt = boxes.getChildren().size();
            Map<String, Layer> boxedMarkers = new HashMap<>();
            // Each picture custom data is measured from carries one ⚓, however many hang on it.
            Set<String> anchored = new HashSet<>();
            // A row's layer by its key, never by its input: an own field may hold a group's very part.
            Map<Row, Layer> layers = new LinkedHashMap<>();
            rows.forEach(row -> layers.put(row, new Own()));
            Set<Input> ownInputs = Collections.newSetFromMap(new IdentityHashMap<>());
            rows.forEach(row -> map.input(constant, row.key()).ifPresent(ownInputs::add));
            Map<String, Layer> groupOf = ShotLayers.groupLayers(screen);
            for (Row row : groupRows) {
                // Drawn once, as the screen's own.
                if (map.input(constant, row.key()).filter(ownInputs::contains).isEmpty()) layers.put(row, groupOf.get(row.field()));
            }
            for (Map.Entry<Row, Layer> entry : layers.entrySet()) {
                Row row = entry.getKey();
                Layer layer = entry.getValue();
                Input input = map.input(constant, row.key()).orElse(null);
                if (input == null || row.picture() == null || AreaScroll.inOne(areas, row)
                        || AreaScroll.inViews(viewed, row)) {
                    continue;
                }
                Optional<Spot> spot = audit == null ? Optional.empty() : audit.of(row.picture());
                if (spot.isPresent() && spot.get().where() == Where.MISSING) {
                    Label gone = new Label(row.label());
                    gone.getStyleClass().addAll("screen-shot-missing", "screen-shot-open");
                    Tooltip.install(gone, new Tooltip(row.label() + ": its picture is not on this shot"
                            + (spot.get().area() != null ? "; it is scrolled out of its list."
                            : spot.get().sure() ? "." : "; it comes and goes, or is another look.")));
                    gone.setOnMouseClicked(e -> clicked.accept(row, e));
                    missing.getChildren().add(onLayer(gone, layer));
                    continue;
                }
                Box at;
                if (spot.isPresent() && spot.get().at() != null && shotWidth > 0 && shotHeight > 0) {
                    // Found on the shot, in the shot's own pixels.
                    at = boxOn(spot.get().at(), shotWidth, shotHeight, width, height);
                } else {
                    Optional<Box> cut = cutBox(cuts.get(row.picture()), shotWidth, shotHeight, width, height);
                    if (cut.isEmpty()) continue;
                    at = cut.get();
                }
                List<Box> places = pressed(input, at);
                Part part = parts == null ? null : ScreenParts.holding(parts, row.key()).orElse(null);
                // A button the area does not hold, a bar's, stays where it is while the area moves under it.
                boolean still = part != null && part.kind() != ScreenParts.Kind.SCROLLS;
                Optional<String> inArea = still ? Optional.empty() : places.stream()
                        .map(place -> AreaScroll.over(areaBoxes, place)).flatMap(Optional::stream).findFirst();
                if (inArea.isPresent()) {
                    Label loose = new Label(row.label());
                    loose.getStyleClass().addAll("screen-shot-missing", "screen-shot-open");
                    Tooltip.install(loose, new Tooltip(row.label() + ": inside " + inArea.get() + " but not placed in "
                            + "its content, so a run does not scroll to it. Save it again to place it."));
                    loose.setOnMouseClicked(e -> clicked.accept(row, e));
                    unplaced.computeIfAbsent(inArea.get(), k -> new FlowPane(6, 4)).getChildren()
                            .add(onLayer(loose, layer));
                    continue;
                }
                if (parts != null) {
                    String name = ScreenParts.plain(row.key().field());
                    for (Box place : places) {
                        Rectangle box = rowBox(place, row, partStyle(part), false, name, picked, clicked);
                        if (part != null && part.open().filter(row.key()::equals).isPresent()) {
                            box.getStyleClass().add("screen-shot-box-open");
                        }
                        boxes.getChildren().add(ScreenParts.onPart(box, part));
                    }
                    continue;
                }
                String tip = row.label() + ": " + row.result();
                boolean away = spot.isPresent() && spot.get().where() == Where.ELSEWHERE;
                if (away) {
                    tip += "\nIt sits " + (spot.get().place() == null ? "here"
                            : spot.get().dx() + "," + spot.get().dy() + " px from its place") + ": its picture's place "
                            + "is elsewhere.";
                }
                String style = ShotLayers.style(map, layer);
                if (!ShotLayers.isSpot(input)) {
                    // Its picture is a marker too, at the same place: this box shows both, the marker drawn no more.
                    boolean beside = input instanceof Button button && button.isBeside();
                    if (markers.contains(row.picture()) && !beside) {
                        boxedMarkers.putIfAbsent(row.picture(), layer);
                        tip += "\nAlso the marker: " + row.picture() + " tells this screen.";
                    }
                    for (Box place : places) {
                        boxes.getChildren().add(onLayer(rowBox(place, row, style, away, tip, picked,
                                clicked), layer));
                    }
                    continue;
                }
                // A spot: its picture is the anchor, outlined once in its owner's colour and never clicked (a button
                // on that picture keeps its own box), and each place pressed beside it custom data tied to it.
                if (anchored.add(row.picture())) {
                    Rectangle anchor = new Rectangle(at.x(), at.y(), at.width(), at.height());
                    anchor.getStyleClass().addAll("screen-shot-box", style);
                    if (away) anchor.getStyleClass().add("screen-shot-box-away");
                    anchor.setMouseTransparent(true);
                    // The ⚓ goes with its anchor's outline, hidden with its owner's layer.
                    boxes.getChildren().addAll(onLayer(anchor, layer), onLayer(anchorMark(at), layer));
                }
                for (Box place : places) {
                    List<Node> custom = spotOn(at, place);
                    Node spotBox = custom.getFirst();
                    Tooltip.install(spotBox, new Tooltip(row.label() + ": custom data, pressed beside "
                            + row.picture()));
                    pickable(spotBox, row.field(), "screen-shot-box-picked", picked);
                    spotBox.setOnMouseClicked(e -> clicked.accept(row, e));
                    boxes.getChildren().addAll(custom);
                }
            }
            List<Node> markerBoxes = new ArrayList<>();
            for (String marker : markers) {
                Layer under = boxedMarkers.get(marker);
                found.apply(marker).ifPresent(b -> markerOn(b).forEach(node -> markerBoxes.add(under == null ? node
                        : ShotLegend.under(node, under))));
            }
            boxes.getChildren().addAll(markersAt, markerBoxes);
            for (ShotLayers.Measured readout : parts != null ? List.<ShotLayers.Measured>of()
                    : ShotLayers.readouts(map, constant)) {
                Area area = readout.readout().area();
                String tip = readout.label() + ": custom data, reads " + readout.readout().label() + ", measured from ";
                if (area.isOfFrame()) {
                    if (shotWidth <= 0 || shotHeight <= 0) continue;
                    // Measured from the frame: no picture to tie it to.
                    Box frame = boxOn(new Rect(0, 0, shotWidth, (int) Math.round(shotHeight)), shotWidth, shotHeight,
                            width, height);
                    boxes.getChildren().add(customOn(frame, placeOn(area, frame), tip + "the frame").getFirst());
                    continue;
                }
                String anchor = area.anchor().id();
                // An anchor found nowhere places nothing.
                found.apply(anchor).ifPresent(at -> {
                    boxes.getChildren().addAll(customOn(at, placeOn(area, at), tip + anchor));
                    if (anchored.add(anchor)) boxes.getChildren().add(anchorMark(at));
                });
            }
            StackPane layered = new StackPane(shot, boxes);
            layered.setMaxSize(width, height);
            if (onShot != null) {
                layered.setOnMouseClicked(e -> onShot.run());
                layered.getStyleClass().add("screen-shot-open");
            }
            if (parts == null) ShotLegend.apply(boxes, hidden);
            // The list under the view's picture names every button, those not on the picture too.
            if (parts != null) {
                missing.getChildren().clear();
                unplaced.clear();
            }
            if (missing.getChildren().isEmpty() && unplaced.isEmpty() && viewStrips.isEmpty()) return layered;
            VBox shotAndMissing = new VBox(4, layered);
            shotAndMissing.setMaxWidth(width);
            shotAndMissing.getChildren().addAll(viewStrips);
            if (!missing.getChildren().isEmpty()) shotAndMissing.getChildren().add(listed("Not on this shot:", missing,
                    width));
            unplaced.forEach((field, list) -> shotAndMissing.getChildren().add(listed("Not placed in " + field + ":",
                    list, width)));
            return shotAndMissing;
        });
    }

    /**
     * {@code row}'s box at {@code place}, in its owner's {@code style} and dimmed by its state, dashed when
     * {@code away}, hovered for {@code tip}; clicked to {@code clicked}, a group's part as the screen's own.
     */
    private static Rectangle rowBox(Box place, Row row, String style, boolean away, String tip, String picked,
                                    BiConsumer<Row, MouseEvent> clicked) {
        Rectangle box = new Rectangle(place.x(), place.y(), place.width(), place.height());
        box.getStyleClass().addAll("screen-shot-box", style, "screen-shot-box-" + row.state().name()
                .toLowerCase(Locale.ROOT));
        if (away) box.getStyleClass().add("screen-shot-box-away");
        pickable(box, row.field(), "screen-shot-box-picked", picked);
        Tooltip.install(box, new Tooltip(tip));
        box.setOnMouseClicked(e -> clicked.accept(row, e));
        return box;
    }

    /** {@code part}'s {@code frame} at {@code at}: seen, never clicked. */
    private static Rectangle frame(Part part, ScreenParts.Frame frame, Box at) {
        Rectangle drawn = new Rectangle(at.x(), at.y(), at.width(), at.height());
        drawn.getStyleClass().addAll("screen-part-frame", partStyle(part));
        if (frame.guessed()) drawn.getStyleClass().add("screen-part-frame-guessed");
        drawn.setMouseTransparent(true);
        return ScreenParts.onPart(drawn, part);
    }

    /** The part of {@code parts} (null: none) that is the scrolling area {@code field}. */
    private static Part areaPart(List<Part> parts, String field) {
        return parts == null ? null : ScreenParts.holding(parts, PartKey.own(field)).orElse(null);
    }

    private static String partStyle(Part part) {
        return ScreenParts.style(part == null ? ScreenParts.Kind.ONLY_HERE : part.kind());
    }

    /** {@code list} under the shot, headed {@code title}, no wider than {@code width}. */
    private static FlowPane listed(String title, FlowPane list, double width) {
        Label head = new Label(title);
        head.getStyleClass().add("screen-shot-missing-title");
        list.getChildren().addFirst(head);
        list.setMaxWidth(width);
        return list;
    }

    /** What a box drawn by {@link #shotWithInputs} is of: its input's field, and its style picked. */
    record Pickable(String field, String style) {}

    /** {@code node}, drawn for the input {@code field}, styled {@code style} while it is {@code picked}. */
    static void pickable(Node node, String field, String style, String picked) {
        node.getProperties().put(Pickable.class, new Pickable(field, style));
        if (field.equals(picked)) node.getStyleClass().add(style);
    }

    /**
     * Every box in {@code drawn}, a shot {@link #shotWithInputs} drew, styled as one drawn with
     * {@code picked} picked (null: none): a pick changes the shot shown, never draws it again (2026-10-22).
     */
    static void repick(Node drawn, String picked) {
        // A viewed area shows the view of the part picked first, so the boxes restyled below are that view's.
        AreaScroll.repick(drawn, picked);
        if (drawn.getProperties().get(Pickable.class) instanceof Pickable p) {
            boolean on = p.field().equals(picked);
            if (on && !drawn.getStyleClass().contains(p.style())) drawn.getStyleClass().add(p.style());
            else if (!on) drawn.getStyleClass().remove(p.style());
        }
        // What a scroller shows is its content, a child of its skin only once shown.
        if (drawn instanceof ScrollPane scroll) {
            if (scroll.getContent() != null) repick(scroll.getContent(), picked);
        } else if (drawn instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) repick(child, picked);
        }
    }

    /** Where {@code cut} was cut, on a shot {@code width} by {@code height}; empty when it names no place. */
    private static Optional<Box> cutBox(FrameCut cut, double shotWidth, double shotHeight, double width,
                                        double height) {
        if (cut == null || cut.place() == null) return Optional.empty();
        // A picture that names no frame was cut on the game's frame, which the shot is, pixel for pixel.
        boolean framed = cut.frame() != null && cut.frame().width() > 0 && cut.frame().height() > 0;
        double frameWidth = framed ? cut.frame().width() : shotWidth;
        double frameHeight = framed ? cut.frame().height() : shotHeight;
        if (frameWidth <= 0 || frameHeight <= 0) return Optional.empty();
        return Optional.of(boxOn(cut.place(), frameWidth, frameHeight, width, height));
    }

    /** Selects {@code constant}'s card and brings it into view; false when the map has no such screen. */
    boolean select(String constant) {
        Optional<Card> card = card(constant);
        card.ifPresent(found -> {
            graph.selectedProperty().set(found);
            graph.centreOn(constant);
        });
        return card.isPresent();
    }

    /**
     * Whether a shot or a picture the cards draw came or changed since they were drawn: try_input, which_screen or a
     * retake saved a shot meanwhile, or crop_pictures recut a marker.
     */
    boolean filesChanged() {
        return filesCheck().getAsBoolean();
    }

    /**
     * {@link #filesChanged}, asked of the cards as drawn now and answered on any thread: the 1.5 s poll states every
     * card's shot and every picture drawn, some three hundred files for Firestone, off the FX thread.
     */
    BooleanSupplier filesCheck() {
        if (resources == null) return () -> false;
        List<Card> asked = cards.stream().filter(c -> !isUnmapped(c.constant())).toList();
        Map<String, String> picked = Map.copyOf(looks);
        Map<String, Long> times = Map.copyOf(drawnTimes);
        return () -> asked.stream().anyMatch(c -> modified(shotFile(c, picked.get(c.constant())))
                != times.getOrDefault(SHOT_KEY + c.constant(), 0L))
                || times.entrySet().stream().filter(e -> e.getKey().startsWith(PICTURE_KEY)).anyMatch(e ->
                modified(pictureFile(e.getKey().substring(PICTURE_KEY.length())))
                        != e.getValue());
    }

    private static long modified(Path file) {
        try {
            return file != null && Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() : 0;
        } catch (IOException gone) {
            return 0;
        }
    }

    // --- one edge ---

    /** A line or an arrow between boxes; one that opens several screens carries how many. */
    private Arrow arrow(Link link) {
        Arrow arrow = Arrow.solid(link.from(), link.to());
        Between pair = between.get(link);
        if (!link.failed().isEmpty() && (pair == null || pair.screens() < 2)) return arrow.withLook(Arrow.Look.FAILED);
        if (pair == null || pair.screens() < 2) return arrow;
        Label count = new Label(String.valueOf(pair.screens()));
        count.getStyleClass().add("screen-map-count");
        Map<String, String> groupOf = GroupLayout.groupOf(groups);
        List<String> opened = mainWays.values().stream().filter(way -> pair.from().equals(groupOf.get(way.from()))
                && pair.to().equals(groupOf.get(way.to())) && !away.contains(way.to()))
                .map(way -> shown(way.from()) + " opens " + shown(way.to())).toList();
        Tooltip.install(count, new Tooltip(String.join("\n", opened)));
        return arrow.withLabel(count);
    }
}
