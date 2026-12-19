// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import java.io.Serializable;
import java.util.Objects;
import java.util.function.Function;

/**
 * One component of a shape and where a row shows it (2026-11-27): {@code ShapeField.of(Shapes.RecentApp::name,
 * Readout.element(Elements.APP_NAME))}. A shape is a record of the bot's {@code Shapes}, data only; each screen's
 * readout maps its components with that screen's clues ({@link Readout#fields}), so one shape serves every screen
 * that shows the same data.
 *
 * @param component the record's accessor, {@code Shapes.RecentApp::name}
 * @param readout   what reads it inside the row: a readout of an element, looked for in the row, else in the row a
 *                  person taps around it; it feeds no fact and names nothing
 */
public record ShapeField(ShapeField.Accessor<?, ?> component, Readout readout) {

    /**
     * A shape's component, named by its accessor: {@code Shapes.RecentApp::name}. Not {@code Of}: the palette keys
     * imports on a simple name, and {@code Params.Of} holds it.
     */
    public interface Accessor<S, T> extends Function<S, T>, Serializable {}

    public ShapeField {
        Objects.requireNonNull(component, "component");
        Objects.requireNonNull(readout, "readout");
        if (readout.fact() != null || readout.staleAfter() != null || readout.isSubject()) {
            throw new IllegalArgumentException("A field's readout feeds no fact and names nothing: "
                    + "put into, staleAfter and subject on the readout of the whole row");
        }
        readout = readout.unmarked();
    }

    /** {@code component} of a shape, read by {@code readout} in each row. */
    public static <S, T> ShapeField of(Accessor<S, T> component, Readout readout) {
        return new ShapeField(component, readout);
    }
}
