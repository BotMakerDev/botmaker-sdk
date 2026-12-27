// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.plugin.assist.MapAudit.Audit;
import com.botmaker.sdk.plugin.assist.MapAudit.Spot;
import com.botmaker.sdk.plugin.map.ScreenCanvas.Box;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * A screen's surveyed area as 🗺's panel draws it (layout B, 2026-11-28): over the area's box on the shot, the area's
 * whole content, scrolled in place under the wheel, a thin bar at its side showing where; each part placed in the area
 * is boxed at its place in that content and scrolls with it. What stays around the box is the shot, drawn still. An
 * area surveyed as views (2026-12-08) shows one view over its box instead, and a strip of them all under the shot.
 */
final class AreaScroll {

    /** A part's box drawn at its place in the content, this many panel pixels a side, when its place holds no size. */
    static final double PART = 16;

    /** How wide the bar showing where the view is. */
    static final double BAR = 4;

    private AreaScroll() {}

    /** A part of the area: its row, its place in the content and its size in boxes, across and down (size 0: unknown). */
    record Placed(Row row, double across, double down, double wide, double tall) {

        /** The part's rectangle in a box {@code width} × {@code height} panel pixels: its size, else a mark. */
        Rect2D boxIn(double width, double height) {
            double w = wide > 0 && tall > 0 ? wide * width : PART;
            double h = wide > 0 && tall > 0 ? tall * height : PART;
            return new Rect2D(across * width - w / 2, down * height - h / 2, w, h);
        }
    }

    /** A rectangle in panel pixels. */
    record Rect2D(double x, double y, double width, double height) {}

    /**
     * One surveyed area to draw: its field, its box on the shot in the shot's pixels, its content file, and the parts
     * placed in it.
     */
    record Drawn(String field, Rect box, Path content, List<Placed> parts) {}

    /**
     * Each surveyed area of {@code screen} whose box is known on its
     * {@code shotWidth} × {@code shotHeight} shot and whose content file is there: a box of the frame always is, one
     * measured from a picture where {@code audit} found that picture. {@code rows} whose part sits in it are its parts.
     */
    static List<Drawn> of(MapScreen screen, List<Row> rows, Audit audit, int shotWidth,
                          int shotHeight, Path resources) {
        if (screen == null || resources == null || shotWidth <= 0 || shotHeight <= 0) return List.of();
        List<Drawn> drawn = new ArrayList<>();
        for (Map.Entry<String, Scrolling> held : screen.areas().entrySet()) {
            Scrolling area = held.getValue();
            // Only an area that scrolls down is drawn so: its content one box wide, scrolled by the wheel. One surveyed
            // as views is drawn by its views ({@link #viewed}).
            if (area.isViewed() || !area.isMapped() || area.wide() > 1.01) continue;
            Optional<Rect> box = boxOn(area, audit, shotWidth, shotHeight);
            Path content = resources.resolve(area.content());
            if (box.isEmpty() || !Files.isRegularFile(content)) continue;
            List<Placed> parts = new ArrayList<>();
            placed(screen, area, rows, (row, in) -> parts.add(placed(row, in)));
            drawn.add(new Drawn(held.getKey(), box.get(), content, List.copyOf(parts)));
        }
        return List.copyOf(drawn);
    }

    /** Each of {@code rows} whose part of {@code screen} has a place in its {@code area}, with that place. */
    private static void placed(MapScreen screen, Scrolling area, List<Row> rows, BiConsumer<Row, Inside> each) {
        for (Row row : rows) {
            screen.part(row.key()).flatMap(part -> area.placeOf(MapScreen.elementOf(part), MapScreen.pictureOf(part)))
                    .ifPresent(in -> each.accept(row, in));
        }
    }

    private static Placed placed(Row row, Inside in) {
        return new Placed(row, in.across(), in.down(), in.wide(), in.tall());
    }

    /** Whether {@code row}'s part is one of {@code drawn}'s, so drawn in its area rather than on the shot. */
    static boolean inOne(List<Drawn> drawn, Row row) {
        return drawn.stream().anyMatch(d -> d.parts().stream().anyMatch(p -> p.row().field().equals(row.field())));
    }

    /**
     * One area surveyed as views to draw (2026-12-08, spec § Board): its field, its box on the shot in the shot's
     * pixels, each view's picture that is there, and the parts placed in each view, at their places in its box.
     */
    record Viewed(String field, Rect box, Map<AreaSurvey.View, Path> views,
                  Map<AreaSurvey.View, List<Placed>> parts) {}

    /**
     * Each area of {@code screen} surveyed as views whose box is known on the shot (as {@link #of} finds it) and that
     * has a view picture in {@code resources}; an area that scrolls across or both ways too. {@code rows} whose part
     * names a view of it are that view's parts.
     */
    static List<Viewed> viewed(MapScreen screen, List<Row> rows, Audit audit, int shotWidth, int shotHeight,
                               Path resources) {
        if (screen == null || resources == null || shotWidth <= 0 || shotHeight <= 0) return List.of();
        List<Viewed> viewed = new ArrayList<>();
        for (Map.Entry<String, Scrolling> held : screen.areas().entrySet()) {
            Scrolling area = held.getValue();
            if (!area.isViewed()) continue;
            Optional<Rect> box = boxOn(area, audit, shotWidth, shotHeight);
            if (box.isEmpty()) continue;
            Map<AreaSurvey.View, Path> views = new LinkedHashMap<>();
            for (int r = 0; r < area.rows(); r++) {
                for (int c = 0; c < area.columns(); c++) {
                    Path file = resources.resolve(area.viewFile(c, r));
                    if (Files.isRegularFile(file)) views.put(new AreaSurvey.View(c, r), file);
                }
            }
            if (views.isEmpty()) continue;
            Map<AreaSurvey.View, List<Placed>> parts = new LinkedHashMap<>();
            placed(screen, area, rows, (row, in) -> {
                AreaSurvey.View view = new AreaSurvey.View(in.column(), in.row());
                // A part of a view with no picture has nowhere to be drawn: it stays on the shot, listed as loose.
                if (in.inView() && views.containsKey(view)) parts.computeIfAbsent(view, v -> new ArrayList<>())
                        .add(placed(row, in));
            });
            Map<AreaSurvey.View, List<Placed>> kept = new LinkedHashMap<>();
            parts.forEach((view, list) -> kept.put(view, List.copyOf(list)));
            viewed.add(new Viewed(held.getKey(), box.get(), Collections.unmodifiableMap(views),
                    Collections.unmodifiableMap(kept)));
        }
        return List.copyOf(viewed);
    }

    /** Whether {@code row}'s part is placed in a view of one of {@code viewed}, so drawn there rather than on the shot. */
    static boolean inViews(List<Viewed> viewed, Row row) {
        return viewed.stream().anyMatch(v -> v.parts().values().stream().flatMap(List::stream)
                .anyMatch(p -> p.row().field().equals(row.field())));
    }

    /**
     * {@code viewed}'s views as its strip lays them out: one line when they go one way (a list, a sideways area), else
     * row by row, the columns across.
     */
    static List<List<AreaSurvey.View>> grid(Viewed viewed) {
        List<AreaSurvey.View> all = viewed.views().keySet().stream()
                .sorted(Comparator.comparingInt(AreaSurvey.View::row).thenComparingInt(AreaSurvey.View::column))
                .toList();
        boolean oneWay = all.stream().map(AreaSurvey.View::row).distinct().count() <= 1
                || all.stream().map(AreaSurvey.View::column).distinct().count() <= 1;
        if (oneWay) return all.isEmpty() ? List.of() : List.of(all);
        Map<Integer, List<AreaSurvey.View>> byRow = new TreeMap<>();
        all.forEach(view -> byRow.computeIfAbsent(view.row(), r -> new ArrayList<>()).add(view));
        return byRow.values().stream().map(List::copyOf).toList();
    }

    /**
     * The view {@code viewed} shows: the one holding the part whose field is {@code picked}, else {@code chosen} (the
     * thumbnail last clicked) while it is still a view, else the start, else its first.
     */
    static AreaSurvey.View shown(Viewed viewed, String picked, AreaSurvey.View chosen) {
        if (picked != null) {
            for (Map.Entry<AreaSurvey.View, List<Placed>> view : viewed.parts().entrySet()) {
                if (view.getValue().stream().anyMatch(p -> p.row().field().equals(picked))) return view.getKey();
            }
        }
        if (chosen != null && viewed.views().containsKey(chosen)) return chosen;
        AreaSurvey.View start = new AreaSurvey.View(0, 0);
        return viewed.views().containsKey(start) ? start : grid(viewed).getFirst().getFirst();
    }

    /**
     * The view an arrow key moves to from {@code now}: in a grid, {@code across} columns along its row and {@code down}
     * rows, the column kept as near as the row allows; in one line, either key steps along it. Never past an end.
     */
    static AreaSurvey.View step(Viewed viewed, AreaSurvey.View now, int across, int down) {
        List<List<AreaSurvey.View>> lines = grid(viewed);
        for (int line = 0; line < lines.size(); line++) {
            int at = lines.get(line).indexOf(now);
            if (at < 0) continue;
            if (lines.size() == 1) {
                List<AreaSurvey.View> only = lines.getFirst();
                return only.get(Math.clamp(at + across + down, 0, only.size() - 1));
            }
            int row = Math.clamp(line + down, 0, lines.size() - 1);
            List<AreaSurvey.View> to = lines.get(row);
            if (row == line) return to.get(Math.clamp(at + across, 0, to.size() - 1));
            // A row of other columns (a ragged grid): the view nearest the column left.
            return to.stream().min(Comparator.comparingInt(v -> Math.abs(v.column() - now.column()))).orElse(now);
        }
        return now;
    }

    /** How tall a view's thumbnail in the strip is, in panel pixels. */
    static final double THUMB = 48;

    /** Whether the part whose field is {@code picked} is in a view of {@code viewed}. */
    static boolean holds(Viewed viewed, String picked) {
        return viewed.parts().values().stream().flatMap(List::stream).anyMatch(p -> p.row().field().equals(picked));
    }

    /** What a screen's picture shows of an area: the picture, and the area's box on it in its pixels. */
    record Seen(Image shot, Rectangle2D box) {}

    /** How many points across and down two pictures are compared at. */
    private static final int POINTS = 24;

    /** The view of {@code views} most like what {@code seen} shows; empty when none can be read. */
    static Optional<AreaSurvey.View> nearest(Map<AreaSurvey.View, Image> views, Seen seen) {
        return views.entrySet().stream().filter(view -> readable(view.getValue()) && readable(seen.shot()))
                .min(Comparator.comparingDouble(view -> apart(view.getValue(), seen))).map(Map.Entry::getKey);
    }

    private static boolean readable(Image image) {
        return !image.isError() && image.getPixelReader() != null;
    }

    /** How far apart in colour {@code view} and what {@code seen} shows are. */
    private static double apart(Image view, Seen seen) {
        double apart = 0;
        for (int i = 0; i < POINTS; i++) {
            for (int j = 0; j < POINTS; j++) {
                double across = (i + 0.5) / POINTS;
                double down = (j + 0.5) / POINTS;
                Color one = at(view, across * view.getWidth(), down * view.getHeight());
                Color other = at(seen.shot(), seen.box().getMinX() + across * seen.box().getWidth(),
                        seen.box().getMinY() + down * seen.box().getHeight());
                apart += Math.abs(one.getRed() - other.getRed()) + Math.abs(one.getGreen() - other.getGreen())
                        + Math.abs(one.getBlue() - other.getBlue());
            }
        }
        return apart;
    }

    private static Color at(Image image, double x, double y) {
        return image.getPixelReader().getColor(Math.clamp((int) x, 0, (int) image.getWidth() - 1),
                Math.clamp((int) y, 0, (int) image.getHeight() - 1));
    }

    /** A viewed area as the board draws it: the view shown over its box on the shot, and its strip under the shot. */
    record Views(Node over, Node strip) {}

    /** What shows the view holding a part picked since, kept on the view {@link #views} draws over the box. */
    private record OnPick(Consumer<String> picked) {}

    /**
     * {@code viewed} over {@code at}, its box as the panel draws the shot: the view {@code first} fitted to the box,
     * each of its parts boxed and handed to {@code clicked} on a click, the part whose field is {@code picked} drawn
     * picked; and its strip, a thumbnail per view, the shown one outlined, a dot on each view holding parts. A
     * thumbnail clicked shows its view, and so does a part of another view picked later ({@link #repick}); each view
     * shown is handed to {@code shows}, so a redraw keeps it. The arrow keys step through the views once either was
     * clicked; {@code keys} hears whether they hold the keys, and {@code hadKeys} gives them back after a redraw.
     *
     * @param seen what the screen's picture shows of the area, when nothing else says which view to show: the view most
     *             like it replaces {@code first} once the views are read; null to keep {@code first}
     */
    static Views views(Viewed viewed, Box at, AreaSurvey.View first, String picked,
                       BiConsumer<Row, MouseEvent> clicked, Consumer<AreaSurvey.View> shows, Seen seen, boolean hadKeys,
                       Consumer<Boolean> keys) {
        Map<AreaSurvey.View, Image> thumbs = new LinkedHashMap<>();
        Map<AreaSurvey.View, Image> planes = new LinkedHashMap<>();
        // Read off the FX thread, once per drawing: an area of many views would stall each redraw, and a view read
        // again on each click left the box empty, the shot under it showing, until it came (2026-12-09).
        viewed.views().forEach((view, file) -> {
            thumbs.put(view, new Image(file.toUri().toString(), 0, THUMB, true, true, true));
            planes.put(view, new Image(file.toUri().toString(), at.width(), at.height(), false, true, true));
        });
        Pane over = new Pane();
        over.getStyleClass().add("screen-area");
        over.setLayoutX(at.x());
        over.setLayoutY(at.y());
        over.setPrefSize(at.width(), at.height());
        over.setMinSize(at.width(), at.height());
        over.setMaxSize(at.width(), at.height());
        over.setClip(new Rectangle(at.width(), at.height()));
        VBox strip = new VBox(2);
        strip.getStyleClass().add("screen-view-strip");
        Showing showing = new Showing(viewed, at, clicked, shows, thumbs, planes, over, strip, picked);
        if (seen == null) showing.accept(first);
        else showing.guess(first, seen);
        over.getProperties().put(OnPick.class, new OnPick(showing::picked));
        // The arrow keys step through the views once the area or its strip was clicked (2026-12-09). Focus is taken on
        // the release: the card's press hands it to the board's scroller after any filter here, so a press lost it.
        // The board redraws on its own (an audit, a reload), each time with new nodes: whether the keys were here is
        // handed to {@code keys}, and an area that had them takes them back once drawn again.
        for (Node keyed : List.of(over, strip)) {
            keyed.setFocusTraversable(true);
            keyed.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> keyed.requestFocus());
            keyed.addEventHandler(KeyEvent.KEY_PRESSED, showing::key);
            keyed.focusedProperty().addListener((o, was, is) -> {
                // Lost to a redraw, the node gone from the scene: the new one takes them back, so nothing changes.
                if (is || keyed.getScene() != null) keys.accept(is);
            });
        }
        if (hadKeys) {
            over.sceneProperty().addListener(new ChangeListener<>() {
                @Override
                public void changed(ObservableValue<? extends Scene> seen, Scene before, Scene now) {
                    if (now == null) return;
                    seen.removeListener(this);
                    over.requestFocus();
                }
            });
        }
        Tooltip.install(over, new Tooltip(viewed.field() + ": one of its views; pick another in its strip under the "
                + "shot, or step with the arrow keys"));
        return new Views(over, strip);
    }

    /** What {@link #views} drew, showing one view at a time: over the box, and outlined in the strip. */
    private static final class Showing implements Consumer<AreaSurvey.View> {
        private final Viewed viewed;
        private final Box at;
        private final BiConsumer<Row, MouseEvent> clicked;
        private final Consumer<AreaSurvey.View> shows;
        private final Map<AreaSurvey.View, Image> thumbs;
        private final Map<AreaSurvey.View, Image> planes;
        private final Pane over;
        private final VBox strip;
        /** The view's picture, one node for every view: it keeps the last view's until the next one is read. */
        private final ImageView plane = new ImageView();
        private String picked;
        private AreaSurvey.View now;
        /** Whether the view shown is only the first, until the one most like the screen's picture is known. */
        private boolean guessing;

        Showing(Viewed viewed, Box at, BiConsumer<Row, MouseEvent> clicked, Consumer<AreaSurvey.View> shows,
                Map<AreaSurvey.View, Image> thumbs, Map<AreaSurvey.View, Image> planes, Pane over, VBox strip,
                String picked) {
            this.viewed = viewed;
            this.at = at;
            this.clicked = clicked;
            this.shows = shows;
            this.thumbs = thumbs;
            this.planes = planes;
            this.over = over;
            this.strip = strip;
            this.picked = picked;
        }

        /** An arrow key: the view it steps to shown, the key kept from scrolling the panel. */
        void key(KeyEvent key) {
            if (key.isShortcutDown() || key.isAltDown() || key.isShiftDown()) return;
            int across = switch (key.getCode()) {
                case LEFT -> -1;
                case RIGHT -> 1;
                default -> 0;
            };
            int down = switch (key.getCode()) {
                case UP -> -1;
                case DOWN -> 1;
                default -> 0;
            };
            if (across == 0 && down == 0) return;
            key.consume();
            AreaSurvey.View then = step(viewed, now, across, down);
            if (!then.equals(now)) accept(then);
        }

        /** {@code first} now, and once every view is read the one most like {@code seen}, unless one was asked for. */
        void guess(AreaSurvey.View first, Seen seen) {
            guessing = true;
            draw(first);
            List<Image> unread = new ArrayList<>(thumbs.values());
            Runnable read = () -> {
                if (guessing && unread.isEmpty()) accept(nearest(thumbs, seen).orElse(first));
            };
            for (Image thumb : thumbs.values()) {
                if (thumb.getProgress() >= 1 || thumb.isError()) {
                    unread.remove(thumb);
                    continue;
                }
                thumb.progressProperty().addListener((o, was, is) -> {
                    if (is.doubleValue() < 1 || !unread.remove(thumb)) return;
                    // After the picture itself is there: it is set once its progress was told.
                    Platform.runLater(read);
                });
                thumb.errorProperty().addListener((o, was, is) -> {
                    if (is && unread.remove(thumb)) Platform.runLater(read);
                });
            }
            read.run();
        }

        @Override
        public void accept(AreaSurvey.View view) {
            guessing = false;
            shows.accept(view);
            draw(view);
        }

        private void draw(AreaSurvey.View view) {
            now = view;
            show(planes.get(view), view);
            List<Node> drawn = new ArrayList<>();
            drawn.add(plane);
            drawn.addAll(viewBoxes(viewed, view, at, picked, clicked));
            over.getChildren().setAll(drawn);
            Label head = new Label(ScreenParts.plain(viewed.field()) + ": its views, the one shown outlined");
            head.setWrapText(true);
            head.getStyleClass().add("screen-shot-missing-title");
            strip.getChildren().setAll(head);
            List<List<AreaSurvey.View>> lines = grid(viewed);
            for (List<AreaSurvey.View> line : lines) {
                // One line wraps at the board's width; a grid's rows stay rows.
                Pane row = lines.size() == 1 ? new FlowPane(2, 2) : new HBox(2);
                for (AreaSurvey.View each : line) row.getChildren().add(thumbnail(viewed, each, thumbs.get(each),
                        each.equals(view), this));
                strip.getChildren().add(row);
            }
        }

        /** {@code image}, {@code view}'s, on the plane once read; until then the plane keeps what it shows. */
        private void show(Image image, AreaSurvey.View view) {
            if (image == null) return;
            if (image.getProgress() >= 1 || image.isError()) {
                plane.setImage(image);
                return;
            }
            // Once, however many times the view is stepped onto while it loads.
            image.progressProperty().addListener(new ChangeListener<>() {
                @Override
                public void changed(ObservableValue<? extends Number> seen, Number before, Number done) {
                    if (done.doubleValue() < 1) return;
                    seen.removeListener(this);
                    if (view.equals(now)) plane.setImage(image);
                }
            });
        }

        /** The part whose field is {@code field} picked since: its view shown when it is another. */
        void picked(String field) {
            picked = field;
            AreaSurvey.View then = shown(viewed, field, now);
            if (!then.equals(now) || guessing && holds(viewed, field)) accept(then);
        }
    }

    /** {@code view}'s parts boxed at {@code at}'s size, over its picture. */
    private static List<Node> viewBoxes(Viewed viewed, AreaSurvey.View view, Box at, String picked,
                                        BiConsumer<Row, MouseEvent> clicked) {
        List<Node> plane = new ArrayList<>();
        for (Placed part : viewed.parts().getOrDefault(view, List.of())) {
            Rect2D drawnAt = part.boxIn(at.width(), at.height());
            Rectangle box = new Rectangle(drawnAt.x(), drawnAt.y(), drawnAt.width(), drawnAt.height());
            box.getStyleClass().addAll("screen-shot-box", "screen-shot-box-" + part.row().state().name()
                    .toLowerCase(Locale.ROOT));
            ScreenCanvas.pickable(box, part.row().field(), "screen-shot-box-picked", picked);
            Tooltip.install(box, new Tooltip(part.row().label() + ": " + part.row().result() + "\nIn " + viewed.field()
                    + ", view " + view.column() + "," + view.row() + ", " + part.across() + " across, " + part.down()
                    + " down"));
            box.setOnMouseClicked(e -> clicked.accept(part.row(), e));
            plane.add(box);
        }
        return plane;
    }

    /** {@code view}'s thumbnail in the strip: outlined when {@code shown}, a dot when it holds parts; clicked, shown. */
    private static Node thumbnail(Viewed viewed, AreaSurvey.View view, Image image, boolean shown,
                                  Consumer<AreaSurvey.View> show) {
        StackPane thumb = new StackPane(new ImageView(image));
        thumb.getStyleClass().add("screen-view");
        if (shown) thumb.getStyleClass().add("screen-view-shown");
        int held = viewed.parts().getOrDefault(view, List.of()).size();
        if (held > 0) {
            Circle dot = new Circle(4);
            dot.getStyleClass().add("screen-view-parts");
            dot.setMouseTransparent(true);
            StackPane.setAlignment(dot, Pos.TOP_RIGHT);
            thumb.getChildren().add(dot);
        }
        Tooltip.install(thumb, new Tooltip("Column " + view.column() + ", row " + view.row() + ": " + held
                + (held == 1 ? " part" : " parts")));
        thumb.setOnMouseClicked(e -> {
            show.accept(view);
            e.consume();
        });
        return thumb;
    }

    /**
     * A pick since {@code drawn} was drawn: a viewed area {@link #views} drew there shows the view holding the part
     * picked, before {@link ScreenCanvas#repick} restyles its boxes.
     */
    static void repick(Node drawn, String picked) {
        if (drawn.getProperties().get(OnPick.class) instanceof OnPick on) on.picked().accept(picked);
    }

    /** Where {@code area}'s box is on the shot: of the frame, or measured from its picture where the audit saw it. */
    static Optional<Rect> boxOn(Scrolling area, Audit audit, int shotWidth, int shotHeight) {
        if (area.box().isOfFrame()) return Optional.of(area.box().place(new Rect(0, 0, shotWidth, shotHeight)));
        if (audit == null || area.box().anchor() == null) return Optional.empty();
        return audit.of(area.box().anchor().id()).map(Spot::at).map(area.box()::place);
    }

    /**
     * {@code drawn} over {@code at}, its box as the panel draws the shot: the content fitted to the box's width,
     * scrolled from its top, each part boxed and handed to {@code clicked} on a click, the part whose field is
     * {@code picked} drawn picked.
     */
    static Node node(Drawn drawn, Box at, String picked, BiConsumer<Row, MouseEvent> clicked) {
        Image content = new Image(drawn.content().toUri().toString(), at.width(), 0, true, true);
        double tall = content.getHeight();
        Group plane = new Group(new ImageView(content));
        for (Placed part : drawn.parts()) {
            Rect2D drawnAt = part.boxIn(at.width(), at.height());
            Rectangle box = new Rectangle(drawnAt.x(), drawnAt.y(), drawnAt.width(), drawnAt.height());
            box.getStyleClass().addAll("screen-shot-box", "screen-shot-box-" + part.row().state().name()
                    .toLowerCase(Locale.ROOT));
            ScreenCanvas.pickable(box, part.row().field(), "screen-shot-box-picked", picked);
            Tooltip.install(box, new Tooltip(part.row().label() + ": " + part.row().result() + "\nIn " + drawn.field()
                    + ", " + part.across() + " across, " + part.down() + " down"));
            box.setOnMouseClicked(e -> clicked.accept(part.row(), e));
            plane.getChildren().add(box);
        }
        Rectangle bar = new Rectangle(at.width() - BAR, 0, BAR, barHeight(at.height(), tall));
        bar.getStyleClass().add("screen-area-bar");
        bar.setMouseTransparent(true);
        Pane view = new Pane(plane, bar);
        view.getStyleClass().add("screen-area");
        view.setLayoutX(at.x());
        view.setLayoutY(at.y());
        view.setPrefSize(at.width(), at.height());
        view.setMinSize(at.width(), at.height());
        view.setMaxSize(at.width(), at.height());
        view.setClip(new Rectangle(at.width(), at.height()));
        double[] offset = {0};
        Wheel wheel = new Wheel(deltaY -> {
            offset[0] = clamp(offset[0] - deltaY, at.height(), tall);
            plane.setTranslateY(-offset[0]);
            bar.setY(barTop(offset[0], at.height(), tall));
        });
        view.getProperties().put(Wheel.class, wheel);
        view.setOnScroll(e -> {
            wheel.turn().accept(e.getDeltaY());
            e.consume();
        });
        Tooltip.install(view, new Tooltip(drawn.field() + ": its whole content, scrolled by the wheel"));
        return view;
    }

    /** What turns an area's view by the wheel's delta, kept on the view {@link #node} draws. */
    private record Wheel(DoubleConsumer turn) {}

    /**
     * The wheel over {@code boxes}, the pane the views {@link #node} drew sit in, scrolls the area under it: a box drawn
     * over an area (a part saved before its survey, a marker) hands the wheel on to it rather than to the panel.
     */
    static void passWheel(Pane boxes) {
        boxes.addEventHandler(ScrollEvent.SCROLL, e -> {
            for (Node child : boxes.getChildren()) {
                if (child.getProperties().get(Wheel.class) instanceof Wheel wheel
                        && child.getBoundsInParent().contains(e.getX(), e.getY())) {
                    wheel.turn().accept(e.getDeltaY());
                    e.consume();
                    return;
                }
            }
        });
    }

    /** The field of the area of {@code areas}, each at its box on the panel, whose box holds {@code at}'s centre. */
    static Optional<String> over(Map<String, Box> areas, Box at) {
        double x = at.x() + at.width() / 2;
        double y = at.y() + at.height() / 2;
        return areas.entrySet().stream()
                .filter(a -> x >= a.getValue().x() && x < a.getValue().x() + a.getValue().width()
                        && y >= a.getValue().y() && y < a.getValue().y() + a.getValue().height())
                .map(Map.Entry::getKey).findFirst();
    }

    /** {@code offset} kept so a {@code view} tall window stays on a {@code tall} plane. */
    static double clamp(double offset, double view, double tall) {
        return Math.max(0, Math.min(Math.max(0, tall - view), offset));
    }

    /** How tall the bar is in a {@code view} tall window over a {@code tall} plane: its share, never under 8. */
    static double barHeight(double view, double tall) {
        return tall <= view ? view : Math.max(8, view * view / tall);
    }

    /** Where the bar's top is, the window {@code offset} down a {@code tall} plane. */
    static double barTop(double offset, double view, double tall) {
        if (tall <= view) return 0;
        return offset / (tall - view) * (view - barHeight(view, tall));
    }
}
