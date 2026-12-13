// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.ManagedHandle;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.emulator.GameVersions;
import com.botmaker.sdk.plugin.assist.FxCall;
import com.botmaker.sdk.plugin.params.LaunchTargets;
import com.botmaker.sdk.plugin.exprs.ValueExprs;
import com.botmaker.shared.emulator.AdbDevice;
import com.botmaker.shared.emulator.ApkSigner;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;
import javafx.application.Platform;

import java.util.List;
import java.util.Optional;

/**
 * Writes the version of the game a picture was cut on into {@code Sdk.mappedOn()} (2026-12-06): only for a bot naming a
 * reference device, whose game plays on a copy of it, so the version is the one its map holds for. The device is asked
 * off the FX thread; the bot is written on it, only when the version changed.
 */
public final class MappedOn {

    private static final ManagedHandle<List<GameVersion>> MAPPED = ManagedHandle.of(SdkValues.MAPPED_ON);

    private MappedOn() {}

    /**
     * The signer the bot's {@code mappedOn()} records for {@code packageName}, which an install of it must match;
     * {@code ""} for any (none recorded, or no bot open). Read on the FX thread, from any thread.
     *
     * @throws IllegalStateException when the bot's value could not be read (Studio did not answer): an install then
     *                               refuses rather than take any signer
     */
    public static String signer(StudioServices services, String packageName) {
        if (services == null || packageName == null) return "";
        try {
            return FxCall.call(() -> MAPPED.read(services).orElse(List.of())).stream()
                    .filter(version -> version.packageName().equals(packageName.strip()))
                    .map(GameVersion::signedBy).findFirst().orElse("");
        } catch (RuntimeException unread) {
            throw new IllegalStateException("The bot's mappedOn() could not be read, so the key " + packageName
                    + " must be signed by is unknown; nothing was installed: " + unread.getMessage(), unread);
        }
    }

    /** Records the game's version on the device the bot plays on, when it is a reference's copy. On the FX thread. */
    public static void record(StudioServices services) {
        // Never in the way of the cut it follows: whatever fails is only logged.
        try {
            if (services == null || ScreenSize.recipe(services).isEmpty()) return;
            LaunchSpec spec = LaunchTargets.spec(services);
            if (spec == null || spec.kind() != LaunchKind.EMULATOR_APP || spec.emulatorPackage() == null) return;
            Thread.ofVirtual().name("mapped-on").start(() -> read(services, spec));
        } catch (RuntimeException unread) {
            Debug.log("the game's version not read: " + unread.getMessage());
        }
    }

    /** Reads the version of {@code spec}'s game on its instance, when that is a reference's copy. Off the FX thread. */
    private static void read(StudioServices services, LaunchSpec spec) {
        String packageName = spec.emulatorPackage();
        Optional<GameVersion> read;
        try {
            Optional<EmulatorInstance> instance = EmulatorInstances.forApp(spec.emulatorInstance());
            if (instance.isEmpty() || Layers.referenceOf(instance.get()).isEmpty()) return;
            try (AdbDevice device = AdbDevice.connect(instance.get())) {
                read = GameVersions.installed(device, packageName);
                // Its signer too (2026-12-11), which every later install of the game must match; copied once per install.
                if (read.isPresent()) {
                    Optional<ApkSigner.Signer> signer = ApkSigner.installed(device, packageName).signer();
                    if (signer.isPresent()) read = read.map(version -> version.signedBy(signer.get().sha256()));
                    else Debug.log(packageName + "'s signer not read");
                }
            }
        } catch (RuntimeException unread) {
            Debug.log(packageName + "'s version not read: " + unread.getMessage());
            return;
        }
        read.ifPresent(version -> later(() -> write(services, version)));
    }

    /**
     * {@code version} into {@code mappedOn()}: kept when its game's version or range holds it, else in its place. On the
     * FX thread.
     */
    static void write(StudioServices services, GameVersion version) {
        List<GameVersion> kept = MAPPED.read(services).orElse(List.of());
        List<GameVersion> recorded = GameVersions.recorded(kept, version);
        if (recorded.equals(kept)) return;
        // The pin moves to the key of the build the author cuts on: said, since only a sideload gets another key there.
        kept.stream().filter(was -> was.packageName().equals(version.packageName()) && !was.signedBy().isEmpty()
                        && !version.signedBy().isEmpty() && !was.signedBy().equals(version.signedBy()))
                .findFirst().ifPresent(was -> Debug.log(version.packageName() + "'s signer changed from "
                        + was.signedBy() + " to " + version.signedBy() + " in mappedOn()"));
        MAPPED.set(services, ValueExprs.gameVersions(recorded)).ifPresent(refused -> Debug.log("mappedOn() not written: " + refused));
    }

    private static void later(Runnable work) {
        try {
            Platform.runLater(work);
        } catch (IllegalStateException noToolkit) {
            // A host with no FX thread (a headless one): written here.
            work.run();
        }
    }
}
