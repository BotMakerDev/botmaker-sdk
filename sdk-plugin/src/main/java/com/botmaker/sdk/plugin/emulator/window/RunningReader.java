// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.window;

import com.botmaker.shared.emulator.config.InstanceKey;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * One showing of the Running tab: a thread that passes over the instances again and again, and the connections it keeps
 * from pass to pass. They are its own, so a reader still inside a slow pass when the tab is hidden and shown again
 * shares none with the next one, and closes them itself when it ends.
 *
 * @param <D> a connection to an instance
 */
final class RunningReader<D extends AutoCloseable> {

    /** Touched on the reader's thread alone. */
    private final Map<InstanceKey, D> connections = new HashMap<>();
    private final ScheduledExecutorService thread = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread made = new Thread(task, "emulators-running");
        made.setDaemon(true);
        return made;
    });
    private volatile boolean ended;

    /** Starts at once, a pass {@code everyMs} after the one before ended. Nothing thrown leaves a pass. */
    RunningReader(long everyMs, Consumer<RunningReader<D>> pass) {
        thread.scheduleWithFixedDelay(() -> {
            try {
                pass.accept(this);
            } catch (Throwable unexpected) {
                // the next pass tries again: one that threw would end the schedule
            }
        }, 0, everyMs, TimeUnit.MILLISECONDS);
    }

    /** Whether {@link #end} was called: a pass under way stops at the next instance, and what it read is dropped. */
    boolean ended() {
        return ended;
    }

    /** Ends it: the connections are closed on its own thread, after the pass under way. */
    void end() {
        ended = true;
        thread.execute(() -> closeAll(connections.keySet()));
        thread.shutdown();
    }

    // ---- on the reader's thread ----

    /** The connection kept for {@code key} while it is {@code alive}, else one {@code open} gives, kept. */
    D connection(InstanceKey key, Predicate<D> alive, Supplier<D> open) {
        D kept = connections.get(key);
        if (kept != null && alive.test(kept)) return kept;
        closeAll(Set.of(key));
        D opened = open.get();
        connections.put(key, opened);
        return opened;
    }

    /** Closes every connection but those of {@code keys}. */
    void keepOnly(Set<InstanceKey> keys) {
        closeAll(connections.keySet().stream().filter(key -> !keys.contains(key)).toList());
    }

    void close(InstanceKey key) {
        closeAll(Set.of(key));
    }

    private void closeAll(Collection<InstanceKey> keys) {
        for (InstanceKey key : List.copyOf(keys)) {
            D connection = connections.remove(key);
            if (connection == null) continue;
            try {
                connection.close();
            } catch (Exception | Error ignored) {
                // already gone
            }
        }
    }
}
