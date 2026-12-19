// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import java.util.Locale;
import java.util.Optional;

/**
 * A walk's end as the assistant reads it, the same from {@code go_to_screen} in the tool process and from the
 * <em>Walk to screen</em> run it hands a walk to (spec {@code 2026-12-06-tool-walks-and-rests-design.md}).
 */
public final class WalkWords {

    /** How the words start when the walk did not arrive. */
    public static final String NOT_THERE = "Not there";

    /** What the run's last line starts with, the walk's words after it: how the tool that started it finds them. */
    public static final String ENDED = "Walk to screen: ";

    private WalkWords() {}

    /** {@code walked} over {@code graph}: why it did not arrive, or where it is, then the screens it walked through. */
    public static String said(ScreenGraph graph, ScreenWalk.Result walked) {
        String path = walked.walked().isEmpty() ? "" : " Walked: " + String.join(" › ",
                walked.walked().stream().map(graph::shown).toList()) + ".";
        return (walked.arrived() ? "" : NOT_THERE + " (" + walked.outcome().name().toLowerCase(Locale.ROOT)
                .replace('_', ' ') + "): ") + walked.why() + path;
    }

    /** The walk's words in {@code line}, a line of its run; empty for any other line. */
    public static Optional<String> ended(String line) {
        if (line == null) return Optional.empty();
        int at = line.indexOf(ENDED);
        return at < 0 ? Optional.empty() : Optional.of(line.substring(at + ENDED.length()).strip());
    }
}
