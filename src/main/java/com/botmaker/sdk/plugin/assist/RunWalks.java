// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.internal.screens.WalkWords;
import com.botmaker.sdk.plugin.run.SdkRuns;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A walk the map tools hand to a run of the bot (spec {@code 2026-12-06-tool-walks-and-rests-design.md}, the walk
 * entry): a way through a field typing a parameter is typed only by a run, dealt the bot's values and holding its
 * secret door. The tools start <em>Walk to screen</em> pinned to the place they look at, plus the call's own pins, wait
 * for its end and answer with its words.
 */
final class RunWalks {

    /** How long the run is given to start: past it, the host refused it, saying why on its status line. */
    static final Duration START_WAIT = Duration.ofSeconds(30);
    /** How long the walk is given, its start included: a game brought up, then every step of the way. */
    static final Duration WALK_WAIT = Duration.ofMinutes(3);
    /** How long the walk's last line is waited for once the run ended: a line may come in after its end. */
    private static final long LAST_LINE_MS = 2_000;

    private RunWalks() {}

    /**
     * Walks to {@code screen} in a run of the bot, pinned to the instance the tools look at and {@code pins}, and
     * answers with the walk's words then {@code why}: refused when a run already goes or the run never started.
     */
    static AgentReply walk(AgentContext context, String screen, List<String> pins, String why) {
        Runs runs = context.services().runs();
        if (runs.isRunning()) {
            return AgentReply.refused(why + " Only a run of the bot types it, and a run is going: stop it, then ask "
                    + "again.");
        }
        Optional<RunEntry> entry = SdkRuns.entry(SdkRuns.WALK_TO_SCREEN);
        if (entry.isEmpty()) return AgentReply.refused("The SDK declares no " + SdkRuns.WALK_TO_SCREEN + " run.");
        List<String> all = new ArrayList<>();
        CaptureSource source = Frames.emulator(context);
        if (source != null && source.base() instanceof EmulatorSource emulator) {
            placePin(emulator.instanceName()).ifPresent(all::add);
        }
        if (pins != null) pins.stream().filter(pin -> pin != null && !pin.isBlank()).map(String::strip)
                .forEach(all::add);
        Ended ended = await(runs, entry.get(), Map.of("screen", screen), all, START_WAIT, WALK_WAIT);
        String said = ended.words() + " (" + why + " A run of the bot walked it.)";
        return ended.walked() && !ended.words().startsWith(WalkWords.NOT_THERE) ? AgentReply.text(said)
                : AgentReply.refused(said);
    }

    /**
     * The pin of the place {@code instance} names, the bot's {@code place()} pool and the place as the dealing writes
     * it ({@code com.botmaker.sdk.api.capture.Place.android("Pixel 7")}); empty for no instance.
     */
    static Optional<String> placePin(String instance) {
        if (instance == null || instance.isBlank()) return Optional.empty();
        return Optional.of(SdkValues.PLACE.id() + "=" + Place.class.getName() + ".android(" + quoted(instance.strip())
                + ")");
    }

    /** {@code text} as a string the core's dealing writes it: Java escapes, every other char outside printable ASCII as a backslash-u escape. */
    static String quoted(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '\n' -> out.append("\\n");
                case '\t' -> out.append("\\t");
                case '\r' -> out.append("\\r");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                default -> {
                    if (c < 0x20 || c > 0x7e) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }

    /**
     * How a handed walk ended: its words, and whether the walk said its end (false: never started, still going, or
     * ended saying nothing).
     */
    record Ended(String words, boolean walked) {}

    /**
     * Starts {@code entry} with {@code arguments} and {@code pins} on {@code runs} and waits for its end: the walk's
     * words from its last line ({@link WalkWords#ENDED}), or why there are none.
     */
    static Ended await(Runs runs, RunEntry entry, Map<String, ?> arguments, List<String> pins, Duration start,
                       Duration end) {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        AtomicReference<String> words = new AtomicReference<>();
        AutoCloseable state = runs.onStateChanged(running -> {
            if (running) {
                // A late line of an earlier run is not this walk's words.
                words.set(null);
                started.countDown();
            }
            else if (started.getCount() == 0) stopped.countDown();
        });
        AutoCloseable trace = runs.onTrace(line -> WalkWords.ended(line.text()).ifPresent(words::set));
        try {
            long from = System.nanoTime();
            runs.start(entry, arguments, pins);
            if (!started.await(start.toMillis(), TimeUnit.MILLISECONDS)) {
                return new Ended("The " + SdkRuns.WALK_TO_SCREEN + " run did not start in " + start.toSeconds()
                        + " s: the status line says why (a pin naming no free place or account, a resting one, "
                        + "another run going).", false);
            }
            long left = end.toMillis() - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - from);
            if (!stopped.await(Math.max(0, left), TimeUnit.MILLISECONDS)) {
                return new Ended("The " + SdkRuns.WALK_TO_SCREEN + " run still goes after " + end.toSeconds()
                        + " s: read_trace says where it is, and stop ends it.", false);
            }
            long until = System.currentTimeMillis() + LAST_LINE_MS;
            while (words.get() == null && System.currentTimeMillis() < until) Thread.sleep(50);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new Ended("Stopped while waiting for the " + SdkRuns.WALK_TO_SCREEN + " run.", false);
        } finally {
            close(state);
            close(trace);
        }
        String said = words.get();
        return said == null ? new Ended("The " + SdkRuns.WALK_TO_SCREEN + " run ended without saying where it "
                + "arrived: read_trace with level warn says why.", false) : new Ended(said, true);
    }

    private static void close(AutoCloseable handle) {
        try {
            handle.close();
        } catch (Exception ignored) {
            // A listener that will not close hears nothing more of this walk: the next one registers its own.
        }
    }
}
