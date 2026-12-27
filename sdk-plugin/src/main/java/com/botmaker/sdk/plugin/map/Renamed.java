// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** A screen that took another constant: {@code from} before, {@code to} now. */
record Renamed(String from, String to) {

    /**
     * The screen renamed between the reads {@code was} and {@code now}: one gone and one come, holding the same fields
     * and shot; empty for none. Nothing in the map says so, a screen being its constant.
     */
    static Optional<Renamed> of(ScreenGraph was, ScreenGraph now) {
        List<String> gone = was.screens().keySet().stream().filter(c -> !now.screens().containsKey(c)).toList();
        List<String> come = now.screens().keySet().stream().filter(c -> !was.screens().containsKey(c)).toList();
        if (gone.size() != 1 || come.size() != 1) return Optional.empty();
        MapScreen before = was.screens().get(gone.getFirst());
        MapScreen after = now.screens().get(come.getFirst());
        return before.inputs().keySet().equals(after.inputs().keySet())
                && before.marks().keySet().equals(after.marks().keySet())
                && Objects.equals(before.setup().shot(), after.setup().shot())
                ? Optional.of(new Renamed(gone.getFirst(), come.getFirst())) : Optional.empty();
    }

    /** {@code constant} as it is called now. */
    String now(String constant) {
        return from.equals(constant) ? to : constant;
    }
}
