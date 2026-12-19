// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.host;

import com.botmaker.sdk.api.geometry.Rect;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * One line the run writes to its host ({@link RunHost#line}): when, how serious, the source it is shown under, what it
 * says, how many times in a row, the class and method that wrote it, the part of the frame it is about, and the
 * values the run's report views count.
 */
public record RunLine(Instant at, Level level, String source, String text, int count, String writerClass,
                      String writerMethod, Optional<Rect> where, Map<String, String> values) {

    /** How serious a line is. */
    public enum Level { DEBUG, INFO, WARN, ERROR }

    public RunLine {
        if (at == null) at = Instant.EPOCH;
        if (level == null) level = Level.INFO;
        if (source == null) source = "";
        if (text == null) text = "";
        if (count < 1) count = 1;
        if (writerClass == null) writerClass = "";
        if (writerMethod == null) writerMethod = "";
        if (where == null) where = Optional.empty();
        Map<String, String> kept = new LinkedHashMap<>();
        if (values != null) values.forEach((k, v) -> {
            if (k != null && v != null) kept.put(k, v);
        });
        values = Collections.unmodifiableMap(kept);
    }
}
