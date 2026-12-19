// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.sdk.internal.plan.SetupRun;
import com.botmaker.shared.emulator.ApkLibrary;
import com.botmaker.shared.emulator.reference.LayerRecord;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.launch.LaunchSpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A game's setup layer: installed, walked, then saved with what set it up, or kept as it was (2026-12-07). */
class SetupLayersTest {

    private static final String GAME = "com.example.game";
    private static final ReferenceDevice RECIPE = ReferenceDevices.ANDROID_34_V1.recipe();
    private static final Instant AT = Instant.parse("2026-12-07T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(AT, ZoneOffset.UTC);
    private static final Path BOT = Path.of("/home/someone/Farm");

    @TempDir
    Path apps;
    private ApkLibrary library;
    private final FakeDevice device = new FakeDevice();
    private final List<String> opened = new ArrayList<>();

    @BeforeEach
    void anAppFile() throws IOException {
        library = new ApkLibrary(apps);
        Files.createDirectories(apps.resolve(GAME));
        Files.writeString(apps.resolve(GAME).resolve("42_1.0.apk"), "apk");
    }

    /** The writable device: everything it was asked, in order. */
    private static final class FakeDevice implements SetupLayers.Device {
        final List<String> did = new ArrayList<>();
        boolean alive = true;
        Optional<String> installRefused = Optional.empty();
        LayerRecord saved;
        List<String> abis = List.of("x86_64", "x86", "arm64-v8a", "armeabi-v7a");

        @Override
        public String instanceName() {
            return "BotMaker_android-34_v1";
        }

        @Override
        public List<String> abis() {
            return abis;
        }

        @Override
        public Optional<String> install(Path apk, String signer, Consumer<String> progress) {
            did.add("install " + apk.getFileName() + (signer.isEmpty() ? "" : " signed by " + signer));
            return installRefused;
        }

        @Override
        public OptionalLong versionCode(String packageName) throws IOException {
            if (!alive) throw new IOException("device offline");
            return OptionalLong.of(42);
        }

        @Override
        public void forceStop(String packageName) throws IOException {
            if (!alive) throw new IOException("device offline");
            did.add("am force-stop " + packageName);
        }

        @Override
        public Layers.Outcome save(String packageName, long versionCode, LayerRecord record) {
            did.add("save " + versionCode);
            saved = record;
            return new Layers.Saved(Layers.gameSnapshot(packageName, versionCode), versionCode, List.of());
        }

        @Override
        public void markFailed(String packageName, long versionCode, String why, String fingerprint) {
            did.add("failed " + versionCode + " " + fingerprint + " " + why);
        }

        @Override
        public void close() {
            did.add("close");
        }
    }

    private SetupLayers.Request request(String target) {
        return new SetupLayers.Request(LaunchSpec.parse(target), RECIPE, GAME, OptionalLong.of(42), BOT, "",
                line -> {});
    }

    private SetupLayers.Verdict rebuild(SetupLayers.Request request, SetupRun.Said said) {
        return SetupLayers.rebuild(request, library, (recipe, progress) -> {
            opened.add(recipe.avdName());
            return new SetupLayers.Ready(device);
        }, instance -> said, CLOCK);
    }

    private static String android() {
        return LaunchSpec.emulatorApp(GAME, null, null).spec();
    }

    @Test
    void metSavesWithTheRecord() {
        SetupLayers.Verdict verdict = rebuild(request(android()),
                new SetupRun.Said(true, "0123456789abcdef", "com.github.someone:farm", ""));

        assertEquals(new SetupLayers.Saved("game-com.example.game-42"), verdict);
        assertEquals(LayerRecord.setUp("com.github.someone:farm", BOT, "0123456789abcdef", AT), device.saved);
        assertEquals(List.of("BotMaker_android-34_v1"), opened);
    }

    @Test
    void theGameIsStoppedBeforeTheSave() {
        rebuild(request(android()), new SetupRun.Said(true, "f", "a:b", ""));

        assertEquals(List.of("install 42_1.0.apk", "am force-stop " + GAME, "save 42", "close"), device.did);
    }

    @Test
    void theInstallCarriesTheSignerTheBotWasMappedOn() {
        rebuild(new SetupLayers.Request(LaunchSpec.parse(android()), RECIPE, GAME, OptionalLong.of(42), BOT, "ab12",
                line -> {}), new SetupRun.Said(true, "f", "a:b", ""));

        assertEquals("install 42_1.0.apk signed by ab12", device.did.getFirst());
    }

    @Test
    void unmetKeepsTheOldLayerAndRecordsWhy() {
        SetupLayers.Verdict verdict = rebuild(request(android()),
                new SetupRun.Said(false, "f", "", "the ready screen is not met"));

        assertEquals(new SetupLayers.Unmet("the ready screen is not met"), verdict);
        assertEquals(List.of("install 42_1.0.apk", "failed 42 f the ready screen is not met", "close"), device.did);
    }

    /** A run that never walked (it did not start) leaves no failure on the kept layer: nothing changed to wait for. */
    @Test
    void aRunThatNeverWalkedMarksNothing() {
        SetupLayers.Verdict verdict = rebuild(request(android()),
                new SetupRun.Said(false, SetupRun.NO_FINGERPRINT, "", "the run did not start in 60 s"));

        assertEquals(new SetupLayers.Failed("the run did not start in 60 s"), verdict);
        assertEquals(List.of("install 42_1.0.apk", "close"), device.did);
    }

    @Test
    void aDeadEmulatorSavesNothing() {
        device.alive = false;

        SetupLayers.Failed failed = assertInstanceOf(SetupLayers.Failed.class,
                rebuild(request(android()), new SetupRun.Said(true, "f", "a:b", "")));

        assertTrue(failed.why().contains("stopped answering"), failed.why());
        assertTrue(device.did.stream().noneMatch(line -> line.startsWith("save")), device.did.toString());
        assertEquals("close", device.did.getLast());
    }

    @Test
    void aMissingApkFailsTheWalkWithItsName() throws IOException {
        Files.delete(apps.resolve(GAME).resolve("42_1.0.apk"));
        Files.writeString(apps.resolve(GAME).resolve("41_0.9.apk"), "apk");

        SetupLayers.Failed failed = assertInstanceOf(SetupLayers.Failed.class,
                rebuild(request(android()), new SetupRun.Said(true, "f", "a:b", "")));

        assertTrue(failed.why().contains(GAME + " version 42"), failed.why());
        assertTrue(opened.isEmpty(), "nothing booted");
    }

    /**
     * The reference's image runs an ARM game translated (Sword x Staff's arm64 file, 2026-12-07): the file is picked
     * by the processors the device lists, not by the PC's alone.
     */
    @Test
    void anArmFileServesADeviceThatTranslatesIt() throws IOException {
        Files.delete(apps.resolve(GAME).resolve("42_1.0.apk"));
        Files.writeString(apps.resolve(GAME).resolve("42_1.0_arm64-v8a.apk"), "apk");

        SetupLayers.Verdict verdict = rebuild(request(android()), new SetupRun.Said(true, "f", "a:b", ""));

        assertEquals(new SetupLayers.Saved("game-com.example.game-42"), verdict);
        assertEquals("install 42_1.0_arm64-v8a.apk", device.did.getFirst());
    }

    @Test
    void aFileTheDeviceCannotRunInstallsNothing() throws IOException {
        Files.delete(apps.resolve(GAME).resolve("42_1.0.apk"));
        Files.writeString(apps.resolve(GAME).resolve("42_1.0_arm64-v8a.apk"), "apk");
        device.abis = List.of("x86_64");

        SetupLayers.Failed failed = assertInstanceOf(SetupLayers.Failed.class,
                rebuild(request(android()), new SetupRun.Said(true, "f", "a:b", "")));

        assertTrue(failed.why().contains("x86_64"), failed.why());
        assertEquals(List.of("close"), device.did);
    }

    @Test
    void aPcGameIsRefused() {
        SetupLayers.Failed failed = assertInstanceOf(SetupLayers.Failed.class,
                rebuild(request("steam:413150"), new SetupRun.Said(true, "f", "a:b", "")));

        assertTrue(failed.why().startsWith("Only an Android game"), failed.why());
        assertTrue(opened.isEmpty(), "nothing booted");
    }

    @Test
    void aRefusedDeviceWalksNothing() {
        SetupLayers.Verdict verdict = SetupLayers.rebuild(request(android()), library,
                (recipe, progress) -> new SetupLayers.Refused("a copy runs"), instance -> {
                    throw new AssertionError("no walk");
                }, CLOCK);

        assertEquals(new SetupLayers.Failed("a copy runs"), verdict);
    }
}
