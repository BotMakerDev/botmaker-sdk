// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;

import java.util.Optional;

/**
 * The reference device the bot names, {@code Sdk.referenceDevice()}, as the run hands it over (2026-12-06): its recipe
 * holds the emulator's size, density and look that the bot named one by one before ({@link DeviceLook},
 * {@link EmulatorSize}), and a run of a bot naming one plays on a copy of it or nowhere ({@link #refusal}).
 */
public final class BotReference {

    private static volatile ReferenceVersion version = ReferenceVersion.NONE;

    private BotReference() {}

    /** Takes the bot's reference, as the run hands it over; null is none. */
    public static void use(ReferenceVersion named) {
        version = named == null ? ReferenceVersion.NONE : named;
    }

    /** The reference the bot names, {@link ReferenceVersion#NONE} when it names none. */
    public static ReferenceVersion version() {
        return version;
    }

    /** The recipe of the reference the bot names; empty for none, or one this SDK does not know. */
    public static Optional<ReferenceDevice> recipe() {
        return recipeOf(version);
    }

    /** The SDK's recipe of {@code named}; empty for {@link ReferenceVersion#NONE} and a version it does not know. */
    public static Optional<ReferenceDevice> recipeOf(ReferenceVersion named) {
        if (named == null || named == ReferenceVersion.NONE) return Optional.empty();
        ReferenceDevices device = ReferenceDevices.fromId(named.id());
        return device == ReferenceDevices.UNKNOWN ? Optional.empty() : Optional.of(device.recipe());
    }

    /**
     * Why a run of a bot naming {@code named} may not play on the instance {@code playsOn} ({@code ""}: no emulator, the
     * desktop or a window), naming the reference it needs; empty when it may. A bot naming none plays anywhere.
     */
    public static Optional<String> refusal(ReferenceVersion named, String playsOn) {
        if (named == null || named == ReferenceVersion.NONE) return Optional.empty();
        Optional<ReferenceDevice> recipe = recipeOf(named);
        if (recipe.isEmpty()) {
            return Optional.of("The bot was mapped on a reference device this BotMaker does not know (" + named.id()
                    + "): update BotMaker to run it.");
        }
        String avd = recipe.get().avdName();
        String mapped = "The bot was mapped on the " + named.displayName() + " (" + avd + "), so it runs only on a copy"
                + " of it";
        if (playsOn == null || playsOn.isBlank()) {
            return Optional.of(mapped + ", and no emulator runs: start the reference device first.");
        }
        if (avd.equals(playsOn.strip())) return Optional.empty();
        return Optional.of(mapped + "; it was given " + playsOn.strip() + ". Run it on the reference device.");
    }
}
