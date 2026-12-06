// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.internal.vision.FastMisses;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;

import java.util.Optional;

/**
 * The reference device the bot names, {@code Sdk.referenceDevice()}, and how it draws, {@code Sdk.renderer()}, as the
 * run hands them over (2026-12-06): its recipe holds the emulator's size, density and look that the bot named one by
 * one before ({@link DeviceLook}, {@link EmulatorSize}), and a run of a bot naming one plays on a copy of it, drawn by
 * its renderer, or nowhere ({@link #refusal}). Each renderer is an AVD of its own ({@link ReferenceDevice#drawnBy}).
 */
public final class BotReference {

    private static volatile ReferenceVersion version = ReferenceVersion.NONE;
    private static volatile Renderer renderer = Renderer.EXACT;

    private BotReference() {}

    /**
     * Back to no reference, drawn {@code EXACT}, no picture said: called before a run installs its values, which hand
     * over only what the bot holds, so a bot naming none does not keep the last run's in a warm JVM (▶ Try).
     */
    public static void reset() {
        version = ReferenceVersion.NONE;
        renderer = Renderer.EXACT;
        FastMisses.reset();
    }

    /** Takes the bot's reference, as the run hands it over; null is none. */
    public static void use(ReferenceVersion named) {
        version = named == null ? ReferenceVersion.NONE : named;
    }

    /**
     * Takes the bot's renderer, as the run hands it over; null is {@code EXACT}. One this SDK does not know is kept, and
     * the run refused ({@link #refusal}).
     */
    public static void drawnBy(Renderer named) {
        renderer = named == null ? Renderer.EXACT : named;
        FastMisses.reset();
    }

    /** The reference the bot names, {@link ReferenceVersion#NONE} when it names none. */
    public static ReferenceVersion version() {
        return version;
    }

    /** How the bot's reference draws, {@link Renderer#EXACT} unless its author picked {@link Renderer#FAST}. */
    public static Renderer renderer() {
        return renderer;
    }

    /** The recipe of the reference the bot names, drawn by its renderer; empty for none, or one this SDK does not know. */
    public static Optional<ReferenceDevice> recipe() {
        return recipeOf(version).map(recipe -> recipe.drawnBy(gpu(renderer)));
    }

    /**
     * The SDK's recipe of {@code named}, drawn in software; empty for {@link ReferenceVersion#NONE} and a version it
     * does not know.
     */
    public static Optional<ReferenceDevice> recipeOf(ReferenceVersion named) {
        if (named == null || named == ReferenceVersion.NONE) return Optional.empty();
        ReferenceDevices device = ReferenceDevices.fromId(named.id());
        return device == ReferenceDevices.UNKNOWN ? Optional.empty() : Optional.of(device.recipe());
    }

    /** The emulator's GPU mode of {@code renderer}: {@code FAST} the graphics card, anything else software. */
    public static Gpu gpu(Renderer renderer) {
        return renderer == Renderer.FAST ? Gpu.HOST : Gpu.SWIFTSHADER;
    }

    /**
     * Why a run of a bot naming {@code named}, drawn by {@code drawnBy}, may not play on the instance {@code playsOn}
     * ({@code ""}: no emulator, the desktop or a window), naming the reference it needs; empty when it may. A bot naming
     * none plays anywhere.
     */
    public static Optional<String> refusal(ReferenceVersion named, Renderer drawnBy, String playsOn) {
        if (named == null || named == ReferenceVersion.NONE) return Optional.empty();
        Optional<ReferenceDevice> recipe = recipeOf(named);
        if (recipe.isEmpty()) {
            return Optional.of("The bot was mapped on a reference device this BotMaker does not know (" + named.id()
                    + "): update BotMaker to run it.");
        }
        if (drawnBy == Renderer.UNKNOWN) {
            return Optional.of("The bot draws its reference device with a renderer this BotMaker does not know: update"
                    + " BotMaker to run it.");
        }
        String avd = recipe.get().drawnBy(gpu(drawnBy)).avdName();
        String mapped = "The bot was mapped on the " + named.displayName()
                + (drawnBy == Renderer.FAST ? ", drawn by the graphics card," : "") + " (" + avd
                + "), so it runs only on a copy of it";
        if (playsOn == null || playsOn.isBlank()) {
            return Optional.of(mapped + ", and no emulator runs: start the reference device first.");
        }
        if (avd.equals(playsOn.strip())) return Optional.empty();
        return Optional.of(mapped + "; it was given " + playsOn.strip() + ". Run it on the reference device.");
    }
}
