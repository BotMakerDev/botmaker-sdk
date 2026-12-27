// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.util.function.DoubleFunction;

/**
 * The game in the Screen tab, in place of the screen picked: live while it is played, which takes the wheel and the
 * drag itself, or a frame frozen off it, which Ctrl+wheel zooms and a drag moves. A frame holding cuts is put
 * {@link #aside} while another screen is looked at, and comes back as it was. Its buttons, {@link #tools}, are on the
 * panel's own bar.
 */
final class GameView {

    private static final double PADDING = 12;
    private static final double LEAST = 0.25;
    private static final double MOST = 6;
    private static final double STEP = 1.2;
    /** A mouse wheel's notch, in scroll pixels. */
    private static final double NOTCH = 40;

    private final StackPane holder = new StackPane();
    private final ScrollPane scroller = new ScrollPane(holder);
    /** Wrapped, not squeezed: while cutting, a narrow panel cut every button to "...". */
    private final FlowPane line = new FlowPane(8, 6);
    private final Button smaller = new Button("Smaller");
    private final HBox tools;
    private final BorderPane root = new BorderPane(scroller);
    private final AnswerLine answer;
    private final Runnable changed;
    /** The game at a width; null while there is none. */
    private DoubleFunction<Node> cover;
    /** Whether {@link #cover} is the game live, which takes the wheel and the drag. */
    private final BooleanProperty live = new SimpleBooleanProperty();
    /** Whether a drag draws on the cover, a cut, rather than moving it. */
    private boolean held;
    private boolean aside;
    /** How much wider than the view the game is drawn: 1 fits it. */
    private double zoom = 1;
    private double drawnWidth;
    /** The view's height the game was last drawn for, 0 once zoomed: only a fitted one depends on it. */
    private double drawnRoom;

    /** {@code answer} says what each action answered; {@code changed} runs each time {@link #shows()} changes. */
    GameView(AnswerLine answer, Runnable changed) {
        this.answer = answer;
        this.changed = changed;
        holder.setPadding(new Insets(PADDING));
        holder.setAlignment(Pos.TOP_CENTER);
        scroller.setPannable(true);
        // Always there: a scrollbar coming and going with the game's height would change its width, and so its height.
        scroller.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
        // At least as wide as the view, so a fitted game is centred, and wider once zoomed in, so it scrolls.
        holder.minWidthProperty().bind(Bindings.createDoubleBinding(() -> scroller.getViewportBounds() == null ? 0
                : scroller.getViewportBounds().getWidth(), scroller.viewportBoundsProperty()));
        scroller.getStyleClass().add("screen-panel-scroller");
        scroller.addEventFilter(ScrollEvent.SCROLL, e -> {
            // The wheel scrolls a tall frame down; Ctrl with it zooms (the user's call, 2026-11-21).
            if (e.getDeltaY() == 0 || live.get() || cover == null || !e.isShortcutDown()) return;
            e.consume();
            zoom = Math.clamp(zoom * Math.pow(STEP, e.getDeltaY() / NOTCH), LEAST, MOST);
            draw(true);
        });
        // The view resized, or the lines around it taking or leaving room: the game is drawn again to fit it.
        scroller.viewportBoundsProperty().addListener((o, was, is) -> {
            if (was == null || Math.abs(was.getWidth() - is.getWidth()) >= 8
                    || Math.abs(was.getHeight() - is.getHeight()) >= 8) draw(true);
        });
        Button fit = new Button("Fit");
        fit.setTooltip(new Tooltip("Draw the whole picture again; Ctrl+wheel zooms it, a drag moves it"));
        fit.setOnAction(e -> {
            zoom = 1;
            draw(true);
        });
        fit.setMinWidth(Region.USE_PREF_SIZE);
        smaller.setTooltip(new Tooltip("Back to the screen's own page (Esc). Cuts not saved yet are kept"));
        smaller.setMinWidth(Region.USE_PREF_SIZE);
        smaller.managedProperty().bind(smaller.visibleProperty());
        tools = new HBox(8, fit, smaller);
        tools.setAlignment(Pos.CENTER_LEFT);
        tools.managedProperty().bind(tools.visibleProperty());
        tools.setVisible(false);
        line.setAlignment(Pos.CENTER_LEFT);
        line.setRowValignment(VPos.CENTER);
        line.managedProperty().bind(line.visibleProperty());
        line.visibleProperty().bind(Bindings.isNotEmpty(line.getChildren()));
        live.addListener((o, was, is) -> keepRoom());
        line.setPadding(new Insets(0, 10, 6, 10));
        line.getStyleClass().add("screen-map-bar");
        root.setTop(line);
        root.getStyleClass().add("screen-map");
        root.getStylesheets().add(ScreenCanvas.SHEET);
    }

    Node node() {
        return root;
    }

    /** Whether the game is what the Screen tab shows: live or frozen, and not put {@link #aside}. */
    boolean shows() {
        return cover != null && !aside;
    }

    boolean isLive() {
        return live.get();
    }

    boolean isAside() {
        return cover != null && aside;
    }

    /** {@code aside}: the screen picked is shown instead, the game's picture kept with what is drawn on it. */
    void aside(boolean aside) {
        if (cover == null || aside == this.aside) return;
        this.aside = aside;
        told();
    }

    /** What <em>Smaller</em> does. */
    void onSmaller(Runnable then) {
        smaller.setOnAction(e -> then.run());
    }

    /** Whether <em>Smaller</em> is there: not while the game is played, which stops with the line's own button. */
    void offersSmaller(boolean offered) {
        smaller.setVisible(offered);
    }

    /** <em>Fit</em> and <em>Smaller</em>, there while the game shows. */
    Node tools() {
        return tools;
    }

    /** {@code side} beside the game, out of its scroller so it never zooms; null takes it off. */
    void side(Node side) {
        root.setRight(side);
    }

    /** What the line over the game says and offers; nothing hides it. */
    void line(Node... said) {
        line.getChildren().setAll(said);
    }

    /** {@link AnswerLine#say(String)}. */
    void say(String said) {
        answer.say(said);
    }

    /** {@link AnswerLine#say(String, String)}. */
    void say(String said, String full) {
        answer.say(said, full);
    }

    /**
     * Draws {@code drawn} at the view's width, {@code live} when it is the game itself, which takes the wheel and the
     * drag and is drawn fitted; null puts the game away.
     */
    void cover(DoubleFunction<Node> drawn, boolean live) {
        boolean shown = shows();
        if (drawn != cover || live != this.live.get()) zoom = 1;
        cover = drawn;
        aside = false;
        this.live.set(live && drawn != null);
        scroller.setPannable(!live && !held);
        draw(false);
        if (shown != shows()) told();
    }

    /** {@code held}: a drag on the frame draws a cut there, and moves nothing; Ctrl+wheel still zooms. */
    void holdStill(boolean held) {
        this.held = held;
        scroller.setPannable(!live.get() && !held);
    }

    private void told() {
        keepRoom();
        tools.setVisible(shows());
        changed.run();
    }

    private void keepRoom() {
        answer.keepRoom(live.get() && shows());
    }

    /** Draws the game again; {@code resized} only when the room it is drawn in changed. */
    private void draw(boolean resized) {
        double width = width();
        double room = zoom != 1 || scroller.getViewportBounds() == null ? 0 : scroller.getViewportBounds().getHeight();
        if (resized && Math.abs(width - drawnWidth) < 1 && Math.abs(room - drawnRoom) < 1) return;
        drawnWidth = width;
        drawnRoom = room;
        if (cover == null) holder.getChildren().clear();
        else holder.getChildren().setAll(fitted(cover.apply(width), width));
    }

    /**
     * {@code node} drawn {@code width} wide, or, at zoom 1 when it comes out taller than the view (a portrait
     * frame), drawn again narrow enough to show whole: the width alone assumed a landscape one.
     */
    private Node fitted(Node node, double width) {
        if (zoom != 1 || scroller.getViewportBounds() == null) return node;
        double room = scroller.getViewportBounds().getHeight() - 2 * PADDING;
        double height = node instanceof Region region ? region.prefHeight(-1) : 0;
        if (room <= 0 || height <= room) return node;
        return cover.apply(Math.max(160, Math.floor(width * room / height)));
    }

    /** How wide the game is drawn: the view's width less its padding, at the zoom. */
    private double width() {
        double seen = scroller.getViewportBounds() == null ? 0 : scroller.getViewportBounds().getWidth();
        return Math.max(160, Math.floor(((seen > 0 ? seen : 800) - 2 * PADDING) * zoom));
    }
}
