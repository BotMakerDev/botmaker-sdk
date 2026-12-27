// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.map.ShotLayers.Layer;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.DoubleFunction;

/**
 * The 🗺 Screens window's Screen tab: the picked screen's shot as big as the tab, each input boxed where it is, the
 * picked one drawn picked (the user's call, 2026-10-18). A box clicked goes to the screen its input opens;
 * right-clicked, it picks its input, which the side panel then shows (2026-11-02). The wheel scrolls, Ctrl+wheel
 * zooms, a drag moves it; Fit draws it as wide as the tab again.
 *
 * <p>A cover ({@link #cover}) is drawn in the shot's place: the game live, which takes the wheel and the drag itself,
 * or a frame frozen off it, which zooms as the shot does.
 */
final class ScreenBoard {

    private static final double PADDING = 12;
    private static final double LEAST = 0.25;
    private static final double MOST = 6;
    private static final double STEP = 1.2;
    /** A mouse wheel's notch, in scroll pixels. */
    private static final double NOTCH = 40;
    private static final PseudoClass REFUSED = PseudoClass.getPseudoClass("refused");

    private final StackPane holder = new StackPane();
    private final ScrollPane scroller = new ScrollPane(holder);
    private final Label title = new Label();
    /** What the mouse does on the shot; a frame or the game in its place says its own on the line. */
    private final Label hint = new Label("Click a box: go where it leads · right-click: pick it · the wheel scrolls, "
            + "Ctrl+wheel zooms · a drag moves it");
    private final HBox bar;
    /** Wrapped, not squeezed: while cutting, a narrow board cut every button to "...". */
    private final FlowPane line = new FlowPane(8, 6);
    /** The shot's legend, on the bar so it never zooms nor scrolls away; empty for no screen. */
    private final StackPane legend = new StackPane();
    /** What the last action answered, under the line: the panel's own status may be scrolled out of view. */
    private final Label news = new Label();
    private final HBox newsRow;
    private final ToggleButton details = new ToggleButton("Details");
    /** The whole answer, under {@link #news} while Details is on: scrolled, so it never pushes the picture away. */
    private final Label whole = new Label();
    private static final double WHOLE_HEIGHT = 130;
    private final BorderPane root = new BorderPane(scroller);
    /** The shot at a width, its inputs boxed; null while no screen is picked. */
    private DoubleFunction<Optional<Node>> shotAt;
    /** What is drawn in the shot's place at a width; null for the shot. */
    private DoubleFunction<Node> cover;
    /** Whether {@link #cover} is the game live, which takes the wheel and the drag. */
    private final BooleanProperty live = new SimpleBooleanProperty();
    /** Whether a drag draws on the cover, a cut, rather than moving it. */
    private boolean held;
    /** Whether the screen shown is a website's page, its shot drawn at the board's width and scrolled. */
    private boolean wholePage;
    private String constant;
    /** What is said in the shot's place while no screen is shown. */
    private String nothing = "";
    /** What is asked in the shot's place while no screen is shown; null says {@link #nothing}. */
    private Node asked;
    /** What the board shows, so a poll that changed nothing draws nothing. */
    private Object drawn;
    /** How much wider than the tab the shot is drawn: 1 fits it. */
    private double zoom = 1;
    private double drawnWidth;
    /** The view's height the shot was last drawn for, 0 once zoomed: only a fitted shot depends on it. */
    private double drawnRoom;

    ScreenBoard() {
        holder.setPadding(new Insets(PADDING));
        holder.setAlignment(Pos.TOP_CENTER);
        scroller.setPannable(true);
        // Always there: a scrollbar coming and going with the shot's height would change its width, and so its height.
        scroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
        // At least as wide as the tab, so a fitted shot is centred, and wider once zoomed in, so it scrolls.
        holder.minWidthProperty().bind(Bindings.createDoubleBinding(() -> scroller.getViewportBounds() == null ? 0
                : scroller.getViewportBounds().getWidth(), scroller.viewportBoundsProperty()));
        scroller.getStyleClass().add("screen-panel-scroller");
        scroller.addEventFilter(ScrollEvent.SCROLL, e -> {
            // The wheel scrolls a tall page down; Ctrl with it zooms (the user's call, 2026-11-21).
            if (e.getDeltaY() == 0 || live.get() || shotAt == null && cover == null || !e.isShortcutDown()) return;
            // The wheel over a row of views drawn on the shot scrolls that row.
            for (Node at = e.getTarget() instanceof Node n ? n : null; at != null && at != scroller;
                 at = at.getParent()) {
                if (at instanceof ScrollPane) return;
            }
            e.consume();
            zoom = Math.clamp(zoom * Math.pow(STEP, e.getDeltaY() / NOTCH), LEAST, MOST);
            draw(true);
        });
        // The tab resized, or the lines over the shot taking or leaving room: the shot is drawn again to fit it.
        scroller.viewportBoundsProperty().addListener((o, was, is) -> {
            if (was == null || Math.abs(was.getWidth() - is.getWidth()) >= 8
                    || Math.abs(was.getHeight() - is.getHeight()) >= 8) draw(true);
        });
        title.getStyleClass().add("screen-panel-name");
        // The name is read before the hint, which is the one cut short.
        title.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(title, Priority.ALWAYS);
        Button fit = new Button("Fit");
        fit.setTooltip(new Tooltip("Draw the whole shot in the tab"));
        fit.setOnAction(e -> {
            zoom = 1;
            draw(true);
        });
        fit.setMinWidth(Region.USE_PREF_SIZE);
        hint.getStyleClass().add("screen-panel-path");
        hint.setMinWidth(0);
        hint.managedProperty().bind(hint.visibleProperty());
        bar = new HBox(10, title, hint, fit);
        bar.setAlignment(Pos.CENTER_LEFT);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setRowValignment(VPos.CENTER);
        line.managedProperty().bind(line.visibleProperty());
        line.visibleProperty().bind(Bindings.isNotEmpty(line.getChildren()));
        news.setWrapText(true);
        news.setMinHeight(Region.USE_PREF_SIZE);
        news.getStyleClass().add("screen-board-news");
        HBox.setHgrow(news, Priority.ALWAYS);
        Button dismiss = new Button("✕");
        dismiss.setTooltip(new Tooltip("Hide this message"));
        dismiss.setOnAction(e -> say(null));
        dismiss.setMinWidth(Region.USE_PREF_SIZE);
        details.setTooltip(new Tooltip("The whole answer, as the assistant reads it"));
        details.setMinWidth(Region.USE_PREF_SIZE);
        details.managedProperty().bind(details.visibleProperty());
        whole.setWrapText(true);
        whole.getStyleClass().add("screen-board-news");
        ScrollPane wholeRow = new ScrollPane(whole);
        wholeRow.setFitToWidth(true);
        wholeRow.setMaxHeight(WHOLE_HEIGHT);
        wholeRow.managedProperty().bind(wholeRow.visibleProperty());
        wholeRow.visibleProperty().bind(details.selectedProperty());
        newsRow = new HBox(8, news, details, dismiss);
        newsRow.setAlignment(Pos.CENTER_LEFT);
        // Its room is kept while the game is live: a picture that changes size takes the next click beside its button.
        newsRow.managedProperty().bind(newsRow.visibleProperty().or(live));
        newsRow.setVisible(false);
        legend.setAlignment(Pos.CENTER_LEFT);
        legend.managedProperty().bind(legend.visibleProperty());
        legend.visibleProperty().bind(Bindings.isNotEmpty(legend.getChildren()).and(live.not()));
        VBox top = new VBox(6, bar, line, legend, newsRow, wholeRow);
        top.setPadding(new Insets(6, 10, 6, 10));
        top.getStyleClass().add("screen-map-bar");
        root.setTop(top);
        root.getStyleClass().add("screen-map");
        root.getStylesheets().add(ScreenCanvas.SHEET);
        show(null, null, null, null);
    }

    Node node() {
        return root;
    }

    /** Puts {@code controls} on the bar, before Fit. */
    void controls(Node... controls) {
        for (Node each : controls) {
            if (each instanceof Region control) control.setMinWidth(Region.USE_PREF_SIZE);
        }
        bar.getChildren().addAll(bar.getChildren().size() - 1, List.of(controls));
    }

    /** {@code side} beside the board, out of its scroller so it never zooms; null takes it off. */
    void side(Node side) {
        root.setRight(side);
    }

    /** {@code shown} as the shot's legend, under the line; null takes it off. */
    void legend(Node shown) {
        if (shown == null) legend.getChildren().clear();
        else legend.getChildren().setAll(shown);
    }

    /** The shot shown with each layer in {@code hidden} hidden, the rest shown, not drawn again. */
    void layers(Set<Layer> hidden) {
        if (cover == null) holder.getChildren().forEach(drawn -> ShotLegend.apply(drawn, hidden));
    }

    /** What the line under the bar says and offers; nothing hides it. */
    void line(Node... said) {
        line.getChildren().setAll(said);
    }

    /** What the last action answered, kept until the next one or ✕; null or blank hides it. */
    void say(String said) {
        say(said, said);
    }

    /** {@link #say(String)}, {@code full} the whole answer {@code said} was made of: Details shows it. */
    void say(String said, String full) {
        boolean shown = said != null && !said.isBlank();
        news.setText(shown ? said.strip() : "");
        news.pseudoClassStateChanged(REFUSED, shown && refused(full == null ? said : full));
        // Off, it hides the whole answer too, whatever hid the row.
        details.setSelected(false);
        details.setVisible(shown && full != null && !full.strip().equals(said.strip()));
        whole.setText(details.isVisible() ? full.strip() : "");
        newsRow.setVisible(shown);
    }

    /** Whether {@code said} is a refusal, as the edits and the tools word one. */
    static boolean refused(String said) {
        String s = said.strip();
        return s.contains(ScreenEdits.NOT_WRITTEN) || s.contains(ScreenEdits.WRITTEN_IN_PART)
                || s.startsWith("It failed") || s.contains("Nothing was saved");
    }

    /**
     * Draws {@code drawn} at the board's width in the shot's place, {@code live} when it is the game itself, which
     * takes the wheel and the drag; null draws the shot again. A live cover is drawn fitted.
     */
    void cover(DoubleFunction<Node> drawn, boolean live) {
        if (drawn != cover || live != this.live.get()) zoom = 1;
        cover = drawn;
        hint();
        this.live.set(live);
        scroller.setPannable(!live && !held);
        draw(false);
    }

    /** {@code held}: a drag on the cover draws a cut there, and moves nothing; Ctrl+wheel still zooms. */
    void holdStill(boolean held) {
        this.held = held;
        scroller.setPannable(!live.get() && !held);
    }

    /**
     * Shows {@code constant}, called {@code name}, drawn by {@code shotAt}; {@code key} is everything the drawing is
     * made of, so a call with the same key draws nothing. Another screen is drawn fitted. Null {@code constant}: none.
     */
    void show(String constant, String name, Object key, DoubleFunction<Optional<Node>> shotAt) {
        if (!Objects.equals(constant, this.constant) && cover == null) zoom = 1;
        this.constant = constant;
        this.shotAt = shotAt;
        hint();
        title.setText(constant == null ? "No screen picked" : name);
        if (Objects.equals(key, drawn) && (constant != null || !holder.getChildren().isEmpty())) return;
        drawn = key;
        if (cover == null) draw(false);
    }

    /** No screen to show: {@code named} on the bar and {@code said} in the shot's place. */
    void none(String named, String said) {
        nothing = said;
        asked = null;
        show(null, null, said, null);
        title.setText(named);
    }

    /** No screen to show: {@code named} on the bar and {@code asked} in the shot's place. */
    void none(String named, Node asked) {
        this.asked = asked;
        show(null, null, asked, null);
        title.setText(named);
    }

    /** The shot shown with the input of field {@code picked} picked on it (null: none), not drawn again. */
    void repick(String picked) {
        if (cover == null) holder.getChildren().forEach(drawn -> ScreenCanvas.repick(drawn, picked));
    }

    /**
     * {@code whole}: the next screen shown is a website's page, its shot as tall as the page, drawn at the board's width
     * and scrolled down rather than drawn narrow enough to show whole.
     */
    void wholePage(boolean whole) {
        wholePage = whole;
    }

    /** What a click does on the shot's boxes, said while there is a shot with boxes. */
    private void hint() {
        hint.setVisible(cover == null && shotAt != null);
    }

    /** Draws the shot again; {@code resized} only when the room it is drawn in changed. */
    private void draw(boolean resized) {
        double width = width();
        double room = zoom != 1 || scroller.getViewportBounds() == null ? 0 : scroller.getViewportBounds().getHeight();
        if (resized && Math.abs(width - drawnWidth) < 1 && Math.abs(room - drawnRoom) < 1) return;
        drawnWidth = width;
        drawnRoom = room;
        if (cover != null) {
            holder.getChildren().setAll(fitted(cover.apply(width), width, cover));
            return;
        }
        if (shotAt == null && asked != null) {
            if (asked instanceof Region region) region.setMaxWidth(width);
            // Kept where it is when the tab is resized: it looks for the games again each time it is put on screen.
            if (!holder.getChildren().equals(List.of(asked))) holder.getChildren().setAll(asked);
            return;
        }
        if (shotAt == null) {
            holder.getChildren().setAll(said(nothing, width));
            return;
        }
        holder.getChildren().setAll(shotAt.apply(width).map(node -> fitted(node, width, w ->
                shotAt.apply(w).orElse(node))).orElseGet(() -> said("It has no shot yet: ❄ Freeze "
                + "while the game shows it, or ⋯ Screen ▸ Retake its shot.", width)));
    }

    /**
     * {@code node} drawn {@code width} wide, or, at zoom 1 when it comes out taller than the view (a portrait
     * frame), drawn again narrow enough to show whole: the width alone assumed a landscape one.
     */
    private Node fitted(Node node, double width, DoubleFunction<? extends Node> again) {
        if (zoom != 1 || scroller.getViewportBounds() == null || (wholePage && cover == null)) return node;
        double room = scroller.getViewportBounds().getHeight() - 2 * PADDING;
        double height = node instanceof Region region ? region.prefHeight(-1) : 0;
        if (room <= 0 || height <= room) return node;
        return again.apply(Math.max(160, Math.floor(width * room / height)));
    }

    /** How wide the shot is drawn: the tab's width less its padding, at the zoom. */
    private double width() {
        double seen = scroller.getViewportBounds() == null ? 0 : scroller.getViewportBounds().getWidth();
        return Math.max(160, Math.floor(((seen > 0 ? seen : 800) - 2 * PADDING) * zoom));
    }

    /** {@code text} no wider than {@code width}: the scroller gives a line all the room it asks for. */
    private static Label said(String text, double width) {
        Label label = new Label(text);
        label.setWrapText(true);
        if (width > 0) label.setMaxWidth(width);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }
}
