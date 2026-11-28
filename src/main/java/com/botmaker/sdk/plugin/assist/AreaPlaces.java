// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.AreaWalk;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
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

    /** A part's area field and its place in that area's content. */
    record Placed(String field, Inside inside) {}

    /**
     * The area of {@code screen} (the screen {@code constant}) that holds {@code part}, the part's box on {@code frame},
     * and its place in that area's content, the view matched at {@code confidence} (at most
     * {@link AreaWalk#VIEW_SCORE});
     * empty when no surveyed area's box holds it, or the view is not on the content (rows the survey did not see).
     */
    static Optional<Placed> of(Reach reach, Path resources, double confidence, String constant, MapScreen screen,
                               BufferedImage frame, Rect part) {
        Point centre = part.center();
        for (Map.Entry<String, Scrolling> held : screen.areas().entrySet()) {
            Scrolling area = held.getValue();
            if (!area.isMapped()) continue;
            Optional<Rect> box = reach.onFrame(area.box(), frame);
            if (box.isEmpty() || !box.get().contains(centre)) continue;
            Optional<BufferedImage> content = read(resources.resolve(area.content()));
            if (content.isEmpty()) continue;
            Optional<Point> view = AreaWalk.view(frame, box.get(), content.get(),
                    Math.min(confidence, AreaWalk.VIEW_SCORE));
            if (view.isEmpty()) continue;
            int x = view.get().x() + centre.x() - box.get().x();
            int y = view.get().y() + centre.y() - box.get().y();
            Inside inside = Inside.of(BotConstants.input(constant, held.getKey()), boxes(x, box.get().width()),
                    boxes(y, box.get().height()));
            return Optional.of(new Placed(held.getKey(), inside));
        }
        return Optional.empty();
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
        if (screen == null || screen.areas().values().stream().noneMatch(Scrolling::isMapped)) return "";
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) return "";
        double confidence = Frames.confidence(services);
        Map<String, Placed> places = new LinkedHashMap<>();
        boxes.forEach((name, box) -> of(reach.get(), services.resourcesDir(), confidence, constant.get(), screen,
                frame, box).ifPresent(p -> places.put(name, p)));
        if (places.isEmpty()) return "";
        List<String> placed = new ArrayList<>();
        Optional<String> failed = FxCall.call(() -> ScreenBook.update(services, constant.get(), s -> {
            MapScreen now = s;
            for (Map.Entry<String, Placed> place : places.entrySet()) {
                ImageTemplate picture = ScreenBook.picture(services, place.getKey());
                Optional<String> field = MapTools.buttonOf(now, picture);
                if (field.isEmpty() || !(now.inputs().get(field.get()) instanceof Button button)) continue;
                now = below(now.withInput(field.get(), button.in(place.getValue().inside())), field.get(),
                        place.getValue().field());
                placed.add(place.getKey() + " in " + place.getValue().field());
            }
            return now;
        }));
        if (failed.isPresent()) return " Not placed in its scrolling area: " + failed.get();
        return placed.isEmpty() ? "" : " Placed in the scrolling area's content: " + String.join(", ", placed) + ".";
    }

    /**
     * {@code screen} with its input {@code field} after its area {@code area}: a part's {@code .in(Inside.of(list, …))}
     * names the area's field, which Java declares only above it. The area lets the part's picture go if it held it
     * unplaced: it has its place now. Unchanged when it is after it already, or either is not an input of it.
     */
    static MapScreen below(MapScreen placed, String field, String area) {
        MapScreen screen = placed;
        if (screen.inputs().get(area) instanceof Scrolling held && screen.inputs().get(field) instanceof Button part
                && held.has(part.picture())) {
            screen = screen.withInput(area, held.holding(held.members().stream()
                    .filter(m -> !m.id().equals(part.picture().id())).toList()));
        }
        List<String> order = List.copyOf(screen.inputs().keySet());
        int part = order.indexOf(field);
        int held = order.indexOf(area);
        if (part < 0 || held < 0 || part > held) return screen;
        Map<String, Input> moved = new LinkedHashMap<>();
        for (String name : order) {
            if (name.equals(field)) continue;
            moved.put(name, screen.inputs().get(name));
            if (name.equals(area)) moved.put(field, screen.inputs().get(field));
        }
        return new MapScreen(screen.setup(), moved, screen.readouts(), screen.marks(), screen.actions());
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
