// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.pictures.InputExprs;
import com.botmaker.sdk.plugin.assist.BoardCuts.As;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.screen.CutShape;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * What one press of a game played by hand writes on the map: the button cut, where it leads, the new screen with its
 * marker and its shot. One step of Studio's history, so one undo takes it back. One of these serves one playing.
 */
public final class PlayKeeps {

    /** Where the press led. */
    public sealed interface Led {
    }

    /**
     * To a screen the map has not, {@code marker} the part of the picture after the press that tells it;
     * {@code overlay} when it is a window over the screen before, which opens by itself when no button was pressed.
     */
    public record ToNew(String name, Rect marker, boolean overlay) implements Led {
    }

    /** To the screen {@code constant} of the map. */
    public record ToKnown(String constant) implements Led {
    }

    /** Back to the screen before. */
    public record Back() implements Led {
    }

    /** Back too, on a window that has its way back already: the button only leaves it. */
    public record Leaves() implements Led {
    }

    /** Nowhere: the button was tried and opens nothing. */
    public record Nowhere() implements Led {
    }

    /** Not pressed at all, and never to be: a button that spends, for the reason {@code why}. */
    public record Unpressed(String why) implements Led {
    }

    /** The button pressed: a field the map has, or one to cut at {@code box} and call {@code name}. */
    public sealed interface Pressed {
    }

    public record Mapped(String field) implements Pressed {
    }

    /** @param held how long the button is held when pressed; null for a click */
    public record ToCut(String name, Rect box, Duration held) implements Pressed {
    }

    /** No button: keys, which only a way back is written with. */
    public record ByKeys(Combo keys) implements Pressed {
    }

    /**
     * One press to keep.
     *
     * @param from    the screen it was made on; null before the map's first screen
     * @param pressed the button; null when the screen came on its own
     * @param before  the picture before it, the button is cut from
     * @param after   the picture after it, a new screen's shot and marker
     */
    public record Keep(String from, Pressed pressed, Led led, BufferedImage before, BufferedImage after) {
    }

    /** How a keep ended. */
    public enum Ending {
        WRITTEN,
        REFUSED,
        /** The new screen's marker shows on another screen's shot too: another part of the picture must tell it. */
        MARKER_ELSEWHERE
    }

    /** What was written, or why nothing was; {@code screen} the constant of the screen made, null for none. */
    public record Kept(String said, Ending ending, String screen) {

        public boolean refused() {
            return ending != Ending.WRITTEN;
        }
    }

    /** A step refused, which ends the keep: what was written of it so far is taken back. */
    private static final class Refused extends RuntimeException {
        private final Ending ending;

        Refused(String why) {
            this(why, Ending.REFUSED);
        }

        Refused(String why, Ending ending) {
            super(why, null, false, false);
            this.ending = ending;
        }
    }

    private final AgentContext context;
    /** The pictures each keep that stands made, the last one first. */
    private final Deque<Set<String>> made = new ArrayDeque<>();
    /**
     * The pictures of keeps taken back. An undo takes the constants and leaves the files, which a redo needs; a new
     * keep of the same name cuts its picture in their place.
     */
    private final Set<String> left = new HashSet<>();

    public PlayKeeps(AgentContext context) {
        this.context = context;
    }

    /** The names a new picture cannot have: every picture's of the bot but those a keep taken back left. */
    public Set<String> taken() {
        Set<String> taken = new TreeSet<>(ScreenEdits.pictures(context.services()));
        taken.removeIf(this::isLeft);
        return taken;
    }

    /** The last keep that stands was undone. */
    public void undone() {
        if (!made.isEmpty()) left.addAll(made.pop());
    }

    /** Whether {@code picture} is a file a keep taken back left, and no redo brought its constant back. */
    private boolean isLeft(String picture) {
        return left.contains(picture) && !ScreenBook.exists(context.services(), picture);
    }

    /** Writes {@code keep} as one step named {@code label}. On the FX thread: only its writes join one step. */
    public Kept keep(String label, Keep keep) {
        Set<String> had = taken();
        Kept kept = write(label, keep);
        Set<String> cut = new HashSet<>(ScreenEdits.pictures(context.services()));
        cut.removeAll(had);
        if (kept.refused()) left.addAll(cut);
        else made.push(cut);
        return kept;
    }

    private Kept write(String label, Keep keep) {
        StudioServices services = context.services();
        String[] screen = new String[1];
        boolean[] wrote = new boolean[1];
        Ending[] ending = {Ending.REFUSED};
        Optional<String> failed = ScreenBook.step(services, label, () -> {
            try {
                screen[0] = write(keep, wrote);
                return Optional.empty();
            } catch (Refused refused) {
                ending[0] = refused.ending;
                return Optional.of(refused.getMessage());
            }
        });
        if (failed.isEmpty()) return new Kept(label + ".", Ending.WRITTEN, screen[0]);
        if (!wrote[0]) return new Kept(ScreenEdits.NOT_WRITTEN + failed.get(), ending[0], null);
        // Only the step just made is taken back, never one of the user's before it.
        if (services.history().canUndo() && label.equals(services.history().undoLabel())) {
            services.history().undo();
            return new Kept(ScreenEdits.NOT_WRITTEN + failed.get(), ending[0], null);
        }
        return new Kept(ScreenEdits.WRITTEN_IN_PART + failed.get(), ending[0], null);
    }

    /** The constant of the screen made, or null; {@code wrote} set once something is on the map. */
    private String write(Keep keep, boolean[] wrote) {
        StudioServices services = context.services();
        String field = switch (keep.pressed()) {
            case null -> null;
            case Mapped mapped -> mapped.field();
            case ByKeys ignored -> null;
            case ToCut cut -> {
                As as = switch (keep.led()) {
                    // A way back cut at once is no field, which a hold is written on.
                    case Back ignored when cut.held() == null -> new BoardCuts.Back();
                    case Unpressed unpressed -> new BoardCuts.Press(false, null, null, "never:" + unpressed.why());
                    default -> new BoardCuts.Press(false, null, null, null);
                };
                cut(keep.from(), cut.name(), cut.box(), as, keep.before());
                wrote[0] = true;
                String made = fieldOf(services, keep.from(), cut.name());
                if (cut.held() != null) {
                    check(ScreenEdits.setGesture(services, keep.from(), made, Gesture.HOLD, cut.held()));
                }
                yield made;
            }
        };
        switch (keep.led()) {
            case ToNew to -> {
                check(keep.from() == null ? ScreenEdits.newStartScreen(services, to.name())
                        : field == null && to.overlay() ? ScreenEdits.newWindow(services, to.name())
                        : field == null ? ScreenEdits.newScreenAfter(services, keep.from(), to.name())
                        : ScreenEdits.newScreen(services, keep.from(), to.name(), field, null));
                wrote[0] = true;
                String constant = ScreenBook.find(ScreenBook.read(services), to.name())
                        .orElseThrow(() -> new Refused(to.name() + " could not be read back from the map."));
                // Named after its screen, so two screens titled alike never want one picture.
                cut(constant, to.name() + " title", to.marker(), new BoardCuts.Marker(to.overlay()), keep.after());
                // A marker another screen shows too is put back as it was, here to none.
                if (!ScreenBook.read(services).screens().get(constant).hasMarker()) {
                    throw new Refused("the part that tells " + to.name() + " shows on another screen too.",
                            Ending.MARKER_ELSEWHERE);
                }
                ScreenDesk.keepShot(services, constant, keep.after());
                return constant;
            }
            case ToKnown to -> {
                // The screen first seen was taken for the game's loading screen: a button that leads there says it is none.
                if (field != null && ScreenMapRead.writtenRules(services).start().filter(to.constant()::equals)
                        .isPresent()) {
                    check(ScreenEdits.setStart(services, to.constant(), false));
                    wrote[0] = true;
                }
                check(field == null ? ScreenEdits.addWayOnItsOwn(services, to.constant(), keep.from())
                        : ScreenEdits.addWay(services, to.constant(), keep.from(), field));
            }
            case Back ignored -> {
                // A button clicked and cut just now was cut as the way back.
                if (keep.pressed() instanceof ByKeys by) {
                    check(ScreenEdits.useKeyAsBack(services, keep.from(), by.keys()));
                } else if (keep.pressed() instanceof Mapped || keep.pressed() instanceof ToCut cut
                        && cut.held() != null) check(ScreenEdits.useAsBack(services, keep.from(), field));
            }
            case Leaves ignored -> {
                // Keys are no button of it: there is nothing to write them on.
                if (field != null) {
                    check(ScreenEdits.editInput(services, keep.from(), field, InputExprs::leaving));
                }
            }
            case Nowhere ignored -> check(ScreenEdits.editInput(services, keep.from(), field, InputExprs::tried));
            case Unpressed ignored -> {
            }
        }
        return null;
    }

    private void cut(String screen, String name, Rect box, As as, BufferedImage frame) {
        String picture = TemplateLibrary.sanitizeName(name);
        if (isLeft(picture)) {
            try {
                TemplateLibrary.deleteTemplate(TemplateLibrary.fileForName(context.services().resourcesDir(), picture));
            } catch (IOException e) {
                throw new Refused("the picture " + picture + " taken back could not be replaced: " + e.getMessage());
            }
        }
        BoardCuts.Saved saved = BoardCuts.save(context, screen, List.of(),
                List.of(new BoardCuts.Cut(name, box, CutShape.RECT, List.of(), null, as)), frame, false);
        if (saved.anyRefused()) throw new Refused(saved.said());
    }

    /** The field of {@code screen} holding the picture just cut as {@code name}; null for a way back, which has none. */
    private static String fieldOf(StudioServices services, String screen, String name) {
        String id = TemplateLibrary.sanitizeName(name);
        ScreenGraph graph = ScreenBook.read(services);
        return graph.screen(screen).flatMap(on -> on.inputs().entrySet().stream()
                .filter(e -> e.getValue() instanceof Button b && b.picture() != null
                        && b.picture().id().equalsIgnoreCase(id))
                .map(Map.Entry::getKey).findFirst()).orElse(null);
    }

    private static void check(String said) {
        if (ScreenEdits.refused(said)) throw new Refused(said.replace(ScreenEdits.NOT_WRITTEN, ""));
    }
}
