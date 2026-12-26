// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.input;

import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.capture.OwnInput;
import com.botmaker.sdk.internal.capture.WindowBacked;
import com.botmaker.shared.capture.GenericWindow;
import com.botmaker.shared.capture.NativeController;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.sdk.internal.session.BotSession;
import com.botmaker.sdk.internal.trace.TypedText;
import com.botmaker.session.DesktopSession;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Simulated keyboard input. Keys are expressed with the OS-neutral {@link Key} enum; combos and
 * typing are provided for convenience. Backed per-OS by a pluggable input backend on Linux
 * (uinput/xdotool/XTest/XSendEvent — see {@code LinuxController}) and {@code keybd_event} on Windows, through
 * the internal native controller.
 *
 * <p>The no-argument methods target the project's ambient {@link Source#current() capture source} — the same
 * "where" every no-source vision/mouse call uses — so a bot configured to a game window types into that window
 * rather than whatever happens to have focus. Each also has a {@link CaptureSource}-first overload that
 * <em>targets</em> an explicit window — the keyboard counterpart of {@link Mouse#click(CaptureSource, int, int)}.
 * When the source has no single desktop window ({@code desktop()}/{@code monitor()}/an unopened window — no window
 * behind it) the call transparently falls back to the
 * focused-window path.
 *
 * <p><b>An emulator and a website take their keys through their own channel</b>, never the desktop's keyboard: text,
 * and one key at a time, a combo's hold left out. A key they lack, keys held together, and {@code press},
 * {@code release} and {@code hold} throw {@link UnsupportedOperationException} with the name of the call.
 *
 * <p><b>What "targets a window" costs, on Linux.</b> Under the cursor-safe default backend the key is
 * delivered to the window in the background — but games and many toolkits reject those synthetic events, so
 * they see nothing. Once real input is enabled (the bot's settings' {@code input(true, …)}, or anything else that
 * escalates the backend) the events come from a kernel virtual device that a game cannot tell from a real
 * keyboard — and such a device carries no window, so targeting is implemented as <em>raise the window, then
 * type</em>. Keys therefore reach the game, but the game is brought to the foreground first. There is no
 * mechanism on X11 that is both background and accepted by a game; that trade is the whole choice.
 *
 * <p><b>Curated for the palette</b> (see the SDK plugin's {@code SdkPalette}): all sixteen are offered. The shape is exactly the
 * one {@code ImageFinder}'s rule keeps — eight methods, each in the plain form and the {@link CaptureSource}
 * form — with no third variant carrying a value a property already holds, so there is nothing here to trim.
 * {@code hold} (2026-10-11) presses a key for a {@link Duration} and always releases it.
 * {@code sequence} (2026-09-27) presses a {@link KeySequence}: combos with a wait after each.
 * {@code combo} leads with its {@link Combo} shape (2026-09-26); the varargs one is in its submenu.
 */
public class Keyboard {

    /**
     * The controller keys are delivered through — the {@link BotSession}'s {@code :N}-bound controller when
     * an isolated session is registered, else the process-wide {@code :0} singleton (today's behaviour). See
     * {@link Mouse}'s equivalent choke point.
     */
    /**
     * How a hold or a step's wait is spent: asleep, the interrupt flag restored so a stop request is kept. A
     * seam for the tests, which record the wait instead; package-private, so no bot sees it.
     */
    static Consumer<Duration> pause = wait -> {
        try {
            Thread.sleep(wait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    };

    private static NativeController controller() {
        DesktopSession session = BotSession.get();
        return session != null ? session.controller() : NativeControllerFactory.get();
    }

    /** Press and hold a key on the ambient {@link Source} (remember to {@link #release}). */
    public static void press(Key key) {
        press(Source.current(), key);
    }

    /** Release a held key on the ambient {@link Source}. */
    public static void release(Key key) {
        release(Source.current(), key);
    }

    /** Press then release a key. */
    public static void tap(Key key) {
        tap(Source.current(), key);
    }

    /**
     * Hold {@code key} down for {@code duration}, then release it — e.g. walking a character. The key is
     * released even when the run stops during the hold.
     */
    public static void hold(Key key, Duration duration) {
        hold(Source.current(), key, duration);
    }

    /**
     * Press a chord: hold every key in order, then release them in reverse order — e.g.
     * {@code Keyboard.combo(Key.CTRL, Key.C)} for copy.
     */
    public static void combo(Key... keys) {
        combo(Source.current(), keys);
    }

    /**
     * Press {@code combo}: hold every key in order, wait its {@link Combo#hold() hold}, then release them in
     * reverse — e.g. {@code Keyboard.combo(Combo.of(Key.CTRL, Key.C))} for copy.
     */
    public static void combo(Combo combo) {
        combo(Source.current(), combo);
    }

    /**
     * Press each step's combo in turn, waiting the step's {@code after} once it is released — e.g. select all,
     * wait 100 ms, copy.
     */
    public static void sequence(KeySequence sequence) {
        sequence(Source.current(), sequence);
    }

    /**
     * Type a string on the ambient {@link Source}, handling shifting for uppercase / shifted characters. Best
     * effort for non-ASCII input (falls back to the platform's keysym/VK mapping).
     */
    public static void type(String text) {
        type(Source.current(), text);
    }

    // --- Targeted overloads: deliver to a specific window instead of whatever has focus ---

    /** Press and hold {@code key}, delivered to {@code source}'s window (remember to {@link #release}). */
    public static void press(CaptureSource source, Key key) {
        onDesktop("Keyboard.press", source);
        GenericWindow w = WindowBacked.of(source);
        Debug.log("press " + key + (w == null ? " (focused window)" : " -> " + w.getTitle()));
        Watchdog.acted();
        if (w == null) {
            controller().keyDown(key.nativeCode());
            return;
        }
        controller().keyDown(w, key.nativeCode());
    }

    /** Release a held {@code key} on {@code source}'s window. */
    public static void release(CaptureSource source, Key key) {
        onDesktop("Keyboard.release", source);
        GenericWindow w = WindowBacked.of(source);
        Debug.log("release " + key + (w == null ? " (focused window)" : " -> " + w.getTitle()));
        if (w == null) {
            controller().keyUp(key.nativeCode());
            return;
        }
        controller().keyUp(w, key.nativeCode());
    }

    /** Press then release {@code key} on {@code source}'s window. */
    public static void tap(CaptureSource source, Key key) {
        if (pressedOnOwn("Keyboard.tap", source, key)) return;
        press(source, key);
        release(source, key);
    }

    /** {@link #hold(Key, Duration)} on {@code source}'s window. */
    public static void hold(CaptureSource source, Key key, Duration duration) {
        onDesktop("Keyboard.hold", source);
        press(source, key);
        try {
            if (duration != null && duration.isPositive()) pause.accept(duration);
        } finally {
            release(source, key);
        }
    }

    /** Press a chord on {@code source}'s window: hold each key in order, release in reverse. */
    public static void combo(CaptureSource source, Key... keys) {
        if (keys.length == 0 || pressedOnOwn("Keyboard.combo", source, keys)) return;
        for (Key key : keys) {
            press(source, key);
        }
        for (int i = keys.length - 1; i >= 0; i--) {
            release(source, keys[i]);
        }
    }

    /**
     * Press {@code combo} on {@code source}'s window: hold each key in order, wait its hold, release in
     * reverse.
     */
    public static void combo(CaptureSource source, Combo combo) {
        java.util.List<Key> keys = combo.keys();
        if (pressedOnOwn("Keyboard.combo", source, keys.toArray(Key[]::new))) return;
        for (Key key : keys) {
            press(source, key);
        }
        if (!combo.hold().isZero()) pause.accept(combo.hold());
        for (int i = keys.size() - 1; i >= 0; i--) {
            release(source, keys.get(i));
        }
    }

    /** Press each step's combo on {@code source}'s window, waiting the step's {@code after} after each. */
    public static void sequence(CaptureSource source, KeySequence sequence) {
        for (KeySequence.Press step : sequence.steps()) {
            combo(source, step.combo());
            if (!step.after().isZero()) pause.accept(step.after());
        }
    }

    /** Type {@code text} into {@code source}'s window (see {@link #type(String)}); the run's log says its length only. */
    public static void type(CaptureSource source, String text) {
        Optional<OwnInput> own = OwnInput.of(source);
        if (own.isPresent()) {
            own.get().text(text);
            return;
        }
        GenericWindow w = WindowBacked.of(source);
        Debug.log(TypedText.said(text)
                + (w == null ? " (focused window)" : " -> " + w.getTitle()));
        Watchdog.acted();
        if (w == null) {
            controller().typeText(text);
            return;
        }
        controller().typeText(w, text);
    }

    // --- Where a call goes ---

    /**
     * Whether {@code keys} went to a source with an input of its own; false for one on the desktop, whose keyboard is
     * the caller's to press.
     */
    private static boolean pressedOnOwn(String call, CaptureSource source, Key... keys) {
        Optional<OwnInput> own = OwnInput.of(source);
        if (own.isEmpty()) return false;
        if (!own.get().press(Combo.of(keys))) throw OwnInput.refused(call, source);
        return true;
    }

    /** Refuses {@code call} on a source with an input of its own, which has no way to do it. */
    private static void onDesktop(String call, CaptureSource source) {
        if (OwnInput.of(source).isPresent()) throw OwnInput.refused(call, source);
    }
}
