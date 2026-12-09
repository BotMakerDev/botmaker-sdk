// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Keep;
import com.botmaker.sdk.api.screens.Answer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * What goals keep the first time they hold ({@link Goal#keeps}, 2026-12-09): a goal met by what the game says, while it
 * applies, writes its {@code from} fact's value into its {@code into} fact when that one has no value yet. Kept once: a
 * value there is never written over, whatever is read later.
 */
final class Keeps {

    private Keeps() {}

    /**
     * Keeps what each of {@code goals} keeps, each answered by {@code met} (what the game says, never what a press was
     * assumed to do); the facts written, as {@code into ← from}, in the goals' order.
     */
    static List<String> apply(Collection<Goal> goals, Function<Goal, Answer> met) {
        List<String> kept = new ArrayList<>();
        for (Goal goal : goals) {
            Keep keep = goal.keeps();
            if (keep == null || goal.applies() == Answer.NO || met.apply(goal) != Answer.YES) continue;
            if (known(keep.into()).isPresent()) continue;
            Optional<Object> value = known(keep.from());
            if (value.isEmpty()) continue;
            try {
                set(keep.into(), value.get());
            } catch (IllegalArgumentException notKept) {
                // A reference to no parameter, or one that changes outside a run: nothing a run can keep.
                continue;
            }
            kept.add(name(keep.into()) + " ← " + name(keep.from()));
        }
        return List.copyOf(kept);
    }

    /** The fact's value, when known and not blank as text: a blank one is no value yet, as {@code isSet} says. */
    @SuppressWarnings("unchecked")
    private static Optional<Object> known(Params.Of<?, ?> fact) {
        try {
            return Params.known((Params.Of<Object, Object>) fact).filter(value -> !String.valueOf(value).isBlank());
        } catch (IllegalArgumentException noParameter) {
            // A reference to no parameter keeps nothing: never known, never written.
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    private static void set(Params.Of<?, ?> fact, Object value) {
        Params.set((Params.Of<Object, Object>) fact, value);
    }

    private static String name(Params.Of<?, ?> fact) {
        try {
            return ParamsMemory.parameterOf(fact).getName();
        } catch (IllegalArgumentException noParameter) {
            return "?";
        }
    }
}
