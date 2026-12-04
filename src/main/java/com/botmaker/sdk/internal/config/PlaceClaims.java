// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.config;

import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.sdk.internal.capture.AutoCapture;
import com.botmaker.sdk.internal.plan.DoneKey;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * What a run that was dealt nothing takes before its first click (spec {@code 2026-11-26-run-places-design.md} §5): the
 * emulator instance it plays on, as a lock of {@link HostAxis#INSTANCE} (typed 2026-12-04), the lock the SDK pool's
 * row of that instance holds too ({@link PointerClaims#heldWith}). So a ▶ Run on an instance a pooled run plays is
 * refused, and a deal skips an instance a lone run plays.
 */
public final class PlaceClaims {

    private PlaceClaims() {}

    /** The lock of {@code instance}: one run plays there at a time. */
    public static Lock lock(String instance) {
        return Lock.alone(Scope.of(HostAxis.INSTANCE, instance));
    }

    /**
     * The instance a run that {@code decision} answered for takes, or empty: none when the host named it
     * ({@code botmaker.capture.emulator}, a host that holds it, such as the Emulators window's sign-in), when it was
     * dealt one (its row holds it), or when it reads no emulator.
     */
    public static Optional<String> toClaim(AutoCapture.Inputs in, AutoCapture.Decision decision) {
        if (in.emulatorProperty() != null && !in.emulatorProperty().isBlank()) return Optional.empty();
        if (!AutoCapture.android(in.dealt()).isEmpty()) return Optional.empty();
        if (!(decision instanceof AutoCapture.Decision.Fixed fixed)) return Optional.empty();
        String instance = DoneKey.instance(fixed.source());
        return instance.isEmpty() ? Optional.empty() : Optional.of(instance);
    }

    /**
     * Takes {@code instance} through {@code locks} ({@code RunLocks::take} in a run), or throws the words that stop the
     * run: another run plays there. The contract's take says no holder, and answers no too when the live runs cannot
     * be read, so the words name no holder and say both.
     */
    public static void claim(String instance, Predicate<Lock> locks) {
        if (!locks.test(lock(instance))) {
            throw new IllegalStateException(instance + " is played by another run, or this PC's runs could not be"
                    + " read; stop it, or run on another instance");
        }
    }
}
