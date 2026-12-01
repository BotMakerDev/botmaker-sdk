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
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * read_map's {@code live} view of one screen (2026-12-01, spec {@code 2026-11-30-screen-model-design.md}): which of
 * its marks and pictured inputs the game shows now, and what each readout reads, by the map's own finders as a run
 * uses them. Never the UI tree. A typed or secret value is never read: a text field is only looked for.
 */
public final class ScreenLive {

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
        return lines(screen, frame.get(), finder::find, readout -> readout.isShaped()
                        ? Optional.of(MapTools.rowsSaid(finder.rows(readout, frame.get())))
                        : finder.readout(readout, frame.get()),
                area -> MapTools.whyNothing(area, frame.get(), finder::find));
    }

    /** {@link #of} with the finders handed in, so a test needs no game. */
    static List<String> lines(MapScreen screen, BufferedImage frame,
                              BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find,
                              Function<Readout, Optional<String>> read,
                              Function<Area, String> whyNothing) {
        List<String> lines = new ArrayList<>();
        lines.add("live, on a " + frame.getWidth() + "×" + frame.getHeight() + " frame:");
        screen.marks().forEach((field, mark) -> lines.add("  mark " + field + ": "
                + shown(mark.picture(), mark.isAbsent(), frame, find)));
        screen.inputs().forEach((field, input) -> {
            ImageTemplate picture = pictureOf(input);
            if (picture != null) lines.add("  input " + field + ": " + shown(picture, false, frame, find));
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

    /** {@code found at x,y wxh}, or {@code not found}; an absent mark is said to be as it should. */
    private static String shown(ImageTemplate picture, boolean absent, BufferedImage frame,
                                BiFunction<ImageTemplate, BufferedImage, Optional<Rect>> find) {
        if (picture == null) return "told by words or an element, not looked for here";
        Optional<Rect> found;
        try {
            found = find.apply(picture, frame);
        } catch (RuntimeException unlooked) {
            return "could not be looked for (" + unlooked.getMessage() + ")";
        }
        String where = found.map(rect -> "found at " + Frames.box(rect)).orElse("not found");
        return where + (absent ? (found.isPresent() ? ", though it should be absent" : ", as it should be") : "");
    }
}
