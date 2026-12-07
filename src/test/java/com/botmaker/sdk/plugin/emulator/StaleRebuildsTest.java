// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.shared.emulator.reference.LayerRecord;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.launch.LaunchSpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A stale setup layer rebuilt on its own once nothing plays on its device, one walk at a time (2026-12-07). */
class StaleRebuildsTest {

    private static final String GAME = "com.example.game";
    private static final ReferenceDevice RECIPE = ReferenceDevices.ANDROID_34_V1.recipe();
    private static final String LAYER = Layers.gameSnapshot(GAME, 42);
    private static final Path FARM = Path.of("/home/someone/Farm");
    private static final SetupLayers.Verdict SAVED = new SetupLayers.Saved(LAYER);

    private static LayerRecord stale() {
        return LayerRecord.setUp("com.github.someone:farm", FARM, "f1", Instant.parse("2026-12-07T10:00:00Z"))
                .staleFor("the bot's setup changed");
    }

    /** The open bot and its device, as the watcher sees them. */
    private static class FakeHost implements StaleRebuilds.Host {
        LayerRecord record = stale();
        int copies;
        boolean runGoes;
        final AtomicInteger rebuilds = new AtomicInteger();

        @Override
        public Optional<StaleRebuilds.Game> game() {
            return Optional.of(new StaleRebuilds.Game(LaunchSpec.parse(LaunchSpec.emulatorApp(GAME, null, null).spec()),
                    RECIPE, FARM));
        }

        @Override
        public boolean runGoes() {
            return runGoes;
        }

        @Override
        public int copiesRunning(ReferenceDevice recipe) {
            return copies;
        }

        @Override
        public Optional<String> layer(ReferenceDevice recipe, String packageName) {
            return Optional.of(Layers.gameSnapshot(packageName, 42));
        }

        @Override
        public Optional<LayerRecord> record(ReferenceDevice recipe, String snapshot) {
            return Optional.ofNullable(record);
        }

        @Override
        public SetupLayers.Verdict rebuild(StaleRebuilds.Game game, Consumer<String> progress) {
            rebuilds.incrementAndGet();
            return SAVED;
        }
    }

    @BeforeEach
    void nothingGivenUp() {
        StaleRebuilds.forgetGivenUp();
    }

    /** A rebuild that failed for a reason the record does not keep is not tried every minute. */
    @Test
    void aFailedRebuildWaitsForTheRecordToChange() {
        FakeHost host = new FakeHost() {
            @Override
            public SetupLayers.Verdict rebuild(StaleRebuilds.Game game, Consumer<String> progress) {
                rebuilds.incrementAndGet();
                return new SetupLayers.Failed("the run did not start in 60 s");
            }
        };
        new StaleRebuilds(host).tick();
        assertEquals(Optional.empty(), new StaleRebuilds(host).tick());
        assertEquals(1, host.rebuilds.get());

        host.record = LayerRecord.setUp("com.github.someone:farm", FARM, "f2", Instant.EPOCH).staleFor("again");
        new StaleRebuilds(host).tick();
        assertEquals(2, host.rebuilds.get(), "a changed record is tried again");
    }

    @Test
    void aStaleLayerIsRebuiltWhenIdle() {
        FakeHost host = new FakeHost();

        assertEquals(Optional.of(SAVED), new StaleRebuilds(host).tick());

        host.record = LayerRecord.setUp("com.github.someone:farm", FARM, "f1", Instant.EPOCH);
        assertEquals(Optional.empty(), new StaleRebuilds(host).tick(), "a fresh layer is left as it is");
        assertEquals(1, host.rebuilds.get());
    }

    @Test
    void aRunningCopyWaits() {
        FakeHost host = new FakeHost();
        host.copies = 1;
        assertEquals(Optional.empty(), new StaleRebuilds(host).tick());

        host.copies = 0;
        host.runGoes = true;
        assertEquals(Optional.empty(), new StaleRebuilds(host).tick(), "nor while a run of the bot goes");
        assertEquals(0, host.rebuilds.get());
    }

    @Test
    void aFailedSetupWaitsForAChange() {
        FakeHost host = new FakeHost();
        host.record = stale().failedFor("the ready screen is not met", "f1");

        assertEquals(Optional.empty(), new StaleRebuilds(host).tick());
        assertEquals(0, host.rebuilds.get());
    }

    @Test
    void oneRebuildPerLayer() throws Exception {
        CountDownLatch walking = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        FakeHost first = new FakeHost() {
            @Override
            public SetupLayers.Verdict rebuild(StaleRebuilds.Game game, Consumer<String> progress) {
                walking.countDown();
                try {
                    assertTrue(release.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return super.rebuild(game, progress);
            }
        };
        FakeHost second = new FakeHost();

        CompletableFuture<Optional<SetupLayers.Verdict>> one = CompletableFuture.supplyAsync(
                () -> new StaleRebuilds(first).tick());
        assertTrue(walking.await(10, TimeUnit.SECONDS));
        assertEquals(Optional.empty(), new StaleRebuilds(second).tick(), "the layer is already being set up");
        release.countDown();

        assertEquals(Optional.of(SAVED), one.get(10, TimeUnit.SECONDS));
        assertEquals(0, second.rebuilds.get());
    }
}
