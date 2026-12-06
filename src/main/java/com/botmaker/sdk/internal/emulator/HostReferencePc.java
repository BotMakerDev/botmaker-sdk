// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.PcSettings.WindowScale;

/**
 * This PC's settings for every reference device on it (spec {@code 2026-12-06-reference-pc-settings-design.md}): the
 * {@link ReferencePc#VALUE} value, shared's {@link PcSettings} as the host keeps it.
 *
 * @param ramMb  the memory, in megabytes; 0 for the recipe's own
 * @param cores  the processor cores; 0 for the recipe's own
 * @param scale  the window scale's id ({@link WindowScale#id})
 * @param sound  whether the emulator plays sound
 * @param copies how many copies of each reference may run at once (plan {@code 2026-12-06-reference-copies.md})
 */
public record HostReferencePc(int ramMb, int cores, String scale, boolean sound, int copies) {

    public HostReferencePc {
        ramMb = Math.max(0, ramMb);
        cores = Math.max(0, cores);
        scale = scale == null || scale.isBlank() ? WindowScale.P75.id() : scale.strip();
        copies = Math.clamp(copies, 1, PcSettings.MAX_COPIES);
    }

    /** The value a BotMaker before copies wrote: one copy, so the stored memory and cores still read. */
    public HostReferencePc(int ramMb, int cores, String scale, boolean sound) {
        this(ramMb, cores, scale, sound, 1);
    }

    /** Nothing kept:the recipe's memory and cores, the window at 75 %, no sound, one copy. */
    public static HostReferencePc none() {
        return of(PcSettings.defaults());
    }

    public static HostReferencePc of(PcSettings settings) {
        return new HostReferencePc(settings.ramMb(), settings.cores(), settings.scale().id(), settings.sound(),
                settings.copies());
    }

    /** The settings; a scale this version does not know reads as the default 75 %. */
    public PcSettings settings() {
        WindowScale known = WindowScale.fromId(scale);
        return new PcSettings(ramMb, cores, known == WindowScale.UNKNOWN ? WindowScale.P75 : known, sound, copies);
    }
}
