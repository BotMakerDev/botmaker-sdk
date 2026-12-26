// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.source;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.internal.capture.NamedWindow;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.plugin.screen.OpenWindows;
import com.botmaker.shared.capture.GenericWindow;
import com.botmaker.shared.capture.NativeControllerFactory;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstanceScanner;
import com.botmaker.shared.emulator.EmulatorProbe;
import com.botmaker.shared.emulator.PhoneState;
import com.botmaker.shared.emulator.PlatformId;
import com.botmaker.shared.launch.GameWindows;
import com.botmaker.shared.launch.WindowIdentity;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * One thing a game may be in, as {@link SourcePicker} and {@link GamePick} show it: a window open now, an emulator or
 * a phone.
 *
 * @param name    what its tile is called
 * @param kind    the line under the name
 * @param source  what the bot reads once it is picked
 * @param picture grabs what it shows now, null for none; never on the FX thread
 * @param missing what its tile says without a picture
 */
public record OpenGame(String name, String kind, CaptureSource source, Supplier<BufferedImage> picture,
                       String missing) {

    /**
     * The open windows a game may be, one per identity: the source a pick writes is window(class, title), which
     * matches the first window it names whichever tile was clicked, so a second tile would be the same choice drawn
     * twice. BotMaker's own windows are never the game (2026-10-13), and a window with no class cannot be named.
     */
    static List<OpenGame> windows(List<GenericWindow> found) {
        List<OpenGame> games = new ArrayList<>();
        Set<WindowIdentity> seen = new HashSet<>();
        for (GenericWindow window : OpenWindows.pickable(found)) {
            WindowIdentity identity = WindowIdentity.of(window);
            if (identity == null || isBotMakers(window, identity) || !seen.add(identity)) continue;
            // The window a run finds by this identity, which is what the picture must show when several share it.
            GenericWindow shown = GameWindows.named(identity, found).orElse(window);
            games.add(new OpenGame(window.getTitle(), "Window · " + identity.windowClass(), NamedWindow.of(identity),
                    () -> grabbed(shown), "No preview"));
        }
        return games;
    }

    /**
     * Whether {@code window} is BotMaker's whatever its title: a window of a plugin, 🗺 Screens itself, does not say
     * BotMaker. Of this process, or of another Studio by its class.
     */
    private static boolean isBotMakers(GenericWindow window, WindowIdentity identity) {
        return window.getPid() == ProcessHandle.current().pid() || identity.windowClass().startsWith("com.botmaker.");
    }

    private static BufferedImage grabbed(GenericWindow window) {
        try {
            return NativeControllerFactory.get().captureWindow(window);
        } catch (Throwable notCaptured) {
            return null;
        }
    }

    /** Every window open now, BotMaker's own included; none where they cannot be listed. */
    static List<GenericWindow> allWindows() {
        try {
            return NativeControllerFactory.get().getAllWindows();
        } catch (Throwable noWindows) {
            return List.of();
        }
    }

    /** The emulators of this computer, a stopped one too, then the phones an adb server already lists. */
    static List<OpenGame> devices() {
        List<EmulatorInstance> found;
        try {
            found = new EmulatorInstanceScanner().scan().instances();
        } catch (Throwable noScan) {
            return List.of();
        }
        List<OpenGame> games = new ArrayList<>();
        for (EmulatorInstance each : found) if (each.platformId() != PlatformId.PHYSICAL) games.add(emulator(each));
        for (EmulatorInstance each : found) {
            if (each.platformId() == PlatformId.PHYSICAL) games.add(phone(each, PhoneState.of(each)));
        }
        return games;
    }

    /** {@code instance} running or stopped: it can be chosen before it is started. */
    static OpenGame emulator(EmulatorInstance instance) {
        boolean running = EmulatorProbe.isRunning(instance);
        return new OpenGame(instance.name(), running ? "Emulator · running" : "Emulator · stopped",
                new EmulatorSource(instance.reference()),
                () -> running ? SourcePicker.emulatorThumbnail(instance) : null, running ? "No preview" : "Stopped");
    }

    static OpenGame phone(EmulatorInstance phone, PhoneState state) {
        return new OpenGame(phone.name(), state.displayName(), new EmulatorSource(phone.reference()),
                () -> state.online() ? SourcePicker.emulatorThumbnail(phone) : null,
                state.online() ? "No preview" : "Not readable yet");
    }
}
