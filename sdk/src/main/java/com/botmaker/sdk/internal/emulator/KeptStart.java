// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.EmulatorReadiness;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptDevices;
import com.botmaker.shared.emulator.reference.KeptUpgrade;
import com.botmaker.shared.emulator.reference.KeptUpgrade.Upgrade;
import com.botmaker.shared.emulator.reference.ReferenceBoot;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * A run's kept device made ready before its game starts (2026-12-08, spec {@code 2026-12-08-kept-devices-design.md}
 * § Versions and upgrades): booted, its drift repair waited for ({@link ReferenceBoot#awaitRepair}), and upgraded in
 * place to the version of the reference the bot names ({@link KeptUpgrade}). The run holds the device already, dealt
 * or claimed, so no other run is on it while it is upgraded; its game is not started yet.
 */
public final class KeptStart {

    private KeptStart() {}

    /** The steps {@link #ready} takes, so a test answers them without a device. */
    interface Steps {
        /** The kept device the instance {@code instance} is, if it is one. */
        Optional<KeptDevice> keptOf(String instance);

        /** Boots {@code device} when it is down and waits until it answers; why not, when it did not come up. */
        Optional<String> up(KeptDevice device, Consumer<String> say);

        /** Waits for the drift repair after {@code device}'s start. */
        void awaitRepair(KeptDevice device) throws InterruptedException;

        /** Upgrades {@code device} to {@code wanted}. */
        Upgrade upgrade(KeptDevice device, ReferenceDevice wanted, Consumer<String> say);
    }

    /** The steps on this PC's devices. */
    static final Steps REAL = new Steps() {
        @Override
        public Optional<KeptDevice> keptOf(String instance) {
            return KeptDevices.keptOf(instance);
        }

        @Override
        public Optional<String> up(KeptDevice device, Consumer<String> say) {
            return EmulatorInstances.forApp(device.avd())
                    .map(instance -> EmulatorReadiness.bringUp(instance, say).isPresent()
                            ? Optional.<String>empty()
                            : Optional.of(EmulatorReadiness.notReady(instance)))
                    .orElseGet(() -> Optional.of(device.shownName() + " (" + device.avd()
                            + ") is not among this PC's emulators"));
        }

        @Override
        public void awaitRepair(KeptDevice device) throws InterruptedException {
            ReferenceBoot.awaitRepair(device.avd());
        }

        @Override
        public Upgrade upgrade(KeptDevice device, ReferenceDevice wanted, Consumer<String> say) {
            return KeptUpgrade.to(device, wanted, say);
        }
    };

    /**
     * Readies {@code instance} when it is a kept device, for a bot naming {@code wanted} (drawn by its renderer; empty
     * for none, which upgrades nothing): why the run cannot play there, else empty. Each step is said through
     * {@code say}.
     */
    public static Optional<String> ready(String instance, Optional<ReferenceDevice> wanted, Consumer<String> say) {
        return ready(instance, wanted, REAL, say);
    }

    static Optional<String> ready(String instance, Optional<ReferenceDevice> wanted, Steps steps,
                                  Consumer<String> say) {
        if (instance == null || instance.isBlank()) return Optional.empty();
        Optional<KeptDevice> kept = steps.keptOf(ReferenceDevices.avdOf(instance.strip()));
        if (kept.isEmpty()) return Optional.empty();
        KeptDevice device = kept.get();
        Optional<String> down = steps.up(device, say);
        if (down.isPresent()) return down;
        try {
            steps.awaitRepair(device);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return Optional.of(device.shownName() + "'s repair was not waited for: the run was stopped");
        }
        if (wanted.isEmpty()) return Optional.empty();
        return switch (steps.upgrade(device, wanted.get(), say)) {
            case Upgrade.Same same -> Optional.empty();
            case Upgrade.Done done -> {
                say.accept(device.shownName() + " is on v" + done.device().on() + " now");
                yield Optional.empty();
            }
            case Upgrade.Refused refused -> Optional.of(refused.why());
        };
    }
}
