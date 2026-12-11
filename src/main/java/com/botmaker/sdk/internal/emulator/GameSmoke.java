// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.shared.emulator.AdbDevice;
import com.botmaker.shared.emulator.SystemDialog;
import com.botmaker.shared.emulator.SystemDialog.Shown;

import java.util.Optional;
import java.util.function.BooleanSupplier;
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
        Thread.ofVirtual().name("game-smoke").start(() -> {
            try {
                device.keyAside(KEYCODE_SHIFT_LEFT);
            } catch (RuntimeException e) {
                Debug.log("the smoke test's key was not sent: " + e.getMessage());
            }
        });
        long until = System.currentTimeMillis() + WATCH_MS;
        try {
            while (System.currentTimeMillis() < until) {
                Optional<Shown> shown = device.systemDialog();
                if (notResponding(shown)) return hung(shown, () -> GameCpu.working(device));
                Thread.sleep(EVERY_MS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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
            updated = updatedOn(device.aside("dumpsys package " + pkg.replaceAll("[^A-Za-z0-9._]", "")));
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
