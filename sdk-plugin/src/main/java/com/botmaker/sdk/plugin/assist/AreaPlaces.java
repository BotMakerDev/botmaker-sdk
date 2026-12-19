// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.AreaWalk;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where a part the game shows sits in one of its screen's surveyed areas (2026-11-28): the area whose box on the frame
 * holds the part, and the part's place in that area's content. The box's whole view on the frame is matched on the
 * content picture, and the part is where it sits in that view: a row alike to others (a chevron, a toggle) is placed
 * at its own row, never at the first look-alike. The place is in boxes, across and down, never pixels, so a density
 * change keeps it.
 */
final class AreaPlaces {

    private AreaPlaces() {}

    /**
     * A part's area field, its place in that area's content (or in one of its views) and its size, in boxes across and
     * down; the view's column and row, −1 each in a stitched content.
     */
    record Placed(String field, double across, double down, double wide, double tall, int column, int row) {

        /** A place in a stitched content. */
        Placed(String field, double across, double down, double wide, double tall) {
            this(field, across, down, wide, tall, -1, -1);
        }

        /** This place, of the part {@code element} finds, else {@code picture}: what the area holds. */
        Inside of(Element element, ImageTemplate picture) {
            Inside in = element != null ? Inside.of(element, across, down, wide, tall)
                    : Inside.of(picture, across, down, wide, tall);
            return column >= 0 && row >= 0 ? in.column(column).row(row) : in;
        }
    }

    /** Whether a part can be placed in {@code area}: it was surveyed, as views or as a stitched content. */
    static boolean surveyed(Scrolling area) {
        return area.isViewed() || area.isMapped();
    }

    /**
     * The area of {@code screen} that holds {@code part}, the part's box on {@code frame}, and its place in that
     * area's content, the view matched at {@code confidence} (at most {@link AreaWalk#VIEW_SCORE}); empty when no
     * surveyed area's box holds it, or the view is not on the content (rows the survey did not see). In an area of
     * views (2026-12-08), the part's own cut is matched on each view, and it is placed in the one where it sits
     * nearest the middle, as a survey places its members.
     */
    static Optional<Placed> of(Reach reach, Path resources, double confidence, MapScreen screen, BufferedImage frame,
                               Rect part) {
        Point centre = part.center();
        for (Map.Entry<String, Scrolling> held : screen.areas().entrySet()) {
            Scrolling area = held.getValue();
            if (!surveyed(area)) continue;
            Optional<Rect> box = reach.onFrame(area.box(), frame);
            if (box.isEmpty() || !box.get().contains(centre)) continue;
            if (area.isViewed()) {
                Optional<Placed> placed = inView(resources, Math.min(confidence, AreaWalk.VIEW_SCORE), held.getKey(),
                        area, frame, part, box.get());
                if (placed.isPresent()) return placed;
                continue;
            }
            Optional<BufferedImage> content = read(resources.resolve(area.content()));
            if (content.isEmpty()) continue;
            Optional<Point> view = AreaWalk.view(frame, box.get(), content.get(),
                    Math.min(confidence, AreaWalk.VIEW_SCORE));
            if (view.isEmpty()) continue;
            int x = view.get().x() + centre.x() - box.get().x();
            int y = view.get().y() + centre.y() - box.get().y();
            return Optional.of(new Placed(held.getKey(), boxes(x, box.get().width()), boxes(y, box.get().height()),
                    boxes(part.width(), box.get().width()), boxes(part.height(), box.get().height())));
        }
        return Optional.empty();
    }

    /**
     * {@code part}, cut on {@code frame}, placed in the view of {@code area} it matches on at {@code score} nearest
     * that view's middle, in boxes of the view's own size (the box as surveyed: one shown a pixel smaller now would put
     * a part at its edge past it); empty when no view shows it (or none was saved).
     */
    private static Optional<Placed> inView(Path resources, double score, String field, Scrolling area,
                                           BufferedImage frame, Rect part, Rect shown) {
        Map<AreaSurvey.View, Rect> on = new LinkedHashMap<>();
        Rect box = shown;
        for (int c = 0; c < area.columns(); c++) {
            for (int r = 0; r < area.rows(); r++) {
                Path file = resources.resolve(area.viewFile(c, r));
                if (!Files.isRegularFile(file)) continue;
                Optional<BufferedImage> view = read(file);
                if (view.isEmpty()) continue;
                box = new Rect(0, 0, view.get().getWidth(), view.get().getHeight());
                AreaSurvey.View at = new AreaSurvey.View(c, r);
                AreaWalk.view(frame, part, view.get(), score).ifPresent(p -> on.put(at,
                        new Rect(p.x(), p.y(), part.width(), part.height())));
            }
        }
        Rect size = box;
        return AreaTools.central(on, size).map(seen -> {
            Rect at = seen.at();
            return new Placed(field, boxes(at.center().x(), size.width()), boxes(at.center().y(), size.height()),
                    boxes(at.width(), size.width()), boxes(at.height(), size.height()), seen.view().column(),
                    seen.view().row());
        });
    }

    /**
     * Each picture of {@code boxes}, cut on {@code frame} and noted as a button of the screen {@code typed} names,
     * placed in the content of the surveyed area it shows in: one write of the screen. What was placed, as a sentence
     * starting with a space; blank when none was (no surveyed area, none inside one, or not on its content).
     */
    static String placeCuts(AgentContext context, String typed, BufferedImage frame, Map<String, Rect> boxes) {
        StudioServices services = context.services();
        if (boxes.isEmpty() || services == null || services.resourcesDir() == null) return "";
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
        Optional<String> constant = ScreenBook.find(graph, typed);
        MapScreen screen = constant.map(graph.screens()::get).orElse(null);
        if (screen == null || screen.areas().values().stream().noneMatch(AreaPlaces::surveyed)) return "";
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) return "";
        double confidence = Frames.confidence(services);
        Map<String, Placed> places = new LinkedHashMap<>();
        boxes.forEach((name, box) -> of(reach.get(), services.resourcesDir(), confidence, screen, frame, box)
                .ifPresent(p -> places.put(name, p)));
        if (places.isEmpty()) return "";
        List<String> placed = new ArrayList<>();
        Optional<String> failed = FxCall.call(() -> ScreenEdits.editParts(services, constant.get(), s -> {
            MapScreen now = s;
            for (Map.Entry<String, Placed> place : places.entrySet()) {
                ImageTemplate picture = ScreenBook.picture(services, place.getKey());
                if (MapTools.buttonOf(now, picture).isEmpty()) continue;
                MapScreen before = now;
                now = now.placing(place.getValue().field(), place.getValue().of(null, picture));
                if (now != before) placed.add(place.getKey() + " in " + place.getValue().field());
            }
            return now;
        }));
        if (failed.isPresent()) return " Not placed in its scrolling area: " + failed.get();
        return placed.isEmpty() ? "" : " Placed in the scrolling area's content: " + String.join(", ", placed) + ".";
    }

    /** {@code px} in boxes {@code box} px wide, to a hundredth. */
    static double boxes(int px, int box) {
        return Math.round(px * 100.0 / box) / 100.0;
    }

    private static Optional<BufferedImage> read(Path file) {
        try {
            return Optional.ofNullable(ImageIO.read(file.toFile()));
        } catch (IOException | RuntimeException unread) {
            return Optional.empty();
        }
    }
}
