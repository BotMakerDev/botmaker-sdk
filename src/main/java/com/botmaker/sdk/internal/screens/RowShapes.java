// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.vision.DigitReader;

import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * A shaped readout's record (2026-11-27, spec {@code 2026-11-27-user-data-rows-design.md}): the record its fields'
 * accessors name, and one row's readings built into it, a component no field read taking its blank.
 */
public final class RowShapes {

    private RowShapes() {}

    /** One record component a field names: the record and the component's name. */
    public record Component(Class<?> shape, String name) {}

    /**
     * The component {@code field}'s accessor names, {@code Shapes.RecentApp::name}.
     *
     * @throws IllegalArgumentException when the accessor is no method reference to a record's component
     */
    public static Component componentOf(ShapeField field) {
        try {
            Method replace = field.component().getClass().getDeclaredMethod("writeReplace");
            replace.setAccessible(true);
            SerializedLambda form = (SerializedLambda) replace.invoke(field.component());
            Class<?> owner = Class.forName(form.getImplClass().replace('/', '.'), false,
                    field.component().getClass().getClassLoader());
            String name = form.getImplMethodName();
            if (owner.isRecord() && Arrays.stream(owner.getRecordComponents()).anyMatch(c -> c.getName().equals(name))) {
                return new Component(owner, name);
            }
        } catch (ReflectiveOperationException | ClassCastException notAReference) {
            // said below
        }
        throw new IllegalArgumentException("A field names a record's component by its accessor, Shapes.RecentApp::name");
    }

    /**
     * The record every field of {@code readout} names a component of.
     *
     * @throws IllegalArgumentException when it has no field, or its fields name components of different records
     */
    public static Class<?> shapeOf(Readout readout) {
        Class<?> shape = null;
        for (ShapeField field : readout.fields()) {
            Class<?> owner = componentOf(field).shape();
            if (shape != null && shape != owner) {
                throw new IllegalArgumentException("A readout's fields are components of one shape, not of "
                        + shape.getSimpleName() + " and " + owner.getSimpleName());
            }
            shape = owner;
        }
        if (shape == null) throw new IllegalArgumentException("A readout of no field is read as text, not as a shape");
        return shape;
    }

    /**
     * One row of {@code shape}, each component read from {@code read} by name: the text a field's node said, or
     * empty when the row shows none. A {@code String} is the text, an {@code int} the number it writes, a {@code
     * boolean} whether the node shows, an enum the constant it names; a component not read takes its blank.
     */
    public static Object build(Class<?> shape, Map<String, Optional<String>> read) {
        RecordComponent[] components = shape.getRecordComponents();
        Object[] values = new Object[components.length];
        Class<?>[] types = new Class<?>[components.length];
        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            values[i] = value(types[i], read.getOrDefault(components[i].getName(), Optional.empty()));
        }
        try {
            Constructor<?> canonical = shape.getDeclaredConstructor(types);
            canonical.setAccessible(true);
            return canonical.newInstance(values);
        } catch (ReflectiveOperationException unbuilt) {
            throw new IllegalStateException(shape.getSimpleName() + " cannot be built from a row: " + unbuilt, unbuilt);
        }
    }

    /** {@code text} as a component of {@code type}, its blank when nothing was read or it reads as none. */
    private static Object value(Class<?> type, Optional<String> text) {
        if (type == boolean.class || type == Boolean.class) return text.isPresent();
        if (type == int.class || type == Integer.class) {
            OptionalLong number = text.map(DigitReader::shown).orElse(OptionalLong.empty());
            return number.isPresent() && number.getAsLong() >= Integer.MIN_VALUE
                    && number.getAsLong() <= Integer.MAX_VALUE ? (int) number.getAsLong() : 0;
        }
        if (type == String.class) return text.map(String::strip).orElse("");
        if (type == List.class) return List.of();
        if (type.isEnum()) return text.flatMap(shown -> constant(type, shown)).orElse(null);
        return null;
    }

    /** {@code type}'s constant {@code text} names, read loosely: {@code "Fire mage"} is {@code FIRE_MAGE}. */
    private static Optional<Object> constant(Class<?> type, String text) {
        String wanted = text.strip().replaceAll("[^\\p{Alnum}]+", "_").replaceAll("^_|_$", "");
        return Arrays.stream(type.getEnumConstants())
                .filter(each -> ((Enum<?>) each).name().equalsIgnoreCase(wanted)).findFirst().map(Object.class::cast);
    }
}
