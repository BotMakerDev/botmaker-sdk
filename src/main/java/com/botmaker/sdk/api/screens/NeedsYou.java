// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import java.util.Arrays;

/**
 * Where the user acts on a screen only they can answer ({@link Setup#needsYou(NeedsYou)}): on the game's own
 * screen (a captcha, a code to type), or elsewhere (a phone that got a prompt), 2026-11-29.
 */
public enum NeedsYou {
    /** The user answers on the game's screen: the run's live view is where they act. */
    ON_SCREEN("on_screen", "On the screen"),
    /** The user answers somewhere else, a phone or another device: the screen only shows what they need there. */
    ELSEWHERE("elsewhere", "Elsewhere"),
    /** One a newer bot wrote; a run reads it as {@link #ON_SCREEN}. */
    UNKNOWN("unknown", "Unknown");

    private final String id;
    private final String displayName;

    NeedsYou(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    /** Its id, in a tool's words and on the wire between a run and its host. */
    public String id() {
        return id;
    }

    /** Its name, as a tool or a window shows it. */
    public String displayName() {
        return displayName;
    }

    /** What {@code id} names; {@link #UNKNOWN} for any other, never a throw. */
    public static NeedsYou fromId(String id) {
        return Arrays.stream(values()).filter(where -> where.id.equals(id)).findFirst().orElse(UNKNOWN);
    }
}
