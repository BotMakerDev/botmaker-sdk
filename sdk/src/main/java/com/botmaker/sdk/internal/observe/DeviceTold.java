// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.observe;

import com.botmaker.sdk.internal.trace.SdkRun;

import java.time.Duration;

/**
 * Tells the host which device this run plays on ({@link RunEvent.Device}), once its capture is decided and again every
 * {@link #EVERY} while the run goes: a view of the run opened later (the map's Run tab, its chip for a run started
 * with several others) hears it within that time. Told on the run's own channel, like every other event.
 */
public final class DeviceTold {

    /** How often the device is told again; a frame of a few bytes. */
    static final Duration EVERY = Duration.ofSeconds(2);

    private static volatile RunEvent.Device told;
    private static Thread teller;

    private DeviceTold() {}

    /** The run plays on emulator {@code instance}, or on what the project's capture names when it is empty. */
    public static synchronized void playsOn(String instance) {
        // A run with no host (a test, a plain java run) has nobody to tell.
        if (!SdkRun.hosted()) return;
        told = new RunEvent.Device(instance);
        tell();
        if (teller != null) return;
        teller = Thread.ofPlatform().daemon().name("device-told").start(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    Thread.sleep(EVERY);
                    tell();
                }
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private static void tell() {
        RunEvent.Device device = told;
        if (device == null || !SdkRun.hosted()) return;
        try {
            SdkRun.channel().frame(RunFrames.encode(device));
        } catch (RuntimeException unsent) {
            // a channel that is closing: the next tell, or none
        }
    }
}
