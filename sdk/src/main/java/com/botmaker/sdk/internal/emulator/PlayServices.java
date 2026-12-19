// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.shared.emulator.AdbDevice;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.shared.emulator.reference.Layers;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.time.Duration;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether the device's Google Play services is new enough for the game (2026-12-11): a game built against a newer one
 * than the device has waits on it, and Sword x Staff hung on every touch so. Checked once a run, after the launch; too
 * old stops the run with how to fix it. Signing in or updating Play services by itself is not done here.
 *
 * <p>What the game needs is its manifest's {@code com.google.android.gms.version}, which Google's client library
 * compares with the device's before any call; a game that does not declare it is read from its own log line
 * "Requires N but found M", written when that comparison fails.
 */
public final class PlayServices {

    private PlayServices() {}

    /** Google's client library's line when the device's Play services is older than the app needs. */
    private static final Pattern REQUIRES = Pattern.compile("Requires (\\d+) but found (-?\\d+)");
    /** How long the game's APK may take to say what it needs, over ADB, before the check goes on without it. */
    private static final Duration READ_DEADLINE = Duration.ofSeconds(60);

    /**
     * The check on the instance {@code launched} names, once its game runs: why the run stops, or empty. A launch that
     * is not an emulator app, a device that does not answer, a game that needs nothing or a device without Play
     * services says nothing.
     */
    public static Optional<String> checkLaunched(String launched) {
        LaunchSpec spec = LaunchSpec.parse(launched);
        if (spec == null || spec.kind() != LaunchKind.EMULATOR_APP) return Optional.empty();
        Optional<EmulatorInstance> instance = EmulatorInstances.forApp(spec.emulatorInstance());
        if (instance.isEmpty()) return Optional.empty();
        String pkg = spec.emulatorPackage();
        try (AdbDevice device = AdbDevice.connect(instance.get())) {
            boolean reference = Layers.referenceOf(instance.get()).isPresent();
            long found = device.installedVersion(AdbDevice.PLAY_SERVICES);
            if (found < 0) return Optional.empty();
            // The APK's reads have no deadline of their own; a wedged device must not hold the run's start.
            OptionalLong declared;
            try {
                declared = CompletableFuture.supplyAsync(() -> device.playServicesNeeded(pkg))
                        .get(READ_DEADLINE.toSeconds(), TimeUnit.SECONDS);
            } catch (TimeoutException | ExecutionException late) {
                Debug.log("the game's Play services version not read: " + late);
                declared = OptionalLong.empty();
            }
            return check(found, declared, () -> device.logOf(pkg)).map(tooOld -> message(gameName(device, pkg),
                    instance.get().name(), tooOld, reference));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (RuntimeException unread) {
            Debug.log("Play services not checked: " + unread.getMessage());
            return Optional.empty();
        }
    }

    /** What the game needs and what the device has. */
    record Versions(long needed, long found) {}

    /**
     * The versions when the device's Play services ({@code found}, {@code -1} when it has none) is older than the
     * game needs: its manifest's {@code declared}, else what its {@code log} says. Empty when new enough, when the
     * device has none (an image without Google's apps, which no update fixes) or when nothing says. Pure but the log.
     */
    static Optional<Versions> check(long found, OptionalLong declared, Supplier<String> log) {
        if (found < 0) return Optional.empty();
        OptionalLong needed = declared.isPresent() ? declared : neededFromLog(log.get());
        Debug.log("Play services: found " + found + ", needed " + (needed.isPresent() ? needed.getAsLong() : "unsaid"));
        return needed.isPresent() && tooOld(needed.getAsLong(), found)
                ? Optional.of(new Versions(needed.getAsLong(), found)) : Optional.empty();
    }

    /** The last "Requires N but found M" in a game's log, its N; empty when none. Pure. */
    static OptionalLong neededFromLog(String log) {
        if (log == null) return OptionalLong.empty();
        Matcher m = REQUIRES.matcher(log);
        OptionalLong needed = OptionalLong.empty();
        while (m.find()) needed = OptionalLong.of(Long.parseLong(m.group(1)));
        return needed;
    }

    /**
     * Whether {@code found} is older than {@code needed}, as Google's library compares them: by thousands, the last
     * three digits being the build's variant (processor, density), not its age. Pure.
     */
    static boolean tooOld(long needed, long found) {
        return needed > 0 && found >= 0 && found / 1000 < needed / 1000;
    }

    /** A Play services {@code versionCode} as people read it: {@code 261200000} is 26.12. Pure. */
    static String version(long code) {
        return code < 10_000_000 ? Long.toString(code)
                : "%d.%02d".formatted(code / 10_000_000, code / 100_000 % 100);
    }

    /**
     * Why the run stops, and what to do: on a kept device, update Play services from the Play Store signed in; on a
     * copy of a reference device, which is never signed in, the reference itself needs a newer image. Pure.
     */
    static String message(String game, String device, Versions versions, boolean reference) {
        String why = "Google Play services on " + device + " is " + version(versions.found()) + "; " + game
                + " needs " + version(versions.needed()) + " or newer, and doesn't work without it. ";
        return why + (reference
                ? device + " is a copy of the bot's reference device, which is never signed in to update it: the"
                + " reference device needs a newer system image. Run the bot on a kept device meanwhile, with Play"
                + " services updated there."
                : "Open the Play Store on " + device + ", signed in to a Google account, update Google Play services,"
                + " then run again.");
    }

    /** {@code pkg}'s label on {@code device}, else {@code pkg} itself. */
    static String gameName(AdbDevice device, String pkg) {
        try {
            String label = device.appLabel(pkg);
            return label == null ? pkg : label;
        } catch (RuntimeException unread) {
            return pkg;
        }
    }
}
