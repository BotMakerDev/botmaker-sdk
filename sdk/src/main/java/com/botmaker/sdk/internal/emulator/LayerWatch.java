// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.shared.emulator.AndroidSdk;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.reference.LayerRecord;
import com.botmaker.shared.emulator.reference.LayerRecords;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * What a run on a copy of a reference device tells its game's setup layer (2026-12-07, spec
 * {@code 2026-12-07-game-setup-layer-design.md} § Stale and rebuilt, § A second bot): the layer is marked stale when
 * the bot that set it up reaches a screen only a fresh install shows, or runs a changed setup; a run of another bot
 * whose setup differs is warned. Only a bot's own run ({@code Bot.run}) is watched: a try and the setup walk are not.
 * Whatever fails is only logged, never in the run's way.
 */
public final class LayerWatch {

    /** The game layer {@code snapshot} of {@code recipe} in {@code avdHome}. */
    record Layer(Path avdHome, ReferenceDevice recipe, String snapshot) {}

    private static volatile String playsOn = "";
    private static volatile boolean armed;
    private static volatile String fingerprint = "";
    private static volatile String bot = "";
    private static volatile boolean checked;
    private static volatile Optional<Layer> layer = Optional.empty();
    private static final AtomicBoolean MARKED = new AtomicBoolean();

    private LayerWatch() {}

    /** Nothing watched: a new run or try, before its values are installed. */
    public static void reset() {
        playsOn = "";
        armed = false;
        fingerprint = "";
        bot = "";
        checked = false;
        layer = Optional.empty();
        MARKED.set(false);
    }

    /** The emulator instance the run plays on, as its start decided. */
    public static void playsOn(String instance) {
        playsOn = instance == null ? "" : instance.strip();
    }

    /** Watches this run: its setup's {@code fingerprint}, its bot {@code bot} ({@code groupId:artifactId}). */
    public static void arm(String fingerprint, String bot) {
        LayerWatch.fingerprint = fingerprint == null ? "" : fingerprint;
        LayerWatch.bot = bot == null ? "" : bot;
        armed = !LayerWatch.fingerprint.isEmpty() && !LayerWatch.bot.isEmpty();
    }

    /**
     * Once a watched run's game is up: finds the layer its copy booted, then {@link #atStart}, its warning said in the
     * report and on the run page.
     */
    public static void checkLaunched(String launchTarget) {
        if (!armed || checked) return;
        checked = true;
        try {
            on(layerOf(playsOn, LaunchSpec.parse(launchTarget)));
            atStart(fingerprint, bot).ifPresent(Say::warn);
        } catch (RuntimeException unread) {
            Debug.log("the game's setup layer not read: " + unread.getMessage());
        }
    }

    /** The layer the copy {@code instance} boots for {@code target}'s game; empty off a reference copy. */
    private static Optional<Layer> layerOf(String instance, LaunchSpec target) {
        if (instance.isEmpty() || target == null || target.kind() != LaunchKind.EMULATOR_APP
                || target.emulatorPackage() == null) {
            return Optional.empty();
        }
        Optional<EmulatorInstance> copy = EmulatorInstances.forApp(instance);
        Optional<ReferenceDevice> recipe = copy.flatMap(Layers::referenceOf);
        return recipe.flatMap(r -> Layers.newestGame(r, target.emulatorPackage())
                .map(snapshot -> new Layer(AndroidSdk.avdHome(), r, snapshot)));
    }

    /** The layer the run plays on; empty when it plays on no reference copy. */
    static void on(Optional<Layer> played) {
        layer = played == null ? Optional.empty() : played;
    }

    /**
     * The run of bot {@code bot}, whose setup is {@code fingerprint}, starts on the layer: the warning for a second bot
     * whose setup differs, else empty. The bot that set the layer up marks it stale when its setup changed, and lets a
     * failed walk be tried again when it changed since that walk. A bare layer, or none: nothing.
     */
    static Optional<String> atStart(String fingerprint, String bot) {
        LayerWatch.fingerprint = fingerprint;
        LayerWatch.bot = bot;
        Optional<Layer> on = layer;
        if (on.isEmpty()) return Optional.empty();
        Optional<LayerRecord> record = record(on.get());
        if (record.isEmpty() || record.get().isBare()) return Optional.empty();
        boolean changed = !record.get().fingerprint().equals(fingerprint);
        if (!record.get().bot().equals(bot)) {
            return changed ? Optional.of("The game was set up by " + record.get().bot() + "; this bot's setup differs, "
                    + "pictures may fail") : Optional.empty();
        }
        if (changed) mark(on.get(), "the bot's setup changed");
        // A setup other than the one that failed, a setup reverted to the layer's own included, is tried again.
        if (record.get().failedFingerprint().filter(failed -> !failed.equals(fingerprint)).isPresent()) {
            try {
                LayerRecords.clearFailed(on.get().avdHome(), on.get().recipe(), on.get().snapshot());
            } catch (IOException e) {
                Debug.log("the failed setup of " + on.get().snapshot() + " not cleared: " + e.getMessage());
            }
        }
        return Optional.empty();
    }

    /** The game shows {@code screen}: one only a fresh install shows marks the layer stale, once a run, for its bot. */
    public static void setupOnlyReached(Setup screen) {
        Optional<Layer> on = layer;
        // Looked at once a run: the record is not read again on each sighting.
        if (screen == null || !screen.isSetupOnly() || on.isEmpty() || !MARKED.compareAndSet(false, true)) return;
        Optional<LayerRecord> record = record(on.get());
        if (record.isEmpty() || record.get().isBare() || !record.get().bot().equals(bot)) return;
        mark(on.get(), "a run reached " + screen.name() + ", which only a fresh install shows");
    }

    private static Optional<LayerRecord> record(Layer on) {
        return LayerRecords.read(on.avdHome(), on.recipe(), on.snapshot());
    }

    private static void mark(Layer on, String why) {
        try {
            LayerRecords.markStale(on.avdHome(), on.recipe(), on.snapshot(), why);
            Debug.log("the game's setup layer " + on.snapshot() + " is stale: " + why);
        } catch (IOException e) {
            Debug.log("the game's setup layer " + on.snapshot() + " not marked stale: " + e.getMessage());
        }
    }
}
