// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MultipleSelectionModel;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

/**
 * The project's image templates, as a tag rail beside a thumbnail grid. <b>The</b> gallery: the resource
 * manager embeds it and every picker opens it in a dialog ({@link TemplateGalleryDialog}), so there is one
 * rendering of "which templates exist and how are they filed" rather than the two that had drifted apart — a
 * tree in the manager and tag submenus in the picker, neither of which showed a picture at the size you pick
 * by and neither of which could be searched.
 *
 * <p>The rail's rows, the search, the sort and the several-tag pick are {@link TemplateGalleryModel}, and which
 * pictures are twins is {@link PictureTwins}, deliberately outside this class: they are the decisions (what a
 * group is, what an empty declared tag looks like, what a query matches) and they are testable without a
 * display. What is left here is genuinely a widget.
 *
 * <p>Selection is by tile, and multiple selection is opt-in ({@code multiSelect}) because the two callers
 * want different things: the manager tags and deletes in bulk, a single {@code ImageTemplate} slot holds
 * exactly one image. A template carrying two tags is one tile shown under either rail row — never two files.
 */
public final class TemplateGallery extends HBox {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final Preferences PREFS = Preferences.userNodeForPackage(TemplateGallery.class);
    private static final String SORT_KEY = "gallery.sort";
    private static final String SHOW_KEY = "gallery.show";
    private static final String EVERY_TAG_KEY = "gallery.everyTag";
    /** How far a press has to travel before it is a band and not a click on the background. */
    private static final double BAND_THRESHOLD = 4;

    /**
     * The project's host services: the picture folder, and the bot's tags and screens the rail lists.
     */
    private final StudioServices services;
    private final Path resourcesDir;
    private final boolean multiSelect;

    private final ListView<TemplateGalleryModel.Row> rail = new ListView<>();
    private final TextField search = new TextField();
    private final ComboBox<TemplateGalleryModel.Show> show = new ComboBox<>();
    private final ComboBox<TemplateGalleryModel.Sort> sort = new ComboBox<>();
    /** With several tags picked on the rail: pictures carrying every one of them, rather than any. */
    private final CheckBox everyTag = new CheckBox("Every tag");
    private final FlowPane grid = new FlowPane(10, 10);
    private final Label empty = new Label();
    /** "N selected · Select all · Clear" — only built, and only shown, for a multi-select gallery. */
    private final Label selectionCount = new Label();
    private final HBox selectionBar = new HBox(10);

    /** The tiles currently on screen, so a selection change repaints without rebuilding the grid. */
    private final Map<Path, Node> tiles = new LinkedHashMap<>();
    private final LinkedHashSet<Path> selected = new LinkedHashSet<>();

    /** The grid plus the rubber band drawn over it; the band is unmanaged, so it moves without re-laying out. */
    private final StackPane gridLayer = new StackPane();
    private final Rectangle band = new Rectangle();
    /** The selection the band adds to — everything already picked on a Ctrl-drag, nothing on a plain one. */
    private List<Path> bandBase = List.of();
    private double bandOriginX;
    private double bandOriginY;
    private boolean banding;
    /** While {@link #reload()} puts the rail's selection back, which redraws the grid once, when it is done. */
    private boolean restoring;
    /** While {@link #showAll} widens the filter: not remembered as this person's pick. */
    private boolean revealing;

    /** Whether the window holding the gallery is open; held so its listener lives as long as the gallery. */
    private final ObservableValue<Boolean> shown;
    /** The picture folder's watch while the window is open, else null. */
    private LibraryWatch watch;
    private Runnable onLibraryChanged = this::reload;

    /**
     * The library as of the last {@link #reload()}: files by tag, their tags, the declared set. Held so that a
     * keystroke in the search or a click on the rail redraws the grid without listing the folder, reading the
     * pictures' tags and reading the flow again; every change made here reloads.
     */
    private Map<String, List<Path>> byTag = Map.of();
    private TemplateManifest manifest = TemplateManifest.empty();
    private TagCatalog catalog = TagCatalog.empty();
    private Map<Path, TemplateGalleryModel.Facts> facts = Map.of();
    /** How many frames each moving picture holds, by name ({@link FrameViews#frames(StudioServices)}). */
    private Map<String, Integer> frames = Map.of();
    /** Asked of the bot's Java and decoded from every picture, so made only when shown, and dropped on reload. */
    private Set<Path> unused;
    private List<List<String>> twins;

    private Predicate<Path> filter = file -> true;
    private Runnable onSelectionChanged;
    private Runnable onTagChanged;
    private Consumer<Path> onActivate;

    public TemplateGallery(StudioServices services, boolean multiSelect) {
        super(10);
        this.services = services;
        this.resourcesDir = services.resourcesDir();
        this.multiSelect = multiSelect;
        getStyleClass().add("template-gallery");

        rail.setMinWidth(180);
        rail.setPrefWidth(180);
        rail.setCellFactory(v -> new RailCell());
        rail.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        rail.setTooltip(new Tooltip("Ctrl-click another tag to see both"));
        rail.getSelectionModel().selectedItemProperty().addListener((o, was, is) -> {
            // A heading is a label, not a bucket: keyboard navigation walks onto it, and on to the next row the
            // way it was going. Later, so the selection is not changed while it is changing.
            if (is instanceof TemplateGalleryModel.Heading) {
                int at = rail.getItems().indexOf(is);
                int from = rail.getItems().indexOf(was);
                Platform.runLater(() -> tidyRail(from > at ? at - 1 : at + 1));
            }
        });
        rail.getSelectionModel().getSelectedItems().addListener((ListChangeListener<TemplateGalleryModel.Row>) c -> {
            if (restoring) return;
            if (!(rail.getSelectionModel().getSelectedItem() instanceof TemplateGalleryModel.Heading)
                    && rail.getSelectionModel().getSelectedIndices().size() != 1) {
                // A range over a heading, All picked with a tag, or the last row Ctrl-clicked off.
                Platform.runLater(() -> tidyRail(0));
            }
            refreshGrid();
        });

        search.setPromptText("Search templates…");
        search.textProperty().addListener((o, was, is) -> refreshGrid());
        // The sort and the filter are how this person likes to look, so they carry over to the next window.
        show.getItems().setAll(TemplateGalleryModel.Show.values());
        show.setValue(TemplateGalleryModel.Show.fromId(PREFS.get(SHOW_KEY, null)));
        show.valueProperty().addListener((o, was, is) -> {
            if (!revealing) PREFS.put(SHOW_KEY, is.id());
            refreshGrid();
        });
        sort.getItems().setAll(TemplateGalleryModel.Sort.values());
        sort.setValue(TemplateGalleryModel.Sort.fromId(PREFS.get(SORT_KEY, null)));
        sort.valueProperty().addListener((o, was, is) -> {
            PREFS.put(SORT_KEY, is.id());
            refreshGrid();
        });
        everyTag.setTooltip(new Tooltip("Only pictures carrying every tag picked on the left"));
        everyTag.setSelected(PREFS.getBoolean(EVERY_TAG_KEY, false));
        everyTag.selectedProperty().addListener((o, was, is) -> {
            PREFS.putBoolean(EVERY_TAG_KEY, is);
            refreshGrid();
        });
        HBox.setHgrow(search, Priority.ALWAYS);
        HBox controls = new HBox(8, search, everyTag, show, sort);
        controls.setAlignment(Pos.CENTER_LEFT);

        grid.setPadding(new Insets(4));
        grid.setPrefWrapLength(520);
        grid.setMaxWidth(Double.MAX_VALUE);
        grid.setMaxHeight(Double.MAX_VALUE);
        band.getStyleClass().add("template-gallery-band");
        band.setManaged(false);
        band.setVisible(false);
        gridLayer.setAlignment(Pos.TOP_LEFT);
        gridLayer.setMaxWidth(Double.MAX_VALUE);
        gridLayer.setMaxHeight(Double.MAX_VALUE);
        gridLayer.getChildren().addAll(grid, band);
        ScrollPane scroll = new ScrollPane(gridLayer);
        scroll.setFitToWidth(true);
        // The layer has to reach the bottom of the viewport, or the empty space under the last row belongs to
        // the ScrollPane and a band cannot be started in the most natural place to start one.
        scroll.setFitToHeight(true);
        installBand();

        empty.getStyleClass().add("template-gallery-empty");
        empty.setWrapText(true);

        VBox right = new VBox(8, controls, selectionBar(), scroll, empty);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        getChildren().addAll(rail, right);
        reload();
        // A picture the assistant cuts while the window is open shows at once; watched only while shown. A tag it sets
        // is the bot's Java, not the folder's: it shows at the next reload.
        shown = sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        shown.addListener((o, was, is) -> watch(is));
    }

    /** Called instead of {@link #reload()} when the picture folder changes under the window. */
    public void setOnLibraryChanged(Runnable onLibraryChanged) {
        this.onLibraryChanged = onLibraryChanged;
    }

    private void watch(boolean on) {
        if (watch != null) watch.close();
        watch = on ? LibraryWatch.start(TemplateLibrary.imagesDir(resourcesDir), () -> onLibraryChanged.run()) : null;
    }

    /** Narrows the gallery to the templates {@code filter} accepts — a group picker offers only its own. */
    public void setFilter(Predicate<Path> filter) {
        this.filter = filter == null ? file -> true : filter;
        refreshGrid();
    }

    /** Called whenever the selection changes, so a dialog can enable its Choose button. */
    public void setOnSelectionChanged(Runnable onSelectionChanged) {
        this.onSelectionChanged = onSelectionChanged;
    }

    /** Called whenever the rail moves to another tag, so a dialog can retitle its per-tag actions. */
    public void setOnTagChanged(Runnable onTagChanged) {
        this.onTagChanged = onTagChanged;
    }

    /** Called on a double-click — "pick this one and be done". */
    public void setOnActivate(Consumer<Path> onActivate) {
        this.onActivate = onActivate;
    }

    /** The selected template files, in the order they were selected. */
    public List<Path> selectedFiles() {
        return List.copyOf(selected);
    }

    /** Re-reads the library and the tag catalog from disk, keeping the rail row and selection where it can. */
    public void reload() {
        // See TemplateEditors.items: the placeholder is made on the first look at a project's pictures, not
        // written into every project at creation. Best-effort, for the same reason.
        try {
            TemplateLibrary.ensurePlaceholder(resourcesDir);
        } catch (IOException ignored) {
            // an unwritable folder is a gallery with one fewer cell, not a refusal
        }
        List<String> was = selectedTags();
        catalog = TemplateLibrary.tagCatalog(services);
        manifest = TemplateLibrary.manifest(services);
        Map<String, List<Path>> read = new LinkedHashMap<>(TemplateLibrary.listByTag(services));
        Map<String, List<Path>> screens = ScreenGroups.of(services, read.getOrDefault(TemplateManifest.ALL, List.of()));
        read.putAll(screens);
        byTag = read;
        facts = factsOf(byTag.getOrDefault(TemplateManifest.ALL, List.of()));
        frames = FrameViews.frames(services);
        unused = null;
        twins = null;
        List<TemplateGalleryModel.Row> rows = TemplateGalleryModel.rows(byTag, catalog, List.copyOf(screens.keySet()));
        // One grid at the end, not one per row the selection passes through on the way back.
        restoring = true;
        try {
            rail.getItems().setAll(rows);
            rail.getSelectionModel().clearSelection();
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i) instanceof TemplateGalleryModel.TagRow t
                        && was.stream().anyMatch(tag -> tag.equalsIgnoreCase(t.tag()))) {
                    rail.getSelectionModel().select(i);
                }
            }
            if (rail.getSelectionModel().isEmpty()) rail.getSelectionModel().clearAndSelect(0);
        } finally {
            restoring = false;
        }
        refreshGrid();
    }

    /**
     * Lets go of every heading on the rail, and of All once a tag is picked with it, so what is highlighted is
     * what the grid shows; when nothing is left, the tag row at {@code fallback}, else All.
     */
    private void tidyRail(int fallback) {
        MultipleSelectionModel<TemplateGalleryModel.Row> model = rail.getSelectionModel();
        List<Integer> picked = List.copyOf(model.getSelectedIndices());
        boolean withAll = picked.contains(0) && picked.size() > 1;
        for (int i : picked) {
            if (rail.getItems().get(i) instanceof TemplateGalleryModel.Heading || (withAll && i == 0)) {
                model.clearSelection(i);
            }
        }
        if (model.isEmpty()) {
            boolean tag = fallback >= 0 && fallback < rail.getItems().size()
                    && rail.getItems().get(fallback) instanceof TemplateGalleryModel.TagRow;
            model.clearAndSelect(tag ? fallback : 0);
        }
    }

    /** When each picture was written and how many pixels it has, read off the file and its header. */
    private static Map<Path, TemplateGalleryModel.Facts> factsOf(List<Path> files) {
        Map<Path, TemplateGalleryModel.Facts> read = new HashMap<>();
        for (Path file : files) {
            try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
                long area = 0;
                Iterator<ImageReader> readers = in == null ? Collections.emptyIterator() : ImageIO.getImageReaders(in);
                if (readers.hasNext()) {
                    ImageReader reader = readers.next();
                    try {
                        reader.setInput(in);
                        area = (long) reader.getWidth(0) * reader.getHeight(0);
                    } finally {
                        reader.dispose();
                    }
                }
                read.put(file, new TemplateGalleryModel.Facts(Files.getLastModifiedTime(file).toMillis(), area));
            } catch (IOException | RuntimeException ignored) {
                // a picture that won't read sorts as the oldest and smallest
            }
        }
        return read;
    }

    /** The pictures no line of the bot uses: its {@code Pictures} constant has no use, or it has no constant. */
    private Set<Path> unused() {
        if (unused == null) {
            PluginValues values = services.pluginValues();
            unused = byTag.getOrDefault(TemplateManifest.ALL, List.of()).stream()
                    .filter(file -> TemplateUses.find(values, TemplateLibrary.baseName(file)).isEmpty())
                    .collect(Collectors.toSet());
        }
        return unused;
    }

    /** The library's groups of pictures that look the same or nearly ({@link PictureTwins}). */
    private List<List<String>> twins() {
        if (twins == null) {
            Map<String, BufferedImage> pictures = new HashMap<>();
            for (Path file : byTag.getOrDefault(TemplateManifest.ALL, List.of())) {
                String name = TemplateLibrary.baseName(file);
                try {
                    // A moving picture is its first frame here: two strips of one sprite are twins.
                    BufferedImage strip = ImageIO.read(file.toFile());
                    pictures.put(name, strip == null ? null
                            : FrameStrip.first(strip, frames.getOrDefault(name, 1)));
                } catch (IOException | IllegalArgumentException ignored) {
                    // a picture that won't decode, or a strip its count does not split, has no twin
                }
            }
            twins = PictureTwins.groups(pictures);
        }
        return twins;
    }

    /**
     * Selects exactly {@code files} that are on screen, as a caller re-opening a picker would want. One the
     * rail, the search or the filter hides is left out: a Choose that hands back a picture nobody could see,
     * or one the filter refused, is the surprise {@link #refreshGrid} already guards against.
     */
    public void setSelection(Collection<Path> files) {
        selected.clear();
        files.stream().filter(tiles::containsKey).forEach(selected::add);
        tiles.forEach((file, node) -> node.pseudoClassStateChanged(SELECTED, selected.contains(file)));
        refreshSelectionBar();
        if (onSelectionChanged != null) onSelectionChanged.run();
    }

    /**
     * Selects {@code files}, first moving the rail to All and clearing the search when one of them is out of
     * view — what a caller that has just saved, renamed or imported pictures, or is reopening a picker on the
     * current one, wants: the pictures it names, in sight. One the filter refuses is still left out.
     */
    public void reveal(Collection<Path> files) {
        if (!tiles.keySet().containsAll(files)) {
            search.clear();
            showAll();
            rail.getSelectionModel().clearAndSelect(0);   // All, which rows() always puts first
        }
        setSelection(files);
    }

    /**
     * Shows every picture, used or not, without remembering it as this person's filter: a picker choosing one for a
     * slot offers them all, whatever Manage Pictures was left on.
     */
    public void showAll() {
        revealing = true;
        try {
            show.setValue(TemplateGalleryModel.Show.ALL);
        } finally {
            revealing = false;
        }
    }

    /** Selects every template the grid is currently showing — the tag being viewed, narrowed by the search. */
    public void selectAll() {
        setSelection(List.copyOf(tiles.keySet()));
    }

    /** Drops the selection without moving the rail or the search. */
    public void clearSelection() {
        setSelection(List.of());
    }

    /**
     * The bar above the grid that says how many tiles are picked and offers the two answers to "now what" —
     * all of them, or none. A single-select gallery has no such state, so it gets no bar at all rather than a
     * permanently-empty strip.
     */
    private HBox selectionBar() {
        if (!multiSelect) {
            selectionBar.setManaged(false);
            selectionBar.setVisible(false);
            return selectionBar;
        }
        selectionCount.getStyleClass().add("template-gallery-selection-count");
        Hyperlink all = new Hyperlink("Select all");
        all.setOnAction(e -> selectAll());
        Hyperlink none = new Hyperlink("Clear");
        none.setOnAction(e -> clearSelection());
        selectionBar.getChildren().addAll(selectionCount, all, none);
        selectionBar.setAlignment(Pos.CENTER_LEFT);
        selectionBar.getStyleClass().add("template-gallery-selection-bar");
        refreshSelectionBar();
        return selectionBar;
    }

    private void refreshSelectionBar() {
        if (!multiSelect) return;
        int n = selected.size();
        // The empty state is where the gesture is taught, now that a plain click no longer accumulates.
        selectionCount.setText(n == 0
                ? "Click to select · Ctrl-click to add · drag a box for several"
                : n + " selected");
    }

    /**
     * The rail row currently shown — a declared tag, or {@link TemplateManifest#ALL} / {@code UNTAGGED}. The
     * two computed rows are named the same way as real ones on purpose; {@link #selectedRealTag()} is what
     * asks the question a per-tag action needs answered.
     */
    public String selectedTag() {
        List<String> tags = selectedTags();
        return tags.size() == 1 ? tags.getFirst() : TemplateManifest.ALL;
    }

    /**
     * The rail rows picked, in the rail's order; All drops out once another is picked with it, and nothing
     * picked is All.
     */
    private List<String> selectedTags() {
        List<String> tags = rail.getSelectionModel().getSelectedItems().stream()
                .filter(TemplateGalleryModel.TagRow.class::isInstance)
                .map(row -> ((TemplateGalleryModel.TagRow) row).tag())
                .distinct()
                .toList();
        if (tags.size() > 1) tags = tags.stream().filter(tag -> !TemplateManifest.ALL.equals(tag)).toList();
        return tags.isEmpty() ? List.of(TemplateManifest.ALL) : tags;
    }

    /**
     * The selected tag when it is one templates can be filed under, else null ("All", "Untagged" and a screen's group
     * are not).
     */
    public String selectedRealTag() {
        String tag = selectedTag();
        return TemplateManifest.isSyntheticTag(tag) || TemplateGalleryModel.isScreenKey(tag) ? null : tag;
    }

    private void refreshGrid() {
        List<String> tags = selectedTags();
        everyTag.setManaged(tags.size() > 1);
        everyTag.setVisible(tags.size() > 1);
        List<Path> files = TemplateGalleryModel.underTags(byTag, tags, everyTag.isSelected()).stream()
                .filter(filter).toList();
        List<Path> matched = TemplateGalleryModel.matching(files, search.getText());
        TemplateGalleryModel.Show showing = show.getValue();
        List<Path> shown = showing == TemplateGalleryModel.Show.UNUSED
                ? matched.stream().filter(unused()::contains).toList() : matched;
        List<Path> visible = TemplateGalleryModel.sorted(shown, sort.getValue(), facts);
        Map<String, List<String>> twinOf = new HashMap<>();
        if (showing == TemplateGalleryModel.Show.TWINS) {
            visible = TemplateGalleryModel.twinsFirst(visible, twins());
            for (List<String> group : twins()) {
                for (String name : group) twinOf.put(name, group.stream().filter(n -> !n.equals(name)).toList());
            }
        }

        tiles.clear();
        grid.getChildren().clear();
        for (Path file : visible) {
            String name = TemplateLibrary.baseName(file);
            Node tile = tile(file, catalog.declaredOnly(manifest.tagsOf(name)), twinOf.getOrDefault(name, List.of()));
            tiles.put(file, tile);
            grid.getChildren().add(tile);
        }
        // Keep only what is still on screen selected: acting on a tile the user can no longer see is the kind
        // of surprise a search box invites.
        selected.retainAll(tiles.keySet());
        tiles.forEach((file, node) -> node.pseudoClassStateChanged(SELECTED, selected.contains(file)));
        refreshSelectionBar();
        if (onSelectionChanged != null) onSelectionChanged.run();
        if (onTagChanged != null) onTagChanged.run();

        empty.setText(visible.isEmpty() ? emptyMessage(tags, files.isEmpty(), matched.isEmpty()) : "");
        empty.setManaged(visible.isEmpty());
        empty.setVisible(visible.isEmpty());
    }

    private String emptyMessage(List<String> tags, boolean nothingAtAll, boolean nothingMatches) {
        if (!nothingAtAll && nothingMatches) return "No template here matches \"" + search.getText().trim() + "\".";
        if (!nothingAtAll) return show.getValue() == TemplateGalleryModel.Show.UNUSED
                ? "The bot uses every picture here." : "No two pictures here look alike.";
        if (tags.size() > 1) return "No picture carries " + (everyTag.isSelected() ? "every one" : "any") + " of "
                + String.join(", ", tags) + ".";
        if (TemplateManifest.ALL.equals(tags.getFirst())) return "This project has no image templates yet.";
        if (TemplateGalleryModel.isScreenKey(tags.getFirst())) {
            return "This screen of the map names no picture yet: its marker and inputs are cut in 🗺 Screens.";
        }
        return "Nothing is filed under \"" + tags.getFirst() + "\" yet.";
    }

    /**
     * A template as a picture with its name under it, at {@code size} pixels — the tile without the behaviour. A
     * moving one, whose file holds {@code frames} frames, shows its first and says how many it has.
     *
     * <p>Public and static because "what does a template look like in a list" is asked outside the grid too:
     * the resource manager's end-of-import summary shows what arrived, and it should look like the gallery it
     * arrived into rather than be a second, worse rendering of the same thing.
     */
    public static VBox plainTile(Path file, double size, int frames) {
        VBox box = new VBox(4);
        box.getStyleClass().add("template-tile");
        box.setAlignment(Pos.TOP_CENTER);
        box.setPrefWidth(size + 24);

        // A fixed-height holder rather than the ImageView itself: thumbnails preserve their ratio, so a wide
        // and a tall one differ in height, and rows of tiles would step up and down across the grid.
        StackPane picture = new StackPane();
        picture.setMinHeight(size);
        picture.setPrefHeight(size);
        ImageView thumb = thumbnail(file, size, frames);
        if (thumb != null) picture.getChildren().add(thumb);
        box.getChildren().add(picture);

        Label name = new Label(TemplateLibrary.baseName(file) + (frames > 1 ? "  ·  " + frames + " frames" : ""));
        name.getStyleClass().add("template-tile-name");
        name.setMaxWidth(size + 16);
        box.getChildren().add(name);
        return box;
    }

    /**
     * One template: its picture at the size you would judge it by, its name, the tags it carries and, when twins
     * are shown, the names of its twins.
     */
    private Node tile(Path file, List<String> tags, List<String> twinNames) {
        VBox box = plainTile(file, 96, frames.getOrDefault(TemplateLibrary.baseName(file), 1));
        if (!twinNames.isEmpty()) {
            Label like = new Label("like " + String.join(", ", twinNames));
            like.getStyleClass().add("template-gallery-empty");
            like.setWrapText(true);
            like.setMaxWidth(112);
            box.getChildren().add(like);
        }

        if (!tags.isEmpty()) {
            FlowPane chips = new FlowPane(3, 3);
            chips.setAlignment(Pos.CENTER);
            for (String tag : tags) {
                Label chip = new Label(tag);
                chip.getStyleClass().add("template-tile-chip");
                chips.getChildren().add(chip);
            }
            box.getChildren().add(chips);
        }

        box.setOnMouseClicked(e -> onTileClicked(file, e));
        return box;
    }

    private void onTileClicked(Path file, MouseEvent e) {
        if (e.getClickCount() >= 2) {
            if (onActivate != null) onActivate.accept(file);
            return;
        }
        if (!multiSelect) {
            setSelection(List.of(file));
            return;
        }
        // The two click gestures every file manager has, and in that order of frequency. A plain click
        // *replaces*: making it toggle instead was meant to advertise multi-select, and what it actually did was
        // make looking at a second template select both — so the common gesture, "show me that one", was the one
        // that behaved unlike everywhere else. Ctrl toggles. Taking several at once is the band's job now:
        // Shift-click extended over the grid's *wrap* order, which reads as a rectangle only by accident and
        // swept up whole rows the user never crossed.
        List<Path> next = new ArrayList<>();
        if (e.isShortcutDown()) {
            next.addAll(selected);
            if (!next.remove(file)) next.add(file);
        } else {
            next.add(file);
        }
        setSelection(next);
    }

    /**
     * Selection by dragging a box over the grid — the gesture a folder of thumbnails is expected to have.
     *
     * <p>It is installed on the layer under the tiles, and starts only where a press lands on the background,
     * so a press on a tile is still that tile's click. A plain drag replaces the selection; Ctrl-drag adds to
     * what was already picked. A press that never travels is a click on the background, which is how a
     * selection is cleared — the behaviour the ScrollPane handler used to carry on its own.
     */
    private void installBand() {
        gridLayer.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            if (e.getButton() != MouseButton.PRIMARY) return;
            if (e.getTarget() != gridLayer && e.getTarget() != grid) return;
            if (!multiSelect) {
                setSelection(List.of());
                return;
            }
            banding = true;
            bandBase = e.isShortcutDown() ? List.copyOf(selected) : List.of();
            Point2D origin = gridLayer.sceneToLocal(e.getSceneX(), e.getSceneY());
            bandOriginX = origin.getX();
            bandOriginY = origin.getY();
            stretchBand(bandOriginX, bandOriginY);
            band.setVisible(false);   // nothing to draw until the press actually travels
        });
        gridLayer.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            if (!banding) return;
            Point2D here = gridLayer.sceneToLocal(e.getSceneX(), e.getSceneY());
            stretchBand(here.getX(), here.getY());
            if (!band.isVisible() && (band.getWidth() >= BAND_THRESHOLD || band.getHeight() >= BAND_THRESHOLD)) {
                band.setVisible(true);
            }
            if (band.isVisible()) applyBand();
        });
        gridLayer.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            if (!banding) return;
            boolean travelled = band.isVisible();
            banding = false;
            band.setVisible(false);
            // A press on the background that went nowhere: clear, or — on Ctrl — leave the selection alone.
            if (!travelled) setSelection(bandBase);
        });
    }

    /** Redraws the band as the rectangle between where the press started and where the pointer is now. */
    private void stretchBand(double x, double y) {
        band.setX(Math.min(bandOriginX, x));
        band.setY(Math.min(bandOriginY, y));
        band.setWidth(Math.abs(x - bandOriginX));
        band.setHeight(Math.abs(y - bandOriginY));
    }

    /** Everything the band touches, on top of what it started with. Live, so the drag shows what it will take. */
    private void applyBand() {
        Bounds box = band.getBoundsInParent();
        List<Path> next = new ArrayList<>(bandBase);
        tiles.forEach((file, tile) -> {
            Bounds where = gridLayer.sceneToLocal(tile.localToScene(tile.getBoundsInLocal()));
            if (box.intersects(where) && !next.contains(file)) next.add(file);
        });
        setSelection(next);
    }

    /** A rail row: a heading, or a tag with its count. */
    private static final class RailCell extends ListCell<TemplateGalleryModel.Row> {
        @Override protected void updateItem(TemplateGalleryModel.Row item, boolean isEmpty) {
            super.updateItem(item, isEmpty);
            getStyleClass().remove("template-gallery-heading");
            setDisable(false);
            if (isEmpty || item == null) {
                setText(null);
                return;
            }
            switch (item) {
                case TemplateGalleryModel.Heading heading -> {
                    setText(heading.text());
                    getStyleClass().add("template-gallery-heading");
                    // Disabled so a click can't land on it at all; the listener's bounce-back is the backstop
                    // for keyboard navigation, which walks straight through a disabled cell.
                    setDisable(true);
                }
                case TemplateGalleryModel.TagRow tag -> setText(tag.tag() + "  (" + tag.count() + ")");
            }
        }
    }

    /**
     * The picture at {@code file}, scaled to fit {@code size}, or {@code null} when there is nothing to show.
     *
     * <p>A missing file is an ordinary state, not an error — a template whose PNG was deleted outside the
     * editor still has its constant, and the tile renders as its name alone. This used to be Studio's
     * {@code ImageTemplatePicker.thumbnail}; it is six lines and reaching back across the plugin boundary
     * for them would be the only thing tying this gallery to a host.
     */
    private static ImageView thumbnail(Path file, double size, int frames) {
        try {
            if (!Files.exists(file)) return null;
            return FrameViews.firstFrame(new ImageView(FrameViews.load(file, size, size, frames, false)), frames);
        } catch (Exception e) {
            return null;
        }
    }
}
