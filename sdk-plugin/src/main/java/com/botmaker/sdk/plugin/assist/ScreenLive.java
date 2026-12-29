// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * read_map's {@code live} view of one screen (2026-12-01, spec {@code 2026-11-30-screen-model-design.md}): which of
 * its marks and pictured inputs the game shows now, and what each readout reads, by the map's own finders as a run
 * uses them. Never the UI tree. A typed or secret value is never read: a text field is only looked for.
 */
public final class ScreenLive {

    private static final String NOT_FOUND = "not found";

    private ScreenLive() {}

    /** The live lines for {@code constant} on the game's frame now; one line saying why when there is none. */
    public static List<String> of(AgentContext context, ScreenGraph graph, String constant) {
        Optional<BufferedImage> frame = Frames.look(context);
        if (frame.isEmpty()) return List.of("live: " + Frames.noScreen());
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) return List.of("live: no capture to look through.");
        MapScreen screen = graph.screens().get(constant);
        ToolReach finder = reach.get();
        // A shaped readout says its rows, as which_screen does (2026-12-01).
        return lines(screen, frame.get(), finder::find,
                (picture, shot) -> finder.mayShowEach(List.of(picture), shot).getFirst(), readout -> readout.isShaped()
                        ? Optional.of(MapTools.rowsSaid(finder.rows(readout, frame.get())))
                        : finder.readout(readout, frame.get()),
                area -> MapTools.whyNothing(area, frame.get(), finder::find));
    }

    /** {@link #of} with the finders handed in, so a test needs no game. */
    static List<String> lines(MapScreen screen, BufferedImage frame,
                              BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find,
                              BiPredicate<ImageTemplate, BufferedImage> mayShow,
                              Function<Readout, Optional<String>> read,
                              Function<Area, String> whyNothing) {
        List<String> lines = new ArrayList<>();
        lines.add("live, on a " + frame.getWidth() + "×" + frame.getHeight() + " frame:");
        screen.marks().forEach((field, mark) -> lines.add("  mark " + field + ": "
                + (mark.isAbsent()
                ? away(mark.picture(), frame, find, mayShow) : shown(mark.picture(), frame, find))));
        screen.inputs().forEach((field, input) -> {
            ImageTemplate picture = pictureOf(input);
            if (picture != null) lines.add("  input " + field + ": " + shown(picture, frame, find));
        });
        if (!screen.readouts().isEmpty()) {
            String readings = MapTools.readings(graphOf(screen), "", read, whyNothing);
            if (!readings.isEmpty()) lines.add("  " + readings.strip());
        }
        return lines;
    }

    private static ScreenGraph graphOf(MapScreen screen) {
        return ScreenGraph.of(Map.of("", screen));
    }

    private static ImageTemplate pictureOf(Input input) {
        return switch (input) {
            case Button button -> button.picture();
            case TextField typed -> typed.picture();
            default -> null;
        };
    }

    /**
     * What an absent mark's {@code picture} does here, as a run takes it: away only when it scores well under the
     * confidence ({@link Reach#ABSENT_SLACK}). Space Clicker's Elements title scored 0.72 on Talents, which no run
     * could then tell, while this said "not found, as it should be" (2026-12-29).
     */
    private static String away(ImageTemplate picture, BufferedImage frame,
                               BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find,
                               BiPredicate<ImageTemplate, BufferedImage> mayShow) {
        String said = shown(picture, frame, find);
        if (said.startsWith("found")) return said + ", though it should be absent";
        if (!said.equals(NOT_FOUND)) return said;
        return mayShow.test(picture, frame) ? NOT_FOUND + ", but too like something here for a run to call it absent: "
                + "the screen is not told while it is a mark" : NOT_FOUND + ", as it should be";
    }

    /** {@code found at x,y wxh}, or {@link #NOT_FOUND}. */
    private static String shown(ImageTemplate picture, BufferedImage frame,
                                BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find) {
        if (picture == null) return "told by words or an element, not looked for here";
        Optional<Rect> found;
        try {
            found = find.apply(picture, frame);
        } catch (RuntimeException unlooked) {
            return "could not be looked for (" + unlooked.getMessage() + ")";
        }
        return found.map(rect -> "found at " + Frames.box(rect)).orElse(NOT_FOUND);
    }
}
