// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.screens.MapGroup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.vision.TemplateNames;
import com.botmaker.sdk.plugin.pictures.MapShape.GroupShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.shared.Diag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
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

    /** {@link #of(MapShape)} over the map {@code values} write: what a test or a read outside a project makes. */
    public static ScreenGraph of(PluginValues values) {
        return of(values == null ? MapShape.EMPTY : MapShapes.read(values));
    }

    /**
     * The map as a run reads it, made from the Java as written ({@code shape}), in the order the bot declares its
     * screens: each part evaluated alone, so one the editor cannot evaluate (a method of the bot, a lambda) is left
     * out and the rest stays, and a setup it cannot evaluate is the screen's name alone. What matches a live frame or
     * walks the map as a run does needs it: pictures, areas and markers are values there (2026-12-17, 2b-vi). Every
     * other reader takes the shape.
     */
    public static ScreenGraph of(MapShape shape) {
        long start = System.nanoTime();
        Map<String, MapGroup> groups = new LinkedHashMap<>();
        shape.groups().forEach((constant, group) -> groups.put(constant, group(group)));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        int inputs = 0;
        for (ScreenShape on : shape.screens().values()) {
            MapScreen screen = new MapScreen(on.setup().flatMap(setup -> evaluated(setup, Setup.class))
                    .orElse(Setup.named(on.constant())), Map.of());
            for (Map.Entry<String, Expr<?>> field : on.own().entrySet()) {
                inputs++;
                screen = withPart(screen, field.getKey(), field.getValue());
            }
            // Each screen holds the parts of the groups its setup has, after its own, as a run's read folds them.
            for (Group group : screen.setup().groups()) {
                String named = BotConstants.groupName(group);
                if (named != null && groups.containsKey(named)) screen = screen.withGroup(named, groups.get(named));
            }
            screens.put(on.constant(), screen);
        }
        Diag.log("map read: " + screens.size() + " screens, " + groups.size() + " groups, " + inputs + " inputs in "
                + (System.nanoTime() - start) / 1_000_000 + " ms on " + Thread.currentThread().getName() + ", for "
                + askedBy());
        return ScreenGraph.of(screens, groups);
    }

    /** {@code screen} with its field {@code field}: an input, a readout, a mark, else an action; as it was when none. */
    private static MapScreen withPart(MapScreen screen, String field, Expr<?> part) {
        Optional<Input> input = evaluated(part, Input.class);
        if (input.isPresent()) return screen.withInput(field, input.get());
        Optional<Readout> readout = evaluated(part, Readout.class);
        if (readout.isPresent()) return screen.withReadout(field, readout.get());
        Optional<Mark> mark = evaluated(part, Mark.class);
        if (mark.isPresent()) return screen.withMark(field, mark.get());
        // What is done there is no part of what it shows, but a field of it all the same (2026-11-06).
        return evaluated(part, Do.class).map(action -> screen.withAction(field, action)).orElse(screen);
    }

    /** A group as a run reads it: its setup (its constant's name alone when it cannot be evaluated) and its parts. */
    private static MapGroup group(GroupShape group) {
        Map<String, Input> inputs = new LinkedHashMap<>();
        Map<String, Readout> readouts = new LinkedHashMap<>();
        Map<String, Mark> marks = new LinkedHashMap<>();
        group.parts().forEach((field, part) -> {
            Optional<Input> input = evaluated(part, Input.class);
            if (input.isPresent()) {
                inputs.put(field, input.get());
                return;
            }
            Optional<Readout> readout = evaluated(part, Readout.class);
            if (readout.isPresent()) {
                readouts.put(field, readout.get());
                return;
            }
            evaluated(part, Mark.class).ifPresent(mark -> marks.put(field, mark));
        });
        GroupSetup setup = group.setup().flatMap(s -> evaluated(s, GroupSetup.class))
                .orElse(GroupSetup.named(group.constant()));
        return new MapGroup(setup, inputs, readouts, marks);
    }

    /** {@code part}'s value when it is a {@code kind} the editor can evaluate alone; empty for any other. */
    private static <T> Optional<T> evaluated(Expr<?> part, Class<T> kind) {
        try {
            // Its value checked too: a field typed as one kind may name a part of another (an alias).
            return part.is(kind) ? SdkExprs.value(part.as(kind)).filter(kind::isInstance) : Optional.empty();
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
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
     * {@code constant}'s action {@code field}, which holds one already, as {@code change} edits it as the bot wrote it:
     * only the calls it names rewritten, every other call, constant and comment kept. Empty when written, else why
     * not. On the FX thread.
     */
    public static Optional<String> editAction(PluginValues values, String constant, String field,
                                              UnaryOperator<Expr<Do>> change) {
        try {
            Optional<ValueContext> ctx = values.open(SdkValues.SCREEN_MAP, Member.of(constant, field));
            // Told by its calls, not its value: a ranked press names the bot's own enum, which has none here.
            if (ctx.isEmpty() || !SdkExprs.built(ctx.get().expression(Do.class))) {
                return Optional.of(HOLDER + "." + constant + "." + field + " is written by hand, so it is left as it is.");
            }
            Expr<Do> was = ctx.get().expression(Do.class);
            Expr<Do> now = change.apply(was);
            return now == was ? Optional.empty() : ctx.get().set(now);
        } catch (Expr.Refused | IllegalArgumentException refused) {
            return Optional.of(refused.getMessage());
        } finally {
            forget();
        }
    }

    /**
     * Declares {@code action} as {@code constant}'s new field {@code field}, last in its class: an action is no part of
     * what the screen shows, so a diff of its parts passes it by (2026-11-29). Empty when written, else why not. On the
     * FX thread.
     */
    @SuppressWarnings("unchecked")
    public static Optional<String> addAction(PluginValues values, String constant, String field, Expr<Do> action) {
        try {
            return values.add((ManagedValue<Do>) (ManagedValue<?>) SdkValues.SCREEN_MAP, Member.of(constant, field),
                    action);
        } finally {
            forget();
        }
    }

    /** Declares each of {@code parts} in {@code constant}'s class, in order, each from its value. Empty when written, else why not. */
    public static Optional<String> add(PluginValues values, String constant, Map<String, ? extends Expr<?>> parts) {
        try {
            for (Map.Entry<String, ? extends Expr<?>> e : parts.entrySet()) {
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
    private static Optional<String> addField(PluginValues values, Member member, Expr<?> part) {
        return values.add((ManagedValue<ScreenPart>) (ManagedValue<?>) SdkValues.SCREEN_MAP, member,
                (Expr<ScreenPart>) part);
    }

    /**
     * {@link #of(MapShape)} over {@link #written}, kept while that shape is (2026-10-19): a read of fifty screens holds
     * the FX thread 300–900 ms, and the live feed asks once a second. The shape is kept until the files the map is
     * read from change, so this is too. A class that will not read throws, the same failure each time until it
     * changes. On the FX thread.
     */
    public static ScreenGraph read(StudioServices services) {
        MapShape shape = written(services);
        Evaluated was = evaluated;
        if (was != null && was.shape() == shape) return was.graph();
        ScreenGraph graph = of(shape);
        evaluated = new Evaluated(shape, graph);
        return graph;
    }

    /** {@link #read}'s last graph and the shape it was made from. */
    private record Evaluated(MapShape shape, ScreenGraph graph) {}

    private static volatile Evaluated evaluated;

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

    /**
     * The card rules over {@link #shape}: a screen with no way back of its own leaves by the game's usual close button
     * when the bot's {@code Pictures} names one ({@value ScreenGraph#CLOSE}), as a run's map says.
     */
    public static MapRules rules(StudioServices services) {
        return rules(services, shape(services));
    }

    /** {@link #rules} over {@link #written}: a class that will not read throws why, for a tool to say. On the FX thread. */
    public static MapRules writtenRules(StudioServices services) {
        return rules(services, written(services));
    }

    private static MapRules rules(StudioServices services, MapShape shape) {
        PluginValues values = services == null ? null : services.pluginValues();
        String close = TemplateNames.constantFor(ScreenGraph.CLOSE);
        return MapRules.of(shape, values != null && values.members(SdkValues.PICTURES).stream()
                .anyMatch(member -> member.name().equals(close)));
    }

    /** {@link #written}, or no screens when the class will not read: what a view that must draw anyway shows. */
    public static MapShape shape(StudioServices services) {
        if (services == null) return MapShape.EMPTY;
        try {
            return written(services);
        } catch (RuntimeException unreadable) {
            return MapShape.EMPTY;
        }
    }

    /**
     * The map as the editor reads it ({@link MapShapes#read}), kept as {@link #read} keeps the graph: until a change
     * that alters the files the map is read from. A class that will not read throws, the same failure each time until
     * it changes, so a tool says why rather than that the map has no such screen. On the FX thread.
     */
    public static MapShape written(StudioServices services) {
        PluginValues values = services.pluginValues();
        History history = services.history();
        if (history == History.NONE) return MapShapes.read(values);
        long seen = watch(history);
        KeptShape read = keptShape;
        boolean same = read != null && read.values() == values && read.history() == history;
        if (!same || read.seen() != seen) {
            String stamp = stamp(services.projectDir());
            read = same && stamp != null && stamp.equals(read.stamp())
                    ? new KeptShape(values, history, stamp, seen, read.shape(), read.failure())
                    : readShape(values, history, stamp, seen);
            keptShape = read;
        }
        if (read.failure() != null) throw read.failure();
        return read.shape();
    }

    private static KeptShape readShape(PluginValues values, History history, String stamp, long seen) {
        try {
            return new KeptShape(values, history, stamp, seen, MapShapes.read(values), null);
        } catch (RuntimeException unreadable) {
            return new KeptShape(values, history, stamp, seen, null, unreadable);
        }
    }

    /** {@link #written}'s last read or why it failed, the changes seen before it and the hash of the files read. */
    private record KeptShape(PluginValues values, History history, String stamp, long seen, MapShape shape,
                             RuntimeException failure) {}

    private static volatile KeptShape keptShape;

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

    /**
     * Drops the read kept: each history step does, a write here, and 🗺 Screens when {@code Screens.java} changed on
     * disk, so the next view hashes the files again, and reads the class when they changed.
     */
    public static synchronized void forget() {
        changes++;
    }
}
