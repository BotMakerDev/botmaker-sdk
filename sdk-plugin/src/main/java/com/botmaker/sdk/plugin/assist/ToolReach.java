// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.plugin.types.ScreenTypes;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.Shades;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.internal.emulator.ReadableSource;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.input.Hands;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.FrameTree;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.RowShapes;
import com.botmaker.sdk.internal.screens.RunReach;
import com.botmaker.sdk.internal.screens.ShadeFit;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.InputTraits;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The assistant's reach: the frame the look tools read ({@link Frames#look}), each picture matched as a run matches
 * it at the project's confidence, and the {@link Hands} for where the game is. On an emulator, the app's tree too,
 * read once per frame as a run reads it, so the assistant finds an element where a run would.
 *
 * @param resources  the bot's resources, where its pictures are
 * @param confidence the score a run needs
 * @param readable   the target's tree, null for one that shows none (a game window)
 * @param trees      the tree read for the last frame an element was looked for on
 */
record ToolReach(AgentContext context, Path resources, double confidence, Hands hands, ReadableSource readable,
                 FrameTree trees) implements Reach {

    /** The picture model as a run holds it: one copy, its vectors kept per frame, for every tool. */
    private static final RunReach MODEL = new RunReach();

    /** The reach for {@code context}'s game; empty when no project is open. */
    static Optional<ToolReach> of(AgentContext context) {
        return Frames.resources(context).map(resources -> {
            // The bot's shades as a run hands them over: without them no screen is relit, and the picture model
            // never ran for a tool's walk or look (2026-12-09, Home's views by day).
            // A shade's screens come as references, read in the map only when a look first asks.
            ShadeFit.useIfChanged(new Shades(Frames.shades(context.services())), screen -> {
                String name = BotConstants.screenName(screen);
                if (name == null) return MapScreen.of(screen);
                return FxCall.call(() -> ScreenBook.read(context.services())).screens().get(name);
            });
            // Read once: the hands and the tree are the same target's.
            CaptureSource emulator = Frames.emulator(context);
            return new ToolReach(context, resources, Frames.confidence(context.services()),
                    ActTools.hands(context, emulator), Frames.readable(emulator).orElse(null), new FrameTree());
        });
    }

    /**
     * A reach that only matches the frames handed to it, for a view that watches: no tree is read and the emulator is
     * left as it shows. Nothing may call its {@link #look}, which holds the emulator at the bot's size.
     */
    static Optional<ToolReach> watching(AgentContext context) {
        return Frames.resources(context).map(resources -> new ToolReach(context, resources,
                Frames.confidence(context.services()), ActTools.hands(context, null), null, new FrameTree()));
    }

    @Override
    public Optional<BufferedImage> look() {
        return Frames.look(context);
    }

    /**
     * A parameter the map names, {@code Choices::app}, read from the bot's during-a-run values, the only ones that
     * reach a plugin; {@code null} when it has none.
     */
    @Override
    public Object valueOf(Params.Of<?, ?> parameter) {
        String named = ScreenTypes.referenceOf(parameter);
        if (named.isEmpty()) return Reach.super.valueOf(parameter);
        // Found by the host as the map writes it, then its during-a-run value by that expression.
        StudioServices services = context.services();
        return FxCall.call(() -> SdkExprs.reference(services, Params.Of.class, named)
                .flatMap(services.pluginValues()::runParameter)
                .map(RunParameter::value).orElse(null));
    }

    /**
     * The component as the bot's Java writes its accessor, {@code Shapes.RecentApp::name}. The last of the facts a
     * value carries rather than the map's Java: a tool also reads rows of a readout it has not written yet.
     */
    @Override
    public RowShapes.Component component(ShapeField.Accessor<?, ?> accessor) {
        return RowShapes.named(ScreenTypes.nameOf(accessor));
    }

    /** Never: only a run asks its user; a tool stops, saying where the ranking is set. */
    @Override
    public List<String> askOrder(String prompt, List<String> rows) {
        stop(prompt + " A run asks its user this; set the parameter's list in the Parameters window: " + rows + ".");
        return List.of();
    }

    /** Nothing: a tool changes no parameter of the bot's. */
    @Override
    public void keepOrder(Params.Of<?, ? extends List<String>> order, List<String> ranked) {
    }

    /** Never: a tool's look learns nothing the bot keeps. */
    @Override
    public void learnRows(Params.Of<?, ? extends List<String>> order, List<String> rows) {
    }

    /** Never: a tool reads the bot's Java and runs none of it. */
    @Override
    public boolean runsBotCode() {
        return false;
    }

    /** Read off the field as the bot's Java writes it. */
    @Override
    public Optional<String> onlyARunTypes(String screen, PartKey input) {
        return FxCall.call(() -> ScreenMapRead.shape(context.services())).screen(screen)
                .map(on -> on.parts().get(input)).flatMap(InputTraits::typedParameter);
    }

    @Override
    public boolean readsTrees() {
        return readable != null;
    }

    /** The area's whole content, from the bot's resources where survey_area saved it. */
    @Override
    public Optional<BufferedImage> content(Scrolling area) {
        if (!area.isMapped()) return Optional.empty();
        try {
            return Optional.ofNullable(ImageIO.read(resources.resolve(area.content()).toFile()));
        } catch (IOException | RuntimeException unread) {
            return Optional.empty();
        }
    }

    /** The area's views, from the bot's resources where survey_area saved them; a missing cell left out. */
    @Override
    public Map<AreaSurvey.View, BufferedImage> views(Scrolling area) {
        Map<AreaSurvey.View, BufferedImage> views = new LinkedHashMap<>();
        if (!area.isViewed()) return views;
        for (int c = 0; c < area.columns(); c++) {
            for (int r = 0; r < area.rows(); r++) {
                Path file = resources.resolve(area.viewFile(c, r));
                if (!Files.isRegularFile(file)) continue;
                try {
                    BufferedImage view = ImageIO.read(file.toFile());
                    if (view != null) views.put(new AreaSurvey.View(c, r), view);
                } catch (IOException | RuntimeException unread) {
                    // A picture that does not read is a view the walk cannot recognise.
                }
            }
        }
        return views;
    }

    /** The target's tree, read once per frame, after the frame was taken: as a run's reach reads it. */
    @Override
    public Optional<ElementMatch.Matcher> treeOn(BufferedImage frame) {
        return readable == null ? Optional.empty() : trees.on(frame, readable::tree);
    }

    /**
     * What only the bot's author can change (an element the tree finds twice, an element on a target with no tree):
     * the tool's call ends, answered with it ({@link ToolTiming#time}).
     */
    @Override
    public void stop(String why) {
        throw new Stopped(why);
    }

    /**
     * A tool's call stopped by what the bot says. Not an {@link IllegalStateException}: the catches for Studio being
     * busy must never take it for that.
     */
    static final class Stopped extends RuntimeException {
        Stopped(String why) {
            super(why);
        }

        /** The tool's answer: why, and that it may have acted before. */
        AgentReply reply() {
            return AgentReply.refused("Stopped: " + getMessage() + ". Only the bot's author can change that (🗺 "
                    + "Screens' ❄ Freeze names an element anew). The call may have acted before it stopped: look "
                    + "where the game is and read_map before going on.");
        }
    }

    /** The bot's picture {@code name}'s best place on {@code frame}, at any score. */
    MatchResult best(String name, BufferedImage frame) {
        return LookTools.best(context, resources, name, frame);
    }

    /** Whether {@code match} clears the score a run needs. */
    boolean clears(MatchResult match) {
        return match.isFound() && match.confidence() >= confidence;
    }

    @Override
    public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
        return findEach(List.of(picture), frame).getFirst();
    }

    /**
     * The bot's learned shade that the picture's file shows where it matched: the game's only, since the assistant's
     * hands are not followed as a run's presses are, so a hover shade under its cursor reads as the game's.
     */
    @Override
    public Optional<Shade> shade(ImageTemplate picture, Rect found, BufferedImage frame) {
        List<Shade> shades = Frames.shades(context.services());
        if (shades.isEmpty()) return Optional.empty();
        // Placed as the constant places it: a shift is told against that place.
        return Frames.picture(resources, picture.id()).map(name -> placed(name, picture))
                .flatMap(file -> ShadeFit.shown(file, found, frame, shades, Set.of(Shade.Cause.GAME)));
    }

    /**
     * Each of {@code pictures} looked for on one frame prepared once, side by side, as a run's {@code RunReach} looks
     * for every marker at each poll. Each was a match of its own, one after another, the frame copied and converted
     * for each: which screen Firestone showed, 22 markers, took 6 s (2026-10-16).
     */
    @Override
    public List<Optional<Rect>> findEach(List<ImageTemplate> pictures, BufferedImage frame) {
        return places(matched(pictures, frame, false));
    }

    @Override
    public List<Optional<Found>> findEachScored(List<ImageTemplate> pictures, BufferedImage frame) {
        return matched(pictures, frame, false);
    }

    @Override
    public List<Optional<Rect>> findEachNear(List<ImageTemplate> pictures, BufferedImage frame) {
        return places(matched(pictures, frame, true));
    }

    @Override
    public List<Boolean> mayShowEach(List<ImageTemplate> pictures, BufferedImage frame) {
        return matched(pictures, frame, false, confidence - ABSENT_SLACK).stream().map(Optional::isPresent).toList();
    }

    private static List<Optional<Rect>> places(List<Optional<Found>> found) {
        return found.stream().map(at -> at.map(Found::place)).toList();
    }

    /** {@link #findEachScored}, each picture looked for within {@link #MARKER_MARGIN} of its place when {@code near}. */
    private List<Optional<Found>> matched(List<ImageTemplate> pictures, BufferedImage frame, boolean near) {
        return matched(pictures, frame, near, confidence);
    }

    /** {@link #matched}, a picture found when it scores {@code bar} or more. */
    private List<Optional<Found>> matched(List<ImageTemplate> pictures, BufferedImage frame, boolean near, double bar) {
        List<ImageTemplate> files = new ArrayList<>();
        try {
            for (ImageTemplate picture : pictures) {
                files.add(Frames.picture(resources, picture.id()).map(name -> placed(name, picture)).orElse(null));
            }
            List<ImageTemplate> known = files.stream().filter(Objects::nonNull).toList();
            List<MatchResult> bests = ToolTiming.timed(ToolTiming.Phase.MATCH, () -> near
                    ? ImageFinder.bestMatchesNear(known, MARKER_MARGIN, new StillSource(frame))
                    : ImageFinder.bestMatches(known, new StillSource(frame)));
            List<Optional<Found>> found = new ArrayList<>();
            int next = 0;
            for (ImageTemplate file : files) {
                MatchResult best = file == null ? null : bests.get(next++);
                found.add(best != null && best.isFound() && best.confidence() >= bar
                        ? Optional.of(new Found(best.rect(), best.confidence())) : Optional.empty());
            }
            byModel(pictures, files, frame, near, found);
            return found;
        } finally {
            // Released after the match: an unreleased template is native memory.
            files.stream().filter(Objects::nonNull).forEach(ImageTemplate::close);
        }
    }

    /**
     * Each of {@code pictures} a relit screen shows (Home, re-lit by the game's night) found by the picture model, its
     * place in {@code found} the model's; colour's kept only where the model misses (2026-12-09, the user's call: a
     * tool maps such a screen by the model, not as a fallback). Every other picture stays colour's.
     */
    private static void byModel(List<ImageTemplate> pictures, List<ImageTemplate> files, BufferedImage frame,
                                boolean near, List<Optional<Found>> found) {
        List<Integer> relit = new ArrayList<>();
        for (int i = 0; i < pictures.size(); i++) if (ShadeFit.relit(pictures.get(i))) relit.add(i);
        if (relit.isEmpty()) return;
        List<Optional<Found>> seen = MODEL.relitEach(relit.stream().map(pictures::get).toList(), frame);
        for (int k = 0; k < relit.size(); k++) {
            Optional<Found> at = seen.get(k);
            // Looked for near its place, as colour was: a look-alike elsewhere does not replace it.
            if (at.isPresent() && (!near || nearPlace(files.get(relit.get(k)), at.get().place(), frame))) {
                found.set(relit.get(k), at);
            }
        }
    }

    /**
     * Whether {@code at}'s middle lies within {@link #MARKER_MARGIN} of where {@code file} was cut, both scaled from the
     * frame it was cut from to {@code frame}; true when its place is unknown, as colour then looks everywhere.
     */
    static boolean nearPlace(ImageTemplate file, Rect at, BufferedImage frame) {
        if (file == null || file.place() == null) return true;
        Rect place = file.place();
        double sx = file.frame() == null ? 1 : frame.getWidth() / (double) file.frame().width();
        double sy = file.frame() == null ? 1 : frame.getHeight() / (double) file.frame().height();
        Point middle = at.center();
        return middle.x() >= (place.x() - MARKER_MARGIN) * sx
                && middle.x() <= (place.x() + place.width() + MARKER_MARGIN) * sx
                && middle.y() >= (place.y() - MARKER_MARGIN) * sy
                && middle.y() <= (place.y() + place.height() + MARKER_MARGIN) * sy;
    }

    @Override
    public List<Optional<Found>> relitEach(List<ImageTemplate> pictures, BufferedImage frame) {
        return MODEL.relitEach(pictures, frame);
    }

    @Override
    public Optional<AreaSurvey.View> relitView(ImageTemplate of, BufferedImage frame, Rect box,
                                               Map<AreaSurvey.View, BufferedImage> views) {
        return MODEL.relitView(of, frame, box, views);
    }

    @Override
    public List<Rect> findAll(ImageTemplate picture, BufferedImage frame) {
        return findAllScored(picture, frame).stream().map(Found::place).toList();
    }

    @Override
    public List<Found> findAllScored(ImageTemplate picture, BufferedImage frame) {
        return Frames.picture(resources, picture.id()).map(name -> all(placed(name, picture), frame)).orElse(List.of());
    }

    /** Every place the bot's picture {@code name} clears the score a run needs on {@code frame}, in no order. */
    List<Rect> findAll(String name, BufferedImage frame) {
        return all(new ImageTemplate(TemplateLibrary.fileForName(resources, name).toString())
                .frames(Frames.frames(context, name)), frame).stream().map(Found::place).toList();
    }

    /** {@code file}'s places on {@code frame}, each with its score; it is released after the match. */
    private List<Found> all(ImageTemplate file, BufferedImage frame) {
        try (file) {
            return ToolTiming.timed(ToolTiming.Phase.MATCH, () -> ImageFinder.allMatches(file,
                    new StillSource(frame), confidence)).stream()
                    .map(match -> new Found(match.rect(), match.confidence())).toList();
        }
    }

    /** Looked for only in {@code area}, scaled to the frame as the picture is: its place there, with no margin. */
    @Override
    public Optional<Rect> findWithin(ImageTemplate picture, Rect area, BufferedImage frame) {
        return findWithinScored(picture, area, frame).map(Found::place);
    }

    @Override
    public Optional<Found> findWithinScored(ImageTemplate picture, Rect area, BufferedImage frame) {
        if (ShadeFit.relit(picture)) {
            Optional<Found> byModel = MODEL.relitWithin(picture, area, frame);
            if (byModel.isPresent()) return byModel;
        }
        Optional<ImageTemplate> file = Frames.picture(resources, picture.id()).map(name -> placed(name, picture.at(area)));
        if (file.isEmpty()) return Optional.empty();
        try {
            MatchResult best = ToolTiming.timed(ToolTiming.Phase.MATCH,
                    () -> ImageFinder.bestMatchesNear(List.of(file.get()), 0, new StillSource(frame))).getFirst();
            return clears(best) ? Optional.of(new Found(best.rect(), best.confidence())) : Optional.empty();
        } finally {
            file.get().close();
        }
    }

    /**
     * The bot's picture file {@code name}, with the place, the frame size and the frames {@code picture}'s constant
     * gives it.
     */
    private ImageTemplate placed(String name, ImageTemplate picture) {
        return FrameCut.of(picture).onto(new ImageTemplate(TemplateLibrary.fileForName(resources, name).toString()));
    }

    @Override
    public void press(Point at, Gesture gesture, Duration hold) {
        hands.press(at.x(), at.y(), gesture, (hold == null ? Button.HOLD_TIME : hold).toMillis());
    }

    @Override
    public void keys(Combo combo) {
        hands.keys(combo);
    }

    /** Android's Back on the emulator the tools reach; none elsewhere. */
    @Override
    public boolean systemBack() {
        if (!(readable instanceof EmulatorSource device)) return false;
        device.back();
        return true;
    }

    @Override
    public boolean hasSystemBack() {
        return readable instanceof EmulatorSource;
    }

    @Override
    public String inFront() {
        return readable instanceof EmulatorSource device ? device.focusedPackage() : "";
    }

    @Override
    public void type(String text, boolean clears, boolean submits) {
        hands.type(text, clears, submits);
    }

    @Override
    public void scroll(Point at, int notches) {
        hands.scroll(at.x(), at.y(), notches);
    }

    @Override
    public void drag(Point from, Point to, Duration time) {
        hands.drag(from.x(), from.y(), to.x(), to.y(), time.toMillis());
    }

    @Override
    public boolean dragHeld(Point from, Point to) {
        return hands.dragHeld(from.x(), from.y(), to.x(), to.y());
    }

    @Override
    public boolean wheels() {
        return hands != null && hands.wheels();
    }

    @Override
    public long nowMs() {
        return System.nanoTime() / 1_000_000;
    }

    @Override
    public void pause(long ms) {
        try {
            Thread.sleep(Math.max(0, ms));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
