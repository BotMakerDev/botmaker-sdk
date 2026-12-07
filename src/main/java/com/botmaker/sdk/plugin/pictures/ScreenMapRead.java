// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.shared.Diag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The bot's map read out of its {@code Screens} class: the one read the assistant's tools, 🗺 Screens, the
 * {@code Navigate} screen picker, the {@code Screens} constant view and Manage Pictures' screen groups all make. Here,
 * not in {@code assist}, so the picker and the pictures window read it without naming the assistant's code.
 *
 * <p>Each screen is a class of the set ({@code PluginValues.groups}): its setup is the class's member
 * ({@code Member.of("MARKET")}), its inputs the fields ({@code Member.of("MARKET", "beerBuy")}), each read as a value.
 */
public final class ScreenMapRead {

    private static final String HOLDER = "Screens";
    private static final String SCREENS_FILE = HOLDER + ".java";

    private ScreenMapRead() {}

    /**
     * The map, in the order the bot declares its screens; a field the grammar cannot read is left out, and a setup
     * it cannot read is the screen's name alone. Throws when the class will not read at all: 🗺 Screens keeps its last
     * drawing then. On the FX thread.
     */
    public static ScreenGraph of(PluginValues values) {
        long start = System.nanoTime();
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        int inputs = 0;
        if (values != null) {
            for (String constant : values.groups(SdkValues.SCREEN_MAP)) {
                screens.put(constant, new MapScreen(setup(values, constant).orElse(Setup.named(constant)),
                        Map.of()));
            }
            for (Member member : values.members(SdkValues.SCREEN_MAP)) {
                MapScreen screen = member.grouped() ? screens.get(member.group()) : null;
                if (screen == null) continue;
                inputs++;
                Optional<ScreenPart> read = part(values, member);
                read.ifPresent(part -> screens.put(member.group(), switch (part) {
                    case Input input -> screens.get(member.group()).withInput(member.name(), input);
                    case Readout readout -> screens.get(member.group()).withReadout(member.name(), readout);
                    case Mark mark -> screens.get(member.group()).withMark(member.name(), mark);
                }));
                // What is done there is no part of what it shows, but a field of it all the same (2026-11-06).
                if (read.isEmpty()) {
                    action(values, member).ifPresent(action -> screens.put(member.group(),
                            screens.get(member.group()).withAction(member.name(), action)));
                }
            }
        }
        Map<String, MapGroup> groups = groups(values);
        // Each screen holds the parts of the groups its setup has, after its own, as a run's read folds them.
        screens.replaceAll((constant, screen) -> {
            MapScreen folded = screen;
            for (Group group : screen.setup().groups()) {
                String named = BotConstants.groupName(group);
                if (named != null && groups.containsKey(named)) folded = folded.withGroup(named, groups.get(named));
            }
            return folded;
        });
        Diag.log("map read: " + screens.size() + " screens, " + groups.size() + " groups, " + inputs + " inputs in "
                + (System.nanoTime() - start) / 1_000_000 + " ms on " + Thread.currentThread().getName() + ", for "
                + askedBy());
        return ScreenGraph.of(screens, groups);
    }

    /**
     * The bot's groups ({@code Groups.java}), by constant, in the order it declares them: each its setup and its parts
     * as the grammar reads them; a setup it cannot read is the constant's name alone.
     */
    private static Map<String, MapGroup> groups(PluginValues values) {
        Map<String, MapGroup> groups = new LinkedHashMap<>();
        if (values == null) return groups;
        Map<String, Map<String, Input>> inputs = new LinkedHashMap<>();
        Map<String, Map<String, Readout>> readouts = new LinkedHashMap<>();
        Map<String, Map<String, Mark>> marks = new LinkedHashMap<>();
        List<String> constants = values.groups(SdkValues.GROUPS);
        for (String constant : constants) {
            inputs.put(constant, new LinkedHashMap<>());
            readouts.put(constant, new LinkedHashMap<>());
            marks.put(constant, new LinkedHashMap<>());
        }
        for (Member member : values.members(SdkValues.GROUPS)) {
            if (!member.grouped() || !inputs.containsKey(member.group())) continue;
            values.open(SdkValues.GROUPS, member)
                    .flatMap(ctx -> ctx.value(Input.class).<ScreenPart>map(input -> input)
                            .or(() -> ctx.value(Readout.class)).or(() -> ctx.value(Mark.class)))
                    .ifPresent(part -> {
                        switch (part) {
                            case Input input -> inputs.get(member.group()).put(member.name(), input);
                            case Readout readout -> readouts.get(member.group()).put(member.name(), readout);
                            case Mark mark -> marks.get(member.group()).put(member.name(), mark);
                        }
                    });
        }
        for (String constant : constants) {
            GroupSetup setup = values.open(SdkValues.GROUPS, Member.of(constant))
                    .flatMap(ctx -> ctx.value(GroupSetup.class)).orElse(GroupSetup.named(constant));
            groups.put(constant, new MapGroup(setup, inputs.get(constant), readouts.get(constant),
                    marks.get(constant)));
        }
        return groups;
    }

    /** The three frames that asked for a read, outside this class: which view or tool reads the map so often. */
    private static String askedBy() {
        return StackWalker.getInstance().walk(frames -> frames
                .filter(frame -> !frame.getClassName().equals(ScreenMapRead.class.getName()))
                .limit(3)
                .map(frame -> frame.getClassName().substring(frame.getClassName().lastIndexOf('.') + 1) + "."
                        + frame.getMethodName() + ":" + frame.getLineNumber())
                .collect(Collectors.joining(" < ")));
    }

    /** {@code constant}'s setup as the bot's class writes it; empty when there is none the grammar reads. */
    public static Optional<Setup> setup(PluginValues values, String constant) {
        return values.open(SdkValues.SCREEN_MAP, Member.of(constant)).flatMap(ctx -> ctx.value(Setup.class));
    }

    /** The input or the readout {@code member} holds; empty when there is none the grammar reads. */
    public static Optional<ScreenPart> part(PluginValues values, Member member) {
        return values.open(SdkValues.SCREEN_MAP, member)
                .flatMap(ctx -> ctx.value(Input.class).<ScreenPart>map(input -> input)
                        .or(() -> ctx.value(Readout.class)).or(() -> ctx.value(Mark.class)));
    }

    /** The action {@code member} holds, {@code Do.press(…)} and its links; empty when there is none the grammar reads. */
    public static Optional<Do> action(PluginValues values, Member member) {
        return values.open(SdkValues.SCREEN_MAP, member).flatMap(ctx -> ctx.value(Do.class));
    }

    /**
     * Writes {@code action} as {@code constant}'s field {@code field}, which holds one already. Empty when written,
     * else why not. On the FX thread.
     */
    public static Optional<String> writeAction(PluginValues values, String constant, String field, Do action) {
        try {
            return values.open(SdkValues.SCREEN_MAP, Member.of(constant, field))
                    .map(ctx -> ctx.write(action))
                    .orElse(Optional.of(HOLDER + "." + constant + "." + field + " is written by hand, so it is left as"
                            + " it is."));
        } finally {
            forget();
        }
    }

    /**
     * Declares {@code action} as {@code constant}'s new field {@code field}, last in its class. {@link #write} never
     * does: an action is no part of what the screen shows, so its diff of parts passes it by (2026-11-29). Empty when
     * written, else why not. On the FX thread.
     */
    @SuppressWarnings("unchecked")
    public static Optional<String> addAction(PluginValues values, String constant, String field, Do action) {
        try {
            return values.add((ManagedValue<Object>) (ManagedValue<?>) SdkValues.SCREEN_MAP, Member.of(constant, field),
                    action);
        } finally {
            forget();
        }
    }

    /**
     * Writes what differs from {@code was} to {@code now} on {@code constant}'s class: each changed field written,
     * each new one added last, then its setup when it changed, then each field gone removed. In that order a setup
     * names only fields that are there: a new way back is added before the setup names it, and a field the old setup
     * named goes once it names it no more. Empty when written, else why not. On the FX thread.
     */
    public static Optional<String> write(PluginValues values, String constant, MapScreen was, MapScreen now) {
        try {
            // A group's parts are the group's fields, never the screen's: Groups.java holds them (2026-12-07). An edit
            // of one through a screen is refused rather than dropped unsaid.
            Optional<PartKey.OfGroup> part = Stream.of(was.groupParts().keySet(), now.groupParts().keySet())
                    .flatMap(Set::stream)
                    .filter(key -> !Objects.equals(was.groupParts().get(key), now.groupParts().get(key))).findFirst();
            if (part.isPresent()) {
                return Optional.of(part.get() + " is the group's, kept in Groups.java: edit the group, not "
                        + constant + ".");
            }
            return written(values, constant, was.own(), now.own());
        } finally {
            forget();
        }
    }

    private static Optional<String> written(PluginValues values, String constant, MapScreen was, MapScreen now) {
        // A look naming a field that goes, or is declared again as another kind, lets it go first: the host refuses to
        // remove a field still used, and the setup is written after the fields (2026-12-05).
        Setup unnamed = withoutLookInputs(constant, was, now);
        if (!unnamed.equals(was.setup())) {
            Optional<String> refused = values.open(SdkValues.SCREEN_MAP, Member.of(constant))
                    .map(ctx -> ctx.write(unnamed))
                    .orElse(Optional.of(HOLDER + "." + constant + "'s setup is written by hand, so it is left as it is."));
            if (refused.isPresent()) return refused;
            was = new MapScreen(unnamed, was.inputs(), was.readouts(), was.marks(), was.actions());
        }
        Optional<String> fields = writeFields(values, constant, was, now);
        if (fields.isPresent()) return fields;
        if (!now.setup().equals(was.setup())) {
            Optional<String> refused = values.open(SdkValues.SCREEN_MAP, Member.of(constant))
                    .map(ctx -> ctx.write(now.setup()))
                    .orElse(Optional.of(HOLDER + "." + constant + "'s setup is written by hand, so it is left as it is."));
            if (refused.isPresent()) return refused;
        }
        Map<String, ScreenPart> kept = now.parts();
        for (String field : was.parts().keySet()) {
            if (kept.containsKey(field)) continue;
            Optional<String> refused = values.remove(SdkValues.SCREEN_MAP, Member.of(constant, field));
            if (refused.isPresent()) return refused;
        }
        return Optional.empty();
    }

    /**
     * {@code was}'s setup, its looks naming none of its fields that {@code now} lacks or declares again as another kind:
     * a look names a field by reference ({@link BotConstants#input}), and {@code now}'s setup names it again once it
     * is declared anew.
     */
    private static Setup withoutLookInputs(String constant, MapScreen was, MapScreen now) {
        Map<String, ScreenPart> kept = now.parts();
        Set<String> going = was.inputs().entrySet().stream()
                .filter(e -> !(kept.get(e.getKey()) instanceof ScreenPart part)
                        || part.getClass() != e.getValue().getClass())
                .map(Map.Entry::getKey).collect(Collectors.toSet());
        Predicate<Input> named = input -> BotConstants.inputName(input) instanceof BotConstants.InputName name
                && name.screen().equals(constant) && going.contains(name.field());
        if (going.isEmpty() || was.setup().variants().stream().noneMatch(v -> v.inputs().stream().anyMatch(named))) {
            return was.setup();
        }
        return was.setup().variants(was.setup().variants().stream()
                .map(look -> look.inputs(look.inputs().stream().filter(named.negate()).toList())).toList());
    }

    /** Each field of {@code now} that {@code was} holds otherwise written, then each new one added. */
    private static Optional<String> writeFields(PluginValues values, String constant, MapScreen was, MapScreen now) {
        Map<String, ScreenPart> added = new LinkedHashMap<>();
        Map<String, ScreenPart> had = was.parts();
        for (Map.Entry<String, ScreenPart> e : now.parts().entrySet()) {
            ScreenPart before = had.get(e.getKey());
            if (before == null) {
                added.put(e.getKey(), e.getValue());
                continue;
            }
            if (before.equals(e.getValue())) continue;
            if (before.getClass() != e.getValue().getClass()) {
                // Another kind is another field type: a Button's field cannot hold the Strip a scroll over it made
                // (2026-10-30, Ubisoft Connect's library refused "(Strip) as Button"). Declared again, by its name,
                // at once: a later field refused would leave it removed.
                Optional<String> refused = values.remove(SdkValues.SCREEN_MAP, Member.of(constant, e.getKey()))
                        .or(() -> add(values, constant, Map.of(e.getKey(), e.getValue())));
                if (refused.isPresent()) return refused;
                continue;
            }
            Optional<String> refused = values.open(SdkValues.SCREEN_MAP, Member.of(constant, e.getKey()))
                    .map(ctx -> ctx.write(e.getValue()))
                    .orElse(Optional.of(HOLDER + "." + constant + "." + e.getKey() + " is written by hand, so it is "
                            + "left as it is."));
            if (refused.isPresent()) return refused;
        }
        return add(values, constant, added);
    }

    /** Declares each of {@code parts} in {@code constant}'s class, in order. Empty when written, else why not. */
    public static Optional<String> add(PluginValues values, String constant, Map<String, ? extends ScreenPart> parts) {
        try {
            for (Map.Entry<String, ? extends ScreenPart> e : parts.entrySet()) {
                Optional<String> refused = addField(values, Member.of(constant, e.getKey()), e.getValue());
                if (refused.isPresent()) return refused;
            }
            return Optional.empty();
        } finally {
            forget();
        }
    }

    /** {@code member = part;}: the set is of screens, its fields of inputs and readouts, which the host checks. */
    @SuppressWarnings("unchecked")
    private static Optional<String> addField(PluginValues values, Member member, ScreenPart part) {
        return values.add((ManagedValue<Object>) (ManagedValue<?>) SdkValues.SCREEN_MAP, member, part);
    }

    /**
     * {@link #of} the project's map, kept until the bot's code changes (2026-10-19): a read of fifty screens holds the
     * FX thread 300–900 ms, and the live feed asks once a second and every {@code Screens.java} card at each draw.
     * Every change Studio makes is a history step ({@link History#onChanged}); a write here and a {@code Screens.java}
     * changed on disk drop it too ({@link #forget}). A host whose history is {@link History#NONE} says nothing of
     * changes, so nothing is kept there. A class that will not read throws, the same failure each time until it changes.
     */
    public static ScreenGraph read(StudioServices services) {
        PluginValues values = services.pluginValues();
        History history = services.history();
        if (history == History.NONE) return of(values);
        Kept read = kept;
        if (read == null || read.values() != values || read.history() != history) {
            long seen = watch(history);
            // A step that left the map's files as they were, an edit to a body or an undo back to them, reads nothing
            // (2026-10-22): the files are hashed in a few milliseconds, the map read in up to a second.
            String stamp = stamp(services.projectDir());
            Kept before = last;
            read = stamp != null && before != null && before.values() == values && before.history() == history
                    && stamp.equals(before.stamp()) ? before : readKept(values, history, stamp);
            keep(seen, read);
        }
        if (read.failure() != null) throw read.failure();
        return read.graph();
    }

    private static Kept readKept(PluginValues values, History history, String stamp) {
        try {
            return new Kept(values, history, of(values), null, stamp);
        } catch (RuntimeException unreadable) {
            return new Kept(values, history, null, unreadable, stamp);
        }
    }

    /**
     * The bot's {@code Screens.java} under {@code project}'s sources, its main ones first (a test copy is not the one
     * the map is read from); null when the project has none or it cannot be looked through.
     */
    public static Path screensFile(Path project) {
        if (project == null) return null;
        Path sources = Files.isDirectory(project.resolve("src/main/java")) ? project.resolve("src/main/java")
                : project.resolve("src");
        if (!Files.isDirectory(sources)) return null;
        try (Stream<Path> files = Files.walk(sources)) {
            return files.filter(path -> path.getFileName().toString().equals(SCREENS_FILE))
                    .filter(Files::isRegularFile).findFirst().orElse(null);
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /**
     * A hash of the bytes of every {@code .java} file beside the bot's {@code Screens.java}: the classes a map read
     * reads ({@code Pictures}, {@code Texts} and the map itself), by name; null when there is no such
     * file or one cannot be read, and a read is never reused then.
     */
    static String stamp(Path project) {
        Path screens = screensFile(project);
        if (screens == null) return null;
        try (Stream<Path> siblings = Files.list(screens.getParent())) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Path file : siblings.filter(f -> f.getFileName().toString().endsWith(".java")).sorted().toList()) {
                digest.update(file.getFileName().toString().getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(Files.readAllBytes(file));
                digest.update((byte) 0);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException | RuntimeException unreadable) {
            return null;
        }
    }

    /** {@link #read}, or no screens when the class will not read: what a view that must draw anyway shows. */
    public static ScreenGraph orEmpty(StudioServices services) {
        if (services == null) return ScreenGraph.of(Map.of());
        try {
            return read(services);
        } catch (RuntimeException unreadable) {
            return ScreenGraph.of(Map.of());
        }
    }

    /** The last read and what it read, or why it could not: {@link #read}'s, until the bot's code changes. */
    private record Kept(PluginValues values, History history, ScreenGraph graph, RuntimeException failure,
                        String stamp) {}

    private static volatile Kept kept;
    /** The last read, {@link #forget} or not: reused while the files it was read from hash the same. */
    private static volatile Kept last;
    /** Counts {@link #forget}s, so a read a change overtook is not kept. */
    private static long changes;
    private static History watched;
    private static AutoCloseable watching;

    /** Listens to {@code history} once (a project's own), and answers how many changes were seen so far. */
    private static synchronized long watch(History history) {
        if (watched != history) {
            try {
                if (watching != null) watching.close();
            } catch (Exception closed) {
                // The project it listened to is gone already.
            }
            watched = history;
            watching = history.onChanged(ScreenMapRead::forget);
        }
        return changes;
    }

    private static synchronized void keep(long seen, Kept read) {
        if (changes == seen) kept = read;
        last = read;
    }

    /**
     * Drops the read kept: each history step does, a write here, and 🗺 Screens when {@code Screens.java} changed on
     * disk, so the next view reads the class again.
     */
    public static synchronized void forget() {
        changes++;
        kept = null;
    }
}
