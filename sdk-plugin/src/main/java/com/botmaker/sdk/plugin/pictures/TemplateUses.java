// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.vision.TemplateNames;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A picture as the bot's Java names it — the constant {@code Pictures.ORE} in the open set
 * {@code @SdkValue(SdkValue.Id.PICTURES)} — and the four changes the picture library makes to it.
 *
 * <h2>The host changes the Java, by binding; this class says which constant</h2>
 *
 * <p>A picture's uses are what javac resolves to its constant — not tokens found by text, which miss a static
 * import, a class the user renamed, and the declaration itself —
 * ({@link PluginValues#uses}), and a rename, repoint or remove is the host's, compiled as the whole bot before
 * it lands. What stays here is the mapping from a file name to a constant ({@link TemplateNames#constantFor})
 * and the order of steps.
 *
 * <p><b>A path literal the user wrote in their own code is theirs</b>: nothing matches it any more. A
 * picture whose name predates the constant rule has no constant, so it has no uses to find — and every
 * picture captured or imported since is {@linkplain #declare declared} as one.
 */
public final class TemplateUses {

    /** The open set the pictures are: {@code Pictures.java}. */
    static final ManagedSet<ImageTemplate> SET = ManagedSet.of(SdkValues.PICTURES);
    /** A picture's file, its constructor's one argument: {@code new ImageTemplate("images/ore.png")}. */
    private static final Ref.Of1<String, ImageTemplate> NAMED = ImageTemplate::new;
    private static final String SCREENS_FILE = "Screens.java";

    private TemplateUses() {}

    /**
     * Everything found for one template. Empty means it can be deleted with nothing to fix.
     *
     * <p>The {@link PluginValues.Use}s inside are the host's own record, passed through rather than re-wrapped:
     * a file and a line are not this plugin's vocabulary.
     *
     * @param kept why a screen cannot let the picture go, for the user to change by hand; empty when none said
     */
    public record Scan(String baseName, List<PluginValues.Use> uses, Optional<String> kept) {

        public Scan(String baseName, List<PluginValues.Use> uses) {
            this(baseName, uses, Optional.empty());
        }

        public boolean isEmpty() {
            return uses.isEmpty();
        }

        /** How many distinct files use it — what a refusal message leads with. */
        public int fileCount() {
            return (int) uses.stream().map(PluginValues.Use::file).distinct().count();
        }

        /** "3 uses in 2 files" — the phrase both the delete refusal and the rename report open with. */
        public String describe() {
            return uses.size() + (uses.size() == 1 ? " use" : " uses")
                    + " in " + fileCount() + (fileCount() == 1 ? " file" : " files");
        }
    }

    /** Every use of the template called {@code baseName}'s constant; empty when it has none. */
    public static Scan find(PluginValues values, String baseName) {
        Member constant = declared(values, baseName);
        return new Scan(baseName, constant == null ? List.of() : List.copyOf(SET.uses(values, constant)));
    }

    /**
     * The uses that would stay if {@code baseName} were deleted, read only: none when its {@code Screens} alone use it
     * and would let it go ({@link #remove}), else every one {@link #find} gives. A way into a screen keeps a picture
     * used, as does a screen the map cannot rewrite, whose reason the scan carries. A use written by hand inside
     * {@code Screens.java} beside the map's own is not told from them here: the host refuses the delete for it. On the
     * FX thread.
     */
    public static Scan usesLeft(StudioServices services, String baseName) {
        Scan scan = find(services.pluginValues(), baseName);
        try {
            return leaving(services, scan).isEmpty() ? scan : new Scan(baseName, List.of());
        } catch (Kept kept) {
            return new Scan(baseName, scan.uses(), Optional.of(kept.getMessage()));
        }
    }

    /**
     * What {@link #remove} did: why nothing was removed, empty when it was, and the names the game shows of the screens
     * the picture was taken off, in the map's order.
     */
    public record Removed(Optional<String> refused, List<String> screens) {}

    /**
     * Removes {@code baseName}'s constant, as its file goes, after taking it out of the bot's {@code Screens} when only
     * they use it: a screen's marker, an input, a look of a button or of a screen, a lock or a way back goes with its
     * picture rather than keeping it (the user's call, 2026-10-15). One step of Studio's undo; refused, by the host
     * while anything else uses it, the bot is as it was. Nothing to do when it has no constant. On the FX thread.
     */
    public static Removed remove(StudioServices services, String baseName) {
        PluginValues values = services.pluginValues();
        List<Leaving> screens;
        try {
            screens = leaving(services, find(values, baseName)).orElse(List.of());
        } catch (Kept kept) {
            return new Removed(Optional.of(kept.getMessage()), List.of());
        }
        Optional<String> refused = Together.write(services, "Delete " + baseName, () -> {
            for (Leaving screen : screens) {
                Optional<String> kept = screen.fields().write();
                if (kept.isPresent()) return kept;
            }
            return forget(values, baseName);
        });
        return new Removed(refused, refused.isPresent() ? List.of() : screens.stream().map(Leaving::name).toList());
    }

    /** A screen as it lets go of a picture: the name the game shows, and its fields, queued and not written. */
    private record Leaving(String name, ScreenFields fields) {}

    /** A screen that cannot let go of a picture: the message is why. */
    private static final class Kept extends RuntimeException {
        Kept(String why) {
            super(why, null, false, false);
        }
    }

    /**
     * Each screen {@code scan}'s picture would be taken off, none written: empty when a use is not the map's to take,
     * no screen when nothing uses it.
     *
     * @throws Kept when a screen cannot be rewritten without it
     */
    private static Optional<List<Leaving>> leaving(StudioServices services, Scan scan) {
        if (scan.isEmpty()) return Optional.of(List.of());
        boolean mapOnly = scan.uses().stream().allMatch(use -> use.file().getFileName().toString()
                .equals(SCREENS_FILE));
        if (!mapOnly) return Optional.empty();
        PluginValues values = services.pluginValues();
        ScreenGraph graph = ScreenMapRead.of(values);
        List<Leaving> leaving = new ArrayList<>();
        for (Map.Entry<String, MapScreen> held : graph.screens().entrySet()) {
            String constant = held.getKey();
            // A screen written by hand may name it: leave the map alone.
            if (ScreenMapRead.setup(values, constant).isEmpty()) return Optional.empty();
            if (graph.enteredBy(constant, scan.baseName())) return Optional.empty();
            MapScreen without = ScreenGraph.without(held.getValue(), scan.baseName());
            if (without.equals(held.getValue())) continue;
            ScreenFields fields = new ScreenFields(values, constant);
            ScreenWrites.screen(services, fields, held.getValue(), without).ifPresent(why -> {
                throw new Kept(why);
            });
            leaving.add(new Leaving(held.getValue().name(), fields));
        }
        // Used in Screens.java and on no screen of the map: a use written by hand.
        return leaving.isEmpty() ? Optional.empty() : Optional.of(leaving);
    }

    /**
     * Declares {@code Pictures.<NAME>} for a picture that can have a constant and has none yet — what a
     * capture and an import do, so the canvas writes {@code Pictures.ORE} rather than the path.
     *
     * @return empty when it is declared now or cannot be; else the host's sentence
     */
    public static Optional<String> declare(PluginValues values, String baseName) {
        Member constant = constantFor(baseName);
        if (constant == null || SET.contains(values, constant)) return Optional.empty();
        return SET.add(values, constant, picture(baseName));
    }

    /**
     * Writes {@code Pictures.<NAME>} as cut at {@code cut} — {@code .at(Rect)}, and {@code .in(Size)} when its frame
     * is not the bot's screen size — declaring it when it has no constant yet. What a capture and a replacement do,
     * so where a picture came from is in the bot's Java. On the FX thread.
     *
     * @return empty when written or when the picture can have no constant; else the host's sentence
     */
    public static Optional<String> cut(StudioServices services, String baseName, FrameCut cut) {
        PluginValues values = services.pluginValues();
        Member constant = constantFor(baseName);
        if (constant == null) return Optional.empty();
        if (values == null) return Optional.of(PluginValues.NO_SOURCE_TREE);
        // The game version the map is made on goes with each picture cut on a reference device (2026-12-06).
        MappedOn.record(services);
        try {
            if (!SET.contains(values, constant)) {
                return values.add(SET.value(), constant, ScreenSize.cut(services, Expr.of(picture(baseName)), cut));
            }
            Optional<ValueContext> ctx = SET.open(values, constant);
            Optional<Expr<ImageTemplate>> written = ctx.map(c -> c.expression(ImageTemplate.class))
                    .filter(SdkExprs::built);
            if (written.isEmpty()) {
                return Optional.of("Pictures." + constant + " is written by hand; it was left as it is.");
            }
            // Its own path, which the user may have pointed elsewhere, and its tags: only where it was cut changes.
            return ctx.get().set(ScreenSize.cut(services, written.get(), cut));
        } catch (RuntimeException refused) {
            return Optional.of("Pictures." + constant + " was not rewritten: " + refused.getMessage());
        }
    }

    /** What {@link #rename} did, and the sentence that says why when it is not {@link State#DONE}. */
    public record Renamed(State state, String said) {

        /** How far a rename went. */
        public enum State {
            /** The constant has the new name and names the new file, which is the caller's to move. */
            DONE,
            /** The bot is as it was. */
            NOT_RENAMED,
            /** The constant and its uses have the new name, and it still names the old file: that one stays. */
            FILE_STAYED
        }

        static final Renamed DONE = new Renamed(State.DONE, "");

        static Renamed refused(String why) {
            return new Renamed(State.NOT_RENAMED, "Not renamed: " + why);
        }

        public boolean done() {
            return state == State.DONE;
        }
    }

    /**
     * Renames {@code oldName}'s constant and every use to {@code newName}'s, then points it at the new file.
     * Lossless — the same picture under a new name — so nothing is marked. A picture with no constant yet is
     * declared under the new name instead. A constant written by hand is left alone, name and all: its path cannot
     * follow.
     */
    public static Renamed rename(PluginValues values, String oldName, String newName) {
        Member from = declared(values, oldName);
        if (from == null) return declare(values, newName).map(Renamed::refused).orElse(Renamed.DONE);
        Member to = constantFor(newName);
        if (to == null) return Renamed.refused("\"" + newName + "\" cannot be a constant's name, so "
                + TemplateNames.CLASS_NAME + "." + from + " cannot follow it.");
        if (SET.open(values, from).flatMap(value -> at(value, newName)).isEmpty()) {
            return Renamed.refused(TemplateNames.CLASS_NAME + "." + from + " is written by hand, so it was left as it "
                    + "is: rename it in the Java.");
        }
        Optional<String> refused = SET.rename(values, from, to.name());
        if (refused.isPresent()) return Renamed.refused(refused.get());
        Optional<ValueContext> renamed = SET.open(values, to);
        Optional<Expr<ImageTemplate>> moved = renamed.flatMap(value -> at(value, newName));
        Optional<String> stayed = moved.isEmpty() ? Optional.of("its path could not be read again.")
                : renamed.get().set(moved.get());
        return stayed.map(why -> new Renamed(Renamed.State.FILE_STAYED, TemplateNames.CLASS_NAME + "." + from
                + " is " + TemplateNames.CLASS_NAME + "." + to + " now, but its file stayed " + oldName + ".png: " + why))
                .orElse(Renamed.DONE);
    }

    /**
     * {@code value}'s picture as written, only its path now {@code name}'s: where it was cut and its tags stay. Empty
     * when it is written by hand.
     */
    private static Optional<Expr<ImageTemplate>> at(ValueContext value, String name) {
        try {
            Expr<ImageTemplate> written = value.expression(ImageTemplate.class);
            return SdkExprs.built(written) ? Optional.of(written.made(NAMED, Expr.of(TemplateLibrary.pathForName(name))))
                    : Optional.empty();
        } catch (IllegalArgumentException | ClassCastException | Expr.Refused | Expr.Unreadable byHand) {
            return Optional.empty();
        }
    }

    /**
     * Points every use of each of {@code oldNames}' constants at {@code replacement}'s, declaring that one first when
     * it has none, in one step of Studio's undo: one refused leaves them all as they were. A guess — the bot now watches
     * for a different picture — so each function it touched is marked with {@link #repointNote}. Empty when done or when
     * there was nothing to point. On the FX thread.
     */
    public static Optional<String> repoint(StudioServices services, Collection<String> oldNames, String replacement) {
        PluginValues values = services.pluginValues();
        Map<String, Member> used = new LinkedHashMap<>();
        for (String name : oldNames) {
            Member from = declared(values, name);
            if (from != null && !SET.uses(values, from).isEmpty()) used.put(name, from);
        }
        if (used.isEmpty()) return Optional.empty();
        Member to = constantFor(replacement);
        if (to == null) return Optional.of("\"" + replacement + "\" has no constant to point "
                + TemplateNames.CLASS_NAME + "." + used.values().iterator().next() + "'s uses at.");
        return Together.write(services, "Point uses at " + replacement, () -> {
            // Once, before the uses: a write inside a together does not see the one before it.
            Optional<String> undeclared = declare(values, replacement);
            if (undeclared.isPresent()) return undeclared;
            for (Map.Entry<String, Member> from : used.entrySet()) {
                Optional<String> refused = SET.repoint(values, from.getValue(), to,
                        repointNote(from.getKey(), replacement));
                if (refused.isPresent()) return refused;
            }
            return Optional.empty();
        });
    }

    /**
     * Removes {@code baseName}'s constant, as its file goes. Refused by the host while anything uses it; empty
     * when it has none.
     */
    public static Optional<String> forget(PluginValues values, String baseName) {
        Member constant = declared(values, baseName);
        return constant == null ? Optional.empty() : SET.remove(values, constant);
    }

    /**
     * Every picture whose file is gone while its {@code Pictures} constant still names it, sorted: a file deleted in
     * a file manager or lost to a checkout left the constant, and its tags with it, behind.
     *
     * <p>Only a constant written as one of ours counts ({@code ORE = new ImageTemplate(".../ore.png")}): one the
     * user pointed at some other path is theirs, and nothing here answers for it.
     */
    public static List<String> missing(PluginValues values, Path resourcesDir) {
        Set<String> gone = new TreeSet<>();
        for (Member member : SET.members(values)) {
            String baseName = TemplateNames.baseNameFor(member.name());
            if (baseName == null || TemplateLibrary.exists(resourcesDir, baseName)) continue;
            String path = SET.read(values, member)
                    .map(ImageTemplate::filePath)
                    .orElse(null);
            if (TemplateNames.isPathFor(baseName, path)) gone.add(baseName);
        }
        return List.copyOf(gone);
    }

    /**
     * Where each picture was cut, by its name: what its constant's {@code .at} and {@code .in} say. Only a constant
     * written as one of ours counts, as in {@link #missing}; a picture with none is not in the map. On the FX thread.
     */
    public static Map<String, FrameCut> cuts(PluginValues values) {
        Map<String, FrameCut> cuts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Member member : SET.members(values)) {
            String baseName = TemplateNames.baseNameFor(member.name());
            if (baseName == null) continue;
            SET.read(values, member)
                    .filter(held -> TemplateNames.isPathFor(baseName, held.filePath()))
                    .ifPresent(held -> cuts.put(baseName, FrameCut.of(held)));
        }
        return cuts;
    }

    /**
     * Where each of {@code names} was cut, as {@link #cuts} says, opening only their constants: one screen's
     * pictures, never the bot's hundreds (2026-10-17). A name with no cut is left out. On the FX thread.
     */
    public static Map<String, FrameCut> cuts(PluginValues values, Collection<String> names) {
        Map<String, FrameCut> cuts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : names) cut(values, name).ifPresent(cut -> cuts.put(name, cut));
        return cuts;
    }

    /** Where {@code baseName} was cut, as {@link #cuts} says, opening its constant alone; empty when it says not. */
    public static Optional<FrameCut> cut(PluginValues values, String baseName) {
        // Any case, as cuts' names are.
        String name = baseName == null ? null : baseName.toLowerCase(Locale.ROOT);
        Member constant = name == null ? null : constantFor(name);
        if (constant == null) return Optional.empty();
        return SET.read(values, constant)
                .filter(held -> TemplateNames.isPathFor(name, held.filePath()))
                .map(FrameCut::of);
    }

    /** How many frames {@code baseName}'s file holds, as its constant says; 1 when it says not. On the FX thread. */
    public static int frames(PluginValues values, String baseName) {
        return values == null ? 1 : cut(values, baseName).map(FrameCut::frames).orElse(1);
    }

    /**
     * What a repointed block leaves the user to check.
     *
     * <p>Named rather than inlined because both places that repoint — deleting a template that is in use, and
     * repairing one whose file has gone — owe the same sentence: the blocks compile and run, and they are now
     * looking for a different picture.
     */
    public static String repointNote(String oldName, String replacement) {
        return "this looked for the template \"" + oldName + "\", which is gone — it now looks for \""
                + replacement + "\", which may not be what it should be watching for.";
    }

    /** {@code baseName}'s constant when the open set declares it, else null. */
    private static Member declared(PluginValues values, String baseName) {
        Member constant = constantFor(baseName);
        return constant != null && SET.contains(values, constant) ? constant : null;
    }

    /** The {@code Pictures} constant {@code baseName} is declared as, or null when it can have none. */
    private static Member constantFor(String baseName) {
        String constant = TemplateNames.constantFor(baseName);
        return constant == null ? null : Member.of(constant);
    }

    /** {@code baseName}'s picture by its path alone: no cut and no tag, which are calls of its constant. */
    private static ImageTemplate picture(String baseName) {
        return new ImageTemplate(TemplateLibrary.pathForName(baseName));
    }
}
