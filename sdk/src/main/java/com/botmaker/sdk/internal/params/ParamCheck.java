// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.ShapeField;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * What {@code Need.when(Progress::gold).atLeast(5)} answers: one test of one parameter's value, read each time it
 * is asked. A value that is unknown, stale, {@code null}, cannot be read or cannot be compared answers unknown, which
 * never closes a way.
 *
 * <p>A value, equal by what it tests, so the editor reads the chain into one and writes it back by the link that
 * rebuilds it equal ({@code ScreenTypes}).
 *
 * @param when   the parameter tested
 * @param test   how its value is tested
 * @param value  the limit, the value wanted, or for {@link Test#SAME_AS} the other parameter; {@code null} for
 *               {@link Test#IS_TRUE}, {@link Test#IS_SET} and {@link Test#IS_UNSET}
 * @param byNeed whether it was written {@code Need.atLeast(Progress::gold, 5)} rather than through {@code Need.when}:
 *               the same test, kept apart only so each is written back as it was (2026-11-06)
 */
public record ParamCheck(Need.When<?> when, Test test, Object value, boolean byNeed) implements Condition {

    /** How a parameter's value is tested: one per link of {@code Need.When}. */
    public enum Test { AT_LEAST, AT_MOST, IS, IS_TRUE, IS_SET, IS_UNSET, SAME_AS, HAS }

    /**
     * What {@link Test#HAS} looks for in a list of rows (2026-11-29): a row whose {@code component} equals
     * {@code value}'s value, the pair {@code Pick.where} takes.
     */
    public record RowMatch(ShapeField.Accessor<?, ?> component, Params.Of<?, ?> value) {
        public RowMatch {
            Objects.requireNonNull(component, "component");
            Objects.requireNonNull(value, "value");
        }
    }

    public ParamCheck {
        Objects.requireNonNull(when, "when");
        Objects.requireNonNull(test, "test");
        if (test == Test.HAS && !(value instanceof RowMatch)) {
            throw new IllegalArgumentException("A row test names a row's component and a parameter");
        }
        if (test == Test.SAME_AS && !(value instanceof Params.Of<?, ?>)) {
            throw new IllegalArgumentException("A same-as test names the other parameter");
        }
    }

    /** The parameter {@link Test#SAME_AS} compares with, or null for any other test. */
    public Params.Of<?, ?> other() {
        return test == Test.SAME_AS ? (Params.Of<?, ?>) value : null;
    }

    /** The row's component {@link Test#HAS} compares, or null for any other test. */
    public ShapeField.Accessor<?, ?> rowComponent() {
        return value instanceof RowMatch(var component, var parameter) ? component : null;
    }

    /** The parameter whose value {@link Test#HAS} looks for, or null for any other test. */
    public Params.Of<?, ?> rowValue() {
        return value instanceof RowMatch(var component, var parameter) ? parameter : null;
    }

    /** A test written through {@code Need.when}. */
    public ParamCheck(Need.When<?> when, Test test, Object value) {
        this(when, test, value, false);
    }

    @Override
    public Answer answer() {
        return Condition.of(this::holds).answer();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private boolean holds() {
        // Set or not is answered even of no value: a blank one, a login not dealt, is a no, not an unknown.
        if (test == Test.IS_SET) return known().filter(value -> !String.valueOf(value).isBlank()).isPresent();
        if (test == Test.IS_UNSET) return known().filter(value -> !String.valueOf(value).isBlank()).isEmpty();
        Object known = known().orElseThrow(() -> new IllegalStateException("the parameter has no value"));
        return switch (test) {
            case AT_LEAST -> ((Comparable) known).compareTo(value) >= 0;
            case AT_MOST -> ((Comparable) known).compareTo(value) <= 0;
            case IS -> known.equals(value);
            case IS_TRUE -> (Boolean) known;
            case IS_SET, IS_UNSET -> true;
            case SAME_AS -> text(known).equals(text(Params.known((Params.Of<Object, Object>) value)
                    .orElseThrow(() -> new IllegalStateException("the other parameter has no value"))));
            case HAS -> has((List<?>) known, (RowMatch) value);
        };
    }

    /** {@code value} as stripped text; a blank one is no value yet, as {@code isSet} says, so it answers unknown. */
    private static String text(Object value) {
        String text = String.valueOf(value).strip();
        if (text.isEmpty()) throw new IllegalStateException("the parameter is blank");
        return text;
    }

    /** Whether a row's component, as text, is the parameter's value; an unknown parameter answers unknown. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean has(List<?> rows, RowMatch match) {
        Object wanted = Params.known((Params.Of<Object, Object>) match.value())
                .orElseThrow(() -> new IllegalStateException("the parameter has no value"));
        String text = String.valueOf(wanted).strip();
        // A blank value is one not dealt yet, as isSet says: no row's blank field matches it.
        if (text.isEmpty()) throw new IllegalStateException("the parameter is blank");
        Function component = match.component();
        return rows.stream().filter(Objects::nonNull).map(component::apply)
                .anyMatch(field -> field != null && text.equals(field.toString().strip()));
    }

    @SuppressWarnings("unchecked")
    private Optional<Object> known() {
        return Params.known((Params.Of<Object, Object>) when.parameter());
    }
}
