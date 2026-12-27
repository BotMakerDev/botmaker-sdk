// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import java.util.Locale;

/** What a screen of the map is to the run going (spec 2026-12-27-map-and-explore-one-page). */
enum RunState {
    /** Nothing about it is left to do. */
    DONE("✓", "Done", "done: nothing is left to press on it"),
    /** On the map, with an input still to press or a verdict still to give. */
    IN_PROGRESS("…", "In progress", "in progress: a button of it is still to press, or to judge"),
    /** The run stands on it and the map lacks it, or its edits are being written. */
    UNKNOWN_YET("?", "Unknown yet", "unknown yet: the run found it, and it is being put on the map"),
    /** A question to the user is open on it, whatever else is true. */
    NEEDS_YOU("!", "Needs you", "needs you: a question about it waits for your answer");

    private final String sign;
    private final String displayName;
    private final String meaning;

    RunState(String sign, String displayName, String meaning) {
        this.sign = sign;
        this.displayName = displayName;
        this.meaning = meaning;
    }

    /** The one character its card shows. */
    String sign() {
        return sign;
    }

    String displayName() {
        return displayName;
    }

    /** What it means, in a line that starts with its name. */
    String meaning() {
        return meaning;
    }

    /** Its pseudo-class in {@code screens.css}. */
    String id() {
        return "run-" + name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
