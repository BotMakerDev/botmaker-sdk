// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.vision.DigitReader;

import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A shaped readout's record (2026-11-27, spec {@code 2026-11-27-user-data-rows-design.md}): the record its fields'
 * accessors name, and one row's readings built into it, a component no field read taking its blank.
 */
public final class RowShapes {

    private RowShapes() {}

    /**
     * One record component a field names: the record (null for a named accessor, {@code Shapes.RecentApp::name} as the
     * plugin reads it off the bot's Java without loading its records, {@link #named}, 2026-11-27),
     * the component's name and the record's simple name.
     */
    public record Component(Class<?> shape, String name, String shapeName) {

        /** The record's component itself, its type with it. */
        RecordComponent recordComponent() {
            return Arrays.stream(shape.getRecordComponents()).filter(c -> c.getName().equals(name)).findFirst()
                    .orElseThrow();
        }
    }

    /**
     * A row read without its record, by a named accessor: the record's simple name and each component read,
     * in the fields' order; a text component is its text, blank when unread, a nested one its rows.
     */
    public record Row(String shape, Map<String, Object> values) {

        @Override
        public String toString() {
            // As a record prints, the user's own text left as it is.
            return values.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining(", ", shape + "[", "]"));
        }
    }

    /** {@code row}'s value of {@code component}: a record's by its accessor, a {@link Row}'s by name. */
    public static Object valueOf(Object row, Component component) {
        if (row instanceof Row named) return named.values().get(component.name());
        Method accessor = component.recordComponent().getAccessor();
        try {
            accessor.setAccessible(true);
            return accessor.invoke(row);
        } catch (ReflectiveOperationException unread) {
            throw new IllegalStateException(accessor + " cannot be read: " + unread, unread);
        }
    }

    /**
     * The component {@code field}'s accessor names, {@code Shapes.RecentApp::name}.
     *
     * @throws IllegalArgumentException when the accessor is no method reference to a record's component
     */
    public static Component componentOf(ShapeField field) {
        return componentOf(field.component());
    }

    /**
     * The component an accessor written {@code source} names, {@code Shapes.RecentApp::name}, its record unloaded: what
     * the editor reads off the bot's Java, where the map's records are no classes it holds.
     *
     * @throws IllegalArgumentException when {@code source} is no {@code Owner::component}
     */
    public static Component named(String source) {
        int split = source == null ? -1 : source.indexOf("::");
        if (split > 0 && split + 2 < source.length()) {
            String owner = source.substring(0, split);
            return new Component(null, source.substring(split + 2), owner.substring(owner.lastIndexOf('.') + 1));
        }
        throw new IllegalArgumentException("A field names a record's component by its accessor, "
                + "Shapes.RecentApp::name, not " + source);
    }

    /**
     * The component {@code accessor} names, {@code Shapes.RecentApp::name}.
     *
     * @throws IllegalArgumentException when it is no method reference to a record's component
     */
    public static Component componentOf(ShapeField.Accessor<?, ?> accessor) {
        try {
            Method replace = accessor.getClass().getDeclaredMethod("writeReplace");
            replace.setAccessible(true);
            SerializedLambda form = (SerializedLambda) replace.invoke(accessor);
            Class<?> owner = Class.forName(form.getImplClass().replace('/', '.'), false,
                    accessor.getClass().getClassLoader());
            String name = form.getImplMethodName();
            if (owner.isRecord() && Arrays.stream(owner.getRecordComponents()).anyMatch(c -> c.getName().equals(name))) {
                return new Component(owner, name, owner.getSimpleName());
            }
        } catch (ReflectiveOperationException | ClassCastException notAReference) {
            // said below
        }
        throw new IllegalArgumentException("A field names a record's component by its accessor, Shapes.RecentApp::name");
    }

    /**
     * What builds one row of {@code readout} from its readings: its record ({@link #build}), or, when its fields name
     * components by named accessors, a {@link Row} of the record's simple name and each reading; each field's
     * component as {@code components} names it (a run's {@link #componentOf}, the editor's by name).
     *
     * @throws IllegalArgumentException as {@link #shapeOf} does, or when named fields name different records
     */
    public static Function<Map<String, ?>, Object> builder(Readout readout,
            Function<ShapeField.Accessor<?, ?>, Component> components) {
        if (!readout.fields().isEmpty()
                && components.apply(readout.fields().getFirst().component()).shape() == null) {
            String shape = components.apply(readout.fields().getFirst().component()).shapeName();
            for (ShapeField field : readout.fields()) {
                Component component = components.apply(field.component());
                if (component.shape() != null || !component.shapeName().equals(shape)) {
                    throw new IllegalArgumentException("A readout's fields are components of one shape, not of "
                            + shape + " and " + component.shapeName());
                }
            }
            return read -> {
                Map<String, Object> values = new LinkedHashMap<>();
                read.forEach((name, got) -> values.put(name, got instanceof Optional<?> text
                        ? text.map(String::valueOf).map(String::strip).orElse("") : got));
                return new Row(shape, values);
            };
        }
        Class<?> shape = shapeOf(readout);
        return read -> build(shape, read);
    }

    /**
     * The record every field of {@code readout} names a component of.
     *
     * @throws IllegalArgumentException when it has no field, its fields name components of different records, or a
     *                                  field read as a shape of its own fills a component that is neither that shape
     *                                  nor a {@code List} of it
     */
    public static Class<?> shapeOf(Readout readout) {
        Class<?> shape = null;
        for (ShapeField field : readout.fields()) {
            Component component = componentOf(field);
            Class<?> owner = component.shape();
            if (shape != null && shape != owner) {
                throw new IllegalArgumentException("A readout's fields are components of one shape, not of "
                        + shape.getSimpleName() + " and " + owner.getSimpleName());
            }
            shape = owner;
            if (field.readout().isShaped()) {
                holds(component, shapeOf(field.readout()));
            } else {
                Class<?> type = component.recordComponent().getType();
                if (type.isRecord() || type == List.class) {
                    throw new IllegalArgumentException(owner.getSimpleName() + "::" + component.name()
                            + " holds rows, read by a readout with fields of their own, never as text");
                }
            }
        }
        if (shape == null) throw new IllegalArgumentException("A readout of no field is read as text, not as a shape");
        return shape;
    }

    /**
     * Refuses a nested field whose component cannot hold rows of {@code inner}: it is {@code inner} (the first row) or
     * a {@code List<inner>} (every row).
     */
    private static void holds(Component component, Class<?> inner) {
        RecordComponent held = component.recordComponent();
        boolean holds = held.getType() == inner || held.getType() == List.class
                && held.getGenericType() instanceof ParameterizedType list
                && list.getActualTypeArguments()[0] == inner;
        if (!holds) {
            throw new IllegalArgumentException(component.shape().getSimpleName() + "::" + component.name()
                    + " reads rows of " + inner.getSimpleName() + ": it is a " + inner.getSimpleName() + " or a List<"
                    + inner.getSimpleName() + ">");
        }
    }

    /**
     * One row of {@code shape}, each component read from {@code read} by name: the text a field's node said, or
     * empty when the row shows none, or, for a field read as a shape of its own, the rows it read inside this one. A
     * {@code String} is the text, an {@code int} the number it writes, a {@code boolean} whether the node shows, an
     * enum the constant it names, a {@code List} the rows, a record the first row; a component not read takes its
     * blank, a record's every component blank.
     */
    public static Object build(Class<?> shape, Map<String, ?> read) {
        return build(shape, read, new HashSet<>());
    }

    private static Object build(Class<?> shape, Map<String, ?> read, Set<Class<?>> building) {
        building.add(shape);
        RecordComponent[] components = shape.getRecordComponents();
        Object[] values = new Object[components.length];
        Class<?>[] types = new Class<?>[components.length];
        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            Object got = read.get(components[i].getName());
            values[i] = got instanceof List<?> rows ? rows(types[i], rows, building)
                    : value(types[i], got instanceof Optional<?> text ? text.map(String.class::cast) : Optional.empty(),
                            building);
        }
        building.remove(shape);
        try {
            Constructor<?> canonical = shape.getDeclaredConstructor(types);
            canonical.setAccessible(true);
            return canonical.newInstance(values);
        } catch (ReflectiveOperationException unbuilt) {
            throw new IllegalStateException(shape.getSimpleName() + " cannot be built from a row: " + unbuilt, unbuilt);
        }
    }

    /** The rows a nested field read, as a component of {@code type}: all of them, or the first, else its blank. */
    private static Object rows(Class<?> type, List<?> rows, Set<Class<?>> building) {
        if (type == List.class) return List.copyOf(rows);
        return rows.isEmpty() ? value(type, Optional.empty(), building) : rows.getFirst();
    }

    /**
     * {@code text} as a component of {@code type}, its blank when nothing was read or it reads as none; a record's
     * blank has every component blank, and is null only for a record that holds itself.
     */
    private static Object value(Class<?> type, Optional<String> text, Set<Class<?>> building) {
        if (type.isRecord()) return building.contains(type) ? null : build(type, Map.of(), building);
        if (type == boolean.class || type == Boolean.class) return text.isPresent();
        if (type == int.class || type == Integer.class) {
            OptionalLong number = text.map(DigitReader::shown).orElse(OptionalLong.empty());
            return number.isPresent() && number.getAsLong() >= Integer.MIN_VALUE
                    && number.getAsLong() <= Integer.MAX_VALUE ? (int) number.getAsLong() : 0;
        }
        if (type == long.class || type == Long.class) {
            return text.map(DigitReader::shown).orElse(OptionalLong.empty()).orElse(0L);
        }
        // Any other number is read as none: its zero, never a null the record's constructor refuses.
        if (type.isPrimitive()) return Array.get(Array.newInstance(type, 1), 0);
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
