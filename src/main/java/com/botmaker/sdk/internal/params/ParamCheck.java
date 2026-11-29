// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;

import java.util.Objects;
import java.util.Optional;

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
 * @param value  the limit, or the value wanted; {@code null} for {@link Test#IS_TRUE}
 * @param byNeed whether it was written {@code Need.atLeast(Progress::gold, 5)} rather than through {@code Need.when}:
 *               the same test, kept apart only so each is written back as it was (2026-11-06)
 */
public record ParamCheck(Need.When<?> when, Test test, Object value, boolean byNeed) implements Condition {

    /** How a parameter's value is tested: one per link of {@code Need.When}. */
    public enum Test { AT_LEAST, AT_MOST, IS, IS_TRUE, IS_SET }

    public ParamCheck {
        Objects.requireNonNull(when, "when");
        Objects.requireNonNull(test, "test");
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
        Object known = known().orElseThrow(() -> new IllegalStateException("the parameter has no value"));
        return switch (test) {
            case AT_LEAST -> ((Comparable) known).compareTo(value) >= 0;
            case AT_MOST -> ((Comparable) known).compareTo(value) <= 0;
            case IS -> known.equals(value);
            case IS_TRUE -> (Boolean) known;
            case IS_SET -> true;
        };
    }

    @SuppressWarnings("unchecked")
    private Optional<Object> known() {
        return Params.known((Params.Of<Object, Object>) when.parameter());
    }
}
