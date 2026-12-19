// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.host;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What a run holds on this PC while it goes ({@link RunHost#take}): a value on one or more {@link Axis axes}, and how
 * many runs may hold it at once. The plugin takes it as the contract's lock of the same axes, by name.
 */
public record Claim(List<Part> parts, int capacity) {

    /** What a claim is on. The host counts claims by these names, so a renamed constant is a new axis. */
    public enum Axis {
        /** A PC, by {@code Place.pc()}: what a window id belongs to. */
        PC,
        /** A PC's mouse and keyboard, by the PC: one run takes it over at a time. */
        POINTER,
        /** An emulator instance, by its name: one run plays there at a time. */
        INSTANCE,
        /** A window of a PC's desktop, by its id, beside {@link #PC}: one run plays in it at a time. */
        WINDOW
    }

    /** One axis's value. */
    public record Part(Axis axis, String value) {
        public Part {
            Objects.requireNonNull(axis, "axis");
            Objects.requireNonNull(value, "value");
            if (value.isBlank()) throw new IllegalArgumentException("The value on " + axis + " is blank");
        }
    }

    public Claim {
        parts = List.copyOf(parts);
        if (parts.isEmpty()) throw new IllegalArgumentException("A claim is on at least one axis");
        if (parts.stream().map(Part::axis).distinct().count() < parts.size()) {
            throw new IllegalArgumentException("A claim has one value per axis: " + parts);
        }
        if (capacity < 1) throw new IllegalArgumentException("A claim's capacity " + capacity + " is under 1");
    }

    /** {@code value} on {@code axis}, one run at a time. */
    public static Claim alone(Axis axis, String value) {
        return new Claim(List.of(new Part(axis, value)), 1);
    }

    /** This claim, also on {@code value} of {@code axis}. */
    public Claim and(Axis axis, String value) {
        List<Part> more = new ArrayList<>(parts);
        more.add(new Part(axis, value));
        return new Claim(more, capacity);
    }
}
