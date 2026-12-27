// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.overlay.OverlayToolContext;
import com.botmaker.plugin.api.toolbar.ActionContext;
import com.botmaker.plugin.toolkit.Async;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.plugin.toolkit.graph.GraphCanvas;
import com.botmaker.sdk.internal.explore.Journal;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenStep;
import com.botmaker.sdk.plugin.HistoryKeys;
import com.botmaker.sdk.plugin.assist.FxCall;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.assist.ScreenShots;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.pictures.FrameViews;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.plan.GoalsPanel;
import com.botmaker.sdk.plugin.plan.GoalsViewModel;
import com.botmaker.sdk.internal.observe.RunEvent;
import com.botmaker.sdk.internal.observe.RunFrames;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.prefs.Preferences;

/**
 * 🗺 Screens: the bot's screen map, its {@code Screens} class, drawn as a graph — the SDK plugin's own window, and a
 * smaller copy in the overlay editor's tool pane. Studio only hosts it and names no screen type.
 *
 * <p>It follows the map as it changes: the Java is read again every {@link #POLL} that {@code Screens.java} was
 * written ({@link ScreensFile}) and the cards drawn again only when one changed, so a screen the assistant's try_input adds fades in while it works. During a run the screen
 * the bot's walk reached is lit, from the run's telemetry ({@link ScreenStep}).
 */
public final class ScreenMap {

    /** How often the map is read again while shown. */
    static final Duration POLL = Duration.seconds(1.5);
    /** The polls after which the map is read again even with {@code Screens.java} unchanged, about 30 s. */
    private static final int READ_ANYWAY = 20;
    /** The window's least width: the rail, and the map's bar with no label cut ({@code ScreenMapBarTest}). */
    static final double LEAST_WIDTH = 760;
    /** A search hit's marker. */
    private static final double HIT_THUMB = 26;
    /** Whether the panel shows and every link is drawn: per viewer, not per project. */
    private static final class Prefs {
        /** Loaded on first use: the preferences' own shutdown hook cannot be added once a shutdown began, and a plugin closing in one only lets go. */
        static final Preferences NODE = Preferences.userNodeForPackage(ScreenMap.class);
    }
    private static final String PANEL_KEY = "map.panel";

    /** The window open on each project, by its folder. Changed on the FX thread, read empty from any. */
    private static final Map<Path, ScreenMap> OPEN = new ConcurrentHashMap<>();
    /**
     * The projects whose shots taken before their Java named them were looked for (2026-10-30): once a Studio
     * session, by whichever window or pane read first, so a ↶ of it stays taken back. On the FX thread.
     */
    private static final Set<Path> SHOTS_NAMED = new HashSet<>();

    private final StudioServices services;
    private final ScreenCanvas canvas;
    private final ScreenPanel panel;
    /** The tabs beside the map: the screen picked, {@link #panel}, and the run; null in the overlay's pane. */
    private final SidePanel side;
    /** The bot's goals beside the map; null in the overlay's pane. */
    private final GoalsPanel goals;
    /** The run beside the map; null in the overlay's pane. */
    private final RunPanel run;
    /** The 🗺 Screens window ({@code true}), with its tabs, panel and every action; false: the overlay's pane. */
    private final boolean full;
    /** The full window's left rail and the view it shows, this map one of them; null in the overlay's pane. */
    private final ScreensRail rail;
    /** The full window's centre: the graph, then a tab per screen open ({@link ScreenTabs}). */
    private final TabPane tabs = new TabPane();
    private final Tab graphTab = new Tab("Graph");
    /** The board's tab while the map has no screen: the first one is frozen, named and cut there. */
    private final Tab firstTab = new Tab("First screen");
    /** Which screens are open as tabs and where ◀ ▶ go; the tabs are drawn from it. */
    private final ScreenTabs opened = new ScreenTabs();
    /** Each screen tab drawn, by its constant. */
    private final Map<String, Tab> screenTabs = new HashMap<>();
    /** The one board with its jump bar above, moved into whichever screen tab is in front. */
    private final BorderPane screenView = new BorderPane();
    /** Wrapped, not squeezed: in a narrow centre an HBox cut every chip to "...". */
    private final FlowPane jumps = new FlowPane(6, 4);
    /** The tab the board was last put in, or the graph's. */
    private Tab fronted;
    /** Set while the tabs are drawn again: the pane's own selection changes meanwhile are not the user's. */
    private boolean drawingTabs;
    /** Set while ◀ or ▶ opens a screen: not a new step of them. */
    private boolean stepping;
    /** What the jump bar shows, as last drawn. */
    private Jumps jumpsDrawn;

    /**
     * What the jump bar shows: its screen, the ▾'s screens, its ways out (each "to\nlabel"), the screen above it
     * (empty: none), recent, ◀ and ▶.
     */
    private record Jumps(String selected, List<String> screens, List<String> out, String up, List<String> recent,
                         boolean back, boolean forward) {}
    private final BorderPane root = new BorderPane();
    private final Label said = new Label();
    /** The full window's second row, which starts and follows an explore run; null in the overlay's pane. */
    private final RunBar runBar;
    /** Reads the screens the bot's runs met that the map lacks; null in the overlay's pane. */
    private final UnknownReads unknownReads;
    /** The bar's first row. */
    private final Node bar;
    /** When the run last told the screen it reached, epoch milliseconds: what its journal said before is older news. */
    private long steppedAt;
    /** Whether the game is played on the board, which takes the panel's room. */
    private boolean playing;
    /** Whether the last read found an explore run going. */
    private boolean exploring;
    /** The unknown screen last brought into view, where it was found from. */
    private RunStates.Unmapped followed;
    /** Studio's own ↶ and ↷, in the full window's ⋯: a map edit and a code edit are one history. */
    private final MenuItem undo = new MenuItem("↶ Undo");
    private final MenuItem redo = new MenuItem("↷ Redo");
    /** Whether the side panel shows, in the full window; remembered on this computer. */
    private final ToggleButton panelShown = new ToggleButton("▤ Panel");
    /** The bar's ⋯: what the map does less often ({@link #moreItems}). */
    private final MenuButton more = new MenuButton("⋯");
    /** The items ⋯ always holds, in their order; Missed frames ▸ comes after them when there is one. */
    private final List<MenuItem> fixedMore = new ArrayList<>();
    private final Timeline poll;
    /** What follows the bot while the map shows: its runs and its history. */
    private final List<AutoCloseable> subscriptions = new ArrayList<>();
    private Window window;
    private Stage guide;
    private ScreenGraph graph = ScreenGraph.of(Map.of());
    private List<Card> cards;
    private List<Link> links;
    private String selected;
    /** The project this map is of: another one open stops it. */
    private final Path project;
    /** Set when a message is shown that the next read's summary must not replace at once. */
    private boolean saidOnce;
    /** Set when a read found no screen while some were drawn: the next one says whether the map is really empty. */
    private boolean emptyOnce;
    /** Set while a read runs off the FX thread. */
    private boolean reading;
    /** Set once the window or pane closed: a read still running draws nothing. */
    private boolean stopped;
    /** Set while the window is hidden, its bot left for another: nothing is read or drawn until it shows again. */
    private boolean paused;
    /** Each read asked, counted: a read off the FX thread that another overtook draws nothing. */
    private long reads;
    /** {@code Screens.java} as the last poll's read found it; null until one drew. A poll reads only when it moved. */
    private ScreensFile lastFile;
    /** Polls since the last read: every {@link #READ_ANYWAY}th reads whatever the file says. */
    private int pollsSinceRead;
    /** The two screens picked, and whether the way is asked from the second to the first. */
    private Set<String> pair = Set.of();
    private boolean turned;
    /** The way of the goal's button picked in the Goals tab, shown while no screen is picked; null for none. */
    private GoalsViewModel.Way goalWay;
    /** What the first drawing with cards does, once: fit the map and pick the screen asked for. Null after. */
    private Runnable firstDrawn;

    /** The map with its side panel ({@code withPanel}) or without, for the overlay editor's narrow pane. */
    ScreenMap(StudioServices services, boolean withPanel) {
        this.services = services;
        full = withPanel;
        project = services.projectDir();
        canvas = new ScreenCanvas(services.resourcesDir(), name -> FrameViews.frames(services, name));
        panel = withPanel ? new ScreenPanel(services, canvas, () -> window, this::refresh,
                this::showScreen, this::liveOn) : null;
        unknownReads = withPanel ? new UnknownReads(services) : null;
        if (panel != null && unknownReads.canIgnore()) panel.onIgnore(this::ignore);
        run = withPanel ? RunPanel.of(services, () -> graph) : null;
        goals = withPanel ? new GoalsPanel(services, new GoalsPanel.OnMap() {
            @Override
            public void way(GoalsViewModel.Way way) {
                goalWay(way);
            }

            @Override
            public void open(String constant) {
                openScreen(constant);
            }
        }) : null;
        side = withPanel ? new SidePanel(panel.node(), run.node(), goals.node()) : null;
        root.getStyleClass().add("screen-map");
        root.getStylesheets().add(ScreenCanvas.SHEET);
        bar = toolbar(withPanel);
        runBar = withPanel ? new RunBar(services, () -> graph, this::ran, System::currentTimeMillis) : null;
        root.setTop(runBar == null ? bar : new VBox(bar, runBar.node()));
        // The full window's graph and a tab per screen opened big; the overlay's narrow pane keeps the graph alone.
        // No outline beside it (2026-11-09, the user's call): Find a screen and the jump bar reach any screen.
        if (full) {
            graphTab.setContent(canvas.graph());
            graphTab.setClosable(false);
            firstTab.setClosable(false);
            jumps.getStyleClass().add("screen-jumps");
            jumps.setAlignment(Pos.CENTER_LEFT);
            jumps.setRowValignment(VPos.CENTER);
            jumps.setPadding(new Insets(4, 8, 4, 8));
            screenView.setTop(jumps);
            screenView.setCenter(panel.board());
            tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
            tabs.getTabs().setAll(graphTab);
            tabs.addEventFilter(MouseEvent.MOUSE_CLICKED, this::keepOnDoubleClick);
            // After the pane's own change: a tab closing fronts its neighbour while the pane still removes it, and the
            // screen picked then draws the tabs again.
            tabs.getSelectionModel().selectedItemProperty().addListener((o, was, is) -> {
                if (!drawingTabs) Platform.runLater(() -> fronted(tabs.getSelectionModel().getSelectedItem()));
            });
            // A card clicked shows its screen in the panel, the map still in view, and a double-click shows it big (the
            // user's call, 2026-12-27); a drag, a Ctrl or Shift pick do neither. Folding is in the card's right-click
            // menu. A filter: the card takes its click; the panel follows once it picked itself.
            canvas.graph().setOnOpen(card -> {
                if (mapped(card) != null) enlarge();
            });
            canvas.graph().addEventFilter(MouseEvent.MOUSE_CLICKED, click -> {
                if (click.getButton() != MouseButton.PRIMARY || click.getClickCount() != 1
                        || !click.isStillSincePress() || click.isControlDown() || click.isShiftDown()
                        || click.isMetaDown() || !onCard(click)) {
                    return;
                }
                Platform.runLater(() -> {
                    Card clicked = canvas.graph().selectedProperty().get();
                    boolean unknown = clicked != null && canvas.unknownOf(clicked.constant()).isPresent();
                    // Its card clicked again while the run is in front: the pick is no new one, the click still asks.
                    if (mapped(clicked) != null || unknown) side.show(SidePanel.Tab.SCREEN);
                });
            });
            root.setCenter(tabs);
        } else {
            root.setCenter(canvas.graph());
        }
        if (panel != null) {
            panelShown.setSelected(Prefs.NODE.getBoolean(PANEL_KEY, true));
            // Kept from the button alone: a run that starts shows the panel without changing what the user chose.
            panelShown.setOnAction(e -> Prefs.NODE.putBoolean(PANEL_KEY, panelShown.isSelected()));
            panelShown.selectedProperty().addListener((o, was, is) -> beside());
            panel.onBoardPick(() -> {
                side.show(SidePanel.Tab.SCREEN);
                panelShown.setSelected(true);
            });
            panel.onWide(this::enlarge, is -> {
                side.wide(is);
                // The map is a strip now: the screen shown stays in it.
                if (is) Platform.runLater(() -> {
                    if (selected == null) return;
                    // In the strip as it is once laid out, not in the map it was.
                    root.applyCss();
                    root.layout();
                    canvas.centreOn(selected);
                });
            });
            root.widthProperty().addListener((o, was, is) -> side.room(is.doubleValue()));
            // Before the map's own Esc, which would let go of the screen shown.
            root.addEventFilter(KeyEvent.KEY_PRESSED, this::smaller);
            // Playing asks its questions beside the game: the panel's room goes to the picture.
            panel.onPlaying(is -> {
                playing = is;
                panelShown.setDisable(is);
                beside();
            });
            beside();
        }
        // The window's views beside the map; the overlay's pane has none (2026-11-09, spec screens-rail goal 1).
        rail = full ? new ScreensRail(this::view) : null;
        canvas.graph().selectedProperty().addListener((o, was, now) -> {
            Card is = mapped(now);
            UnknownScreen unknown = now == null ? null : canvas.unknownOf(now.constant()).orElse(null);
            if (now != null && is == null && unknown == null) {
                tell("This screen is not on the map yet: the run is adding it.");
            }
            if (is != null) selected = is.constant();
            else if (was != null || now != null) selected = null;
            // A screen picked, on the map or through an input that opens it: the board shows its shot, inputs boxed,
            // and the panel what it is and does.
            if (panel != null) {
                panel.unknown(unknown);
                panel.show(graph, selected);
                side.screen(unknown == null ? selected : unknown.id());
            }
            if (full) {
                if (selected != null) {
                    // Opened in its tab, or the preview; brought to the front unless the graph is.
                    opened.open(selected, !stepping);
                    drawTabs();
                    if (tabs.getSelectionModel().getSelectedItem() != graphTab) showScreen();
                }
                drawJumps();
            }
        });
        if (panel != null) {
            canvas.setMenus(constant -> ScreenCanvas.isUnmapped(constant) ? null : panel.menuFor(constant),
                    link -> ScreenCanvas.isUnmapped(link.to()) ? null
                            : panel.linkMenu(link, () -> showLink(link)));
            canvas.graph().setOnEdgeClicked(link -> {
                if (!ScreenCanvas.isUnmapped(link.to())) showLink(link);
            });
            panel.onPair(() -> {
                turned = !turned;
                emphasise();
            }, () -> canvas.graph().selectedProperty().set(null));
        }
        canvas.graph().setOnSelection(ids -> emphasise());
        // A card moved by hand keeps its corner in Screens.java, read back off the FX thread: the canvas has it where
        // it was dropped meanwhile. Refused, the map is drawn again as the Java has it.
        canvas.setOnMoved(corners -> {
            String result = ScreenEdits.move(services, corners);
            if (result.startsWith(ScreenEdits.NOT_WRITTEN)) canvas.redraw();
            else readLater(true);
            tell(result);
        });
        poll = new Timeline(new KeyFrame(POLL, e -> readLater(false)));
        poll.setCycleCount(Timeline.INDEFINITE);
    }

    /** {@code card} when it is a screen of the map; null for none, and for one found that the map lacks. */
    private static Card mapped(Card card) {
        return card == null || ScreenCanvas.isUnmapped(card.constant()) ? null : card;
    }

    /**
     * The explore run going, as its journal was just read: each screen's state, and where the run is unless it told so
     * itself since. The map follows it only while the user looks at no screen of their own.
     */
    private void ran(RunStates states) {
        canvas.states(states);
        // A read overtaken by the run's end lit the ring again: nothing is on a screen any more.
        if (!states.going() && exploring && !services.runs().isRunning()) here(null);
        boolean goes = states.going();
        // The run opens its tab once, as it starts or as the window finds it going: what the user opens then stays.
        if (goes && !exploring) {
            side.show(SidePanel.Tab.RUN);
            panelShown.setSelected(true);
        }
        exploring = goes;
        RunStates.Unmapped found = states.unmapped().filter(RunStates.Unmapped::open).orElse(null);
        if (found != null && !found.equals(followed) && selected == null) canvas.centreOn(ScreenCanvas.UNMAPPED);
        followed = found;
        states.here().filter(here -> here.at() > steppedAt).ifPresent(here -> reached(here.screen()));
    }

    /** The run is on {@code constant}: its card is lit, and brought into view the first time. */
    private void reached(String constant) {
        if (here(constant) && selected == null) canvas.centreOn(constant);
    }

    /**
     * Shows {@code way}, a goal's button's, on the map in place of what is picked on it, its start in view; null shows
     * none. The same button's told again, as the game moves, leaves the view where the user has it.
     */
    void goalWay(GoalsViewModel.Way way) {
        boolean other = way != null && (goalWay == null || !way.to().equals(goalWay.to()));
        // Off first: letting go of the screens picked draws the map again, and would drop it as a pick does.
        goalWay = null;
        if (way != null) canvas.graph().selectedProperty().set(null);
        goalWay = way;
        emphasise();
        if (!other) return;
        tabs.getSelectionModel().select(graphTab);
        canvas.centreOn(way.steps().isPresent() && way.from() != null ? way.from() : way.to());
    }

    /** Numbers the way the Goals tab asks for; with no way, the screen it starts on and the one it cannot reach. */
    private void showGoalWay() {
        List<ScreenGraph.Edge> steps = goalWay.steps().orElse(List.of());
        if (!steps.isEmpty()) {
            canvas.way(steps);
            return;
        }
        canvas.light(Stream.of(goalWay.from(), goalWay.to())
                .filter(each -> each != null && graph.screens().containsKey(each)).collect(Collectors.toSet()));
    }

    /** Where the game is now, null when that is not known: lit on the map, and what a goal's way starts from. */
    private boolean here(String constant) {
        if (goals != null) goals.at(constant);
        return canvas.setHere(constant);
    }

    /** {@code link} told in the Screen tab, whichever tab was in front. */
    private void showLink(ScreenCards.Link link) {
        panel.showLink(link);
        side.show(SidePanel.Tab.SCREEN);
    }

    /** The panel beside the map while ▤ asks for it and the game is not played on the board. */
    private void beside() {
        root.setRight(panelShown.isSelected() && !playing ? side.node() : null);
    }

    /**
     * Brings out on the map what is picked on it: one screen, what it opens and what opens it; two, the way from the
     * one picked first to the other; none or more, nothing.
     */
    private void emphasise() {
        List<String> ids = canvas.graph().selection().stream().filter(graph.screens()::containsKey).toList();
        WayBetween between = null;
        if (!ids.isEmpty() && goalWay != null) {
            goalWay = null;
            goals.unpick();
        }
        if (ids.size() == 2) {
            if (!pair.equals(Set.copyOf(ids))) {
                pair = Set.copyOf(ids);
                turned = false;
                // The way between the two is told in the Screen tab.
                if (side != null) side.show(SidePanel.Tab.SCREEN);
            }
            between = WayBetween.of(graph, ids.get(turned ? 1 : 0), ids.get(turned ? 0 : 1));
        } else {
            pair = Set.of();
        }
        if (goalWay != null) showGoalWay();
        else if (between == null) canvas.around(ids.size() == 1 ? Neighbours.of(graph, ids.getFirst()) : null);
        else if (between.known()) canvas.way(between.steps());
        else canvas.light(pair);
        if (panel == null) return;
        panel.between(between);
        // Another screen picked is shown by the pick's own listener, next: showing the one before it too is lost work.
        Card item = canvas.graph().selectedProperty().get();
        if (Objects.equals(item == null ? null : item.constant(), selected)) panel.show(graph, selected);
    }

    /** The window full screen, or back: ⛶ and F11. */
    private void fullScreen() {
        if (window instanceof Stage stage) stage.setFullScreen(!stage.isFullScreen());
    }

    /** The selected screen shown wide beside a strip of the map. */
    private void enlarge() {
        if (!full || selected == null) return;
        tabs.getSelectionModel().select(graphTab);
        side.show(SidePanel.Tab.SCREEN);
        panelShown.setSelected(true);
        panel.wide(true);
    }

    /** Esc while a screen is shown wide: beside the map again. What is being typed or picked from a list keeps it. */
    private void smaller(KeyEvent key) {
        if (key.getCode() != KeyCode.ESCAPE || !panel.isWide() || root.getRight() == null
                || side.showing() != SidePanel.Tab.SCREEN || key.getTarget() instanceof TextInputControl
                || key.getTarget() instanceof ComboBoxBase<?> list && list.isShowing()) {
            return;
        }
        panel.wide(false);
        key.consume();
    }

    /** The selected screen's tab brought to the front, its board in it; none selected, nothing changes. */
    private void showScreen() {
        if (!full) return;
        // The board needs the middle.
        panel.wide(false);
        if (selected == null) {
            if (tabs.getTabs().contains(firstTab)) tabs.getSelectionModel().select(firstTab);
            return;
        }
        if (!screenTabs.containsKey(selected)) {
            // Its tab was closed while it stayed picked: picking it again changes no selection, so it opens here.
            opened.open(selected, false);
            drawTabs();
        }
        Tab tab = screenTabs.get(selected);
        if (tab != null) tabs.getSelectionModel().select(tab);
    }

    /**
     * {@code tab} came to the front: a screen's, the board moves into it and its screen is picked; the graph's, the
     * live board stops reading the game.
     */
    private void fronted(Tab tab) {
        if (tab == null || tab == fronted && (tab == graphTab || tab.getContent() == screenView)) return;
        fronted = tab;
        if (tab == graphTab) {
            panel.boardHidden();
            return;
        }
        panel.wide(false);
        // One node has one parent: the tab it was in lets it go, or coming back to that tab would show nothing.
        for (Tab other : screenTabs.values()) if (other != tab) other.setContent(null);
        if (tab != firstTab) firstTab.setContent(null);
        tab.setContent(screenView);
        String constant = (String) tab.getUserData();
        if (constant == null) canvas.graph().selectedProperty().set(null);
        else if (!constant.equals(selected)) canvas.select(constant);
    }

    /** The screen tabs drawn as {@link #opened} has them; the one in front stays there while it is still open. */
    private void drawTabs() {
        List<Tab> now = new ArrayList<>();
        now.add(graphTab);
        // Nothing mapped yet: the board has a tab to freeze the first screen in. It opens in front the first time.
        boolean first = cards != null && ScreenCards.noScreenYet(graph);
        boolean opens = first && !tabs.getTabs().contains(firstTab);
        if (first) now.add(firstTab);
        for (ScreenTabs.Open each : opened.tabs()) {
            Tab tab = screenTabs.computeIfAbsent(each.constant(), this::screenTab);
            tab.getStyleClass().remove("screen-tab-preview");
            if (!each.kept()) tab.getStyleClass().add("screen-tab-preview");
            now.add(tab);
        }
        screenTabs.values().removeIf(tab -> {
            if (now.contains(tab)) return false;
            // A tab let go of lets go of the board too.
            tab.setContent(null);
            return true;
        });
        Tab front = opens ? firstTab : tabs.getSelectionModel().getSelectedItem();
        drawingTabs = true;
        try {
            if (!tabs.getTabs().equals(now)) tabs.getTabs().setAll(now);
            if (now.contains(front)) tabs.getSelectionModel().select(front);
        } finally {
            drawingTabs = false;
        }
        if (!now.contains(front)) {
            Tab instead = selected == null ? null : screenTabs.get(selected);
            tabs.getSelectionModel().select(instead == null ? graphTab : instead);
        }
        fronted(tabs.getSelectionModel().getSelectedItem());
    }

    /** {@code renamed}'s tab stays the one it is, by its new constant: its screen is the same. */
    private void renamed(ScreenTabs.Renamed renamed) {
        opened.rename(renamed);
        Tab tab = screenTabs.remove(renamed.from());
        if (tab == null) return;
        tab.setText(renamed.to());
        tab.setUserData(renamed.to());
        screenTabs.put(renamed.to(), tab);
    }

    /** A double-click on a screen tab's header keeps it: the skin keeps each header's tab in its properties. */
    private void keepOnDoubleClick(MouseEvent click) {
        if (click.getButton() != MouseButton.PRIMARY || click.getClickCount() != 2) return;
        for (Node at = click.getPickResult().getIntersectedNode(); at != null && at != tabs; at = at.getParent()) {
            if (!(at.getProperties().get(Tab.class) instanceof Tab tab) || tab == graphTab) continue;
            opened.keep((String) tab.getUserData());
            drawTabs();
            return;
        }
    }

    /** {@code constant}'s tab: its name, kept by a double-click, closed by ×. */
    private Tab screenTab(String constant) {
        Tab tab = new Tab(constant);
        tab.setUserData(constant);
        tab.setTooltip(new Tooltip(MapGuide.SCREEN_TAB));
        // Forgotten before the pane lets the tab go and fronts another, so drawing them again does not bring it back.
        tab.setOnCloseRequest(e -> opened.close((String) tab.getUserData()));
        tab.setOnClosed(e -> Platform.runLater(this::drawTabs));
        return tab;
    }

    /**
     * A step of ↶ made from this window while a preview tab is in front: that screen was edited, so its tab is kept.
     * One made elsewhere — the code editor, the assistant — keeps nothing.
     */
    private void keepFront() {
        Tab front = tabs.getSelectionModel().getSelectedItem();
        if (!full || front == null || front == graphTab || window == null || !window.isFocused()) return;
        String constant = (String) front.getUserData();
        if (!opened.isPreview(constant)) return;
        opened.keep(constant);
        drawTabs();
    }

    /**
     * The jump bar above the screen: ◀ ▶ through the screens looked at, any screen by name, the screens its ways lead
     * to, and the last few visited.
     */
    private void drawJumps() {
        Map<String, Link> out = new LinkedHashMap<>();
        for (Link link : links == null || selected == null ? List.<Link>of() : links) {
            if (link.from().equals(selected) && !link.to().equals(selected)) out.putIfAbsent(link.to(), link);
        }
        List<String> recent = selected == null ? List.of() : opened.recent(selected);
        // The screen it opens from, one click up beside the ways down (the user's call, 2026-11-02).
        String up = selected == null ? "" : graph.parent(selected).orElse("");
        // Drawn again only when it changed: each read would close the ▾ list under the user's pointer.
        Jumps now = new Jumps(selected, cards == null ? List.of() : cards.stream().map(Card::constant).toList(),
                out.entrySet().stream().map(e -> e.getKey() + "\n" + e.getValue().label()).toList(), up, recent,
                opened.canBack(), opened.canForward());
        if (now.equals(jumpsDrawn)) return;
        jumpsDrawn = now;
        Button back = new Button("◀");
        back.setTooltip(new Tooltip(MapGuide.JUMP_BACK));
        back.setDisable(!opened.canBack());
        back.setOnAction(e -> stepTo(opened.back()));
        Button ahead = new Button("▶");
        ahead.setTooltip(new Tooltip(MapGuide.JUMP_FORWARD));
        ahead.setDisable(!opened.canForward());
        ahead.setOnAction(e -> stepTo(opened.forward()));
        MenuButton any = new MenuButton(selected == null ? "Pick a screen" : selected);
        any.setTooltip(new Tooltip(MapGuide.JUMP_ANY));
        // A constant's "_" is a letter, not a mnemonic: TAVERN_CHOICE read "TAVERNCHOICE".
        any.setMnemonicParsing(false);
        for (String constant : now.screens()) {
            MenuItem item = new MenuItem(constant);
            item.setMnemonicParsing(false);
            item.setOnAction(e -> jump(constant));
            any.getItems().add(item);
        }
        jumps.getChildren().setAll(back, ahead, any);
        if (!out.isEmpty()) jumps.getChildren().add(jumpLabel("ways out:"));
        out.forEach((to, link) -> jumps.getChildren().add(jumpChip("→ " + to, to, link.label())));
        if (!up.isEmpty()) {
            jumps.getChildren().addAll(jumpLabel("back:"), jumpChip("↩ " + up, up, "The screen "
                    + graph.shown(selected) + " opens from"));
        }
        if (!recent.isEmpty()) jumps.getChildren().add(jumpLabel("recent:"));
        for (String constant : recent) jumps.getChildren().add(jumpChip(constant, constant, graph.shown(constant)));
    }

    private static Label jumpLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("screen-panel-path");
        return label;
    }

    /** A chip of the jump bar: a click opens {@code constant} in the map, never on the game. */
    private Button jumpChip(String text, String constant, String tip) {
        Button chip = new Button(text);
        chip.setMnemonicParsing(false);
        chip.getStyleClass().add("screen-jump");
        chip.setTooltip(new Tooltip(tip));
        chip.setOnAction(e -> jump(constant));
        return chip;
    }

    /** {@code constant} opened from the jump bar: picked, and its tab in front. */
    private void jump(String constant) {
        canvas.select(constant);
        showScreen();
    }

    /** ◀ or ▶'s screen opened, not as a new step of them. */
    private void stepTo(Optional<String> constant) {
        if (constant.isEmpty()) return;
        stepping = true;
        try {
            canvas.select(constant.get());
        } finally {
            stepping = false;
        }
        showScreen();
        drawJumps();
    }

    /** The screen the live board sees the game on, lit on the graph; null lights none. */
    private void liveOn(String constant) {
        here(constant);
        followPlay();
    }

    /** The screen the game played is at is the one picked, once the map read has it. */
    private void followPlay() {
        if (panel == null) return;
        panel.playedOn().filter(at -> graph.screens().containsKey(at) && !at.equals(selected))
                .ifPresent(canvas::select);
    }

    /**
     * One step of Studio's history back ({@code back}) or again — whoever made it — then the map read at once, so
     * a card's corner or a renamed screen shows as the Java has it now.
     */
    private void step(boolean back) {
        History history = services.history();
        if (back ? !history.canUndo() : !history.canRedo()) return;
        if (panel != null && panel.busy()) {
            tell("A try runs: undo once it ends.");
            return;
        }
        String label = back ? history.undoLabel() : history.redoLabel();
        if (back) history.undo();
        else history.redo();
        refresh();
        tell((back ? "Took back: " : "Did again: ") + label + ".");
    }

    /** ↶ and ↷ named for the step each takes, as their tooltips said on the bar. On the FX thread. */
    private void showHistory() {
        History history = services.history();
        undo.setDisable(!history.canUndo());
        redo.setDisable(!history.canRedo());
        undo.setText(history.canUndo() ? "↶ Undo: " + history.undoLabel() + " (Ctrl+Z)" : "↶ Undo: nothing to undo");
        redo.setText(history.canRedo() ? "↷ Redo: " + history.redoLabel() + " (Ctrl+Y)" : "↷ Redo: nothing to redo");
    }

    Node node() {
        return root;
    }

    /** What the window shows: the rail with the view it is on; the map alone in the overlay's pane. */
    Node windowNode() {
        return rail == null ? root : rail.node();
    }

    /** The rail's views: this map, or one built the first time the rail shows it. */
    private Node view(ScreensRail.View view) {
        return switch (view) {
            case MAP -> root;
            case ELEMENTS -> ElementsView.view(services, () -> graph, () -> window);
        };
    }

    /** The rail on {@code view}; nothing in the overlay's pane. */
    void showView(ScreensRail.View view) {
        if (rail != null) rail.show(view);
    }

    /** The tabs beside the map; null in the overlay's pane. */
    SidePanel side() {
        return side;
    }

    /** The rail's view shown; {@link ScreensRail.View#MAP} in the overlay's pane. */
    ScreensRail.View viewShown() {
        return rail == null ? ScreensRail.View.MAP : rail.showing();
    }

    /**
     * The Map view with {@code constant} picked and its tab in front (the Goals tab's double click); null picks
     * nothing.
     */
    void openScreen(String constant) {
        showView(ScreensRail.View.MAP);
        if (constant == null) return;
        if (canvas.select(constant)) {
            if (side != null) side.show(SidePanel.Tab.SCREEN);
            showScreen();
        } else {
            services.status("The map has no screen " + constant + ".");
        }
    }

    /** The 🗺 Screens press: the map in a window of its own, beside the editor. */
    public static void open(ActionContext context) {
        open(context.services(), null);
    }

    /**
     * The map in its window with {@code constant} picked: a {@code Screens} constant in the editor asked for it. A
     * project has one such window: asked again, the open one comes to the front on its Map view.
     */
    public static void open(StudioServices services, String constant) {
        Path project = services.projectDir();
        ScreenMap open = project == null ? null : OPEN.get(project);
        if (open != null && !open.showing()) {
            // Its window was closed by the host, not by the user: this one takes its place.
            open.closed();
        } else if (open != null && open.window instanceof Stage shown) {
            shown.toFront();
            shown.requestFocus();
            // A screen asked for is on the map; a bare press keeps the view the window was left on.
            if (constant != null) {
                open.showView(ScreensRail.View.MAP);
                open.canvas.select(constant);
            }
            return;
        }
        ScreenMap map = new ScreenMap(services, true);
        Stage stage = Modals.window(services, Modals.owner(services),
                Modals.Frame.modeless("Screens", 1180, 720, LEAST_WIDTH, 460), (BorderPane) map.windowNode(),
                map::reopenKey);
        map.window = stage;
        // On the window, so the keys work wherever its focus is; the overlay's pane leaves them to Studio's.
        stage.addEventHandler(KeyEvent.KEY_PRESSED, key -> HistoryKeys.handle(key, map::step));
        stage.addEventHandler(KeyEvent.KEY_PRESSED, key -> {
            if (key.getCode() != KeyCode.F11) return;
            key.consume();
            map.fullScreen();
        });
        stage.setFullScreenExitHint("F11 or Esc leaves full screen");
        if (project != null) OPEN.put(project, map);
        // Studio hides the window while another bot is in front and shows it again later: only a close ends the map.
        stage.setOnCloseRequest(e -> map.closed());
        stage.setOnHidden(e -> map.pause());
        stage.show();
        map.start(constant);
        stage.setOnShown(e -> map.resume());
    }

    /** Whether its window shows. */
    private boolean showing() {
        return window != null && window.isShowing();
    }

    /** The window closed for good: the map stops, and its project's next one is a new one. */
    private void closed() {
        stop();
        if (project != null) OPEN.remove(project, this);
    }

    /** The first word of the window's key ({@link #reopenKey}): {@code screens <view> [<screen>]}. */
    private static final String REOPEN = "screens";

    /** What a rebind reopens this window on (2026-11-28): the rail's view and the screen picked. */
    private String reopenKey() {
        return REOPEN + " " + viewShown().name() + (selected == null ? "" : " " + selected);
    }

    /**
     * The Screens window a rebind of the plugin closed, opened again on the view and screen it showed
     * ({@code Dialogs.keep}); false for a key that is not this window's.
     */
    public static boolean reopen(String key, StudioServices services) {
        String[] parts = key == null ? new String[0] : key.split(" ");
        if (parts.length < 2 || !parts[0].equals(REOPEN)) return false;
        ScreensRail.View view;
        try {
            view = ScreensRail.View.valueOf(parts[1]);
        } catch (IllegalArgumentException gone) {
            view = ScreensRail.View.MAP;                // a view a later SDK dropped: the map
        }
        Path project = services.projectDir();
        // One the user opened since is theirs: left on what it shows.
        ScreenMap open = project == null ? null : OPEN.get(project);
        if (open != null && open.showing()) return true;
        open(services, parts.length > 2 ? parts[2] : null);
        ScreenMap shown = project == null ? null : OPEN.get(project);
        if (shown != null && view != ScreensRail.View.MAP) shown.showView(view);
        return true;
    }

    /** The overlay editor's tab: the map without its side, and a button opening the window. */
    public static Node pane(OverlayToolContext context) {
        ScreenMap map = new ScreenMap(context.services(), false);
        context.onClosed(map::stop);
        map.start(null);
        return map.node();
    }

    /**
     * Reads the map off the FX thread, so the window shows at once, then fits it and picks {@code constant} (null:
     * none); starts following the map and the run's telemetry.
     */
    void start(String constant) {
        firstDrawn = () -> {
            canvas.fit();
            if (constant != null) canvas.select(constant);
        };
        readLater(false);
        follow();
    }

    /** Follows the map, the bot's runs and its history until {@link #unfollow}. */
    private void follow() {
        poll.play();
        subscriptions.add(services.runs().onTelemetry(this::telemetry));
        // A run starting or ending leaves no screen known to be on the game.
        subscriptions.add(services.runs().onStateChanged(running -> Platform.runLater(() -> here(null))));
        if (panel != null) {
            showHistory();
            subscriptions.add(services.history().onChanged(() -> Platform.runLater(() -> {
                showHistory();
                panel.historyChanged();
                goals.changed();
                keepFront();
            })));
        }
    }

    /** The window is hidden, not closed: nothing is read, heard or watched until {@link #resume}. */
    private void pause() {
        if (stopped || paused) return;
        paused = true;
        unfollow();
        // What the game shows is not known once the window comes back.
        here(null);
    }

    /** The window shows again: what changed meanwhile is read at once, then followed as before. */
    private void resume() {
        if (stopped || !paused) return;
        paused = false;
        // The steps made while hidden went unheard: one may have moved a cut with no screen changed.
        if (panel != null) panel.historyChanged();
        readLater(true);
        // The read lets the map go when its project is no longer the one open.
        if (!stopped) follow();
    }

    /** Stops following; what the window or pane does when it closes. */
    void stop() {
        stopped = true;
        unfollow();
        canvas.setTrying(null);
        if (panel != null) panel.close();
        if (runBar != null) runBar.close();
        if (run != null) run.close();
        if (goals != null) goals.close();
        if (guide != null) guide.close();
    }

    /** Ends what {@link #follow} started, and the live board. */
    private void unfollow() {
        poll.stop();
        if (panel != null) panel.stopLive();
        close(subscriptions);
    }

    private static void close(List<AutoCloseable> held) {
        for (AutoCloseable each : held) {
            try {
                each.close();
            } catch (Exception ignored) {
                // the host has let go of it already
            }
        }
        held.clear();
    }

    /** The legend of the map's signs, one window: asked again, it comes to the front. */
    private void showGuide(Node from) {
        // Hidden and shown again with the map's own window, it is still this one; closed, another opens.
        if (guide != null && guide.isShowing()) {
            guide.setIconified(false);
            guide.toFront();
            return;
        }
        guide = MapGuide.open(services, from.getScene() == null ? null : from.getScene().getWindow());
        guide.show();
    }

    /** The map as one read found it, or why it could not be read ({@code failed} non-null). */
    private record Read(ScreenGraph graph, Map<String, String> stages, String failed) {}

    private Read read() {
        try {
            ScreenGraph read = ScreenDesk.read(services);
            return new Read(read, ScreenDesk.stages(read), null);
        } catch (RuntimeException unreadable) {
            return new Read(null, null,
                    Objects.requireNonNullElse(unreadable.getMessage(), unreadable.toString()));
        }
    }

    /** Draws {@code read} as a read of the bot's Java would: a map built without one ({@code ScreensRailTest}). */
    void draw(ScreenGraph read) {
        apply(new Read(read, ScreenDesk.stages(read), null));
    }

    /**
     * Reads the map again and draws what changed, at once: after the user's own edit, so the next drag or redraw
     * starts from it. On the FX thread.
     */
    void refresh() {
        if (paused) return;    // read when the window shows again
        reads++;
        // The reads still out are older than this one, and dropped: the next poll may read.
        reading = false;
        if (stillOpen()) apply(read());
    }

    /**
     * Reads the map on a thread of its own, as the poll does, then draws what changed on the FX thread. One read at a
     * time; one overtaken by {@link #refresh} or an edit's read is dropped, being older than what it drew.
     *
     * @param edited after the user's own edit, whose result the canvas shows already (a card dropped): read whatever
     *               the file says, overtaking a poll's read, and leave the FX thread free meanwhile (2026-10-22: a
     *               drop's read held it 300 to 900 ms)
     */
    private void readLater(boolean edited) {
        if (paused || reading && !edited || !stillOpen()) return;
        reading = true;
        long asked = ++reads;
        ScreensFile was = lastFile;
        boolean due = edited || ++pollsSinceRead >= READ_ANYWAY;
        // Asked of what is drawn now, answered off the FX thread: stating every shot and picture held it each poll.
        BooleanSupplier cardFiles = canvas.filesCheck();
        ScreenGraph shown = graph;
        Supplier<ScreenPanel.Written> panelFiles = panel == null ? () -> null : panel.filesCheck();
        boolean nameShots = project != null && !SHOTS_NAMED.contains(project);
        Thread.ofVirtual().name("screen-map-read").start(() -> {
            try {
                readOff(asked, was, due, shown, cardFiles, panelFiles, nameShots);
            } catch (RuntimeException lost) {
                // Lost before it could answer (a file that could not be stated): the next poll reads again.
                Platform.runLater(() -> {
                    if (asked == reads) reading = false;
                });
            }
        });
    }

    /**
     * {@link #readLater}'s read, off the FX thread: {@code asked} is its number, drawn only while still the latest,
     * {@code shown} the map drawn when it was asked.
     * With {@code nameShots}, the map's shots taken before its Java named them are named in it, once.
     */
    private void readOff(long asked, ScreensFile was, boolean due, ScreenGraph shown, BooleanSupplier cardFiles,
                         Supplier<ScreenPanel.Written> panelFiles, boolean nameShots) {
        Optional<ScreensFile> file = ScreensFile.of(project, was == null ? null : was.file());
        if (!due && file.isPresent() && file.get().equals(was)) {
            // Screens.java as it was: only a picture or shot rewritten since is drawn again.
            boolean filesChanged = cardFiles.getAsBoolean();
            ScreenPanel.Written seen = panelFiles.get();
            List<UnknownScreen> met = unknown(shown);
            Platform.runLater(() -> {
                if (asked != reads) return;
                reading = false;
                if (stopped || paused || !stillOpen()) return;
                if (filesChanged) {
                    canvas.redraw();
                }
                if (panel != null) panel.filesSeen(seen);
                unknown(met);
            });
            return;
        }
        // Changed on disk, as by a hand outside Studio: the read kept is of the class as it was.
        if (file.isEmpty() || !file.get().equals(was)) ScreenMapRead.forget();
        Read read;
        try {
            read = read();
        } catch (Throwable broken) {
            // A half-built plugin jar fails with an Error, not an exception: said, and the next poll reads again.
            read = new Read(null, null, Objects.requireNonNullElse(broken.getMessage(), broken.toString()));
        }
        Read done = read;
        List<UnknownScreen> met = unknown(done.failed() == null ? done.graph() : shown);
        // Null while there is nothing to look in: no source tree yet reads as an empty map, not a failed one.
        List<ScreenShots.Unnamed> unnamed = nameShots && done.failed() == null && services.pluginValues() != null
                ? ScreenShots.unnamed(services.resourcesDir(), FxCall.call(() -> ScreenMapRead.shape(services))) : null;
        Platform.runLater(() -> {
            // Only the latest read frees the next: an older one ending early would let a poll start beside it.
            if (asked != reads) return;
            reading = false;
            if (stopped || paused || !stillOpen()) return;
            apply(done);
            unknown(met);
            // Kept only for a read that drew: a failed one, or an empty one the last drawing stayed over, is read
            // again at the next poll.
            if (done.failed() == null && !emptyOnce) {
                lastFile = file.orElse(null);
                pollsSinceRead = 0;
            }
            if (unnamed != null) nameShots(unnamed);
        });
    }

    /** The screens the bot's runs met that {@code map} lacks; none in the overlay's pane, which has no panel. */
    private List<UnknownScreen> unknown(ScreenGraph map) {
        return unknownReads == null ? List.of() : unknownReads.at(map);
    }

    /** Shows {@code met} as "?" cards; the one picked told again as it is now, or let go once it is gone. */
    void unknown(List<UnknownScreen> met) {
        canvas.unknown(met);
        if (panel == null) return;
        Card picked = canvas.graph().selectedProperty().get();
        if (panel.unknown(picked == null ? null : canvas.unknownOf(picked.constant()).orElse(null))) {
            panel.show(graph, selected);
        }
    }

    /** Takes {@code screen}'s card off the map until it looks different. */
    private void ignore(UnknownScreen screen) {
        ScreenGraph shown = graph;
        Async.load("unknown-ignored", () -> {
            unknownReads.ignore(screen);
            return unknownReads.at(shown);
        }, met -> {
            if (stopped) return;
            canvas.graph().selectedProperty().set(null);
            unknown(met);
            tell("Ignored: its card comes back when the screen looks different.");
        }, why -> tell("It could not be ignored: " + why));
    }

    /** Whether the project this map is of is still open; when not, the map stops following it. On the FX thread. */
    private boolean stillOpen() {
        if (Objects.equals(project, services.projectDir())) return true;
        // Another project is open now: this map is of the one that closed.
        letGo();
        return false;
    }

    /** Stops following: the window stays as it was, but is no longer the one its project opens again. */
    private void letGo() {
        stop();
        OPEN.remove(project, this);
        if (panel != null) panel.closed();
        said.setText("The project this map was of is closed.");
    }

    /**
     * Every open map stops following, as when its project closes: the plugin is closing it, or being reloaded, and a
     * map left listening ran this copy's classes after its jar was replaced (2026-10-30, {@code ScreenStep} not
     * found on each run). Any thread: a reload closes the plugin on its own, and waits here while the FX thread lets
     * go, since the loader is closed right after.
     */
    public static void letGoAll() {
        if (OPEN.isEmpty()) return;    // no window: a headless core must not start the toolkit just to close nothing
        boolean onFx;
        try {
            onFx = Platform.isFxApplicationThread();
        } catch (RuntimeException noToolkit) {
            return;    // the core is headless and has no toolkit at all: no window was open
        }
        if (onFx) {
            List.copyOf(OPEN.values()).forEach(ScreenMap::letGo);
            return;
        }
        CountDownLatch done = new CountDownLatch(1);
        try {
            Platform.runLater(() -> {
                try {
                    letGoAll();
                } finally {
                    done.countDown();
                }
            });
        } catch (IllegalStateException noToolkit) {
            return;    // a headless host, or the toolkit gone: no window was open
        }
        try {
            done.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void apply(Read map) {
        if (map.failed() != null) {
            said.setText("The map could not be read: " + map.failed());
            return;
        }
        ScreenGraph read = map.graph();
        Map<String, String> stages = map.stages();
        if (read.screens().isEmpty() && cards != null && !cards.isEmpty() && !emptyOnce) {
            // Read while Screens.java was being written, the canvas went blank for a poll (2026-10-15): the last
            // drawing stays for one read. Empty twice running, it is empty: its last screen was deleted.
            emptyOnce = true;
            return;
        }
        emptyOnce = false;
        String picked = selected;
        Optional<ScreenTabs.Renamed> renamed = full ? ScreenTabs.renamed(graph, read) : Optional.empty();
        graph = read;
        renamed.ifPresent(this::renamed);
        List<Card> nowCards = ScreenCards.cards(read, stages);
        List<Link> nowLinks = ScreenCards.links(read);
        if (!nowCards.equals(cards) || !nowLinks.equals(links)) {
            cards = nowCards;
            links = nowLinks;
            canvas.show(cards, links, ScreenCards.root(read).orElse(null));
        } else if (canvas.filesChanged()) {
            canvas.redraw();
        }
        if (!saidOnce) said.setText(summary(nowCards) + notDrawn(canvas.linksNotDrawn()));
        saidOnce = false;
        renamed.filter(each -> each.from().equals(picked)).ifPresent(each -> canvas.select(each.to()));
        if (selected != null && !read.screens().containsKey(selected)) selected = null;
        // The same cards may be joined another way now.
        emphasise();
        if (panel != null) panel.show(read, selected);
        if (full) {
            // A screen deleted closes its tab and leaves ◀ ▶; a way added or gone changes the jump bar.
            opened.retain(read.screens().keySet());
            // The first screen is on the map: its own tab takes the place of the one it was made in. Picked before the
            // tabs are drawn, or the graph would come to the front between the two and stop the game being played.
            if (tabs.getSelectionModel().getSelectedItem() == firstTab && !ScreenCards.noScreenYet(read)) {
                read.start().or(() -> read.screens().keySet().stream().findFirst()).ifPresent(canvas::select);
            }
            followPlay();
            drawTabs();
            drawJumps();
        }
        if (firstDrawn != null && !cards.isEmpty()) {
            // Once there are cards to fit and pick: a first read that failed or found none leaves it to the next.
            Runnable first = firstDrawn;
            firstDrawn = null;
            first.run();
        }
    }

    private static String summary(List<Card> cards) {
        long finished = cards.stream().filter(c -> c.state() == ScreenCards.State.FINISHED).count();
        return cards.isEmpty() ? "No screen yet." : cards.size() + (cards.size() == 1 ? " screen" : " screens") + ", "
                + finished + " finished";
    }

    /** The links the map only counts: the ways back, and other ways into a screen. */
    private static String notDrawn(int links) {
        return links == 0 ? "" : " · " + links + (links == 1 ? " link" : " links") + " not drawn";
    }

    /** A run's frame, off the FX thread: a screen its walk reached lights that screen. */
    private void telemetry(byte[] frame) {
        RunEvent event;
        try {
            event = RunFrames.decode(frame);
        } catch (RunFrames.Unreadable unreadable) {
            return;
        }
        if (!(event instanceof RunEvent.Step step)) return;
        ScreenStep.screen(step.action()).ifPresent(shown -> Platform.runLater(() -> {
            steppedAt = System.currentTimeMillis();
            if (graph.screens().containsKey(shown.constant())) reached(shown.constant());
        }));
    }

    /** A search hit's row: the screen's marker and name, and what matched when that was not its name. */
    private Node hitRow(GraphCanvas.Hit<Card> hit) {
        Label name = new Label(hit.node().name());
        HBox row = new HBox(8, canvas.thumb(hit.node().marker(), HIT_THUMB, "screen-row-thumb"), name);
        row.setAlignment(Pos.CENTER_LEFT);
        if (!hit.matched().isEmpty()) {
            Label matched = new Label(hit.matched());
            matched.getStyleClass().add("screen-panel-path");
            row.getChildren().add(matched);
        }
        return row;
    }

    private Node toolbar(boolean full) {
        // Found by more than its name, read off the map the canvas draws: a hit picked zooms to its card.
        TextField search = canvas.graph().searchField(card -> ScreenCards.terms(graph, card.constant()), this::hitRow);
        search.setPromptText("Find a screen…");
        search.setPrefColumnCount(full ? 16 : 10);
        Button fit = new Button("Fit");
        fit.setTooltip(new Tooltip(MapGuide.FIT));
        fit.setOnAction(e -> canvas.fit());
        Button out = new Button("−");
        out.setTooltip(new Tooltip(MapGuide.ZOOM_OUT));
        out.setOnAction(e -> canvas.graph().zoomOut());
        Button in = new Button("+");
        in.setTooltip(new Tooltip(MapGuide.ZOOM_IN));
        in.setOnAction(e -> canvas.graph().zoomIn());
        Button help = new Button("?");
        help.setTooltip(new Tooltip(MapGuide.GUIDE));
        help.setOnAction(e -> showGuide(help));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        said.getStyleClass().add("screen-panel-path");
        more.setTooltip(new Tooltip(MapGuide.MORE));
        // Read again each time it opens: the latest run's missed frames change while the window is open.
        more.setOnShowing(e -> more.getItems().setAll(moreItems()));
        HBox bar = new HBox(8, search);
        if (full) {
            Button next = new Button("▶▶ Next untried");
            next.setTooltip(new Tooltip(MapGuide.NEXT_UNTRIED));
            next.setOnAction(e -> nextUntried());
            panelShown.setTooltip(new Tooltip(MapGuide.PANEL));
            MenuItem tidy = new MenuItem("Tidy");
            tidy.setOnAction(e -> tidy());
            MenuItem whole = new MenuItem("⛶ Full screen");
            whole.setOnAction(e -> fullScreen());
            undo.setOnAction(e -> step(true));
            redo.setOnAction(e -> step(false));
            fixedMore.addAll(List.of(tidy, whole, undo, redo));
            bar.getChildren().addAll(next, out, fit, in, panelShown, more);
        } else {
            Button open = new Button("🗺 Open");
            open.setTooltip(new Tooltip(MapGuide.OPEN));
            open.setOnAction(e -> open(() -> services));
            bar.getChildren().addAll(out, fit, in, open);
        }
        more.getItems().setAll(moreItems());
        // Never "…" in the window: a button keeps its whole label, and only the count beside them gives way. The
        // overlay's narrow pane lets its buttons shrink, so none runs off its edge.
        if (full) {
            for (Node each : bar.getChildren()) {
                if (each instanceof Region region) region.setMinWidth(Region.USE_PREF_SIZE);
            }
            help.setMinWidth(Region.USE_PREF_SIZE);
        }
        said.setMinWidth(0);
        bar.getChildren().addAll(help, gap, said);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 10, 8, 10));
        bar.getStyleClass().add("screen-map-bar");
        return bar;
    }

    /**
     * ▶▶: the next input to try, as Discovery goes ({@link ScreenGraph#nextToExplore}, from the screen a live run
     * stands on, then its first input {@link ScreenGraph#left left}), its settings shown in the panel, where ▶ Try it
     * tries it. A screen with nothing cut, or not all cut, is shown big for its cut.
     */
    private void nextUntried() {
        Optional<String> next = graph.nextWork(Journal.liveAt(project));
        if (next.isEmpty()) {
            if (ScreenCards.noScreenYet(graph)) showScreen();
            tell(ScreenCards.noScreenYet(graph) ? "No screen yet: ❄ Freeze on the game's first screen."
                    : "Nothing is left to try: every screen reached is done.");
            return;
        }
        String constant = next.get();
        String field = graph.left(constant).stream().findFirst().orElse(null);
        panel.quiet();
        canvas.select(constant);
        panel.pickInput(field == null ? null : PartKey.own(field));
        side.show(SidePanel.Tab.SCREEN);
        if (field == null) showScreen();
        tell(field == null ? graph.shown(constant) + (graph.noneCut(constant) ? " has nothing cut yet"
                : " is not all cut") + ": ✂ Cut inputs on it"
                + (graph.noneCut(constant) ? "." : ", or press ✓ Every input is cut.")
                : "Next to try: " + graph.shown(constant) + " · " + field + ". ▶ Try it in the panel.");
    }

    /** Whether {@code click} fell on a card of the graph, not on a button of it, a link or the empty canvas. */
    private static boolean onCard(MouseEvent click) {
        for (Node at = click.getPickResult().getIntersectedNode(); at != null; at = at.getParent()) {
            if (at instanceof ButtonBase) return false;
            if (at.getStyleClass().contains(ScreenCanvas.CARD_VIEW)) return true;
        }
        return false;
    }

    /**
     * Tidy: the groups worked out again, which stay as they were while the map grows. Cards moved by hand go back in
     * theirs, after asking: no card keeps a corner of its own.
     */
    private void tidy() {
        if (cards == null || cards.stream().allMatch(card -> card.at() == null)) {
            canvas.regroup();
            canvas.fit();
            tell("The groups are worked out again from the map as it is now.");
            return;
        }
        Label question = new Label("Put every card back in its group? The places you moved them to are "
                + "taken out of Screens.java.");
        question.setWrapText(true);
        Modals.form(services, "Tidy the map", new VBox(question), () -> {
            tell(ScreenEdits.tidy(services));
            canvas.regroup();
            refresh();
        });
    }

    /**
     * Names {@code unnamed} in the screens' Java, one step of ↶: a map made before 2026-10-22 kept its shots by the
     * screen's constant, and shows none until its Java names them. On the FX thread; done once a project and session.
     */
    private void nameShots(List<ScreenShots.Unnamed> unnamed) {
        if (!SHOTS_NAMED.add(project)) return;
        if (unnamed.isEmpty()) return;
        Optional<String> failed = ScreenShots.adopt(services, unnamed);
        tell(failed.map(why -> "Some old shots were not named: " + why).orElse("Named " + unnamed.size()
                + (unnamed.size() == 1 ? " old shot" : " old shots") + " in Screens.java (↶ takes it back)."));
        readLater(true);
    }

    /** {@code text} in the toolbar, kept over the next read's summary. */
    private void tell(String text) {
        said.setText(text);
        saidOnce = true;
    }

    /**
     * What ⋯ holds, in the full window alone: Tidy, full screen, ↶ and ↷, then Missed frames ▸, the frames the latest
     * run saved when a wait timed out, only when it saved one.
     */
    List<MenuItem> moreItems() {
        List<MenuItem> items = new ArrayList<>(fixedMore);
        List<Path> frames = panel == null ? List.of() : panel.missedFrames();
        if (frames.isEmpty()) return items;
        Menu missed = new Menu("Missed frames");
        for (Path file : frames) {
            MenuItem item = new MenuItem(file.getFileName().toString());
            item.setMnemonicParsing(false);
            item.setOnAction(e -> openMissed(file));
            missed.getItems().add(item);
        }
        items.add(new SeparatorMenuItem());
        items.add(missed);
        return items;
    }

    /**
     * A missed frame opened frozen on a screen's board: the screen it shows, else the one picked, else the map's first,
     * so a board is in front to show it.
     */
    private void openMissed(Path file) {
        panel.openMissed(file, shows -> {
            String on = shows != null ? shows : selected != null ? selected : ScreenCards.root(graph).orElse(null);
            if (on == null) {
                // No screen to put the board under: the frame waits there, and the count says so.
                tell(file.getFileName() + " is open on a screen's board; map a screen first to see it.");
                return;
            }
            if (!on.equals(selected)) canvas.select(on);
            showScreen();
        });
    }

    /** The bar's first row, for a test. */
    Node bar() {
        return bar;
    }

    /** The row that starts and follows an explore run, for a test. */
    Node runBar() {
        return runBar.node();
    }
}
