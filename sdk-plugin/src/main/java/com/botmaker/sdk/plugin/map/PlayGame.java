// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.text.Text;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.capture.Window;
import com.botmaker.sdk.internal.input.Hands;
import com.botmaker.sdk.internal.ocr.OcrEngine;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.plugin.assist.PlayKeeps;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Keep;
import com.botmaker.sdk.plugin.assist.PlayKeeps.Kept;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.TemplateUses;
import com.botmaker.sdk.plugin.screen.CaptureValue;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/**
 * The game and the map as {@link PlayBoard} plays them; a test gives its own. What reads or presses the game is called
 * off the FX thread, what reads or writes the map on it.
 */
interface PlayGame {

    /**
     * A button of a screen on its picture: its {@code box}, and its {@code field}, null for one a press writes nothing
     * of: the screen's way back, and a group's button, which leads the same way on every screen of the group. Its
     * {@code picture} finds it again once the screen was scrolled.
     */
    record Place(Rect box, String field, ImageTemplate picture) {

        Place at(Rect box) {
            return new Place(box, field, picture);
        }
    }

    /** Why the game cannot be played now, for the user; empty when it can. Off the FX thread: it finds the game. */
    Optional<String> refusal();

    /** Whether a run of the bot has the game. */
    boolean botRuns();

    /** The game now; empty when it shows nothing, its window closed. */
    Optional<BufferedImage> look();

    /** Sends {@code act} to the game, a press with the user's own pointer when {@code mouse}. */
    void send(PlayAct act, boolean mouse);

    /** Whether a click goes to the game's window, which it may ignore where the user's own pointer would work. */
    boolean mouseMayHelp();

    /** The screen of the map {@code frame} shows and the windows over it. */
    Shown shown(BufferedImage frame);

    Optional<FrameTitle.Title> title(BufferedImage frame);

    /** The words {@code part} reads, one by one. */
    List<TextResult> words(BufferedImage part);

    ScreenGraph map();

    /** The buttons of {@code constant} whose place on its picture is known. */
    List<Place> places(ScreenGraph map, String constant);

    /** Where each of {@code places} is on {@code frame} of their screen scrolled; one out of sight is left out. */
    List<Place> placed(List<Place> places, BufferedImage frame);

    /** The names the bot's pictures have already. */
    Set<String> taken();

    Kept keep(String label, Keep keep);

    /** Takes the step {@code label} back when it is the last one made; why not otherwise. */
    Optional<String> undo(String label);

    /** Marks every input of {@code constant} as cut, and says so. */
    String allCut(String constant);

    /** {@link #places(ScreenGraph, String)}, {@code cuts} where each picture was cut; one with no place is left out. */
    static List<Place> places(ScreenGraph map, String constant, Map<String, FrameCut> cuts) {
        MapScreen screen = map.screens().get(constant);
        if (screen == null) return List.of();
        List<Place> places = new ArrayList<>();
        screen.allInputs().forEach((key, input) -> place(input, key instanceof PartKey.Own own ? own.field() : null,
                cuts).ifPresent(places::add));
        place(screen.back(), null, cuts).ifPresent(places::add);
        return List.copyOf(places);
    }

    private static Optional<Place> place(Input input, String field, Map<String, FrameCut> cuts) {
        return input instanceof Button button && button.picture() != null
                ? Optional.ofNullable(cuts.get(button.picture().id()))
                .map(FrameCut::place)
                .map(box -> new Place(box, field, button.picture())) : Optional.empty();
    }

    /** The game {@code services}' project looks at. On the FX thread, where the capture source is read. */
    static PlayGame of(StudioServices services) {
        return new Project(services, new PanelContext(services, CaptureValue.current(services)));
    }

    /** The project's game and its bot's map. */
    final class Project implements PlayGame {

        private final StudioServices services;
        /** Where the game is looked at, its window found once by {@link #refusal}. */
        private volatile PanelContext context;
        /** Its pictures, found once with it: finding it on each look asks the FX thread, ~40 ms a picture. */
        private volatile Supplier<Optional<BufferedImage>> pictures = Optional::empty;
        private final PlayKeeps keeps;

        private Project(StudioServices services, PanelContext context) {
            this.services = services;
            this.context = context;
            keeps = new PlayKeeps(context);
        }

        @Override
        public Optional<String> refusal() {
            if (botRuns()) return Optional.of("The bot is running: stop it, then play.");
            context = context.found();
            pictures = ScreenDesk.feed(context);
            return switch (ScreenDesk.hands(context)) {
                case Hands.InSession ignored -> Optional.empty();
                case Hands.OnEmulator ignored -> Optional.of("Only a game in a window can be played here so far. For a "
                        + "phone or an emulator, use ❄ Freeze and ✂ Cut.");
                case Hands.OnDesktop ignored when context.window().isEmpty() -> Optional.of("Pick the game's window as "
                        + "what the bot watches first, and open the game: a click on the whole desktop could land on "
                        + "another window.");
                default -> Optional.empty();
            };
        }

        @Override
        public boolean botRuns() {
            return services.runs().isRunning();
        }

        @Override
        public Optional<BufferedImage> look() {
            return pictures.get();
        }

        @Override
        public void send(PlayAct act, boolean mouse) {
            Optional<Window> window = context.window();
            Hands hands = ScreenDesk.hands(context);
            if (hands instanceof Hands.OnDesktop && window.isPresent()) {
                // A key and text always go to the window itself.
                if (mouse && (act instanceof PlayAct.Pressing || act instanceof PlayAct.Sliding)) window.get().focus();
                else hands = new Hands.InWindow(window.get());
            }
            act.on(hands);
        }

        @Override
        public boolean mouseMayHelp() {
            return context.window().isPresent() && ScreenDesk.hands(context) instanceof Hands.OnDesktop;
        }

        @Override
        public Shown shown(BufferedImage frame) {
            return ScreenDesk.shown(context, frame);
        }

        @Override
        public Optional<FrameTitle.Title> title(BufferedImage frame) {
            return read(() -> FrameTitle.find(frame)).orElse(Optional.empty());
        }

        @Override
        public List<TextResult> words(BufferedImage part) {
            return read(() -> OcrEngine.recognize(part,
                    Text.DEFAULT_OPTIONS.level(TextResult.Level.WORD))).orElse(List.of());
        }

        /** {@code reading} on the one thread that keeps a word reader; empty when it failed: a name is only offered. */
        private static <T> Optional<T> read(Callable<T> reading) {
            Future<T> read = CutForm.WORDS.submit(reading);
            try {
                return Optional.ofNullable(read.get());
            } catch (InterruptedException stopped) {
                read.cancel(false);
                Thread.currentThread().interrupt();
                return Optional.empty();
            } catch (ExecutionException unread) {
                return Optional.empty();
            }
        }

        @Override
        public ScreenGraph map() {
            return ScreenMapRead.orEmpty(services);
        }

        @Override
        public List<Place> places(ScreenGraph map, String constant) {
            if (services.pluginValues() == null || !map.screens().containsKey(constant)) return List.of();
            return PlayGame.places(map, constant, TemplateUses.cuts(services.pluginValues(), map.shownPictures(constant)));
        }

        @Override
        public List<Place> placed(List<Place> places, BufferedImage frame) {
            return places.stream().flatMap(place -> ScreenDesk.find(context, place.picture(), frame).map(place::at)
                    .stream()).toList();
        }

        @Override
        public Set<String> taken() {
            return keeps.taken();
        }

        @Override
        public Kept keep(String label, Keep keep) {
            return keeps.keep(label, keep);
        }

        @Override
        public Optional<String> undo(String label) {
            History history = services.history();
            if (!history.canUndo() || !label.equals(history.undoLabel())) {
                return Optional.of("The bot was changed since. ⋯ ▸ Undo takes back the last change first.");
            }
            history.undo();
            keeps.undone();
            return Optional.empty();
        }

        @Override
        public String allCut(String constant) {
            return ScreenEdits.setAllCut(services, constant);
        }
    }
}
