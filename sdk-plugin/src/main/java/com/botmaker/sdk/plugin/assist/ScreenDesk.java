// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.internal.emulator.ReadableSource;
import com.botmaker.sdk.internal.input.Hands;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.session.PrivateSession;
import com.botmaker.shared.emulator.tree.UiTree;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What 🗺 Screens does with the map, by the very code the assistant's tools run: its ▶ Try is try_input, its Go here
 * go_to_screen, its ✂ Cut crop_pictures' note, so the window and the assistant cannot record an input two ways.
 */
public final class ScreenDesk {

    private ScreenDesk() {}

    /** The bot's map as its {@code Screens} class holds it. On the FX thread. */
    public static ScreenGraph read(StudioServices services) {
        return ScreenBook.read(services);
    }

    /** How far each screen got ({@code surveyed}, {@code built}), by constant; a screen not surveyed is left out. */
    public static Map<String, String> stages(ScreenGraph graph) {
        Map<String, String> stages = new LinkedHashMap<>();
        graph.screens().forEach((constant, screen) -> {
            if (screen.reached() != null) stages.put(constant, screen.reached().name().toLowerCase(Locale.ROOT));
        });
        return stages;
    }

    /** {@link #stages} off the bot's Java as written: each screen's {@code .reached(…)}. */
    public static Map<String, String> stages(MapShape map) {
        Map<String, String> stages = new LinkedHashMap<>();
        map.screens().forEach((constant, screen) -> screen.reached()
                .ifPresent(reached -> stages.put(constant, reached.name().toLowerCase(Locale.ROOT))));
        return stages;
    }

    /**
     * Tries {@code input} on {@code constant} as try_input does, and says what it recorded; {@code opens} is the name
     * the screen it opens shows, null to leave it to the picture's name. Off the FX thread: it acts on the game and
     * waits for it. Acting on the user's own desktop is allowed, since they pressed ▶ Try.
     */
    public static String tryInput(AgentContext context, String constant, Input input, String opens) {
        return tryInput(context, constant, input, new Trying(opens, null, null, true));
    }

    /**
     * How ▶ Try tries an input, as try_input's own settings: {@code opens} the name the screen it opens shows (null:
     * the picture's name), {@code match} the copy clicked from 1 in reading order (null: its best match; the button is
     * then repeated), {@code settleMs} the longest it is given to answer (null: try_input's), and whether the game
     * {@code stays} on the screen once it is finished, or is walked to the next screen to explore.
     */
    public record Trying(String opens, Integer match, Integer settleMs, boolean stays) {}

    /** How long try_input gives an input to answer when it is not told, and the longest it may be given. */
    public static final int SETTLE_MS = ActTools.SETTLE_MS;
    public static final int LONGEST_SETTLE_MS = ActTools.LONGEST_SETTLE_MS;

    /** Tries {@code input} on {@code constant} as try_input does, {@code how} it says. Off the FX thread. */
    public static String tryInput(AgentContext context, String constant, Input input, Trying how) {
        String opens = how.opens();
        if (input instanceof Custom) return "A custom input is the bot's own code: only a run of the bot runs it.";
        if (input instanceof Scrolling area && (area.members().isEmpty() || !area.scroll().moves())) {
            return "An area holding no unplaced button is scrolled by the scroll tool, or to its part by a run.";
        }
        Strip scrolled = input instanceof Strip strip ? strip
                : input instanceof Scrolling area ? MapScreen.held(area) : null;
        if (scrolled != null && scrolled.scroll() != null && scrolled.scroll().drag() != null) {
            return "try_input scrolls by the wheel only: what is dragged is scrolled by a run.";
        }
        // A tree is measured toward its end, as try_input scrolls over a node of it with negative notches.
        if (input instanceof Tree tree) return measureTree(context, constant, tree, false);
        String picture = switch (input) {
            // Words have no picture: try_input presses them by their field.
            case Button words when words.isWords() -> FxCall.call(() -> ScreenBook.read(context.services()))
                    .screen(constant).flatMap(on -> on.inputs().entrySet().stream()
                            .filter(e -> e.getValue().equals(words)).map(Map.Entry::getKey).findFirst())
                    .orElse(null);
            case Button button -> button.picture() == null ? null : button.picture().id();
            case TextField typed -> typed.picture() == null ? null : typed.picture().id();
            // Scrolled over a member that shows, wherever it was carried, as try_input scrolls one by its field.
            case Strip ignored -> scrolled.members().isEmpty() ? null : MapTools.shownMember(scrolled, context);
            case Scrolling ignored -> MapTools.shownMember(scrolled, context);
            case Tree ignored -> null;
            case Hotkey ignored -> null;
            case Custom ignored -> null;
        };
        Integer notches = scrolled != null && scrolled.scroll() != null ? scrolled.scroll().notches() : null;
        String key = input instanceof Hotkey hotkey && hotkey.combo() != null ? hotkey.combo().caps() : null;
        MapTools.Try asked = new MapTools.Try(constant, List.of(new MapTools.Step(picture, notches,
                key == null ? how.match() : null, key, opens, null, null, input.isInfo() ? true : null, null, null)),
                how.settleMs(), how.stays(), true);
        return text(MapTools.tryInput(asked, context));
    }

    /**
     * Measures {@code constant}'s {@code tree} as try_input does over one of its nodes that shows: the offsets of its
     * linked pairs in view, then its view moved once toward its start (left or above) or its end, and measured again.
     * Off the FX thread.
     */
    public static String measureTree(AgentContext context, String constant, Tree tree, boolean towardStart) {
        if (tree.members().isEmpty()) return ScreenEdits.NOT_WRITTEN + "the tree has no node to scroll over.";
        // The sign says which way only: a wheel tree turns by its own notches.
        MapTools.Try asked = new MapTools.Try(constant, List.of(new MapTools.Step(MapTools.shownNode(tree, context),
                towardStart ? 1 : -1, null, null, null, null, null, null, null, null)), null, true, true);
        return text(MapTools.tryInput(asked, context));
    }

    /**
     * Whether ▶ Try asks for the name of the screen {@code input} of {@code constant} may open: a hotkey names none,
     * and a picture whose name names no new screen ({@code close_x}, or a screen the map has) is refused without one.
     */
    public static boolean asksWhatItOpens(ScreenGraph graph, String constant, Input input) {
        return MapTools.asksWhatItOpens(graph, constant, input);
    }

    /**
     * Surveys {@code constant}'s scrolling area {@code field} (null: {@code list}) as survey_area does, the game on the
     * screen at the area's start, and says what it found: on the user's own desktop too, since they asked for it.
     * Off the FX thread.
     */
    public static String survey(AgentContext context, String constant, String field) {
        // By its constant, which the survey finds exactly: two screens may show one name.
        return text(AreaTools.survey(new AreaTools.Survey(constant, field, null, null, true), context));
    }

    /** Walks the game to {@code constant} as go_to_screen does, and says where it ended. Off the FX thread. */
    public static String goTo(AgentContext context, String constant) {
        return walk(context, constant).said();
    }

    /** What a walk said, and whether it arrived. */
    public record Walked(String said, boolean arrived) {}

    /** {@link #goTo}, saying whether the game got there. Off the FX thread. */
    public static Walked walk(AgentContext context, String constant) {
        AgentReply reply = MapTools.goToScreen(new MapTools.Goal(constant, true), context);
        String said = text(reply);
        return new Walked(said, !reply.isRefused() && !said.startsWith(MapTools.NOT_THERE));
    }

    /**
     * Notes the picture {@code picture}, just cut, on {@code constant}: one more of its markers (the first, for a
     * screen with none), or an input untried until tried. Says where; a set another screen's shot shows too is put back.
     */
    public static String noteCut(StudioServices services, String constant, String picture, boolean marker) {
        MapTools.Placing at;
        try {
            at = MapTools.placing(services, constant, marker, false);
        } catch (IllegalStateException busy) {
            return "Studio did not hand over the bot's Screens: " + busy.getMessage();
        }
        if (at.refusal() != null) return at.refusal();
        Optional<Markers> before = marker ? MapTools.markers(services, constant) : Optional.empty();
        String noted = MapTools.noteCut(services, at, picture, marker ? MapTools.Mark.ADD : null, false, false);
        return (noted + before.map(b -> MapTools.unique(services, constant, b)).orElse("")).strip();
    }

    /** What a frame shows a view that only watches: the screen its markers name (null for none) and its readouts' boxes. */
    public record Watched(String screen, Map<String, Rect> areas) {}

    /**
     * {@link #look} changing nothing, for a view that only watches (Explore): an emulator is captured as it shows, its
     * size and density not held at the bot's. Off the FX thread.
     */
    public static Optional<BufferedImage> watch(AgentContext context) {
        return Frames.watch(context);
    }

    /**
     * Which screen of {@code graph} {@code frame} shows and where its readouts read, for a view that only watches: no
     * tree is read (Android has one UiAutomation, which a run and its secret door need) and no shot is kept. Off the
     * FX thread.
     */
    public static Watched watched(AgentContext context, ScreenGraph graph, BufferedImage frame) {
        return MapTools.watched(context, graph, frame);
    }

    /**
     * What the game shows now, as the look tools read it and in their pixels: the private display, the emulator, else
     * the screen Studio watches. Lossless. Off the FX thread: it reads the game.
     */
    public static Optional<BufferedImage> look(AgentContext context) {
        return Frames.look(context);
    }

    /** Where {@link #look} reads, found once: each call reads a frame there. Blocking. */
    public static Supplier<Optional<BufferedImage>> feed(AgentContext context) {
        return Frames.feed(context);
    }

    /** The private display the look tools read, or null when they read this desktop or an emulator. Blocking. */
    public static PrivateSession session(AgentContext context) {
        return Frames.session(context);
    }

    /**
     * The tree of the app the look tools read, when their target gives one (an emulator); empty for a game window, or
     * when it could not be read. Off the FX thread: it reads the device.
     */
    public static Optional<UiTree> tree(AgentContext context) {
        return readable(context).flatMap(ReadableSource::tree);
    }

    /** Whether the look tools' target gives a tree at all: an emulator does, a game window does not. */
    public static boolean readsTree(AgentContext context) {
        return readable(context).isPresent();
    }

    /** The look tools' target's tree, read when asked; empty for a target that gives none. */
    static Optional<ReadableSource> readable(AgentContext context) {
        return Frames.readable(Frames.emulator(context));
    }

    /**
     * The screen {@code frame} shows and the windows over it, as which_screen reads them first; none of the map with no
     * map. Off the FX thread.
     */
    public static Shown shown(AgentContext context, BufferedImage frame) {
        return MapTools.shown(context, frame);
    }

    /** The hands for where {@link #look} reads: the click, key and scroll tools' own. */
    public static Hands hands(AgentContext context) {
        return ActTools.hands(context);
    }

    /** The screen {@code typed} names, by its constant or its name; empty when the map has none. */
    public static Optional<String> find(ScreenGraph graph, String typed) {
        return ScreenBook.find(graph, typed);
    }

    /** Where {@code picture} is on {@code frame}, as a run finds it; empty for nowhere. Off the FX thread. */
    public static Optional<Rect> find(AgentContext context, ImageTemplate picture, BufferedImage frame) {
        return ToolReach.of(context).flatMap(reach -> reach.find(picture, frame));
    }

    /**
     * Where each readout of {@code constant} reads on {@code frame}, by name: its area placed from its anchor as the
     * game shows it there, found as which_screen and a run find it ({@link MapTools#areasOn}); empty for no such
     * screen or no project. Off the FX thread: it matches each anchor.
     */
    public static Map<String, Rect> readoutAreas(AgentContext context, ScreenGraph graph, String constant,
                                                 BufferedImage frame) {
        MapScreen screen = constant == null ? null : graph.screens().get(constant);
        if (screen == null || screen.readouts().isEmpty() || frame == null) return Map.of();
        return ToolReach.of(context).map(reach -> MapTools.areasOn(screen.readouts(), frame, reach::find))
                .orElse(Map.of());
    }

    /** Saves {@code frame} as {@code constant}'s shot, over the one it had. Off the FX thread: it writes a file. */
    public static void keepShot(StudioServices services, String constant, BufferedImage frame) {
        ScreenShots.save(services, constant, null, frame);
    }

    /** A reply's text, its pictures aside: what the window says of a tool it ran. */
    static String text(AgentReply reply) {
        return reply.parts().stream().filter(p -> p.kind() == AgentReply.Kind.TEXT).map(AgentReply.Part::text)
                .collect(Collectors.joining("\n")).strip();
    }
}
