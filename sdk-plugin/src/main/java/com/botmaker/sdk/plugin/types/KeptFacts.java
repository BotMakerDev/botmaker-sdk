// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * What a check answers over values already read, with no run: those the last runs kept, or what a frame shows. A fact
 * is keyed as a check names it, {@code Progress::gold}. An answer is never surer than a run's: a value nobody has, or
 * one that does not read, answers unknown.
 */
public final class KeptFacts {

    /** No value read: every check of facts answers unknown. */
    public static final KeptFacts NONE = new KeptFacts(Map.of());

    /** One value: null when no run read it; when it was read, null when that is now; how long it holds, null for ever. */
    private record Kept(String value, Instant at, Duration holds) {

        /** Whether it is past what the readout feeding it holds, as a run counts it. */
        boolean old(Instant now) {
            return at != null && holds != null && Duration.between(at, now).compareTo(holds) > 0;
        }
    }

    /**
     * What a check answered over the values kept.
     *
     * @param answer what it answers over them, however old they are
     * @param at     when the oldest of them was read; empty when none tells
     * @param old    whether one is too old for a run to count, so {@code answer} is what was, not what is
     * @param unread whether a fact it tests was read by no run yet
     */
    public record Reading(Answer answer, Optional<Instant> at, boolean old, boolean unread) {}

    private final Map<String, Kept> facts;

    private KeptFacts(Map<String, Kept> facts) {
        this.facts = facts;
    }

    /** {@code values} as read now, each by its fact; one missing is unknown. */
    public static KeptFacts seen(Map<String, String> values) {
        Map<String, Kept> facts = new HashMap<>();
        values.forEach((fact, value) -> facts.put(fact, new Kept(value, null, null)));
        return new KeptFacts(facts);
    }

    /**
     * The values {@code parameters} hold, each kept for as long as the readouts of {@code map} feeding it say, the
     * shortest, as a run counts it: one no readout feeds never grows old.
     */
    public static KeptFacts of(List<RunParameter> parameters, ScreenGraph map) {
        Map<String, Duration> holds = new HashMap<>();
        map.screens().values().forEach(screen -> screen.readouts().values().forEach(readout -> {
            Duration each = readout.staleAfter() != null ? readout.staleAfter() : Readout.READING_HOLDS;
            holds.merge(ScreenTypes.factOf(readout), each, (a, b) -> a.compareTo(b) <= 0 ? a : b);
        }));
        Map<String, Kept> facts = new HashMap<>();
        for (RunParameter each : parameters) {
            String fact = each.group() + "::" + each.name();
            // A value with no time is the one the bot starts with, which no run read off the game.
            facts.put(fact, new Kept(each.keptAt().isPresent() ? each.value() : null, each.keptAt().orElse(null),
                    holds.get(fact)));
        }
        return new KeptFacts(facts);
    }

    /** What {@code check} answers over these values: only a check built of facts answers; any other, unknown. */
    public Answer answer(BooleanSupplier check) {
        return switch (check) {
            case ParamCheck param -> param(param);
            case Condition.Not not -> switch (answer(not.condition())) {
                case YES -> Answer.NO;
                case NO -> Answer.YES;
                case UNKNOWN -> Answer.UNKNOWN;
            };
            case Condition.All all -> all(all.conditions(), Answer.NO, Answer.YES);
            case Condition.Any any -> all(any.conditions(), Answer.YES, Answer.NO);
            case Condition.Xor xor -> xor(xor.conditions());
            case null, default -> Answer.UNKNOWN;
        };
    }

    /** {@link #answer}, with when it was read and whether that still counts at {@code now}. */
    public Reading reading(BooleanSupplier check, Instant now) {
        List<Kept> read = factsOf(check).stream().map(facts::get).filter(Objects::nonNull).toList();
        return new Reading(answer(check), read.stream().map(Kept::at).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()), read.stream().anyMatch(kept -> kept.old(now)),
                read.stream().anyMatch(kept -> kept.value() == null));
    }

    /** The facts {@code check} reads, as it names them. */
    public static Set<String> factsOf(BooleanSupplier check) {
        Set<String> out = new LinkedHashSet<>();
        switch (check) {
            case ParamCheck param -> {
                out.add(ScreenTypes.factOf(param));
                if (param.other() != null) out.add(ScreenTypes.referenceOf(param.other()));
            }
            case Condition.Not not -> out.addAll(factsOf(not.condition()));
            case Condition.All all -> all.conditions().forEach(each -> out.addAll(factsOf(each)));
            case Condition.Any any -> any.conditions().forEach(each -> out.addAll(factsOf(each)));
            case Condition.Xor xor -> xor.conditions().forEach(each -> out.addAll(factsOf(each)));
            case null, default -> { }
        }
        return out;
    }

    /** {@code decides} as soon as one answers it, else unknown when one is unknown, else {@code otherwise}. */
    private Answer all(List<Condition> conditions, Answer decides, Answer otherwise) {
        boolean unknown = false;
        for (Condition each : conditions) {
            Answer one = answer(each);
            if (one == decides) return decides;
            unknown |= one == Answer.UNKNOWN;
        }
        return unknown ? Answer.UNKNOWN : otherwise;
    }

    /** Whether an odd number of {@code conditions} say yes: unknown as soon as one is. */
    private Answer xor(List<Condition> conditions) {
        boolean odd = false;
        for (Condition each : conditions) {
            Answer one = answer(each);
            if (one == Answer.UNKNOWN) return Answer.UNKNOWN;
            odd ^= one == Answer.YES;
        }
        return Answer.of(odd);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Answer param(ParamCheck check) {
        Kept kept = facts.get(ScreenTypes.factOf(check));
        if (kept == null) return Answer.UNKNOWN;
        String text = kept.value() == null ? "" : kept.value().strip();
        // Set or not is answered even of no value, as a run answers it.
        if (check.test() == ParamCheck.Test.IS_SET) return Answer.of(!text.isEmpty());
        if (check.test() == ParamCheck.Test.IS_UNSET) return Answer.of(text.isEmpty());
        if (kept.value() == null) return Answer.UNKNOWN;
        if (check.test() == ParamCheck.Test.SAME_AS) {
            Kept other = facts.get(ScreenTypes.referenceOf(check.other()));
            if (other == null || other.value() == null || other.value().isBlank() || text.isEmpty()) {
                return Answer.UNKNOWN;
            }
            return Answer.of(text.equals(other.value().strip()));
        }
        Object known = read(check, text);
        if (known == null) return Answer.UNKNOWN;
        return switch (check.test()) {
            case AT_LEAST -> Answer.of(((Comparable) known).compareTo(check.value()) >= 0);
            case AT_MOST -> Answer.of(((Comparable) known).compareTo(check.value()) <= 0);
            case IS -> Answer.of(known.equals(check.value()));
            case IS_TRUE -> Answer.of((Boolean) known);
            // The first three are answered above; the rows of a list are kept as text, which names no component.
            case IS_SET, IS_UNSET, SAME_AS, HAS -> Answer.UNKNOWN;
        };
    }

    /** {@code text} as the kind of value {@code check} compares with; null when it does not read as one. */
    private static Object read(ParamCheck check, String text) {
        try {
            return switch (check.value()) {
                case Integer ignored -> Integer.valueOf(text.replace(",", ""));
                case Long ignored -> Long.valueOf(text.replace(",", ""));
                case String ignored -> text;
                case null -> check.test() == ParamCheck.Test.IS_TRUE && (text.equalsIgnoreCase("true")
                        || text.equalsIgnoreCase("false")) ? Boolean.valueOf(text) : null;
                default -> null;
            };
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }
}
