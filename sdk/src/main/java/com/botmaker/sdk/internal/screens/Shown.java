// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import java.util.List;
import java.util.Optional;

/**
 * What one look at the game shows of its map ({@link ScreenWalk#shown}).
 *
 * @param base the screen shown, null when none is recognised: a window may blur what is behind it
 * @param over the overlays of the map over it, the lowest first
 */
public record Shown(String base, List<String> over) {

    /** Nothing of the map. */
    public static final Shown NONE = new Shown(null, List.of());

    public Shown {
        over = List.copyOf(over);
    }

    /** What is on top: the uppermost overlay, else the screen. */
    public Optional<String> top() {
        return over.isEmpty() ? Optional.ofNullable(base) : Optional.of(over.getLast());
    }

    /** What {@code overlay} lies on: the overlay under it, else the screen; empty when not recognised or not shown. */
    public Optional<String> below(String overlay) {
        int at = over.indexOf(overlay);
        if (at < 0) return Optional.empty();
        return at == 0 ? Optional.ofNullable(base) : Optional.of(over.get(at - 1));
    }
}
