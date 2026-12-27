// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Records kept in memory by a test's own path, so a second {@code DoneRecords} at one path reads what the first did. */
public final class DoneStores {

    private static final Map<Path, Map<String, DoneRecords.Done>> KEPT = new ConcurrentHashMap<>();

    private DoneStores() {}

    /** The records kept at {@code at}, each new one timed by {@code clock}, read as a new run reads them. */
    public static DoneRecords at(Path at, Clock clock) {
        return new DoneRecords(store(at), clock);
    }

    /** The records kept at {@code at}, read on within the run that wrote them. */
    public static DoneRecords sameRun(Path at, Clock clock) {
        return DoneRecords.sameRun(store(at), clock);
    }

    private static DoneRecords.Store store(Path at) {
        Path key = at.toAbsolutePath().normalize();
        return new DoneRecords.Store() {
            @Override
            public DoneRecords.Known read() {
                return new DoneRecords.Known(KEPT.getOrDefault(key, Map.of()), Set.of());
            }

            @Override
            public void write(String action, DoneRecords.Done done) {
                KEPT.computeIfAbsent(key, none -> new ConcurrentHashMap<>()).put(action, done);
            }
        };
    }
}
