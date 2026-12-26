// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.internal.emulator.EmulatorSize.Display;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * What is set on an emulator for a while and then put back as its user had it: {@link EmulatorSize}'s size and density,
 * {@link DeviceLook}'s settings. A run keeps it until the bot's process ends ({@link #backAtEnd}), the look and act
 * tools until the project closes ({@link #holdAt}, {@link #releaseAll}).
 *
 * @param <W> what is wanted on the display, compared to tell whether it already shows
 */
final class HeldShow<W> {

    /** What the tools set on {@code display}, and the commands that go back when the project closes. */
    private record Held<W>(Display display, W shown, List<String> back) {}

    private final String hookName;
    private final long settleMs;
    /** The devices whose restore already waits for the bot's end: a restart setting one again adds none. */
    private final Set<String> hooked = ConcurrentHashMap.newKeySet();
    /** What the tools set, by emulator. */
    private final Map<String, Held<W>> held = new ConcurrentHashMap<>();

    /** {@code settleMs}: how long a display just set is given to lay itself out again before a tool reads it. */
    HeldShow(String hookName, long settleMs) {
        this.hookName = hookName;
        this.settleMs = settleMs;
    }

    /** The emulator a run may set through {@code source}; null when it is none, is not reached, or is a phone. */
    static Emulator settable(CaptureSource source) {
        Emulator emulator = source instanceof Emulator e ? e
                : source instanceof EmulatorSource s ? s.connected() : null;
        return emulator == null || emulator.leftAsIs() ? null : emulator;
    }

    /**
     * Says {@code back} to {@code display} when the bot's process ends. The first of a device is kept, read before the
     * first change: a restart finds the bot's own.
     */
    void backAtEnd(Display display, List<String> back) {
        if (hooked.add(display.endpoint())) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> restore(display, back), hookName));
        }
    }

    /**
     * Holds {@code wanted} on {@code source}'s emulator until {@link #releaseAll}, by {@link #hold}. False when it is
     * no emulator or is down (never launched here). Blocking: it may connect to the emulator.
     */
    boolean holdAt(CaptureSource source, W wanted, Function<Display, Optional<List<String>>> show) {
        if (source == null) return false;
        CaptureSource base = source.base();
        String key = base instanceof EmulatorSource s ? s.instanceName() : null;
        if (key != null && shows(key, wanted)) return true;
        Emulator emulator = base instanceof EmulatorSource s ? s.reachedIfUp() : base instanceof Emulator e ? e : null;
        if (emulator == null) return false;
        return hold(key == null ? emulator.device().endpoint() : key, Display.of(emulator.device()), wanted, show);
    }

    /**
     * Sets {@code display} by {@code show}, which answers the commands back (empty: it could not), kept under
     * {@code key}; said once per emulator and {@code wanted}. A second one keeps the first commands back, so the close
     * puts back the user's own rather than what the tools set earlier.
     */
    synchronized boolean hold(String key, Display display, W wanted, Function<Display, Optional<List<String>>> show) {
        if (shows(key, wanted)) return true;
        try {
            Optional<List<String>> back = show.apply(display);
            if (back.isEmpty()) return false;
            Held<W> before = held.get(key);
            held.put(key, new Held<>(display, wanted, before != null ? before.back() : back.get()));
            if (settleMs > 0) Thread.sleep(settleMs);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        } catch (RuntimeException refused) {
            return false;
        }
    }

    private boolean shows(String key, W wanted) {
        Held<W> now = held.get(key);
        return now != null && now.shown().equals(wanted);
    }

    /** Puts back every display the tools set, as the user had it: the project closes. */
    synchronized void releaseAll() {
        held.values().forEach(one -> restore(one.display(), one.back()));
        held.clear();
    }

    /** Says {@code commands} to {@code display}; when it refuses one, says {@code back} and throws what it threw. */
    static void set(Display display, List<String> commands, List<String> back) {
        try {
            commands.forEach(display::shell);
        } catch (RuntimeException refused) {
            restore(display, back);
            throw refused;
        }
    }

    private static void restore(Display display, List<String> back) {
        for (String command : back) {
            try {
                display.shell(command);
            } catch (RuntimeException gone) {
                // The emulator closed first: nothing is left to reset.
                return;
            }
        }
    }
}
