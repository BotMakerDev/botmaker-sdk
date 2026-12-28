// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.plugin.api.overlay.Marks;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.plugin.exprs.ValueExprs;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.api.vision.Vision;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.vision.DigitReader;
import com.botmaker.sdk.internal.vision.Places;
import com.botmaker.sdk.internal.vision.Images;
import com.botmaker.sdk.internal.vision.TemplateNames;
import com.botmaker.sdk.internal.bot.ConstantNames;
import com.botmaker.sdk.plugin.pictures.DigitCuts;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.FrameStrip;
import com.botmaker.sdk.plugin.pictures.FrameWatch;
import com.botmaker.sdk.plugin.pictures.PictureCuts;
import com.botmaker.sdk.plugin.pictures.PictureEdits;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.plugin.pictures.TagCatalog;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.pictures.TemplateManifest;
import com.botmaker.sdk.plugin.pictures.TemplateNaming;
import com.botmaker.sdk.plugin.pictures.TemplateUses;
import com.botmaker.sdk.plugin.assist.MapTools.Mark;
import com.botmaker.sdk.plugin.assist.BoardCuts.Watch;
import com.botmaker.sdk.plugin.screen.CutShape;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The assistant's pictures: each picture a {@code Pictures} constant and each game font's digits a {@code Digits}
 * constant, written through the host as the
 * SDK's own windows write them. A box is in the pixels of the last screenshot, as {@code crop_pictures}' is; a
 * place is written in the bot's pixels, which the screenshot's are once the game shows the bot's screen size.
 */
final class PictureTools {
    private static final ManagedSet<DigitSet> DIGITS = ManagedSet.of(SdkValues.DIGITS);
    /** A method reference, {@code Firestone::eventOn}: the only way a condition is written. */
    private static final Pattern METHOD_REFERENCE =
            Pattern.compile("\\p{javaJavaIdentifierStart}[\\p{javaJavaIdentifierPart}.]*::\\p{javaJavaIdentifierStart}"
                    + "\\p{javaJavaIdentifierPart}*");

    /** What a look of an input is refused without. */
    private static final String SAY_STATE = "say what the look means, state: selected, disabled, or the bot's own as "
            + "Blocks.MAXED (never pressed) or Presses.BADGE (pressed).";

    /** One picture cut: a box of crop_pictures with the call's tags and screen. */
    private record Crop(String name, Integer x, Integer y, Integer width, Integer height, List<String> tags, Skip ignore,
                        CutShape shape, List<Point> points, String screen, Mark marker, Boolean back, Boolean sometimes,
                        Boolean overlay, String variantOf, String state, String when, String screenLook,
                        Boolean moving) {

        /** {@code box} with the call's tags and screen; a polygon's box is the one around its points. */
        static Crop of(Box box, List<String> tags, String screen) {
            List<Point> points = Corner.points(box.points());
            Optional<Rect> around = PictureCuts.bounds(points);
            return new Crop(box.name(), around.map(Rect::x).orElse(box.x()), around.map(Rect::y).orElse(box.y()),
                    around.map(Rect::width).orElse(box.width()), around.map(Rect::height).orElse(box.height()), tags,
                    box.ignore(), shapeOf(box.shape(), points), points, screen, box.marker(), box.back(),
                    box.sometimes(), box.overlay(), box.variantOf(), box.state(), box.when(), box.screenLook(),
                    box.moving());
        }

        /** Whether it is watched for its frames rather than checked still. */
        boolean watched() {
            return Boolean.TRUE.equals(moving);
        }

        /** The box it cuts, in the screenshot's pixels. */
        Rect box() {
            return new Rect(x, y, width, height);
        }

        /**
         * Whether it is noted on its screen by itself, as its own call would: a marker, an overlay, a look or a when.
         */
        boolean alone() {
            return marker != null || Boolean.TRUE.equals(overlay) || variantOf != null || when != null
                    || screenLook != null;
        }

        /** Whether it is one of the screen's own markers (not a look's): its shot and the check wait for it. */
        boolean screenMarker() {
            return marker != null && screenLook == null;
        }

        /** This cut as {@code mark} says instead. */
        Crop marked(Mark mark) {
            return new Crop(name, x, y, width, height, tags, ignore, shape, points, screen, mark, back, sometimes,
                    overlay, variantOf, state, when, screenLook, moving);
        }

        /** Whether it names a picture the bot has, to note as it is: no part of a box given. */
        boolean kept() {
            return x == null && y == null && width == null && height == null;
        }

        /** Whether only some of the box is given. */
        boolean partial() {
            return !kept() && (x == null || y == null || width == null || height == null);
        }

        /** This cut under another name: a picture the bot has, put on the screen as its copy for that screen. */
        Crop named(String other) {
            return new Crop(other, x, y, width, height, tags, ignore, shape, points, screen, marker, back, sometimes,
                    overlay, variantOf, state, when, screenLook, moving);
        }

        /** This cut, noted on no screen: crop_pictures notes such boxes together. */
        Crop unplaced() {
            return new Crop(name, x, y, width, height, tags, ignore, shape, points, null, null, null, null, null, null,
                    null, null, null, moving);
        }
    }

    /** The shape a cut takes: the one asked, else a polygon when points are given, else the box. */
    private static CutShape shapeOf(CutShape asked, List<Point> points) {
        if (asked != null) return asked;
        return points.isEmpty() ? CutShape.RECT : CutShape.POLYGON;
    }

    /**
     * Why {@code name}'s shape and points do not make a cut with a box given or not, or empty when they do: a polygon
     * has three points or more and no box, and only a polygon has points.
     */
    private static Optional<String> shapeProblem(String name, CutShape shape, List<Corner> points, boolean boxed) {
        int corners = points == null ? 0 : points.size();
        if (corners > 0 && shape != null && shape != CutShape.POLYGON) {
            return Optional.of(name + ": points are a polygon's; a rect or an ellipse takes x, y, width and height.");
        }
        if ((shape == CutShape.POLYGON || corners > 0) && (corners < 3 || boxed)) {
            return Optional.of(name + ": a polygon is three points or more, and no x, y, width or height: its box is "
                    + "the one around them.");
        }
        return Optional.empty();
    }

    /** A corner of a polygon cut. */
    record Corner(@Describe("across, in the screenshot's pixels") int x,
                  @Describe("down, in the screenshot's pixels") int y) {

        static List<Point> points(List<Corner> corners) {
            return corners == null ? List.of() : corners.stream().map(c -> new Point(c.x(), c.y())).toList();
        }
    }

    private static final String SHAPE = "rect (the default), ellipse (the oval inside the box) or polygon (through "
            + "points); outside the shape is skipped, so a round icon matches over any background";

    private static final String POINTS = "a polygon's corners in order, three or more, in place of x, y, width and "
            + "height";

    /** A part of a box that matching skips. */
    record Skip(@Describe("left edge, in the screenshot's pixels") int x,
                @Describe("top edge, in the screenshot's pixels") int y,
                @Describe("width in pixels") int width,
                @Describe("height in pixels") int height) {

        Rect rect() {
            return new Rect(x, y, width, height);
        }
    }

    record Box(@Describe("the picture's name, lowercase with underscores: collect_button; with no box, a picture the "
                       + "bot has, noted on the screen as it is") String name,
               @Describe(value = "left edge, in the screenshot's pixels", optional = true) Integer x,
               @Describe(value = "top edge, in the screenshot's pixels", optional = true) Integer y,
               @Describe(value = "width in pixels", optional = true) Integer width,
               @Describe(value = "height in pixels", optional = true) Integer height,
               @Describe(value = SHAPE, optional = true) CutShape shape,
               @Describe(value = POINTS, optional = true) List<Corner> points,
               @Describe(value = IGNORE, optional = true) Skip ignore,
               @Describe(value = "what tells the screen. set: its marker (several boxes when it shares a title with a "
                       + "tab), replacing its markers; pays a marker owed or starts the first screen. add: one more. "
                       + "absent: a picture it never shows where a screen like it does", optional = true)
               Mark marker,
               @Describe(value = "true for the screen's close button, its way back", optional = true)
               Boolean back,
               @Describe(value = "true when the input shows only at times (a Claim when loot is ready)",
                       optional = true) Boolean sometimes,
               @Describe(value = "true, with marker, for a window over a screen (a reward, a dialog)",
                       optional = true)
               Boolean overlay,
               @Describe(value = "the input this is another look of (badged, greyed, picked), by its picture; with "
                       + "state", optional = true)
               String variantOf,
               @Describe(value = "with variantOf, what the look means: selected, disabled, or the bot's own as "
                       + "Blocks.MAXED (never pressed) or Presses.BADGE, added when new", optional = true)
               String state,
               @Describe(value = "a method reference saying when an input is there (Firestone::eventOn); with "
                       + "screenLook and marker, when that look shows", optional = true)
               String when,
               @Describe(value = "the screen's look this belongs to (Halloween): the same screen dressed otherwise. "
                       + "With marker, what tells that look; else an input only it has", optional = true)
               String screenLook,
               @Describe(value = "true when it moves (an idle monster): watched until its loop repeats, its frames "
                       + "kept", optional = true)
               Boolean moving,
               @Describe(value = "the input's verdict, whether a run exploring alone presses it: " + Verdicts.SAY,
                       optional = true)
               String verdict) {
    }

    record Crops(@Describe("the boxes to cut, in the last screenshot's pixels; one picture: a list of one")
                 List<Box> boxes,
                 @Describe(value = "the screen they are on, as Screens names it: each noted there as an input, "
                         + "untried until try_input tries it", optional = true)
                 String screen,
                 @Describe(value = "tags to file every one under, each declared (list_tags)", optional = true)
                 List<String> tags) {
    }

    record PictureName(@Describe("a picture's name, as list_pictures gives it") String picture) {
    }

    /** One edit of the bot's pictures, as 🖼 Manage Pictures makes it. */
    sealed interface Edit {
    }

    @Describe("rename a picture's file, its constant and every use of it together")
    record Rename(@Describe("the picture's name, as list_pictures gives it") String picture,
                  @Describe("its new name, lowercase with underscores") String to) implements Edit {
    }

    @Describe("delete pictures and their constants. One only the bot's Screens use leaves them with it (unless a way "
            + "into a screen needs it); one still in use is kept, with where, unless pointUsesAt")
    record Delete(List<String> pictures,
                  @Describe(value = "another picture their uses, the map's too, look for instead", optional = true)
                  String pointUsesAt) implements Edit {
    }

    @Describe("recut a picture from the last screenshot, keeping its name and uses")
    record Replace(String picture,
                   @Describe(value = "left edge, in the last screenshot's pixels", optional = true)
                   Integer x,
                   @Describe(value = "top edge", optional = true) Integer y,
                   @Describe(value = "width in pixels", optional = true) Integer width,
                   @Describe(value = "height in pixels", optional = true) Integer height,
                   @Describe(value = SHAPE, optional = true) CutShape shape,
                   @Describe(value = POINTS, optional = true) List<Corner> points,
                   @Describe(value = IGNORE, optional = true) Skip ignore) implements Edit {
    }

    @Describe("add a pose a moving picture missed, cut at its size from the last screenshot")
    record AddFrame(String picture,
                    @Describe("left edge, in the screenshot's pixels") int x,
                    @Describe("top edge") int y) implements Edit {
    }

    @Describe("add a declared tag to pictures, keeping the tags they have")
    record Tag(@Describe("a declared tag, as list_tags names it") String tag,
               @Describe("the pictures' names") List<String> pictures) implements Edit {
    }

    @Describe("take a tag off pictures; the tag stays declared")
    record Untag(String tag, List<String> pictures) implements Edit {
    }

    @Describe("give one picture exactly these tags, replacing the ones it has")
    record SetTags(String picture,
                   @Describe("every tag it should carry, each declared; empty leaves it untagged") List<String> tags)
            implements Edit {
    }

    private static final String IGNORE = "a part of the box a run skips (a timer's digits, a count)";

    record NamedDigits(@Describe("the digit set's name, lowercase with underscores: gold") String name,
                       @Describe("left edge of a box around one number the game shows, in the screenshot's pixels")
                       int x,
                       @Describe("top edge") int y,
                       @Describe("width in pixels") int width,
                       @Describe("height in pixels") int height,
                       @Describe("the number exactly as the game shows it, separators included: 12,500")
                       String shows) {
    }

    static final List<AssistantTool<?>> TOOLS = List.of(
            AssistantTool.named("list_pictures")
                    .describedAs("The pictures the bot can look for, each with the Pictures constant a block uses")
                    .takesNothing().handledBy(PictureTools::listPictures),
            AssistantTool.named("crop_pictures")
                    .describedAs("Cuts boxes of your last screenshot into Pictures constants: a screen's inputs at "
                            + "once, its marker among them; a name with no box notes a picture the bot has")
                    .takes(Crops.class).handledBy(PictureTools::cropPictures),
            AssistantTool.named("show_picture")
                    .describedAs("A picture's image, its size, its constant and how many places use it")
                    .takes(PictureName.class).handledBy(PictureTools::showPicture),
            ToolTiming.actions("edit_pictures", "Renames, deletes, re-cuts or tags the bot's pictures, as 🖼 Manage "
                    + "Pictures does", Edit.class, PictureTools::edit),
            AssistantTool.named("save_digits")
                    .describedAs("Cuts the digits of a number the game shows, in a font OCR misreads, into a Digits "
                            + "constant, for a block to read numbers with Text.readDigits(source, Digits.…). Box one "
                            + "number with a little plain background around it; call again on numbers showing the "
                            + "digits it lacks")
                    .takes(NamedDigits.class).handledBy(PictureTools::saveDigits));

    private PictureTools() {}

    static AgentReply listPictures(AssistantTool.None none, AgentContext context) {
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        List<String> lines = new ArrayList<>();
        TemplateManifest manifest = FxCall.call(() -> TemplateLibrary.manifest(context.services()));
        TagCatalog catalog = FxCall.call(() -> TemplateLibrary.tagCatalog(context.services()));
        for (Path file : TemplateLibrary.list(resources.get())) {
            if (TemplateLibrary.isUnmodifiedDefaultTemplate(file)) continue;
            String name = TemplateLibrary.baseName(file);
            String constant = TemplateNames.constantFor(name);
            List<String> tags = catalog.declaredOnly(manifest.tagsOf(name));
            lines.add(name + (constant == null ? " (no constant: rename it lowercase)" : " → "
                    + TemplateNames.CLASS_NAME + "." + constant) + (tags.isEmpty() ? "" : " [" + String.join(", ", tags)
                    + "]"));
        }
        return AgentReply.text(lines.isEmpty() ? "No pictures yet; crop_pictures makes one." : String.join("\n", lines));
    }

    /**
     * Each box cut, all from the same screenshot. One box is cut as a call of its own; of several, a box crop_pictures
     * refuses is said and the rest are cut, and the plain inputs and the way back are noted on the screen together.
     */
    static AgentReply cropPictures(Crops crops, AgentContext context) {
        // A stop's saved frame is of the past: the live screen may have moved on, so it never says the cut moves.
        Supplier<List<BufferedImage>> live = Frames.showingSaved() ? List::of : liveLooks(context);
        return cropPictures(crops, context, Frames.shown(), live);
    }

    /**
     * As {@link #cropPictures(Crops, AgentContext)}, the boxes in {@code shown}'s pixels and each watched still on
     * {@code live} (no frame: not watched): 🗺's board cuts on a frame it froze, never the assistant's screenshot.
     */
    static AgentReply cropPictures(Crops crops, AgentContext context, Optional<BufferedImage> shown,
                                   Supplier<List<BufferedImage>> live) {
        return cropPictures(crops, context, shown, live, Map.of());
    }

    /**
     * As {@link #cropPictures(Crops, AgentContext, Optional, Supplier)}, a box named in {@code watched} saved with the
     * frames watched for it already (🗺's ◉ Watch, its frames ticked), never watched again.
     */
    static AgentReply cropPictures(Crops crops, AgentContext context, Optional<BufferedImage> shown,
                                   Supplier<List<BufferedImage>> live, Map<String, FrameWatch.Watched> watched) {
        List<Box> boxes = crops.boxes() == null ? List.of() : crops.boxes();
        if (boxes.isEmpty()) return AgentReply.refused("Give the boxes to cut: name, x, y, width and height each.");
        for (Box box : boxes) {
            boolean boxed = box.x() != null || box.y() != null || box.width() != null || box.height() != null;
            Optional<String> shapeless = shapeProblem(box.name(), box.shape(), box.points(), boxed);
            if (shapeless.isPresent()) return AgentReply.refused(shapeless.get() + " Nothing was saved.");
            String unnameable = boxed || box.points() != null
                    ? TemplateNaming.constantProblem(TemplateLibrary.sanitizeName(box.name())) : null;
            if (unnameable != null) return AgentReply.refused(unnameable + " Nothing was saved.");
            if (!boxed && box.points() == null && Boolean.TRUE.equals(box.moving())) {
                return AgentReply.refused(box.name() + ": moving is a new cut's, with its box; edit_pictures' "
                        + "add_frame adds a pose to a picture the bot has. Nothing was saved.");
            }
            if (!boxed && box.points() == null && box.shape() != null) {
                return AgentReply.refused(box.name() + ": a shape is a new cut's, with its box; a picture the bot has "
                        + "keeps its own (edit_pictures' replace cuts it anew). Nothing was saved.");
            }
        }
        String screen = blankless(crops.screen());
        Map<String, Verdicts.Read> verdicts = new LinkedHashMap<>();
        for (Box box : boxes) {
            if (blankless(box.verdict()) == null) continue;
            if (screen == null) {
                return AgentReply.refused(box.name() + ": a verdict is an input's; give the screen it is on. Nothing "
                        + "was saved.");
            }
            Verdicts.Read read = FxCall.call(() -> Verdicts.read(context.services(), box.verdict()));
            if (read.refused() != null) return AgentReply.refused(box.name() + ": " + read.refused() + " Nothing was saved.");
            verdicts.put(TemplateLibrary.sanitizeName(box.name()), read);
        }
        AgentReply cut = cut(crops, context, shown, live, watched, boxes, screen);
        if (!cut.isRefused() && screen != null && shown.isPresent()) {
            // A button cut inside a surveyed scrolling area is placed in its content (2026-11-28).
            Map<String, Rect> inputs = new LinkedHashMap<>();
            for (Box box : boxes) {
                Crop crop = Crop.of(box, crops.tags(), screen);
                if (crop.x() != null && crop.y() != null && crop.width() != null && crop.height() != null
                        && !crop.alone() && !Boolean.TRUE.equals(crop.back())) {
                    inputs.put(TemplateLibrary.sanitizeName(crop.name()), crop.box());
                }
            }
            String placed = AreaPlaces.placeCuts(context, screen, shown.get(), inputs);
            if (!placed.isEmpty()) cut = cut.and(AgentReply.text(placed));
        }
        return cut.isRefused() || verdicts.isEmpty() ? cut : judged(cut, context, screen, verdicts);
    }

    /** {@code cut} with {@code verdicts} given to the inputs it noted on {@code screen}, and what that said. */
    private static AgentReply judged(AgentReply cut, AgentContext context, String screen,
                                     Map<String, Verdicts.Read> verdicts) {
        Optional<String> constant = FxCall.call(() -> ScreenMapRead.written(context.services()).named(screen));
        if (constant.isEmpty()) return cut.and(AgentReply.text("\nNo verdict given: no screen " + screen + "."));
        List<String> missed = new ArrayList<>();
        Optional<String> failed = MapTools.judgeAll(context.services(), constant.get(), verdicts, missed);
        if (failed.isPresent()) return cut.and(AgentReply.text("\nNo verdict given: " + failed.get()));
        return missed.isEmpty() ? cut : cut.and(AgentReply.text("\nNo input " + String.join(", ", missed)
                + " to give a verdict: set_verdict once it is one."));
    }

    private static AgentReply cut(Crops crops, AgentContext context, Optional<BufferedImage> shown,
                                  Supplier<List<BufferedImage>> live, Map<String, FrameWatch.Watched> watched,
                                  List<Box> boxes, String screen) {
        List<Crop> cuts = new ArrayList<>(boxes.stream().map(b -> Crop.of(b, crops.tags(), screen)).toList());
        Optional<String> wrong = cuts.size() == 1 ? Optional.empty() : refusal(cuts, screen);
        if (wrong.isPresent()) return AgentReply.refused(wrong.get() + " Nothing was saved.");
        String fitted = "";
        if (screen != null && context.services() != null && context.services().projectDir() != null) {
            Checked checked = checked(context, screen, cuts, shown);
            if (checked.refusal() != null) return AgentReply.refused(checked.refusal() + " Nothing was saved.");
            fitted = checked.said();
        }
        // What told the screen apart before: a set another screen's shot shows too is put back to it.
        Markers before = screen == null || cuts.stream().noneMatch(Crop::screenMarker)
                || context.services().projectDir() == null ? null
                : MapTools.markers(context.services(), screen).orElse(null);
        if (cuts.size() == 1) {
            AgentReply one = cropPicture(cuts.getFirst(), context, live, shown, given(watched, cuts.getFirst()));
            return said(one.isRefused() || !cuts.getFirst().screenMarker() ? one
                    : said(one, told(context, screen, before, cuts, shown)), fitted);
        }
        // One watch of the screen for every box (live): each box watched alone took a second (2026-10-14).
        // The markers first: one may start the screen the other boxes are noted on. Of several cut with marker set, the
        // first replaces the set and the rest join it; then the ones added, then the absent ones.
        AgentReply all = null;
        Set<String> started = new HashSet<>();
        boolean marked = false;
        List<Crop> marks = cuts.stream().filter(c -> c.marker() != null)
                .sorted(Comparator.comparing(Crop::marker)).toList();
        for (Crop crop : marks) {
            String look = crop.screenLook() == null ? "" : crop.screenLook().strip().toLowerCase(Locale.ROOT);
            boolean first = crop.marker() == Mark.SET && !started.contains(look);
            Crop as = crop.marker() == Mark.SET && !first ? crop.marked(Mark.ADD) : crop;
            // A note declined in words (a look of an input already) is no refusal: the set it was to start is read.
            Markers prior = first && crop.screenMarker() ? MapTools.markers(context.services(), screen).orElse(null)
                    : null;
            AgentReply one = cropPicture(as, context, live, shown, given(watched, crop));
            if (!one.isRefused()) {
                boolean wrote = !first || !crop.screenMarker() || MapTools.markers(context.services(), screen)
                        .filter(now -> prior == null || !now.same(prior)).isPresent();
                if (first && wrote) started.add(look);
                marked |= crop.screenMarker();
            }
            all = joined(all, crop, one);
        }
        if (marked) all = said(all, told(context, screen, before, cuts, shown));
        // The plain inputs and the way back noted on the screen together: a write of it per box was 0.5 s each.
        MapTools.Placing at = null;
        List<String> inputs = new ArrayList<>();
        List<String> sometimes = new ArrayList<>();
        String backCut = null;
        for (Crop crop : cuts) {
            if (crop.alone()) continue;
            if (screen != null && at == null) {
                if (context.services().projectDir() == null) return AgentReply.refused(Frames.noProject());
                try {
                    at = MapTools.placing(context.services(), screen, false, false);
                } catch (IllegalStateException busy) {
                    return or(all, "Studio did not hand over the bot's Screens: " + busy.getMessage());
                }
                if (at.refusal() != null) return or(all, at.refusal());
            }
            AgentReply one = cropPicture(crop.unplaced(), context, live, shown, given(watched, crop));
            if (!one.isRefused() && at != null) {
                String name = TemplateLibrary.sanitizeName(crop.name());
                if (Boolean.TRUE.equals(crop.back())) backCut = name;
                else if (Boolean.TRUE.equals(crop.sometimes())) sometimes.add(name);
                else inputs.add(name);
            }
            all = joined(all, crop, one);
        }
        if (at != null) {
            List<String> noted = new ArrayList<>();
            Optional<String> failed = MapTools.noteAll(context.services(), at, backCut, inputs, sometimes, noted);
            String name = at.name();
            all = all.and(AgentReply.text(failed.map(why -> "\nNot noted in " + name + ": " + why)
                    .orElse(MapTools.noted(name, noted, !inputs.isEmpty() || !sometimes.isEmpty()))));
        }
        // Then another look of an input, or one with a when: what it belongs to is noted by now.
        for (Crop crop : cuts) {
            if (crop.alone() && crop.marker() == null) {
                all = joined(all, crop, cropPicture(crop, context, live, shown, given(watched, crop)));
            }
        }
        return said(all, fitted);
    }

    /** The frames watched for {@code crop} already, or null: it is cut as it says. */
    private static FrameWatch.Watched given(Map<String, FrameWatch.Watched> watched, Crop crop) {
        return crop.name() == null ? null : watched.get(crop.name());
    }

    /**
     * Once {@code screen}'s markers are all written: put back as {@code before} when another screen's shot shows them
     * too, else the frame they were cut from (the live game, for pictures the bot has) is its shot when it shows them.
     * Said as sentences; blank when there is nothing to say. A marker the screen has already, set again by name,
     * retakes its shot from the live game: an overlay that opens by itself is never walked to, so this
     * is how its shot is taken anew.
     */
    private static String told(AgentContext context, String screen, Markers before, List<Crop> cuts,
                               Optional<BufferedImage> shown) {
        // Nothing written (each note declined): the shot stays, unless a marker it has was set again by name.
        if (before != null && MapTools.markers(context.services(), screen).filter(before::same).isPresent()) {
            return cuts.stream().anyMatch(c -> c.screenMarker() && c.marker().shown() && c.kept())
                    ? MapTools.markerShot(context, screen, Frames.look(context).orElse(null)) : "";
        }
        String clash = before == null ? "" : MapTools.unique(context.services(), screen, before);
        if (!clash.isEmpty()) return clash;
        if (cuts.stream().noneMatch(c -> c.screenMarker() && c.marker().shown())) return "";
        Optional<BufferedImage> frame = cuts.stream().allMatch(Crop::kept) ? Frames.look(context) : shown;
        return MapTools.markerShot(context, screen, frame.orElse(null));
    }

    /** What checking a call's boxes against the game found: why it is refused (null: it is not), and what to add. */
    private record Checked(String refusal, String said) {
    }

    /**
     * {@code cuts} checked against the game before any is cut, for the screen {@code screen}. A new box is refused
     * while the screenshot shows another screen of the map (Firestone's chat_map, cut on Map and noted on Home): a
     * marker's box is not, the screen being started or its marker recut. A box naming a picture the bot has is looked
     * for on the game: one sitting away from its place is replaced in {@code cuts} by its copy for that screen
     * ({@link ScreenFit#fit}), one not there refuses the call.
     */
    private static Checked checked(AgentContext context, String screen, List<Crop> cuts,
                                   Optional<BufferedImage> boxed) {
        // A marker may be cut while another screen shows: the screen being started, its markers recut, or a picture
        // only the screen like it shows, cut there as absent.
        boolean recut = cuts.stream().anyMatch(c -> c.marker() != null);
        if (!recut && boxed.isPresent() && cuts.stream().anyMatch(c -> !c.kept())) {
            Optional<String> other = ScreenFit.otherScreen(context, screen, boxed.get());
            if (other.isPresent()) {
                return new Checked("The screenshot shows " + other.get() + ", not " + screen + ": go_to_screen "
                        + screen + " and take a screenshot, or give screen " + other.get() + ".", "");
            }
        }
        List<String> shownAbsent = ScreenFit.shownOn(context, screen, cuts.stream()
                .filter(c -> c.kept() && c.marker() == Mark.ABSENT).map(Crop::name).toList()).stream()
                // One that marks another screen the game shows now is what tells the two apart.
                .filter(p -> ScreenFit.twinShown(context, screen, p).isEmpty()).toList();
        if (!shownAbsent.isEmpty()) {
            return new Checked(String.join(", ", shownAbsent) + (shownAbsent.size() == 1 ? " shows" : " show") + " on "
                    + screen + " now, so it is no picture " + screen + " never shows.", "");
        }
        if (boxed.isPresent() && cuts.stream().anyMatch(c -> !c.kept() && c.marker() == Mark.ABSENT)
                && ScreenFit.showsOn(context, screen, boxed.get())) {
            return new Checked("The screenshot shows " + screen + ": a picture it never shows is cut where a screen "
                    + "like it shows it, or named as one the bot has.", "");
        }
        List<Integer> kept = new ArrayList<>();
        for (int i = 0; i < cuts.size(); i++) if (cuts.get(i).kept() && cuts.get(i).marker() != Mark.ABSENT) kept.add(i);
        if (kept.isEmpty()) return new Checked(null, "");
        List<Crop> named = kept.stream().map(cuts::get).toList();
        ScreenFit.Fitted fitted = ScreenFit.fit(context, screen, named.stream().map(Crop::name).toList(),
                names(named, c -> c.marker() != null || c.screenLook() != null),
                names(named, c -> Boolean.TRUE.equals(c.sometimes()) || c.when() != null));
        if (!fitted.missing().isEmpty()) {
            return new Checked(String.join(", ", fitted.missing()) + (fitted.missing().size() == 1 ? " is" : " are")
                    + " not on " + screen + " now: go there, or cut what it shows with a box.", "");
        }
        Optional<String> uncut = fitted.save(context);
        if (uncut.isPresent()) return new Checked("A copy was not cut: " + uncut.get(), "");
        for (int k = 0; k < kept.size(); k++) cuts.set(kept.get(k), cuts.get(kept.get(k)).named(fitted.pictures().get(k)));
        return new Checked(null, fitted.said());
    }

    /** The names of the {@code cuts} that {@code which} holds for. */
    private static Set<String> names(List<Crop> cuts, Predicate<Crop> which) {
        return cuts.stream().filter(which).map(Crop::name).collect(Collectors.toSet());
    }

    /** {@code reply} with {@code more} after it, when there is more to say. */
    private static AgentReply said(AgentReply reply, String more) {
        return more.isBlank() ? reply : reply.and(AgentReply.text(more.strip()));
    }

    /**
     * {@code one}, the reply to {@code crop}, after {@code all}; a refusal is said, and the rest goes on. Refused while
     * every box so far was: a call that saved nothing is no edit.
     */
    private static AgentReply joined(AgentReply all, Crop crop, AgentReply one) {
        if (!one.isRefused()) return all == null ? one : (all.isRefused() ? plain(all) : all).and(one);
        String why = "Not saved, " + crop.name() + ": " + one.parts().getFirst().text();
        if (all == null) return AgentReply.refused(why);
        return all.and(all.isRefused() ? AgentReply.refused(why) : AgentReply.text(why));
    }

    /** What {@code refused} says, as no refusal: another box of its call was saved. */
    private static AgentReply plain(AgentReply refused) {
        return refused.parts().stream().map(part -> AgentReply.text(part.text())).reduce(AgentReply::and).orElseThrow();
    }

    /** Why several boxes cannot be cut together, checked before any is cut; empty when they can. */
    private static Optional<String> refusal(List<Crop> cuts, String screen) {
        if (cuts.stream().filter(c -> Boolean.TRUE.equals(c.back())).count() > 1) {
            return Optional.of("One box is the screen's way back, not several.");
        }
        for (Crop c : cuts) {
            if (c.partial()) return Optional.of(c.name() + ": give x, y, width and height, or none of them for a picture "
                    + "the bot has.");
            boolean marker = c.marker() != null;
            boolean back = Boolean.TRUE.equals(c.back());
            boolean sometimes = Boolean.TRUE.equals(c.sometimes()) || c.when() != null && !(marker
                    && c.screenLook() != null);
            boolean overlay = Boolean.TRUE.equals(c.overlay());
            if (screen == null && (marker || back || sometimes || overlay || c.variantOf() != null
                    || c.screenLook() != null)) {
                return Optional.of(c.name() + ": a marker, a way back, an input that comes and goes, another look of "
                        + "an input and an overlay are a screen's: give screen too.");
            }
            if (Stream.of(marker, back, sometimes, c.variantOf() != null).filter(b -> b).count() > 1
                    || overlay && !(marker && c.marker().shown())) {
                return Optional.of(c.name() + ": a cut is one of a marker, a way back, an input or another look of "
                        + "one; overlay goes with marker set or add.");
            }
            if (c.variantOf() != null && BotStates.parse(c.state()).filter(s -> s != State.NORMAL).isEmpty()) {
                return Optional.of(c.name() + ": " + SAY_STATE);
            }
        }
        return Optional.empty();
    }

    /** {@code why} refused when nothing was cut yet; else what was, and why the rest was not. */
    private static AgentReply or(AgentReply cut, String why) {
        String plain = why.replace(" Nothing was saved.", "");
        return cut == null ? AgentReply.refused(plain + " Nothing was saved.")
                : cut.and(AgentReply.text("\nNothing else was saved: " + plain));
    }

    /** One box cut out of {@code shown}, checked still on {@code live}, the screen watched once for every box of a call. */
    private static AgentReply cropPicture(Crop crop, AgentContext context, Supplier<List<BufferedImage>> live,
                                          Optional<BufferedImage> shown, FrameWatch.Watched given) {
        if (crop.partial()) {
            return AgentReply.refused(crop.name() + ": give x, y, width and height, or none of them for a picture the "
                    + "bot has. Nothing was saved.");
        }
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        Optional<String> had = Frames.picture(resources.get(), crop.name());
        if (crop.kept() && had.isEmpty()) {
            return AgentReply.refused(Frames.noPicture(crop.name()) + " A new one is cut with its box.");
        }
        if (!crop.kept() && had.isPresent()) {
            return AgentReply.refused("A picture called \"" + had.get() + "\" already exists: give its name with no "
                    + "box to note it on the screen as it is, edit_pictures' replace to cut it anew, or another name.");
        }
        Optional<BufferedImage> frame = crop.kept() ? Optional.empty() : shown;
        if (!crop.kept() && frame.isEmpty()) return AgentReply.refused("Take a screenshot first: the box is in its pixels.");
        Optional<PictureCuts.Piece> picture = frame.flatMap(from -> PictureCuts.cut(from, crop.box(), crop.shape(),
                        crop.points()))
                .map(piece -> crop.ignore() == null ? piece : PictureCuts.masked(piece, crop.ignore().rect()));
        if (!crop.kept() && picture.isEmpty()) return AgentReply.refused("That box is outside the "
                + frame.get().getWidth() + "×" + frame.get().getHeight() + " screenshot.");
        List<String> typed = crop.tags() == null ? List.of() : crop.tags();
        TagCatalog catalog = typed.isEmpty() ? null : FxCall.call(() -> TemplateLibrary.tagCatalog(context.services()));
        Optional<String> undeclared = typed.stream().filter(t -> !catalog.isDeclared(t)).findFirst();
        if (undeclared.isPresent()) {
            return AgentReply.refused("No tag called \"" + undeclared.get() + "\"; list_tags names them and "
                    + "edit_tags' declare makes one. Nothing was saved.");
        }
        List<String> tags = catalog == null ? List.of() : catalog.declaredOnly(typed);
        Mark mark = crop.marker();
        boolean marker = mark != null;
        String screen = crop.screen() == null || crop.screen().isBlank() ? null : crop.screen().strip();
        boolean back = Boolean.TRUE.equals(crop.back());
        boolean sometimes = Boolean.TRUE.equals(crop.sometimes());
        boolean overlay = Boolean.TRUE.equals(crop.overlay());
        String variantOf = blankless(crop.variantOf());
        String when = blankless(crop.when());
        String screenLook = blankless(crop.screenLook());
        Optional<String> notWhen = ScreenEdits.notMethod(when);
        if (notWhen.isPresent()) return AgentReply.refused("when: " + notWhen.get() + " Nothing was saved.");
        if (screenLook != null && (back || overlay || variantOf != null || !MapTools.isName(screenLook))) {
            return AgentReply.refused("A screen's look is named in plain words, on one line, and holds a marker or "
                    + "inputs only. Nothing was saved.");
        }
        // What says when an input is there says it comes and goes; with a screen look's marker, when the look shows.
        sometimes = sometimes || when != null && !(screenLook != null && marker);
        Optional<ButtonState> state = BotStates.parse(crop.state());
        if ((marker || back || sometimes || overlay || variantOf != null || screenLook != null) && screen == null) {
            return AgentReply.refused("A marker, a way back, an input that comes and goes, another look of an input "
                    + "and an overlay are a screen's: give screen too.");
        }
        if (Stream.of(marker, back, sometimes, variantOf != null).filter(b -> b).count() > 1
                || overlay && !(marker && mark.shown())) {
            return AgentReply.refused("A cut is one of a marker, a way back, an input or another look of one; overlay "
                    + "goes with marker set or add.");
        }
        if (variantOf != null && (state.isEmpty() || state.get() == State.NORMAL)) {
            return AgentReply.refused(SAY_STATE + " Nothing was saved.");
        }
        if (when != null && !METHOD_REFERENCE.matcher(when).matches()) {
            return AgentReply.refused("when is a method reference, Firestone::eventOn: put an expression in a "
                    + "method of the bot with add_method first. Nothing was saved.");
        }
        BooleanSupplier condition = when == null ? null
                : SdkExprs.referred(context.services(), Condition.class, when).orElse(null);
        if (when != null && condition == null) {
            return AgentReply.refused("The bot has no method " + when.strip() + " answering true or false: add it "
                    + "first (add_method). Nothing was saved.");
        }
        Optional<MapTools.Placing> section = Optional.empty();
        if (screen != null) {
            if (context.services().projectDir() == null) return AgentReply.refused(Frames.noProject());
            try {
                section = Optional.of(MapTools.placing(context.services(), screen, marker && mark.shown(), overlay));
            } catch (IllegalStateException busy) {
                return AgentReply.refused("Studio did not hand over the bot's Screens: " + busy.getMessage());
            }
            if (section.get().refusal() != null) return AgentReply.refused(section.get().refusal());
        }
        if (crop.kept()) {
            String name = had.get();
            List<String> untagged = tags.isEmpty() ? List.of()
                    : FxCall.call(() -> TemplateLibrary.applyTags(context.services(), Map.of(name, tags)));
            boolean comes = sometimes;
            MapTools.Look look = new MapTools.Look(variantOf, state.orElse(null), when, condition, screenLook);
            String noted = section.map(s -> MapTools.noteCut(context.services(), s, name, mark, back, comes, look))
                    .orElse("");
            return AgentReply.text("Kept " + name + " as it is" + (tags.isEmpty() || !untagged.isEmpty() ? ""
                    : ", tagged " + String.join(", ", tags)) + "." + noted
                    + (untagged.isEmpty() ? "" : " Not tagged: " + String.join(" ", untagged)));
        }
        Rect place = picture.get().place();
        FrameWatch.Watched watched = null;
        String leaves = "";
        if (given != null && !given.frames().isEmpty()) {
            watched = given;
        } else if (crop.watched() && Frames.later().isEmpty()) {
            // On a stop's saved frames there is no game to watch: such a cut is held to the later frame as any other.
            Watch watch = watch(context, crop.box(), crop.shape(), crop.points(),
                    crop.ignore() == null ? null : crop.ignore().rect(), frame.get(), picture.get().image(), List.of(),
                    seen -> {});
            if (watch.refusal() != null) return AgentReply.refused(watch.refusal());
            watched = watch.watched();
        } else {
            Optional<String> gone = Frames.later().flatMap(later -> gone(frame.get(), later, picture.get(),
                    Frames.confidence(context.services())));
            if (gone.isPresent()) {
                // Another screen says nothing of the cut: it is held to its own frame alone.
                Optional<String> left = MapTools.left(context, frame.get(), Frames.later().orElseThrow(), screen);
                Optional<String> wrong = left.isEmpty() ? gone : gone(frame.get(), frame.get(), picture.get(),
                        Frames.confidence(context.services()));
                if (wrong.isPresent()) {
                    return AgentReply.refused(crop.name() + ": " + wrong.get() + " Nothing was saved.");
                }
                leaves = " A few seconds later the game showed " + left.get() + ": this screen leaves by itself. "
                        + "Your cut is not at fault, and it is saved. It could not be compared with a later frame; the "
                        + "run does that when it next meets the screen.";
            }
            Optional<String> moving = moving(context, frame.get(), picture.get(), live);
            if (moving.isPresent()) {
                return AgentReply.refused(moving.get() + " If it is animated, cut it again with moving: true, which "
                        + "watches it and keeps its frames. Nothing was saved.");
            }
        }
        String alike = lookAlikes(context, frame.get(), picture.get().image(), place).map(a -> " " + a).orElse("");
        List<String> untagged = new ArrayList<>();
        List<BufferedImage> frames = watched == null ? null : watched.frames();
        Size screenSize = new Size(frame.get().getWidth(), frame.get().getHeight());
        boolean comes = sometimes;
        MapTools.Look look = new MapTools.Look(variantOf, state.orElse(null), when, condition, screenLook);
        Optional<MapTools.Placing> on = section;
        Function<PictureCuts.Cut, String> note = cut -> on.map(at -> MapTools.noteCut(context.services(), at, cut.name(),
                mark, back, comes, look)).orElse("");
        Supplier<PictureCuts.Cut> save = () -> {
            PictureCuts.Cut cut = frames == null
                    ? PictureCuts.save(context.services(), picture.get(), crop.name(), frame.get())
                    : PictureCuts.saveFrames(context.services(), frames, place, crop.name(), screenSize);
            if (!tags.isEmpty()) untagged.addAll(TemplateLibrary.applyTags(context.services(), Map.of(cut.name(), tags)));
            return cut;
        };
        // A button's picture and the button are one step: one undo takes both back.
        boolean input = section.isPresent() && !marker && look.variantOf() == null && look.screenLook() == null;
        AtomicReference<String> notedWith = new AtomicReference<>("");
        PictureCuts.Cut saved = !input ? FxCall.call(save) : FxCall.call(() -> {
            AtomicReference<PictureCuts.Cut> cut = new AtomicReference<>();
            ScreenBook.step(context.services(), "Cut " + crop.name(), () -> {
                cut.set(save.get());
                notedWith.set(note.apply(cut.get()));
                return Optional.empty();
            });
            return cut.get();
        });
        Frames.mark(context, place, Marks.Kind.NOTE, saved.name());
        String constant = TemplateNames.constantFor(saved.name());
        String noted = input ? notedWith.get() : note.apply(saved);
        String twins = section.map(s -> shotTwins(context, s, saved.name(), picture.get().image(), place, screenSize))
                .filter(lines -> !lines.isEmpty()).map(lines -> " " + String.join(" ", lines)).orElse("");
        String seen = watched == null ? "" : watchSaid(watched) + " ";
        return AgentReply.text(seen + "Saved " + saved.name() + (constant == null ? "" : " as "
                        + TemplateNames.CLASS_NAME + "." + constant) + (tags.isEmpty() || !untagged.isEmpty() ? ""
                        : ", tagged " + String.join(", ", tags))
                        + saved.note().map(n -> " — " + n).orElse("") + "." + leaves + noted + alike + twins
                        + (untagged.isEmpty() ? "" : " Not tagged: " + String.join(" ", untagged)))
                .and(frames == null || frames.size() == 1 ? preview(picture.get())
                        : AgentReply.image(PictureCuts.checkered(FrameStrip.join(frames))));
    }

    /**
     * The frames of the thing {@code box} (its {@code shape}, a polygon's {@code points}, skipping {@code ignore})
     * shows in {@code shown}, watched on the live game ({@link FrameWatch}) until its loop comes round, from the frames
     * {@code kept}; {@code cut} is the box as {@code shown} shows it, which must be among the poses, and the game's
     * first grab must be one of {@code kept} when there are some. {@code seen} hears of each grab. Blocking, for
     * seconds: crop_pictures' moving and 🗺's ◉ Watch.
     */
    static Watch watch(AgentContext context, Rect box, CutShape shape, List<Point> points, Rect ignore,
                       BufferedImage shown, BufferedImage cut, List<BufferedImage> kept,
                       Consumer<FrameWatch.Progress> seen) {
        // The live board's grab when the game is in a private display: 5 grabs a second through the agent's pipe
        // missed most of a 60 frames/s loop (Sword x Staff, 2026-11-02).
        try (Frames.Grabbed grabbed = Frames.grabbed(context)) {
            return watch(context, grabbed != null ? grabbed : fresh(Frames.feed(context)), box, shape, points, ignore,
                    shown, cut, kept, seen);
        }
    }

    private static Watch watch(AgentContext context, Supplier<Optional<BufferedImage>> feed, Rect box, CutShape shape,
                               List<Point> points, Rect ignore, BufferedImage shown, BufferedImage cut,
                               List<BufferedImage> kept, Consumer<FrameWatch.Progress> seen) {
        boolean[] resized = {false};
        Supplier<Optional<BufferedImage>> poses = () -> feed.get().flatMap(live -> {
            if (live.getWidth() != shown.getWidth() || live.getHeight() != shown.getHeight()) {
                resized[0] = true;
                return Optional.empty();
            }
            return PictureCuts.cut(live, box, shape, points)
                    .map(p -> ignore == null ? p : PictureCuts.masked(p, ignore))
                    .map(PictureCuts.Piece::image);
        });
        double needs = Frames.confidence(context.services());
        if (!kept.isEmpty()) {
            // Watched longer: the kept frames hold the screenshot's pose, so the check after proves nothing; the game
            // must show one of them now, else it moved and every grab would be kept as a pose.
            Optional<BufferedImage> now = Optional.empty();
            for (int i = 0; i < 5 && now.isEmpty(); i++) now = poses.get();
            BufferedImage first = now.orElse(null);
            if (first == null || kept.stream().noneMatch(k -> alike(first, k, needs))) {
                return new Watch(null, "The game does not show it as it was watched any more: the screen moved. "
                        + "Nothing was added.");
            }
        }
        FrameWatch.Watched watched = FrameWatch.poses(poses, needs, InstantSource.system(), kept, seen);
        if (resized[0] && !watched.saveable()) {
            return new Watch(null, "The game is not the screenshot's " + shown.getWidth() + "×" + shown.getHeight()
                    + " any more: take a new one. Nothing was saved.");
        }
        return switch (watched.ending()) {
            case FEED_LOST -> new Watch(null, "The watch broke off after " + watched.grabs() + " grabs: "
                    + watched.ending().displayName() + ". Nothing was saved.");
            case TOO_MANY_POSES -> new Watch(null, String.format(Locale.ROOT, "It showed more than %d poses in "
                    + "%.1f s (%d grabs, %.0f/s): cut a smaller part of it, one that loops through fewer. Nothing was "
                    + "saved.", FrameWatch.CAP, watched.watched().toMillis() / 1000.0, watched.grabs(),
                    watched.grabsPerSecond()));
            // The box the screenshot showed must be among its poses: else the screen moved since, not the thing.
            case LOOP_CLOSED, LONGEST_REACHED -> watched.frames().stream().anyMatch(f -> alike(f, cut, needs))
                    ? new Watch(watched, null)
                    : new Watch(null, "None of the " + watched.frames().size() + " poses watched is what the "
                    + "screenshot shows in that box: the screen moved since it. Take a new one. Nothing was saved.");
        };
    }

    /** Whether {@code pose} matches {@code kept}, both one size, at {@code needs}, as the watch compares poses. */
    private static boolean alike(BufferedImage pose, BufferedImage kept, double needs) {
        return FrameWatch.alike(pose, kept, needs);
    }

    /** How long a watch waits for a frame the capture has not handed out yet before it reads the same one again. */
    private static final long FRESH_MS = 100;

    /**
     * {@code feed}, a frame it hands out again (a capture's cached shot) waited past rather than counted as a grab of
     * its own: the grab rate is the game's, and a slow one is said. Empty passes at once.
     */
    private static Supplier<Optional<BufferedImage>> fresh(Supplier<Optional<BufferedImage>> feed) {
        BufferedImage[] last = {null};
        return () -> {
            long until = System.nanoTime() + FRESH_MS * 1_000_000;
            Optional<BufferedImage> frame = feed.get();
            try {
                while (frame.isPresent() && frame.get() == last[0] && System.nanoTime() < until) {
                    Thread.sleep(2);
                    frame = feed.get();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
            frame.ifPresent(f -> last[0] = f);
            return frame;
        };
    }

    /** {@code "Watched 1.2 s, 70 grabs (58/s): 3 frames, loop 480 ms."}, and what a reader should know of it. */
    private static String watchSaid(FrameWatch.Watched watched) {
        int n = watched.frames().size();
        String said = String.format(Locale.ROOT, "Watched %.1f s, %d grabs (%.0f/s): ", watched.watched().toMillis()
                / 1000.0, watched.grabs(), watched.grabsPerSecond())
                + (n == 1 ? "it held still, so it is a still picture." : n + " frames"
                + watched.loop().map(l -> ", loop " + l.toMillis() + " ms").orElse("") + ".");
        if (watched.ending() == FrameWatch.Ending.LONGEST_REACHED) {
            said += " Its loop did not come round in " + FrameWatch.LONGEST.toSeconds() + " s: these are the poses "
                    + "it showed.";
        }
        if (watched.slow()) {
            said += " The game gave under " + FrameWatch.SLOW_FEED + " grabs a second, so a quick pose may be "
                    + "missed: edit_pictures' add_frame adds one.";
        }
        return said;
    }

    /**
     * {@code add}'s box of {@code shown}, at the picture's frame size, added as the picture's last frame. What frame 1
     * leaves out (its shape, its ignored part) the new frame leaves out too.
     */
    static AgentReply addFrame(AddFrame add, AgentContext context, Optional<BufferedImage> shown) {
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        Optional<String> base = Frames.picture(resources.get(), add.picture());
        if (base.isEmpty()) return AgentReply.refused(Frames.noPicture(add.picture()));
        if (shown.isEmpty()) return AgentReply.refused("Take a screenshot first: the box is in its pixels.");
        BufferedImage first;
        try {
            BufferedImage strip = ImageIO.read(TemplateLibrary.fileForName(resources.get(), base.get()).toFile());
            if (strip == null) return AgentReply.refused(base.get() + ".png is not an image.");
            first = FrameStrip.first(strip, Frames.frames(context, base.get()));
        } catch (IOException | IllegalArgumentException e) {
            return AgentReply.refused("Could not read " + base.get() + ".png: " + e.getMessage());
        }
        Optional<Rect> box = Frames.within(shown.get(), add.x(), add.y(), first.getWidth(), first.getHeight());
        if (box.isEmpty() || box.get().width() != first.getWidth() || box.get().height() != first.getHeight()) {
            return AgentReply.refused("A " + first.getWidth() + "×" + first.getHeight() + " frame at " + add.x() + ","
                    + add.y() + " is outside the " + shown.get().getWidth() + "×" + shown.get().getHeight()
                    + " screenshot.");
        }
        BufferedImage frame = shapedAs(Images.cut(shown.get(), box.get()), first);
        PictureEdits.Done done = FxCall.call(() -> PictureEdits.addFrame(context.services(), base.get(), frame));
        return done.ok() ? AgentReply.text(done.said()).and(AgentReply.image(PictureCuts.checkered(frame)))
                : AgentReply.refused(done.said());
    }

    /** {@code frame} with {@code like}'s transparency, both one size: what a cut's shape left out stays out. */
    private static BufferedImage shapedAs(BufferedImage frame, BufferedImage like) {
        BufferedImage out = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) {
                out.setRGB(x, y, like.getRGB(x, y) & 0xFF000000 | frame.getRGB(x, y) & 0x00FFFFFF);
            }
        }
        return out;
    }

    /** A cut picture as the reply shows it: what the cut leaves out checkered, so a clipped icon is seen. */
    private static AgentReply preview(PictureCuts.Piece piece) {
        return AgentReply.image(PictureCuts.checkered(piece.image()));
    }

    private static String blankless(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /** How far from its own box a match still counts as the cut itself, in pixels. */
    private static final int SELF_SLACK = 8;
    /** How many places a refused cut names: a blank one matches hundreds. */
    private static final int PLACES_SAID = 5;

    /**
     * Where else on {@code shown} a run would find {@code cut}, saved from {@code asked}, said as a warning; empty
     * when nowhere. Matching ignores colour, so a lit button's greyed-out twin scores just over the bot's
     * confidence and a run clicks it forever: cutting the twin as a compare's bad picture is the cure. A twin
     * scoring between the run's default confidence and a lower one the project sets goes unsaid.
     */
    private static Optional<String> lookAlikes(AgentContext context, BufferedImage shown, BufferedImage cut,
                                               Rect asked) {
        Optional<Rect> inside = Frames.within(shown, asked.x(), asked.y(), asked.width(), asked.height());
        if (inside.isEmpty()) return Optional.empty();
        Rect box = inside.get();
        double needs = Frames.confidence(context.services());
        try (ImageTemplate template = ImageTemplate.of("alike", cut)) {
            ToolTiming.timed(ToolTiming.Phase.MATCH, () -> ImageFinder.findAll(template, new StillSource(shown)));
            List<String> elsewhere = Vision.lastMatchList().stream()
                    .filter(m -> m.confidence() >= needs)
                    .filter(m -> Math.abs(m.rect().x() - box.x()) > SELF_SLACK
                            || Math.abs(m.rect().y() - box.y()) > SELF_SLACK)
                    .map(m -> m.rect().x() + "," + m.rect().y() + " (" + Frames.score(m.confidence()) + ")")
                    .toList();
            if (elsewhere.isEmpty()) return Optional.empty();
            return Optional.of("A run also finds it at " + String.join(", ", elsewhere) + ", over the "
                    + Frames.score(needs) + " it needs: matching ignores colour, so a greyed-out twin counts. "
                    + "If those are not the same thing, cut the other one too, then edit_map set_input this "
                    + "picture with unlike [its name].");
        }
    }

    /**
     * {@link ShotTwins#said} of {@code name}, just cut on the screen {@code at} names, over every other screen's shot
     * but an overlay's; none when the map or the FX thread does not answer. A twin its button already is unlike is not
     * said again.
     */
    private static List<String> shotTwins(AgentContext context, MapTools.Placing at, String name, BufferedImage cut,
                                          Rect place, Size frame) {
        Path resources = context.services().resourcesDir();
        if (resources == null || at.constant() == null) return List.of();
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(context.services()));
        } catch (RuntimeException unanswered) {
            return List.of();
        }
        Set<String> unliked = new HashSet<>();
        MapScreen own = graph.screens().get(at.constant());
        if (own != null) {
            buttons(own).filter(b -> b.picture().id().equals(name))
                    .forEach(b -> b.unlike().forEach(u -> unliked.add(u.id())));
        }
        double confidence = Frames.confidence(context.services());
        List<String> lines = new ArrayList<>();
        try {
            // One shot read at a time: a map of fifty screens holds hundreds of MB of shots.
            graph.screens().forEach((constant, screen) -> {
                if (constant.equals(at.constant()) || screen.isOverlay()) return;
                MapAudit.shot(resources, screen).ifPresent(shot -> {
                    Map<String, Rect> places = new LinkedHashMap<>();
                    buttons(screen).filter(b -> b.picture().place() != null).forEach(b -> places.putIfAbsent(
                            b.picture().id(), Places.scaled(b.picture().place(),
                                    b.picture().frame() == null ? frame : b.picture().frame(), frame)));
                    lines.addAll(ToolTiming.timed(ToolTiming.Phase.MATCH, () -> ShotTwins.said(
                            List.of(new ShotTwins.Other(graph.shown(constant), shot, places)), unliked, at.name(),
                            name, cut, place, frame, confidence)));
                });
            });
        } catch (RuntimeException unmatched) {
            // The picture is saved by now: a warning that cannot be made must not lose the reply that says so.
            return lines;
        }
        return lines;
    }

    /** {@code screen}'s buttons found by a picture. */
    private static Stream<Button> buttons(MapScreen screen) {
        return screen.inputs().values().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.picture() != null);
    }

    static AgentReply showPicture(PictureName name, AgentContext context) {
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        Optional<String> base = Frames.picture(resources.get(), name.picture());
        if (base.isEmpty()) return AgentReply.refused(Frames.noPicture(name.picture()));
        BufferedImage image;
        try {
            image = ImageIO.read(TemplateLibrary.fileForName(resources.get(), base.get()).toFile());
        } catch (IOException e) {
            return AgentReply.refused("Could not read " + base.get() + ".png: " + e.getMessage());
        }
        if (image == null) return AgentReply.refused(base.get() + ".png is not an image.");
        TemplateUses.Scan scan = FxCall.call(() -> TemplateUses.find(context.services().pluginValues(), base.get()));
        int frames = FxCall.call(() -> TemplateUses.frames(context.services().pluginValues(), base.get()));
        String constant = TemplateNames.constantFor(base.get());
        // A moving picture is shown whole, its frames side by side: each is a pose a run finds it in.
        String size = frames > 1 && image.getWidth() % frames == 0
                ? image.getWidth() / frames + "×" + image.getHeight() + ", " + frames + " frames shown side by side"
                : image.getWidth() + "×" + image.getHeight();
        return AgentReply.text(base.get() + ": " + size
                        + (constant == null ? ", no constant" : ", " + TemplateNames.CLASS_NAME + "." + constant)
                        + ", " + (scan.isEmpty() ? "unused" : scan.describe()) + ".")
                .and(AgentReply.image(image));
    }

    static AgentReply edit(Edit edit, AgentContext context) {
        return switch (edit) {
            case Rename rename -> renamePicture(rename, context);
            case Delete delete -> deletePictures(delete, context);
            case Replace replace -> replacePicture(replace, context);
            case AddFrame add -> addFrame(add, context, Frames.shown());
            case Tag tag -> TagTools.onPictures(tag.tag(), tag.pictures(), context, true);
            case Untag untag -> TagTools.onPictures(untag.tag(), untag.pictures(), context, false);
            case SetTags set -> TagTools.setTags(set.picture(), set.tags(), context);
        };
    }

    static AgentReply renamePicture(Rename rename, AgentContext context) {
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        Optional<String> base = Frames.picture(resources.get(), rename.picture());
        if (base.isEmpty()) return AgentReply.refused(Frames.noPicture(rename.picture()));
        return reply(FxCall.call(() -> PictureEdits.rename(context.services(), base.get(), rename.to())));
    }

    /** Each picture deleted on its own, one in use kept and said; a name the bot has no picture for deletes none. */
    static AgentReply deletePictures(Delete delete, AgentContext context) {
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        if (delete.pictures() == null || delete.pictures().isEmpty()) {
            return AgentReply.refused("Name the pictures to delete.");
        }
        Set<String> bases = new LinkedHashSet<>();
        for (String picture : delete.pictures()) {
            Optional<String> base = Frames.picture(resources.get(), picture);
            if (base.isEmpty()) return AgentReply.refused(Frames.noPicture(picture) + " Nothing was deleted.");
            bases.add(base.get());
        }
        List<PictureEdits.Done> done = bases.stream()
                .map(base -> FxCall.call(() -> PictureEdits.delete(context.services(), base, delete.pointUsesAt())))
                .toList();
        String said = done.stream().map(PictureEdits.Done::said).collect(Collectors.joining("\n"));
        return done.stream().anyMatch(PictureEdits.Done::ok) ? AgentReply.text(said) : AgentReply.refused(said);
    }

    static AgentReply replacePicture(Replace replace, AgentContext context) {
        return replacePicture(replace, context, Frames.shown(), liveLooks(context));
    }

    /** As {@link #replacePicture(Replace, AgentContext)}, cut out of {@code frame} and watched still on {@code live}. */
    static AgentReply replacePicture(Replace replace, AgentContext context, Optional<BufferedImage> frame,
                                     Supplier<List<BufferedImage>> live) {
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        Optional<String> base = Frames.picture(resources.get(), replace.picture());
        if (base.isEmpty()) return AgentReply.refused(Frames.noPicture(replace.picture()));
        if (frame.isEmpty()) return AgentReply.refused("Take a screenshot first: the box is in its pixels.");
        boolean boxed = replace.x() != null && replace.y() != null && replace.width() != null && replace.height() != null;
        boolean anyBox = replace.x() != null || replace.y() != null || replace.width() != null || replace.height() != null;
        Optional<String> shapeless = shapeProblem(replace.picture(), replace.shape(), replace.points(), anyBox);
        if (shapeless.isPresent()) return AgentReply.refused(shapeless.get());
        List<Point> points = Corner.points(replace.points());
        CutShape shape = shapeOf(replace.shape(), points);
        if (shape != CutShape.POLYGON && !boxed) {
            return AgentReply.refused(replace.picture() + ": give x, y, width and height, or a polygon's points.");
        }
        Rect box = shape == CutShape.POLYGON ? PictureCuts.bounds(points).orElseThrow()
                : new Rect(replace.x(), replace.y(), replace.width(), replace.height());
        Optional<PictureCuts.Piece> picture = PictureCuts.cut(frame.get(), box, shape, points)
                .map(piece -> replace.ignore() == null ? piece : PictureCuts.masked(piece, replace.ignore().rect()));
        if (picture.isEmpty()) return AgentReply.refused("That box is outside the "
                + frame.get().getWidth() + "×" + frame.get().getHeight() + " screenshot.");
        Optional<String> moving = moving(context, frame.get(), picture.get(), live);
        if (moving.isPresent()) {
            return AgentReply.refused(moving.get() + " If it is animated, crop_pictures with moving: true cuts its "
                    + "frames under a new name. Nothing was saved.");
        }
        PictureEdits.Done done = FxCall.call(() -> PictureEdits.replace(context.services(), base.get(),
                picture.get().image(), FrameCut.of(frame.get().getWidth(), frame.get().getHeight(),
                        picture.get().place())));
        return done.ok() ? AgentReply.text(done.said()).and(preview(picture.get()))
                : AgentReply.refused(done.said());
    }

    static AgentReply saveDigits(NamedDigits digits, AgentContext context) {
        return saveDigits(digits, context, Frames.shown());
    }

    /** As {@link #saveDigits(NamedDigits, AgentContext)}, cut out of {@code frame}. */
    static AgentReply saveDigits(NamedDigits digits, AgentContext context, Optional<BufferedImage> frame) {
        Optional<Path> resources = Frames.resources(context);
        if (resources.isEmpty()) return AgentReply.refused(Frames.noProject());
        String name = TemplateLibrary.sanitizeName(digits.name());
        String constant = ConstantNames.constantFor(name);
        if (name.isEmpty() || constant == null) {
            return AgentReply.refused("\"" + digits.name() + "\" cannot be a constant's name.");
        }
        String shows = digits.shows() == null ? "" : digits.shows().replace(" ", "");
        if (shows.chars().noneMatch(Character::isDigit)) {
            return AgentReply.refused("Give the number the box shows, as the game writes it: 12,500.");
        }
        if (frame.isEmpty()) return AgentReply.refused("Take a screenshot first: the box is in its pixels.");
        Optional<Rect> area = Frames.within(frame.get(), digits.x(), digits.y(), digits.width(), digits.height());
        if (area.isEmpty()) return AgentReply.refused(Frames.outside(frame.get()));
        BufferedImage number = Images.cut(frame.get(), area.get());
        List<Rect> boxes = DigitCuts.characters(number, shows.length());
        AgentReply seen = AgentReply.image(enlarged(number, boxes));
        if (boxes.size() != shows.length()) {
            return AgentReply.refused("That box holds " + boxes.size() + " characters apart, but \"" + shows + "\" has "
                    + shows.length() + ": box the number alone, with a pixel or two of plain background around it.")
                    .and(seen);
        }
        Size live = new Size(frame.get().getWidth(), frame.get().getHeight());
        DigitSet set = new DigitSet(DigitCuts.pathFor(name));
        // Every digit of a set is scaled by one frame: one cut from another is refused, not mixed in.
        Optional<DigitSet> before = FxCall.call(() -> DIGITS.open(context.services().pluginValues(),
                        Member.of(constant))
                .flatMap(DIGITS::read));
        Size bot = FxCall.call(() -> ScreenSize.read(context.services())).orElse(live);
        DigitSet wanted = bot.equals(live) ? set : set.in(live);
        if (before.isPresent() && !before.get().equals(wanted) && !DigitCuts.held(resources.get(), name).isEmpty()) {
            Size cut = before.get().frame() != null ? before.get().frame() : bot;
            return AgentReply.refused("Digits." + constant + " was cut from a " + cut.width() + "×" + cut.height()
                    + " frame and this screenshot is " + live.width() + "×" + live.height() + ": save_digits at that"
                    + " size, or under another name.");
        }
        // The constant first: a refused one leaves the set's pictures as they were.
        Placed<DigitSet> placed = FxCall.call(() -> place(context.services(), DIGITS, constant, live,
                at -> at.equals(live) ? set : set.in(live), ValueExprs::digitSet));
        if (!placed.saved().ok()) return AgentReply.refused(placed.saved().done()).and(seen);
        List<Character> saved;
        try {
            saved = DigitCuts.save(resources.get(), name, number, boxes, shows);
        } catch (IOException e) {
            return AgentReply.refused("Could not save the digits: " + e.getMessage());
        }
        List<DigitReader.Glyph> held = DigitCuts.held(resources.get(), name);
        Frames.mark(context, area.get(), Marks.Kind.NOTE, constant);
        List<Character> has = held.stream().map(DigitReader.Glyph::symbol).toList();
        List<Character> lacks = IntStream.rangeClosed('0', '9').mapToObj(d -> (char) d)
                .filter(d -> !has.contains(d)).toList();
        OptionalLong wants = DigitReader.number(shows);
        String expected = wants.isPresent() ? String.valueOf(wants.getAsLong()) : shows;
        OptionalLong read = DigitReader.read(number, 1, held, Frames.confidence(context.services()), name);
        String check = read.isEmpty() ? "It cannot read this box back: box it again, with more plain background."
                : wants.equals(read) ? "It reads this box as " + expected + "."
                : "It reads this box as " + read.getAsLong() + ", not " + expected + ": box it again, with more plain"
                + " background.";
        return AgentReply.text("Saved digits " + digitList(saved) + " into Digits." + constant + " ("
                        + set.folder() + ")" + placed.of() + ". It holds " + digitList(has)
                        + (lacks.isEmpty() ? "" : "; it lacks " + digitList(lacks) + ": save_digits on numbers that"
                        + " show them") + ". " + check + " A block reads one with Text.readDigits(source, Digits."
                        + constant + ").")
                .and(seen);
    }

    /** How long a box is watched before it is saved, and how many live frames that takes. */
    static final long STILL_MS = 1000;
    private static final int STILL_LOOKS = 3;
    /** How far around its box a cut is looked for on a live frame: a few pixels of the game's own jitter. */
    private static final int STILL_SLACK = 8;

    /**
     * {@value #STILL_LOOKS} live frames over {@value #STILL_MS} ms, read the first time they are asked for and kept
     * for the call; none when one could not be read or the wait was stopped, read again for the next box. Blocking;
     * one call's boxes are checked on its own thread, one after another.
     */
    static Supplier<List<BufferedImage>> liveLooks(AgentContext context) {
        List<List<BufferedImage>> read = new ArrayList<>(1);
        return () -> {
            if (!read.isEmpty()) return read.getFirst();
            List<BufferedImage> looks = looks(context);
            if (!looks.isEmpty()) read.add(looks);
            return looks;
        };
    }

    private static List<BufferedImage> looks(AgentContext context) {
        List<BufferedImage> looks = new ArrayList<>();
        try {
            for (int look = 0; look < STILL_LOOKS; look++) {
                if (look > 0) Thread.sleep(STILL_MS / (STILL_LOOKS - 1));
                Optional<BufferedImage> live = Frames.look(context);
                if (live.isEmpty()) return List.of();
                looks.add(live.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
        return looks;
    }

    /**
     * A box that sits wholly inside the shrunk picture a look showed of {@code shown} may have been read off it: said, as
     * boxes are in the game's own pixels (a 32 px box read off Play Protect's shrunk shot cut flat dark, 2026-11-28).
     */
    static String shrunkHint(BufferedImage shown, Rect asked) {
        double scale = Frames.fit(shown.getWidth(), shown.getHeight(), Frames.LOOK_EDGE);
        if (scale >= 1 || asked.x() + asked.width() > shown.getWidth() * scale
                || asked.y() + asked.height() > shown.getHeight() * scale) {
            return "";
        }
        return " Boxes are in the game's " + shown.getWidth() + "×" + shown.getHeight() + " pixels: one read off the "
                + "shrunk screenshot is multiplied by " + Frames.undo(scale) + " first.";
    }

    /**
     * Why {@code piece}, cut off {@code saved}, a stop's frame, is no picture to keep: the frame taken {@code later}
     * does not show it once, where it was cut, at the score a run {@code needs}. Empty when it does, or when the
     * frames are of two sizes.
     */
    static Optional<String> gone(BufferedImage saved, BufferedImage later, PictureCuts.Piece piece, double needs) {
        if (later.getWidth() != saved.getWidth() || later.getHeight() != saved.getHeight()) return Optional.empty();
        try (ImageTemplate cut = ImageTemplate.of("later", piece.image())) {
            List<Rect> found = ImageFinder.allMatches(cut, new StillSource(later), needs).stream()
                    .map(MatchResult::rect).toList();
            boolean still = found.stream().anyMatch(at -> Math.abs(at.x() - piece.place().x()) <= SELF_SLACK
                    && Math.abs(at.y() - piece.place().y()) <= SELF_SLACK);
            if (!still) {
                return Optional.of("a frame taken a few seconds later does not show it where it was cut: it moves or "
                        + "changes. Cut a part that stays still (a title, a frame, an icon without its glow).");
            }
            return found.size() == 1 ? Optional.empty() : Optional.of("the screen shows it " + found.size()
                    + " times, at " + found.stream().limit(PLACES_SAID).map(Frames::box)
                    .collect(Collectors.joining(", ")) + (found.size() > PLACES_SAID ? ", …" : "")
                    + ": cut it with more of what is around it, so it is found once.");
        }
    }

    /** The share of the picture that differs when the game left a screen the map does not recognise the next one of. */
    private static final double ANOTHER_SCREEN = 0.5;
    /** The same when the map does recognise it. A screen's own scene moved 0.17 of the picture at most (279 stops). */
    private static final double ANOTHER_KNOWN = 0.2;

    /**
     * What the game showed {@code now}, a few seconds after a stop's frame that showed {@code was}, when that is
     * another screen than {@code cut}, the one a picture is cut for: by the name {@code named} gives it, or as one the
     * map lacks. {@code differs} is the share of the picture that is not the same. Empty when it is the same screen, or
     * may be: a new window over a screen the map holds is recognised as that screen, before and after.
     */
    static Optional<String> left(Optional<String> was, Optional<String> now, Optional<String> cut, double differs,
                                 UnaryOperator<String> named) {
        if (now.isPresent() && now.equals(cut)) return Optional.empty();
        boolean known = now.isPresent() && !now.equals(was) && differs >= ANOTHER_KNOWN;
        return known || differs >= ANOTHER_SCREEN
                ? Optional.of(now.map(named).orElse("another screen, which the map lacks")) : Optional.empty();
    }

    /**
     * Why {@code asked} is no picture to cut, or empty when a run would find it: the cut is matched, as a run
     * matches a picture ({@link ImageFinder#bestMatch}), around its own place on the {@code live} frames
     * ({@link #liveLooks}), and a score under the bot's confidence on any of them means an animation, a
     * counter, a sparkle passing, or the screen moved since the screenshot. Such a picture matches only the
     * moment it was cut at. With no live frame of the screenshot's size the check is skipped.
     */
    private static Optional<String> moving(AgentContext context, BufferedImage shown, PictureCuts.Piece piece,
                                           Supplier<List<BufferedImage>> live) {
        Rect asked = piece.place();
        Optional<Rect> inside = Frames.within(shown, asked.x(), asked.y(), asked.width(), asked.height());
        if (inside.isEmpty()) return Optional.empty();
        Rect box = inside.get();
        Optional<Rect> around = Frames.within(shown, Math.max(0, box.x() - STILL_SLACK),
                Math.max(0, box.y() - STILL_SLACK),
                Math.min(shown.getWidth() - Math.max(0, box.x() - STILL_SLACK), box.width() + 2 * STILL_SLACK),
                Math.min(shown.getHeight() - Math.max(0, box.y() - STILL_SLACK), box.height() + 2 * STILL_SLACK));
        if (around.isEmpty()) return Optional.empty();
        double needs = Frames.confidence(context.services());
        List<BufferedImage> looks = live.get();
        if (looks.stream().anyMatch(l -> l.getWidth() != shown.getWidth() || l.getHeight() != shown.getHeight())) {
            return Optional.empty();
        }
        // The piece as it is saved: what its shape or its ignored part leaves out a run skips, so it may move.
        try (ImageTemplate cut = ImageTemplate.of("still", piece.image())) {
            for (int look = 0; look < looks.size(); look++) {
                MatchResult best = ImageFinder.bestMatch(cut, new StillSource(Images.cut(looks.get(look),
                        around.get())));
                double score = best.isFound() ? best.confidence() : 0;
                if (score < needs) {
                    return Optional.of("That box changes: " + (look * STILL_MS / (STILL_LOOKS - 1)) + " ms into "
                            + "the watch a run would score it " + Frames.score(score) + " where it was cut, under the "
                            + Frames.score(needs) + " it needs: it is animated, or the screen moved since the "
                            + "screenshot (take a new one)." + shrunkHint(shown, asked));
                }
            }
            return Optional.empty();
        }
    }

    /** {@code 0 1 5 . K}: digits first, then marks, each in {@link DigitReader#SYMBOLS}' order. */
    private static String digitList(List<Character> symbols) {
        return symbols.stream().sorted(Comparator.comparingInt(c -> DigitReader.SYMBOLS.indexOf(c)))
                .map(String::valueOf).collect(Collectors.joining(" "));
    }

    /** A number cut from the screen at a size the assistant can see it, each character it was cut into boxed. */
    private static BufferedImage enlarged(BufferedImage number, List<Rect> boxes) {
        double scale = Math.max(1, Math.min(8, 480.0 / number.getWidth()));
        List<Rect> scaled = boxes.stream().map(r -> new Rect((int) Math.round(r.x() * scale),
                (int) Math.round(r.y() * scale), (int) Math.round(r.width() * scale),
                (int) Math.round(r.height() * scale))).toList();
        return Frames.boxed(Images.scaled(number, scale), scaled, Frames.FOUND);
    }

    /**
     * A place cut from a screenshot of {@code live} size, written in the bot's pixels as the constant {@code name}.
     * A bot naming no screen size takes the screenshot's, once the place is written: a refused save changes
     * nothing. One whose {@code screen()} is written by hand is refused, since its pixels cannot be read. On the
     * FX thread.
     */
    private static <T> Placed<T> place(StudioServices services, ManagedSet<T> set, String name, Size live,
                                       Function<Size, T> inBot, Function<T, Expr<? extends T>> written) {
        Optional<Size> named = ScreenSize.read(services);
        if (named.isEmpty() && ScreenSize.handWritten(services)) {
            return new Placed<>(Saved.refused("Sdk.screen() is written by hand, so the bot's pixels are not known:"
                    + " write it as new Size(width, height) first."), null, live);
        }
        Size bot = named.orElse(live);
        T value = inBot.apply(bot);
        Saved saved = save(services, set, name, written.apply(value));
        if (saved.ok() && named.isEmpty()) ScreenSize.adopt(services, live);
        return new Placed<>(saved, value, bot);
    }

    /** What {@link #save} did with a place, and the bot's screen it was written against. */
    private record Placed<T>(Saved saved, T value, Size bot) {
        /** {@code " of the bot's 1280×720 screen"}. */
        String of() {
            return " of the bot's " + bot.width() + "×" + bot.height() + " screen";
        }
    }

    /**
     * {@code value} as the constant {@code name} of {@code set}: a new one, written after the set's class when the
     * bot has none yet, or the one already called that, moved. On the FX thread.
     *
     * @return what was done, or why nothing was
     */
    private static <T> Saved save(StudioServices services, ManagedSet<T> set, String name, Expr<? extends T> value) {
        PluginValues values = services.pluginValues();
        Member member = Member.of(name);
        if (set.contains(values, member)) {
            Optional<ValueContext> held = set.open(values, member);
            if (held.isEmpty() || set.read(held.get()).isEmpty()) {
                return Saved.refused(set.value().holder() + "." + name + " is written by hand, so it is left as it is.");
            }
            return held.get().set(value).map(Saved::refused).orElse(new Saved(true, "Moved"));
        }
        Optional<String> missing = values.create(set.value());
        if (missing.isPresent()) return Saved.refused(missing.get());
        return values.add(set.value(), member, value).map(Saved::refused).orElse(new Saved(true, "Saved"));
    }

    /** What {@link #save} did: {@code done} is the verb to report, or why nothing was. */
    private record Saved(boolean ok, String done) {
        static Saved refused(String why) {
            return new Saved(false, why);
        }
    }

    private static AgentReply reply(PictureEdits.Done done) {
        return done.ok() ? AgentReply.text(done.said()) : AgentReply.refused(done.said());
    }
}
