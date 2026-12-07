// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.run.Pin;
import com.botmaker.plugin.api.run.RunEntry;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * A run of one of the SDK's entries started and waited for to its end, its words read off its last line: the map
 * tools' handed walk ({@code RunWalks}) and the setup walk ({@code SetupLayers}, 2026-12-07) both.
 */
public final class RunAwait {

    /** How long the run's last line is waited for once the run ended: a line may come in after its end. */
    private static final long LAST_LINE_MS = 2_000;

    private RunAwait() {}

    /**
     * How a run ended: its words, and whether it said its end (false: never started, still going, or ended saying
     * nothing).
     */
    public record Ended(String words, boolean walked) {}

    /**
     * Starts {@code entry} with {@code arguments} and {@code pins} on {@code runs} and waits for its end: its words read
     * off its trace lines by {@code ended} (empty for a line that is not its end), or why there are none.
     */
    public static Ended await(Runs runs, RunEntry entry, Map<String, ?> arguments, List<Pin> pins, Duration start,
                              Duration end, Function<String, Optional<String>> ended) {
        String title = entry.title();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        AtomicReference<String> words = new AtomicReference<>();
        AutoCloseable state = runs.onStateChanged(running -> {
            if (running) {
                // A late line of an earlier run is not this run's words.
                words.set(null);
                started.countDown();
            }
            else if (started.getCount() == 0) stopped.countDown();
        });
        AutoCloseable trace = runs.onTrace(line -> ended.apply(line.text()).ifPresent(words::set));
        try {
            long from = System.nanoTime();
            runs.start(entry, arguments, pins);
            if (!started.await(start.toMillis(), TimeUnit.MILLISECONDS)) {
                return new Ended("The " + title + " run did not start in " + start.toSeconds()
                        + " s: the status line says why (a pin naming no free place or account, a resting one, "
                        + "another run going).", false);
            }
            long left = end.toMillis() - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - from);
            if (!stopped.await(Math.max(0, left), TimeUnit.MILLISECONDS)) {
                return new Ended("The " + title + " run still goes after " + end.toSeconds()
                        + " s: read_trace says where it is, and stop ends it.", false);
            }
            long until = System.currentTimeMillis() + LAST_LINE_MS;
            while (words.get() == null && System.currentTimeMillis() < until) Thread.sleep(50);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new Ended("Stopped while waiting for the " + title + " run.", false);
        } finally {
            close(state);
            close(trace);
        }
        String said = words.get();
        return said == null ? new Ended("The " + title + " run ended without saying how: read_trace with level "
                + "warn says why.", false) : new Ended(said, true);
    }

    private static void close(AutoCloseable handle) {
        try {
            handle.close();
        } catch (Exception ignored) {
            // A listener that will not close hears nothing more of this run: the next one registers its own.
        }
    }
}
