// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.shared.emulator.AdbDevice;
import com.botmaker.shared.emulator.PackageName;
import com.botmaker.shared.emulator.SystemDialog;
import com.botmaker.shared.emulator.SystemDialog.Shown;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether the game takes input at all, asked once a run has its first screen (2026-12-11): one harmless key, then
 * {@value #WATCH_MS} ms watching for Android's "isn't responding" over it with its main thread flat ({@link GameCpu}).
 * Sword x Staff hung on every touch after its content update of 2026-12-09, and the run restarted it again and again
 * without saying why. A game whose main thread works under the dialog is loading, not hung.
 */
public final class GameSmoke {

    /** Android's {@code KEYCODE_SHIFT_LEFT}: a key no game acts on, which still waits on the game's main thread. */
    static final int KEYCODE_SHIFT_LEFT = 59;
    /** How long after the key the dialog is watched for: Android puts it up five seconds after an input not taken. */
    static final long WATCH_MS = 10_000;
    private static final long EVERY_MS = 1_000;
    /** A key back within this took no wait on the game's main thread: it is not hung. */
    static final long TAKEN_MS = 1_000;
    private static final Pattern UPDATED = Pattern.compile("lastUpdateTime=(\\d{4}-\\d{2}-\\d{2})");

    private GameSmoke() {}

    /**
     * Whether the app in front on {@code source}'s emulator hangs on a key: false when no emulator is connected, or
     * nothing can be read.
     */
    public static boolean hangs(EmulatorSource source) {
        Emulator emu = source.connected();
        if (emu == null) return false;
        AdbDevice device = emu.device();
        // Beside the held shell, on a thread of its own: a key to a hung game holds its command until the dialog.
        LongSupplier now = System::currentTimeMillis;
        long start = now.getAsLong();
        // When the key's command came back; never, while it is held.
        CompletableFuture<Long> answered = new CompletableFuture<>();
        Thread.ofVirtual().name("game-smoke").start(() -> {
            try {
                device.keyAside(KEYCODE_SHIFT_LEFT);
            } catch (RuntimeException e) {
                Debug.log("the smoke test's key was not sent: " + e.getMessage());
            } finally {
                answered.complete(now.getAsLong());
            }
        });
        return watch(start, answered, device::systemDialog, () -> GameCpu.working(device), now);
    }

    /**
     * Watches for the dialog for {@value #WATCH_MS} ms from {@code start}, unless the key's command came back within
     * {@value #TAKEN_MS} ms: Android's {@code input} answers once the game took the key, so a game that took it at once
     * is not hung (2026-12-15: every run waited the whole watch). A key held longer may come back with the dialog
     * itself, so that one is watched to the end. A key not sent comes back at once: nothing to tell by, not hung.
     */
    static boolean watch(long start, CompletableFuture<Long> answered, Supplier<Optional<Shown>> dialog,
                         BooleanSupplier working, LongSupplier now) {
        long until = start + WATCH_MS;
        while (now.getAsLong() < until) {
            if (answered.isDone() && answered.join() - start < TAKEN_MS) return false;
            Optional<Shown> shown = dialog.get();
            if (notResponding(shown)) return hung(shown, working);
            try {
                if (answered.isDone()) Thread.sleep(EVERY_MS);
                else answered.get(EVERY_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            } catch (TimeoutException | ExecutionException stillHeld) {
                // looked again on the next turn
            }
        }
        return false;
    }

    /** Hung: the game's own "isn't responding" is up and its main thread is flat. */
    static boolean hung(Optional<Shown> shown, BooleanSupplier working) {
        return notResponding(shown) && !working.getAsBoolean();
    }

    private static boolean notResponding(Optional<Shown> shown) {
        return shown.filter(s -> s.theApps() && s.dialog() == SystemDialog.NOT_RESPONDING).isPresent();
    }

    /** Why the run stops rather than restart {@code pkg} again, read off {@code source}'s emulator. */
    public static String report(EmulatorSource source, String pkg) {
        Emulator emu = source.connected();
        return emu == null ? report(pkg, Optional.empty()) : report(emu.device(), pkg);
    }

    /** {@link #report(EmulatorSource, String)} on {@code device}. */
    static String report(AdbDevice device, String pkg) {
        Optional<String> updated;
        try {
            updated = PackageName.of(pkg).flatMap(named -> updatedOn(device.aside("dumpsys package " + named)));
        } catch (RuntimeException unread) {
            updated = Optional.empty();
        }
        return report(PlayServices.gameName(device, pkg), updated);
    }

    /** The words of {@link #report(EmulatorSource, String)}, for {@code game} last updated on {@code updated}. */
    static String report(String game, Optional<String> updated) {
        return game + " stops responding when touched since its " + updated.map(day -> "update on " + day)
                .orElse("last update") + ". Your setup is fine; this needs a fix from the game's developer. The run"
                + " stopped instead of restarting it again.";
    }

    /** The day of {@code lastUpdateTime} in {@code dumpsys package}: when the installed build came. */
    static Optional<String> updatedOn(String dumpsys) {
        if (dumpsys == null) return Optional.empty();
        Matcher m = UPDATED.matcher(dumpsys);
        return m.find() ? Optional.of(m.group(1)) : Optional.empty();
    }
}
