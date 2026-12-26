// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.screens.Do;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The ways of {@link Do#pressFirst ranked presses} this run has spent ({@link Do#spentIf}), and the way pressed last.
 * A run is one process, so they live as long as it does; every ranked press, on any screen, skips a spent way. A
 * constant is kept by its enum's class name and its own name, so a bot's class loaded twice still matches.
 */
public final class SpentWays {

    private static final Set<String> SPENT = ConcurrentHashMap.newKeySet();
    private static volatile Enum<?> last;

    private SpentWays() {}

    /** Remembers {@code constant} as the way a ranked press pressed last. */
    public static void pressed(Enum<?> constant) {
        last = constant;
    }

    /**
     * Spends the way pressed last, for the rest of the run: the way spent, empty when none was pressed or it was spent
     * already.
     */
    public static Optional<Enum<?>> spendLast() {
        Enum<?> constant = last;
        return constant != null && SPENT.add(key(constant)) ? Optional.of(constant) : Optional.empty();
    }

    /** Whether {@code constant}'s way is spent for this run. */
    public static boolean spent(Enum<?> constant) {
        return SPENT.contains(key(constant));
    }

    /**
     * {@code order}, a ranked press's parameter value, without the constants spent for this run: a spent way is not
     * tried, and a spent stay cuts nothing. A value that is no list is given back as it is.
     */
    public static Object unspent(Object order) {
        if (!(order instanceof List<?> names)) return order;
        return names.stream().filter(name -> !(name instanceof Enum<?> constant && spent(constant))).toList();
    }

    /** Forgets every spent way and the last pressed, as a new run starts; for tests. */
    public static void forget() {
        SPENT.clear();
        last = null;
    }

    private static String key(Enum<?> constant) {
        return constant.getDeclaringClass().getName() + "#" + constant.name();
    }
}
