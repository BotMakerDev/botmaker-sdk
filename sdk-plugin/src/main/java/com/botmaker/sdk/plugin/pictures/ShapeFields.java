// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.internal.screens.RowShapes;

import java.util.List;

/**
 * The fields of a shaped readout the bot wrote, read off its calls (plan {@code 2026-12-14-tools-read-expr-parts.md}
 * phase 2c): {@code ShapeField.of(Shapes.RecentApp::name, …)} names its component as written, never asked.
 */
public final class ShapeFields {

    private static final Ref.Of2<Readout, ShapeField[], Readout> FIELDS = Readout::fields;
    private static final Ref FIELD_OF = fieldOf();

    private ShapeFields() {}

    /** Whether a field of {@code rows} reads {@code component} as a text; one with fields of its own reads rows. */
    public static boolean reads(Expr<Readout> rows, RowShapes.Component component) {
        // Written twice, the fields add up.
        return rows.allArgs(FIELDS).stream().map(field -> field.args(FIELD_OF))
                .anyMatch(parts -> parts.size() == 2 && !parts.get(1).as(Readout.class).has(FIELDS)
                        && names(parts, component));
    }

    private static boolean names(List<Expr<?>> parts, RowShapes.Component component) {
        return parts.getFirst().label().filter(label -> label.contains("::")).map(RowShapes::named)
                .filter(component::equals).isPresent();
    }

    private static Ref fieldOf() {
        Ref.Of2<ShapeField.Accessor<Object, Object>, Readout, ShapeField> of = ShapeField::of;
        return of;
    }
}
