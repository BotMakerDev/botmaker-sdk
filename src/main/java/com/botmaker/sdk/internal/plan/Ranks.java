// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.screens.Do;

import java.util.ArrayList;
import java.util.List;

/** The ways of a {@link Do#pressFirst ranked press}, in the order its parameter gives. */
public final class Ranks {

    private Ranks() {}

    /**
     * {@code ways} in the order {@code order}, the parameter's value, names them: a constant it names twice comes once,
     * one no way has is skipped, and a way it leaves out is never tried. A constant matches by its enum's class name and
     * its own name, so a bot's class loaded twice still matches. Empty when the value is no list.
     */
    public static List<Do.Way> inOrder(Object order, List<Do.Way> ways) {
        if (!(order instanceof List<?> names)) return List.of();
        List<Do.Way> ranked = new ArrayList<>();
        for (Object name : names) {
            if (!(name instanceof Enum<?> constant)) continue;
            ways.stream().filter(way -> same(way.constant(), constant) && !ranked.contains(way)).findFirst()
                    .ifPresent(ranked::add);
        }
        return ranked;
    }

    /**
     * {@link #inOrder} of {@code ranked}'s ways, cut where the order names a constant whose way is the screen itself
     * ({@link Do#staysFor}): the ways ranked above it only. A stay the order leaves out cuts nothing.
     */
    public static List<Do.Way> before(Object order, Do.Ranked ranked) {
        if (!(order instanceof List<?> names)) return List.of();
        List<Object> kept = new ArrayList<>();
        for (Object name : names) {
            if (name instanceof Enum<?> constant && ranked.stays().stream().anyMatch(stay -> same(stay, constant))) {
                break;
            }
            kept.add(name);
        }
        return inOrder(kept, ranked.ways());
    }

    private static boolean same(Enum<?> a, Enum<?> b) {
        return a.name().equals(b.name()) && a.getDeclaringClass().getName().equals(b.getDeclaringClass().getName());
    }
}
