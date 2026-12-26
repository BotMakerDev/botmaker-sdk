// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.run.Pin;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.plan.SetupRun;
import com.botmaker.sdk.plugin.pictures.MappedOn;
import com.botmaker.sdk.plugin.run.RunAwait;
import com.botmaker.sdk.plugin.run.SdkRuns;
import com.botmaker.shared.Diag;
import com.botmaker.shared.emulator.ApkLibrary;
import com.botmaker.shared.emulator.EmulatorInstall;
import com.botmaker.shared.emulator.reference.LayerRecord;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.emulator.reference.ReferenceBuild;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.emulator.reference.WritableSession;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Consumer;

/**
 * Builds a game's setup layer on its reference device (2026-12-07, spec {@code 2026-12-07-game-setup-layer-design.md}
 * § The setup walk): the bare reference booted writable, the game's app installed from BotMaker's apps folder, the
 * SDK's <em>Set up the game</em> run walked on it, then the game stopped and the device saved as the game's layer with
 * what set it up. A walk that ends short saves nothing: the old layer stays, its record noting why. Android reference
 * devices only.
 *
 * <p>The whole rebuild runs on its caller's thread, which holds the device's write lock until it ends: a window or a
 * tool starts it in the background.
 */
public final class SetupLayers {

    /** How long the run is given to start. */
    static final Duration START_WAIT = Duration.ofMinutes(1);
    /** How long the run is given: its own limit, plus the game's start and the run's own. */
    public static final Duration WALK_WAIT = SetupRun.LIMIT.plus(Duration.ofMinutes(5));

    private SetupLayers() {}

    /** Every reference device a game layer may be on, built or not: each version, by each renderer. */
    public static List<ReferenceDevice> recipes() {
        List<ReferenceDevice> out = new ArrayList<>();
        for (ReferenceDevices version : ReferenceDevices.values()) {
            if (version == ReferenceDevices.UNKNOWN) continue;
            for (Gpu gpu : List.of(Gpu.SOFTWARE, Gpu.HOST)) out.add(version.recipe().drawnBy(gpu));
        }
        return List.copyOf(out);
    }

    /** How a rebuild ended. */
    public sealed interface Verdict permits Saved, Unmet, Failed {
        /** The rebuild's end in the user's words. */
        String words();
    }

    /** The game is set up and saved as {@code snapshot}. */
    public record Saved(String snapshot) implements Verdict {
        @Override
        public String words() {
            return "The game is set up: the reference device keeps it as " + snapshot + ".";
        }
    }

    /** The walk ended short, for {@code why}: nothing saved, the old layer kept. */
    public record Unmet(String why) implements Verdict {
        @Override
        public String words() {
            return "The game's setup did not end: " + why + ". The reference device keeps its earlier layer.";
        }
    }

    /** Nothing was walked or saved, for {@code why}. */
    public record Failed(String why) implements Verdict {
        @Override
        public String words() {
            return why;
        }
    }

    /**
     * What a rebuild is asked: the game, where, and for which bot; {@code signer} the key the game must be signed by
     * (the bot's {@code mappedOn()}), {@code ""} for any.
     */
    record Request(LaunchSpec target, ReferenceDevice recipe, String packageName, OptionalLong layerVersion,
                   Path botFolder, String signer, Consumer<String> progress) {}

    /** The writable reference device, as the rebuild uses it: a {@link WritableSession}, a fake in tests. */
    interface Device extends AutoCloseable {
        /** The device's instance name, which the run reads and presses. */
        String instanceName();

        /** The processors the device runs apps for, best first ({@code ro.product.cpu.abilist}). */
        List<String> abis();

        /** Installs {@code apk}, refused unless signed by {@code signer} ({@code ""} for any); empty when it did, else why not. */
        Optional<String> install(Path apk, String signer, Consumer<String> progress);

        /** {@code packageName}'s version code on the device; empty when it is not installed. */
        OptionalLong versionCode(String packageName) throws IOException, InterruptedException;

        /** Stops {@code packageName}. */
        void forceStop(String packageName) throws IOException, InterruptedException;

        /** Saves the device as {@code packageName}'s layer at {@code versionCode}, {@code record} beside it. */
        Layers.Outcome save(String packageName, long versionCode, LayerRecord record) throws InterruptedException;

        /** Notes on the kept layer that a walk of {@code fingerprint} failed for {@code why}. */
        void markFailed(String packageName, long versionCode, String why, String fingerprint) throws IOException;

        @Override
        void close();
    }

    /** A device opened, or why not. */
    sealed interface Opened permits Ready, Refused {}

    record Ready(Device device) implements Opened {}

    record Refused(String why) implements Opened {}

    /** Opens the bare reference {@code recipe} writable. */
    interface Devices {
        Opened open(ReferenceDevice recipe, Consumer<String> progress);
    }

    /** Runs the setup walk on the device named {@code instance} and reads its last line back. */
    interface Walker {
        SetupRun.Said walk(String instance);
    }

    /**
     * Rebuilds the open bot's setup layer of {@code target}, the launch target it plays, on {@code recipe}, telling
     * {@code progress} how it goes; blocks for the whole walk.
     */
    public static Verdict rebuild(StudioServices services, LaunchSpec target, ReferenceDevice recipe,
                                  Consumer<String> progress) {
        String packageName = target == null ? null : target.emulatorPackage();
        Consumer<String> say = progress == null ? line -> {} : progress;
        String signer;
        try {
            signer = MappedOn.signer(services, packageName);
        } catch (IllegalStateException unread) {
            return new Failed(unread.getMessage());
        }
        Request request = new Request(target, recipe, packageName,
                recipe == null || packageName == null ? OptionalLong.empty()
                        : Layers.newestGameVersion(recipe, packageName),
                services.projectDir(), signer, say);
        return rebuild(request, ApkLibrary.shared(), SetupLayers::openReal, instance -> walkReal(services.runs(),
                instance), Clock.systemUTC());
    }

    /** {@link #rebuild(StudioServices, LaunchSpec, ReferenceDevice, Consumer)} over its seams. */
    static Verdict rebuild(Request request, ApkLibrary library, Devices devices, Walker walker, Clock clock) {
        if (request.target() == null || request.target().kind() != LaunchKind.EMULATOR_APP || request.recipe() == null
                || request.packageName() == null || request.packageName().isBlank()) {
            return new Failed("Only an Android game played on a reference device gets a setup layer: the bot's launch "
                    + "target is no such game.");
        }
        String pkg = request.packageName();
        OptionalLong version = request.layerVersion().isPresent() ? request.layerVersion()
                : library.versions(pkg).stream().mapToLong(ApkLibrary.Entry::versionCode).max();
        if (version.isEmpty()) {
            return new Failed("BotMaker's apps folder holds no app file of " + pkg + ": install_game installs it.");
        }
        long code = version.getAsLong();
        // Nothing boots for a version the library no longer holds; which of its files is the device's to say.
        if (library.find(pkg, code, List.of()).isEmpty()) {
            return new Failed("The app file of " + pkg + " version " + code + " is no longer in BotMaker's apps folder ("
                    + library.root() + "): install_game installs it again.");
        }
        Consumer<String> progress = request.progress();
        Device device;
        switch (devices.open(request.recipe(), progress)) {
            case Ready(Device ready) -> device = ready;
            case Refused(String why) -> {
                return new Failed(why);
            }
        }
        try (device) {
            // The image may run another processor's apps translated (an arm64 game on x86_64): the device's list picks.
            List<String> abis = device.abis();
            Optional<ApkLibrary.Entry> apk = library.find(pkg, code, abis);
            if (apk.isEmpty()) {
                return new Failed("No app file of " + pkg + " version " + code + " runs on the reference device ("
                        + String.join(", ", abis) + "): install_game installs one for it.");
            }
            return walked(request, device, apk.get(), walker, clock);
        }
    }

    private static Verdict walked(Request request, Device device, ApkLibrary.Entry apk, Walker walker, Clock clock) {
        String pkg = request.packageName();
        Consumer<String> progress = request.progress();
        Optional<String> refused = device.install(apk.file(), request.signer(), progress);
        if (refused.isPresent()) return new Failed("The app file of " + pkg + " did not install: " + refused.get());
        progress.accept("Setting the game up on the reference device…");
        SetupRun.Said said = walker.walk(device.instanceName());
        try {
            if (!said.met()) {
                // No fingerprint: no walk ran (the run never started, or never got that far), so nothing is marked.
                if (SetupRun.NO_FINGERPRINT.equals(said.fingerprint())) return new Failed(said.why());
                device.markFailed(pkg, apk.versionCode(), said.why(), said.fingerprint());
                return new Unmet(said.why());
            }
            // Saved with the game closed: a copy's run starts it as every run does.
            device.forceStop(pkg);
            OptionalLong installed = device.versionCode(pkg);
            if (installed.isEmpty()) return new Failed("The reference device no longer has " + pkg + ": nothing saved.");
            LayerRecord record = LayerRecord.setUp(said.bot(), request.botFolder(), said.fingerprint(), clock.instant());
            return switch (device.save(pkg, installed.getAsLong(), record)) {
                case Layers.Saved saved -> new Saved(saved.snapshot());
                case Layers.Unchanged unchanged -> new Failed("The reference device saved nothing.");
                case Layers.Failed(String why) -> new Failed(why);
            };
        } catch (IOException e) {
            return new Failed("The reference device stopped answering, so nothing was saved: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Failed("The setup was stopped: nothing saved.");
        }
    }

    private static Opened openReal(ReferenceDevice recipe, Consumer<String> progress) {
        return switch (WritableSession.open(recipe, ReferenceBuild.SNAPSHOT, progress)) {
            case WritableSession.Refused(String why) -> new Refused(why);
            case WritableSession.Open(WritableSession session) -> new Ready(new SessionDevice(session));
        };
    }

    private static SetupRun.Said walkReal(Runs runs, String instance) {
        if (runs.isRunning()) {
            return new SetupRun.Said(false, SetupRun.NO_FINGERPRINT, "", "a run of the bot is going: stop it, then "
                    + "set the game up again");
        }
        Optional<RunEntry> entry = SdkRuns.entry(SdkRuns.SETUP_WALK);
        if (entry.isEmpty()) {
            return new SetupRun.Said(false, SetupRun.NO_FINGERPRINT, "", "the SDK declares no " + SdkRuns.SETUP_WALK
                    + " run");
        }
        // Pinned to the booted device, so the run is dealt no other place (a copy would wait on the write lock).
        List<Pin> pins = List.of(Pin.of(SdkValues.PLACE, Place.android(instance)));
        RunAwait.Ended ended = RunAwait.await(runs, entry.get(), Map.of("instance", instance), pins, START_WAIT,
                WALK_WAIT, SetupRun::ended);
        // A run left going would lose its device when the session closes: it is stopped first.
        if (!ended.walked() && runs.isRunning()) runs.stop();
        Diag.log("[Setup] " + ended.words());
        return ended.walked() ? SetupRun.read(ended.words())
                : new SetupRun.Said(false, SetupRun.NO_FINGERPRINT, "", ended.words());
    }

    /** A {@link WritableSession} as the rebuild's {@link Device}. */
    private record SessionDevice(WritableSession session) implements Device {
        @Override
        public String instanceName() {
            return session.instance().name();
        }

        @Override
        public List<String> abis() {
            return EmulatorInstall.abis(session.instance());
        }

        @Override
        public Optional<String> install(Path apk, String signer, Consumer<String> progress) {
            EmulatorInstall.Result result = EmulatorInstall.fromFile(session.instance(), apk, signer, progress);
            return result.ok() ? Optional.empty() : Optional.of(result.message());
        }

        @Override
        public OptionalLong versionCode(String packageName) throws IOException, InterruptedException {
            return session.versionCode(packageName);
        }

        @Override
        public void forceStop(String packageName) throws IOException, InterruptedException {
            session.forceStop(packageName);
        }

        @Override
        public Layers.Outcome save(String packageName, long versionCode, LayerRecord record)
                throws InterruptedException {
            return session.save(packageName, versionCode, record);
        }

        @Override
        public void markFailed(String packageName, long versionCode, String why, String fingerprint)
                throws IOException {
            session.markFailed(packageName, versionCode, why, fingerprint);
        }

        @Override
        public void close() {
            session.close();
        }
    }
}
