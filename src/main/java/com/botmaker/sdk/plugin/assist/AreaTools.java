// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Stitch;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Surveys a screen's scrolling area (2026-11-28): the box found by what moved over one scroll and what stayed, the
 * area scrolled to its end and back ({@link AreaSurvey}), its whole content saved beside the screen's shot, and the
 * {@code Scrolling} field written, one step of Studio's history, with what the content holds.
 */
final class AreaTools {

    /** The scrolls a survey makes at most each way, unless the area's own scroll allows more. */
    static final int MOST = 30;
    /** The lines of text the reply lists at most. */
    private static final int MOST_LINES = 40;
    /** The field an area is written to when the call names none. */
    static final String FIELD = "list";

    record Survey(@Describe("the screen the game is on, at the area's start") String screen,
                  @Describe(value = "the area's field; list by default", optional = true) String field,
                  @Describe(value = "VERTICAL by default, or the area's own", optional = true) Axes axes,
                  @Describe(value = "wheel notches down, -3 by default", optional = true) Integer notches,
                  @Describe(value = "true to act on the user's own desktop", optional = true) Boolean desktop) {
    }

    static final List<AssistantTool<?>> TOOLS = List.of(
            AssistantTool.named("survey_area")
                    .describedAs("Scrolls a screen's area to its end and back, stitches its content, writes the "
                            + "area's field, and lists its text with places in boxes")
                    .takes(Survey.class).handledBy(AreaTools::survey));

    private AreaTools() {}

    static AgentReply survey(Survey call, AgentContext context) {
        StudioServices services = context.services();
        if (services == null || services.projectDir() == null) return AgentReply.refused(Frames.noProject());
        if (call.notches() != null && (call.axes() != null && call.axes() != Axes.VERTICAL || call.notches() >= 0)) {
            return AgentReply.refused("notches turn the wheel down a vertical area, so they are below 0; an area "
                    + "across is dragged.");
        }
        String field = call.field() == null || call.field().isBlank() ? FIELD : call.field().strip();
        try {
            ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
            Optional<String> found = ScreenBook.find(graph, call.screen());
            if (found.isEmpty()) return AgentReply.refused("No screen " + call.screen() + " in the bot's Screens.");
            String constant = found.get();
            MapScreen screen = graph.screens().get(constant);
            Optional<Input> had = screen.input(field);
            if (had.isPresent() && !(had.get() instanceof Scrolling)) {
                return AgentReply.refused(field + " of " + graph.shown(constant) + " is no area: give another field.");
            }
            Scrolling before = had.map(Scrolling.class::cast).orElse(null);
            Optional<ToolReach> reach = ToolReach.of(context);
            if (reach.isEmpty()) return AgentReply.refused(Frames.noProject());
            Optional<AgentReply> refusal = ActTools.desktopRefusal(context, reach.get().hands(), call.desktop());
            if (refusal.isPresent()) return refusal.get();
            Optional<BufferedImage> now = reach.get().look();
            if (now.isEmpty()) return AgentReply.refused(Frames.noScreen());
            ImageTemplate marker = screen.firstMarker();
            Optional<Rect> marked = marker == null ? Optional.empty() : reach.get().find(marker, now.get());
            if (marker != null && marked.isEmpty()) {
                return AgentReply.refused("The game is not on " + graph.shown(constant) + " (its marker " + marker.id()
                        + " does not show): go_to_screen first. Nothing was scrolled.");
            }
            // An area surveyed again keeps its way and its scroll unless the call names others.
            Axes axes = call.axes() != null ? call.axes() : before != null ? before.axes() : Axes.VERTICAL;
            if (call.notches() != null && axes != Axes.VERTICAL) {
                return AgentReply.refused(field + " is a " + axes.name().toLowerCase(Locale.ROOT) + " area, dragged: "
                        + "notches turn the wheel down a vertical one.");
            }
            boolean kept = before != null && call.notches() == null && before.axes() == axes;
            int most = Math.max(MOST, kept ? before.scroll().most() : 0);
            // The scroll written can go as far as the survey went, so a walk reaches every part of the content.
            Scroll scroll = (kept ? before.scroll() : scrollFor(axes, call.notches(), now.get())).most(most);
            Point at = before == null ? null
                    : reach.get().onFrame(before.box(), now.get()).map(Rect::center).orElse(null);
            AreaSurvey.Surveyed surveyed = AreaSurvey.of(reach.get(), scroll, axes, most, at);
            if (!surveyed.found()) return AgentReply.refused(surveyed.why() + " Nothing was written.");
            Stitch.Stitched stitched = surveyed.stitched();
            Area box = boxOf(stitched.box(), marker, marked.orElse(null), surveyed.first());
            String path = before != null && before.content() != null ? before.content()
                    : ScreenShots.content(graph, constant, field);
            if (!ScreenShots.write(services.resourcesDir().resolve(path), stitched.content())) {
                return AgentReply.refused("The content picture " + path + " could not be written. Nothing was written.");
            }
            double wide = boxes(stitched.content().getWidth(), stitched.box().width());
            double tall = boxes(stitched.content().getHeight(), stitched.box().height());
            Scrolling area = before == null ? Scrolling.of(box, scroll) : before;
            Scrolling surveyedArea = new Scrolling(box, scroll, axes, path, wide, tall, !stitched.ended(),
                    area.element(), true, area.isLeaving(), area.isInfo(), area.verdict(), area.isOccasional(),
                    area.locked(), area.when(), null, area.members());
            // Each member the area held is placed where its picture shows on the content, and let go.
            Map<String, Rect> shown = new LinkedHashMap<>();
            for (ImageTemplate member : surveyedArea.members()) {
                reach.get().find(member, stitched.content()).ifPresent(spot -> shown.put(member.id(), spot));
            }
            Optional<String> failed = FxCall.call(() -> ScreenBook.update(services, constant,
                    s -> placeHeld(s.withInput(field, surveyedArea), constant, field, shown, stitched.box())));
            if (failed.isPresent()) {
                return AgentReply.refused("The area was surveyed, but the bot's Screens could not be written: "
                        + failed.get());
            }
            return AgentReply.text(said(graph.shown(constant), field, surveyedArea, stitched, surveyed.back())
                    + held(screen, surveyedArea, shown));
        } catch (IllegalStateException busy) {
            return AgentReply.refused("Studio did not answer while reading or writing the bot's Screens: "
                    + busy.getMessage());
        }
    }

    /**
     * How an area not mapped yet is scrolled: the wheel down a list, else a drag of a third of the frame, left across
     * one, up for a two-way one (the survey turns it across).
     */
    static Scroll scrollFor(Axes axes, Integer notches, BufferedImage frame) {
        return switch (axes) {
            case VERTICAL -> Scroll.wheel(notches == null ? -3 : notches);
            case HORIZONTAL -> Scroll.drag(Order.WEST, frame.getWidth() / 3, Duration.ofMillis(400));
            case BOTH -> Scroll.drag(Order.NORTH, Math.min(frame.getWidth(), frame.getHeight()) / 3,
                    Duration.ofMillis(400));
        };
    }

    /**
     * The area's box: measured from the screen's marker when it shows outside the box, so the box follows it at any
     * size; else in fractions of the frame.
     */
    static Area boxOf(Rect box, ImageTemplate marker, Rect marked, BufferedImage frame) {
        if (marker != null && marked != null && !marked.overlaps(box)) return Area.between(marker, marked, box);
        double w = frame.getWidth();
        double h = frame.getHeight();
        return Area.ofFrame(round(box.x() / w), round(box.y() / h), round(box.width() / w), round(box.height() / h));
    }

    /** How many boxes {@code content} px is, to a hundredth, never under one. */
    static double boxes(int content, int box) {
        return Math.max(1, Math.round(content * 100.0 / box) / 100.0);
    }

    private static double round(double fraction) {
        return Math.round(fraction * 1000) / 1000.0;
    }

    /** The reply: what was written, and each line of text on the content at its place, across and down in boxes. */
    private static String said(String shown, String field, Scrolling area, Stitch.Stitched stitched, boolean back) {
        List<String> said = new ArrayList<>();
        said.add("Surveyed " + field + " of " + shown + ": box " + area.box().said() + ", content " + area.wide()
                + " x " + area.tall() + " boxes from " + stitched.places().size() + " frames"
                + (area.isEndless() ? "; no end within " + area.scroll().most()
                + " scrolls, so it is written endless" : "") + ". Saved " + area.content() + "."
                + (back ? "" : " It may not be back at its start: look before the next input."));
        Rect whole = new Rect(0, 0, stitched.content().getWidth(), stitched.content().getHeight());
        List<ActTools.Line> lines = ActTools.lines(stitched.content(), whole);
        if (lines.isEmpty()) said.add("No text could be read on its content.");
        else said.add("Its content holds (across, down, in boxes):");
        int bw = stitched.box().width();
        int bh = stitched.box().height();
        for (int i = 0; i < Math.min(lines.size(), MOST_LINES); i++) {
            ActTools.Line line = lines.get(i);
            said.add("\"" + line.text() + "\" at " + place(line.bounds().center().x(), bw) + ", "
                    + place(line.bounds().center().y(), bh));
        }
        if (lines.size() > MOST_LINES) said.add("… " + (lines.size() - MOST_LINES) + " more lines.");
        return String.join("\n", said);
    }

    /**
     * {@code screen} with each member its area {@code field} held whose picture {@code shown} has on the content (by
     * id, in content pixels) placed there, in boxes of {@code box}: its button field {@code .in} the area and written
     * below it, the member let go. A member with no button field, or not shown, stays held.
     */
    static MapScreen placeHeld(MapScreen screen, String constant, String field, Map<String, Rect> shown, Rect box) {
        if (!(screen.input(field).orElse(null) instanceof Scrolling area) || shown.isEmpty()) return screen;
        MapScreen now = screen;
        List<ImageTemplate> kept = new ArrayList<>();
        for (ImageTemplate member : area.members()) {
            Rect at = shown.get(member.id());
            Optional<String> button = at == null ? Optional.empty() : MapTools.buttonOf(now, member);
            if (button.isEmpty()) {
                kept.add(member);
                continue;
            }
            Inside in = Inside.of(BotConstants.input(constant, field), AreaPlaces.boxes(at.center().x(), box.width()),
                    AreaPlaces.boxes(at.center().y(), box.height()));
            now = AreaPlaces.below(now.withInput(button.get(), ((Button) now.inputs().get(button.get())).in(in)),
                    button.get(), field);
        }
        return now.withInput(field, area.holding(kept));
    }

    /**
     * What the survey did with the members the area held, as {@link #placeHeld} places them on {@code screen}: blank
     * when it held none.
     */
    private static String held(MapScreen screen, Scrolling area, Map<String, Rect> shown) {
        if (area.members().isEmpty()) return "";
        List<String> placed = new ArrayList<>();
        List<String> not = new ArrayList<>();
        for (ImageTemplate member : area.members()) {
            boolean is = shown.containsKey(member.id()) && MapTools.buttonOf(screen, member).isPresent();
            (is ? placed : not).add(member.id());
        }
        return "\nIt held " + area.members().size() + " members: " + (placed.isEmpty() ? "none" : placed.size()
                + " placed in its content (" + String.join(", ", placed) + ")") + (not.isEmpty() ? ""
                : "; still held and looked for by scrolling, not found on it or no button of the screen: "
                + String.join(", ", not)) + ".";
    }

    private static String place(int px, int box) {
        return String.valueOf(Math.round(px * 100.0 / box) / 100.0);
    }
}
