// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.shared.emulator.AdbDevice;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether the app in focus is working or stuck under Android's "isn't responding": its main thread's CPU time read
 * twice, a second apart, beside the held shell. A game that loads on its main thread uses the CPU while it holds a
 * touch; a stuck one uses none. The process's time says nothing: Sword x Staff's UnityMain kept 70% of a core while its
 * main thread slept for minutes under the dialog (2026-12-11).
 */
final class GameCpu {

    private static final Pattern FOCUSED_APP = Pattern.compile("mFocusedApp=\\S*\\{\\S+ \\S+ ([\\w.]+)/");
    private static final long APART_MS = 1_000;

    private GameCpu() {}

    /** Whether the main thread of the app in focus used at least {@link SystemDialogs#WORKING_TICKS} ticks in a second; false when unread. */
    static boolean working(AdbDevice device) {
        try {
            Optional<String> app = focusedApp(device.aside("dumpsys window displays | grep mFocusedApp"));
            if (app.isEmpty()) return false;
            // The main thread's own stat: its id is the process's.
            String stat = "p=$(pidof -s " + app.get() + "); cat /proc/$p/task/$p/stat";
            OptionalLong before = ticks(device.aside(stat));
            Thread.sleep(APART_MS);
            OptionalLong after = ticks(device.aside(stat));
            return before.isPresent() && after.isPresent()
                    && after.getAsLong() - before.getAsLong() >= SystemDialogs.WORKING_TICKS;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            Debug.log("The game's CPU time could not be read: " + e.getMessage());
            return false;
        }
    }

    /** The package of {@code mFocusedApp} in {@code dumpsys window}'s focus lines. */
    static Optional<String> focusedApp(String focus) {
        if (focus == null) return Optional.empty();
        Matcher m = FOCUSED_APP.matcher(focus);
        return m.find() ? Optional.of(m.group(1)) : Optional.empty();
    }

    /**
     * The user and system time of a {@code /proc/<pid>/stat} line, in clock ticks: its 14th and 15th fields, counted
     * after the name's closing parenthesis, since a name may hold spaces.
     */
    static OptionalLong ticks(String stat) {
        if (stat == null) return OptionalLong.empty();
        int close = stat.lastIndexOf(')');
        if (close < 0) return OptionalLong.empty();
        String[] fields = stat.substring(close + 1).trim().split("\\s+");
        // After the name: state is field 3, so utime (14) and stime (15) are at 11 and 12.
        if (fields.length < 13) return OptionalLong.empty();
        try {
            return OptionalLong.of(Long.parseLong(fields[11]) + Long.parseLong(fields[12]));
        } catch (NumberFormatException e) {
            return OptionalLong.empty();
        }
    }
}
