// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.shared.Diag;
import com.botmaker.shared.emulator.AndroidSdk;
import com.botmaker.shared.emulator.reference.LayerRecord;
import com.botmaker.shared.emulator.reference.LayerRecords;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.ReferenceBoot;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Rebuilds a stale game setup layer on its own (2026-12-07, spec {@code 2026-12-07-game-setup-layer-design.md}
 * § Stale and rebuilt): once a minute, while a project is open, the layer of the open bot's game on its reference
 * device is walked again ({@link SetupLayers}) when a run marked it stale, no copy of the device runs and no run of the
 * bot goes. A layer whose last walk failed waits until a run of the bot that set it up brings a changed setup, which
 * clears the failure. Whichever open bot plays that game rebuilds it, with its own setup.
 *
 * <p>Bound to the open project ({@code SdkPlugin}'s {@code onProjectOpened}/{@code onProjectClosing} steps). Each
 * project has a loader of its own, so this class's guard holds within one project only; across projects the device is
 * the guard: a walk boots it, and no other watcher starts while a copy of it runs.
 */
public final class StaleRebuilds {

    private static final long EVERY_SECONDS = 60;

    /** The layers being walked now, {@code <avd>/<snapshot>}. */
    private static final Set<String> BUILDING = ConcurrentHashMap.newKeySet();
    /**
     * The record each layer had when a rebuild of it saved nothing for a reason the record does not keep (the device
     * stopped answering, the app file gone, the run never started): not tried again while the record stays so.
     */
    private static final Map<String, LayerRecord> GAVE_UP = new ConcurrentHashMap<>();

    private static ScheduledExecutorService running;

    /** The open bot's Android game on its reference device, and the bot's folder. */
    public record Game(LaunchSpec target, ReferenceDevice recipe, Path botFolder) {}

    /** What the watcher asks: the open bot, its runs, the device and its layers; a fake in tests. */
    interface Host {
        /** The open bot's game; empty when it plays no Android game on a reference device. */
        Optional<Game> game();

        /** Whether a run of the open bot goes. */
        boolean runGoes();

        /** How many copies of {@code recipe} run on this PC. */
        int copiesRunning(ReferenceDevice recipe);

        /** The newest game layer of {@code packageName} on {@code recipe}. */
        Optional<String> layer(ReferenceDevice recipe, String packageName);

        /** The record kept beside layer {@code snapshot}. */
        Optional<LayerRecord> record(ReferenceDevice recipe, String snapshot);

        /** Walks the setup of {@code game} on its device and saves it; blocks for the whole walk. */
        SetupLayers.Verdict rebuild(Game game, Consumer<String> progress);
    }

    private final Host host;

    StaleRebuilds(Host host) {
        this.host = host;
    }

    /**
     * One look: the open bot's layer walked again when it is stale and nothing plays on its device; the walk's verdict,
     * or empty when none was started.
     */
    Optional<SetupLayers.Verdict> tick() {
        Optional<Game> game = host.game();
        if (game.isEmpty() || game.get().target() == null || game.get().target().kind() != LaunchKind.EMULATOR_APP
                || game.get().target().emulatorPackage() == null) {
            return Optional.empty();
        }
        ReferenceDevice recipe = game.get().recipe();
        Optional<String> layer = host.layer(recipe, game.get().target().emulatorPackage());
        if (layer.isEmpty()) return Optional.empty();
        Optional<LayerRecord> record = host.record(recipe, layer.get());
        if (record.isEmpty() || record.get().stale().isEmpty() || record.get().failed().isPresent()) {
            return Optional.empty();
        }
        if (host.runGoes() || host.copiesRunning(recipe) > 0) return Optional.empty();
        String key = recipe.avdName() + "/" + layer.get();
        if (record.get().equals(GAVE_UP.get(key)) || !BUILDING.add(key)) return Optional.empty();
        try {
            Diag.log("[Setup] " + layer.get() + " is stale (" + record.get().stale().get() + "): setting the game up "
                    + "again");
            SetupLayers.Verdict verdict = host.rebuild(game.get(), step -> Diag.log("[Setup] " + step));
            Diag.log("[Setup] " + verdict.words());
            if (verdict instanceof SetupLayers.Failed) GAVE_UP.put(key, record.get());
            else GAVE_UP.remove(key);
            return Optional.of(verdict);
        } finally {
            BUILDING.remove(key);
        }
    }

    /** Forgets every rebuild given up on; for tests. */
    static void forgetGivenUp() {
        GAVE_UP.clear();
    }

    /** Starts watching for the project {@code services} opened, its game read by {@code game} (on the FX thread). */
    public static synchronized void start(StudioServices services, Supplier<Optional<Game>> game) {
        stop();
        StaleRebuilds watcher = new StaleRebuilds(new RealHost(services, game));
        running = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "stale-setup-layers");
            t.setDaemon(true);
            return t;
        });
        running.scheduleWithFixedDelay(() -> {
            // A failure is said and the next minute looks again: the watcher never dies of one.
            try {
                watcher.tick();
            } catch (RuntimeException | LinkageError failed) {
                Diag.log("[Setup] the stale layer watch failed: " + failed);
            }
        }, EVERY_SECONDS, EVERY_SECONDS, TimeUnit.SECONDS);
    }

    /** Stops watching; a walk under way ends on its own, its thread a daemon. */
    public static synchronized void stop() {
        if (running != null) running.shutdown();
        running = null;
    }

    /** The open project, this PC's device and the SDK's setup walk. */
    private record RealHost(StudioServices services, Supplier<Optional<Game>> reader) implements Host {
        @Override
        public Optional<Game> game() {
            return reader.get();
        }

        @Override
        public boolean runGoes() {
            return services.runs().isRunning();
        }

        @Override
        public int copiesRunning(ReferenceDevice recipe) {
            return ReferenceBoot.running(recipe);
        }

        @Override
        public Optional<String> layer(ReferenceDevice recipe, String packageName) {
            return Layers.newestGame(recipe, packageName);
        }

        @Override
        public Optional<LayerRecord> record(ReferenceDevice recipe, String snapshot) {
            return LayerRecords.read(AndroidSdk.avdHome(), recipe, snapshot);
        }

        @Override
        public SetupLayers.Verdict rebuild(Game game, Consumer<String> progress) {
            return SetupLayers.rebuild(services, game.target(), game.recipe(), progress);
        }
    }
}
