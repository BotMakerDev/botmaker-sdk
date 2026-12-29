// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.shared.emulator.AdbDevice;
import com.botmaker.shared.emulator.ApkLibrary;
import com.botmaker.shared.emulator.CpuAbi;
import com.botmaker.shared.emulator.EmulatorInstall;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.EmulatorLiveness;
import com.botmaker.shared.emulator.PlayDownload;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.launch.AndroidInstall;
import com.botmaker.shared.launch.GameInstall;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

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
        LaunchSpec spec = LaunchSpec.parse(launched);
        if (spec != null && spec.kind() == LaunchKind.EMULATOR_APP
                && EmulatorInstances.forApp(spec.emulatorInstance()).filter(EmulatorInstance::phone).isPresent()) {
            return "the game asks for an update: update it on the phone, then run the bot again.";
        }
        return forced(GameVersions.updates(), spec, REAL);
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

    /** What a run does with its game before it starts (2026-12-11). */
    enum BeforeRun {
        /** The bot pins its game, or a newer SDK marked it: never updated. */
        PINNED,
        /** Not an Android game on an emulator. */
        NOT_AN_APP,
        /** Not installed, or its version not read: the launch says what is wrong. */
        NOT_READ,
        /** Google Play could not be asked, or did not say. */
        PLAY_SILENT,
        UP_TO_DATE,
        /** Google Play serves a newer build than the one installed. */
        UPDATE
    }

    /**
     * The game's installed version and the processors its device runs apps for, as a run reads them before it starts.
     */
    record Installed(OptionalLong version, List<String> abis) {
        static final Installed UNREAD = new Installed(OptionalLong.empty(), List.of());

        Installed {
            abis = List.copyOf(abis);
        }
    }

    /**
     * Whether a run updates its game before it starts: only a bot that follows the latest version, an emulator app whose
     * installed version was read, and when Play's newest is higher. {@code installed} and {@code newest} are asked only
     * when the answer needs them. Pure.
     */
    static BeforeRun decide(GameUpdates mark, LaunchSpec spec, Supplier<Installed> installed,
                            Function<List<String>, OptionalLong> newest) {
        if (!mark.updates()) return BeforeRun.PINNED;
        if (spec == null || spec.kind() != LaunchKind.EMULATOR_APP) return BeforeRun.NOT_AN_APP;
        Installed game = installed.get();
        if (game.version().isEmpty()) return BeforeRun.NOT_READ;
        OptionalLong served = newest.apply(game.abis());
        if (served.isEmpty()) return BeforeRun.PLAY_SILENT;
        return served.getAsLong() > game.version().getAsLong() ? BeforeRun.UPDATE : BeforeRun.UP_TO_DATE;
    }

    /**
     * Updates the game {@code launched} names before the run starts, when the bot follows its latest version and Google
     * Play serves a newer build (asked at most once an hour), with the map's signer; on a reference device as a new
     * game layer, its running copy stopped first so the launch boots the new one. Whatever goes wrong, the run goes on
     * with the installed build, said in one line.
     */
    public static void beforeRun(String launched) {
        LaunchSpec spec = LaunchSpec.parse(launched);
        try {
            beforeRun(GameVersions.updates(), spec, () -> installedOn(spec),
                    abis -> PlayDownload.newestVersionKept(spec.emulatorPackage(), abis, Debug::log), UNATTENDED)
                    .ifPresent(Say::info);
        } catch (RuntimeException failed) {
            Say.warn("The game was not checked for an update; the run goes on with the installed one: "
                    + failed.getMessage());
        }
    }

    /** {@link #beforeRun(String)}'s work: what to say, when anything. */
    static Optional<String> beforeRun(GameUpdates mark, LaunchSpec spec, Supplier<Installed> installed,
                                      Function<List<String>, OptionalLong> newest, Updater updater) {
        BeforeRun decision = decide(mark, spec, installed, newest);
        Debug.log("before the run, the game's update: " + decision.name().toLowerCase(Locale.ROOT));
        if (decision != BeforeRun.UPDATE) return Optional.empty();
        GameInstall.Result result;
        try {
            result = updater.update(spec, Debug::log);
        } catch (RuntimeException failed) {
            result = new GameInstall.Result(GameInstall.Outcome.FAILED, failed.getMessage());
        }
        return Optional.of(result.outcome().done() ? "The game was updated before the run: " + result.message()
                : "The game was not updated before the run, which goes on with the installed one: "
                + result.message());
    }

    // Nobody presses anything before a run: Play's files or the library only, with the map's signer.
    private static final Updater UNATTENDED = (spec, progress) -> {
        stopReferenceCopy(spec.emulatorInstance(), progress);
        return new AndroidInstall(spec, false, ApkLibrary.shared())
                .signedBy(GameVersions.signer(spec.emulatorPackage())).updateUnattended(progress);
    };

    /**
     * The game's version on the instance {@code spec} names: on a reference device its newest game layer's, read with
     * no boot; on another device only while it runs. Unread otherwise, and on a phone, whose owner updates its apps.
     */
    private static Installed installedOn(LaunchSpec spec) {
        Optional<EmulatorInstance> instance = EmulatorInstances.forApp(spec.emulatorInstance());
        if (instance.isEmpty() || instance.get().phone()) return Installed.UNREAD;
        boolean running = EmulatorLiveness.running(instance.get());
        Optional<ReferenceDevice> reference = Layers.referenceOf(instance.get());
        if (reference.isPresent()) {
            // A copy that does not run says nothing of its processors: its image's, and ARM's, which an x86 image
            // translates; the update reads the real ones on its writable boot.
            List<String> abis = running ? EmulatorInstall.abis(instance.get())
                    : reference.get().image(CpuAbi.host()).map(image -> List.of(image.abi().id(), "arm64-v8a"))
                    .orElse(List.of());
            return new Installed(Layers.newestGameVersion(reference.get(), spec.emulatorPackage()), abis);
        }
        if (!running) return Installed.UNREAD;
        try (AdbDevice device = AdbDevice.connect(instance.get())) {
            long version = device.installedVersion(spec.emulatorPackage());
            return new Installed(version < 0 ? OptionalLong.empty() : OptionalLong.of(version),
                    EmulatorInstall.abis(instance.get()));
        }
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
