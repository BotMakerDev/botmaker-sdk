// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.vision.FastMisses;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptDevices;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;

import java.util.List;
import java.util.Optional;

/**
 * The reference device the bot names, {@code Sdk.referenceDevice()}, and how it draws, {@code Sdk.renderer()}, as the
 * run hands them over (2026-12-06): its recipe holds the emulator's size, density and look that the bot named one by
 * one before ({@link DeviceLook}, {@link EmulatorSize}), and a run of a bot naming one plays on a copy of it, drawn by
 * its renderer, or nowhere ({@link #refusal}). Each renderer is an AVD of its own ({@link ReferenceDevice#drawnBy}).
 */
public final class BotReference {

    private static volatile ReferenceVersion version = ReferenceVersion.NONE;
    /** The renderer a bot that names none is drawn by: the {@code RENDERER} value's first. */
    public static final Renderer INITIAL_RENDERER = Renderer.FAST;

    private static volatile Renderer renderer = INITIAL_RENDERER;
    private static volatile ReferenceVersion tried;
    private static volatile boolean keepsState;

    private BotReference() {}

    /**
     * Back to no reference, drawn by {@link #INITIAL_RENDERER}, no picture said: called before a run installs
     * its values, which hand over only what the bot holds, so a bot naming none does not keep the last run's in a warm
     * JVM (▶ Try).
     */
    public static void reset() {
        version = ReferenceVersion.NONE;
        renderer = INITIAL_RENDERER;
        keepsState = false;
        FastMisses.reset();
    }

    /** Takes the bot's reference, as the run hands it over; null is none. */
    public static void use(ReferenceVersion named) {
        version = named == null ? ReferenceVersion.NONE : named;
    }

    /**
     * Takes the bot's renderer, as the run hands it over; null is the starting one. One this SDK does not know is kept,
     * and the run refused ({@link #refusal}).
     */
    public static void drawnBy(Renderer named) {
        renderer = named == null ? INITIAL_RENDERER : named;
        FastMisses.reset();
    }

    /**
     * Plays the runs started until the scope closes on {@code tried} in place of the reference the bot names: Explore
     * map tries a bot's map on a newer version (spec {@code 2026-12-06-reference-versions-design.md}, "Try on v2").
     * {@link #reset} leaves it, since each run resets before it installs the bot's values; closing the scope gives back
     * what was tried before it, nothing for an outermost scope.
     */
    public static Trying tryOn(ReferenceVersion tried) {
        ReferenceVersion before = BotReference.tried;
        BotReference.tried = tried;
        return () -> BotReference.tried = before;
    }

    /** The scope of {@link #tryOn}; closing it plays runs on the bot's own reference again. */
    @FunctionalInterface
    public interface Trying extends AutoCloseable {
        @Override
        void close();
    }

    /** The reference the run plays on: the one tried ({@link #tryOn}), else the bot's, {@link ReferenceVersion#NONE} when none. */
    public static ReferenceVersion version() {
        ReferenceVersion trying = tried;
        return trying != null ? trying : version;
    }

    /** The reference the bot itself names, whatever is tried on. */
    public static ReferenceVersion named() {
        return version;
    }

    /**
     * The SDK's version of the newest reference offered ({@link ReferenceDevices#newest}), the one a new bot is given;
     * {@link ReferenceVersion#UNKNOWN} when this SDK does not mirror it.
     */
    public static ReferenceVersion newest() {
        return ReferenceVersion.fromId(ReferenceDevices.newest().id());
    }

    /** How the bot's reference draws, {@link Renderer#FAST} unless its author picked {@link Renderer#EXACT}. */
    public static Renderer renderer() {
        return renderer;
    }

    /**
     * The recipe of the reference the run plays on ({@link #version}, the tried one first), drawn by the bot's renderer;
     * empty for none, or one this SDK does not know.
     */
    public static Optional<ReferenceDevice> recipe() {
        return recipeOf(version()).map(recipe -> recipe.drawnBy(gpu(renderer)));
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
        return renderer == Renderer.FAST ? Gpu.HOST : Gpu.SOFTWARE;
    }

    /** Takes whether the bot's game keeps its progress on the device, as the run hands it over; null is no. */
    public static void keepsState(Boolean keeps) {
        keepsState = Boolean.TRUE.equals(keeps);
    }

    /** Whether the bot's game keeps its progress on the device, so it plays on kept devices alone. */
    public static boolean keepsState() {
        return keepsState;
    }

    /**
     * {@link #refusal(ReferenceVersion, Renderer, boolean, String, Optional)} for the instance {@code playsOn}, the kept
     * device it is read from this PC's AVDs.
     */
    public static Optional<String> refusal(ReferenceVersion named, Renderer drawnBy, boolean keeps, String playsOn) {
        Optional<KeptDevice> kept = playsOn == null || playsOn.isBlank() ? Optional.empty()
                : KeptDevices.keptOf(ReferenceDevices.avdOf(playsOn.strip()));
        return refusal(named, drawnBy, keeps, playsOn, kept);
    }

    /**
     * Why a run of a bot naming {@code named}, drawn by {@code drawnBy}, may not play on the instance {@code playsOn}
     * ({@code ""}: no emulator, the desktop or a window), naming the reference it needs; empty when it may. A bot naming
     * none plays anywhere, whether it keeps state or not. {@code kept} is the kept device {@code playsOn} is, if it is
     * one: a kept device the run can upgrade to the bot's reference plays there ({@link #keptOf}, 2026-12-08). A bot
     * that {@code keeps} its state plays on such a kept device alone.
     */
    public static Optional<String> refusal(ReferenceVersion named, Renderer drawnBy, boolean keeps, String playsOn,
                                           Optional<KeptDevice> kept) {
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
                + (drawnBy == Renderer.FAST ? ", drawn by the graphics card," : "") + " (" + avd + ")";
        if (keeps) {
            String keptOnly = mapped + " and its game keeps its progress on the device, so it runs only on a kept device"
                    + " of it";
            if (kept.isPresent() && keptOf(kept.get(), recipe.get().drawnBy(gpu(drawnBy)))) return Optional.empty();
            return Optional.of(keptOnly + (playsOn == null || playsOn.isBlank() ? "" : "; it was given "
                    + playsOn.strip()) + ". Make one in the Emulators window's " + KEPT_TAB + ", or start one.");
        }
        mapped += ", so it runs only on a copy of it";
        if (playsOn == null || playsOn.isBlank()) {
            return Optional.of(mapped + ", and no emulator runs: start the reference device first.");
        }
        if (avd.equals(ReferenceDevices.avdOf(playsOn.strip()))) return Optional.empty();
        if (kept.isPresent() && keptOf(kept.get(), recipe.get().drawnBy(gpu(drawnBy)))) return Optional.empty();
        return Optional.of(mapped + "; it was given " + playsOn.strip() + ". Run it on the reference device.");
    }

    /** Where a kept device is made, as a sentence names it. */
    public static final String KEPT_TAB = "Reference devices tab";

    /**
     * Whether {@code device} is a kept device a run of a bot playing on {@code wanted} (its recipe drawn by its renderer)
     * may take: made from the same recipe and renderer, on a version this BotMaker knows, not newer than
     * {@code wanted}'s and on its system image, so the run upgrades it in place ({@code KeptUpgrade}).
     */
    public static boolean keptOf(KeptDevice device, ReferenceDevice wanted) {
        return device.reference().equals(wanted.id()) && device.renderer() == wanted.gpu()
                && device.on() <= wanted.version()
                && device.recipe().filter(now -> now.images().equals(wanted.images())).isPresent();
    }

    /**
     * Where a state-keeping bot playing on {@code playsOn} is seen: {@code given} when it names one of its kept devices
     * ({@link #keptOf}), else the first of them, never the reference, whose game starts afresh. Empty with none.
     */
    public static Optional<Place> keptPlace(List<KeptDevice> kept, ReferenceDevice playsOn, Place given) {
        List<String> its = kept.stream().filter(device -> keptOf(device, playsOn)).map(KeptDevice::avd).toList();
        if (given != null && given.namesAndroid() && its.contains(given.name())) return Optional.of(given);
        return its.stream().findFirst().map(Place::android);
    }
}
