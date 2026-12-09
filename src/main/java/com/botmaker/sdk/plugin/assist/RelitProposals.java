// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ShadeFit;
import com.botmaker.sdk.internal.vision.BotScreen;
import com.botmaker.sdk.internal.vision.FeatureModel;
import com.botmaker.sdk.internal.vision.Features;
import com.botmaker.sdk.internal.vision.Features.Tokens;
import com.botmaker.sdk.internal.vision.Relit;
import com.botmaker.sdk.plugin.assist.LookTools.Scored;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.UnaryOperator;

/**
 * A relit shade proposed and learned (2026-12-09, spec {@code 2026-12-08-relit-shade-design.md}): on a screen whose
 * markers show, pictures expected near where they were cut that colour misses and the picture model finds tell that
 * the game re-lit the screen (Home's night). which_screen says so with the id {@code relit-<screen>}, and
 * {@code edit_map learn_shade} writes {@code Shade.relit(Screens.HOME)}, or adds the screen to the relit shade the bot
 * has. No state is asked: a relit shade changes no button's meaning.
 */
public final class RelitProposals {

    /** What a relit proposal's id starts with, {@code relit-home}. */
    static final String PREFIX = "relit-";
    /** The fewest pictures colour missed and the model found that tell a re-lit screen. */
    static final int LEAST_FOUND = 2;
    /** The most missed pictures the model is asked about on one look: each costs a run or more of it. */
    static final int MOST_TRIED = 8;
    /** How long which_screen waits for the model's first download. */
    static final long FETCH_WAIT_SECONDS = 60;

    private RelitProposals() {}

    /** A picture of the screen colour missed: its name, its file as cut, and where it should be on the frame. */
    record Missed(String picture, ImageTemplate template, Point near) {}

    /** The proposal id of the screen constant {@code screen}, {@code relit-home}. */
    static String id(String screen) {
        return PREFIX + screen.toLowerCase(Locale.ROOT);
    }

    /** The screen constant a relit proposal's {@code id} names, {@code HOME}; empty for any other id. */
    static Optional<String> screenOf(String id) {
        if (id == null) return Optional.empty();
        String typed = id.strip();
        if (!typed.toLowerCase(Locale.ROOT).startsWith(PREFIX) || typed.length() == PREFIX.length()) {
            return Optional.empty();
        }
        return Optional.of(typed.substring(PREFIX.length()).toUpperCase(Locale.ROOT));
    }

    /** The bot's relit shades, for 🗺 Screens. On the FX thread. */
    public static List<Shade> kept(StudioServices services) {
        return Frames.shades(services).stream().filter(s -> s.kind() == Shade.Kind.RELIT).toList();
    }

    /**
     * A relit shade as 🗺 Screens lists it, {@code relit on Home, Character}: each screen by the name {@code shown}
     * gives its constant.
     */
    public static String label(Shade shade, UnaryOperator<String> shown) {
        if (shade.screens().isEmpty()) return "relit on no screen";
        StringJoiner on = new StringJoiner(", ", "relit on ", "");
        for (Screen screen : shade.screens()) on.add(shown.apply(screen.toString()));
        return on.toString();
    }

    /** Whether a relit shade of {@code shades} names the screen constant {@code screen}. */
    static boolean named(List<Shade> shades, String screen) {
        Screen held = BotConstants.screen(screen);
        return shades.stream().anyMatch(s -> s.kind() == Shade.Kind.RELIT && s.screens().contains(held));
    }

    /**
     * {@code shades} with {@code screen} re-lit: added to the first relit shade, or a relit shade of it alone added at
     * the end; unchanged when one names it already.
     */
    static List<Shade> learned(List<Shade> shades, String screen) {
        if (named(shades, screen)) return shades;
        Screen held = BotConstants.screen(screen);
        List<Shade> all = new ArrayList<>(shades);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).kind() != Shade.Kind.RELIT) continue;
            List<Screen> screens = new ArrayList<>(all.get(i).screens());
            screens.add(held);
            all.set(i, Shade.relit(screens.toArray(Screen[]::new)));
            return all;
        }
        all.add(Shade.relit(held));
        return all;
    }

    /**
     * The sentence proposing {@code screen} re-lit when the model finds {@link #LEAST_FOUND} or more of {@code missed}
     * on {@code frame}; empty otherwise.
     */
    static Optional<String> said(String screen, List<Missed> missed, BufferedImage frame, Relit relit) {
        if (missed.size() < LEAST_FOUND) return Optional.empty();
        Tokens tokens = relit.frame(frame);
        List<String> found = new ArrayList<>();
        for (Missed each : missed) {
            relit.find(each.template(), tokens, frame, each.near())
                    .ifPresent(f -> found.add(each.picture() + " " + Frames.score(f.score())));
        }
        if (found.size() < LEAST_FOUND) return Optional.empty();
        return Optional.of(screen + " looks re-lit by the game (a night, a weather): " + found.size() + " of its "
                + "pictures colour missed are found by the picture model (" + String.join(", ", found) + "). "
                + "edit_map learn_shade fit " + id(screen) + " keeps it, no state asked: a run then looks for "
                + screen + "'s pictures by the model where colour misses them.");
    }

    /**
     * which_screen's line: blank unless the screen {@code frame} shows by its markers is named by no relit shade of
     * {@code shades} and the model finds enough of its pictures {@code scored} left under {@code needs}. Waits up to
     * {@link #FETCH_WAIT_SECONDS} for the model's first download, else says it is downloading. Off the FX thread.
     */
    static String seen(AgentContext context, Path resources, BufferedImage frame, List<Scored> scored, double needs,
                       Map<String, FrameCut> cuts, List<Shade> shades) {
        try {
            Optional<ScreenDesk.Here> here = MapTools.here(context, frame);
            String screen = here.map(ScreenDesk.Here::screen).orElse(null);
            // A popup over the screen hides its pictures: they miss for that, not for a new light.
            if (screen == null || here.get().popup() != null || named(shades, screen)) return "";
            ScreenGraph graph = FxCall.call(() -> ScreenBook.read(context.services()));
            MapScreen read = graph.screens().get(screen);
            if (read == null) return "";
            List<Missed> missed = missed(resources, frame, List.copyOf(ShadeFit.relitPictures(read)), scored, needs,
                    cuts);
            try {
                return proposed(screen, missed, frame);
            } finally {
                // Released after the look: an unreleased template is native memory.
                missed.forEach(m -> m.template().close());
            }
        } catch (RuntimeException | LinkageError unread) {
            // A map that does not read, Studio busy, a model that fails: nothing is proposed, the look goes on.
            return "";
        }
    }

    /** {@link #said} once the model is there, waiting for its first download; blank for none. */
    private static String proposed(String screen, List<Missed> missed, BufferedImage frame) {
        if (missed.size() < LEAST_FOUND) return "";
        if (!FeatureModel.ready()) {
            // A download that failed in this process is not started again on every look: GameReady says why.
            if (FeatureModel.fetchFailed()) return "";
            try {
                if (!FeatureModel.fetch().get(FETCH_WAIT_SECONDS, TimeUnit.SECONDS)) return "";
            } catch (TimeoutException downloading) {
                return missed.size() + " of " + screen + "'s pictures colour missed: the picture model is "
                        + "downloading to tell whether the game re-lit the screen; ask which_screen again soon.";
            } catch (ExecutionException failed) {
                return "";
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                return "";
            }
        }
        Optional<Features> model = FeatureModel.features();
        if (model.isEmpty()) return "";
        return said(screen, missed, frame, new Relit(model.get())).orElse("");
    }

    /**
     * The pictures of {@code pictures} cut at a known place that colour left under {@code needs} (or matched nowhere),
     * at most {@link #MOST_TRIED}, each with where it should be on {@code frame}.
     */
    private static List<Missed> missed(Path resources, BufferedImage frame, List<String> pictures, List<Scored> scored,
                                       double needs, Map<String, FrameCut> cuts) {
        List<Missed> missed = new ArrayList<>();
        for (String picture : pictures) {
            if (missed.size() >= MOST_TRIED) break;
            FrameCut cut = cuts.get(picture);
            if (cut == null || cut.place() == null) continue;
            boolean hit = scored.stream().anyMatch(s -> s.name().equals(picture) && s.match().confidence() >= needs);
            if (hit) continue;
            Path file = TemplateLibrary.fileForName(resources, picture);
            if (!file.toFile().isFile()) continue;
            // Cut from a frame of its own size, else of the bot's screen; at none known, as the frame is.
            Size cutFrom = cut.frame() != null ? cut.frame() : BotScreen.size().orElse(null);
            double x = cutFrom == null ? 1 : (double) frame.getWidth() / cutFrom.width();
            double y = cutFrom == null ? 1 : (double) frame.getHeight() / cutFrom.height();
            Point near = new Point((int) Math.round((cut.place().x() + cut.place().width() / 2.0) * x),
                    (int) Math.round((cut.place().y() + cut.place().height() / 2.0) * y));
            missed.add(new Missed(picture, cut.onto(new ImageTemplate(file.toString())), near));
        }
        return missed;
    }

    /**
     * Writes {@code screen} re-lit into {@code Sdk.shades()} and starts the model's download; said in a sentence
     * beginning {@link ScreenEdits#NOT_WRITTEN} when it was not. On the FX thread.
     */
    static String learn(StudioServices services, String screen, ButtonState meaning) {
        if (meaning != null) {
            return ScreenEdits.NOT_WRITTEN + "a relit shade changes no button's state: leave state out.";
        }
        if (!ScreenDesk.read(services).screens().containsKey(screen)) {
            return ScreenEdits.NOT_WRITTEN + "the map has no screen " + screen + "; which_screen names the fit.";
        }
        List<Shade> shades = Frames.shades(services);
        if (named(shades, screen)) return "Already learned: " + screen + " is re-lit by the game. Nothing was written.";
        Optional<String> unwritten = Frames.writeShades(services, learned(shades, screen));
        if (unwritten.isPresent()) return ScreenEdits.NOT_WRITTEN + unwritten.get();
        FeatureModel.fetch();
        return "Learned: the game re-lights " + screen + "; a run looks for its pictures by the picture model where "
                + "colour misses them, and the model (24 MB) is fetched into this PC's cache once.";
    }
}
