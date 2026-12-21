// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.params;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.ManagedHandle;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.emulator.BotReference;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptDevices;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Where Studio sees and starts a bot whose Android game keeps its progress on the device: a kept device of its
 * reference, as its runs play there, never the reference, whose game starts afresh ({@link BotReference#keptPlace}).
 * The look tools ({@code CaptureValue}) and {@code launch_game} ({@link LaunchTargets#played}) both read it, so the
 * game started is the one looked at.
 */
public final class KeptPlace {

    private static final ManagedHandle<Boolean> KEEPS_STATE = ManagedHandle.of(SdkValues.KEEPS_STATE);
    private static final ManagedHandle<ReferenceVersion> REFERENCE = ManagedHandle.of(SdkValues.REFERENCE_DEVICE);
    private static final ManagedHandle<Renderer> RENDERER = ManagedHandle.of(SdkValues.RENDERER);

    /** How long the kept devices read off the disk stand: Studio's views ask at each refresh, on the FX thread. */
    private static final Duration KEPT_FOR = Duration.ofSeconds(5);

    private record Kept(List<KeptDevice> devices, Instant read) {}

    private static volatile Kept kept = new Kept(List.of(), Instant.EPOCH);

    private KeptPlace() {}

    /**
     * The kept device the bot is seen on in place of {@code given}, its {@code place()}: empty for a bot that keeps no
     * state, a game not on an emulator, a place of another kind, or no kept device yet.
     */
    public static Optional<Place> of(StudioServices services, Place given) {
        String held = LaunchTargets.current(services);
        LaunchSpec target = held == null ? null : LaunchSpec.parse(held);
        if (target == null || target.kind() != LaunchKind.EMULATOR_APP) return Optional.empty();
        if (given != null && !given.namesAndroid()) return Optional.empty();
        Renderer renderer = RENDERER.read(services).orElse(SdkValues.RENDERER.initial());
        Optional<ReferenceDevice> playsOn = BotReference.recipeOf(REFERENCE.read(services)
                .orElse(SdkValues.REFERENCE_DEVICE.initial())).map(r -> r.drawnBy(BotReference.gpu(renderer)));
        if (playsOn.isEmpty()) return Optional.empty();
        if (!KEEPS_STATE.read(services).orElse(SdkValues.KEEPS_STATE.initial())) {
            // A place on a reference device of another version or renderer is played on the bot's own, as its runs are
            // (2026-12-12: v1 named, runs on v2 fast, the look tools saw nothing).
            boolean otherReference = given != null && ReferenceDevices.ofAvd(given.name()).isPresent()
                    && !ReferenceDevices.avdOf(given.name()).equals(playsOn.get().avdName());
            return otherReference ? Optional.of(Place.android(playsOn.get().avdName())) : Optional.empty();
        }
        Kept now = kept;
        if (now.read().plus(KEPT_FOR).isBefore(Instant.now())) kept = now = new Kept(KeptDevices.list(), Instant.now());
        return BotReference.keptPlace(now.devices(), playsOn.get(), given);
    }
}
