// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.assist.AssistantTool;
import com.botmaker.plugin.api.assist.Key;
import com.botmaker.sdk.internal.trace.MissFrames;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * How long one assistant tool call took, and where the time went. An SDK tool's reply that took
 * {@link #SAID_NANOS} or more ends with a line saying it ("Took 18.6 s: matching 9.2, reading text 5.0, settling
 * 4.1."), so a slow tool shows itself and the next session knows which part to make faster; every call is a row of
 * {@link #FILE}.
 *
 * <p>A call's parts are timed on the thread that runs it, at the few places all of them go through:
 * {@link Frames#look} (capturing), {@link ActTools#ambient} (watching motion: the screen read before acting, to
 * learn what moves on its own), {@link ActTools#answered} (settling: the game given time to answer),
 * {@link LookTools#best} (matching a picture), {@link LookTools#recognise} (reading text), wait_for_picture's
 * pauses between looks (waiting) and {@link FxCall#call} (reading and writing the bot through Studio). A part run inside another counts toward the outer one only, so the parts never
 * add up past the total: settling's own captures are settling. Work handed to another thread is not counted.
 */
final class ToolTiming {

    /** Where a call spends its time. */
    enum Phase {
        CAPTURE("capturing"),
        MOTION("watching motion"),
        SETTLE("settling"),
        MATCH("matching"),
        TEXT("reading text"),
        WAIT("waiting"),
        STUDIO("reading and writing the bot");

        private final String label;

        Phase(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }

    /** One timed part; {@code E} lets a part that waits throw its {@link InterruptedException}. */
    @FunctionalInterface
    interface Part<T, E extends Exception> {
        T get() throws E;
    }

    private static final ThreadLocal<ToolTiming> CURRENT = new ThreadLocal<>();
    /** A part shorter than this is not named: noise beside the call's total. */
    private static final long SHOWN_NANOS = 50_000_000L;
    /**
     * A call quicker than this answers without its line: the line is paid on every reply, and {@link #FILE} keeps
     * every call's times anyway (2026-10-15).
     */
    static final long SAID_NANOS = 3_000_000_000L;

    private final long[] spent = new long[Phase.values().length];
    private boolean inside;

    private ToolTiming() {}

    /**
     * {@code tool}, its reply ending with how long it took, and the call a row of the project's {@link #FILE}. An
     * action tool cannot be declared again from its record, so it is returned as it is: {@link #actions} times it
     * where it is declared.
     */
    static <P extends Record> AssistantTool<P> timed(AssistantTool<P> tool) {
        if (tool.paramsType() == AssistantTool.OneOf.class) return tool;
        return AssistantTool.named(tool.name()).describedAs(tool.description()).takes(tool.paramsType())
                .handledBy((params, context) -> time(tool.name(), projectOf(context),
                        () -> tool.invoke(arguments(params), context)));
    }

    /**
     * An action tool ({@link AssistantTool.Taking#takesOneOf}), each call timed as {@link #timed} times one, its row
     * of {@link #FILE} named by the tool and the action ("edit_pictures replace"): one action may be slow where the
     * others are not.
     */
    static <S> AssistantTool<AssistantTool.OneOf<S>> actions(String name, String description, Class<S> actions,
                                                            AssistantTool.ActionHandler<S> handler) {
        return AssistantTool.named(name).describedAs(description).takesOneOf(actions).handledBy(
                (action, context) -> time(name + " " + actionId(action), projectOf(context),
                        () -> handler.handle(action, context)));
    }

    /** The action's id as the wire names it: its record's simple name in snake_case, SetSetup set_setup. */
    static String actionId(Object action) {
        return actionId(action.getClass());
    }

    /** The id of the action whose record is {@code type}, as {@link #actionId(Object)} gives it. */
    static String actionId(Class<?> type) {
        return type.getSimpleName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    /** The bot's folder, or null: none given, or none open (a core's home plugins refuse it, 2026-11-10). */
    static Path projectOf(AgentContext context) {
        if (context == null || context.services() == null) return null;
        try {
            return context.services().projectDir();
        } catch (IllegalStateException noBot) {
            return null;
        }
    }

    /**
     * Runs {@code call}, a row of {@code project}'s {@link #FILE} for {@code tool} when both are given, and adds the
     * line saying how long it took and on what when that was {@link #SAID_NANOS} or more.
     */
    static AgentReply time(String tool, Path project, Supplier<AgentReply> call) {
        return time(tool, project, SAID_NANOS, call);
    }

    /** As {@link #time(String, Path, Supplier)}, the line added to a call that took {@code saidNanos} or more. */
    static AgentReply time(String tool, Path project, long saidNanos, Supplier<AgentReply> call) {
        if (CURRENT.get() != null) return call.get();
        ToolTiming timing = new ToolTiming();
        CURRENT.set(timing);
        long started = System.currentTimeMillis();
        long start = System.nanoTime();
        try {
            AgentReply reply;
            try {
                reply = call.get();
            } catch (ToolReach.Stopped stopped) {
                // What only the bot's author can change ends the call, wherever in it it was met.
                reply = stopped.reply();
            }
            long total = System.nanoTime() - start;
            if (tool != null && project != null) timing.write(project.resolve(FILE), tool, started, total);
            if (total < saidNanos) return reply;
            // On a line of its own: a client may run the reply's text parts together.
            return reply.and(AgentReply.text("\n" + timing.line(total)));
        } finally {
            CURRENT.remove();
        }
    }

    /**
     * Where each call's times go, in the bot's folder beside the runs' frames, one row a call: which waits to cut
     * is read off it rather than guessed (2026-10-14).
     */
    static final Path FILE = MissFrames.FOLDER.resolve("tool-times.tsv");

    /** The file's first line. */
    static String header() {
        return "started\ttool\ttotal_ms\t" + Arrays.stream(Phase.values())
                .map(phase -> phase.name().toLowerCase(Locale.ROOT) + "_ms").collect(Collectors.joining("\t"));
    }

    /** One call's row: when it began, the tool, its total and each part, in milliseconds. */
    String row(String tool, long startedMs, long totalNanos) {
        return Instant.ofEpochMilli(startedMs) + "\t" + tool + "\t" + totalNanos / 1_000_000 + "\t"
                + Arrays.stream(spent).mapToObj(nanos -> String.valueOf(nanos / 1_000_000))
                .collect(Collectors.joining("\t"));
    }

    /** Appends the row, one call at a time; a file that cannot be written loses the row, never the call. */
    private void write(Path file, String tool, long startedMs, long totalNanos) {
        synchronized (ToolTiming.class) {
            append(file, tool, startedMs, totalNanos);
        }
    }

    private void append(Path file, String tool, long startedMs, long totalNanos) {
        try {
            Files.createDirectories(file.getParent());
            String lines = (Files.exists(file) ? "" : header() + "\n") + row(tool, startedMs, totalNanos) + "\n";
            Files.writeString(file, lines, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException unwritten) {
            // Times are for the next session to read; a call never fails for them.
        }
    }

    /** Runs {@code part}, counting its time toward {@code phase} when a tool call on this thread is being timed. */
    static <T, E extends Exception> T timed(Phase phase, Part<T, E> part) throws E {
        ToolTiming timing = CURRENT.get();
        if (timing == null || timing.inside) return part.get();
        timing.inside = true;
        long start = System.nanoTime();
        try {
            return part.get();
        } finally {
            timing.spent[phase.ordinal()] += System.nanoTime() - start;
            timing.inside = false;
        }
    }

    /** "Took 18.6 s: matching 9.2, settling 4.1." — the parts that count, longest first. */
    String line(long totalNanos) {
        String parts = Arrays.stream(Phase.values())
                .filter(phase -> spent[phase.ordinal()] >= SHOWN_NANOS)
                .sorted(Comparator.comparingLong((Phase phase) -> spent[phase.ordinal()]).reversed())
                .map(phase -> phase.label() + " " + seconds(spent[phase.ordinal()]))
                .collect(Collectors.joining(", "));
        return "Took " + seconds(totalNanos) + " s" + (parts.isEmpty() ? "." : ": " + parts + ".");
    }

    private static String seconds(long nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1e9);
    }

    /**
     * {@code params} as the arguments that build it again: what the timed tool hands the tool it wraps, whose
     * handler takes only what {@link AssistantTool#invoke} builds. A choice goes back as its constant's name, a
     * nested record as its own arguments, a list element by element.
     */
    static Map<String, Object> arguments(Record params) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        for (RecordComponent component : params.getClass().getRecordComponents()) {
            Object value;
            try {
                Method accessor = component.getAccessor();
                accessor.setAccessible(true);
                value = accessor.invoke(params);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read " + component.getName(), e);
            }
            if (value == null) continue;
            Key sentAs = component.getAnnotation(Key.class);
            arguments.put(sentAs == null ? component.getName() : sentAs.value(), argument(value));
        }
        return arguments;
    }

    private static Object argument(Object value) {
        if (value instanceof Enum<?> choice) return choice.name();
        if (value instanceof Record nested) return arguments(nested);
        if (value instanceof List<?> list) return list.stream().map(ToolTiming::argument).toList();
        return value;
    }
}
