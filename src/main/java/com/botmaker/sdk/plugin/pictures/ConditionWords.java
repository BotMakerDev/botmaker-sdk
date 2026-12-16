// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * How a condition the bot wrote reads to a person, off its calls (plan {@code 2026-12-14-tools-read-expr-parts.md}
 * phase 2b), in the words {@code ScreenTypes.sourceOf} gives an evaluated one: a method reference as written, {@code
 * Firestone::eventOn}; a test of a fact, {@code Progress::gold at least 5}; {@code ""} for one it cannot say. The
 * condition is never asked.
 */
public final class ConditionWords {

    private static final Ref.Of1<Params.Of<Object, Object>, Need.When<Object>> WHEN = Need::when;
    private static final Ref.Of2<Need.When<Object>, Object, Condition> AT_LEAST = Need.When::atLeast;
    private static final Ref.Of2<Need.When<Object>, Object, Condition> AT_MOST = Need.When::atMost;
    private static final Ref.Of2<Need.When<Object>, Object, Condition> IS = Need.When::is;
    private static final Ref.Of1<Need.When<Object>, Condition> IS_TRUE = Need.When::isTrue;
    private static final Ref.Of1<Need.When<Object>, Condition> IS_SET = Need.When::isSet;
    private static final Ref.Of1<Need.When<Object>, Condition> IS_UNSET = Need.When::isUnset;
    private static final Ref.Of2<Need.When<Object>, Params.Of<Object, Object>, Condition> SAME_AS =
            Need.When::sameAs;
    private static final Ref.Of2<Params.Of<Object, Integer>, Integer, Condition> NEED_AT_LEAST = Need::atLeast;
    private static final Ref.Of2<Params.Of<Object, Integer>, Integer, Condition> NEED_AT_MOST = Need::atMost;
    private static final Ref.Of1<Params.Of<Object, Boolean>, Condition> NEED_IS = Need::is;
    private static final Ref.Of2<Params.Of<Object, Integer>, Integer, Condition> NEED_EQUAL_TO = Need::equalTo;

    /** {@code Need}'s own tests of a fact and a value, by the words between them. */
    private static final Map<Ref, String> TESTS = Map.of(NEED_AT_LEAST, " at least ", NEED_AT_MOST, " at most ",
            NEED_EQUAL_TO, " is ");

    private ConditionWords() {}

    /** {@code condition} in words; {@code ""} when none is written or it cannot be said. */
    public static String of(Optional<? extends Expr<?>> condition) {
        return condition.map(ConditionWords::of).orElse("");
    }

    /** {@code condition} in words; {@code ""} when it cannot be said. */
    public static String of(Expr<?> condition) {
        // A method reference, or a constant, as written.
        Optional<String> written = condition.label();
        if (written.isPresent()) return written.get();
        // A test the host reads as a value, Need's declared shapes: a plain one, no method of the bot's in it.
        if (!condition.has((Ref) WHEN) && SdkExprs.value(condition).orElse(null) instanceof BooleanSupplier plain) {
            return ScreenTypes.sourceOf(plain);
        }
        Optional<String> fact = condition.args(WHEN).stream().findFirst().flatMap(Expr::label);
        if (fact.isPresent()) {
            String f = fact.get();
            if (condition.has((Ref) AT_LEAST)) return f + " at least " + value(condition, AT_LEAST);
            if (condition.has((Ref) AT_MOST)) return f + " at most " + value(condition, AT_MOST);
            if (condition.has((Ref) IS)) return f + " is " + value(condition, IS);
            if (condition.has((Ref) IS_TRUE)) return f + " is true";
            if (condition.has((Ref) IS_SET)) return f + " is set";
            if (condition.has((Ref) IS_UNSET)) return f + " is unset";
            if (condition.has((Ref) SAME_AS)) {
                return f + " is the same as " + condition.args(SAME_AS).stream().findFirst().flatMap(Expr::label)
                        .orElse("?");
            }
            return "";
        }
        for (Map.Entry<Ref, String> test : TESTS.entrySet()) {
            List<Expr<?>> args = condition.args(test.getKey());
            if (args.size() == 2) return args.getFirst().label().orElse("?") + test.getValue() + said(args.get(1));
        }
        List<Expr<?>> is = condition.args(NEED_IS);
        return is.isEmpty() ? "" : is.getFirst().label().orElse("?") + " is true";
    }

    private static String value(Expr<?> condition, Ref test) {
        List<Expr<?>> args = condition.args(test);
        return args.isEmpty() ? "?" : said(args.getFirst());
    }

    /** A test's value as {@code sourceOf} says it: a text quoted, anything else as it prints. */
    private static String said(Expr<?> value) {
        return SdkExprs.value(value).map(v -> v instanceof String text ? "\"" + text + "\"" : String.valueOf(v))
                .or(value::label).orElse("?");
    }
}
