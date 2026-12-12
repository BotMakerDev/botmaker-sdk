// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.bot.chains.Chains;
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
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.LinkEdits;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Surveys a screen's scrolling area (2026-11-28): the box found by what moved over one scroll and what stayed, the
 * area taken as views to its end and back ({@link AreaSurvey}), each view saved in a folder beside the screen's shot
 * (2026-12-08), and the {@code Scrolling} field written, one step of Studio's history, with what each view holds.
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
                    .describedAs("Scrolls a screen's area to its end and back as still views one jump apart, saves "
                            + "each view, writes the area's field, and lists each view's text with places in its box")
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
            // An area surveyed again keeps its box: measured anew from what moved, it took what the game's lights moved.
            Rect known = before == null ? null : reach.get().onFrame(before.box(), now.get()).orElse(null);
            Point at = known == null ? null : known.center();
            AreaSurvey.Surveyed surveyed = AreaSurvey.of(reach.get(), scroll, axes, most, at, known);
            if (!surveyed.found()) return AgentReply.refused(surveyed.why() + " Nothing was written.");
            Rect frameBox = surveyed.box();
            Area box = boxOf(frameBox, marker, marked.orElse(null), surveyed.first());
            String folder = before != null && before.isViewed() ? before.views()
                    : ScreenShots.views(graph, constant, field);
            Scrolling area = before == null ? Scrolling.of(box, scroll) : before;
            // Each member the area held, and each button of the screen its shot does not show (cut on a view before the
            // area was surveyed, or placed by an earlier survey), is placed in the view where its picture shows nearest
            // the middle; a member is let go.
            Optional<BufferedImage> shot = MapAudit.shot(services.resourcesDir(), screen);
            List<ImageTemplate> strays = shot.isEmpty() ? List.of()
                    : strays(screen, field, p -> reach.get().find(p, shot.get()).isPresent());
            // Views are never stitched (2026-12-08): the area holds its views' folder, and no content. A place in a
            // view this survey did not take goes: its part is placed again when it is next cut or held. A part looked
            // for again keeps its place until a view shows it (placing replaces it then).
            List<Inside> places = area.places().stream().filter(p -> !p.inView()
                            || surveyed.views().containsKey(new AreaSurvey.View(p.column(), p.row()))).toList();
            Scrolling surveyedArea = Chains.of(area).isEmpty()
                    ? new Scrolling(box, scroll, axes, null, 1, 1, !surveyed.ended(), area.element(),
                            area.traits().tried(), area.members(), places, folder, surveyed.columns(), surveyed.rows())
                    : surveyed(area, box, scroll, axes, surveyed, places, folder);
            if (!ScreenShots.writeViews(services.resourcesDir(), surveyedArea, surveyed.views())) {
                return AgentReply.refused("The views under " + folder + " could not be written. Nothing was written.");
            }
            List<ImageTemplate> looked = new ArrayList<>(surveyedArea.members());
            looked.addAll(strays);
            Map<String, Map<AreaSurvey.View, Rect>> on = new LinkedHashMap<>();
            looked.forEach(member -> on.put(member.id(), new LinkedHashMap<>()));
            // A view at its place on a frame of the shot's size: a picture is sized by the frame it is looked for on,
            // by colour as by the model. One look a view for every picture (the model runs once on each).
            if (!looked.isEmpty()) surveyed.views().forEach((view, picture) -> {
                List<Optional<Rect>> spots = reach.get().findEach(looked, onFrame(picture, frameBox, surveyed.first()));
                for (int i = 0; i < looked.size(); i++) {
                    Map<AreaSurvey.View, Rect> views = on.get(looked.get(i).id());
                    inView(spots.get(i), frameBox).ifPresent(spot -> views.put(view, spot));
                }
            });
            Map<String, Seen> shown = new LinkedHashMap<>();
            on.forEach((id, views) -> central(views, frameBox).ifPresent(seen -> shown.put(id, seen)));
            Optional<String> failed = FxCall.call(() -> ScreenBook.update(services, constant,
                    s -> placeHeld(s.withInput(field, surveyedArea), field, looked, shown, frameBox)));
            if (failed.isPresent()) {
                return AgentReply.refused("The area was surveyed, but the bot's Screens could not be written: "
                        + failed.get());
            }
            return AgentReply.text(said(graph.shown(constant), field, surveyedArea, surveyed, shown)
                    + held(screen, surveyedArea, shown) + placedStrays(strays, shown));
        } catch (IllegalStateException busy) {
            return AgentReply.refused("Studio did not answer while reading or writing the bot's Screens: "
                    + busy.getMessage());
        }
    }

    /**
     * {@code area} as {@code surveyed} measured it, built as the bot writes one: its box, scroll and way of moving the
     * survey's, its views and their grid, ended or not, its places those given; its element, members and what it says of
     * itself kept, and tried.
     */
    private static Scrolling surveyed(Scrolling area, Area box, Scroll scroll, Axes axes, AreaSurvey.Surveyed surveyed,
                                      List<Inside> places, String folder) {
        Scrolling now = LinkEdits.onto(Scrolling.of(box, scroll).axes(axes), area,
                LinkEdits.named("element", "members", "holding").or(LinkEdits.traits()));
        if (!surveyed.ended()) now = now.endless();
        if (!places.isEmpty()) now = now.places(places);
        now = now.views(folder);
        if (surveyed.columns() != 1) now = now.columns(surveyed.columns());
        if (surveyed.rows() != 1) now = now.rows(surveyed.rows());
        return area.isTried() ? now : now.tried();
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

    private static double round(double fraction) {
        return Math.round(fraction * 1000) / 1000.0;
    }

    /** {@code view}, the crop of {@code box}, put back at its place on a black frame of {@code shot}'s size. */
    static BufferedImage onFrame(BufferedImage view, Rect box, BufferedImage shot) {
        BufferedImage frame = new BufferedImage(shot.getWidth(), shot.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = frame.createGraphics();
        try {
            pen.drawImage(view, box.x(), box.y(), null);
        } finally {
            pen.dispose();
        }
        return frame;
    }

    /** {@code found} on a view put back by {@link #onFrame}, in the view's own pixels; empty when its middle is outside. */
    static Optional<Rect> inView(Optional<Rect> found, Rect box) {
        return found.filter(at -> box.contains(at.center()))
                .map(at -> new Rect(at.x() - box.x(), at.y() - box.y(), at.width(), at.height()));
    }

    /** A part's spot on one of an area's views: the view, and the part's box on it in the view's pixels. */
    record Seen(AreaSurvey.View view, Rect at) {}

    /**
     * Of the views a part was found on ({@code on}, its box on each), the one where it sits nearest the middle of
     * {@code box}'s size: a part in the overlap of two views is placed once, where the walk shows it whole.
     */
    static Optional<Seen> central(Map<AreaSurvey.View, Rect> on, Rect box) {
        Seen best = null;
        double least = Double.MAX_VALUE;
        for (Map.Entry<AreaSurvey.View, Rect> spot : on.entrySet()) {
            double dx = spot.getValue().center().x() - box.width() / 2.0;
            double dy = spot.getValue().center().y() - box.height() / 2.0;
            double off = dx * dx + dy * dy;
            if (off < least) {
                least = off;
                best = new Seen(spot.getKey(), spot.getValue());
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * The reply: what was written, then each view by its column and row, with the lines of text on it at their
     * places across and down its box, and the parts placed in it.
     */
    private static String said(String screen, String field, Scrolling area, AreaSurvey.Surveyed surveyed,
                               Map<String, Seen> shown) {
        List<String> said = new ArrayList<>();
        said.add("Surveyed " + field + " of " + screen + ": box " + area.box().said() + ", " + surveyed.views().size()
                + " views in " + area.columns() + " columns x " + area.rows() + " rows"
                + (area.isEndless() ? "; no end within " + area.scroll().most()
                + " jumps, so it is written endless" : "") + ". Saved under " + area.views() + "/."
                + (surveyed.back() ? "" : " It may not be back at its start: look before the next input."));
        said.add("Each view's text and parts (across, down, in its box):");
        int bw = surveyed.box().width();
        int bh = surveyed.box().height();
        int left = MOST_LINES;
        List<AreaSurvey.View> order = surveyed.views().keySet().stream()
                .sorted(Comparator.comparingInt(AreaSurvey.View::row).thenComparingInt(AreaSurvey.View::column))
                .toList();
        for (AreaSurvey.View view : order) {
            BufferedImage picture = surveyed.views().get(view);
            List<String> parts = shown.entrySet().stream().filter(e -> e.getValue().view().equals(view))
                    .map(Map.Entry::getKey).toList();
            said.add("view " + view.column() + "," + view.row() + ":"
                    + (parts.isEmpty() ? "" : " holds " + String.join(", ", parts)));
            List<ActTools.Line> lines = left <= 0 ? List.of()
                    : ActTools.lines(picture, new Rect(0, 0, picture.getWidth(), picture.getHeight()));
            for (ActTools.Line line : lines.subList(0, Math.min(lines.size(), Math.max(0, left)))) {
                said.add("  \"" + line.text() + "\" at " + place(line.bounds().center().x(), bw) + ", "
                        + place(line.bounds().center().y(), bh));
            }
            left -= lines.size();
        }
        if (left < 0) said.add("… more lines not listed: " + MOST_LINES + " at most.");
        return String.join("\n", said);
    }

    /**
     * {@code screen} with each picture {@code looked} for (its area {@code field}'s members and the screen's {@link
     * #strays}) whose picture {@code shown} has on a view (by id, in the view's pixels) placed there, in boxes of {@code
     * box}: the area holds its place in that view, by its picture, and lets a member go. One with no button field, or not
     * shown, stays as it was.
     */
    static MapScreen placeHeld(MapScreen screen, String field, List<ImageTemplate> looked, Map<String, Seen> shown,
                               Rect box) {
        if (!(screen.input(field).orElse(null) instanceof Scrolling) || shown.isEmpty()) return screen;
        MapScreen now = screen;
        for (ImageTemplate member : looked) {
            Seen seen = shown.get(member.id());
            if (seen == null || MapTools.buttonOf(screen, member).isEmpty()) continue;
            Rect at = seen.at();
            now = now.placing(field, Inside.of(member, AreaPlaces.boxes(at.center().x(), box.width()),
                    AreaPlaces.boxes(at.center().y(), box.height()), AreaPlaces.boxes(at.width(), box.width()),
                    AreaPlaces.boxes(at.height(), box.height())).column(seen.view().column()).row(seen.view().row()));
        }
        return now;
    }

    /**
     * The pictures of {@code screen}'s buttons that no area holds and no other area than {@code field} places, and that
     * its shot does not show ({@code onShot} false): parts cut on a view of an area before it was surveyed (Home's chest,
     * 2026-12-08), which a survey looks for on its views as for a held member, and parts the area places already, looked
     * for again (2026-12-09: a survey begun mid-island numbered its views otherwise, and its places stuck). A button its
     * shot shows stays on what stays; an occasional or absent one, or a strip's or a tree's member, is none.
     */
    static List<ImageTemplate> strays(MapScreen screen, String field, Predicate<ImageTemplate> onShot) {
        Set<String> held = new HashSet<>();
        screen.areas().values().forEach(area -> area.members().forEach(m -> held.add(m.id())));
        List<ImageTemplate> strays = new ArrayList<>();
        for (Input input : screen.inputs().values()) {
            // An occasional or absent button is missing from the shot for its own reason; a strip's or a tree's member
            // has its group already.
            if (!(input instanceof Button button) || button.picture() == null || button.isOccasional()
                    || button.isAbsent() || screen.stripFieldOf(button).isPresent()
                    || screen.treeOf(button).isPresent()) continue;
            ImageTemplate picture = button.picture();
            if (held.contains(picture.id()) || screen.areaFieldOf(button).filter(f -> !f.equals(field)).isPresent()
                    || onShot.test(picture)) continue;
            if (strays.stream().noneMatch(p -> p.id().equals(picture.id()))) strays.add(picture);
        }
        return strays;
    }

    /**
     * What the survey did with the members the area held, as {@link #placeHeld} places them on {@code screen}: blank
     * when it held none.
     */
    private static String held(MapScreen screen, Scrolling area, Map<String, Seen> shown) {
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

    /** What the survey did with the screen's {@link #strays}: blank when there were none. */
    private static String placedStrays(List<ImageTemplate> strays, Map<String, Seen> shown) {
        if (strays.isEmpty()) return "";
        List<String> placed = strays.stream().map(ImageTemplate::id).filter(shown::containsKey).toList();
        List<String> not = strays.stream().map(ImageTemplate::id).filter(id -> !shown.containsKey(id)).toList();
        return "\nButtons its shot does not show: " + (placed.isEmpty() ? "none found on a view"
                : "placed " + String.join(", ", placed)) + (not.isEmpty() ? "" : "; not found on a view: "
                + String.join(", ", not)) + ".";
    }

    private static String place(int px, int box) {
        return String.valueOf(Math.round(px * 100.0 / box) / 100.0);
    }
}
