// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.screens.Do;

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

    /** Spends the way pressed last, for the rest of the run: the way spent, empty when none was pressed. */
    public static Optional<Enum<?>> spendLast() {
        Enum<?> constant = last;
        if (constant == null) return Optional.empty();
        SPENT.add(key(constant));
        return Optional.of(constant);
    }

    /** Whether {@code constant}'s way is spent for this run. */
    public static boolean spent(Enum<?> constant) {
        return SPENT.contains(key(constant));
    }

    /** Forgets every spent way and the last pressed, as a new run starts; for tests. */
    static void forget() {
        SPENT.clear();
        last = null;
    }

    private static String key(Enum<?> constant) {
        return constant.getDeclaringClass().getName() + "#" + constant.name();
    }
}
