// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.shared.emulator.reference.LayerRecord;
import com.botmaker.shared.emulator.reference.LayerRecords;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A run on a reference copy marks its game layer stale, or warns a second bot (2026-12-07). */
class LayerWatchTest {

    private static final ReferenceDevice RECIPE = ReferenceDevices.ANDROID_34_V1.recipe();
    private static final String LAYER = Layers.gameSnapshot("com.example.game", 42);
    private static final String FARM = "com.github.someone:farm";
    private static final String MINE = "com.github.other:mine";
    private static final Setup DOWNLOAD = Setup.named("DOWNLOAD").setupOnly();

    @TempDir
    Path avdHome;

    @BeforeEach
    void aLayer() throws IOException {
        LayerWatch.reset();
        Files.createDirectories(avdHome.resolve(RECIPE.avdName() + ".avd").resolve("snapshots").resolve(LAYER));
        LayerWatch.on(Optional.of(new LayerWatch.Layer(avdHome, RECIPE, LAYER)));
    }

    @AfterEach
    void forget() {
        LayerWatch.reset();
    }

    private void setUpBy(String bot, String fingerprint) throws IOException {
        LayerRecords.write(avdHome, RECIPE, LAYER, LayerRecord.setUp(bot, Path.of("/home/someone/Farm"), fingerprint,
                Instant.parse("2026-12-07T10:00:00Z")));
    }

    private LayerRecord record() {
        return LayerRecords.read(avdHome, RECIPE, LAYER).orElseThrow();
    }

    @Test
    void aSetupOnlyScreenMarksStale() throws IOException {
        setUpBy(FARM, "f1");
        LayerWatch.atStart("f1", FARM);

        LayerWatch.setupOnlyReached(DOWNLOAD);

        assertEquals(Optional.of("a run reached DOWNLOAD, which only a fresh install shows"), record().stale());
    }

    @Test
    void anotherBotsRunMarksNothing() throws IOException {
        setUpBy(FARM, "f1");
        LayerWatch.atStart("f1", MINE);

        LayerWatch.setupOnlyReached(DOWNLOAD);

        assertEquals(Optional.empty(), record().stale());
    }

    @Test
    void aChangedSetupMarksStale() throws IOException {
        setUpBy(FARM, "f1");

        assertEquals(Optional.empty(), LayerWatch.atStart("f2", FARM), "the bot that set it up is not warned");

        assertEquals(Optional.of("the bot's setup changed"), record().stale());
    }

    @Test
    void aChangedSetupTriesAFailedWalkAgain() throws IOException {
        setUpBy(FARM, "f1");
        LayerRecords.markFailed(avdHome, RECIPE, LAYER, "the ready screen is not met", "f2");

        LayerWatch.atStart("f2", FARM);
        assertTrue(record().failed().isPresent(), "the setup that failed, unchanged: not retried");

        LayerWatch.atStart("f3", FARM);
        assertEquals(Optional.empty(), record().failed());
    }

    /** A setup reverted to the layer's own, after a changed one failed, lets the stale layer be walked again. */
    @Test
    void aRevertedSetupTriesAgain() throws IOException {
        setUpBy(FARM, "f1");
        LayerRecords.markStale(avdHome, RECIPE, LAYER, "the bot's setup changed");
        LayerRecords.markFailed(avdHome, RECIPE, LAYER, "the ready screen is not met", "f2");

        LayerWatch.atStart("f1", FARM);

        assertEquals(Optional.empty(), record().failed());
    }

    @Test
    void aSecondBotIsWarned() throws IOException {
        setUpBy(FARM, "f1");

        assertEquals(Optional.of("The game was set up by " + FARM + "; this bot's setup differs, pictures may fail"),
                LayerWatch.atStart("f2", MINE));
        assertEquals(Optional.empty(), LayerWatch.atStart("f1", MINE), "the same setup warns nothing");
        assertEquals(Optional.empty(), record().stale(), "nothing rebuilt for a second bot");
    }

    @Test
    void aBareLayerSaysNothing() {
        assertEquals(Optional.empty(), LayerWatch.atStart("f1", FARM));
        LayerWatch.setupOnlyReached(DOWNLOAD);

        assertFalse(Files.exists(avdHome.resolve(RECIPE.avdName() + ".avd").resolve("snapshots").resolve(LAYER)
                .resolve("setup.properties")), "no record written");
    }

    @Test
    void notAReferenceCopyDoesNothing() throws IOException {
        setUpBy(FARM, "f1");
        LayerWatch.on(Optional.empty());

        assertEquals(Optional.empty(), LayerWatch.atStart("f2", MINE));
        LayerWatch.setupOnlyReached(DOWNLOAD);

        assertEquals(Optional.empty(), record().stale());
    }
}
