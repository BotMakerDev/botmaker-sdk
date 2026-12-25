// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.toolkit.graph.GraphCanvas;
import com.botmaker.plugin.toolkit.graph.GraphCanvas.Arrow;
import com.botmaker.plugin.toolkit.graph.GraphLayout;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Direction;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Gaps;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Loops;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Placement;
import com.botmaker.plugin.toolkit.graph.GraphLayout.Pt;
import com.botmaker.plugin.toolkit.graph.LayeredLayout;
import com.botmaker.plugin.toolkit.graph.Routes;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.MapScreen;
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
import com.botmaker.sdk.plugin.map.ScreenCards.Strip;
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
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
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
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * The map drawn: one card per screen on the toolkit's {@link GraphCanvas}, laid out in ranks from the first screen by
 * every way between them, left to right or downward. Each entrance is a solid arrow carrying its input's picture;
 * another way in and a way back are dashed, and can be hidden; a way back runs back through the ranks it crosses. A
 * double-click folds away the screens a screen's entrances open, and back. Popups and screens no way reaches sit in a
 * grid below.
 *
 * <p>What a run reaches is lit ({@link #setHere}) with a short trail of the screens before it; the screen being tried
 * pulses ({@link #setTrying}).
 */
final class ScreenCanvas {

    /** A card's own node: a click on it, in the full window, shows its screen big. */
    static final String CARD_VIEW = "screen-card-view";
    static final String SHEET = Objects.requireNonNull(ScreenCanvas.class.getResource("screens.css")).toExternalForm();

    private static final double THUMB = 52;
    /** A card's whole-screen shot: the card's width less its border. */
    private static final double CARD_SHOT = 246;
    /** A shot drawn narrower than this is loaded at twice its width; a wider one whole. */
    private static final double CARD_LOAD_LIMIT = 600;
    /** How long a zoom or a pan rests before the cards it shows are read sharper, ms. */
    private static final double SHARPEN_MS = 250;
    /** The most card shots kept read sharper than a card's own: a whole frame is megabytes (8 MB at 1080 × 1920). */
    private static final int MOST_SHARP = 40;
    /** An image view's wish: the image it should show once that image is read. */
    private static final String WANTED = "screen-card-wanted";
    private static final double EDGE_THUMB = 22;
    private static final double RING = 15;
    private static final int TRAIL = 4;
    private static final Gaps GAPS = new Gaps(90, 28);

    private static final String SHOT_KEY = "screen:";
    private static final String PICTURE_KEY = "picture:";

    private static final PseudoClass HERE = PseudoClass.getPseudoClass("here");
    private static final PseudoClass WALKED = PseudoClass.getPseudoClass("walked");
    private static final PseudoClass TRYING = PseudoClass.getPseudoClass("trying");

    /** The most pictures and shots kept read: a long session's retakes and recuts drop the oldest. */
    private static final int MOST_IMAGES = 400;

    private final Path resources;
    private final ToIntFunction<String> frames;
    private final GraphCanvas<Card, Link> graph;
    private final Map<String, FadeTransition> pulses = new HashMap<>();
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
    /** The area whose views the arrow keys step through ({@code HOME/island}), kept across redraws; null when none. */
    private String keyedArea;
    private List<Card> cards = List.of();
    private List<Link> links = List.of();
    private String root;
    private LayoutMode mode = LayoutMode.LAYERED;
    private String trying;
    /** Pictures read before a card is drawn, not after: a drawing made off screen is taken at once. */
    private boolean loadNow;
    /** The map's size laid out each way, at the last layout: a resize asks again which fits the window. */
    private Map<Direction, Shape> shapes = Map.of();
    private Direction direction = Direction.RIGHT;
    /** Where the last layout put each card, before any was moved by hand. */
    private Placement laid = new Placement(Map.of(), Set.of(), 0);
    /** What the last layout was of, and what it gave each way. */
    private Laid lastLaid;
    private Map<Direction, Placement> lastEach = Map.of();
    private List<ScreenClusters.Group> lastGroups = List.of();
    /** Whether ELK failed on the last layout, and the toolkit's laid it out. */
    private boolean lastFellBack;
    private Consumer<Map<String, Point>> onMoved = moved -> {};
    /** How much bigger the other way must show the map before the map turns. */
    private static final double TURN = 1.15;

    /** How big a whole layout is. */
    record Shape(double width, double height) {}

    /** What a layout is of: the measured cards shown, every way, and what is set apart, first or folded away. */
    private record Laid(LayoutMode mode, List<GraphLayout.Card> shown, List<ElkLayout.Way> ways, Set<String> popups,
                        String root, Set<String> hidden) {}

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
        graph.setRules(Routes.Rules.DEFAULT.with(Loops.THROUGH));
        // ELK's first layout loads its classes, most of a second: done off the FX thread as the window opens.
        Thread.ofVirtual().name("elk-warm").start(ElkLayout::warm);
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
        // A window made wide or tall: the map is laid out the other way when that way now fits it better. Not while
        // cards are moved by hand: they stay where they were put.
        // A resize only: the bounds move on every scroll too, and each scroll asked again (2026-10-22, a pan's lag).
        graph.viewportProperty().addListener((o, was, is) -> {
            if (was != null && was.getWidth() == is.getWidth() && was.getHeight() == is.getHeight()) return;
            if (!shapes.isEmpty() && pins().isEmpty() && turns(shapes, direction, is.getWidth(), is.getHeight())) {
                redraw();
            }
        });
        graph.setOnMoved(moved -> onMoved.accept(corners(moved)));
        // A card's shot is read at twice its width, blurred once zoomed past that: the cards a resting view shows are
        // read again at the size they draw, up to the whole frame (2026-12-07, the user's call).
        sharpen.setOnFinished(e -> sharpenShown());
        graph.zoomProperty().addListener((o, was, is) -> sharpen.playFromStart());
        graph.viewportProperty().addListener((o, was, is) -> sharpen.playFromStart());
    }

    /** Lays the map out the way {@code mode} says from now on, drawn again when it is another than before. */
    void setMode(LayoutMode mode) {
        if (this.mode == mode) return;
        this.mode = mode;
        if (!cards.isEmpty()) redraw();
    }

    /**
     * Gives each card move to {@code onMoved}, as the corners to keep: the first move pins every card shown where it
     * is, so the map comes back as it was left whatever shape the window has then; a later one the moved cards, those
     * the drop pushed off and those shown that had no corner kept yet ({@code GraphCanvas.setOnMoved}).
     */
    void setOnMoved(Consumer<Map<String, Point>> onMoved) {
        this.onMoved = onMoved;
    }

    private Map<String, Point> corners(Map<String, Pt> moved) {
        Map<String, Pt> kept = new LinkedHashMap<>();
        if (pins().isEmpty()) kept.putAll(spread(laid));
        kept.putAll(moved);
        Map<String, Point> corners = new LinkedHashMap<>();
        kept.forEach((id, at) -> corners.put(id, new Point((int) Math.round(at.x()), (int) Math.round(at.y()))));
        return corners;
    }

    /**
     * The corners of {@code laid}'s shown cards that no other card shares: a layout never puts two cards on one
     * corner, so a shared one is a layout that collapsed, and pinned it would stack them there for good (SwordXStaff,
     * 2026-11-12: 48 screens kept at one corner, the map showing a handful). Those stay to the layout.
     */
    static Map<String, Pt> spread(Placement laid) {
        Map<Pt, Integer> uses = new HashMap<>();
        laid.at().forEach((id, at) -> {
            if (!laid.hidden().contains(id)) uses.merge(at, 1, Integer::sum);
        });
        Map<String, Pt> kept = new LinkedHashMap<>();
        laid.at().forEach((id, at) -> {
            if (!laid.hidden().contains(id) && uses.get(at) == 1) kept.put(id, at);
        });
        return kept;
    }

    /** The corners the cards were moved to, by constant. */
    private Map<String, Pt> pins() {
        Map<String, Pt> pins = new LinkedHashMap<>();
        for (Card card : cards) if (card.at() != null) pins.put(card.constant(), new Pt(card.at().x(), card.at().y()));
        return pins;
    }

    /**
     * Every way laid out by ELK the way {@link #mode} says, rightward and downward, keeping whichever shows bigger
     * in the window (the user's call, 2026-10-15: Home's twenty screens made a column a wide window showed small). In
     * Layered, not the entrances' tree alone: that hid the work, and drew every other way around the whole map
     * (2026-10-22). A folded screen hides what its entrances open; popups, and screens no way reaches, are packed
     * beside the rest. Should ELK fail on a map, the toolkit's layered layout places it instead, with the ways back
     * run through its ranks, and no group is boxed.
     *
     * @param solid the entrances, which {@link #links} holds already
     */
    private Placement arrange(List<GraphLayout.Card> cards, List<GraphLayout.Link> solid) {
        Set<String> hidden = foldedAway(links, folded, root);
        List<GraphLayout.Card> shown = cards.stream().filter(c -> !hidden.contains(c.id())).toList();
        Set<String> popups = new HashSet<>();
        for (Card card : this.cards) if (card.popup()) popups.add(card.constant());
        List<ElkLayout.Way> ways = links.stream()
                .map(l -> new ElkLayout.Way(l.from(), l.to(), l.entrance(), l.back())).toList();
        List<String> roots = root == null ? List.of() : List.of(root);
        // ELK takes tens of milliseconds a map: a redraw of the same cards and ways (a picture, a run's light) lays
        // nothing out again.
        Laid key = new Laid(mode, shown, ways, popups, root, hidden);
        boolean same = key.equals(lastLaid);
        List<ScreenClusters.Group> groups = same ? lastGroups
                : mode == LayoutMode.GROUPS ? ElkLayout.groups(shown, ways, popups) : List.of();
        Map<Direction, Placement> each = same ? lastEach : new EnumMap<>(Direction.class);
        Map<Direction, Shape> sized = new EnumMap<>(Direction.class);
        boolean fellBack = same && lastFellBack;
        for (Direction way : Direction.values()) {
            if (!each.containsKey(way)) {
                Placement ranked;
                try {
                    // Hub and Organic have no direction: laid out once, the same places both ways.
                    Placement unturned = mode.turns() ? null : each.get(Direction.values()[0]);
                    ranked = unturned != null ? unturned
                            : ElkLayout.arrange(mode, shown, ways, popups, root, way, GAPS, groups);
                } catch (RuntimeException | LinkageError e) {
                    ranked = LayeredLayout.arrange(shown, ways(links, popups), roots, way, GAPS, LayeredLayout.SWEEPS,
                            Loops.THROUGH);
                    fellBack = true;
                }
                each.put(way, new Placement(ranked.at(), hidden, ranked.crossings(), ranked.paths()));
            }
            sized.put(way, shape(each.get(way), cards));
        }
        // The toolkit's layout knows no groups: a box drawn round cards it put apart would hold others too.
        graph.setFrames(fellBack ? List.of() : frames(groups));
        lastLaid = key;
        lastEach = each;
        lastGroups = groups;
        lastFellBack = fellBack;
        boolean first = shapes.isEmpty();
        shapes = Map.copyOf(sized);
        Bounds view = graph.viewportProperty().get();
        double w = view == null ? 0 : view.getWidth(), h = view == null ? 0 : view.getHeight();
        if (first || pins().isEmpty() && turns(shapes, direction, w, h)) direction = better(shapes, w, h);
        graph.setDirection(direction);
        laid = each.get(direction);
        return laid;
    }

    /** Each group as a frame behind its cards, titled by the shown name of the screen it is named after. */
    private List<GraphCanvas.Frame> frames(List<ScreenClusters.Group> groups) {
        Map<String, String> names = new HashMap<>();
        for (Card card : cards) names.put(card.constant(), card.name());
        return groups.stream()
                .map(g -> new GraphCanvas.Frame(names.getOrDefault(g.name(), g.name()), g.screens())).toList();
    }

    /**
     * The ways that place the cards when ELK fails, in the order the toolkit's layout takes them: entrances, the other
     * ways on, then the ways back. None to or from a screen in {@code apart} (the popups, which open over any screen).
     */
    static List<GraphLayout.Link> ways(List<Link> links, Set<String> apart) {
        List<GraphLayout.Link> ways = new ArrayList<>();
        for (int pass = 0; pass < 3; pass++) {
            for (Link link : links) {
                int order = link.entrance() ? 0 : link.back() ? 2 : 1;
                if (order == pass && !apart.contains(link.from()) && !apart.contains(link.to())) {
                    ways.add(GraphLayout.Link.of(link.from(), link.to()));
                }
            }
        }
        return ways;
    }

    /**
     * The screens folds hide: each one an entrance opens from a folded screen, and on down; never {@code root}, and
     * never a folded screen by its own fold, which entrances in a ring away from the root would do, leaving no card
     * to unfold it by.
     */
    static Set<String> foldedAway(List<Link> links, Set<String> folded, String root) {
        Set<String> hidden = new LinkedHashSet<>();
        for (String fold : folded) {
            Set<String> seen = new HashSet<>(Set.of(fold));
            Deque<String> open = new ArrayDeque<>(List.of(fold));
            while (!open.isEmpty()) {
                String at = open.poll();
                for (Link link : links) {
                    if (link.entrance() && link.from().equals(at) && !link.to().equals(root) && seen.add(link.to())) {
                        hidden.add(link.to());
                        open.add(link.to());
                    }
                }
            }
        }
        return hidden;
    }

    /** How big {@code placed} is: the box round its shown cards. */
    static Shape shape(Placement placed, List<GraphLayout.Card> cards) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (GraphLayout.Card card : cards) {
            Pt at = placed.at().get(card.id());
            if (at == null || placed.hidden().contains(card.id())) continue;
            minX = Math.min(minX, at.x());
            minY = Math.min(minY, at.y());
            maxX = Math.max(maxX, at.x() + card.width());
            maxY = Math.max(maxY, at.y() + card.height());
        }
        return minX > maxX ? new Shape(0, 0) : new Shape(maxX - minX, maxY - minY);
    }

    /**
     * The way whose layout a {@code width} × {@code height} window shows at the bigger zoom; rightward on a tie, and
     * for a window not measured yet, as the map's window opens wider than tall.
     */
    static Direction better(Map<Direction, Shape> shapes, double width, double height) {
        Direction best = Direction.RIGHT;
        double bestZoom = -1;
        for (Direction way : Direction.values()) {
            double zoom = zoom(shapes, way, width, height);
            if (zoom > bestZoom + 1e-9) {
                best = way;
                bestZoom = zoom;
            }
        }
        return best;
    }

    /**
     * Whether the window now shows the other way's layout clearly bigger than {@code current}'s: by {@link #TURN} at
     * least, so a window near the tie, or one whose scrollbars come and go with the layout, does not flip it back.
     */
    static boolean turns(Map<Direction, Shape> shapes, Direction current, double width, double height) {
        Direction best = better(shapes, width, height);
        return best != current && zoom(shapes, best, width, height) > TURN * zoom(shapes, current, width, height);
    }

    /** The zoom a {@code width} × {@code height} window shows {@code way}'s whole layout at; -1 for no layout. */
    private static double zoom(Map<Direction, Shape> shapes, Direction way, double width, double height) {
        Shape shape = shapes.get(way);
        if (shape == null) return -1;
        double w = width > 0 ? width : 16;
        double h = height > 0 ? height : 9;
        return Math.min(w / Math.max(1, shape.width()), h / Math.max(1, shape.height()));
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

    /** Shows {@code cards} joined by {@code links}, ranked from {@code root} (null: from the screens nothing enters). */
    void show(List<Card> cards, List<Link> links, String root) {
        boolean onlyMoved = !this.cards.isEmpty() && onlyMoved(this.cards, cards) && links.equals(this.links)
                && Objects.equals(root, this.root);
        this.cards = List.copyOf(cards);
        this.links = List.copyOf(links);
        this.root = root;
        folded.retainAll(cards.stream().map(Card::constant).toList());
        // A drag read back: the canvas has the cards where they were dropped, so each card is not built again
        // (2026-10-22: every card's pictures drawn afresh after each drop). No pin left, as after Tidy, the layout
        // picks its way again.
        Map<String, Pt> pins = pins();
        if (onlyMoved && !pins.isEmpty()) graph.setPinned(pins);
        else redraw();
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
        graph.show(cards, links);
        light();
    }

    /**
     * Folds away what {@code constant}'s entrances open, or unfolds it: a double-click on its card, or its right-click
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

    /** The screens the tree opens from {@code constant}: its entrances' ends. */
    private List<String> below(String constant) {
        return links.stream().filter(l -> l.entrance() && l.from().equals(constant)).map(Link::to).toList();
    }

    /** Opens every fold above {@code constant} on the tree; whether one was folded. */
    private boolean reveal(String constant) {
        boolean opened = false;
        Set<String> seen = new HashSet<>();
        for (String at = constant; at != null && seen.add(at); ) {
            String now = at;
            at = links.stream().filter(l -> l.entrance() && l.to().equals(now)).map(Link::from).findFirst()
                    .orElse(null);
            if (at != null) opened |= folded.remove(at);
        }
        return opened;
    }

    /** Brings {@code constant}'s card into view, opening the folds above it: a run reached it. */
    void centreOn(String constant) {
        if (reveal(constant)) redraw();
        graph.centreOn(constant);
    }

    /** Lights {@code constant} as the screen a run is on, the ones before it as its trail; null clears it all. */
    void setHere(String constant) {
        if (constant == null) {
            trail.clear();
        } else if (!constant.equals(trail.peekFirst())) {
            trail.remove(constant);
            trail.addFirst(constant);
            while (trail.size() > TRAIL) trail.removeLast();
        }
        light();
    }

    /** Pulses {@code constant} while it is tried; null stops it. */
    void setTrying(String constant) {
        trying = constant;
        light();
    }

    private void light() {
        for (Card card : cards) {
            Node view = graph.cardOf(card.constant());
            if (view != null && pulses.containsKey(card.constant())) light(card.constant(), view);
        }
    }

    /** Lights one card as the run and the tries say. */
    private void light(String constant, Node view) {
        String here = trail.peekFirst();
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
        Label name = new Label(card.name());
        name.getStyleClass().add("screen-card-name");
        name.setMinWidth(0);

        VBox middle = new VBox(5, name, pills(card));
        middle.setMinWidth(0);
        HBox.setHgrow(middle, Priority.ALWAYS);

        HBox body = new HBox(10, screenThumb(card, THUMB, "screen-card-thumb"), middle, ring(card));
        body.setAlignment(Pos.CENTER_LEFT);
        body.setPadding(new Insets(8, 10, 9, 8));

        Region bar = new Region();
        bar.getStyleClass().add("screen-card-bar");
        bar.setMinHeight(4);
        VBox face = new VBox(bar);
        // What the card draws is what a newer file is checked against: the panel's own shots leave it be.
        if (resources != null) drawnTimes.put(SHOT_KEY + card.constant(), shotTime(card.constant()));
        cardShot(card.constant()).ifPresent(face.getChildren()::add);
        face.getChildren().add(body);
        face.getStyleClass().add("screen-card");
        face.pseudoClassStateChanged(PseudoClass.getPseudoClass(card.state().name().toLowerCase(Locale.ROOT)), true);
        face.pseudoClassStateChanged(PseudoClass.getPseudoClass("conditional"), card.conditional());
        face.pseudoClassStateChanged(PseudoClass.getPseudoClass("popup"), card.popup());
        face.setPrefWidth(250);
        face.setMaxWidth(250);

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
        if (folded.contains(card.constant())) badges.getChildren().add(badge("⊕", MapGuide.FOLDED));

        StackPane view = new StackPane(halo, face, badges);
        view.getStyleClass().add(CARD_VIEW);
        StackPane.setAlignment(badges, Pos.TOP_RIGHT);
        StackPane.setMargin(halo, new Insets(-5));
        Tooltip.install(view, new Tooltip(card.name() + " — Screens." + card.constant() + "\n" + card.tried() + " of "
                + card.inputs() + " inputs tried. Its right-click menu folds what is below it (in the overlay's "
                + "pane, a double-click)."));
        // The canvas builds a card again whenever it lays out (a theme switch too), so the old one's pulse is
        // stopped and the new one lit at once.
        FadeTransition was = pulses.put(card.constant(), pulse);
        if (was != null) was.stop();
        light(card.constant(), view);
        return view;
    }

    /** {@code card}'s pills ({@link ScreenCards#pills}), as the card and the side panel show them. */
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

    /** Inputs tried out of all, as a ring with the count in it. */
    private static Node ring(Card card) {
        double side = RING * 2 + 6;
        Arc track = new Arc(side / 2, side / 2, RING, RING, 90, 360);
        track.setType(ArcType.OPEN);
        track.getStyleClass().add("screen-ring-track");
        double share = card.inputs() == 0 ? 0 : (double) card.tried() / card.inputs();
        Arc done = new Arc(side / 2, side / 2, RING, RING, 90, -360 * share);
        done.setType(ArcType.OPEN);
        done.getStyleClass().add("screen-ring-done");
        // In a plain pane, which leaves a shape where it is: a stack pane would centre a short arc by its bounds.
        Pane arcs = new Pane(track, done);
        arcs.setMinSize(side, side);
        arcs.setPrefSize(side, side);
        arcs.setMaxSize(side, side);
        Label count = new Label(card.tried() + "/" + card.inputs());
        count.getStyleClass().add("screen-ring-count");
        return new StackPane(arcs, count);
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

    /** The picture {@code id}'s size as cut, one frame of a moving one, in the game's pixels; empty when not cut. */
    Size pictureSize(String id) {
        if (resources == null) return new Size();
        Size file = ScreenShots.size(pictureFile(id));
        int count = frames.applyAsInt(id);
        return count > 1 && file.width() % count == 0 ? new Size(file.width() / count, file.height()) : file;
    }

    /** When the picture {@code id} was written, 0 for none: a recut changes it. */
    long pictureTime(String id) {
        return resources == null ? 0 : modified(pictureFile(id));
    }

    /** When {@code constant}'s shot was written, 0 for none: a retake changes it, and so does another look picked. */
    long shotTime(String constant) {
        return resources == null ? 0 : modified(shotFile(constant));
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
        String look = looks.get(constant);
        String shot = cards.stream().filter(c -> c.constant().equals(constant)).findFirst()
                .map(card -> card.shots().containsKey(look == null ? "" : look)
                        && Files.isRegularFile(resources.resolve(card.shot(look))) ? card.shot(look) : card.shot(null))
                .orElse(null);
        return shot == null ? null : resources.resolve(shot);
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

    /** {@code constant}'s shot on its card, as {@link #shot(String, double)}, kept for {@link #sharpenShown}. */
    private Optional<Node> cardShot(String constant) {
        cardShots.remove(constant);
        if (resources == null) return Optional.empty();
        Size size = ScreenShots.size(shotFile(constant));
        return image(constant, CARD_SHOT, !loadNow).map(image -> {
            double height = size.width() > 0 && size.height() > 0
                    ? Math.round(CARD_SHOT * size.height() / size.width()) : heightAt(image, CARD_SHOT);
            ImageView view = shotView(image, CARD_SHOT, height);
            cardShots.put(constant, new CardShot(view, image, size.width()));
            return shotBox(view, CARD_SHOT, height);
        });
    }

    /** A card's shot view, the image its card read first, and the frame's width (0 while unknown). */
    private record CardShot(ImageView view, Image base, int frameWidth) {}

    /**
     * Reads each card shot the view shows again at the size the zoom draws it, up to the whole frame, and gives the
     * cards out of view or drawn no bigger than they were read their first image back: only the cards on screen hold
     * a big copy.
     */
    private void sharpenShown() {
        if (resources == null || graph.getScene() == null) return;
        double screen = graph.getScene().getWindow() == null ? 1 : graph.getScene().getWindow().getOutputScaleX();
        double drawn = CARD_SHOT * graph.zoomProperty().get() * screen;
        Bounds seen = graph.localToScene(graph.getLayoutBounds());
        cardShots.forEach((constant, shot) -> {
            ImageView view = shot.view();
            // A first image still loading has no width yet: it was asked for at twice the card's.
            double base = shot.base().getWidth() > 0 ? shot.base().getWidth() : CARD_SHOT * 2;
            double frame = shot.frameWidth() > 0 ? shot.frameWidth() : base;
            double wanted = readWidth(drawn, base, frame);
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
            if (!image.isError()) view.setImage(image);
            return;
        }
        image.progressProperty().addListener((o, was, is) -> {
            if (is.doubleValue() >= 1 && !image.isError() && view.getProperties().get(WANTED) == image) {
                view.setImage(image);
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
     * row to {@code onGo} when clicked, to {@code onPick} when right-clicked. A box away from its picture's place is
     * dashed; a picture not on the shot is
     * listed under it. A member of one of {@code strips} is drawn in its strip instead, every member of the list in
     * it, over the place the list sits. {@code onShot} runs on a click elsewhere on the shot (null: none). The input
     * whose field is {@code picked} is drawn picked (null: none). Each of {@code markers} (picture ids) is boxed in
     * the markers' double line, under the inputs and not clickable.
     * <p>
     * Each box is drawn in its owner's colour ({@link ShotLayers}): the screen's own rows, then its groups' parts
     * ({@link ScreenCards#groupRows}), each clicked as the screen's own is (its row's field the part's key,
     * {@code NAV_BAR.home}): a click goes where a walk pressing it lands, a right-click picks it. Custom data, a
     * spot or a readout, is dashed and tied by a dotted line to the picture it is measured from, which carries ⚓.
     * Every node drawn carries its layer, and a layer in {@link #hidden()} is drawn hidden: the legend over the board
     * ({@link ShotLegend}) ticks each layer on or off, and what it unticked stays hidden through a redraw while the
     * canvas lives.
     */
    Optional<Node> shotWithInputs(String constant, ScreenGraph map, double width, List<Row> rows,
                                  List<String> markers, List<Strip> strips, Map<String, FrameCut> cuts, Audit audit,
                                  String picked, Consumer<Row> onGo, Consumer<Row> onPick, Runnable onShot) {
        MapScreen screen = map.screens().get(constant);
        BiConsumer<Row, MouseEvent> clicked = (row, e) -> {
            (e.getButton() == MouseButton.SECONDARY ? onPick : onGo).accept(row);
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
            // A shot whose size is unread has no place for a strip: its members are boxed one by one instead.
            List<Strip> drawn = shotWidth > 0 && shotHeight > 0 ? strips : List.of();
            // A surveyed area is drawn through its whole content, its parts at their places in it (layout B).
            List<AreaScroll.Drawn> areas = AreaScroll.of(screen, rows, audit, shotWidth,
                    (int) Math.round(shotHeight), resources);
            Map<String, Box> areaBoxes = new LinkedHashMap<>();
            for (AreaScroll.Drawn area : areas) {
                Box areaBox = boxOn(area.box(), shotWidth, shotHeight, width, height);
                areaBoxes.put(area.field(), areaBox);
                boxes.getChildren().add(onLayer(AreaScroll.node(area, areaBox, picked, clicked), new Own()));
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
                        view -> shownViews.put(key, view), key.equals(keyedArea),
                        keyed -> keyedArea = keyed ? key : key.equals(keyedArea) ? null : keyedArea);
                boxes.getChildren().add(onLayer(views.over(), new Own()));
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
                if (input == null || row.picture() == null || drawn.stream().anyMatch(s -> s.has(row)) || AreaScroll.inOne(areas, row)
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
                Optional<String> inArea = places.stream().map(place -> AreaScroll.over(areaBoxes, place))
                        .flatMap(Optional::stream).findFirst();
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
            for (ShotLayers.Measured readout : ShotLayers.readouts(map, constant)) {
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
            for (Strip strip : drawn) {
                boxes.getChildren().add(onLayer(strip(strip, boxOn(strip.place(), shotWidth, shotHeight, width,
                        height), row -> map.input(constant, row.key()).filter(Input::isOccasional).isPresent(), picked,
                        clicked), new Own()));
            }
            StackPane layered = new StackPane(shot, boxes);
            layered.setMaxSize(width, height);
            if (onShot != null) {
                layered.setOnMouseClicked(e -> onShot.run());
                layered.getStyleClass().add("screen-shot-open");
            }
            ShotLegend.apply(boxes, hidden);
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

    /** {@code list} under the shot, headed {@code title}, no wider than {@code width}. */
    private static FlowPane listed(String title, FlowPane list, double width) {
        Label head = new Label(title);
        head.getStyleClass().add("screen-shot-missing-title");
        list.getChildren().addFirst(head);
        list.setMaxWidth(width);
        return list;
    }

    /** What a box or a strip member drawn by {@link #shotWithInputs} is of: its input's field, and its style picked. */
    private record Pickable(String field, String style) {}

    /** {@code node}, drawn for the input {@code field}, styled {@code style} while it is {@code picked}. */
    static void pickable(Node node, String field, String style, String picked) {
        node.getProperties().put(Pickable.class, new Pickable(field, style));
        if (field.equals(picked)) node.getStyleClass().add(style);
    }

    /**
     * Every box and strip member in {@code drawn}, a shot {@link #shotWithInputs} drew, styled as one drawn with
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
        // A strip's members are its content, a child of its skin only once shown.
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

    /**
     * {@code strip} drawn {@code at} its place on a shot: each member's picture, the list's own order, as wide as the
     * strip (tall, across), the wheel scrolling it; each picture hands its row to {@code onPick} when clicked, the one
     * of field {@code picked} drawn picked, each one that {@code comesAndGoes} faint.
     */
    private Node strip(Strip strip, Box at, Predicate<Row> comesAndGoes, String picked,
                       BiConsumer<Row, MouseEvent> clicked) {
        double size = Math.max(16, (strip.down() ? at.width() : at.height()) - 4);
        Pane line = strip.down() ? new VBox(2) : new HBox(2);
        for (Row row : strip.members()) {
            Node picture = thumb(row.picture(), size, "screen-strip-member");
            picture.getStyleClass().add("screen-strip-member-" + row.state().name().toLowerCase(Locale.ROOT));
            pickable(picture, row.field(), "screen-strip-member-picked", picked);
            // Not on the screen at every time: drawn faint, as the game shows it only at times.
            if (comesAndGoes.test(row)) picture.setOpacity(0.45);
            Tooltip.install(picture, new Tooltip(row.label() + ": " + row.result()));
            picture.setOnMouseClicked(e -> clicked.accept(row, e));
            line.getChildren().add(picture);
        }
        ScrollPane scroll = new ScrollPane(line);
        scroll.getStyleClass().add("screen-strip");
        scroll.setFitToWidth(strip.down());
        scroll.setFitToHeight(!strip.down());
        scroll.setHbarPolicy(strip.down() ? ScrollPane.ScrollBarPolicy.NEVER : ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setVbarPolicy(strip.down() ? ScrollPane.ScrollBarPolicy.AS_NEEDED : ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefSize(at.width(), at.height());
        scroll.setMaxSize(at.width(), at.height());
        scroll.relocate(at.x(), at.y());
        // An across strip scrolls by the wheel too, which turns it down.
        if (!strip.down()) {
            scroll.addEventFilter(ScrollEvent.SCROLL, e -> {
                if (e.getDeltaX() != 0 || line.getWidth() <= at.width()) return;
                scroll.setHvalue(scroll.getHvalue() - e.getDeltaY() / (line.getWidth() - at.width()));
                e.consume();
            });
        }
        // The wheel over the strip scrolls it, not the view the shot is in.
        scroll.addEventHandler(ScrollEvent.SCROLL, ScrollEvent::consume);
        Tooltip.install(scroll, new Tooltip(strip.members().size() + " in this list: the wheel scrolls it."));
        return scroll;
    }

    /** Selects {@code constant}'s card and brings it into view; false when the map has no such screen. */
    boolean select(String constant) {
        Optional<Card> card = cards.stream().filter(c -> c.constant().equals(constant)).findFirst();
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
        List<String> constants = cards.stream().map(Card::constant).toList();
        Map<String, Long> times = Map.copyOf(drawnTimes);
        return () -> constants.stream().anyMatch(c -> shotTime(c) != times.getOrDefault(SHOT_KEY + c, 0L))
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

    private Arrow arrow(Link link) {
        Arrow arrow = link.entrance() ? Arrow.solid(link.from(), link.to()) : Arrow.dashed(link.from(), link.to());
        return link.entrance() || !link.when().isEmpty() || !link.look().isEmpty() ? arrow.withLabel(chip(link))
                : arrow;
    }

    /**
     * What an entrance does, on its arrow: the picture clicked or scrolled, or the key pressed; and, on any arrow,
     * the look its button must have and the method a way is open only while.
     */
    private Node chip(Link link) {
        ScreenCards.Via via = link.via();
        HBox chip = new HBox(4);
        if (link.entrance() && via != null) {
            String picture = via.picture();
            chip.getChildren().add(picture != null ? thumb(picture, EDGE_THUMB, "screen-edge-thumb")
                    : new Label(via.label()));
        }
        List<String> needs = new ArrayList<>();
        if (!link.look().isEmpty()) needs.add(link.look());
        if (!link.when().isEmpty()) needs.add("while " + link.when());
        if (!needs.isEmpty()) {
            Label when = new Label(String.join(", ", needs));
            when.getStyleClass().add("screen-edge-when");
            chip.getChildren().add(when);
        }
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("screen-edge-chip");
        Tooltip.install(chip, new Tooltip(link.label() + (link.look().isEmpty() ? "" : ", while it looks "
                + link.look()) + (link.when().isEmpty() ? "" : ", only while " + link.when())
                + "\nClick to show its picture; right-click to change when it is open."));
        return chip;
    }
}
