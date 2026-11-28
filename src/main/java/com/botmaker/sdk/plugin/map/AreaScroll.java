// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.plugin.assist.MapAudit.Audit;
import com.botmaker.sdk.plugin.assist.MapAudit.Spot;
import com.botmaker.sdk.plugin.map.ScreenCanvas.Box;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.DoubleConsumer;

/**
 * A screen's surveyed area as 🗺's panel draws it (layout B, 2026-11-28): over the area's box on the shot, the area's
 * whole content, scrolled in place under the wheel, a thin bar at its side showing where; each part placed in the area
 * is boxed at its place in that content and scrolls with it. What stays around the box is the shot, drawn still.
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
            // Only an area that scrolls down is drawn so: its content one box wide, scrolled by the wheel.
            if (!area.isMapped() || area.wide() > 1.01) continue;
            Optional<Rect> box = boxOn(area, audit, shotWidth, shotHeight);
            Path content = resources.resolve(area.content());
            if (box.isEmpty() || !Files.isRegularFile(content)) continue;
            List<Placed> parts = new ArrayList<>();
            for (Row row : rows) {
                if (!(row.input() instanceof ScreenPart part)) continue;
                Optional<Inside> in = area.placeOf(MapScreen.elementOf(part), MapScreen.pictureOf(part));
                if (in.isEmpty()) continue;
                parts.add(new Placed(row, in.get().across(), in.get().down(), in.get().wide(), in.get().tall()));
            }
            drawn.add(new Drawn(held.getKey(), box.get(), content, List.copyOf(parts)));
        }
        return List.copyOf(drawn);
    }

    /** Whether {@code row}'s part is one of {@code drawn}'s, so drawn in its area rather than on the shot. */
    static boolean inOne(List<Drawn> drawn, Row row) {
        return drawn.stream().anyMatch(d -> d.parts().stream().anyMatch(p -> p.row().field().equals(row.field())));
    }

    /** Where {@code area}'s box is on the shot: of the frame, or measured from its picture where the audit saw it. */
    private static Optional<Rect> boxOn(Scrolling area, Audit audit, int shotWidth, int shotHeight) {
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
