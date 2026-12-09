// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.plan;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.params.ParamCheck.Test;
import com.botmaker.bot.params.ParamsMemory;

import java.util.Objects;

/**
 * What a goal or an action needs of a fact, named by its method: {@code Goal.of(Need.atLeast(Progress::gold, 100))}. A
 * limit of another type than the fact's does not compile: a {@code long} fact takes {@code 100L}. A fact unknown or
 * stale answers unknown, and each call refuses what is no parameter at once, a lambda too, which could never answer.
 *
 * <p>For a goal or an action's needs. An input's {@code .when} takes {@link #when}, which Studio's map reads:
 * {@code Shop.buy.when(Need.when(Progress::level).atLeast(5))}. It was {@code Params.when} until 2026-11-29, when
 * {@code Params} moved to bot-api, which names no {@link Condition}.
 */
public final class Need {

    private Need() {}

    /** Starts a condition on the parameter, for a {@code .when(…)}. */
    public static <G, T> When<T> when(Params.Of<G, T> parameter) {
        return new When<>(Objects.requireNonNull(parameter, "parameter"));
    }

    /** Yes when the fact is {@code limit} or more. */
    public static <G, T extends Number & Comparable<T>> Condition atLeast(Params.Of<G, T> fact, T limit) {
        return test(fact, Test.AT_LEAST, Objects.requireNonNull(limit, "limit"));
    }

    /** Yes when the fact is {@code limit} or less. */
    public static <G, T extends Number & Comparable<T>> Condition atMost(Params.Of<G, T> fact, T limit) {
        return test(fact, Test.AT_MOST, Objects.requireNonNull(limit, "limit"));
    }

    /** Yes when the fact is more than {@code limit}. */
    public static <G, T extends Number & Comparable<T>> Condition above(Params.Of<G, T> fact, T limit) {
        return Condition.not(atMost(fact, limit));
    }

    /** Yes when the fact is less than {@code limit}. */
    public static <G, T extends Number & Comparable<T>> Condition below(Params.Of<G, T> fact, T limit) {
        return Condition.not(atLeast(fact, limit));
    }

    /** Yes when the fact is true. */
    public static <G> Condition is(Params.Of<G, Boolean> fact) {
        return test(fact, Test.IS_TRUE, null);
    }

    /** Yes when the fact is false. */
    public static <G> Condition not(Params.Of<G, Boolean> fact) {
        return Condition.not(is(fact));
    }

    /** Yes when the fact equals {@code wanted}: a number, a text, an enum constant or a time. */
    public static <G, T extends Comparable<? super T>> Condition equalTo(Params.Of<G, T> fact, T wanted) {
        return test(fact, Test.IS, Objects.requireNonNull(wanted, "wanted"));
    }

    /** The test, marked as written by {@code Need} so Studio writes it back so; a fact no parameter names is refused. */
    private static <G, T> Condition test(Params.Of<G, T> fact, Test test, Object value) {
        ParamsMemory.parameterOf(fact);
        return new ParamCheck(when(fact), test, value, true);
    }

    /**
     * A condition on one parameter's value, started: each link finishes one, read each time it is asked. A value that
     * is unknown, stale, {@code null}, cannot be read or cannot be compared answers unknown, which never closes a way.
     * Equal by the parameter it names.
     */
    public static final class When<T> {

        private final Params.Of<?, T> parameter;

        private When(Params.Of<?, T> parameter) {
            this.parameter = parameter;
        }

        /** The parameter this condition tests. */
        public Params.Of<?, T> parameter() {
            return parameter;
        }

        /** Holds when the value is {@code limit} or above. */
        public Condition atLeast(T limit) {
            return new ParamCheck(this, Test.AT_LEAST, limit);
        }

        /** Holds when the value is {@code limit} or below. */
        public Condition atMost(T limit) {
            return new ParamCheck(this, Test.AT_MOST, limit);
        }

        /** Holds when the value equals {@code wanted}. */
        public Condition is(T wanted) {
            return new ParamCheck(this, Test.IS, wanted);
        }

        /** Holds when the value is {@code true}. */
        public Condition isTrue() {
            return new ParamCheck(this, Test.IS_TRUE, null);
        }

        /**
         * Holds when the parameter has a value that is not blank as text: a login dealt, {@code
         * Need.when(Login::code).isSet()}; no when it is null or blank (2026-11-17).
         */
        public Condition isSet() {
            return new ParamCheck(this, Test.IS_SET, null);
        }

        /**
         * Holds when the parameter has no value, or a blank one: the opposite of {@link #isSet()}, a fact nothing has
         * kept yet, {@code Need.when(Progress::boundGameId).isUnset()} (2026-12-09).
         */
        public Condition isUnset() {
            return new ParamCheck(this, Test.IS_UNSET, null);
        }

        /**
         * Holds when the parameter's value and {@code other}'s are equal as stripped text: the game ID read now and the
         * one kept when the link held, {@code Need.when(Progress::gameId).sameAs(Progress::boundGameId)}; unknown while
         * either has no value or a blank one (2026-12-09).
         */
        public <G> Condition sameAs(Params.Of<G, T> other) {
            return new ParamCheck(this, Test.SAME_AS, Objects.requireNonNull(other, "other"));
        }

        /**
         * Holds when a row of the list has {@code value}'s value in {@code component} (2026-11-29), the pair {@code
         * Pick.where} takes: {@code Need.when(Progress::accounts).has(Shapes.GoogleAccount::email, Account::login)}.
         * Each row's component and the value are compared as text, stripped; unknown while either is.
         */
        public <S, U, G> Condition has(ShapeField.Accessor<S, U> component, Params.Of<G, U> value) {
            return new ParamCheck(this, Test.HAS, new ParamCheck.RowMatch(component, value));
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof When<?> when && parameter.equals(when.parameter);
        }

        @Override
        public int hashCode() {
            return parameter.hashCode();
        }
    }
}
