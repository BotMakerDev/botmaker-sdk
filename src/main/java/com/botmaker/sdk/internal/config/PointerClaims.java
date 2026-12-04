// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.config;

import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.sdk.api.capture.Place;

import java.util.List;
import java.util.function.Predicate;

/**
 * This desktop's mouse and keyboard, which one run at a time takes over (spec {@code 2026-11-26-run-places-design.md}
 * §3, §4): the lock the SDK pool holds beside {@code Place.desktop()} for a run that takes over, and the lock a run
 * takes before it escalates to the real devices (typed 2026-12-04). Several runs share this desktop while they post
 * their input; none shares the pointer.
 */
public final class PointerClaims {

    private PointerClaims() {}

    /** The lock of this PC's desktop pointer, {@code (POINTER=this-pc)}. */
    public static final Lock LOCK = lock(Place.desktop());

    /** The lock of {@code desktop}'s pointer: its PC's. */
    static Lock lock(Place desktop) {
        return Lock.alone(Scope.of(HostAxis.POINTER, desktop.pc()));
    }

    /**
     * The locks a run dealt {@code place} holds beside it: the pointer for this desktop when the run takes over, and
     * an Android place's instance ({@link PlaceClaims#lock}), so a lone run on it is refused; none for a private
     * display, which is the run's own.
     */
    public static List<Lock> heldWith(Place place, boolean takesOver) {
        if (place.kind() == Place.Kind.DESKTOP) return takesOver ? List.of(lock(place)) : List.of();
        if (place.kind() == Place.Kind.ANDROID) {
            return place.name().isBlank() ? List.of() : List.of(PlaceClaims.lock(place.name()));
        }
        return List.of();
    }

    /**
     * Takes the pointer through {@code locks} ({@code RunLocks::take} in a run), or throws the words that stop the
     * run. A run dealt this desktop to take over holds it already, so its take is granted. The contract's take says no
     * holder, and answers no too when the live runs cannot be read, so the words name no holder and say both.
     */
    public static void claim(Predicate<Lock> locks) {
        if (!locks.test(LOCK)) {
            throw new IllegalStateException("This run now needs the mouse and keyboard, which another run holds (or"
                    + " this PC's runs could not be read); give it a private display or run it alone");
        }
    }
}
