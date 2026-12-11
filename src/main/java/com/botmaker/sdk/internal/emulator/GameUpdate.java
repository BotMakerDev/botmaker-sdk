// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.EmulatorLiveness;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.launch.GameInstall;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * What a run does when the game shows its forced-update screen ({@code Setup.forcedUpdate()}, 2026-12-06): a bot that
 * follows the game's latest version gets it updated, on a reference device as a new game layer (shared's
 * {@code AndroidInstall} through {@code Layers.game}); a pinned one never. The run stops either way: the game cannot go
 * on past that screen.
 *
 * <p>The run plays on a copy of the reference device, and the update's writable boot needs every copy stopped: the
 * run's copy is stopped first, and the next run starts it again on the new layer.
 */
public final class GameUpdate {

    /** Updates the game {@code spec} names, saying its progress. */
    @FunctionalInterface
    interface Updater {
        GameInstall.Result update(LaunchSpec spec, Consumer<String> progress);
    }

    private static final Duration STOP_WAIT = Duration.ofMinutes(2);

    // No APKPure without the user's consent, which a run cannot ask: Play's files, the library or the Play app only.
    private static final Updater REAL = (spec, progress) -> {
        stopReferenceCopy(spec.emulatorInstance(), progress);
        return GameInstall.of(spec, false, GameVersions.signer(spec.emulatorPackage())).update(progress);
    };

    private GameUpdate() {}

    /** The game {@code launched} names asked for an update: done or not by the bot's mark. What was done, in words. */
    public static String forced(String launched) {
        return forced(GameVersions.updates(), LaunchSpec.parse(launched), REAL);
    }

    static String forced(GameUpdates mark, LaunchSpec spec, Updater updater) {
        if (!mark.updates()) {
            return "the bot pins its game, so this PC never updates it: the run stops.";
        }
        if (spec == null || spec.kind() != LaunchKind.EMULATOR_APP) {
            return "the game asks for an update: update it, then run the bot again.";
        }
        GameInstall.Result result;
        try {
            result = updater.update(spec, Say::info);
        } catch (RuntimeException failed) {
            // The run stops whatever happened: a restart would only meet the update screen again.
            return "the game was not updated: " + failed.getMessage();
        }
        return result.outcome().done() ? result.message() + " Run the bot again."
                : "the game was not updated: " + result.message();
    }

    /** Stops the copy of a reference device named {@code instance} when it runs, waiting until it no longer does. */
    private static void stopReferenceCopy(String instance, Consumer<String> progress) {
        Optional<EmulatorInstance> copy = EmulatorInstances.forApp(instance)
                .filter(found -> Layers.referenceOf(found).isPresent() && EmulatorLiveness.running(found));
        if (copy.isEmpty()) return;
        progress.accept("Stopping " + copy.get().name() + " to update the game on its reference device");
        Emulators.stop(copy.get().name());
        Instant until = Instant.now().plus(STOP_WAIT);
        while (EmulatorLiveness.running(copy.get()) && Instant.now().isBefore(until)) {
            try {
                Thread.sleep(2_000);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
