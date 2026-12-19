// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import java.util.Arrays;
import java.util.Locale;

/**
 * How the bot's reference device draws, {@code Sdk.renderer()} (2026-12-06): the bot author's choice beside the
 * reference, which a runner cannot change. Each renderer is a reference device of its own on each PC, with its own
 * snapshot and game layers.
 */
public enum Renderer {
    /** The processor draws: the same pixels on every PC, slower. */
    EXACT("exact", "Exact (same pixels on every PC)"),
    /**
     * The PC's graphics card draws: for 3D games too slow on the processor. Pictures may differ slightly between
     * graphics cards, so a run reports each picture that only just failed to match.
     */
    FAST("fast", "Fast (graphics card)"),
    /** A renderer this SDK does not know: a bot made with a newer one. */
    UNKNOWN("unknown", "Unknown renderer");

    /** What the editor says when the author picks {@link #FAST}. */
    public static final String FAST_WARNING = "Pictures may differ slightly on other graphics cards: prefer words and"
            + " tolerant matches.";

    private final String id;
    private final String displayName;

    Renderer(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** The renderer named {@code id}; {@link #UNKNOWN} for any other. */
    public static Renderer fromId(String id) {
        String wanted = id == null ? "" : id.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(renderer -> renderer.id.equals(wanted)).findFirst().orElse(UNKNOWN);
    }
}
