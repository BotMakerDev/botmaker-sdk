// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Retry;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a screen declares beside its inputs, said line by line for read_map's one-screen view (2026-11-30, spec
 * {@code 2026-11-30-screen-model-design.md}): each {@link Mark} with its finder, and each {@link Do} with the input it
 * presses by name, its goals, conditions, order and retry. A pure function of the screen; nothing here reads the game,
 * and a typed value is never named, only the field that types it.
 */
final class ScreenDetail {

    private ScreenDetail() {}

    /**
     * The marks, then the actions of a screen whose own fields are {@code own}, one line each, without indent: each
     * part evaluated alone, its {@code inputs} ({@code own}'s inputs evaluated) naming what an action presses. A part
     * with no value here says nothing.
     */
    static List<String> lines(Map<String, Expr<?>> own, Map<String, Input> inputs) {
        List<String> lines = new ArrayList<>();
        own.forEach((field, part) -> {
            if (part.is(Mark.class)) SdkExprs.value(part.as(Mark.class)).ifPresent(m -> lines.add(mark(field, m)));
        });
        own.forEach((field, part) -> {
            if (part.is(Do.class)) {
                SdkExprs.value(part.as(Do.class)).ifPresent(action -> lines.add(action(inputs, field, action)));
            }
        });
        return lines;
    }

    /** {@code mark title: "Shop"}, or {@code mark ad: shop_ad, absent}. */
    static String mark(String field, Mark mark) {
        return "mark " + field + ": " + mark.label() + (mark.isAbsent() ? ", absent" : "");
    }

    /** {@code do fight: presses fightButton; serves ENOUGH_GOLD; first; takes 40 s}. */
    static String action(Map<String, Input> inputs, String field, Do action) {
        List<String> terms = new ArrayList<>();
        terms.add(action.saying() != null ? "presses the row of " + nameOf(inputs, action.input())
                + " whose words come first in " + orderOf(action.saying().order())
                + "'s list, asking its user to rank the rows when none is listed"
                : action.ranked() == null ? "presses " + nameOf(inputs, action.input())
                : "presses the first shown of " + String.join(", ", action.ranked().ways().stream()
                        .map(way -> nameOf(inputs, way.input()) + " (" + way.constant().name() + ")").toList())
                        + ", in " + orderOf(action.ranked().order()) + "'s order"
                        + (action.ranked().stays().isEmpty() ? "" : ", staying for " + String.join(", ",
                        action.ranked().stays().stream().map(Enum::name).toList()))
                        + (action.spends() ? ", a way spent for the run when \"" + action.ranked().spentIf().text()
                        + "\" shows" : ""));
        if (!action.serves().isEmpty()) terms.add("serves " + said(action.serves()));
        if (!action.goalNeeds().isEmpty()) terms.add("needs goals " + said(action.goalNeeds()));
        if (!action.conditionNeeds().isEmpty()) terms.add("needs " + said(action.conditionNeeds()));
        if (action.isFirst()) terms.add("first");
        if (action.isLast()) terms.add("last");
        if (!action.over().isEmpty()) terms.add("over " + action.over().size() + " other action(s)");
        if (action.isOnSight()) terms.add("on sight");
        if (action.every() != null) terms.add("every " + said(action.every()));
        if (action.daily() != null) terms.add("daily at " + action.daily().at());
        if (action.isOnce()) terms.add("once");
        if (action.until() != null) terms.add("until " + said(List.of(action.until())));
        if (action.checks() != null) terms.add("checks " + said(List.of(action.checks())));
        if (action.onFail() != Retry.DEFAULT) terms.add("on fail " + action.onFail());
        if (action.takes() != null) terms.add("takes " + action.takes().toSeconds() + " s");
        if (action.then() != null) terms.add("then calls a bot");
        if (action.ifShown() != null) terms.add("if \"" + action.ifShown().text() + "\" shown, "
                + (action.answeredBy() != null ? "calls a bot and presses again" : "calls no bot: answeredBy is missing"));
        else if (action.isIfUnmet()) terms.add(action.answeredBy() != null
                ? "if its goal stays unmet, calls a bot and presses again" : "ifUnmet calls no bot: answeredBy is missing");
        else if (action.answeredBy() != null) terms.add("answeredBy names a bot but no ifShown words");
        return "do " + field + ": " + String.join("; ", terms);
    }

    /** The parameter ranking a press's ways or rows, as its method reference, else {@code ?}. */
    private static String orderOf(Params.Of<?, ?> order) {
        String reference = ScreenTypes.referenceOf(order);
        return reference.isEmpty() ? "?" : reference;
    }

    /** The field of {@code inputs} holding {@code input}, by identity, else {@code ?}. */
    private static String nameOf(Map<String, Input> inputs, Input input) {
        for (Map.Entry<String, Input> entry : inputs.entrySet()) {
            Input held = entry.getValue();
            // A text field is pressed through its button view, an equal copy rather than the same object.
            if (held.equals(input) || held instanceof TextField typed && typed.button().equals(input)) {
                return entry.getKey();
            }
        }
        return "?";
    }

    private static String said(List<? extends Condition> conditions) {
        return String.join(", ", conditions.stream().map(ScreenDetail::one).toList());
    }

    /** A goal by its check's name, a condition by its own; {@code a check} or {@code a goal} when it has none. */
    private static String one(Condition condition) {
        Condition named = condition instanceof Goal.Of goal ? goal.check() : condition;
        String source = ScreenTypes.sourceOf(named);
        if (!source.isEmpty()) return source;
        return condition instanceof Goal ? "a goal" : "a check";
    }

    /** {@code 30 s} under a minute, else {@code 5 min}. */
    private static String said(Duration time) {
        return time.compareTo(Duration.ofMinutes(1)) < 0 ? time.toSeconds() + " s" : time.toMinutes() + " min";
    }
}
